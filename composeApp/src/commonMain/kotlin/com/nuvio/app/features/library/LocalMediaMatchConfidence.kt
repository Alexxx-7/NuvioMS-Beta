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
    fun normalize(value: String) = value.trim().lowercase().filter(Char::isLetterOrDigit)
    val normalizedSource = normalize(sourceTitle)
    if (normalizedSource.isBlank() || normalizedSource != normalize(candidateTitle)) {
        return LocalMediaMatchConfidence.REVIEW
    }
    if (sourceYear == null) return LocalMediaMatchConfidence.TITLE_ONLY
    return when (candidateYear) {
        sourceYear -> LocalMediaMatchConfidence.STRONG
        null -> LocalMediaMatchConfidence.TITLE_ONLY
        else -> LocalMediaMatchConfidence.YEAR_MISMATCH
    }
}


internal fun normalizeLocalMediaMatchTitle(value: String): String =
    value.trim().lowercase().filter(Char::isLetterOrDigit)

internal fun localMediaReleaseYear(releaseInfo: String?): Int? =
    releaseInfo?.let { Regex(String.raw`(?<!\d)(19\d{2}|20\d{2})(?!\d)`).find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
