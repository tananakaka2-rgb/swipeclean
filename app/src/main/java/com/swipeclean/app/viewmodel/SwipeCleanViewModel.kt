package com.swipeclean.app.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.swipeclean.app.R
import com.swipeclean.app.data.KeptPhotoStore
import com.swipeclean.app.data.PhotoRepository
import com.swipeclean.app.model.MediaFilterType
import com.swipeclean.app.model.PhotoItem
import com.swipeclean.app.model.PhotoSource
import com.swipeclean.app.model.SortOrder
import com.swipeclean.app.model.formatBytes
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class SwipeDecision {
    KEPT,
    TRASHED
}

data class SwipeHistoryEntry(
    val photo: PhotoItem,
    val decision: SwipeDecision
)

sealed interface DeleteEvent {
    data class RequestMediaStoreDelete(val photos: List<PhotoItem>, val uris: List<Uri>) : DeleteEvent
}

data class SwipeCleanUiState(
    val isLoading: Boolean = true,
    val allPhotos: List<PhotoItem> = emptyList(),
    val keptKeys: Set<String> = emptySet(),
    val trashQueue: List<PhotoItem> = emptyList(),
    val undoStack: List<SwipeHistoryEntry> = emptyList(),
    val selectedMediaType: MediaFilterType = MediaFilterType.PHOTOS,
    val selectedSource: PhotoSource = PhotoSource.ALL,
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val shuffleSeed: Long = 1L,
    val instantDeleteEnabled: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val totalFreedBytesSession: Long = 0L,
    val totalDeletedCountSession: Int = 0,
    val snackbarMessage: String? = null
) {
    val trashKeys: Set<String>
        get() = trashQueue.mapTo(HashSet()) { it.stableKey }

    val trashTotalBytes: Long
        get() = trashQueue.sumOf { it.sizeBytes }

    val allUnreviewed: List<PhotoItem>
        get() {
            val tKeys = trashKeys
            return allPhotos.filter { it.stableKey !in keptKeys && it.stableKey !in tKeys }
        }

    val unreviewedPhotosCount: Int
        get() = allUnreviewed.count { !it.isVideo }

    val unreviewedVideosCount: Int
        get() = allUnreviewed.count { it.isVideo }

    val currentMediaTypeItems: List<PhotoItem>
        get() {
            val isVid = selectedMediaType == MediaFilterType.VIDEOS
            return allUnreviewed.filter { it.isVideo == isVid }
        }

    val countsBySource: Map<PhotoSource, Int>
        get() {
            val remaining = currentMediaTypeItems
            return mapOf(
                PhotoSource.ALL to remaining.size,
                PhotoSource.WHATSAPP to remaining.count { it.source == PhotoSource.WHATSAPP },
                PhotoSource.TELEGRAM to remaining.count { it.source == PhotoSource.TELEGRAM },
                PhotoSource.GALLERY to remaining.count { it.source == PhotoSource.GALLERY }
            )
        }

    val currentDeck: List<PhotoItem>
        get() {
            val filtered = currentMediaTypeItems.filter {
                selectedSource == PhotoSource.ALL || it.source == selectedSource
            }
            return when (sortOrder) {
                SortOrder.NEWEST -> filtered.sortedByDescending { it.dateAddedSec }
                SortOrder.OLDEST -> filtered.sortedBy { it.dateAddedSec }
                SortOrder.LARGEST -> filtered.sortedByDescending { it.sizeBytes }
                SortOrder.SHUFFLE -> filtered.shuffled(Random(shuffleSeed))
            }
        }
}

class SwipeCleanViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PhotoRepository(application)
    private val keptStore = KeptPhotoStore(application)

    private val _uiState = MutableStateFlow(
        SwipeCleanUiState(
            keptKeys = keptStore.loadKeptKeys(),
            instantDeleteEnabled = keptStore.isInstantDeleteEnabled(),
            hasAllFilesAccess = repository.hasAllFilesAccess(),
            shuffleSeed = System.currentTimeMillis()
        )
    )
    val uiState: StateFlow<SwipeCleanUiState> = _uiState.asStateFlow()

    private val _deleteEvents = MutableSharedFlow<DeleteEvent>()
    val deleteEvents: SharedFlow<DeleteEvent> = _deleteEvents.asSharedFlow()

    private var pendingMediaStoreDeletion: List<PhotoItem> = emptyList()

    fun refreshAccessAndLoad() {
        val allFiles = repository.hasAllFilesAccess()
        _uiState.update { it.copy(hasAllFilesAccess = allFiles, isLoading = true) }
        viewModelScope.launch {
            val media = repository.loadAllMedia()
            val validKeys = media.mapTo(HashSet()) { it.stableKey }
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    allPhotos = media,
                    trashQueue = state.trashQueue.filter { it.stableKey in validKeys },
                    hasAllFilesAccess = repository.hasAllFilesAccess()
                )
            }
        }
    }

    fun selectMediaType(type: MediaFilterType) {
        _uiState.update { it.copy(selectedMediaType = type) }
    }

    fun selectSource(source: PhotoSource) {
        _uiState.update { it.copy(selectedSource = source) }
    }

    fun selectSortOrder(order: SortOrder) {
        _uiState.update {
            it.copy(
                sortOrder = order,
                shuffleSeed = if (order == SortOrder.SHUFFLE) System.currentTimeMillis() else it.shuffleSeed
            )
        }
    }

    fun swipeRightKeep(photo: PhotoItem) {
        val newKept = _uiState.value.keptKeys + photo.stableKey
        keptStore.saveKeptKeys(newKept)
        _uiState.update { state ->
            state.copy(
                keptKeys = newKept,
                undoStack = (state.undoStack + SwipeHistoryEntry(photo, SwipeDecision.KEPT)).takeLast(40)
            )
        }
    }

    fun swipeLeftDelete(photo: PhotoItem) {
        val state = _uiState.value
        val canInstantDelete = state.instantDeleteEnabled && repository.hasAllFilesAccess()
        if (canInstantDelete) {
            viewModelScope.launch {
                val res = repository.attemptDirectDelete(listOf(photo))
                if (res.deleted.isNotEmpty()) {
                    applyDeletedPhotos(res.deleted, showMessage = false)
                } else {
                    queueForTrash(photo)
                }
            }
        } else {
            queueForTrash(photo)
        }
    }

    private fun queueForTrash(photo: PhotoItem) {
        _uiState.update { state ->
            if (state.trashQueue.any { it.stableKey == photo.stableKey }) {
                state
            } else {
                state.copy(
                    trashQueue = listOf(photo) + state.trashQueue,
                    undoStack = (state.undoStack + SwipeHistoryEntry(photo, SwipeDecision.TRASHED)).takeLast(40)
                )
            }
        }
    }

    fun undoLastSwipe() {
        val stack = _uiState.value.undoStack
        if (stack.isEmpty()) return
        val last = stack.last()
        val remainingStack = stack.dropLast(1)

        when (last.decision) {
            SwipeDecision.KEPT -> {
                val newKept = _uiState.value.keptKeys - last.photo.stableKey
                keptStore.saveKeptKeys(newKept)
                _uiState.update { it.copy(keptKeys = newKept, undoStack = remainingStack) }
            }
            SwipeDecision.TRASHED -> {
                _uiState.update { state ->
                    state.copy(
                        trashQueue = state.trashQueue.filterNot { it.stableKey == last.photo.stableKey },
                        undoStack = remainingStack
                    )
                }
            }
        }
    }

    fun restoreFromTrash(photo: PhotoItem) {
        _uiState.update { state ->
            state.copy(
                trashQueue = state.trashQueue.filterNot { it.stableKey == photo.stableKey },
                undoStack = state.undoStack.filterNot {
                    it.decision == SwipeDecision.TRASHED && it.photo.stableKey == photo.stableKey
                }
            )
        }
    }

    fun restoreAllFromTrash() {
        val app = getApplication<Application>()
        _uiState.update { state ->
            state.copy(
                trashQueue = emptyList(),
                undoStack = state.undoStack.filterNot { it.decision == SwipeDecision.TRASHED },
                snackbarMessage = app.getString(R.string.snackbar_restored_all)
            )
        }
    }

    fun executeEmptyTrash() {
        val toDelete = _uiState.value.trashQueue
        if (toDelete.isEmpty()) return

        viewModelScope.launch {
            val result = repository.attemptDirectDelete(toDelete)
            if (result.deleted.isNotEmpty()) {
                applyDeletedPhotos(result.deleted, showMessage = result.remainingForMediaStoreRequest.isEmpty())
            }
            if (result.remainingForMediaStoreRequest.isNotEmpty()) {
                pendingMediaStoreDeletion = result.remainingForMediaStoreRequest
                val uris = result.remainingForMediaStoreRequest.map { it.uri }
                _deleteEvents.emit(
                    DeleteEvent.RequestMediaStoreDelete(
                        photos = result.remainingForMediaStoreRequest,
                        uris = uris
                    )
                )
            } else if (result.failed.isNotEmpty() && result.deleted.isEmpty()) {
                val app = getApplication<Application>()
                _uiState.update {
                    it.copy(snackbarMessage = app.getString(R.string.snackbar_delete_failed, result.failed.size))
                }
            }
        }
    }

    fun onMediaStoreDeleteResult(approved: Boolean) {
        val pending = pendingMediaStoreDeletion
        pendingMediaStoreDeletion = emptyList()
        if (approved && pending.isNotEmpty()) {
            applyDeletedPhotos(pending, showMessage = true)
        } else if (!approved && pending.isNotEmpty()) {
            val app = getApplication<Application>()
            _uiState.update { it.copy(snackbarMessage = app.getString(R.string.snackbar_delete_cancelled)) }
        }
    }

    private fun applyDeletedPhotos(deleted: List<PhotoItem>, showMessage: Boolean) {
        val deletedKeys = deleted.mapTo(HashSet()) { it.stableKey }
        val freedBytes = deleted.sumOf { it.sizeBytes }
        val app = getApplication<Application>()
        _uiState.update { state ->
            state.copy(
                allPhotos = state.allPhotos.filterNot { it.stableKey in deletedKeys },
                trashQueue = state.trashQueue.filterNot { it.stableKey in deletedKeys },
                undoStack = state.undoStack.filterNot { it.photo.stableKey in deletedKeys },
                totalFreedBytesSession = state.totalFreedBytesSession + freedBytes,
                totalDeletedCountSession = state.totalDeletedCountSession + deleted.size,
                snackbarMessage = if (showMessage) {
                    if (deleted.size == 1) {
                        app.getString(R.string.snackbar_deleted_one, formatBytes(freedBytes))
                    } else {
                        app.getString(R.string.snackbar_deleted_many, deleted.size, formatBytes(freedBytes))
                    }
                } else state.snackbarMessage
            )
        }
    }

    fun setInstantDeleteEnabled(enabled: Boolean) {
        keptStore.setInstantDeleteEnabled(enabled)
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                instantDeleteEnabled = enabled,
                hasAllFilesAccess = repository.hasAllFilesAccess(),
                snackbarMessage = if (enabled) {
                    app.getString(R.string.snackbar_instant_on)
                } else {
                    app.getString(R.string.snackbar_instant_off)
                }
            )
        }
    }

    fun resetKeptHistory() {
        keptStore.clearKeptKeys()
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                keptKeys = emptySet(),
                undoStack = emptyList(),
                snackbarMessage = app.getString(R.string.snackbar_history_cleared)
            )
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
