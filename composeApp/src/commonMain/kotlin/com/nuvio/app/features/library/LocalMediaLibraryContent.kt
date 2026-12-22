package com.nuvio.app.features.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import com.nuvio.app.core.ui.NuvioDropdownChip
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.NuvioDropdownOption
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomePosterCard
import com.nuvio.app.features.home.components.PosterGridRow
import com.nuvio.app.features.home.components.posterGridColumnCountForWidth

internal fun LazyListScope.LocalMediaLibraryContent(
    result: LocalMediaScanResult?,
    error: String?,
    layoutMode: LibraryLayoutMode = LibraryLayoutMode.HORIZONTAL,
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 0.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                NuvioDropdownChip(
                    title = "Media type",
                    label = mediaFilter,
                    selectedKey = mediaFilter,
                    options = listOf(
                        NuvioDropdownOption(key = "All", label = "All"),
                        NuvioDropdownOption(key = "Movies", label = "Movies"),
                        NuvioDropdownOption(key = "Series", label = "Series"),
                    ),
                    enabled = true,
                    onSelected = { option -> onMediaFilterChange(option.key) },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Media options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 5.dp,
                            ) {
                                Column(modifier = Modifier.width(224.dp).padding(vertical = 6.dp)) {
                                    Text(
                                        "YOUR MEDIA",
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Choose folder") },
                                        leadingIcon = { Icon(Icons.Rounded.Movie, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            pickerRequested = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Rescan folder") },
                                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onRefresh()
                                        },
                                    )
                                    androidx.compose.material3.HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 5.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sort by  ·  ${sortOption.label}") },
                                        leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null) },
                                        onClick = { menuExpanded = false },
                                    )
                                    LocalMediaSortOption.values().forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.label) },
                                            onClick = {
                                                onSortOptionChange(option)
                                                menuExpanded = false
                                            },
                                            trailingIcon = {
                                                if (option == sortOption) {
                                                    Icon(Icons.Rounded.Check, contentDescription = "Selected")
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (showUnmatched) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        TextButton(onClick = onToggleUnmatched) {
                            Text(
                                if (showUnmatched) "Matched" else "Unmatched",
                                color = if (showUnmatched) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(onClick = onToggleSearch) {
                        Icon(
                            if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchExpanded) "Close search" else "Search Your Media",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                NuvioInputField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = "Search movies, series or episodes",
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(NuvioTokens.Radius.xl),
                    modifier = Modifier.fillMaxWidth(),
                    trailingContent = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
            }
            if (!error.isNullOrBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    item(key = "local-media-results") {
        val filteredEntries = remember(result, matches, searchQuery, mediaFilter, showUnmatched, savedMatchKeys) {
            val allEntries = result?.entries.orEmpty()
            val normalizedQuery = normalizeLocalMediaMatchTitle(searchQuery)
            val searchedEntries = if (normalizedQuery.isEmpty()) allEntries else allEntries.filter { entry ->
                normalizeLocalMediaMatchTitle(entry.displayName).contains(normalizedQuery) ||
                    entry.hint?.title?.let(::normalizeLocalMediaMatchTitle)?.contains(normalizedQuery) == true
            }
            val typedEntries = when (mediaFilter) {
                "Movies" -> searchedEntries.filter { it.hint?.isEpisode != true }
                "Series" -> searchedEntries.filter { it.hint?.isEpisode == true }
                else -> searchedEntries
            }
            fun hasStrongMatch(entry: LocalMediaEntry): Boolean {
                val hint = entry.hint ?: return false
                val key = "${hint.title.lowercase()}|${hint.year ?: 0}|${if (hint.isEpisode) "tv" else "movie"}"
                val expectedType = if (hint.isEpisode) "series" else "movie"
                val candidates = matches[key].orEmpty().filter { it.type.equals(expectedType, ignoreCase = true) }
                if (candidates.any { "${it.type}|${it.id}" in savedMatchKeys }) return true

                val exactTitleMatches = candidates.filter {
                    normalizeLocalMediaMatchTitle(it.name) == normalizeLocalMediaMatchTitle(hint.title)
                }
                if (exactTitleMatches.any {
                        localMediaMatchConfidence(
                            sourceTitle = hint.title,
                            sourceYear = hint.year,
                            candidateTitle = it.name,
                            candidateYear = localMediaReleaseYear(it.releaseInfo),
                        ) == LocalMediaMatchConfidence.STRONG
                    }
                ) return true

                return exactTitleMatches.size == 1 &&
                    localMediaReleaseYear(exactTitleMatches.single().releaseInfo) == null
            }
            val visibleEntries = if (showUnmatched) {
                typedEntries.filterNot(::hasStrongMatch)
            } else {
                typedEntries.filter(::hasStrongMatch)
            }
            Triple(allEntries, searchedEntries.isNotEmpty(), visibleEntries)
        }
        val allEntries = filteredEntries.first
        val hasSearchResults = filteredEntries.second
        val entries = filteredEntries.third
        if (entries.isEmpty()) {
            Text(
                when {
                    result == null -> "No folder selected yet."
                    allEntries.isEmpty() -> "No video files found in this folder."
                    mediaFilter != "All" && hasSearchResults ->
                        "No ${mediaFilter.lowercase()} match the current search."
                    showUnmatched -> "No unmatched videos found."
                    else -> "No matched videos found yet. Open Unmatched to review files that need matching."
                },
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            val grouping = remember(entries, sortOption) { groupLocalMediaEntries(entries, sortOption) }
            LocalMediaPosterBrowser(
                grouping = grouping,
                matches = matches,
                onPreviewClick = onPreviewClick,
                onPlay = onPlay,
                layoutMode = layoutMode,
            )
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
                        candidateYear = localMediaReleaseYear(candidate.releaseInfo),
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


@Composable
private fun LocalMediaPosterBrowser(
    grouping: LocalMediaGrouping,
    matches: Map<String, List<MetaPreview>>,
    onPreviewClick: ((MetaPreview) -> Unit)?,
    onPlay: (LocalMediaEntry) -> Unit,
    layoutMode: LibraryLayoutMode,
) {
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val allPosters = remember(grouping, matches) { buildList {
        grouping.series.forEach { series ->
            val firstHint = series.seasons.firstOrNull()?.episodes?.firstOrNull()?.hint
            val matchKey = firstHint?.let { "${it.title.lowercase()}|${it.year ?: 0}|tv" }
            val metadata = matchKey?.let { matches[it].orEmpty() }
                ?.firstOrNull { it.type.equals("series", true) }
                ?: matchKey?.let { matches[it].orEmpty().firstOrNull() }
            add(
                LocalMediaPosterItem(
                    key = "series:${series.title.lowercase()}",
                    title = series.title,
                    type = "series",
                    preview = metadata ?: MetaPreview(
                        id = "local-series:${series.title.lowercase()}",
                        type = "series",
                        name = series.title,
                    ),
                    series = series,
                    movie = null,
                ),
            )
        }
        grouping.unclassified.forEach { entry ->
            val hint = entry.hint
            val title = hint?.title?.takeIf { it.isNotBlank() } ?: entry.displayName
            val matchKey = hint?.let { "${it.title.lowercase()}|${it.year ?: 0}|movie" }
            val metadata = matchKey?.let { matches[it].orEmpty() }
                ?.firstOrNull { it.type.equals("movie", true) }
                ?: matchKey?.let { matches[it].orEmpty().firstOrNull() }
            add(
                LocalMediaPosterItem(
                    key = "movie:${entry.uri}",
                    title = title,
                    type = "movie",
                    preview = metadata ?: MetaPreview(
                        id = "local-movie:${entry.uri}",
                        type = "movie",
                        name = title,
                    ),
                    series = null,
                    movie = entry,
                ),
            )
        }
    } }
    val selected = allPosters.firstOrNull { it.key == selectedKey }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (selected == null) {
            if (layoutMode == LibraryLayoutMode.HORIZONTAL) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(allPosters, key = { it.key }) { poster ->
                        HomePosterCard(
                            item = poster.preview,
                            modifier = Modifier.width(148.dp),
                            onClick = {
                                val isResolvedMetadata = !poster.preview.id.startsWith("local-")
                                if (isResolvedMetadata && onPreviewClick != null) {
                                    onPreviewClick(poster.preview)
                                } else {
                                    selectedKey = poster.key
                                }
                            },
                        )
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columnCount = posterGridColumnCountForWidth(maxWidth)
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        allPosters.chunked(columnCount).forEach { rowPosters ->
                            PosterGridRow(
                                items = rowPosters.map { it.preview },
                                columns = columnCount,
                                modifier = Modifier.fillMaxWidth(),
                                onPosterClick = { preview ->
                                    val poster = rowPosters.firstOrNull {
                                        it.preview.id == preview.id && it.preview.type == preview.type
                                    } ?: return@PosterGridRow
                                    val isResolvedMetadata = !poster.preview.id.startsWith("local-")
                                    if (isResolvedMetadata && onPreviewClick != null) {
                                        onPreviewClick(poster.preview)
                                    } else {
                                        selectedKey = poster.key
                                    }
                                },
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(onClick = { selectedKey = null }) { Text("‹ Your Media") }
                Text(
                    selected.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                val artwork = selected.preview.banner ?: selected.preview.poster
                if (!artwork.isNullOrBlank()) {
                    AsyncImage(
                        model = artwork,
                        contentDescription = selected.title,
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {}
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        selected.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                    )
                    val metaLine = listOfNotNull(
                        selected.preview.releaseInfo,
                        selected.preview.status,
                        selected.preview.imdbRating?.let { "IMDb $it" },
                    ).joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(metaLine, color = MaterialTheme.colorScheme.inverseOnSurface)
                    }
                }
            }
            selected.preview.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected.series != null) {
                selected.series.seasons.forEach { season ->
                    Text(
                        "Season ${season.seasonNumber} · ${season.episodes.size} episodes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    season.episodes.forEach { episode ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onPlay(episode) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.Movie, contentDescription = null)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "S${episode.hint?.season?.toString()?.padStart(2, '0') ?: "01"}E${episode.hint?.episode?.toString()?.padStart(2, '0') ?: "??"}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        episode.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Rounded.Movie, contentDescription = "Play")
                            }
                        }
                    }
                }
            } else {
                selected.movie?.let { movie ->
                    TextButton(onClick = { onPlay(movie) }) {
                        Icon(Icons.Rounded.Movie, contentDescription = null)
                        Text("Play")
                    }
                }
            }
        }
    }
}

private data class LocalMediaPosterItem(
    val key: String,
    val title: String,
    val type: String,
    val preview: MetaPreview,
    val series: LocalMediaSeriesGroup?,
    val movie: LocalMediaEntry?,
)
