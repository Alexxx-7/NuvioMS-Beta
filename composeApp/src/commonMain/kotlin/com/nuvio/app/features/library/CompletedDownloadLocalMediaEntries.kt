package com.nuvio.app.features.library

import com.nuvio.app.features.downloads.DownloadsRepository

/**
 * Returns completed app-managed downloads in the same shape as files selected in Your Media.
 *
 * For episodes, DownloadItem.title is the parent series title; episodeTitle is only the
 * episode's display title. Keeping the parent title here makes metadata matching and local
 * playback resolution use the exact same series identity as the normal details screen.
 */
internal fun completedDownloadLocalMediaEntries(): List<LocalMediaEntry> {
    DownloadsRepository.ensureLoaded()
    return DownloadsRepository.uiState.value.completedItems.mapNotNull { item ->
        val uri = DownloadsRepository.playableLocalFileUri(item) ?: return@mapNotNull null
        LocalMediaEntry(
            uri = uri,
            displayName = item.fileName,
            sizeBytes = null,
            modifiedAtMillis = item.updatedAtEpochMs,
            mimeType = "video/*",
            hint = LocalMediaFilenameHint(
                title = item.title,
                season = item.seasonNumber,
                episode = item.episodeNumber,
            ),
            downloadId = item.id,
        )
    }
}
