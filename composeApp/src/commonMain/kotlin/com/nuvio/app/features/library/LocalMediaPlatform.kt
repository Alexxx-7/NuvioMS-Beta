package com.nuvio.app.features.library

import androidx.compose.runtime.Composable

data class LocalMediaEntry(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long?,
    val modifiedAtMillis: Long?,
    val mimeType: String?,
    val hint: LocalMediaFilenameHint?,
)

data class LocalMediaScanResult(
    val folderName: String,
    val entries: List<LocalMediaEntry>,
)

internal expect object LocalMediaPlatform {
    suspend fun scanSavedFolder(): LocalMediaScanResult?
}

@Composable
internal expect fun LocalMediaFolderPicker(
    onScanResult: (LocalMediaScanResult) -> Unit,
    onError: (String) -> Unit,
)
