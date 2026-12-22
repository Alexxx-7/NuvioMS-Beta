package com.nuvio.app.features.telegram

import androidx.compose.runtime.Composable

@Composable
expect fun TelegramSettingsScreen(
    onPlayVideo: (sourceUrl: String, title: String, metaId: String, metaType: String, poster: String?) -> Unit = { _, _, _, _, _ -> },
)
