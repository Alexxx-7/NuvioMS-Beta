package com.nuvio.app.features.library

import kotlin.test.Test
import kotlin.test.assertEquals

class LocalMediaMatchConfidenceTest {
    @Test
    fun exactTitleAndYearIsStrong() {
        assertEquals(LocalMediaMatchConfidence.STRONG, localMediaMatchConfidence("The Matrix", 1999, "the-matrix", 1999))
    }

    @Test
    fun exactTitleWithoutYearNeedsReview() {
        assertEquals(LocalMediaMatchConfidence.TITLE_ONLY, localMediaMatchConfidence("The Matrix", null, "The Matrix", 1999))
    }

    @Test
    fun matchingTitleWithDifferentYearIsFlagged() {
        assertEquals(LocalMediaMatchConfidence.YEAR_MISMATCH, localMediaMatchConfidence("Dune", 2021, "Dune", 1984))
    }

    @Test
    fun parenthesizedReleaseYearDoesNotBreakTitleMatch() {
        assertEquals("carrie", normalizeLocalMediaMatchTitle("Carrie (2025)"))
    }

    @Test
    fun resolvedSeriesMetadataCountsAsMatched() {
        assertEquals(true, hasLocalMediaMetadataResult(isEpisode = true, candidateTypes = listOf("series")))
    }

    @Test
    fun resolvedMovieMetadataCountsAsMatched() {
        assertEquals(true, hasLocalMediaMetadataResult(isEpisode = false, candidateTypes = listOf("movie")))
    }

    @Test
    fun wrongMediaTypeDoesNotCountAsMatched() {
        assertEquals(false, hasLocalMediaMetadataResult(isEpisode = true, candidateTypes = listOf("movie")))
    }

    @Test
    fun emptyMetadataResultsRemainUnmatched() {
        assertEquals(false, hasLocalMediaMetadataResult(isEpisode = true, candidateTypes = emptyList()))
    }

    @Test
    fun differentTitleNeedsManualReview() {
        assertEquals(LocalMediaMatchConfidence.REVIEW, localMediaMatchConfidence("Alien", 1979, "Aliens", 1986))
    }
}
