package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamSubtitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerStartupSubtitlesTest {
    @Test
    fun localUriDetectionMatchesFileAndContentSchemes() {
        assertTrue("file:///storage/emulated/0/Movie.en.srt".isLocalSubtitleUri())
        assertTrue("content://downloads/captions.vtt".isLocalSubtitleUri())
        assertTrue("android.resource://com.nuvio.app/raw/sample".isLocalSubtitleUri())
        assertTrue("/storage/emulated/0/Movie.en.srt".isLocalSubtitleUri())
        assertFalse("https://opensubtitles.example/download/12345".isLocalSubtitleUri())
        assertFalse("http://example.com/sub.srt".isLocalSubtitleUri())
    }

    @Test
    fun previouslyCachedAddonSubtitlesRemainInThePickerPool() {
        val cached = AddonSubtitle(
            id = "saved-ar",
            url = "content://com.nuvio/subtitles/saved-ar.srt",
            language = "ar",
            display = "Arabic",
            addonName = "OpenSubtitles",
        )

        val merged = mergeStreamAndAddonSubtitles(
            addonSubtitles = emptyList(),
            streamSubtitles = emptyList(),
            cachedAddonSubtitles = listOf(cached),
        )

        assertEquals(listOf(cached), merged)
    }

    @Test
    fun remoteAndCachedLocalStreamSidecarsJoinTheAddonPoolWithoutReplacingFetchedAddons() {
        val fetched = listOf(
            AddonSubtitle(
                id = "addon-en",
                url = "https://addon.example/en.srt",
                language = "en",
                display = "English",
                addonName = "OpenSubtitles",
            ),
        )
        val merged = mergeStreamAndAddonSubtitles(
            addonSubtitles = fetched,
            streamSubtitles = listOf(
                StreamSubtitle(
                    url = "https://stream.example/en.srt",
                    language = "en",
                    name = "Stream English",
                ),
                StreamSubtitle(
                    url = "file:///storage/Movie.en.srt",
                    language = "en",
                    name = "Downloaded",
                ),
            ),
        )

        assertEquals(
            listOf(
                "https://stream.example/en.srt",
                "file:///storage/Movie.en.srt",
                "https://addon.example/en.srt",
            ),
            merged.map { it.url },
        )
    }
}
