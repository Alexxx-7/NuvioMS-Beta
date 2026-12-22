package com.nuvio.app.features.library

import androidx.compose.runtime.Composable
import com.nuvio.app.features.streams.StreamSubtitle

internal actual object LocalMediaPlatform {
    actual suspend fun scanSavedFolder(): LocalMediaScanResult? = null
    actual fun findSiblingSubtitles(videoUri: String, displayName: String): List<StreamSubtitle> = emptyList()
}

@Composable
internal actual fun LocalMediaFolderPicker(
    pickerRequested: Boolean,
    onPickerRequestHandled: () -> Unit,
    onScanResult: (LocalMediaScanResult) -> Unit,
    onError: (String) -> Unit,
) {
    androidx.compose.material3.Text("Local folder scanning is currently available on Android.")
}
