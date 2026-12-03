package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MyFursonaEntity
import com.example.data.PawTagRepository
import com.example.data.TaggedFursonaEntity
import com.example.nfc.NfcHardwareStatus
import com.example.nfc.NfcMode
import com.example.nfc.NfcOperationOutcome
import com.example.nfc.PawTagHcePayloadStore
import com.example.nfc.PawTagNfcManager
import com.example.nfc.PawTagPayloadCodec
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CollectionFilter {
    ALL,
    FAVORITES,
}

sealed interface NfcFeedbackBanner {
    data class Success(val title: String, val detail: String) : NfcFeedbackBanner
    data class Error(val message: String) : NfcFeedbackBanner
}

data class TaggedCelebration(
    val tagged: TaggedFursonaEntity,
    val isRepeatTag: Boolean,
)

private sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

data class PawTagUiState(
    val isLoading: Boolean = true,
    val isCloudSynced: Boolean = false,
    val cloudError: String? = null,
    val myFursonas: List<MyFursonaEntity> = emptyList(),
    val activeFursona: MyFursonaEntity? = null,
    val taggedFursonas: List<TaggedFursonaEntity> = emptyList(),
    val filteredTagged: List<TaggedFursonaEntity> = emptyList(),
    val availableSpecies: List<String> = emptyList(),
    val searchQuery: String = "",
    val collectionFilter: CollectionFilter = CollectionFilter.ALL,
    val selectedSpeciesFilter: String? = null,
    val nfcStatus: NfcHardwareStatus = NfcHardwareStatus.UNAVAILABLE,
    val nfcMode: NfcMode = NfcMode.SCAN,
    val compactTagWrite: Boolean = false,
    val nfcBanner: NfcFeedbackBanner? = null,
    val celebration: TaggedCelebration? = null,
    val snackbarMessage: String? = null,
)

/**
 * Plain ViewModel keyed by `currentUserId ?: "local"` via `viewModel(key = ..., factory = ...)`.
 * Runs 100% on local Room SQLite when `currentUserId == null`, and switches to Firebase Firestore
 * when the user opts in to Google Sign-In Cloud Sync.
 */
class PawTagViewModel(
    private val repository: PawTagRepository,
    private val currentUserId: String?,
    private val appContext: Context,
) : ViewModel() {

    private val isCloudMode: Boolean = !currentUserId.isNullOrBlank()

    private val searchQuery = MutableStateFlow("")
    private val collectionFilter = MutableStateFlow(CollectionFilter.ALL)
    private val selectedSpeciesFilter = MutableStateFlow<String?>(null)
    private val nfcStatus = MutableStateFlow(PawTagNfcManager.checkHardwareStatus(appContext))
    private val nfcMode = MutableStateFlow(NfcMode.SCAN)
    private val compactTagWrite = MutableStateFlow(false)
    private val nfcBanner = MutableStateFlow<NfcFeedbackBanner?>(null)
    private val celebration = MutableStateFlow<TaggedCelebration?>(null)
    private val snackbarMessage = MutableStateFlow<String?>(null)

    private data class FilterState(
        val query: String,
        val filter: CollectionFilter,
        val species: String?,
    )

    private data class NfcUiState(
        val status: NfcHardwareStatus,
        val mode: NfcMode,
        val compactWrite: Boolean,
        val banner: NfcFeedbackBanner?,
        val celebration: TaggedCelebration?,
        val snackbar: String?,
    )

    // Two-tier Flow error unwrapping: never swallow pure CancellationException
    private val myFursonasStream: Flow<StreamState<List<MyFursonaEntity>>> =
        repository.observeMyFursonas(currentUserId)
            .onEach { list ->
                val active = list.firstOrNull { it.isActive } ?: list.firstOrNull()
                repository.syncActiveHcePayload(active)
            }
            .map<List<MyFursonaEntity>, StreamState<List<MyFursonaEntity>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing fursonas", root)
                emit(StreamState.Error(root.localizedMessage ?: "Failed to load fursonas."))
            }

    private val taggedStream: Flow<StreamState<List<TaggedFursonaEntity>>> =
        repository.observeTaggedFursonas(currentUserId)
            .map<List<TaggedFursonaEntity>, StreamState<List<TaggedFursonaEntity>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing tagged fursonas", root)
                emit(StreamState.Error(root.localizedMessage ?: "Failed to load tagged collection."))
            }

    private val filterFlow = combine(searchQuery, collectionFilter, selectedSpeciesFilter) { q, f, sp ->
        FilterState(q, f, sp)
    }

    private val nfcFlow = combine(
        nfcStatus,
        nfcMode,
        compactTagWrite,
        nfcBanner,
        celebration,
    ) { status, mode, compact, banner, celeb ->
        NfcUiState(status, mode, compact, banner, celeb, null)
    }.combine(snackbarMessage) { nfc, snack ->
        nfc.copy(snackbar = snack)
    }

    val uiState: StateFlow<PawTagUiState> = combine(
        myFursonasStream,
        taggedStream,
        filterFlow,
        nfcFlow,
    ) { myState, taggedState, filters, nfc ->
        val myList = (myState as? StreamState.Success)?.data ?: emptyList()
        val taggedList = (taggedState as? StreamState.Success)?.data ?: emptyList()
        val loading = myState is StreamState.Loading && taggedState is StreamState.Loading
        val cloudErr = (myState as? StreamState.Error)?.message
            ?: (taggedState as? StreamState.Error)?.message

        val active = myList.firstOrNull { it.isActive } ?: myList.firstOrNull()
        val speciesList = taggedList.map { it.species.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

        val q = filters.query.trim().lowercase()
        val filtered = taggedList.filter { item ->
            val matchesFav = filters.filter != CollectionFilter.FAVORITES || item.isFavorite
            val matchesSpecies = filters.species == null ||
                item.species.equals(filters.species, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.species.lowercase().contains(q) ||
                item.tagline.lowercase().contains(q) ||
                item.traitsCsv.lowercase().contains(q) ||
                item.telegramLink.lowercase().contains(q) ||
                item.discordLink.lowercase().contains(q) ||
                item.meetNote.lowercase().contains(q)
            matchesFav && matchesSpecies && matchesQuery
        }

        PawTagUiState(
            isLoading = loading,
            isCloudSynced = isCloudMode,
            cloudError = cloudErr,
            myFursonas = myList,
            activeFursona = active,
            taggedFursonas = taggedList,
            filteredTagged = filtered,
            availableSpecies = speciesList,
            searchQuery = filters.query,
            collectionFilter = filters.filter,
            selectedSpeciesFilter = filters.species,
            nfcStatus = nfc.status,
            nfcMode = nfc.mode,
            compactTagWrite = nfc.compactWrite,
            nfcBanner = nfc.banner,
            celebration = nfc.celebration,
            snackbarMessage = nfc.snackbar,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PawTagUiState(
            isLoading = true,
            isCloudSynced = isCloudMode,
            nfcStatus = PawTagNfcManager.checkHardwareStatus(appContext),
        ),
    )

    init {
        viewModelScope.launch {
            PawTagHcePayloadStore.transferEvents.collect { event ->
                nfcBanner.value = NfcFeedbackBanner.Success(
                    title = "Badge Booped!",
                    detail = "${event.fursonaName} was shared over NFC (${event.bytesTransferred} bytes).",
                )
            }
        }

        // If user opted in to Google Sign-In Cloud Sync, migrate any local-only records once
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.uploadLocalRecordsToCloud(currentUserId).onSuccess { count ->
                    if (count > 0) {
                        snackbarMessage.value = "Synced $count local record${if (count == 1) "" else "s"} to cloud."
                    }
                }
            }
        }
    }

    fun refreshNfcStatus() {
        nfcStatus.value = PawTagNfcManager.checkHardwareStatus(appContext)
    }

    fun setNfcMode(mode: NfcMode) {
        nfcMode.value = mode
        nfcBanner.value = null
        PawTagHcePayloadStore.setBroadcastEnabled(appContext, enabled = mode == NfcMode.BROADCAST)
    }

    fun setCompactTagWrite(enabled: Boolean) {
        compactTagWrite.value = enabled
    }

    fun clearNfcBanner() {
        nfcBanner.value = null
    }

    fun dismissCelebration() {
        celebration.value = null
    }

    fun consumeSnackbar() {
        snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        snackbarMessage.value = msg
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setCollectionFilter(filter: CollectionFilter) {
        collectionFilter.value = filter
    }

    fun setSpeciesFilter(species: String?) {
        selectedSpeciesFilter.update { current -> if (current == species) null else species }
    }

    fun observeTaggedById(id: String): Flow<TaggedFursonaEntity?> =
        repository.observeTaggedById(currentUserId, id)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing tagged detail $id", firestoreError ?: error)
                emit(null)
            }

    suspend fun getMyFursonaById(id: String): MyFursonaEntity? =
        repository.getMyFursonaById(currentUserId, id)

    suspend fun importPickedPhoto(uri: Uri): Result<String> = repository.importPickedPhoto(uri)

    fun saveMyFursona(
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
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            repository.saveMyFursona(
                userId = currentUserId,
                existingId = existingId,
                name = name,
                species = species,
                pronouns = pronouns,
                tagline = tagline,
                bio = bio,
                traits = traits,
                telegramLink = telegramLink,
                discordLink = discordLink,
                accentColorKey = accentColorKey,
                avatarPath = avatarPath,
                galleryPaths = galleryPaths,
                avatarUrl = avatarUrl,
                refImageUrls = refImageUrls,
                allCurrentFursonas = uiState.value.myFursonas,
            ).fold(
                onSuccess = {
                    snackbarMessage.value = if (existingId.isNullOrBlank()) {
                        if (isCloudMode) "$name synced to cloud & ready for NFC!" else "$name saved & ready for NFC!"
                    } else {
                        if (isCloudMode) "Updated $name in cloud." else "Updated $name."
                    }
                    onSaved()
                },
                onFailure = { error ->
                    snackbarMessage.value = error.localizedMessage ?: "Failed to save fursona."
                },
            )
        }
    }

    fun setActiveFursona(id: String) {
        viewModelScope.launch {
            repository.setActiveFursona(currentUserId, id, uiState.value.myFursonas).fold(
                onSuccess = { snackbarMessage.value = "Active NFC badge updated." },
                onFailure = { err -> snackbarMessage.value = err.localizedMessage ?: "Failed to switch badge." },
            )
        }
    }

    fun deleteMyFursona(fursona: MyFursonaEntity) {
        viewModelScope.launch {
            repository.deleteMyFursona(currentUserId, fursona).fold(
                onSuccess = {
                    snackbarMessage.value = if (isCloudMode) {
                        "Deleted ${fursona.name} from cloud."
                    } else {
                        "Deleted ${fursona.name}."
                    }
                },
                onFailure = { err -> snackbarMessage.value = err.localizedMessage ?: "Failed to delete fursona." },
            )
        }
    }

    fun addGalleryPhotos(fursonaId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val target = uiState.value.myFursonas.firstOrNull { it.id == fursonaId }
                ?: repository.getMyFursonaById(currentUserId, fursonaId)
            if (target == null) {
                snackbarMessage.value = "Could not find fursona to attach photos."
                return@launch
            }
            val count = repository.addGalleryPhotosToMyFursona(currentUserId, target, uris)
            snackbarMessage.value = if (count > 0) {
                if (count == 1) "Added 1 reference photo." else "Added $count reference photos."
            } else {
                "Could not import the selected image. Try another photo or format."
            }
        }
    }

    fun setAvatarFromGallery(fursonaId: String, path: String) {
        viewModelScope.launch {
            val target = uiState.value.myFursonas.firstOrNull { it.id == fursonaId }
                ?: repository.getMyFursonaById(currentUserId, fursonaId)
                ?: return@launch
            repository.setMyFursonaAvatarFromPath(currentUserId, target, path)
            snackbarMessage.value = "Updated badge avatar photo."
        }
    }

    fun removeGalleryPhoto(fursonaId: String, path: String) {
        viewModelScope.launch {
            val target = uiState.value.myFursonas.firstOrNull { it.id == fursonaId }
                ?: repository.getMyFursonaById(currentUserId, fursonaId)
                ?: return@launch
            repository.removeGalleryPhotoFromMyFursona(currentUserId, target, path)
            snackbarMessage.value = "Photo removed."
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        viewModelScope.launch {
            val outcome = PawTagNfcManager.handleIncomingIntent(intent) ?: return@launch
            handleNfcOutcome(outcome)
        }
    }

    fun handleNfcOutcome(outcome: NfcOperationOutcome) {
        when (outcome) {
            is NfcOperationOutcome.Tagged -> {
                viewModelScope.launch {
                    repository.recordTaggedFursona(
                        userId = currentUserId,
                        payload = outcome.payload,
                        sourceMethod = outcome.sourceMethod,
                    ).fold(
                        onSuccess = { result ->
                            celebration.value = TaggedCelebration(
                                tagged = result.entity,
                                isRepeatTag = result.isRepeatTag,
                            )
                            nfcBanner.value = NfcFeedbackBanner.Success(
                                title = if (result.isRepeatTag) {
                                    "Re-tagged ${result.entity.name}!"
                                } else {
                                    "Tagged ${result.entity.name}!"
                                },
                                detail = if (isCloudMode) {
                                    "${result.entity.species} synced to your cloud collection."
                                } else {
                                    "${result.entity.species} added to your collection."
                                },
                            )
                        },
                        onFailure = { error ->
                            nfcBanner.value = NfcFeedbackBanner.Error(
                                error.localizedMessage ?: "Failed to save tagged fursona."
                            )
                        },
                    )
                }
            }
            is NfcOperationOutcome.TagWritten -> {
                nfcBanner.value = NfcFeedbackBanner.Success(
                    title = "NFC Badge Programmed!",
                    detail = "Wrote ${outcome.fursonaName} (${outcome.bytesWritten}/${outcome.maxTagBytes} bytes).",
                )
            }
            is NfcOperationOutcome.Error -> {
                nfcBanner.value = NfcFeedbackBanner.Error(outcome.message)
            }
        }
    }

    fun importPawTagLink(rawLink: String) {
        if (rawLink.isBlank()) {
            nfcBanner.value = NfcFeedbackBanner.Error("Paste a pawtag:// link first.")
            return
        }
        PawTagPayloadCodec.decodeFromDeepLink(rawLink).fold(
            onSuccess = { payload ->
                handleNfcOutcome(
                    NfcOperationOutcome.Tagged(
                        payload = payload,
                        sourceMethod = TaggedFursonaEntity.SOURCE_LINK_IMPORT,
                    )
                )
            },
            onFailure = { error ->
                nfcBanner.value = NfcFeedbackBanner.Error(
                    error.message ?: "Could not decode that PawTag link."
                )
            },
        )
    }

    fun buildShareLinkForActive(): String? =
        uiState.value.activeFursona?.let { PawTagPayloadCodec.encodeToDeepLink(it) }

    fun estimateActiveNdefBytes(compact: Boolean): Int {
        val active = uiState.value.activeFursona ?: return 0
        return PawTagPayloadCodec.estimateNdefByteSize(
            fursona = active,
            packageName = appContext.packageName,
            compact = compact,
            includeAar = true,
        )
    }

    fun toggleTaggedFavorite(tagged: TaggedFursonaEntity) {
        viewModelScope.launch {
            repository.toggleTaggedFavorite(currentUserId, tagged.id, tagged.isFavorite).onFailure { err ->
                snackbarMessage.value = err.localizedMessage ?: "Could not update favorite."
            }
        }
    }

    fun updateTaggedMeetNote(id: String, note: String) {
        viewModelScope.launch {
            repository.updateTaggedMeetNote(currentUserId, id, note).fold(
                onSuccess = {
                    snackbarMessage.value = if (isCloudMode) {
                        "Meeting note saved to cloud."
                    } else {
                        "Meeting note saved."
                    }
                },
                onFailure = { err -> snackbarMessage.value = err.localizedMessage ?: "Failed to save note." },
            )
        }
    }

    fun attachPhotoToTagged(id: String, uri: Uri) {
        viewModelScope.launch {
            repository.attachPhotoToTagged(currentUserId, id, uri).fold(
                onSuccess = { snackbarMessage.value = "Photo attached to tagged card." },
                onFailure = { snackbarMessage.value = "Could not load selected photo." },
            )
        }
    }

    fun deleteTaggedFursona(tagged: TaggedFursonaEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteTaggedFursona(currentUserId, tagged).fold(
                onSuccess = {
                    snackbarMessage.value = "Removed ${tagged.name} from collection."
                    onDeleted()
                },
                onFailure = { err ->
                    snackbarMessage.value = err.localizedMessage ?: "Failed to remove tagged fursona."
                },
            )
        }
    }

    private companion object {
        const val TAG = "PawTagVM"
    }
}
