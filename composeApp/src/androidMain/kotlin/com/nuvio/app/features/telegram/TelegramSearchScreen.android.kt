package com.nuvio.app.features.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomePosterCard
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.Menu
import com.nuvio.app.core.ui.MenuItem
import com.nuvio.app.features.library.LocalMediaFilenameHint
import com.nuvio.app.features.library.LocalMediaFolderPicker
import com.nuvio.app.features.streams.StreamBadgePlacement
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamCard
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.tmdb.TmdbMetadataService
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
actual fun TelegramSearchScreen(
    onPlayVideo: (
        sourceUrl: String,
        title: String,
        metaId: String,
        metaType: String,
        poster: String?,
        sourceFilename: String,
        seasonNumber: Int?,
        episodeNumber: Int?,
    ) -> Unit,
) {
    val auth by TelegramTdlibPlatform.state.collectAsStateWithLifecycle()
    val searchState by TelegramTdlibPlatform.publicSearch.collectAsStateWithLifecycle()
    val downloads by TelegramTdlibPlatform.downloads.collectAsStateWithLifecycle()
    val chats by TelegramTdlibPlatform.chats.collectAsStateWithLifecycle()
    val selectedChats by TelegramTdlibPlatform.selectedChats.collectAsStateWithLifecycle()
    val personalVideos by TelegramTdlibPlatform.videos.collectAsStateWithLifecycle()
    val matchedItems by TelegramTdlibPlatform.matches.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var titleResults by remember { mutableStateOf<List<MetaPreview>>(emptyList()) }
    var selectedTitle by remember { mutableStateOf<MetaPreview?>(null) }
    var seasons by remember { mutableStateOf<List<com.nuvio.app.features.tmdb.TmdbSeriesSeasonOption>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<com.nuvio.app.features.tmdb.TmdbSeriesEpisodeOption>>(emptyList()) }
    var selectedSeason by remember { mutableStateOf<Int?>(null) }
    var selectedEpisode by remember { mutableStateOf<Int?>(null) }
    var loadingTitles by remember { mutableStateOf(false) }
    var loadingSeasons by remember { mutableStateOf(false) }
    var loadingEpisodes by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sharedFolderPickerRequested by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var attemptedTitleQueries by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(auth.status) {
        if (auth.status == TelegramAuthStatus.AUTHORIZED) {
            TelegramTdlibPlatform.loadChats()
            TelegramTdlibPlatform.importCompletedDownloadsToYourMedia()
        }
    }

    LaunchedEffect(searchState.results) {
        if (searchState.results.isNotEmpty()) {
            TelegramTdlibPlatform.importCompletedDownloadsToYourMedia()
        }
    }

    // Match Nuvio Search: discover TMDB titles automatically as the query settles.
    LaunchedEffect(query, searchExpanded) {
        if (!searchExpanded) return@LaunchedEffect
        val text = query.trim()
        if (text.isBlank()) {
            loadingTitles = false
            titleResults = emptyList()
            selectedTitle = null
            seasons = emptyList()
            episodes = emptyList()
            selectedSeason = null
            selectedEpisode = null
            attemptedTitleQueries = emptySet()
            error = null
            TelegramTdlibPlatform.clearPublicSearch()
            return@LaunchedEffect
        }

        delay(350)
        loadingTitles = true
        error = null
        titleResults = emptyList()
        selectedTitle = null
        attemptedTitleQueries = emptySet()
        seasons = emptyList()
        episodes = emptyList()
        selectedSeason = null
        selectedEpisode = null
        TelegramTdlibPlatform.clearPublicSearch()
        try {
            val movieRequest = async {
                TmdbMetadataService.searchLocalMedia(text, null, false)
            }
            val seriesRequest = async {
                TmdbMetadataService.searchLocalMedia(text, null, true)
            }
            titleResults = (movieRequest.await() + seriesRequest.await())
                .distinctBy { it.type + ":" + it.id }
                .sortedByDescending { it.popularity ?: 0.0 }
            if (titleResults.isEmpty()) {
                error = "No TMDB titles found. Check your TMDB settings or try another title."
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            error = failure.message ?: "Could not search TMDB titles."
        } finally {
            loadingTitles = false
        }
    }

    LaunchedEffect(selectedTitle?.id) {
        val title = selectedTitle ?: return@LaunchedEffect
        val aliases = runCatching {
            TmdbMetadataService.fetchAlternativeTitles(title.id, title.type)
        }.getOrDefault(emptyList())
        if (selectedTitle?.id == title.id) {
            selectedTitle = title.copy(alternativeTitles = aliases)
        }
    }

    val targetAliases = remember(selectedTitle) {
        val title = selectedTitle ?: return@remember emptyList()
        (listOfNotNull(title.originalTitle) + title.alternativeTitles)
            .map(String::trim)
            .filter { it.isNotBlank() && !it.equals(title.name, true) }
            .distinctBy { it.lowercase() }
    }
    val targetHint = remember(selectedTitle, selectedSeason, selectedEpisode) {
        selectedTitle?.let { title ->
            LocalMediaFilenameHint(
                title = title.name,
                year = if (title.type.equals("movie", true)) title.releaseInfo?.take(4)?.toIntOrNull() else null,
                season = selectedSeason,
                episode = selectedEpisode,
            )
        }
    }
    val rankedResults = remember(searchState.results, targetHint, targetAliases) {
        val hint = targetHint ?: return@remember emptyList()
        searchState.results.mapNotNull { result ->
            val score = TelegramMediaMatchScorer.scoreFile(
                target = hint,
                fileName = result.video.fileName,
                caption = result.video.caption,
                aliases = targetAliases,
            ) ?: return@mapNotNull null
            Triple(result, score, TelegramMediaMatchScorer.qualityScore(result.video.fileName))
        }.sortedWith(
            compareByDescending<Triple<TelegramPublicSearchResult, Int, Int>> { it.second }
                .thenByDescending { it.third }
                .thenByDescending { it.first.messageDate },
        )
    }

    LaunchedEffect(
        selectedTitle?.id,
        selectedTitle?.alternativeTitles,
        selectedSeason,
        selectedEpisode,
        searchState.query,
        searchState.results.size,
        rankedResults.size,
        searchState.isLoading,
        auth.status,
        attemptedTitleQueries,
    ) {
        val title = selectedTitle ?: return@LaunchedEffect
        if (
            auth.status != TelegramAuthStatus.AUTHORIZED ||
            attemptedTitleQueries.size >= 2 ||
            searchState.query !in attemptedTitleQueries ||
            rankedResults.isNotEmpty() ||
            searchState.isLoading ||
            searchState.errorMessage != null ||
            searchState.freeSearchLimitReached
        ) return@LaunchedEffect
        val suffix = if (title.type.equals("series", true)) {
            val season = selectedSeason ?: return@LaunchedEffect
            val episode = selectedEpisode ?: return@LaunchedEffect
            " S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
        } else ""
        val nextAlias = (listOfNotNull(title.originalTitle) + title.alternativeTitles)
            .map(String::trim)
            .filter { it.isNotBlank() && !it.equals(title.name, true) }
            .map { it + suffix }
            .firstOrNull { it !in attemptedTitleQueries }
        if (nextAlias != null) {
            attemptedTitleQueries = attemptedTitleQueries + nextAlias
            TelegramTdlibPlatform.searchPublicPosts(nextAlias)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 720.dp).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "telegram-toolbar") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (searchExpanded) "Search" else "Telegram",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Box {
                            IconButton(onClick = { folderMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Telegram options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Menu(
                                expanded = folderMenuExpanded,
                                onDismissRequest = { folderMenuExpanded = false },
                            ) {
                                Text(
                                    "TELEGRAM",
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                MenuItem(
                                    text = "Choose shared Your Media folder",
                                    onClick = {
                                        folderMenuExpanded = false
                                        sharedFolderPickerRequested = true
                                    },
                                )
                            }
                        }
                        IconButton(onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) {
                                query = ""
                                titleResults = emptyList()
                                selectedTitle = null
                                TelegramTdlibPlatform.clearPublicSearch()
                            }
                        }) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (searchExpanded) "Close Telegram search" else "Search Telegram",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                LocalMediaFolderPicker(
                    pickerRequested = sharedFolderPickerRequested,
                    onPickerRequestHandled = { sharedFolderPickerRequested = false },
                    onScanResult = { TelegramTdlibPlatform.importCompletedDownloadsToYourMedia() },
                    onError = { error = it },
                )
                if (searchExpanded) {
                    NuvioInputField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Search movies, series or episodes",
                        textStyle = MaterialTheme.typography.bodyLarge,
                        shape = RoundedCornerShape(NuvioTokens.Radius.xl),
                        modifier = Modifier.fillMaxWidth(),
                        trailingContent = if (query.isNotBlank()) {
                            {
                                IconButton(
                                    onClick = {
                                        query = ""
                                        titleResults = emptyList()
                                        selectedTitle = null
                                        TelegramTdlibPlatform.clearPublicSearch()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                    Text(
                        "Search titles through TMDB, then match public Telegram posts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (auth.status != TelegramAuthStatus.AUTHORIZED && !searchExpanded) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Connect your Telegram account", style = MaterialTheme.typography.titleMedium)
                        Text("Your personal sources and Telegram playback require sign-in. Public title discovery through TMDB remains available separately.")
                    }
                }
            }
        } else if (!searchExpanded) {
            item {
                Text("Your Telegram sources", style = MaterialTheme.typography.titleMedium)
                Text(
                    "These are the personal channels and chats you selected. They do not restrict the global public search.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selected: ${selectedChats.size}", style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = {
                            runCatching { TelegramTdlibPlatform.indexSelectedChats() }
                                .onFailure { error = it.message ?: "Could not scan selected sources" }
                        },
                        enabled = selectedChats.isNotEmpty(),
                    ) { Text("Scan selected sources") }
                }
            }
            val selectedSourceItems = chats.filter { it.id in selectedChats }
            items(selectedSourceItems, key = { "personal-source:${it.id}" }) { chat ->
                Card(Modifier.fillMaxWidth().clickable {
                    runCatching { TelegramTdlibPlatform.indexChat(chat.id) }
                        .onFailure { error = it.message ?: "Could not scan this source" }
                }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(chat.title, style = MaterialTheme.typography.titleMedium)
                        Text("Tap to scan recent videos", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (selectedSourceItems.isEmpty()) {
                item { Text("No personal sources selected yet. Choose channels or bots from Settings → Telegram.") }
            }
            items(personalVideos, key = { "personal-video:${it.chatId}:${it.messageId}" }) { video ->
                val matched = matchedItems[video.fileId]
                val state = downloads[video.fileId]
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(video.fileName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            matched?.name ?: video.caption.ifBlank { "Telegram video" },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                runCatching {
                                    val hint = com.nuvio.app.features.library.LocalMediaFilenameParser.parse(video.fileName)
                                    val streamUrl = TelegramTdlibPlatform.streamVideo(video.fileId)
                                    onPlayVideo(
                                        streamUrl,
                                        matched?.name ?: hint?.title ?: video.fileName,
                                        matched?.id.orEmpty(),
                                        matched?.type ?: if (hint?.isEpisode == true) "series" else "movie",
                                        matched?.poster,
                                        video.fileName,
                                        hint?.season,
                                        hint?.episode,
                                    )
                                }.onFailure { error = it.message ?: "Could not start Telegram playback" }
                            }) { Text("Play") }
                            Button(
                                onClick = { TelegramTdlibPlatform.downloadVideo(video.fileId) },
                                enabled = state != TelegramDownloadState.COMPLETE &&
                                    state != TelegramDownloadState.DOWNLOADING &&
                                    state != TelegramDownloadState.STARTING,
                            ) { Text(if (state == TelegramDownloadState.COMPLETE) "Downloaded" else "Download") }
                        }
                    }
                }
            }
        } else {
            item {
                Button(onClick = { searchExpanded = false }) { Text("Collapse search") }
                if (auth.status != TelegramAuthStatus.AUTHORIZED) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Telegram connection required", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "You can search and identify titles with TMDB now. Connect Telegram in Settings to query public posts and play or download Telegram results.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            if (searchExpanded && (loadingTitles || loadingSeasons || loadingEpisodes || searchState.isLoading)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(
                            when {
                                loadingTitles -> "Finding TMDB titles…"
                                loadingSeasons -> "Loading seasons…"
                                loadingEpisodes -> "Loading episodes…"
                                else -> "Searching public Telegram posts…"
                            },
                        )
                    }
                }
            }

            if (searchExpanded && titleResults.isNotEmpty() && selectedTitle == null) {
                item { Text("TMDB titles", style = MaterialTheme.typography.titleMedium) }
                items(titleResults, key = { it.type + ":" + it.id }) { title ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        HomePosterCard(
                            item = title,
                            modifier = Modifier.size(width = 104.dp, height = 156.dp),
                            onClick = {
                                selectedTitle = title
                                selectedSeason = null
                                selectedEpisode = null
                                episodes = emptyList()
                                error = null
                                if (title.type.equals("series", true)) {
                                    loadingSeasons = true
                                    scope.launch {
                                        seasons = runCatching {
                                            TmdbMetadataService.fetchSeriesSeasons(title.id)
                                        }.getOrElse {
                                            error = it.message ?: "Could not load seasons from TMDB"
                                            emptyList()
                                        }
                                        loadingSeasons = false
                                        if (seasons.isEmpty() && error == null) {
                                            error = "No seasons were returned by TMDB."
                                        }
                                    }
                                } else {
                                    seasons = emptyList()
                                    if (auth.status == TelegramAuthStatus.AUTHORIZED) {
                                        attemptedTitleQueries = setOf(title.name)
                                        TelegramTdlibPlatform.searchPublicPosts(title.name)
                                    }
                                }
                            },
                        )
                        Column(
                            Modifier.weight(1f).padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(title.name, style = MaterialTheme.typography.titleMedium)
                            if (!title.originalTitle.isNullOrBlank() && !title.originalTitle.equals(title.name, true)) {
                                Text("Original: ${title.originalTitle}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "${title.type} · ${title.releaseInfo.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text("Select this title to continue", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (searchExpanded) selectedTitle?.let { title ->
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        HomePosterCard(
                            item = title,
                            modifier = Modifier.size(width = 104.dp, height = 156.dp),
                        )
                        Column(
                            Modifier.weight(1f).padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(title.name, style = MaterialTheme.typography.titleMedium)
                            if (!title.originalTitle.isNullOrBlank() && !title.originalTitle.equals(title.name, true)) {
                                Text("Original: ${title.originalTitle}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("${title.type} · ${title.releaseInfo.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                selectedTitle = null
                                selectedSeason = null
                                selectedEpisode = null
                                episodes = emptyList()
                                TelegramTdlibPlatform.clearPublicSearch()
                            }) { Text("Choose another title") }
                        }
                    }
                }

                if (title.type.equals("series", true)) {
                    item { Text("Choose season", style = MaterialTheme.typography.titleMedium) }
                    items(seasons, key = { it.seasonNumber }) { season ->
                        Card(
                            Modifier.fillMaxWidth().clickable {
                                selectedSeason = season.seasonNumber
                                selectedEpisode = null
                                TelegramTdlibPlatform.clearPublicSearch()
                                loadingEpisodes = true
                                scope.launch {
                                    episodes = runCatching {
                                        TmdbMetadataService.fetchSeasonEpisodes(title.id, season.seasonNumber)
                                    }.getOrElse {
                                        error = it.message ?: "Could not load this season's episodes"
                                        emptyList()
                                    }
                                    loadingEpisodes = false
                                }
                            },
                        ) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(season.name, modifier = Modifier.weight(1f))
                                Text("${season.episodeCount} episodes", style = MaterialTheme.typography.bodySmall)
                                if (selectedSeason == season.seasonNumber) Text("Selected", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (selectedSeason != null) {
                        item { Text("Choose episode", style = MaterialTheme.typography.titleMedium) }
                        items(episodes, key = { it.episodeNumber }) { episode ->
                            Card(
                                Modifier.fillMaxWidth().clickable {
                                    selectedEpisode = episode.episodeNumber
                                    TelegramTdlibPlatform.clearPublicSearch()
                                    if (auth.status == TelegramAuthStatus.AUTHORIZED && selectedSeason != null) {
                                        val episodeQuery = "${title.name} S${selectedSeason!!.toString().padStart(2, '0')}E${episode.episodeNumber.toString().padStart(2, '0')}"
                                        attemptedTitleQueries = setOf(episodeQuery)
                                        TelegramTdlibPlatform.searchPublicPosts(episodeQuery)
                                    }
                                },
                            ) {
                                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("E${episode.episodeNumber}", style = MaterialTheme.typography.titleSmall)
                                    Text(episode.name, modifier = Modifier.weight(1f))
                                    if (selectedEpisode == episode.episodeNumber) Text("Selected", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                val canSearch = title.type.equals("movie", true) ||
                    (selectedSeason != null && selectedEpisode != null)
                if (canSearch) {
                    item {
                        Button(
                            onClick = {
                                val searchQuery = if (title.type.equals("series", true)) {
                                    "${title.name} S${selectedSeason!!.toString().padStart(2, '0')}E${selectedEpisode!!.toString().padStart(2, '0')}"
                                } else {
                                    title.name
                                }
                                error = null
                                attemptedTitleQueries = setOf(searchQuery)
                                TelegramTdlibPlatform.searchPublicPosts(searchQuery)
                            },
                            enabled = auth.status == TelegramAuthStatus.AUTHORIZED && !searchState.isLoading,
                        ) {
                            Text(
                                when {
                                    auth.status != TelegramAuthStatus.AUTHORIZED -> "Connect Telegram to search links"
                                    searchState.isLoading -> "Searching…"
                                    else -> "Search Telegram links"
                                },
                            )
                        }
                        if (title.type.equals("series", true)) {
                            Text("Selected: S${selectedSeason} · E${selectedEpisode}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (searchExpanded && searchState.freeSearchLimitReached) {
                item {
                    Text(
                        "Telegram's free public-search allowance is exhausted. NuvioMS will not spend Telegram Stars.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (searchExpanded && !searchState.errorMessage.isNullOrBlank()) {
                item { Text(searchState.errorMessage!!, color = MaterialTheme.colorScheme.error) }
            }
            if (
                searchExpanded &&
                selectedTitle != null &&
                searchState.query.isNotBlank() &&
                searchState.results.isEmpty() &&
                !searchState.isLoading &&
                searchState.errorMessage == null &&
                !searchState.freeSearchLimitReached
            ) {
                item { Text("No matching public Telegram video links were found for this title and episode.") }
            }

            if (searchExpanded && searchState.results.isNotEmpty()) {
                item {
                    Text(
                        "Matched links · ${rankedResults.size}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Only files matching the selected title are shown. Series results must match the exact season and episode.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                items(rankedResults, key = { "${it.first.video.chatId}:${it.first.video.messageId}" }) { ranked ->
                    val result = ranked.first
                    val video = result.video
                    val downloadState = downloads[video.fileId]
                    val qualityLabel = when (ranked.third) {
                        4 -> "2160p / 4K"
                        3 -> "1080p"
                        2 -> "720p"
                        1 -> "480p"
                        else -> "Quality unknown"
                    }
                    val streamItem = remember(result, ranked.second, qualityLabel) {
                        StreamItem(
                            name = video.fileName,
                            description = buildString {
                                append(result.sourceTitle)
                                append(" · Match ${ranked.second}% · ")
                                append(qualityLabel)
                                if (video.caption.isNotBlank()) {
                                    append(" · ")
                                    append(video.caption)
                                }
                            },
                            addonName = "Telegram",
                            addonId = "telegram:public",
                            behaviorHints = StreamBehaviorHints(
                                videoSize = video.totalBytes.takeIf { it > 0L },
                                filename = video.fileName,
                            ),
                        )
                    }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            StreamCard(
                                stream = streamItem,
                                enabled = true,
                                appendInstantServiceToDefaultName = false,
                                showFileSizeBadges = true,
                                showAddonLogo = false,
                                badgePlacement = StreamBadgePlacement.TOP,
                                onClick = {
                                    runCatching {
                                        selectedTitle?.let { TelegramTdlibPlatform.saveMatch(video.fileId, it) }
                                        val streamUrl = TelegramTdlibPlatform.streamVideo(video.fileId)
                                        onPlayVideo(
                                            streamUrl,
                                            selectedTitle?.name ?: video.fileName,
                                            selectedTitle?.id ?: "",
                                            selectedTitle?.type ?: "movie",
                                            selectedTitle?.poster,
                                            video.fileName,
                                            selectedSeason,
                                            selectedEpisode,
                                        )
                                    }.onFailure { error = it.message ?: "Could not start Telegram playback" }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    selectedTitle?.let { TelegramTdlibPlatform.saveMatch(video.fileId, it) }
                                    TelegramTdlibPlatform.downloadVideo(video.fileId)
                                },
                                enabled = downloadState != TelegramDownloadState.COMPLETE &&
                                    downloadState != TelegramDownloadState.DOWNLOADING &&
                                    downloadState != TelegramDownloadState.STARTING,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = when {
                                        downloadState == TelegramDownloadState.COMPLETE -> "Downloaded"
                                        downloadState == TelegramDownloadState.DOWNLOADING -> "Downloading"
                                        downloadState == TelegramDownloadState.STARTING -> "Preparing download"
                                        else -> "Download"
                                    },
                                )
                            }
                        }
                        if (downloadState == TelegramDownloadState.COMPLETE) {
                            Text(
                                if (video.importedUri != null) "Added to Your Media"
                                else "Downloaded to Telegram storage. Choose the shared Your Media folder to import it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (video.importedUri != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (downloadState == TelegramDownloadState.DOWNLOADING || downloadState == TelegramDownloadState.STARTING) {
                            Text(
                                if (downloadState == TelegramDownloadState.DOWNLOADING) "Downloading…" else "Preparing download…",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                if (rankedResults.isEmpty()) {
                    item { Text("No files passed the title and episode match checks.") }
                }
                if (!searchState.nextOffset.isNullOrBlank()) {
                    item {
                        Button(
                            onClick = {
                                TelegramTdlibPlatform.searchPublicPosts(
                                    searchState.query,
                                    searchState.nextOffset.orEmpty(),
                                )
                            },
                            enabled = !searchState.isLoading,
                        ) { Text("Load more results") }
                    }
                }
            }
        }

        if (!error.isNullOrBlank()) item { Text(error!!, color = MaterialTheme.colorScheme.error) }
        item { Spacer(Modifier.height(20.dp)) }
    }
}
