package com.nuvio.app.features.telegram

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LocalMediaFilenameHint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TelegramMediaMatchScorerTest {
    private fun preview(
        id: String,
        name: String,
        type: String = "movie",
        year: String? = "1999",
    ) = MetaPreview(id = id, type = type, name = name, poster = null, releaseInfo = year)

    @Test
    fun exactTitleAndYearRanksFirst() {
        val hint = LocalMediaFilenameHint("The Matrix", 1999)
        val ranked = TelegramMediaMatchScorer.rank(
            hint,
            listOf(
                preview("1", "Matrix", year = "2003"),
                preview("2", "The Matrix", year = "1999"),
            ),
        )
        assertEquals("2", ranked.first().preview.id)
    }

    @Test
    fun rejectsSubstringOnlyMatches() {
        val ranked = TelegramMediaMatchScorer.rank(
            LocalMediaFilenameHint("Dark", null, season = 1, episode = 2),
            listOf(preview("1", "Dark Matter", type = "series", year = "2024")),
        )
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun requiresSeriesForEpisodeHint() {
        val ranked = TelegramMediaMatchScorer.rank(
            LocalMediaFilenameHint("Dark", null, season = 1, episode = 1),
            listOf(preview("1", "Dark", type = "movie")),
        )
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun requiresMovieForMovieHint() {
        val ranked = TelegramMediaMatchScorer.rank(
            LocalMediaFilenameHint("The Matrix", 1999),
            listOf(preview("1", "The Matrix", type = "series")),
        )
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun rejectsConflictingReleaseYearForSameTitle() {
        val target = LocalMediaFilenameHint("The Matrix", 1999)
        assertEquals(null, TelegramMediaMatchScorer.scoreFile(target, "The.Matrix.2010.1080p.mkv"))
        val ranked = TelegramMediaMatchScorer.rank(
            target,
            listOf(preview("1", "The Matrix", year = "2010")),
        )
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun rejectsWrongEpisodeEvenWhenSeriesTitleMatches() {
        val target = LocalMediaFilenameHint("Dark", null, season = 1, episode = 2)
        assertEquals(null, TelegramMediaMatchScorer.scoreFile(target, "Dark.S01E03.1080p.mkv"))
    }

    @Test
    fun fallsBackToCaptionWhenFilenameIsGeneric() {
        val target = LocalMediaFilenameHint("Dark", null, season = 1, episode = 2)
        val score = TelegramMediaMatchScorer.scoreFile(
            target = target,
            fileName = "video.mp4",
            caption = "Dark.S01E02.1080p.WEB-DL",
        )
        assertTrue(score != null && score >= 66)
    }

    @Test
    fun acceptsOriginalTitleAliasWhenMatchingTelegramFilename() {
        val target = LocalMediaFilenameHint("الاسم المترجم", 2024)
        val score = TelegramMediaMatchScorer.scoreFile(
            target = target,
            fileName = "Original.Title.2024.1080p.mkv",
            aliases = listOf("Original Title"),
        )
        assertTrue(score != null && score >= 66)
    }

    @Test
    fun ranksQualityWithoutChangingTitleMatch() {
        assertTrue(TelegramMediaMatchScorer.qualityScore("Movie.2160p.mkv") >
            TelegramMediaMatchScorer.qualityScore("Movie.1080p.mkv"))
    }

    @Test
    fun acceptsCloseTitleWithCorrectYear() {
        val ranked = TelegramMediaMatchScorer.rank(
            LocalMediaFilenameHint("The Matrix", 1999),
            listOf(preview("1", "The Matrix Reloaded", year = "1999")),
            aliasesById = mapOf("1" to listOf("The Matrix")),
        )
        assertEquals("1", ranked.single().preview.id)
    }
}
