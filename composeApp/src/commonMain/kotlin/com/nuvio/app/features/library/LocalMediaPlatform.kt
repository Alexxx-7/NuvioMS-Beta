package com.nuvio.app.features.library

import androidx.compose.runtime.Composable
import com.nuvio.app.features.streams.StreamSubtitle

data class LocalMediaEntry(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long?,
    val modifiedAtMillis: Long?,
    val mimeType: String?,
    val hint: LocalMediaFilenameHint?,
    val downloadId: String? = null,
    val metaId: String? = null,
    val metaType: String? = null,
    val metaTitle: String? = null,
)

data class LocalMediaScanResult(
    val folderName: String,
    val entries: List<LocalMediaEntry>,
)

internal expect object LocalMediaPlatform {
    suspend fun scanSavedFolder(): LocalMediaScanResult?
    fun findSiblingSubtitles(videoUri: String, displayName: String): List<StreamSubtitle>
}

@Composable
internal expect fun LocalMediaFolderPicker(
    pickerRequested: Boolean,
    onPickerRequestHandled: () -> Unit,
    onScanResult: (LocalMediaScanResult) -> Unit,
    onError: (String) -> Unit,
)
