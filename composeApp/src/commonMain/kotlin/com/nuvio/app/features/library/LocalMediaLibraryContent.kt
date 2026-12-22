package com.nuvio.app.features.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomePosterCard

internal fun LazyListScope.LocalMediaLibraryContent(
    result: LocalMediaScanResult?,
    error: String?,
    onScanResult: (LocalMediaScanResult) -> Unit,
    onError: (String) -> Unit,
    onRefresh: () -> Unit,
    matches: Map<String, List<MetaPreview>> = emptyMap(),
    onPreviewClick: ((MetaPreview) -> Unit)? = null,
    onSaveMatch: ((MetaPreview) -> Unit)? = null,
    savedMatchKeys: Set<String> = emptySet(),
    searchExpanded: Boolean = false,
    showUnmatched: Boolean = false,
    onToggleSearch: () -> Unit = {},
    onToggleUnmatched: () -> Unit = {},
    onDownloadsClick: (() -> Unit)? = null,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    mediaFilter: String = "All",
    onMediaFilterChange: (String) -> Unit = {},
    sortOption: LocalMediaSortOption = LocalMediaSortOption.NAME_ASC,
    onSortOptionChange: (LocalMediaSortOption) -> Unit = {},
    onPlay: (LocalMediaEntry) -> Unit,
) {
    item(key = "local-media-toolbar") {
        var menuExpanded by rememberSaveable { mutableStateOf(false) }
        var pickerRequested by rememberSaveable { mutableStateOf(false) }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Your Media", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        result?.let { "${it.entries.size} local videos · ${it.folderName}" } ?: "Choose a folder on your device or SD card",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Media options")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Choose folder") },
                                onClick = {
                                    menuExpanded = false
                                    pickerRequested = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Rescan folder") },
                                onClick = {
                                    menuExpanded = false
                                    onRefresh()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sort: ${sortOption.label}") },
                                onClick = { menuExpanded = false },
                                trailingIcon = {
                                    Icon(Icons.Rounded.FilterList, contentDescription = null)
                                },
                            )
                            LocalMediaSortOption.values().forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        onSortOptionChange(option)
                                        menuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    TextButton(onClick = onToggleUnmatched) {
                        Text(
                            if (showUnmatched) "All" else "Unmatched",
                            color = if (showUnmatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = onToggleSearch) {
                        Icon(
                            if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchExpanded) "Close search" else "Search Your Media",
                        )
                    }
                }
            }
            LocalMediaFolderPicker(
                pickerRequested = pickerRequested,
                onPickerRequestHandled = { pickerRequested = false },
                onScanResult = onScanResult,
                onError = onError,
            )
            if (searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search Your Media") },
                    placeholder = { Text("Search movies, series or episodes") },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("All", "Movies", "Series").forEach { filter ->
                    Surface(
                        modifier = Modifier.clickable { onMediaFilterChange(filter) },
                        color = if (mediaFilter == filter) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.extraLarge,
                    ) {
                        Text(
                            filter,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            color = if (mediaFilter == filter) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (mediaFilter == filter) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            if (!error.isNullOrBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    val allEntries = result?.entries.orEmpty()
    val normalizedQuery = searchQuery.trim().lowercase()
    val searchedEntries = if (normalizedQuery.isEmpty()) allEntries else allEntries.filter { entry ->
        entry.displayName.lowercase().contains(normalizedQuery) ||
            entry.hint?.title?.lowercase()?.contains(normalizedQuery) == true
    }
    val typedEntries = when (mediaFilter) {
        "Movies" -> searchedEntries.filter { it.hint?.isEpisode != true }
        "Series" -> searchedEntries.filter { it.hint?.isEpisode == true }
        else -> searchedEntries
    }
    fun hasStrongMatch(entry: LocalMediaEntry): Boolean {
        val hint = entry.hint ?: return false
        val key = "${hint.title.lowercase()}|${hint.year ?: 0}|${if (hint.isEpisode) "tv" else "movie"}"
        return matches[key].orEmpty().any { candidate ->
            "${candidate.type}|${candidate.id}" in savedMatchKeys ||
                localMediaMatchConfidence(
                    sourceTitle = hint.title,
                    sourceYear = hint.year,
                    candidateTitle = candidate.name,
                    candidateYear = candidate.releaseInfo?.toIntOrNull(),
                ) == LocalMediaMatchConfidence.STRONG
        }
    }
    val entries = if (showUnmatched) typedEntries.filterNot(::hasStrongMatch) else typedEntries
    if (entries.isEmpty()) {
        item(key = "local-media-empty") {
            Text(
                when {
                    result == null -> "No folder selected yet."
                    allEntries.isEmpty() -> "No video files found in this folder."
                    mediaFilter != "All" && searchedEntries.isNotEmpty() ->
                        "No ${mediaFilter.lowercase()} match the current search."
                    else -> "No local videos match your search."
                },
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        val grouping = groupLocalMediaEntries(entries, sortOption)
        grouping.series.forEach { series ->
            item(key = "local-series-${series.title.lowercase()}") {
                LocalMediaSeriesHeader(
                    series = series,
                    matches = if (showUnmatched) matches else emptyMap(),
                    onPreviewClick = onPreviewClick,
                    onSaveMatch = onSaveMatch,
                    savedMatchKeys = savedMatchKeys,
                )
            }
            series.seasons.forEach { season ->
                item(key = "local-season-${series.title.lowercase()}-${season.seasonNumber}") {
                    LocalMediaSeasonSection(
                        seriesTitle = series.title,
                        season = season,
                        matches = matches,
                        onPreviewClick = onPreviewClick,
                        onSaveMatch = onSaveMatch,
                        savedMatchKeys = savedMatchKeys,
                        onPlay = onPlay,
                        showMatchCandidates = showUnmatched,
                    )
                }
            }
        }
        if (grouping.unclassified.isNotEmpty()) {
            item(key = "local-media-other-heading") {
                Text(
                    if (grouping.series.isEmpty()) "Videos" else "Movies & Other Videos",
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 16.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(grouping.unclassified, key = { it.uri }) { entry ->
                LocalMediaEntryCard(
                    entry, matches, onPreviewClick, onSaveMatch, savedMatchKeys, onPlay,
                    showMatchCandidates = showUnmatched,
                )
            }
        }
    }
}

@Composable
private fun LocalMediaSeasonSection(
    seriesTitle: String,
    season: LocalMediaSeasonGroup,
    matches: Map<String, List<MetaPreview>>,
    onPreviewClick: ((MetaPreview) -> Unit)?,
    onSaveMatch: ((MetaPreview) -> Unit)?,
    savedMatchKeys: Set<String>,
    onPlay: (LocalMediaEntry) -> Unit,
    showMatchCandidates: Boolean,
) {
    val expanded = rememberSaveable(seriesTitle, season.seasonNumber) { mutableStateOf(true) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .clickable { expanded.value = !expanded.value }
                .padding(start = 24.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (expanded.value) "⌄" else "›",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "Season ${season.seasonNumber}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "${season.episodes.size} episodes",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded.value) {
            season.episodes.forEach { entry ->
                LocalMediaEntryCard(
                    entry = entry,
                    matches = matches,
                    onPreviewClick = onPreviewClick,
                    onSaveMatch = onSaveMatch,
                    savedMatchKeys = savedMatchKeys,
                    onPlay = onPlay,
                    showMatchCandidates = showMatchCandidates,
                )
            }
        }
    }
}

@Composable
private fun LocalMediaSeriesHeader(
    series: LocalMediaSeriesGroup,
    matches: Map<String, List<MetaPreview>>,
    onPreviewClick: ((MetaPreview) -> Unit)?,
    onSaveMatch: ((MetaPreview) -> Unit)?,
    savedMatchKeys: Set<String>,
) {
    val firstHint = series.seasons.firstOrNull()?.episodes?.firstOrNull()?.hint
    val matchKey = firstHint?.let {
        "${it.title.lowercase()}|${it.year ?: 0}|tv"
    }
    val candidates = matchKey?.let(matches::get).orEmpty()

    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(series.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "${series.seasons.size} seasons · ${series.seasons.sumOf { it.episodes.size }} episodes",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (candidates.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(candidates, key = { "series-match-${it.type}|${it.id}" }) { candidate ->
                    val confidence = localMediaMatchConfidence(
                        sourceTitle = series.title,
                        sourceYear = firstHint?.year,
                        candidateTitle = candidate.name,
                        candidateYear = candidate.releaseInfo?.toIntOrNull(),
                    )
                    val isSaved = "${candidate.type}|${candidate.id}" in savedMatchKeys
                    Column(
                        modifier = Modifier.width(112.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        HomePosterCard(
                            item = candidate,
                            modifier = Modifier.fillMaxWidth(),
                            isInLibrary = isSaved,
                            onClick = {
                                if (!isSaved) onSaveMatch?.invoke(candidate)
                            },
                        )
                        Text(
                            confidence.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (isSaved) "In Library" else "Add to Library",
                            modifier = Modifier.clickable(enabled = !isSaved && onSaveMatch != null) {
                                onSaveMatch?.invoke(candidate)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalMediaEntryCard(
    entry: LocalMediaEntry,
    matches: Map<String, List<MetaPreview>>,
    onPreviewClick: ((MetaPreview) -> Unit)?,
    onSaveMatch: ((MetaPreview) -> Unit)?,
    savedMatchKeys: Set<String>,
    onPlay: (LocalMediaEntry) -> Unit,
    showMatchCandidates: Boolean = true,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable { onPlay(entry) },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.hint?.let { hint ->
                            if (hint.isEpisode) "${hint.title} · S${hint.season!!.toString().padStart(2, '0')}E${hint.episode!!.toString().padStart(2, '0')}"
                            else hint.title + (hint.year?.let { " ($it)" } ?: "")
                        } ?: entry.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        entry.displayName + (entry.sizeBytes?.let { " · ${formatLocalMediaBytes(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val hint = entry.hint
            val matchKey = hint?.let {
                "${it.title.lowercase()}|${it.year ?: 0}|${if (it.isEpisode) "tv" else "movie"}"
            }
            val candidates = matchKey?.let(matches::get).orEmpty()
            if (showMatchCandidates && candidates.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(candidates, key = { "${it.type}|${it.id}" }) { candidate ->
                        val confidence = localMediaMatchConfidence(
                            sourceTitle = hint?.title.orEmpty(),
                            sourceYear = hint?.year,
                            candidateTitle = candidate.name,
                            candidateYear = candidate.releaseInfo?.toIntOrNull(),
                        )
                        val isSaved = "${candidate.type}|${candidate.id}" in savedMatchKeys
                        Column(
                            modifier = Modifier.width(112.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            HomePosterCard(
                                item = candidate,
                                modifier = Modifier.fillMaxWidth(),
                                isInLibrary = isSaved,
                                onClick = {
                                    if (!isSaved) onSaveMatch?.invoke(candidate)
                                },
                            )
                            Text(
                                confidence.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (isSaved) "In Library" else "Add to Library",
                                modifier = Modifier.clickable(enabled = !isSaved && onSaveMatch != null) {
                                    onSaveMatch?.invoke(candidate)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatLocalMediaBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "${bytes / 1_073_741_824L} GB"
    bytes >= 1_048_576L -> "${bytes / 1_048_576L} MB"
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}


@Composable
private fun LocalMediaSortMenu(
    sortOption: LocalMediaSortOption,
    onSortOptionChange: (LocalMediaSortOption) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { expanded = true }) {
            Text("Sort: ${sortOption.label}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            LocalMediaSortOption.values().forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onSortOptionChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
