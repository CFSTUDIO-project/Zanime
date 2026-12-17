package app.zanime.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.zanime.R
import app.zanime.model.AiringStatus
import app.zanime.model.CatalogFilters
import app.zanime.model.Kind
import app.zanime.model.SearchRequest
import app.zanime.model.SortBy
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.countryLabel
import app.zanime.ui.formatLabel
import app.zanime.ui.statusLabel
import app.zanime.ui.theme.ZColors

@Composable
fun FilterSheet(request: SearchRequest, onApply: (SearchRequest) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(request) }
    var year by remember { mutableStateOf(request.year?.toString().orEmpty()) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = ZColors.Panel) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.filters), style = MaterialTheme.typography.headlineMedium)

            Group(stringResource(R.string.filter_sort)) {
                SortBy.entries.forEach { sort ->
                    ZChip(sortLabel(sort), draft.sort == sort, { draft = draft.copy(sort = sort) })
                }
            }
            Group(stringResource(R.string.filter_status)) {
                AiringStatus.entries.forEach { status ->
                    ZChip(statusLabel(status.name).orEmpty(), draft.status == status, {
                        draft = draft.copy(status = if (draft.status == status) null else status)
                    })
                }
            }
            val formats = when (draft.kind) {
                Kind.ANIME -> CatalogFilters.animeFormats
                Kind.MANGA -> CatalogFilters.comicFormats
                null -> CatalogFilters.animeFormats + CatalogFilters.comicFormats
            }
            Group(stringResource(R.string.filter_format)) {
                formats.forEach { format ->
                    ZChip(formatLabel(format).orEmpty(), draft.format == format, {
                        draft = draft.copy(format = if (draft.format == format) null else format)
                    })
                }
            }
            if (draft.kind != Kind.ANIME) {
                Group(stringResource(R.string.filter_country)) {
                    CatalogFilters.countries.forEach { country ->
                        ZChip(countryLabel(country).orEmpty(), draft.country == country, {
                            draft = draft.copy(country = if (draft.country == country) null else country)
                        })
                    }
                }
            }
            GroupTitle(stringResource(R.string.filter_year))
            OutlinedTextField(
                value = year,
                onValueChange = { value -> year = value.filter { it.isDigit() }.take(4) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Group(stringResource(R.string.filter_genres)) {
                CatalogFilters.genres.forEach { genre ->
                    ZChip(genre, genre in draft.genres, { draft = draft.copy(genres = draft.genres.toggle(genre)) })
                }
            }
            Group(stringResource(R.string.filter_tags)) {
                CatalogFilters.tags.forEach { tag ->
                    ZChip(tag, tag in draft.tags, { draft = draft.copy(tags = draft.tags.toggle(tag)) })
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ZButton(
                    stringResource(R.string.clear),
                    {
                        draft = SearchRequest(text = draft.text, kind = draft.kind)
                        year = ""
                    },
                    kind = ButtonKind.Secondary,
                )
                ZButton(
                    stringResource(R.string.filters_apply),
                    { onApply(draft.copy(year = year.toIntOrNull()?.takeIf { it in 1900..2100 })) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun Set<String>.toggle(value: String): Set<String> = if (value in this) this - value else this + value

@Composable
private fun ColumnScope.GroupTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
}

@Composable
private fun ColumnScope.Group(title: String, chips: @Composable FlowRowScope.() -> Unit) {
    GroupTitle(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
}

@Composable
fun sortLabel(sort: SortBy): String = stringResource(
    when (sort) {
        SortBy.RELEVANCE -> R.string.sort_relevance
        SortBy.POPULARITY -> R.string.sort_popularity
        SortBy.TRENDING -> R.string.sort_trending
        SortBy.SCORE -> R.string.sort_score
        SortBy.NEWEST -> R.string.sort_newest
    },
)
