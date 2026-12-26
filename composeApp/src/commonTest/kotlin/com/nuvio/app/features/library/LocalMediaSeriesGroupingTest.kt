package com.nuvio.app.features.library

import kotlin.test.Test
import kotlin.test.assertEquals

class LocalMediaSeriesGroupingTest {
    private fun entry(name: String, title: String?, season: Int? = null, episode: Int? = null) =
        LocalMediaEntry(
            uri = "content://media/$name",
            displayName = name,
            sizeBytes = null,
            modifiedAtMillis = null,
            mimeType = "video/mp4",
            hint = title?.let { LocalMediaFilenameHint(it, season = season, episode = episode) },
        )

    @Test
    fun groupsSeriesByTitleThenSeasonAndEpisode() {
        val grouping = groupLocalMediaEntries(
            listOf(
                entry("dark-s02e03.mkv", "Dark", 2, 3),
                entry("dark-s01e02.mkv", "Dark", 1, 2),
                entry("dark-s01e01.mkv", "Dark", 1, 1),
                entry("other-s01e01.mkv", "Other Show", 1, 1),
            ),
        )

        assertEquals(listOf("Dark", "Other Show"), grouping.series.map { it.title })
        assertEquals(listOf(1, 2), grouping.series.first().seasons.map { it.seasonNumber })
        assertEquals(listOf(1, 2), grouping.series.first().seasons.first().episodes.map { it.hint?.episode })
    }

    @Test
    fun mergesSeriesNamesThatDifferOnlyByCaseOrExtraWhitespace() {
        val grouping = groupLocalMediaEntries(
            listOf(
                entry("show-s01e01.mkv", "The  Show", 1, 1),
                entry("show-s01e02.mkv", "the show", 1, 2),
            ),
        )

        assertEquals(1, grouping.series.size)
        assertEquals(2, grouping.series.single().seasons.single().episodes.size)
    }

    @Test
    fun keepsMoviesAndUnparsedFilesOutsideSeriesGroups() {
        val movie = entry("film.mkv", "A Film")
        val unknown = entry("unknown.mkv", null)
        val grouping = groupLocalMediaEntries(listOf(movie, unknown))

        assertEquals(emptyList(), grouping.series)
        assertEquals(listOf(movie, unknown), grouping.unclassified)
    }
}
