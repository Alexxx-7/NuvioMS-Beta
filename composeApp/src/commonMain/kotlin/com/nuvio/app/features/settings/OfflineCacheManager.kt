package com.nuvio.app.features.settings

import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.OfflineMetadataCache
import com.nuvio.app.features.details.MetaDetailsRepository

/**
 * Explicit controls for disposable offline artwork/details and downloaded subtitle files.
 * Matched-media identity is intentionally preserved when metadata is cleared.
 */
internal object OfflineCacheManager {
    suspend fun clearArtworkAndMetadata() {
        OfflineMetadataCache.clearHomeSections()
        OfflineMetadataCache.clearCollectionHeroItems()
        OfflineMetadataCache.clearDetails()
        HomeRepository.clearOfflineMetadata()
        MetaDetailsRepository.clearCachedDetails()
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
