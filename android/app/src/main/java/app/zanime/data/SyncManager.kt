package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.toAppError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncState {
    data object Idle : SyncState
    data object Running : SyncState
    data class Done(val at: Long) : SyncState
    data class Failed(val error: AppError) : SyncState
}

/** Keeps the signed-in library matched with the server; failures are retried on the next change. */
class SyncManager(
    private val auth: AuthRepository,
    private val cloud: CloudRepository,
    private val library: LibraryStore,
    scope: CoroutineScope,
) {
    private val lock = Mutex()
    private val state = MutableStateFlow<SyncState>(SyncState.Idle)
    val status: StateFlow<SyncState> = state.asStateFlow()

    init {
        scope.launch {
            library.changes.collectLatest { edits ->
                if (edits > 0 && auth.session.value != null) {
                    delay(3000)
                    sync()
                }
            }
        }
    }

    suspend fun sync() {
        lock.withLock {
            val userId = auth.session.value?.account?.userId ?: return
            state.value = SyncState.Running
            try {
                val remote = cloud.pullLibrary()
                if (auth.session.value?.account?.userId != userId) return
                library.mergeRemote(remote)
                val upload = LibraryMerge.needsUpload(library.items.value, remote)
                if (upload.isNotEmpty()) cloud.pushLibrary(upload)
                state.value = SyncState.Done(System.currentTimeMillis())
            } catch (e: CancellationException) {
                state.value = SyncState.Idle
                throw e
            } catch (e: Exception) {
                state.value = SyncState.Failed(e.toAppError())
            }
        }
    }
}
