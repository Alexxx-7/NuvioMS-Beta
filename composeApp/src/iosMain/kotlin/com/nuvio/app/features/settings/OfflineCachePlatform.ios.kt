package com.nuvio.app.features.settings

internal actual object OfflineCachePlatform {
    actual suspend fun clearArtworkCache() = Unit
    actual suspend fun clearSubtitleCache() = Unit
}
