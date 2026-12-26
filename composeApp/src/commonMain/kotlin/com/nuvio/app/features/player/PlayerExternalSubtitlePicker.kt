package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import com.nuvio.app.features.streams.StreamSubtitle

@Composable
internal expect fun PlayerExternalSubtitlePicker(
    onSubtitlePicked: (StreamSubtitle) -> Unit,
): () -> Unit
