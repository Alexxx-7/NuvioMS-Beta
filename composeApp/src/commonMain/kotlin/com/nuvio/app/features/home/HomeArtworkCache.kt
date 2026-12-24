package com.nuvio.app.features.home

/** Prefetches Home artwork into the platform's persistent image disk cache. */
internal expect object HomeArtworkCache {
    fun prefetch(urls: List<String>)
}
