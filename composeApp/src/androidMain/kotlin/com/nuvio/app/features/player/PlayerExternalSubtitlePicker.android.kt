package com.nuvio.app.features.player

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.nuvio.app.features.streams.StreamSubtitle

@Composable
internal actual fun PlayerExternalSubtitlePicker(
    onSubtitlePicked: (StreamSubtitle) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment ?: "External subtitle"
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in setOf("srt", "ass", "ssa", "vtt", "ttml", "dfxp", "smi", "sub")) return@rememberLauncherForActivityResult
        scope.launch {
            val persistentUri = SubtitleFileCache.cacheExternalSubtitle(uri, name)
                ?: return@launch
            onSubtitlePicked(
                StreamSubtitle(url = persistentUri.toString(), language = "und", name = name),
            )
        }
    }
    return remember(launcher) {
        { launcher.launch(arrayOf("text/*", "application/octet-stream", "application/x-subrip", "*/*")) }
    }
}
