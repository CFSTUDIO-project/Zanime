package app.zanime.ui.root

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.BuildConfig
import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.toAppError
import app.zanime.data.AccountStatus
import app.zanime.data.SpotifyLink
import app.zanime.data.SyncState
import app.zanime.data.UpdateCheck
import app.zanime.data.UpdatePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BootState {
    data object Loading : BootState
    data class Failed(val error: AppError) : BootState
    data class SignIn(val busy: Boolean = false, val problem: String? = null) : BootState
    data class Restricted(val status: AccountStatus) : BootState
    data class UpdateRequired(val policy: UpdatePolicy) : BootState
    data object Ready : BootState
}

/** Decides what the app may show: update, network, sign-in and account checks, in that order. */
class RootViewModel(private val graph: AppGraph) : ViewModel() {
    private val state = MutableStateFlow<BootState>(BootState.Loading)
    val boot: StateFlow<BootState> = state.asStateFlow()

    private val linkedTitle = MutableStateFlow<Int?>(null)
    val pendingTitle: StateFlow<Int?> = linkedTitle.asStateFlow()

    private val sharedLink = MutableStateFlow<SpotifyLink?>(null)
    val pendingMusic: StateFlow<SpotifyLink?> = sharedLink.asStateFlow()

    private val guestOffer = MutableStateFlow(0)
    val adoptOffer: StateFlow<Int> = guestOffer.asStateFlow()

    private val offer = MutableStateFlow<UpdatePolicy?>(null)

    /** A newer build the person hasn't answered yet. */
    val updateOffer: StateFlow<UpdatePolicy?> = offer.asStateFlow()

    private val news = MutableStateFlow(graph.whatsNew.pending(BuildConfig.VERSION_CODE))

    /** What changed in this build, until the person has read it once. */
    val whatsNew: StateFlow<String?> = news.asStateFlow()

    private var job: Job? = null
    private var updateCheck: Job? = null
    private var checkedAt = 0L
    private var retriedAutomatically = false

    init {
        start()
        viewModelScope.launch {
            graph.connectivity.changes.collect { online ->
                if (online && state.value is BootState.Failed && !retriedAutomatically) {
                    retriedAutomatically = true
                    start()
                }
            }
        }
        if (graph.auth.configured) {
            viewModelScope.launch {
                graph.auth.session.collect { session ->
                    if (session == null && state.value == BootState.Ready) state.value = BootState.SignIn()
                }
            }
            viewModelScope.launch {
                // The database refuses a banned account; ask it why.
                graph.sync.status.collect { sync ->
                    if (sync is SyncState.Failed && sync.error == AppError.Forbidden) recheckAccount()
                }
            }
        }
    }

    fun start() {
        job?.cancel()
        state.value = BootState.Loading
        job = viewModelScope.launch {
            val next = boot()
            if (next == BootState.Ready) retriedAutomatically = false
            state.value = next
            if (next == BootState.Ready) checkForUpdate()
        }
    }

    private suspend fun boot(): BootState {
        // The "update required" gate goes by the last answer from GitHub. Asking again here
        // would hold up the start; checkForUpdate() asks in the background once the app is up.
        val cached = graph.updates.cached()
        if (cached != null && cached.requiresUpdate(BuildConfig.VERSION_CODE)) return BootState.UpdateRequired(cached)
        if (!graph.connectivity.isConnected()) return BootState.Failed(AppError.Offline)

        if (graph.auth.configured) {
            return if (graph.auth.session.value == null) BootState.SignIn() else verifyAccount()
        }
        // Without sign-in, loading the home feed doubles as the reachability check.
        return try {
            graph.catalog.homeAnime()
            BootState.Ready
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when (val error = e.toAppError()) {
                AppError.Offline, AppError.Timeout -> BootState.Failed(blame(error))
                // Only the catalog is down; history, free comics and classics still work.
                else -> BootState.Ready
            }
        }
    }

    private suspend fun verifyAccount(): BootState = try {
        val status = graph.cloud.accountStatus()
        checkedAt = SystemClock.elapsedRealtime()
        if (status.restricted) {
            BootState.Restricted(status)
        } else {
            preload()
            BootState.Ready
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val error = e.toAppError()
        if (error == AppError.Unauthorized) {
            graph.auth.signOut()
            BootState.SignIn()
        } else {
            BootState.Failed(blame(error))
        }
    }

    private suspend fun preload() {
        try {
            graph.catalog.homeAnime()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Home shows its own error for the catalog.
        }
        viewModelScope.launch { graph.sync.sync() }
    }

    /** With working internet, an unreachable server is the server's problem, not the phone's. */
    private fun blame(error: AppError): AppError =
        if (error == AppError.Offline && graph.connectivity.isValidated()) AppError.Unavailable() else error

    fun signInUrl(): String = graph.auth.authorizeUrl()

    fun handleLink(uri: Uri?) {
        if (uri == null || uri.scheme != "zanime") return
        when (uri.host) {
            "auth-callback" -> completeSignIn(uri.toString())
            "title" -> linkedTitle.value = uri.lastPathSegment?.toIntOrNull()
        }
    }

    fun linkConsumed() {
        linkedTitle.value = null
    }

    /** Text shared to Zanime from another app. A Spotify link starts playing in the Music tab. */
    fun handleShare(text: String?) {
        val link = text?.let { SpotifyLink.find(it) } ?: return
        sharedLink.value = link
    }

    fun musicConsumed() {
        sharedLink.value = null
    }

    /** Looks for a newer build without holding anything up: the answer arrives when GitHub replies. */
    fun checkForUpdate() {
        if (updateCheck?.isActive == true || graph.updates.checkedRecently()) return
        updateCheck = viewModelScope.launch {
            val found = graph.updates.check() as? UpdateCheck.Found ?: return@launch
            val policy = found.policy
            when {
                policy.requiresUpdate(BuildConfig.VERSION_CODE) -> state.value = BootState.UpdateRequired(policy)
                policy.offersUpdate(BuildConfig.VERSION_CODE) && !graph.updates.isDismissed(policy) -> offer.value = policy
            }
        }
    }

    fun whatsNewSeen() {
        graph.whatsNew.markSeen(BuildConfig.VERSION_CODE)
        news.value = null
    }

    /** "Later" for the build on offer. The next build is offered again. */
    fun updateLater() {
        offer.value?.let { graph.updates.dismiss(it) }
        offer.value = null
    }

    private fun completeSignIn(callbackUrl: String) {
        if (!graph.auth.configured) return
        job?.cancel()
        state.value = BootState.SignIn(busy = true)
        job = viewModelScope.launch {
            try {
                graph.auth.completeSignIn(callbackUrl)
                val next = verifyAccount()
                if (next == BootState.Ready) guestOffer.value = graph.library.guestItems().size
                state.value = next
                if (next == BootState.Ready) checkForUpdate()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = e.toAppError()
                val detail = ((e as? AppException)?.error as? AppError.Unexpected)?.detail
                state.value = BootState.SignIn(problem = detail ?: error.code)
            }
        }
    }

    fun answerAdopt(accept: Boolean) {
        guestOffer.value = 0
        if (accept) {
            graph.library.adoptGuestItems()
            viewModelScope.launch { graph.sync.sync() }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            graph.auth.signOut()
            start()
        }
    }

    /** Re-checks the account when the app comes back after a while. */
    fun onResume() {
        if (SystemClock.elapsedRealtime() - checkedAt > RECHECK_AFTER) recheckAccount()
        if (state.value == BootState.Ready) checkForUpdate()
    }

    private fun recheckAccount() {
        if (!graph.auth.configured || graph.auth.session.value == null || state.value != BootState.Ready) return
        checkedAt = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            try {
                val status = graph.cloud.accountStatus()
                if (status.restricted) state.value = BootState.Restricted(status)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Try again at the next chance; a failed check never signs anyone out.
            }
        }
    }

    private companion object {
        const val RECHECK_AFTER = 15 * 60_000L
    }
}
