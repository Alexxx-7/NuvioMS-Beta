package com.nuvio.app.features.library

internal enum class LocalMediaMatchConfidence(val label: String) {
    STRONG("Strong match"),
    TITLE_ONLY("Title match · check year"),
    YEAR_MISMATCH("Title matches · year differs"),
    REVIEW("Review title"),
}

internal fun localMediaMatchConfidence(
    sourceTitle: String,
    sourceYear: Int?,
    candidateTitle: String,
    candidateYear: Int?,
): LocalMediaMatchConfidence {
    val normalizedSource = normalizeLocalMediaMatchTitle(sourceTitle)
    val normalizedCandidate = normalizeLocalMediaMatchTitle(candidateTitle)
    if (normalizedSource.isBlank() || normalizedSource != normalizedCandidate) {
        return LocalMediaMatchConfidence.REVIEW
    }
    if (sourceYear == null) return LocalMediaMatchConfidence.TITLE_ONLY
    return when (candidateYear) {
        sourceYear -> LocalMediaMatchConfidence.STRONG
        null -> LocalMediaMatchConfidence.TITLE_ONLY
        else -> LocalMediaMatchConfidence.YEAR_MISMATCH
    }
}


private val parenthesizedReleaseYear = Regex("""\s*[\[(](19|20)\d{2}[\])]$""")

internal fun normalizeLocalMediaMatchTitle(value: String): String =
    value.trim()
        .replace(parenthesizedReleaseYear, "")
        .lowercase()
        .filter(Char::isLetterOrDigit)

internal fun hasLocalMediaMetadataResult(isEpisode: Boolean, candidateTypes: List<String>): Boolean {
    val expectedType = if (isEpisode) "series" else "movie"
    return candidateTypes.any { it.equals(expectedType, ignoreCase = true) }
}

internal fun localMediaReleaseYear(releaseInfo: String?): Int? =
    releaseInfo?.let { Regex("""(19[0-9]{2}|20[0-9]{2})""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
