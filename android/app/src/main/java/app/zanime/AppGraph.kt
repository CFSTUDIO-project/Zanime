package app.zanime

import android.app.Application
import app.zanime.core.Connectivity
import app.zanime.core.Http
import app.zanime.data.AniListApi
import app.zanime.data.AuthRepository
import app.zanime.data.CatalogRepository
import app.zanime.data.CloudRepository
import app.zanime.data.FreeContentRepository
import app.zanime.data.LibraryStore
import app.zanime.data.OfficialRepository
import app.zanime.data.SecureStore
import app.zanime.data.SettingsStore
import app.zanime.data.SpotifyStore
import app.zanime.data.SyncManager
import app.zanime.data.UpdateChecker
import app.zanime.data.UpdateInstaller
import app.zanime.data.WhatsNew
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Everything with a lifetime as long as the process, wired by hand. */
class AppGraph(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http = Http.client()
    val connectivity = Connectivity(app)
    val settings = SettingsStore(app, defaultLanguage = if (Locale.getDefault().language == "in") "id" else "en")
    val library = LibraryStore(File(app.filesDir, "library"), scope)
    val auth = AuthRepository(http, SecureStore(app), BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY)
    val cloud = CloudRepository(http, auth, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY)
    val catalog = CatalogRepository(AniListApi(http))
    val free = FreeContentRepository(http)
    val official = OfficialRepository(http)
    val updates = UpdateChecker(app, http)
    val installer = UpdateInstaller(app, http, scope)
    val music = SpotifyStore(app, http)
    val whatsNew = WhatsNew(app)
    val sync = SyncManager(auth, cloud, library, scope)

    init {
        // The library and profile follow whoever is signed in; guests get their own.
        scope.launch {
            auth.session
                .distinctUntilChangedBy { it?.account?.userId }
                .onEach {
                    library.switchOwner(it?.account?.userId)
                    settings.switchOwner(it?.account?.userId)
                }
                .collect()
        }
    }
}
