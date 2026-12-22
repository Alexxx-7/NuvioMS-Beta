package com.nuvio.app.features.library

import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadStatus

/**
 * One catalog identity for media playable from the device or Nuvio's completed-download store.
 * The source remains explicit so user-owned SAF files are never treated as app-owned downloads.
 */
internal enum class UnifiedPlayableSource { Local, Download }

internal data class UnifiedPlayableMedia(
    val stableId: String,
    val source: UnifiedPlayableSource,
    val uri: String,
    val title: String,
    val seriesTitle: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val parentMetaId: String?,
    val videoId: String?,
    val localEntry: LocalMediaEntry? = null,
    val downloadItem: DownloadItem? = null,
)

internal fun buildUnifiedPlayableCatalog(
    localEntries: List<LocalMediaEntry>,
    downloads: List<DownloadItem>,
    resolveDownloadUri: (DownloadItem) -> String?,
): List<UnifiedPlayableMedia> {
    val local = localEntries.map { entry ->
        val hint = entry.hint
        UnifiedPlayableMedia(
            stableId = "local:${entry.uri}",
            source = UnifiedPlayableSource.Local,
            uri = entry.uri,
            title = hint?.title?.takeIf { it.isNotBlank() } ?: entry.displayName,
            seriesTitle = hint?.title?.takeIf { hint.isEpisode && it.isNotBlank() },
            seasonNumber = hint?.season,
            episodeNumber = hint?.episode,
            parentMetaId = null,
            videoId = entry.uri,
            localEntry = entry,
        )
    }
    val completed = downloads.asSequence()
        .filter { it.status == DownloadStatus.Completed }
        .mapNotNull { item ->
            val uri = resolveDownloadUri(item)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            UnifiedPlayableMedia(
                stableId = "download:${item.id}",
                source = UnifiedPlayableSource.Download,
                uri = uri,
                title = item.episodeTitle?.takeIf { it.isNotBlank() } ?: item.title,
                seriesTitle = item.title.takeIf { item.isEpisode },
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                parentMetaId = item.parentMetaId,
                videoId = item.videoId,
                downloadItem = item,
            )
        }
        .toList()

    // Prefer the app-managed record when the same file URI is exposed by both sources.
    val downloadUris = completed.mapTo(mutableSetOf()) { it.uri }
    return completed + local.filterNot { it.uri in downloadUris }
}

internal fun resolveUnifiedPlayableEpisode(
    catalog: List<UnifiedPlayableMedia>,
    parentMetaId: String,
    seriesTitle: String,
    seasonNumber: Int,
    episodeNumber: Int,
    videoId: String? = null,
): UnifiedPlayableMedia? {
    val normalizedParentId = parentMetaId.trim()
    val normalizedSeriesTitle = normalizePlayableSeriesTitle(seriesTitle)
    val candidates = catalog.filter {
        it.seasonNumber == seasonNumber && it.episodeNumber == episodeNumber
    }

    return candidates.firstOrNull {
        it.source == UnifiedPlayableSource.Download &&
            it.parentMetaId == normalizedParentId &&
            !videoId.isNullOrBlank() && it.videoId == videoId
    } ?: candidates.firstOrNull {
        it.source == UnifiedPlayableSource.Download && it.parentMetaId == normalizedParentId
    } ?: candidates.firstOrNull {
        it.source == UnifiedPlayableSource.Download &&
            normalizePlayableSeriesTitle(it.seriesTitle.orEmpty()) == normalizedSeriesTitle
    } ?: candidates.firstOrNull {
        it.source == UnifiedPlayableSource.Local &&
            normalizePlayableSeriesTitle(it.seriesTitle.orEmpty()) == normalizedSeriesTitle
    }
}

private val playableTrailingYear = Regex("""(?:[\s._-]+|[\[(])(?:19|20)\d{2}[\])]?$""")

internal fun normalizePlayableSeriesTitle(value: String): String =
    value.trim()
        .replace(playableTrailingYear, "")
        .lowercase()
        .filter { it.isLetterOrDigit() }

internal fun resolveUnifiedPlayableMovie(
    catalog: List<UnifiedPlayableMedia>,
    movieTitle: String,
): UnifiedPlayableMedia? {
    val normalizedTitle = normalizePlayableSeriesTitle(movieTitle)
    if (normalizedTitle.isBlank()) return null
    return catalog.firstOrNull { media ->
        media.seasonNumber == null &&
            media.episodeNumber == null &&
            normalizePlayableSeriesTitle(media.title) == normalizedTitle
    }
}
