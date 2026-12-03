package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.nfc.PawTagHcePayloadStore
import com.example.nfc.PawTagPayloadCodec
import com.example.nfc.SharedSonaPayload
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class TagSaveResult(
    val entity: TaggedFursonaEntity,
    val isRepeatTag: Boolean,
)

/**
 * Dual-mode repository:
 * - When `userId == null`: operates 100% locally via Room SQLite (zero Firestore calls, no Google account required).
 * - When `userId != null`: operates against Firebase Firestore using the named database (`R.string.firestore_database_id`)
 *   and strictly enforces authenticated Google user ownership via `requireUserId(userId)`.
 */
class PawTagRepository(
    private val context: Context,
    private val dao: PawTagDao,
    private val db: FirebaseFirestore,
    private val photoStorage: PhotoStorageManager,
    private val photoIndex: LocalPhotoIndex,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        dao = PawTagDatabase.getInstance(context.applicationContext).pawTagDao(),
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        photoStorage = PhotoStorageManager(context.applicationContext),
        photoIndex = LocalPhotoIndex(context.applicationContext),
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        if (uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user Firestore operation.")
        }
        return uid
    }

    private fun fursonasCollection(userId: String) =
        db.collection("users").document(userId).collection("fursonas")

    private fun taggedCollection(userId: String) =
        db.collection("users").document(userId).collection("tagged")

    private fun publicBadgesCollection() = db.collection("public_badges")

    fun observeMyFursonas(userId: String?): Flow<List<MyFursonaEntity>> {
        if (userId.isNullOrBlank()) {
            return combine(dao.observeMyFursonas(), photoIndex.state) { localList, photos ->
                localList.map { sona ->
                    val avatar = photos.sonaAvatars[sona.id]?.takeIf { it.isNotBlank() } ?: sona.avatarPath
                    val gallery = photos.sonaGalleries[sona.id]?.takeIf { it.isNotEmpty() } ?: sona.galleryPaths()
                    sona.copy(
                        avatarPath = avatar,
                        galleryPathsJson = encodeStringJsonArray(gallery),
                    )
                }
            }
        }

        val path = "users/$userId/fursonas"
        val cloudFlow = fursonasCollection(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudFursona::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedWith(
                    compareByDescending<CloudFursona> { it.active }
                        .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }

        return combine(cloudFlow, photoIndex.state) { cloudList, photos ->
            cloudList.map { cloud ->
                cloud.toDomain(
                    avatarPath = photos.sonaAvatars[cloud.id].orEmpty(),
                    galleryPaths = photos.sonaGalleries[cloud.id].orEmpty(),
                )
            }
        }
    }

    fun observeTaggedFursonas(userId: String?): Flow<List<TaggedFursonaEntity>> {
        if (userId.isNullOrBlank()) {
            return combine(dao.observeTaggedFursonas(), photoIndex.state) { localList, photos ->
                localList.map { item ->
                    val photo = photos.taggedPhotos[item.id]?.takeIf { it.isNotBlank() } ?: item.localPhotoPath
                    item.copy(localPhotoPath = photo)
                }
            }
        }

        val path = "users/$userId/tagged"
        val cloudFlow = taggedCollection(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudTaggedFursona::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.lastTaggedAt ?: it.firstTaggedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }

        return combine(cloudFlow, photoIndex.state) { cloudList, photos ->
            cloudList.map { cloud ->
                cloud.toDomain(localPhotoPath = photos.taggedPhotos[cloud.id].orEmpty())
            }
        }
    }

    fun observeTaggedById(userId: String?, taggedId: String): Flow<TaggedFursonaEntity?> {
        if (userId.isNullOrBlank()) {
            return combine(dao.observeTaggedById(taggedId), photoIndex.state) { item, photos ->
                item?.let {
                    val photo = photos.taggedPhotos[it.id]?.takeIf { p -> p.isNotBlank() } ?: it.localPhotoPath
                    it.copy(localPhotoPath = photo)
                }
            }
        }

        val path = "users/$userId/tagged/$taggedId"
        val docFlow = taggedCollection(userId).document(taggedId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(
                    CloudTaggedFursona::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, path)
                }
                throw error
            }

        return combine(docFlow, photoIndex.state) { cloud, photos ->
            cloud?.toDomain(localPhotoPath = photos.taggedPhotos[cloud.id].orEmpty())
        }
    }

    suspend fun getMyFursonaById(userId: String?, fursonaId: String): MyFursonaEntity? {
        if (userId.isNullOrBlank()) {
            val local = dao.getMyFursonaById(fursonaId) ?: return null
            val photos = photoIndex.state.value
            val avatar = photos.sonaAvatars[local.id]?.takeIf { it.isNotBlank() } ?: local.avatarPath
            val gallery = photos.sonaGalleries[local.id]?.takeIf { it.isNotEmpty() } ?: local.galleryPaths()
            return local.copy(avatarPath = avatar, galleryPathsJson = encodeStringJsonArray(gallery))
        }

        val path = "users/$userId/fursonas/$fursonaId"
        return try {
            val uid = requireUserId(userId)
            val snap = fursonasCollection(uid).document(fursonaId).get().await()
            val cloud = snap.toObject(
                CloudFursona::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: return null
            val photos = photoIndex.state.value
            cloud.toDomain(
                avatarPath = photos.sonaAvatars[cloud.id].orEmpty(),
                galleryPaths = photos.sonaGalleries[cloud.id].orEmpty(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    fun syncActiveHcePayload(active: MyFursonaEntity?) {
        if (active == null) {
            PawTagHcePayloadStore.updateActivePayload(context, "", null)
        } else {
            PawTagHcePayloadStore.updateActivePayload(
                context = context,
                fursonaName = active.name,
                jsonPayload = PawTagPayloadCodec.encodeToJson(active, compact = false),
            )
        }
    }

    /**
     * One-time upload of local Room fursonas & tagged friends to Firestore when a user
     * opts in to Google Sign-In Cloud Sync. Skips documents that already exist in cloud.
     */
    suspend fun uploadLocalRecordsToCloud(userId: String): Result<Int> {
        val basePath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val localFursonas = dao.getAllMyFursonasOnce()
            val localTagged = dao.getAllTaggedFursonasOnce()
            if (localFursonas.isEmpty() && localTagged.isEmpty()) {
                return Result.success(0)
            }

            var uploadedCount = 0

            for (sona in localFursonas) {
                val docId = sona.id.takeIf { SAFE_ID_REGEX.matches(it) }
                    ?: UUID.nameUUIDFromBytes(sona.id.toByteArray()).toString()
                val fursonaRef = fursonasCollection(uid).document(docId)
                if (!fursonaRef.get().await().exists()) {
                    val sanitizedName = sona.name.trim().take(40).ifBlank { "Fursona" }
                    val sanitizedSpecies = sona.species.trim().take(36).ifBlank { "Fursona" }
                    val sanitizedPronouns = sona.pronouns.trim().take(24)
                    val sanitizedTagline = sona.tagline.trim().take(90)
                    val sanitizedBio = sona.bio.trim().take(260)
                    val sanitizedTraits = sona.traitsList().map { it.take(24) }.take(6)
                    val sanitizedTelegram = sona.telegramLink.trim().take(80)
                    val sanitizedDiscord = sona.discordLink.trim().take(80)
                    val sanitizedAccent = sona.accentColorKey.trim().ifBlank { "coral" }.take(24)
                    val sanitizedAvatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(sona.avatarUrl)
                    val sanitizedRefUrls = sona.refImageUrls()

                    val batch = db.batch()
                    batch.set(
                        fursonaRef,
                        mapOf(
                            "userId" to uid,
                            "name" to sanitizedName,
                            "species" to sanitizedSpecies,
                            "pronouns" to sanitizedPronouns,
                            "tagline" to sanitizedTagline,
                            "bio" to sanitizedBio,
                            "traits" to sanitizedTraits,
                            "telegramLink" to sanitizedTelegram,
                            "discordLink" to sanitizedDiscord,
                            "accentColorKey" to sanitizedAccent,
                            "avatarUrl" to sanitizedAvatarUrl,
                            "refImageUrls" to sanitizedRefUrls,
                            "active" to sona.isActive,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    val publicRef = publicBadgesCollection().document(docId)
                    val publicExists = runCatching { publicRef.get().await().exists() }.getOrDefault(false)
                    if (!publicExists) {
                        batch.set(
                            publicRef,
                            mapOf(
                                "ownerId" to uid,
                                "name" to sanitizedName,
                                "species" to sanitizedSpecies,
                                "pronouns" to sanitizedPronouns,
                                "tagline" to sanitizedTagline,
                                "bio" to sanitizedBio,
                                "traits" to sanitizedTraits,
                                "telegramLink" to sanitizedTelegram,
                                "discordLink" to sanitizedDiscord,
                                "accentColorKey" to sanitizedAccent,
                                "avatarUrl" to sanitizedAvatarUrl,
                                "refImageUrls" to sanitizedRefUrls,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                    batch.commit().await()
                    photoIndex.setSonaPhotos(docId, sona.avatarPath, sona.galleryPaths())
                    uploadedCount++
                }
            }

            for (tagged in localTagged) {
                val docId = tagged.id.takeIf { SAFE_ID_REGEX.matches(it) }
                    ?: UUID.nameUUIDFromBytes(tagged.id.toByteArray()).toString()
                val taggedRef = taggedCollection(uid).document(docId)
                if (!taggedRef.get().await().exists()) {
                    val safeSource = if (tagged.sourceMethod in TaggedFursonaEntity.ALLOWED_SOURCES) {
                        tagged.sourceMethod
                    } else {
                        TaggedFursonaEntity.SOURCE_NFC_TAG
                    }
                    taggedRef.set(
                        mapOf(
                            "userId" to uid,
                            "name" to tagged.name.trim().take(40).ifBlank { "Fursona" },
                            "species" to tagged.species.trim().take(36).ifBlank { "Fursona" },
                            "pronouns" to tagged.pronouns.trim().take(24),
                            "tagline" to tagged.tagline.trim().take(90),
                            "bio" to tagged.bio.trim().take(320),
                            "traits" to tagged.traitsList().map { it.take(24) }.take(6),
                            "telegramLink" to tagged.telegramLink.trim().take(80),
                            "discordLink" to tagged.discordLink.trim().take(80),
                            "accentColorKey" to tagged.accentColorKey.trim().ifBlank { "teal" }.take(24),
                            "avatarUrl" to ImageUrlHelper.sanitizeHttpsImageUrl(tagged.avatarUrl),
                            "refImageUrls" to tagged.refImageUrls(),
                            "meetNote" to tagged.meetNote.trim().take(300),
                            "sourceMethod" to safeSource,
                            "favorite" to tagged.isFavorite,
                            "tagCount" to tagged.tagCount.toLong().coerceIn(1L, 10000L),
                            "firstTaggedAt" to FieldValue.serverTimestamp(),
                            "lastTaggedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                    if (tagged.localPhotoPath.isNotBlank()) {
                        photoIndex.setTaggedPhoto(docId, tagged.localPhotoPath)
                    }
                    uploadedCount++
                }
            }

            Result.success(uploadedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun saveMyFursona(
        userId: String?,
        existingId: String?,
        name: String,
        species: String,
        pronouns: String,
        tagline: String,
        bio: String,
        traits: List<String>,
        telegramLink: String,
        discordLink: String,
        accentColorKey: String,
        avatarPath: String,
        galleryPaths: List<String>,
        avatarUrl: String,
        refImageUrls: List<String>,
        allCurrentFursonas: List<MyFursonaEntity>,
    ): Result<MyFursonaEntity> {
        val sanitizedName = name.trim().take(40)
        val sanitizedSpecies = species.trim().take(36)
        val sanitizedPronouns = pronouns.trim().take(24)
        val sanitizedTagline = tagline.trim().take(90)
        val sanitizedBio = bio.trim().take(260)
        val sanitizedTraits = traits.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(6)
        val sanitizedTelegram = telegramLink.trim().take(80)
        val sanitizedDiscord = discordLink.trim().take(80)
        val sanitizedAccent = accentColorKey.trim().ifBlank { "coral" }.take(24)
        val sanitizedAvatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(avatarUrl)
        val sanitizedRefUrls = ImageUrlHelper.sanitizeUrlList(refImageUrls)
        val docId = existingId?.takeIf { SAFE_ID_REGEX.matches(it) } ?: UUID.randomUUID().toString()

        val domain = MyFursonaEntity(
            id = docId,
            name = sanitizedName,
            species = sanitizedSpecies,
            pronouns = sanitizedPronouns,
            tagline = sanitizedTagline,
            bio = sanitizedBio,
            traitsCsv = sanitizedTraits.joinToString(","),
            telegramLink = sanitizedTelegram,
            discordLink = sanitizedDiscord,
            accentColorKey = sanitizedAccent,
            avatarPath = avatarPath,
            galleryPathsJson = encodeStringJsonArray(galleryPaths.distinct()),
            avatarUrl = sanitizedAvatarUrl,
            refImageUrlsJson = encodeStringJsonArray(sanitizedRefUrls),
            isActive = true,
            updatedAt = System.currentTimeMillis(),
        )

        if (userId.isNullOrBlank()) {
            return try {
                require(sanitizedName.isNotEmpty()) { "Fursona name is required." }
                require(sanitizedSpecies.isNotEmpty()) { "Species is required." }
                dao.clearAllActiveFlags()
                dao.upsertMyFursona(domain)
                photoIndex.setSonaPhotos(docId, avatarPath, galleryPaths)
                syncActiveHcePayload(domain)
                Result.success(domain)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val fursonaPath = "users/$userId/fursonas/$docId"
        val publicPath = "public_badges/$docId"
        return try {
            val uid = requireUserId(userId)
            require(sanitizedName.isNotEmpty()) { "Fursona name is required." }
            require(sanitizedSpecies.isNotEmpty()) { "Species is required." }

            val fursonaRef = fursonasCollection(uid).document(docId)
            val existingSnap = if (existingId != null) fursonaRef.get().await() else null
            val isUpdate = existingSnap != null && existingSnap.exists()

            val batch = db.batch()
            allCurrentFursonas
                .filter { it.id != docId && it.isActive }
                .forEach { other ->
                    batch.update(
                        fursonasCollection(uid).document(other.id),
                        mapOf(
                            "active" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }

            if (isUpdate) {
                batch.update(
                    fursonaRef,
                    mapOf(
                        "name" to sanitizedName,
                        "species" to sanitizedSpecies,
                        "pronouns" to sanitizedPronouns,
                        "tagline" to sanitizedTagline,
                        "bio" to sanitizedBio,
                        "traits" to sanitizedTraits,
                        "telegramLink" to sanitizedTelegram,
                        "discordLink" to sanitizedDiscord,
                        "accentColorKey" to sanitizedAccent,
                        "avatarUrl" to sanitizedAvatarUrl,
                        "refImageUrls" to sanitizedRefUrls,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    fursonaRef,
                    mapOf(
                        "userId" to uid,
                        "name" to sanitizedName,
                        "species" to sanitizedSpecies,
                        "pronouns" to sanitizedPronouns,
                        "tagline" to sanitizedTagline,
                        "bio" to sanitizedBio,
                        "traits" to sanitizedTraits,
                        "telegramLink" to sanitizedTelegram,
                        "discordLink" to sanitizedDiscord,
                        "accentColorKey" to sanitizedAccent,
                        "avatarUrl" to sanitizedAvatarUrl,
                        "refImageUrls" to sanitizedRefUrls,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            val publicRef = publicBadgesCollection().document(docId)
            val publicSnap = runCatching { publicRef.get().await() }.getOrNull()
            if (publicSnap != null && publicSnap.exists()) {
                if (publicSnap.getString("ownerId") == uid) {
                    batch.update(
                        publicRef,
                        mapOf(
                            "name" to sanitizedName,
                            "species" to sanitizedSpecies,
                            "pronouns" to sanitizedPronouns,
                            "tagline" to sanitizedTagline,
                            "bio" to sanitizedBio,
                            "traits" to sanitizedTraits,
                            "telegramLink" to sanitizedTelegram,
                            "discordLink" to sanitizedDiscord,
                            "accentColorKey" to sanitizedAccent,
                            "avatarUrl" to sanitizedAvatarUrl,
                            "refImageUrls" to sanitizedRefUrls,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            } else {
                batch.set(
                    publicRef,
                    mapOf(
                        "ownerId" to uid,
                        "name" to sanitizedName,
                        "species" to sanitizedSpecies,
                        "pronouns" to sanitizedPronouns,
                        "tagline" to sanitizedTagline,
                        "bio" to sanitizedBio,
                        "traits" to sanitizedTraits,
                        "telegramLink" to sanitizedTelegram,
                        "discordLink" to sanitizedDiscord,
                        "accentColorKey" to sanitizedAccent,
                        "avatarUrl" to sanitizedAvatarUrl,
                        "refImageUrls" to sanitizedRefUrls,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            batch.commit().await()

            photoIndex.setSonaPhotos(docId, avatarPath, galleryPaths)
            syncActiveHcePayload(domain)
            Result.success(domain)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$fursonaPath / $publicPath")
            Result.failure(e)
        }
    }

    suspend fun setActiveFursona(
        userId: String?,
        targetId: String,
        allCurrentFursonas: List<MyFursonaEntity>,
    ): Result<Unit> {
        if (userId.isNullOrBlank()) {
            return try {
                dao.clearAllActiveFlags()
                dao.markFursonaActive(targetId, System.currentTimeMillis())
                syncActiveHcePayload(allCurrentFursonas.firstOrNull { it.id == targetId })
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val path = "users/$userId/fursonas/$targetId"
        return try {
            val uid = requireUserId(userId)
            require(SAFE_ID_REGEX.matches(targetId)) { "Invalid fursona ID." }
            val batch = db.batch()
            allCurrentFursonas.forEach { sona ->
                val shouldBeActive = sona.id == targetId
                if (sona.isActive != shouldBeActive) {
                    batch.update(
                        fursonasCollection(uid).document(sona.id),
                        mapOf(
                            "active" to shouldBeActive,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
            batch.commit().await()
            syncActiveHcePayload(allCurrentFursonas.firstOrNull { it.id == targetId })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyFursona(userId: String?, fursona: MyFursonaEntity): Result<Unit> {
        if (userId.isNullOrBlank()) {
            return try {
                dao.deleteMyFursona(fursona)
                val pathsToRemove = photoIndex.removeSonaPhotos(fursona.id) +
                    fursona.galleryPaths() +
                    listOfNotNull(fursona.avatarPath.takeIf { it.isNotBlank() })
                pathsToRemove.distinct().forEach { photoStorage.deletePhotoFile(it) }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val path = "users/$userId/fursonas/${fursona.id}"
        return try {
            val uid = requireUserId(userId)
            val batch = db.batch()
            batch.delete(fursonasCollection(uid).document(fursona.id))
            val publicRef = publicBadgesCollection().document(fursona.id)
            val publicSnap = runCatching { publicRef.get().await() }.getOrNull()
            if (publicSnap != null && publicSnap.exists() && publicSnap.getString("ownerId") == uid) {
                batch.delete(publicRef)
            }
            batch.commit().await()

            val pathsToRemove = photoIndex.removeSonaPhotos(fursona.id)
            pathsToRemove.forEach { photoStorage.deletePhotoFile(it) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun importPickedPhoto(uri: Uri): Result<String> = photoStorage.importPhoto(uri)

    suspend fun addGalleryPhotosToMyFursona(
        userId: String?,
        fursona: MyFursonaEntity,
        uris: List<Uri>,
    ): Int {
        val addedPaths = mutableListOf<String>()
        uris.forEach { uri ->
            photoStorage.importPhoto(uri).onSuccess { path -> addedPaths.add(path) }
        }
        if (addedPaths.isEmpty()) return 0
        val combined = (fursona.galleryPaths() + addedPaths).distinct()
        val updatedAvatar = fursona.avatarPath.ifBlank { addedPaths.first() }
        photoIndex.setSonaPhotos(fursona.id, updatedAvatar, combined)
        if (userId.isNullOrBlank()) {
            dao.upsertMyFursona(
                fursona.copy(
                    avatarPath = updatedAvatar,
                    galleryPathsJson = encodeStringJsonArray(combined),
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
        return addedPaths.size
    }

    suspend fun setMyFursonaAvatarFromPath(
        userId: String?,
        fursona: MyFursonaEntity,
        photoPath: String,
    ) {
        val gallery = (fursona.galleryPaths() + photoPath).distinct()
        photoIndex.setSonaPhotos(fursona.id, photoPath, gallery)
        if (userId.isNullOrBlank()) {
            dao.upsertMyFursona(
                fursona.copy(
                    avatarPath = photoPath,
                    galleryPathsJson = encodeStringJsonArray(gallery),
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun removeGalleryPhotoFromMyFursona(
        userId: String?,
        fursona: MyFursonaEntity,
        photoPath: String,
    ) {
        val remaining = fursona.galleryPaths().filterNot { it == photoPath }
        val updatedAvatar = if (fursona.avatarPath == photoPath) {
            remaining.firstOrNull().orEmpty()
        } else {
            fursona.avatarPath
        }
        photoIndex.setSonaPhotos(fursona.id, updatedAvatar, remaining)
        if (userId.isNullOrBlank()) {
            dao.upsertMyFursona(
                fursona.copy(
                    avatarPath = updatedAvatar,
                    galleryPathsJson = encodeStringJsonArray(remaining),
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
        photoStorage.deletePhotoFile(photoPath)
    }

    suspend fun recordTaggedFursona(
        userId: String?,
        payload: SharedSonaPayload,
        sourceMethod: String,
    ): Result<TagSaveResult> {
        val safeSource = if (sourceMethod in TaggedFursonaEntity.ALLOWED_SOURCES) {
            sourceMethod
        } else {
            TaggedFursonaEntity.SOURCE_NFC_TAG
        }
        val docId = if (SAFE_ID_REGEX.matches(payload.id)) {
            payload.id
        } else {
            UUID.nameUUIDFromBytes(payload.id.toByteArray()).toString()
        }

        if (userId.isNullOrBlank()) {
            return try {
                val nowMs = System.currentTimeMillis()
                val existing = dao.getTaggedById(docId)
                val resolvedName = payload.name.trim().take(40).ifBlank { existing?.name ?: "Fursona" }
                val resolvedSpecies = payload.species.trim().take(36).ifBlank { existing?.species ?: "Fursona" }
                val resolvedPronouns = payload.pronouns.trim().take(24)
                val resolvedTagline = payload.tagline.trim().take(90)
                val resolvedBio = payload.bio.trim().take(320).ifBlank { existing?.bio.orEmpty() }
                val resolvedTraits = payload.traits.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(6)
                val traitsCsv = if (resolvedTraits.isNotEmpty()) {
                    resolvedTraits.joinToString(",")
                } else {
                    existing?.traitsCsv.orEmpty()
                }
                val resolvedTelegram = payload.telegramLink.trim().take(80).ifBlank { existing?.telegramLink.orEmpty() }
                val resolvedDiscord = payload.discordLink.trim().take(80).ifBlank { existing?.discordLink.orEmpty() }
                val resolvedAccent = payload.accentColorKey.trim().ifBlank { existing?.accentColorKey ?: "teal" }.take(24)
                val resolvedAvatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(payload.avatarUrl)
                    .ifBlank { ImageUrlHelper.sanitizeHttpsImageUrl(existing?.avatarUrl.orEmpty()) }
                val payloadRefs = ImageUrlHelper.sanitizeUrlList(payload.refImageUrls)
                val resolvedRefUrls = if (payloadRefs.isNotEmpty()) {
                    payloadRefs
                } else {
                    existing?.refImageUrls().orEmpty()
                }

                val entity = TaggedFursonaEntity(
                    id = docId,
                    name = resolvedName,
                    species = resolvedSpecies,
                    pronouns = resolvedPronouns,
                    tagline = resolvedTagline,
                    bio = resolvedBio,
                    traitsCsv = traitsCsv,
                    telegramLink = resolvedTelegram,
                    discordLink = resolvedDiscord,
                    accentColorKey = resolvedAccent,
                    localPhotoPath = existing?.localPhotoPath.orEmpty()
                        .ifBlank { photoIndex.state.value.taggedPhotos[docId].orEmpty() },
                    avatarUrl = resolvedAvatarUrl,
                    refImageUrlsJson = encodeStringJsonArray(resolvedRefUrls),
                    meetNote = existing?.meetNote.orEmpty(),
                    sourceMethod = safeSource,
                    isFavorite = existing?.isFavorite ?: false,
                    tagCount = ((existing?.tagCount ?: 0) + 1).coerceAtMost(10000),
                    firstTaggedAt = existing?.firstTaggedAt ?: nowMs,
                    lastTaggedAt = nowMs,
                )
                dao.upsertTaggedFursona(entity)
                Result.success(TagSaveResult(entity = entity, isRepeatTag = existing != null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val docPath = "users/$userId/tagged/$docId"
        return try {
            val uid = requireUserId(userId)

            val livePublicBadge = runCatching {
                val snap = publicBadgesCollection().document(docId).get().await()
                if (snap.exists()) {
                    snap.toObject(
                        PublicBadge::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                } else null
            }.getOrNull()

            val resolvedName = (livePublicBadge?.name?.takeIf { it.isNotBlank() } ?: payload.name)
                .trim().take(40).ifBlank { "Fursona" }
            val resolvedSpecies = (livePublicBadge?.species?.takeIf { it.isNotBlank() } ?: payload.species)
                .trim().take(36).ifBlank { "Fursona" }
            val resolvedPronouns = (livePublicBadge?.pronouns?.takeIf { it.isNotBlank() } ?: payload.pronouns)
                .trim().take(24)
            val resolvedTagline = (livePublicBadge?.tagline?.takeIf { it.isNotBlank() } ?: payload.tagline)
                .trim().take(90)
            val resolvedBio = (livePublicBadge?.bio?.takeIf { it.isNotBlank() } ?: payload.bio)
                .trim().take(320)
            val resolvedTraits = (livePublicBadge?.traits?.takeIf { it.isNotEmpty() } ?: payload.traits)
                .map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(6)
            val resolvedTelegram = (livePublicBadge?.telegramLink?.takeIf { it.isNotBlank() } ?: payload.telegramLink)
                .trim().take(80)
            val resolvedDiscord = (livePublicBadge?.discordLink?.takeIf { it.isNotBlank() } ?: payload.discordLink)
                .trim().take(80)
            val resolvedAccent = (livePublicBadge?.accentColorKey?.takeIf { it.isNotBlank() } ?: payload.accentColorKey)
                .trim().ifBlank { "teal" }.take(24)
            val resolvedAvatarUrl = ImageUrlHelper.sanitizeHttpsImageUrl(
                livePublicBadge?.avatarUrl?.takeIf { it.isNotBlank() } ?: payload.avatarUrl
            )
            val resolvedRefUrls = ImageUrlHelper.sanitizeUrlList(
                livePublicBadge?.refImageUrls?.takeIf { it.isNotEmpty() } ?: payload.refImageUrls
            )

            val docRef = taggedCollection(uid).document(docId)
            val existingSnap = docRef.get().await()
            val existing = if (existingSnap.exists()) {
                existingSnap.toObject(
                    CloudTaggedFursona::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            } else null

            val finalAvatarUrl = resolvedAvatarUrl.ifBlank {
                ImageUrlHelper.sanitizeHttpsImageUrl(existing?.avatarUrl.orEmpty())
            }
            val finalRefUrls = if (resolvedRefUrls.isNotEmpty()) {
                resolvedRefUrls
            } else {
                ImageUrlHelper.sanitizeUrlList(existing?.refImageUrls.orEmpty())
            }

            val nowMs = System.currentTimeMillis()
            val newTagCount: Long
            val isRepeat: Boolean

            if (existing != null) {
                isRepeat = true
                newTagCount = (existing.tagCount + 1L).coerceAtMost(10000L)
                docRef.update(
                    mapOf(
                        "name" to resolvedName,
                        "species" to resolvedSpecies,
                        "pronouns" to resolvedPronouns,
                        "tagline" to resolvedTagline,
                        "bio" to resolvedBio.ifBlank { existing.bio },
                        "traits" to if (resolvedTraits.isNotEmpty()) resolvedTraits else existing.traits,
                        "telegramLink" to resolvedTelegram.ifBlank { existing.telegramLink },
                        "discordLink" to resolvedDiscord.ifBlank { existing.discordLink },
                        "accentColorKey" to resolvedAccent.ifBlank { existing.accentColorKey },
                        "avatarUrl" to finalAvatarUrl,
                        "refImageUrls" to finalRefUrls,
                        "sourceMethod" to safeSource,
                        "tagCount" to newTagCount,
                        "lastTaggedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                isRepeat = false
                newTagCount = 1L
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to resolvedName,
                        "species" to resolvedSpecies,
                        "pronouns" to resolvedPronouns,
                        "tagline" to resolvedTagline,
                        "bio" to resolvedBio,
                        "traits" to resolvedTraits,
                        "telegramLink" to resolvedTelegram,
                        "discordLink" to resolvedDiscord,
                        "accentColorKey" to resolvedAccent,
                        "avatarUrl" to finalAvatarUrl,
                        "refImageUrls" to finalRefUrls,
                        "meetNote" to "",
                        "sourceMethod" to safeSource,
                        "favorite" to false,
                        "tagCount" to 1L,
                        "firstTaggedAt" to FieldValue.serverTimestamp(),
                        "lastTaggedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }

            val entity = TaggedFursonaEntity(
                id = docId,
                name = resolvedName,
                species = resolvedSpecies,
                pronouns = resolvedPronouns,
                tagline = resolvedTagline,
                bio = resolvedBio.ifBlank { existing?.bio.orEmpty() },
                traitsCsv = (if (resolvedTraits.isNotEmpty()) resolvedTraits else existing?.traits.orEmpty()).joinToString(","),
                telegramLink = resolvedTelegram.ifBlank { existing?.telegramLink.orEmpty() },
                discordLink = resolvedDiscord.ifBlank { existing?.discordLink.orEmpty() },
                accentColorKey = resolvedAccent,
                localPhotoPath = photoIndex.state.value.taggedPhotos[docId].orEmpty(),
                avatarUrl = finalAvatarUrl,
                refImageUrlsJson = encodeStringJsonArray(finalRefUrls),
                meetNote = existing?.meetNote.orEmpty(),
                sourceMethod = safeSource,
                isFavorite = existing?.favorite ?: false,
                tagCount = newTagCount.toInt(),
                firstTaggedAt = existing?.firstTaggedAt?.toDate()?.time ?: nowMs,
                lastTaggedAt = nowMs,
            )
            Result.success(TagSaveResult(entity = entity, isRepeatTag = isRepeat))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaggedFavorite(
        userId: String?,
        taggedId: String,
        currentFavorite: Boolean,
    ): Result<Unit> {
        if (userId.isNullOrBlank()) {
            return try {
                dao.updateTaggedFavorite(taggedId, !currentFavorite)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val docPath = "users/$userId/tagged/$taggedId"
        return try {
            val uid = requireUserId(userId)
            taggedCollection(uid).document(taggedId).update(
                mapOf(
                    "favorite" to !currentFavorite,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTaggedMeetNote(
        userId: String?,
        taggedId: String,
        note: String,
    ): Result<Unit> {
        val sanitizedNote = note.trim().take(300)
        if (userId.isNullOrBlank()) {
            return try {
                dao.updateTaggedMeetNote(taggedId, sanitizedNote)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val docPath = "users/$userId/tagged/$taggedId"
        return try {
            val uid = requireUserId(userId)
            taggedCollection(uid).document(taggedId).update(
                mapOf(
                    "meetNote" to sanitizedNote,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun attachPhotoToTagged(userId: String?, taggedId: String, uri: Uri): Result<String> {
        val imported = photoStorage.importPhoto(uri)
        imported.onSuccess { newPath ->
            val oldPath = photoIndex.setTaggedPhoto(taggedId, newPath)
            if (userId.isNullOrBlank()) {
                dao.updateTaggedPhoto(taggedId, newPath)
            }
            if (!oldPath.isNullOrBlank() && oldPath != newPath) {
                photoStorage.deletePhotoFile(oldPath)
            }
        }
        return imported
    }

    suspend fun deleteTaggedFursona(userId: String?, tagged: TaggedFursonaEntity): Result<Unit> {
        if (userId.isNullOrBlank()) {
            return try {
                dao.deleteTaggedFursona(tagged)
                val oldPhoto = photoIndex.removeTaggedPhoto(tagged.id)
                if (!oldPhoto.isNullOrBlank()) {
                    photoStorage.deletePhotoFile(oldPhoto)
                }
                if (tagged.localPhotoPath.isNotBlank() && tagged.localPhotoPath != oldPhoto) {
                    photoStorage.deletePhotoFile(tagged.localPhotoPath)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val docPath = "users/$userId/tagged/${tagged.id}"
        return try {
            val uid = requireUserId(userId)
            taggedCollection(uid).document(tagged.id).delete().await()
            val oldPhoto = photoIndex.removeTaggedPhoto(tagged.id)
            if (!oldPhoto.isNullOrBlank()) {
                photoStorage.deletePhotoFile(oldPhoto)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}
