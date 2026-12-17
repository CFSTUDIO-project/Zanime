package app.zanime.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import app.zanime.AppGraph
import app.zanime.data.Settings

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }
val LocalSettings = compositionLocalOf { Settings() }
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Lets a cover fly from a list into the title page. Put it before the size modifiers. */
@Composable
fun Modifier.sharedCover(key: String?): Modifier {
    val shared = LocalSharedScope.current
    val scope = LocalNavScope.current
    if (key == null || shared == null || scope == null || LocalSettings.current.reduceMotion) return this
    return with(shared) {
        this@sharedCover.sharedElement(rememberSharedContentState(key), scope)
    }
}
