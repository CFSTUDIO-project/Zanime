package app.zanime.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.zanime.ui.LocalSettings
import app.zanime.ui.theme.Slant
import app.zanime.ui.theme.SmallSlant
import app.zanime.ui.theme.ZColors

enum class ButtonKind { Primary, Secondary, Quiet }

@Composable
fun ZButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
) {
    val colors = when (kind) {
        ButtonKind.Primary -> ButtonDefaults.buttonColors(containerColor = ZColors.Violet, contentColor = ZColors.Ink)
        ButtonKind.Secondary -> ButtonDefaults.buttonColors(containerColor = ZColors.Panel2, contentColor = ZColors.Text)
        ButtonKind.Quiet -> ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = ZColors.Tittle)
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = Slant,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ZChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val background by animateColorAsState(if (selected) ZColors.Violet else ZColors.Panel2, label = "chip")
    val content by animateColorAsState(if (selected) ZColors.Ink else ZColors.Text, label = "chipText")
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(SmallSlant)
            .background(background)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = content, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun ZIconButton(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = ZColors.Text) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(icon), contentDescription = description, tint = tint)
    }
}

/** Tap feedback for cards: the card dips slightly under the finger. */
@Composable
fun Modifier.pressable(label: String? = null, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val still = LocalSettings.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !still) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            onClickLabel = label,
            role = Role.Button,
            onClick = onClick,
        )
}
