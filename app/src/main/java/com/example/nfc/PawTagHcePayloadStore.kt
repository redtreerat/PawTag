package com.example.nfc

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.nio.charset.StandardCharsets

data class HceTransferEvent(
    val fursonaName: String,
    val bytesTransferred: Int,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Persists the active fursona's compact NFC payload so Android's HostApduService
 * can serve it reliably to nearby PawTag phones even across service restarts.
 */
object PawTagHcePayloadStore {
    private const val PREFS_NAME = "pawtag_hce_payload"
    private const val KEY_JSON = "active_sona_json"
    private const val KEY_NAME = "active_sona_name"
    private const val KEY_ENABLED = "broadcast_enabled"

    @Volatile
    private var cachedPayloadBytes: ByteArray? = null

    @Volatile
    private var cachedName: String = ""

    @Volatile
    private var cachedEnabled: Boolean = true

    private val _transferEvents = MutableSharedFlow<HceTransferEvent>(extraBufferCapacity = 4)
    val transferEvents: SharedFlow<HceTransferEvent> = _transferEvents.asSharedFlow()

    fun updateActivePayload(context: Context, fursonaName: String, jsonPayload: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (jsonPayload.isNullOrBlank()) {
            cachedPayloadBytes = null
            cachedName = ""
            prefs.edit().remove(KEY_JSON).remove(KEY_NAME).apply()
        } else {
            val bytes = jsonPayload.toByteArray(StandardCharsets.UTF_8)
            cachedPayloadBytes = bytes
            cachedName = fursonaName
            prefs.edit()
                .putString(KEY_JSON, jsonPayload)
                .putString(KEY_NAME, fursonaName)
                .apply()
        }
    }

    fun setBroadcastEnabled(context: Context, enabled: Boolean) {
        cachedEnabled = enabled
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun isBroadcastEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        cachedEnabled = prefs.getBoolean(KEY_ENABLED, true)
        return cachedEnabled
    }

    fun getPayloadBytes(context: Context): ByteArray? {
        cachedPayloadBytes?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_JSON, null) ?: return null
        cachedName = prefs.getString(KEY_NAME, "").orEmpty()
        return json.toByteArray(StandardCharsets.UTF_8).also { cachedPayloadBytes = it }
    }

    fun notifyTransferCompleted(context: Context, bytesTransferred: Int) {
        val name = cachedName.ifBlank {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_NAME, "Your Fursona").orEmpty()
        }
        _transferEvents.tryEmit(HceTransferEvent(fursonaName = name, bytesTransferred = bytesTransferred))
    }
}
