package com.nuvio.app.features.settings

import android.content.Context
import coil3.SingletonImageLoader
import com.nuvio.app.features.player.SubtitleFileCache
import com.nuvio.app.features.player.PlayerTrackPreferenceStorage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal actual object OfflineCachePlatform {
    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    actual suspend fun clearArtworkCache() = withContext(Dispatchers.IO) {
        val context = appContext ?: return@withContext
        val imageLoader = SingletonImageLoader.get(context)
        imageLoader.memoryCache?.clear()
        imageLoader.diskCache?.clear()
    }

    actual suspend fun clearSubtitleCache() = withContext(Dispatchers.IO) {
        SubtitleFileCache.clearCache()
        PlayerTrackPreferenceStorage.clearCachedAddonSubtitleSelections()
    }
}
