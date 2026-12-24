package com.nuvio.app.features.settings

actual object OfflineCachePlatform {
    actual suspend fun clearArtworkCache() = Unit
    actual suspend fun clearSubtitleCache() = Unit
}
