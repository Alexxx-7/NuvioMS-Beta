package com.nuvio.app.features.library

import androidx.compose.runtime.Composable

internal actual object LocalMediaPlatform {
    actual suspend fun scanSavedFolder(): LocalMediaScanResult? = null
}

@Composable
internal actual fun LocalMediaFolderPicker(
    onScanResult: (LocalMediaScanResult) -> Unit,
    onError: (String) -> Unit,
) {
    androidx.compose.material3.Text("Local folder scanning is currently available on Android.")
}
