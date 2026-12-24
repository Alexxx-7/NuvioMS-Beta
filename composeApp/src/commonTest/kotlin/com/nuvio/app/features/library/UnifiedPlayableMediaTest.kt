package com.nuvio.app.features.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UnifiedPlayableMediaTest {
    private fun candidate(
        id: String,
        source: UnifiedPlayableSource,
        title: String = "Carrie",
        parentId: String? = null,
        season: Int = 1,
        episode: Int = 2,
    ) = UnifiedPlayableMedia(
        stableId = id,
        source = source,
        uri = "content://media/$id",
        title = title,
        seriesTitle = title,
        seasonNumber = season,
        episodeNumber = episode,
        parentMetaId = parentId,
        videoId = null,
    )

    @Test
    fun completedDownloadWinsOverLocalEpisode() {
        val local = candidate("local:carrie", UnifiedPlayableSource.Local)
        val download = candidate("download:1", UnifiedPlayableSource.Download, parentId = "tmdb:123")
        val result = resolveUnifiedPlayableEpisode(
            listOf(local, download), "tmdb:123", "Carrie", 1, 2,
        )
        assertEquals("download:1", result?.stableId)
    }

    @Test
    fun localEpisodeMatchesNormalizedSeriesTitle() {
        val local = candidate("local:carrie", UnifiedPlayableSource.Local, title = "Carrie (2025)")
        val result = resolveUnifiedPlayableEpisode(
            listOf(local), "tmdb:123", "Carrie", 1, 2,
        )
        assertEquals("local:carrie", result?.stableId)
    }

    @Test
    fun localEpisodeMatchesBracketedYearVariant() {
        val local = candidate("local:carrie", UnifiedPlayableSource.Local, title = "Carrie [2025]")
        val result = resolveUnifiedPlayableEpisode(
            listOf(local), "tmdb:123", "Carrie", 1, 2,
        )
        assertEquals("local:carrie", result?.stableId)
    }

    @Test
    fun completedDownloadCanMatchEpisodeBySeriesAndNumberWhenProviderIdDiffers() {
        val download = candidate("download:2", UnifiedPlayableSource.Download, parentId = "other:id")
        val result = resolveUnifiedPlayableEpisode(
            listOf(download), "tmdb:123", "Carrie", 1, 2,
        )
        assertEquals("download:2", result?.stableId)
    }

    @Test
    fun movieMatchesFilenameYearSuffix() {
        val movie = UnifiedPlayableMedia(
            stableId = "local:movie",
            source = UnifiedPlayableSource.Local,
            uri = "content://media/local:movie",
            title = "Carrie (2025)",
            seriesTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            parentMetaId = null,
            videoId = null,
        )
        val result = resolveUnifiedPlayableMovie(listOf(movie), "Carrie")
        assertEquals("local:movie", result?.stableId)
    }

    @Test
    fun doesNotMatchDifferentEpisodeNumber() {
        val local = candidate("local:carrie", UnifiedPlayableSource.Local, episode = 3)
        val result = resolveUnifiedPlayableEpisode(
            listOf(local), "tmdb:123", "Carrie", 1, 2,
        )
        assertNull(result)
    }

    @Test
    fun doesNotMatchDifferentSeries() {
        val local = candidate("local:other", UnifiedPlayableSource.Local, title = "Other Show")
        val result = resolveUnifiedPlayableEpisode(
            listOf(local), "tmdb:123", "Carrie", 1, 2,
        )
        assertNull(result)
    }
    @Test
    fun localMovieIsAvailableFromSharedDetailsByMatchedTitle() {
        val movie = LocalMediaEntry(
            uri = "content://media/movie",
            displayName = "The End of Oak Street.mkv",
            sizeBytes = 100L,
            modifiedAtMillis = null,
            mimeType = "video/x-matroska",
            hint = LocalMediaFilenameHint(title = "The End of Oak Street", year = 2026),
        )
        assertEquals(true, hasLocalPlayableMatch(listOf(movie), "The End of Oak Street", isSeries = false))
    }

    @Test
    fun localEpisodeIsAvailableFromSharedDetailsBySeriesAndEpisode() {
        val episode = LocalMediaEntry(
            uri = "content://media/yellowjackets",
            displayName = "Yellowjackets S01E01.mkv",
            sizeBytes = 100L,
            modifiedAtMillis = null,
            mimeType = "video/x-matroska",
            hint = LocalMediaFilenameHint(title = "Yellowjackets", season = 1, episode = 1),
        )
        assertEquals(true, hasLocalPlayableMatch(listOf(episode), "Yellowjackets", true, 1, 1))
    }

    @Test
    fun localEpisodeDoesNotEnableDifferentEpisode() {
        val episode = LocalMediaEntry(
            uri = "content://media/yellowjackets",
            displayName = "Yellowjackets S01E01.mkv",
            sizeBytes = 100L,
            modifiedAtMillis = null,
            mimeType = "video/x-matroska",
            hint = LocalMediaFilenameHint(title = "Yellowjackets", season = 1, episode = 1),
        )
        assertEquals(false, hasLocalPlayableMatch(listOf(episode), "Yellowjackets", true, 1, 2))
    }

}
