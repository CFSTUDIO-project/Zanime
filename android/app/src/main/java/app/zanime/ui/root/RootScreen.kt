package app.zanime.ui.root

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.R
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.ZButton
import app.zanime.ui.intro.IntroScreen
import app.zanime.ui.nav.MainApp
import app.zanime.ui.update.UpdateDialog
import app.zanime.ui.update.WhatsNewDialog
import app.zanime.ui.theme.ZColors

@Composable
fun RootScreen(root: RootViewModel) {
    val graph = LocalGraph.current
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val boot by root.boot.collectAsStateWithLifecycle()
    val linkedTitle by root.pendingTitle.collectAsStateWithLifecycle()
    val adoptCount by root.adoptOffer.collectAsStateWithLifecycle()
    val linkedMusic by root.pendingMusic.collectAsStateWithLifecycle()
    val updateOffer by root.updateOffer.collectAsStateWithLifecycle()
    val whatsNew by root.whatsNew.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val animationsOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    var introDone by rememberSaveable { mutableStateOf(!graph.settings.settings.value.showIntro) }
    val firstLaunch = remember { !graph.settings.settings.value.introSeen }

    CompositionLocalProvider(LocalSettings provides settings) {
        Box(Modifier.fillMaxSize().background(ZColors.Ink)) {
            AnimatedContent(
                targetState = boot,
                contentKey = { it::class },
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) },
                label = "boot",
            ) { state ->
                when (state) {
                    BootState.Loading -> Spinner()
                    is BootState.Failed -> NetworkErrorScreen(state.error, root::start)
                    is BootState.SignIn -> SignInScreen(state, root::signInUrl)
                    is BootState.Restricted -> RestrictedScreen(state.status, root::signOut)
                    is BootState.UpdateRequired -> UpdateRequiredScreen(state.policy)
                    BootState.Ready -> MainApp(linkedTitle, root::linkConsumed, linkedMusic, root::musicConsumed)
                }
            }

            if (!introDone) {
                IntroScreen(
                    firstLaunch = firstLaunch,
                    still = settings.reduceMotion || animationsOff,
                    onFinished = {
                        introDone = true
                        if (!settings.introSeen) graph.settings.update { it.copy(introSeen = true) }
                    },
                )
            }
        }

        // One pop-up at a time: the library question first, then a newer build, then what changed in this one.
        val offered = updateOffer
        val note = whatsNew
        val calm = introDone && boot == BootState.Ready && adoptCount == 0
        if (calm && offered != null) {
            UpdateDialog(offered, onLater = root::updateLater)
        } else if (calm && note != null) {
            WhatsNewDialog(note, onClose = root::whatsNewSeen)
        }

        if (introDone && boot == BootState.Ready && adoptCount > 0) {
            AlertDialog(
                onDismissRequest = { root.answerAdopt(false) },
                title = { Text(stringResource(R.string.adopt_title)) },
                text = { Text(stringResource(R.string.adopt_body, adoptCount)) },
                confirmButton = { ZButton(stringResource(R.string.adopt_yes), { root.answerAdopt(true) }) },
                dismissButton = {
                    ZButton(stringResource(R.string.adopt_no), { root.answerAdopt(false) }, kind = ButtonKind.Quiet)
                },
            )
        }
    }
}
