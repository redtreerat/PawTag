package com.example.nfc

import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.util.Base64
import com.example.data.ImageUrlHelper
import com.example.data.MyFursonaEntity
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class SharedSonaPayload(
    val id: String,
    val name: String,
    val species: String,
    val pronouns: String,
    val tagline: String,
    val bio: String,
    val traits: List<String>,
    val telegramLink: String,
    val discordLink: String,
    val accentColorKey: String,
    val avatarUrl: String = "",
    val refImageUrls: List<String> = emptyList(),
)

object PawTagPayloadCodec {
    const val MIME_TYPE = "application/vnd.pawtag.sona"
    const val DEEP_LINK_SCHEME = "pawtag"
    const val DEEP_LINK_HOST = "sona"
    private const val PAYLOAD_VERSION = 1

    fun encodeToJson(fursona: MyFursonaEntity, compact: Boolean = false): String {
        val traits = fursona.traitsList().take(if (compact) 3 else 6)
        val safeAvatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(fursona.avatarUrl)
        val safeRefUrls = fursona.refImageUrls()
        val json = JSONObject().apply {
            put("v", PAYLOAD_VERSION)
            put("id", fursona.id.take(36))
            put("n", fursona.name.trim().take(40))
            put("sp", fursona.species.trim().take(36))
            if (fursona.pronouns.isNotBlank()) put("pr", fursona.pronouns.trim().take(24))
            if (fursona.tagline.isNotBlank()) {
                put("tl", fursona.tagline.trim().take(if (compact) 48 else 90))
            }
            if (!compact && fursona.bio.isNotBlank()) {
                put("b", fursona.bio.trim().take(260))
            }
            if (traits.isNotEmpty()) {
                put("tr", JSONArray(traits.map { it.take(24) }))
            }
            if (fursona.telegramLink.isNotBlank()) put("tg", fursona.telegramLink.trim().take(80))
            if (fursona.discordLink.isNotBlank()) put("dc", fursona.discordLink.trim().take(80))
            put("ac", fursona.accentColorKey.ifBlank { "coral" })
            if (safeAvatarUrl.isNotEmpty()) {
                put("av", safeAvatarUrl)
            }
            if (!compact && safeRefUrls.isNotEmpty()) {
                put("rf", JSONArray(safeRefUrls))
            }
        }
        return json.toString()
    }

    fun buildNdefMessage(
        fursona: MyFursonaEntity,
        packageName: String,
        compact: Boolean = false,
        includeAar: Boolean = true,
    ): NdefMessage {
        val payloadBytes = encodeToJson(fursona, compact).toByteArray(StandardCharsets.UTF_8)
        val mimeRecord = NdefRecord.createMime(MIME_TYPE, payloadBytes)
        return if (includeAar) {
            NdefMessage(arrayOf(mimeRecord, NdefRecord.createApplicationRecord(packageName)))
        } else {
            NdefMessage(arrayOf(mimeRecord))
        }
    }

    fun estimateNdefByteSize(
        fursona: MyFursonaEntity,
        packageName: String,
        compact: Boolean,
        includeAar: Boolean = true,
    ): Int = buildNdefMessage(fursona, packageName, compact, includeAar).toByteArray().size

    fun encodeToDeepLink(fursona: MyFursonaEntity): String {
        val bytes = encodeToJson(fursona, compact = false).toByteArray(StandardCharsets.UTF_8)
        val encoded = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "$DEEP_LINK_SCHEME://$DEEP_LINK_HOST?d=$encoded"
    }

    fun decodeFromJson(rawJson: String): Result<SharedSonaPayload> = runCatching {
        val json = JSONObject(rawJson.trim())
        val name = json.optString("n").trim()
        val species = json.optString("sp").trim()
        require(name.isNotEmpty()) { "Fursona payload is missing a name." }
        val rawId = json.optString("id").trim()
        val safeIdRegex = Regex("^[a-zA-Z0-9_\\-]{1,64}$")
        val resolvedId = if (safeIdRegex.matches(rawId)) {
            rawId
        } else {
            stableFingerprint("$rawId|$name|$species|${json.optString("tg")}|${json.optString("dc")}")
        }
        val traitsArray = json.optJSONArray("tr")
        val traits = buildList {
            if (traitsArray != null) {
                for (i in 0 until traitsArray.length()) {
                    val t = traitsArray.optString(i).trim()
                    if (t.isNotEmpty() && size < 6) add(t.take(24))
                }
            }
        }
        val safeAvatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(json.optString("av"))
        val refUrlsArray = json.optJSONArray("rf")
        val rawRefUrls = buildList {
            if (refUrlsArray != null) {
                for (i in 0 until refUrlsArray.length()) {
                    add(refUrlsArray.optString(i))
                }
            }
        }
        val safeRefUrls = ImageUrlHelper.sanitizeUrlList(rawRefUrls)
        SharedSonaPayload(
            id = resolvedId.take(64),
            name = name.take(40),
            species = species.ifEmpty { "Fursona" }.take(36),
            pronouns = json.optString("pr").trim().take(24),
            tagline = json.optString("tl").trim().take(90),
            bio = json.optString("b").trim().take(320),
            traits = traits,
            telegramLink = json.optString("tg").trim().take(80),
            discordLink = json.optString("dc").trim().take(80),
            accentColorKey = json.optString("ac").trim().ifEmpty { "teal" }.take(24),
            avatarUrl = safeAvatarUrl,
            refImageUrls = safeRefUrls,
        )
    }

    fun decodeFromDeepLink(rawLink: String): Result<SharedSonaPayload> = runCatching {
        val trimmed = rawLink.trim()
        if (trimmed.startsWith("{")) {
            return decodeFromJson(trimmed)
        }
        val uri = Uri.parse(trimmed)
        require(uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true)) {
            "Expected a pawtag:// link."
        }
        val encoded = uri.getQueryParameter("d")
            ?: error("PawTag link is missing encoded fursona data.")
        val decodedBytes = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val jsonStr = String(decodedBytes, StandardCharsets.UTF_8)
        decodeFromJson(jsonStr).getOrThrow()
    }

    fun decodeFromNdefMessage(message: NdefMessage): Result<SharedSonaPayload> {
        val records = message.records
        // 1. Prefer native PawTag MIME record
        records.firstOrNull { record ->
            record.tnf == NdefRecord.TNF_MIME_MEDIA &&
                String(record.type, StandardCharsets.US_ASCII).equals(MIME_TYPE, ignoreCase = true)
        }?.let { record ->
            val raw = String(record.payload, StandardCharsets.UTF_8)
            return decodeFromJson(raw)
        }

        // 2. Check pawtag:// URI or Telegram/Discord social URI record
        records.forEach { record ->
            val uri = record.toUri()
            if (uri != null) {
                val uriStr = uri.toString()
                if (uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true)) {
                    return decodeFromDeepLink(uriStr)
                }
                val host = uri.host?.lowercase().orEmpty()
                if (host.contains("t.me") || host.contains("telegram.me")) {
                    val handle = uri.pathSegments.firstOrNull().orEmpty().ifEmpty { "Telegram Friend" }
                    return Result.success(
                        SharedSonaPayload(
                            id = stableFingerprint("tg:$uriStr"),
                            name = handle,
                            species = "NFC Tag Friend",
                            pronouns = "",
                            tagline = "Tagged from Telegram NFC tag",
                            bio = "",
                            traits = listOf("NFC Tag"),
                            telegramLink = uriStr,
                            discordLink = "",
                            accentColorKey = "arctic",
                        )
                    )
                }
                if (host.contains("discord.gg") || host.contains("discord.com")) {
                    return Result.success(
                        SharedSonaPayload(
                            id = stableFingerprint("dc:$uriStr"),
                            name = "Discord Friend",
                            species = "NFC Tag Friend",
                            pronouns = "",
                            tagline = "Tagged from Discord NFC tag",
                            bio = "",
                            traits = listOf("NFC Tag"),
                            telegramLink = "",
                            discordLink = uriStr,
                            accentColorKey = "lavender",
                        )
                    )
                }
            }
        }

        // 3. Fallback: RTD_TEXT record containing PawTag JSON or pawtag:// link
        records.firstOrNull {
            it.tnf == NdefRecord.TNF_WELL_KNOWN && it.type.contentEquals(NdefRecord.RTD_TEXT)
        }?.let { record ->
            val payload = record.payload
            if (payload.isNotEmpty()) {
                val langLen = payload[0].toInt() and 0x3F
                if (payload.size > langLen + 1) {
                    val encoding = if ((payload[0].toInt() and 0x80) == 0) StandardCharsets.UTF_8 else StandardCharsets.UTF_16
                    val text = String(payload, langLen + 1, payload.size - langLen - 1, encoding).trim()
                    if (text.startsWith("{")) return decodeFromJson(text)
                    if (text.startsWith("$DEEP_LINK_SCHEME://", ignoreCase = true)) return decodeFromDeepLink(text)
                }
            }
        }

        return Result.failure(IllegalArgumentException("This NFC tag does not contain a PawTag fursona card."))
    }

    private fun stableFingerprint(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(StandardCharsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
