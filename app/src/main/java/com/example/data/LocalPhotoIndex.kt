package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LocalPhotoState(
    val sonaAvatars: Map<String, String> = emptyMap(),
    val sonaGalleries: Map<String, List<String>> = emptyMap(),
    val taggedPhotos: Map<String, String> = emptyMap(),
)

/**
 * Lightweight on-device index mapping Firestore fursona/tagged IDs to app-internal Photo Picker
 * files so full-resolution photos never bloat Firestore's 1MB document limit.
 */
class LocalPhotoIndex(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<LocalPhotoState> = _state.asStateFlow()

    fun setSonaPhotos(fursonaId: String, avatarPath: String, galleryPaths: List<String>) {
        val current = _state.value
        val nextAvatars = current.sonaAvatars.toMutableMap().apply {
            if (avatarPath.isBlank()) remove(fursonaId) else put(fursonaId, avatarPath)
        }
        val cleanedGallery = galleryPaths.filter { it.isNotBlank() }.distinct()
        val nextGalleries = current.sonaGalleries.toMutableMap().apply {
            if (cleanedGallery.isEmpty()) remove(fursonaId) else put(fursonaId, cleanedGallery)
        }
        persist(current.copy(sonaAvatars = nextAvatars, sonaGalleries = nextGalleries))
    }

    fun removeSonaPhotos(fursonaId: String): List<String> {
        val current = _state.value
        val toDelete = buildList {
            current.sonaAvatars[fursonaId]?.let { add(it) }
            current.sonaGalleries[fursonaId]?.let { addAll(it) }
        }.distinct()
        persist(
            current.copy(
                sonaAvatars = current.sonaAvatars - fursonaId,
                sonaGalleries = current.sonaGalleries - fursonaId,
            )
        )
        return toDelete
    }

    fun setTaggedPhoto(taggedId: String, photoPath: String): String? {
        val current = _state.value
        val previous = current.taggedPhotos[taggedId]
        val next = current.taggedPhotos.toMutableMap().apply {
            if (photoPath.isBlank()) remove(taggedId) else put(taggedId, photoPath)
        }
        persist(current.copy(taggedPhotos = next))
        return previous?.takeIf { it != photoPath }
    }

    fun removeTaggedPhoto(taggedId: String): String? {
        val current = _state.value
        val previous = current.taggedPhotos[taggedId]
        persist(current.copy(taggedPhotos = current.taggedPhotos - taggedId))
        return previous
    }

    private fun persist(next: LocalPhotoState) {
        _state.value = next
        val root = JSONObject().apply {
            put("avatars", JSONObject(next.sonaAvatars))
            val galleriesJson = JSONObject()
            next.sonaGalleries.forEach { (id, list) ->
                galleriesJson.put(id, JSONArray(list))
            }
            put("galleries", galleriesJson)
            put("tagged", JSONObject(next.taggedPhotos))
        }
        prefs.edit().putString(KEY_INDEX, root.toString()).apply()
    }

    private fun load(): LocalPhotoState {
        val raw = prefs.getString(KEY_INDEX, null) ?: return LocalPhotoState()
        return runCatching {
            val root = JSONObject(raw)
            val avatarsObj = root.optJSONObject("avatars") ?: JSONObject()
            val avatars = buildMap {
                avatarsObj.keys().forEach { key ->
                    val path = avatarsObj.optString(key).trim()
                    if (path.isNotEmpty()) put(key, path)
                }
            }
            val galleriesObj = root.optJSONObject("galleries") ?: JSONObject()
            val galleries = buildMap {
                galleriesObj.keys().forEach { key ->
                    val arr = galleriesObj.optJSONArray(key) ?: JSONArray()
                    val paths = buildList {
                        for (i in 0 until arr.length()) {
                            val p = arr.optString(i).trim()
                            if (p.isNotEmpty()) add(p)
                        }
                    }
                    if (paths.isNotEmpty()) put(key, paths)
                }
            }
            val taggedObj = root.optJSONObject("tagged") ?: JSONObject()
            val tagged = buildMap {
                taggedObj.keys().forEach { key ->
                    val path = taggedObj.optString(key).trim()
                    if (path.isNotEmpty()) put(key, path)
                }
            }
            LocalPhotoState(sonaAvatars = avatars, sonaGalleries = galleries, taggedPhotos = tagged)
        }.getOrDefault(LocalPhotoState())
    }

    companion object {
        private const val PREFS_NAME = "pawtag_local_photos"
        private const val KEY_INDEX = "photo_index_v1"
    }
}
