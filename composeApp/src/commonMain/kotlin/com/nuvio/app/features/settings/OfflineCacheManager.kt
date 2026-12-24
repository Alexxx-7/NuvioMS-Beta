package com.nuvio.app.features.settings

import com.nuvio.app.features.home.HomeCatalogSettingsStorage

/**
 * Explicit controls for disposable offline artwork/details and downloaded subtitle files.
 * Matched-media identity is intentionally preserved when metadata is cleared.
 */
internal object OfflineCacheManager {
    suspend fun clearArtworkAndMetadata() {
        HomeCatalogSettingsStorage.clearOfflinePayload("home_sections_v1")
        HomeCatalogSettingsStorage.clearOfflinePayload("collection_hero_v1")
        HomeCatalogSettingsStorage.clearOfflinePayload("details_v1")
        OfflineCachePlatform.clearArtworkCache()
    }

    suspend fun clearSubtitles() {
        OfflineCachePlatform.clearSubtitleCache()
    }
}

internal expect object OfflineCachePlatform {
    suspend fun clearArtworkCache()
    suspend fun clearSubtitleCache()
}
