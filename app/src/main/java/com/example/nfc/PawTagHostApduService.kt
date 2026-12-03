package com.example.nfc

import android.nfc.cardemulation.HostApduService
import android.os.Bundle

/**
 * Android NFC Host Card Emulation (HCE) service enabling phone-to-phone PawTag tapping.
 *
 * Protocol:
 * - AID: F0 50 41 57 54 41 47 01 ("PAWTAG\x01")
 * - SELECT AID (00 A4 04 00 08 <AID> [00]): responds with [lenHi, lenLo, 0x90, 0x00]
 * - READ CHUNK (80/00 B0 <offHi> <offLo> <maxLen>): responds with payload slice + [0x90, 0x00]
 */
class PawTagHostApduService : HostApduService() {

    private var activeSnapshot: ByteArray? = null

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null || commandApdu.size < 4) {
            return SW_WRONG_LENGTH
        }

        if (!PawTagHcePayloadStore.isBroadcastEnabled(applicationContext)) {
            return SW_NOT_FOUND
        }

        // 1. SELECT AID command
        if (isSelectAidCommand(commandApdu)) {
            val payload = PawTagHcePayloadStore.getPayloadBytes(applicationContext)
                ?: return SW_NOT_FOUND
            if (payload.isEmpty() || payload.size > MAX_PAYLOAD_BYTES) {
                return SW_NOT_FOUND
            }
            activeSnapshot = payload
            val lengthHeader = byteArrayOf(
                ((payload.size shr 8) and 0xFF).toByte(),
                (payload.size and 0xFF).toByte(),
            )
            return lengthHeader + SW_OK
        }

        // 2. READ CHUNK command: CLA=0x80 (or 0x00), INS=0xB0, P1=offsetHi, P2=offsetLo, Le=maxLen
        val cla = commandApdu[0]
        if ((cla == CLA_PAWTAG || cla == CLA_STANDARD) && commandApdu[1] == INS_READ_CHUNK) {
            val payload = activeSnapshot ?: PawTagHcePayloadStore.getPayloadBytes(applicationContext)
                ?: return SW_NOT_FOUND
            val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or (commandApdu[3].toInt() and 0xFF)
            val requestedLen = if (commandApdu.size >= 5) {
                val le = commandApdu[4].toInt() and 0xFF
                if (le == 0) COMPAT_CHUNK_SIZE else le.coerceAtMost(DEFAULT_CHUNK_SIZE)
            } else {
                COMPAT_CHUNK_SIZE
            }

            if (offset >= payload.size) {
                return SW_OK
            }

            val end = (offset + requestedLen).coerceAtMost(payload.size)
            val chunk = payload.copyOfRange(offset, end)
            if (end == payload.size) {
                PawTagHcePayloadStore.notifyTransferCompleted(applicationContext, payload.size)
            }
            return chunk + SW_OK
        }

        return SW_INS_NOT_SUPPORTED
    }

    override fun onDeactivated(reason: Int) {
        activeSnapshot = null
    }

    private fun isSelectAidCommand(apdu: ByteArray): Boolean {
        if (apdu.size < 5 + PAWTAG_AID.size) return false
        // Allow logical channel bits (bits 0..1) on CLA per ISO 7816-4
        if ((apdu[0].toInt() and 0xFC) != 0x00 ||
            apdu[1] != 0xA4.toByte() ||
            apdu[2] != 0x04.toByte()
        ) {
            return false
        }
        val lc = apdu[4].toInt() and 0xFF
        if (lc != PAWTAG_AID.size || apdu.size < 5 + lc) return false
        for (i in PAWTAG_AID.indices) {
            if (apdu[5 + i] != PAWTAG_AID[i]) return false
        }
        return true
    }

    companion object {
        val PAWTAG_AID: ByteArray = byteArrayOf(
            0xF0.toByte(),
            0x50, // 'P'
            0x41, // 'A'
            0x57, // 'W'
            0x54, // 'T'
            0x41, // 'A'
            0x47, // 'G'
            0x01,
        )

        const val CLA_STANDARD: Byte = 0x00
        const val CLA_PAWTAG: Byte = 0x80.toByte()
        const val INS_READ_CHUNK: Byte = 0xB0.toByte()
        const val DEFAULT_CHUNK_SIZE = 200
        const val COMPAT_CHUNK_SIZE = 128
        const val MAX_PAYLOAD_BYTES = 4096

        val SW_OK: ByteArray = byteArrayOf(0x90.toByte(), 0x00)
        val SW_NOT_FOUND: ByteArray = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        val SW_WRONG_LENGTH: ByteArray = byteArrayOf(0x67.toByte(), 0x00)
        val SW_INS_NOT_SUPPORTED: ByteArray = byteArrayOf(0x6D.toByte(), 0x00)

        fun buildSelectAidApdu(): ByteArray =
            byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, PAWTAG_AID.size.toByte()) +
                PAWTAG_AID +
                byteArrayOf(0x00)

        fun buildReadChunkApdu(offset: Int, maxLen: Int = COMPAT_CHUNK_SIZE): ByteArray =
            byteArrayOf(
                CLA_PAWTAG,
                INS_READ_CHUNK,
                ((offset shr 8) and 0xFF).toByte(),
                (offset and 0xFF).toByte(),
                maxLen.coerceIn(1, 240).toByte(),
            )
    }
}
