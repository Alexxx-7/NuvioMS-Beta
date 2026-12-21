package com.nuvio.app.features.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalMediaFilenameParserTest {
    @Test
    fun parsesMovieTitleAndYearWithoutReleaseNoise() {
        val hint = assertNotNull(LocalMediaFilenameParser.parse("The.Matrix.1999.1080p.BluRay.x264.mkv"))
        assertEquals("The Matrix", hint.title)
        assertEquals(1999, hint.year)
        assertFalse(hint.isEpisode)
    }

    @Test
    fun parsesSeasonAndEpisodeFromCommonReleaseNames() {
        val hint = assertNotNull(LocalMediaFilenameParser.parse("Dark.S02E03.1080p.WEB-DL.mkv"))
        assertEquals("Dark", hint.title)
        assertEquals(2, hint.season)
        assertEquals(3, hint.episode)
        assertTrue(hint.isEpisode)
    }

    @Test
    fun parsesAlternativeSeasonEpisodeNotation() {
        val hint = assertNotNull(LocalMediaFilenameParser.parse("The.Office.2x05.HDTV.mkv"))
        assertEquals("The Office", hint.title)
        assertEquals(2, hint.season)
        assertEquals(5, hint.episode)
    }

    @Test
    fun parsesSeasonEpisodeWithSeparatorsAndWords() {
        val separated = assertNotNull(LocalMediaFilenameParser.parse("Dark.S01.E02.1080p.WEB-DL.mkv"))
        assertEquals("Dark", separated.title)
        assertEquals(1, separated.season)
        assertEquals(2, separated.episode)

        val words = assertNotNull(LocalMediaFilenameParser.parse("The Last of Us Season 1 Episode 2.mkv"))
        assertEquals("The Last of Us", words.title)
        assertEquals(1, words.season)
        assertEquals(2, words.episode)
    }

    @Test
    fun rejectsEmptyNames() {
        assertNull(LocalMediaFilenameParser.parse(""))
        assertNull(LocalMediaFilenameParser.parse(".mkv"))
    }
}
