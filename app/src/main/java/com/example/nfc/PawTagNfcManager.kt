package com.example.nfc

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.CardEmulation
import android.nfc.tech.IsoDep
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.nfc.tech.NfcA
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.example.data.MyFursonaEntity
import com.example.data.TaggedFursonaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

enum class NfcHardwareStatus {
    READY,
    DISABLED,
    UNAVAILABLE,
}

enum class NfcMode {
    SCAN,
    BROADCAST,
    WRITE_TAG,
}

sealed interface NfcOperationOutcome {
    data class Tagged(
        val payload: SharedSonaPayload,
        val sourceMethod: String,
    ) : NfcOperationOutcome

    data class TagWritten(
        val fursonaName: String,
        val bytesWritten: Int,
        val maxTagBytes: Int,
    ) : NfcOperationOutcome

    data class Error(val message: String) : NfcOperationOutcome
}

object PawTagNfcManager {

    private const val PRESENCE_CHECK_DELAY_MS = 3000
    private const val RF_SETTLE_DELAY_MS = 35L
    private const val RETRY_DELAY_MS = 40L
    private const val ISO_DEP_TIMEOUT_MS = 5000
    private const val NFC_A_TIMEOUT_MS = 2000
    private const val POST_SUCCESS_COOLDOWN_MS = 1500L
    private const val MAX_TYPE4_NDEF_BYTES = 8192

    private val TYPE4_SELECT_NDEF_APP = byteArrayOf(
        0x00, 0xA4.toByte(), 0x04, 0x00, 0x07,
        0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01,
        0x00,
    )
    private val TYPE4_SELECT_NDEF_FILE = byteArrayOf(
        0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02,
        0xE1.toByte(), 0x04,
    )
    private val TYPE4_READ_NDEF_LEN = byteArrayOf(
        0x00, 0xB0.toByte(), 0x00, 0x00, 0x02,
    )

    private val isProcessingTag = AtomicBoolean(false)

    @Volatile
    private var lastSuccessfulScanAtMs: Long = 0L

    fun checkHardwareStatus(context: Context): NfcHardwareStatus {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcHardwareStatus.UNAVAILABLE
        return if (adapter.isEnabled) NfcHardwareStatus.READY else NfcHardwareStatus.DISABLED
    }

    /**
     * Configures the NFC hardware for the active PawTag NFC Hub mode with full compatibility
     * across both older Android NFC controllers (e.g., Pixel 2 XL / Android 11 PN80T) and modern
     * Android 15+ devices.
     */
    fun configureNfcSession(
        activity: Activity,
        mode: NfcMode,
        fursonaForWrite: MyFursonaEntity?,
        compactWrite: Boolean,
        onOutcome: (NfcOperationOutcome) -> Unit,
    ) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        if (!adapter.isEnabled) return

        // Clear any passive foreground dispatch before switching mode
        runCatching { adapter.disableForegroundDispatch(activity) }

        if (mode == NfcMode.BROADCAST) {
            // Stop active reader polling and prioritize PawTag HCE so older receivers can read us
            // cleanly without losing RF field arbitration against a stronger modern phone.
            runCatching { adapter.disableReaderMode(activity) }
            PawTagHcePayloadStore.setBroadcastEnabled(activity, enabled = true)
            setPreferredHceService(activity, adapter, enabled = true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                runCatching {
                    adapter.setDiscoveryTechnology(
                        activity,
                        NfcAdapter.FLAG_READER_DISABLE,
                        NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_A or NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_B,
                    )
                }
            }
            return
        }

        // SCAN or WRITE_TAG: disable local HCE while actively reading/writing so this phone
        // never attempts to answer as a card during a tap.
        PawTagHcePayloadStore.setBroadcastEnabled(activity, enabled = false)
        setPreferredHceService(activity, adapter, enabled = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter.resetDiscoveryTechnology(activity) }
        }

        // CRITICAL for older Android devices (Pixel 2 XL / Android 8-11 PN80T):
        // FLAG_READER_SKIP_NDEF_CHECK prevents libnfc-nci from sending an automatic SELECT NDEF
        // AID before onTagDiscovered, which otherwise causes HCE routing failures / TagLostException.
        // We keep NDEF check enabled in WRITE_TAG mode so Ndef / NdefFormatable attach natively.
        val baseFlags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V
        val flags = if (mode == NfcMode.SCAN) {
            baseFlags or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        } else {
            baseFlags
        }

        // Extend presence check delay so older NFC controllers do not abort mid-transfer ISO-DEP APDUs.
        val extras = Bundle().apply {
            putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, PRESENCE_CHECK_DELAY_MS)
        }

        val callback = NfcAdapter.ReaderCallback { tag ->
            if (mode == NfcMode.SCAN) {
                val elapsed = SystemClock.elapsedRealtime() - lastSuccessfulScanAtMs
                if (elapsed in 0 until POST_SUCCESS_COOLDOWN_MS) {
                    return@ReaderCallback
                }
            }
            if (!isProcessingTag.compareAndSet(false, true)) {
                return@ReaderCallback
            }
            try {
                val outcome = when (mode) {
                    NfcMode.SCAN -> readTagOrPhone(tag)
                    NfcMode.WRITE_TAG -> {
                        val sona = fursonaForWrite
                        if (sona == null) {
                            NfcOperationOutcome.Error("Create a fursona card before writing an NFC tag.")
                        } else {
                            writeFursonaToTag(tag, sona, activity.packageName, compactWrite)
                        }
                    }
                    NfcMode.BROADCAST -> return@ReaderCallback
                }
                if (outcome is NfcOperationOutcome.Tagged) {
                    lastSuccessfulScanAtMs = SystemClock.elapsedRealtime()
                }
                activity.runOnUiThread { onOutcome(outcome) }
            } finally {
                isProcessingTag.set(false)
            }
        }

        val readerEnabled = runCatching {
            adapter.enableReaderMode(activity, callback, flags, extras)
            true
        }.getOrDefault(false)

        // Fallback to foreground dispatch if a legacy ROM rejects enableReaderMode
        if (!readerEnabled) {
            enableForegroundDispatchInternal(activity, adapter)
        }
    }

    /**
     * Enables lightweight foreground dispatch when on non-NFC tabs so tapping a physical
     * PawTag sticker or phone still routes into the app while allowing HCE broadcast.
     */
    fun enablePassiveForegroundDispatch(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        if (!adapter.isEnabled) return
        runCatching { adapter.disableReaderMode(activity) }
        setPreferredHceService(activity, adapter, enabled = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter.resetDiscoveryTechnology(activity) }
        }
        PawTagHcePayloadStore.setBroadcastEnabled(activity, enabled = true)
        enableForegroundDispatchInternal(activity, adapter)
    }

    /**
     * Releases all active NFC reader/listen overrides when the activity pauses or disposes,
     * restoring HCE broadcast readiness for background tapping.
     */
    fun teardownNfcSession(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        runCatching { adapter.disableReaderMode(activity) }
        runCatching { adapter.disableForegroundDispatch(activity) }
        setPreferredHceService(activity, adapter, enabled = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter.resetDiscoveryTechnology(activity) }
        }
        PawTagHcePayloadStore.setBroadcastEnabled(activity, enabled = true)
    }

    suspend fun handleIncomingIntent(intent: Intent?): NfcOperationOutcome? {
        if (intent == null) return null
        val action = intent.action ?: return null

        // 1. Deep link pawtag://sona?d=...
        if (action == Intent.ACTION_VIEW) {
            val dataUri = intent.data?.toString() ?: return null
            if (dataUri.startsWith("${PawTagPayloadCodec.DEEP_LINK_SCHEME}://", ignoreCase = true)) {
                return PawTagPayloadCodec.decodeFromDeepLink(dataUri).fold(
                    onSuccess = { NfcOperationOutcome.Tagged(it, TaggedFursonaEntity.SOURCE_LINK_IMPORT) },
                    onFailure = { NfcOperationOutcome.Error(it.message ?: "Invalid PawTag link.") },
                )
            }
            return null
        }

        // 2. NFC intents (NDEF, TECH, or TAG discovered via system dispatch or foreground dispatch)
        if (action == NfcAdapter.ACTION_NDEF_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED ||
            action == NfcAdapter.ACTION_TAG_DISCOVERED
        ) {
            val rawMessages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            }
            val firstMsg = rawMessages?.firstOrNull() as? NdefMessage
            if (firstMsg != null) {
                val decoded = PawTagPayloadCodec.decodeFromNdefMessage(firstMsg)
                if (decoded.isSuccess) {
                    return NfcOperationOutcome.Tagged(
                        payload = decoded.getOrThrow(),
                        sourceMethod = TaggedFursonaEntity.SOURCE_NFC_TAG,
                    )
                }
            }

            // Fallback: read directly from EXTRA_TAG (crucial on older Android versions & HCE taps)
            val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            if (tag != null) {
                return withContext(Dispatchers.IO) {
                    readTagOrPhone(tag)
                }
            }

            if (firstMsg != null) {
                return NfcOperationOutcome.Error("Unrecognized NFC tag.")
            }
        }

        return null
    }

    private fun enableForegroundDispatchInternal(activity: Activity, adapter: NfcAdapter) {
        runCatching {
            val explicitIntent = Intent(activity, activity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getActivity(activity, 0, explicitIntent, piFlags)
            adapter.enableForegroundDispatch(activity, pendingIntent, null, null)
        }
    }

    private fun setPreferredHceService(
        activity: Activity,
        adapter: NfcAdapter,
        enabled: Boolean,
    ) {
        runCatching {
            val cardEmulation = CardEmulation.getInstance(adapter)
            if (enabled) {
                cardEmulation.setPreferredService(
                    activity,
                    ComponentName(activity, PawTagHostApduService::class.java),
                )
            } else {
                cardEmulation.unsetPreferredService(activity)
            }
        }
    }

    private fun readTagOrPhone(tag: Tag): NfcOperationOutcome {
        var isoDepError: NfcOperationOutcome.Error? = null

        // 1. ISO-DEP first: handles PawTag HCE phones AND NFC Forum Type 4 Tags even when
        // FLAG_READER_SKIP_NDEF_CHECK is active.
        val isoDep = IsoDep.get(tag)
        if (isoDep != null) {
            when (val result = readFromIsoDep(isoDep)) {
                is NfcOperationOutcome.Tagged -> return result
                is NfcOperationOutcome.Error -> isoDepError = result
                else -> Unit
            }
        }

        // 2. Standard Android Ndef tech (attached when FLAG_READER_SKIP_NDEF_CHECK is off)
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            val ndefMsg = readFromNdefTech(ndef)
            if (ndefMsg != null) {
                val decoded = PawTagPayloadCodec.decodeFromNdefMessage(ndefMsg)
                if (decoded.isSuccess) {
                    return NfcOperationOutcome.Tagged(
                        payload = decoded.getOrThrow(),
                        sourceMethod = TaggedFursonaEntity.SOURCE_NFC_TAG,
                    )
                }
            }
        }

        // 3. Raw NFC Forum Type 2 (NTAG213/215/216, MIFARE Ultralight) NDEF TLV reader.
        // Required when FLAG_READER_SKIP_NDEF_CHECK is enabled so physical badge stickers still scan!
        val nfcA = NfcA.get(tag)
        if (nfcA != null) {
            val type2Msg = readType2NdefMessage(nfcA)
            if (type2Msg != null) {
                val decoded = PawTagPayloadCodec.decodeFromNdefMessage(type2Msg)
                if (decoded.isSuccess) {
                    return NfcOperationOutcome.Tagged(
                        payload = decoded.getOrThrow(),
                        sourceMethod = TaggedFursonaEntity.SOURCE_NFC_TAG,
                    )
                }
            }
        }

        if (isoDepError != null) {
            return isoDepError
        }

        return NfcOperationOutcome.Error(
            "No PawTag fursona found on that tag or phone. Make sure your friend has Share Phone mode open or is using a programmed badge."
        )
    }

    private fun readFromNdefTech(ndef: Ndef): NdefMessage? {
        return try {
            ndef.connect()
            ndef.ndefMessage ?: ndef.cachedNdefMessage
        } catch (_: Exception) {
            runCatching { ndef.cachedNdefMessage }.getOrNull()
        } finally {
            runCatching { ndef.close() }
        }
    }

    private fun readFromIsoDep(isoDep: IsoDep): NfcOperationOutcome? {
        return try {
            isoDep.connect()
            isoDep.timeout = ISO_DEP_TIMEOUT_MS
            // Brief RF stabilization pause helps older PN80T controllers establish ISO-DEP cleanly
            SystemClock.sleep(RF_SETTLE_DELAY_MS)

            val safeChunkSize = (isoDep.maxTransceiveLength - 16)
                .coerceIn(48, PawTagHostApduService.COMPAT_CHUNK_SIZE)

            val selectResponse = transceiveWithSingleRetry(
                isoDep = isoDep,
                apdu = PawTagHostApduService.buildSelectAidApdu(),
            )

            if (selectResponse != null && isStatusOk(selectResponse) && selectResponse.size >= 4) {
                val totalLength = ((selectResponse[0].toInt() and 0xFF) shl 8) or
                    (selectResponse[1].toInt() and 0xFF)
                if (totalLength <= 0 || totalLength > PawTagHostApduService.MAX_PAYLOAD_BYTES) {
                    return NfcOperationOutcome.Error("Received an empty or oversized PawTag payload.")
                }

                val buffer = ByteArrayOutputStream(totalLength)
                var offset = 0
                while (offset < totalLength) {
                    val remaining = totalLength - offset
                    val chunkLen = remaining.coerceAtMost(safeChunkSize)
                    val response = transceiveWithSingleRetry(
                        isoDep = isoDep,
                        apdu = PawTagHostApduService.buildReadChunkApdu(offset, chunkLen),
                    )
                    if (response == null || !isStatusOk(response) || response.size <= 2) {
                        break
                    }
                    val dataLen = response.size - 2
                    buffer.write(response, 0, dataLen)
                    offset += dataLen
                }

                if (buffer.size() < totalLength) {
                    return NfcOperationOutcome.Error(
                        "Phone tap interrupted (${buffer.size()}/$totalLength bytes). Hold both phones steady together for ~1 second and try again."
                    )
                }

                val jsonStr = String(buffer.toByteArray(), StandardCharsets.UTF_8)
                return PawTagPayloadCodec.decodeFromJson(jsonStr).fold(
                    onSuccess = { NfcOperationOutcome.Tagged(it, TaggedFursonaEntity.SOURCE_NFC_PHONE) },
                    onFailure = { NfcOperationOutcome.Error(it.message ?: "Could not read phone badge.") },
                )
            }

            // Not a PawTag HCE phone: attempt NFC Forum Type 4 Tag NDEF read over the same ISO-DEP link
            val type4Msg = readType4NdefOverIsoDep(isoDep, safeChunkSize)
            if (type4Msg != null) {
                val decoded = PawTagPayloadCodec.decodeFromNdefMessage(type4Msg)
                if (decoded.isSuccess) {
                    return NfcOperationOutcome.Tagged(
                        payload = decoded.getOrThrow(),
                        sourceMethod = TaggedFursonaEntity.SOURCE_NFC_TAG,
                    )
                }
            }
            null
        } catch (_: Exception) {
            NfcOperationOutcome.Error(
                "Tap interrupted — hold the backs of both phones steady together for ~1 second and try again."
            )
        } finally {
            runCatching { isoDep.close() }
        }
    }

    private fun transceiveWithSingleRetry(isoDep: IsoDep, apdu: ByteArray): ByteArray? {
        return try {
            isoDep.transceive(apdu)
        } catch (_: Exception) {
            SystemClock.sleep(RETRY_DELAY_MS)
            try {
                if (!isoDep.isConnected) {
                    isoDep.connect()
                    isoDep.timeout = ISO_DEP_TIMEOUT_MS
                }
                isoDep.transceive(apdu)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun readType4NdefOverIsoDep(isoDep: IsoDep, chunkSize: Int): NdefMessage? {
        return runCatching {
            val appResp = isoDep.transceive(TYPE4_SELECT_NDEF_APP)
            if (!isStatusOk(appResp)) return null

            val fileResp = isoDep.transceive(TYPE4_SELECT_NDEF_FILE)
            if (!isStatusOk(fileResp)) return null

            val lenResp = isoDep.transceive(TYPE4_READ_NDEF_LEN)
            if (!isStatusOk(lenResp) || lenResp.size < 4) return null

            val ndefLength = ((lenResp[0].toInt() and 0xFF) shl 8) or (lenResp[1].toInt() and 0xFF)
            if (ndefLength <= 0 || ndefLength > MAX_TYPE4_NDEF_BYTES) return null

            val out = ByteArrayOutputStream(ndefLength)
            var fileOffset = 2 // NDEF message starts right after the 2-byte NLEN header
            var remaining = ndefLength
            while (remaining > 0) {
                val toRead = remaining.coerceAtMost(chunkSize)
                val readCmd = byteArrayOf(
                    0x00,
                    0xB0.toByte(),
                    ((fileOffset shr 8) and 0xFF).toByte(),
                    (fileOffset and 0xFF).toByte(),
                    toRead.toByte(),
                )
                val resp = isoDep.transceive(readCmd)
                if (!isStatusOk(resp) || resp.size <= 2) return null
                val dataLen = resp.size - 2
                out.write(resp, 0, dataLen)
                fileOffset += dataLen
                remaining -= dataLen
            }
            NdefMessage(out.toByteArray())
        }.getOrNull()
    }

    /**
     * Reads an NDEF message directly from NFC Forum Type 2 tags (NTAG213/215/216, MIFARE Ultralight)
     * via NfcA READ commands (0x30 <page>), used when FLAG_READER_SKIP_NDEF_CHECK is enabled.
     */
    private fun readType2NdefMessage(nfcA: NfcA): NdefMessage? {
        return try {
            nfcA.connect()
            nfcA.timeout = NFC_A_TIMEOUT_MS

            // Read Capability Container at page 3 (returns 16 bytes: pages 3..6)
            val ccAndInitial = nfcA.transceive(byteArrayOf(0x30, 0x03))
            if (ccAndInitial == null || ccAndInitial.size < 16) return null
            // Byte 0 of page 3 must be 0xE1 for an NDEF-formatted Type 2 tag
            if (ccAndInitial[0] != 0xE1.toByte()) return null

            val ccSizeBytes = ((ccAndInitial[2].toInt() and 0xFF) * 8).coerceIn(48, 2048)
            val memory = ByteArrayOutputStream(ccSizeBytes)
            // Pages 4..6 are already in ccAndInitial[4..15]
            memory.write(ccAndInitial, 4, 12)
            var nextPage = 7

            fun ensureBytes(required: Int): Boolean {
                while (memory.size() < required && memory.size() < ccSizeBytes && nextPage <= 248) {
                    val block = runCatching {
                        nfcA.transceive(byteArrayOf(0x30, nextPage.toByte()))
                    }.getOrNull() ?: return false
                    if (block.isEmpty()) return false
                    memory.write(block)
                    nextPage += (block.size / 4).coerceAtLeast(1)
                }
                return memory.size() >= required
            }

            // Walk Type 2 TLV blocks to locate NDEF Message TLV (0x03)
            var cursor = 0
            while (cursor < ccSizeBytes) {
                if (!ensureBytes(cursor + 1)) return null
                var snapshot = memory.toByteArray()
                val tlvType = snapshot[cursor].toInt() and 0xFF
                cursor++

                if (tlvType == 0x00) {
                    // NULL TLV (padding)
                    continue
                }
                if (tlvType == 0xFE) {
                    // Terminator TLV
                    return null
                }

                if (!ensureBytes(cursor + 1)) return null
                snapshot = memory.toByteArray()
                val firstLenByte = snapshot[cursor].toInt() and 0xFF
                cursor++

                val tlvLen = if (firstLenByte == 0xFF) {
                    if (!ensureBytes(cursor + 2)) return null
                    snapshot = memory.toByteArray()
                    val len16 = ((snapshot[cursor].toInt() and 0xFF) shl 8) or
                        (snapshot[cursor + 1].toInt() and 0xFF)
                    cursor += 2
                    len16
                } else {
                    firstLenByte
                }

                if (tlvType == 0x03 && tlvLen > 0) {
                    if (!ensureBytes(cursor + tlvLen)) return null
                    val finalMem = memory.toByteArray()
                    val ndefBytes = finalMem.copyOfRange(cursor, cursor + tlvLen)
                    return NdefMessage(ndefBytes)
                }

                // Skip non-NDEF TLV (e.g., Lock Control 0x01 or Memory Control 0x02)
                cursor += tlvLen
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { nfcA.close() }
        }
    }

    private fun writeFursonaToTag(
        tag: Tag,
        fursona: MyFursonaEntity,
        packageName: String,
        compact: Boolean,
    ): NfcOperationOutcome {
        val fullMessage = PawTagPayloadCodec.buildNdefMessage(
            fursona = fursona,
            packageName = packageName,
            compact = compact,
            includeAar = true,
        )
        val mimeOnlyMessage = PawTagPayloadCodec.buildNdefMessage(
            fursona = fursona,
            packageName = packageName,
            compact = compact,
            includeAar = false,
        )

        val ndef = Ndef.get(tag)
        if (ndef != null) {
            return runCatching {
                ndef.connect()
                if (!ndef.isWritable) {
                    ndef.close()
                    return NfcOperationOutcome.Error("This NFC tag is locked read-only.")
                }
                val maxSize = ndef.maxSize
                val messageToWrite = when {
                    fullMessage.toByteArray().size <= maxSize -> fullMessage
                    mimeOnlyMessage.toByteArray().size <= maxSize -> mimeOnlyMessage
                    else -> {
                        val needed = mimeOnlyMessage.toByteArray().size
                        ndef.close()
                        return NfcOperationOutcome.Error(
                            "Tag capacity is $maxSize bytes, but your card needs $needed bytes. Try enabling Compact Tag Mode or shortening your bio."
                        )
                    }
                }
                ndef.writeNdefMessage(messageToWrite)
                ndef.close()
                NfcOperationOutcome.TagWritten(
                    fursonaName = fursona.name,
                    bytesWritten = messageToWrite.toByteArray().size,
                    maxTagBytes = maxSize,
                )
            }.getOrElse { err ->
                runCatching { ndef.close() }
                NfcOperationOutcome.Error("Write failed: ${err.localizedMessage ?: "Hold tag steady and try again."}")
            }
        }

        val formatable = NdefFormatable.get(tag)
        if (formatable != null) {
            return runCatching {
                formatable.connect()
                formatable.format(fullMessage)
                formatable.close()
                NfcOperationOutcome.TagWritten(
                    fursonaName = fursona.name,
                    bytesWritten = fullMessage.toByteArray().size,
                    maxTagBytes = fullMessage.toByteArray().size,
                )
            }.getOrElse { err ->
                runCatching { formatable.close() }
                NfcOperationOutcome.Error("Unable to format NFC tag: ${err.localizedMessage ?: "Try an NDEF tag."}")
            }
        }

        return NfcOperationOutcome.Error("Unsupported tag type. Please use an NDEF-compatible tag (NTAG213/215/216).")
    }

    private fun isStatusOk(response: ByteArray): Boolean =
        response.size >= 2 &&
            response[response.size - 2] == 0x90.toByte() &&
            response[response.size - 1] == 0x00.toByte()
}
