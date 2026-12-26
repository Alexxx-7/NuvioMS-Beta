package com.nuvio.app.features.home

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest

internal actual object HomeArtworkCache {
    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    actual fun prefetch(urls: List<String>) {
        val context = appContext ?: return
        val imageLoader = SingletonImageLoader.get(context)
        urls.asSequence()
            .filter { it.startsWith("https://", true) || it.startsWith("http://", true) }
            .distinct()
            .take(80)
            .forEach { url ->
                imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .networkCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build(),
                )
            }
    }
}
