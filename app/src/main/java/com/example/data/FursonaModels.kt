package com.example.data

import android.net.Uri
import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray

/**
 * Firestore document model for `/users/{userId}/fursonas/{fursonaId}`.
 * Every property has a default value for Firestore reflection; no `is`-prefixed Booleans.
 */
@Keep
@IgnoreExtraProperties
data class CloudFursona(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val species: String = "",
    val pronouns: String = "",
    val tagline: String = "",
    val bio: String = "",
    val traits: List<String> = emptyList(),
    val telegramLink: String = "",
    val discordLink: String = "",
    val accentColorKey: String = "coral",
    val avatarUrl: String = "",
    val refImageUrls: List<String> = emptyList(),
    val active: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

/**
 * Firestore document model for `/users/{userId}/tagged/{taggedId}`.
 */
@Keep
@IgnoreExtraProperties
data class CloudTaggedFursona(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val species: String = "",
    val pronouns: String = "",
    val tagline: String = "",
    val bio: String = "",
    val traits: List<String> = emptyList(),
    val telegramLink: String = "",
    val discordLink: String = "",
    val accentColorKey: String = "teal",
    val avatarUrl: String = "",
    val refImageUrls: List<String> = emptyList(),
    val meetNote: String = "",
    val sourceMethod: String = TaggedFursonaEntity.SOURCE_NFC_TAG,
    val favorite: Boolean = false,
    val tagCount: Long = 1L,
    @ServerTimestamp val firstTaggedAt: Timestamp? = null,
    @ServerTimestamp val lastTaggedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

/**
 * Firestore document model for `/public_badges/{badgeId}` (non-PII exact-ID lookup on NFC tap).
 */
@Keep
@IgnoreExtraProperties
data class PublicBadge(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val species: String = "",
    val pronouns: String = "",
    val tagline: String = "",
    val bio: String = "",
    val traits: List<String> = emptyList(),
    val telegramLink: String = "",
    val discordLink: String = "",
    val accentColorKey: String = "coral",
    val avatarUrl: String = "",
    val refImageUrls: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

/**
 * Local Room entity & UI/Domain model for a user's fursona badge.
 */
@Entity(tableName = "my_fursonas")
data class MyFursonaEntity(
    @PrimaryKey val id: String,
    val name: String,
    val species: String,
    val pronouns: String = "",
    val tagline: String = "",
    val bio: String = "",
    val traitsCsv: String = "",
    val telegramLink: String = "",
    val discordLink: String = "",
    val accentColorKey: String = "coral",
    val avatarPath: String = "",
    val galleryPathsJson: String = "[]",
    val avatarUrl: String = "",
    val refImageUrlsJson: String = "[]",
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun traitsList(): List<String> =
        traitsCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun galleryPaths(): List<String> = parseStringJsonArray(galleryPathsJson)

    fun refImageUrls(): List<String> = ImageUrlHelper.sanitizeUrlList(parseStringJsonArray(refImageUrlsJson))
}

/**
 * Local Room entity & UI/Domain model for a tagged friend's fursona.
 */
@Entity(tableName = "tagged_fursonas")
data class TaggedFursonaEntity(
    @PrimaryKey val id: String,
    val name: String,
    val species: String,
    val pronouns: String = "",
    val tagline: String = "",
    val bio: String = "",
    val traitsCsv: String = "",
    val telegramLink: String = "",
    val discordLink: String = "",
    val accentColorKey: String = "teal",
    val localPhotoPath: String = "",
    val avatarUrl: String = "",
    val refImageUrlsJson: String = "[]",
    val meetNote: String = "",
    val sourceMethod: String = SOURCE_NFC_TAG,
    val isFavorite: Boolean = false,
    val tagCount: Int = 1,
    val firstTaggedAt: Long = System.currentTimeMillis(),
    val lastTaggedAt: Long = System.currentTimeMillis(),
) {
    fun traitsList(): List<String> =
        traitsCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun refImageUrls(): List<String> = ImageUrlHelper.sanitizeUrlList(parseStringJsonArray(refImageUrlsJson))

    companion object {
        const val SOURCE_NFC_TAG = "NFC_TAG"
        const val SOURCE_NFC_PHONE = "NFC_PHONE"
        const val SOURCE_LINK_IMPORT = "LINK_IMPORT"
        val ALLOWED_SOURCES = setOf(SOURCE_NFC_TAG, SOURCE_NFC_PHONE, SOURCE_LINK_IMPORT)
    }
}

fun CloudFursona.toDomain(avatarPath: String, galleryPaths: List<String>): MyFursonaEntity =
    MyFursonaEntity(
        id = id,
        name = name,
        species = species,
        pronouns = pronouns,
        tagline = tagline,
        bio = bio,
        traitsCsv = traits.joinToString(","),
        telegramLink = telegramLink,
        discordLink = discordLink,
        accentColorKey = accentColorKey.ifBlank { "coral" },
        avatarPath = avatarPath,
        galleryPathsJson = encodeStringJsonArray(galleryPaths),
        avatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(avatarUrl),
        refImageUrlsJson = encodeStringJsonArray(ImageUrlHelper.sanitizeUrlList(refImageUrls)),
        isActive = active,
        updatedAt = (updatedAt ?: createdAt ?: Timestamp.now()).toDate().time,
    )

fun CloudTaggedFursona.toDomain(localPhotoPath: String): TaggedFursonaEntity {
    val firstMs = (firstTaggedAt ?: lastTaggedAt ?: updatedAt ?: Timestamp.now()).toDate().time
    val lastMs = (lastTaggedAt ?: updatedAt ?: firstTaggedAt ?: Timestamp.now()).toDate().time
    return TaggedFursonaEntity(
        id = id,
        name = name,
        species = species,
        pronouns = pronouns,
        tagline = tagline,
        bio = bio,
        traitsCsv = traits.joinToString(","),
        telegramLink = telegramLink,
        discordLink = discordLink,
        accentColorKey = accentColorKey.ifBlank { "teal" },
        localPhotoPath = localPhotoPath,
        avatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(avatarUrl),
        refImageUrlsJson = encodeStringJsonArray(ImageUrlHelper.sanitizeUrlList(refImageUrls)),
        meetNote = meetNote,
        sourceMethod = if (sourceMethod in TaggedFursonaEntity.ALLOWED_SOURCES) {
            sourceMethod
        } else {
            TaggedFursonaEntity.SOURCE_NFC_TAG
        },
        isFavorite = favorite,
        tagCount = tagCount.toInt().coerceAtLeast(1),
        firstTaggedAt = firstMs,
        lastTaggedAt = lastMs,
    )
}

fun encodeStringJsonArray(items: List<String>): String {
    val array = JSONArray()
    items.forEach { array.put(it) }
    return array.toString()
}

fun parseStringJsonArray(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val item = array.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }.getOrDefault(emptyList())
}

object FursonaPresets {
    val speciesSuggestions = listOf(
        "Red Fox",
        "Wolf",
        "Dragon",
        "Protogen",
        "Domestic Cat",
        "Dutch Angel Dragon",
        "Sergal",
        "Snow Leopard",
        "Otter",
        "Deer",
        "Husky",
        "Coyote",
    )

    val traitSuggestions = listOf(
        "Fursuiter",
        "Artist",
        "Hugs OK",
        "Photos OK",
        "Boops Welcome",
        "Musician",
        "Gamer",
        "Con Regular",
        "Shy at First",
        "Sticker Trader",
    )
}

/**
 * Strictly normalizes and validates Telegram & Discord handles/URLs so untrusted NFC
 * payloads can only ever open safe HTTPS links on official Telegram or Discord domains.
 */
object SocialLinkHelper {
    private val safeTelegramHandleRegex = Regex("^[A-Za-z0-9_]{3,64}$")
    private val safeTelegramHosts = setOf("t.me", "www.t.me", "telegram.me", "www.telegram.me")
    private val safeDiscordHosts = setOf(
        "discord.gg",
        "www.discord.gg",
        "discord.com",
        "www.discord.com",
        "discordapp.com",
        "www.discordapp.com",
    )

    fun displayTelegram(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
        val host = uri?.host?.lowercase()
        if (host in safeTelegramHosts) {
            val seg = uri?.pathSegments?.firstOrNull().orEmpty()
            return if (seg.isNotEmpty() && !seg.startsWith("+")) "@$seg" else trimmed
        }
        val clean = trimmed.removePrefix("@")
        return if (safeTelegramHandleRegex.matches(clean)) "@$clean" else trimmed
    }

    fun resolveTelegramLaunchUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
            val host = uri.host?.lowercase() ?: return null
            if (host in safeTelegramHosts) {
                return uri.buildUpon().scheme("https").build().toString()
            }
            return null
        }
        val stripped = trimmed
            .removePrefix("t.me/")
            .removePrefix("telegram.me/")
            .removePrefix("@")
            .trim()
        return if (safeTelegramHandleRegex.matches(stripped)) {
            "https://t.me/$stripped"
        } else {
            null
        }
    }

    fun displayDiscord(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
    }

    fun resolveDiscordLaunchUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("discord.gg/", ignoreCase = true) -> "https://$trimmed"
            trimmed.startsWith("discord.com/", ignoreCase = true) -> "https://$trimmed"
            else -> return null
        }
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        return if (host in safeDiscordHosts) uri.toString() else null
    }
}

/**
 * Validates and sanitizes remote image URLs received from user input or untrusted NFC tags.
 * Enforces HTTPS-only public hosts (blocks http, file, content, javascript, data, credentials,
 * loopback, and private/link-local IP ranges).
 */
object ImageUrlHelper {
    const val MAX_URL_LENGTH = 300
    const val MAX_REF_URLS = 4

    fun isValidHttpsImageUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isEmpty() || !host.contains('.')) return false
        if (isBlockedHost(host)) return false
        return true
    }

    fun sanitizeHttpsImageUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (isValidHttpsImageUrl(trimmed)) trimmed else ""
    }

    fun sanitizeUrlList(urls: List<String>, maxCount: Int = MAX_REF_URLS): List<String> =
        urls.mapNotNull { candidate ->
            sanitizeHttpsImageUrl(candidate).takeIf { it.isNotEmpty() }
        }.distinct().take(maxCount)

    private fun isBlockedHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
        if (host.startsWith("[") || host.contains(':')) return true
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { part -> part.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true
        }
        return false
    }
}
