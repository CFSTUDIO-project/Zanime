package app.zanime.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.zanime.R
import app.zanime.ui.theme.ZColors
import androidx.compose.animation.AnimatedVisibility as PlainAnimatedVisibility

@Composable
fun TopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            ZIconButton(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Spacer(Modifier.width(4.dp))
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 26.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null) {
            ZButton(action, onAction, kind = ButtonKind.Quiet)
        }
    }
}

/** Text tabs with a slanted violet bar that slides to the selected one. */
@Composable
fun ZTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val bounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val x by animateFloatAsState(bounds[selected]?.first ?: 0f, spring(dampingRatio = 0.75f, stiffness = 450f), label = "tabX")
    val w by animateFloatAsState(bounds[selected]?.second ?: 0f, spring(dampingRatio = 0.9f, stiffness = 450f), label = "tabW")
    Box(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            labels.forEachIndexed { index, label ->
                Text(
                    label,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (index == selected) ZColors.Text else ZColors.Muted,
                    modifier = Modifier
                        .onGloballyPositioned { bounds[index] = it.positionInParent().x to it.size.width.toFloat() }
                        .selectable(selected = index == selected, onClick = { onSelect(index) }, role = Role.Tab)
                        .padding(vertical = 12.dp),
                )
            }
        }
        Canvas(Modifier.matchParentSize()) {
            if (w <= 0f) return@Canvas
            val height = 4.dp.toPx()
            val slant = 4.dp.toPx()
            val path = Path().apply {
                moveTo(x + slant, size.height - height)
                lineTo(x + w + slant, size.height - height)
                lineTo(x + w, size.height)
                lineTo(x, size.height)
                close()
            }
            drawPath(path, ZColors.Violet)
        }
    }
}

/**
 * AnimatedVisibility for a Box that sits inside a Column or Row. Called right there, Kotlin picks
 * the Column or Row version and reports a scope violation. Here no such receiver is in reach, so
 * the plain version is the only one that fits.
 */
@Composable
fun OverlayVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandIn(),
    exit: ExitTransition = shrinkOut() + fadeOut(),
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    PlainAnimatedVisibility(visible = visible, modifier = modifier, enter = enter, exit = exit, content = content)
}
