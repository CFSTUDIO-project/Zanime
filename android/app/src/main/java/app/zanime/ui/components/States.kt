package app.zanime.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.ui.LocalSettings
import app.zanime.ui.errorMessage
import app.zanime.ui.theme.ZColors

/** A centred explanation with what to do next. */
@Composable
fun MessagePanel(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    broken: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (broken) {
            BrokenMark(Modifier.size(120.dp))
            Spacer(Modifier.height(16.dp))
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (detail != null) {
            Spacer(Modifier.height(8.dp))
            Text(detail, style = MaterialTheme.typography.labelSmall, color = ZColors.Faint)
        }
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            ZButton(action, onAction)
        }
    }
}

@Composable
fun ErrorPanel(error: AppError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val title = when (error) {
        AppError.Offline, AppError.Timeout -> stringResource(R.string.network_error_title)
        is AppError.Unavailable, AppError.RateLimited -> stringResource(R.string.temporarily_unavailable)
        else -> stringResource(R.string.error_title)
    }
    MessagePanel(
        title = title,
        body = errorMessage(error),
        modifier = modifier,
        detail = stringResource(R.string.error_code, error.code),
        broken = true,
        action = stringResource(R.string.retry),
        onAction = onRetry,
    )
}

@Composable
fun Spinner(modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = ZColors.Violet, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
    }
}

/** A soft sweep of light over placeholders while real content is on its way. */
@Composable
fun Modifier.shimmer(): Modifier {
    val base = background(ZColors.Panel)
    if (LocalSettings.current.reduceMotion) return base
    val transition = rememberInfiniteTransition(label = "shimmer")
    val sweep by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    return base.drawWithContent {
        drawContent()
        val x = size.width * sweep
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, ZColors.Panel2, Color.Transparent),
                start = Offset(x - size.width / 2, 0f),
                end = Offset(x + size.width / 2, size.height),
            ),
        )
    }
}

@Composable
fun RailPlaceholder(modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 20.dp)) {
        Box(Modifier.width(150.dp).height(20.dp).clip(MaterialTheme.shapes.extraSmall).shimmer())
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Box(Modifier.width(112.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.small).shimmer())
            }
        }
    }
}
