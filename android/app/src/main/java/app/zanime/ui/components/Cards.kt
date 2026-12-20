package app.zanime.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zanime.R
import app.zanime.model.Media
import app.zanime.ui.LocalSettings
import app.zanime.ui.formatLabel
import app.zanime.ui.sharedCover
import app.zanime.ui.theme.Anton
import app.zanime.ui.theme.SmallSlant
import app.zanime.ui.theme.ZColors
import coil3.compose.AsyncImage

private val hexColor = Regex("#[0-9a-fA-F]{6}")

/** A cover image over a dimmed block of the artwork's own colour while it loads. */
@Composable
fun Cover(
    url: String?,
    colorHex: String?,
    description: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val placeholder = remember(colorHex) {
        colorHex?.takeIf { hexColor.matches(it) }
            ?.let { Color(android.graphics.Color.parseColor(it)).copy(alpha = 0.28f) }
            ?: ZColors.Panel2
    }
    Box(modifier.background(placeholder)) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = description,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun ScoreBadge(score: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(SmallSlant)
            .background(ZColors.Ink.copy(alpha = 0.86f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_star), contentDescription = null, tint = ZColors.Violet, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.score_short, score), style = MaterialTheme.typography.labelSmall, color = ZColors.Text)
    }
}

@Composable
fun PosterCard(media: Media, rail: String, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 124.dp) {
    val title = media.title.display(LocalSettings.current.titlePref)
    Column(modifier.width(width).pressable(onClick = onClick)) {
        Box {
            Cover(
                url = media.cover,
                colorHex = media.coverColor,
                description = null,
                modifier = Modifier
                    .sharedCover("$rail:${media.id}")
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small),
            )
            media.score?.let { ScoreBadge(it, Modifier.align(Alignment.BottomStart).padding(6.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PosterRail(media: List<Media>, rail: String, onOpen: (Media) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(media, key = { it.id }) { item -> PosterCard(item, rail, onClick = { onOpen(item) }) }
    }
}

/** A numbered row for ranked lists, where the number carries real information. */
@Composable
fun RankRow(rank: Int, media: Media, onClick: () -> Unit) {
    val title = media.title.display(LocalSettings.current.titlePref)
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            rank.toString(),
            fontFamily = Anton,
            style = MaterialTheme.typography.displaySmall,
            color = if (rank <= 3) ZColors.Violet else ZColors.Faint,
            modifier = Modifier.width(44.dp),
        )
        Cover(
            url = media.cover,
            colorHex = media.coverColor,
            description = null,
            modifier = Modifier.sharedCover("rank:${media.id}").size(54.dp, 78.dp).clip(MaterialTheme.shapes.extraSmall),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            MetaLine(listOfNotNull(formatLabel(media.format), media.year?.toString()))
        }
        media.score?.let { ScoreBadge(it) }
    }
}

/** The violet tile that marks a thumbnail as something to play. */
@Composable
fun PlayBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(30.dp).background(ZColors.Violet, MaterialTheme.shapes.extraSmall),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_play), null, tint = ZColors.Ink, modifier = Modifier.size(14.dp))
    }
}

/** Short facts about a title, spaced apart instead of joined with punctuation. */
@Composable
fun MetaLine(parts: List<String>, modifier: Modifier = Modifier) {
    if (parts.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        parts.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted, maxLines = 1) }
    }
}
