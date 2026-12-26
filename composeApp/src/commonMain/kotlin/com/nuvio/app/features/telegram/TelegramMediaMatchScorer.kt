package com.nuvio.app.features.telegram

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LocalMediaFilenameHint
import com.nuvio.app.features.library.LocalMediaFilenameParser

/**
 * Conservative filename-to-TMDB ranking for Telegram media.
 *
 * This scorer never treats a substring hit as a confirmed match. It combines
 * normalized full-title similarity, token coverage, media type and release year.
 */
object TelegramMediaMatchScorer {
    data class RankedMatch(
        val preview: MetaPreview,
        val score: Int,
    )

    fun rank(
        hint: LocalMediaFilenameHint,
        candidates: List<MetaPreview>,
        aliasesById: Map<String, List<String>> = emptyMap(),
    ): List<RankedMatch> = candidates.mapNotNull { candidate ->
        if (candidate.type.equals("series", true) != hint.isEpisode) return@mapNotNull null

        val names = listOf(candidate.name) + aliasesById[candidate.id].orEmpty()
        val titleScore = names.maxOfOrNull { titleSimilarity(hint.title, it) } ?: 0
        if (titleScore < MIN_TITLE_SCORE) return@mapNotNull null

        val candidateYear = candidate.releaseInfo?.take(4)?.toIntOrNull()
        if (hint.year != null && candidateYear != null &&
            kotlin.math.abs(hint.year - candidateYear) > 1
        ) return@mapNotNull null
        val yearAdjustment = when {
            hint.year == null || candidateYear == null -> 0
            hint.year == candidateYear -> 12
            kotlin.math.abs(hint.year - candidateYear) == 1 -> -8
            else -> -24
        }
        val score = (titleScore + yearAdjustment).coerceIn(0, 100)
        if (score < MIN_ACCEPTED_SCORE) return@mapNotNull null
        RankedMatch(candidate, score)
    }.sortedWith(
        compareByDescending<RankedMatch> { it.score }
            .thenByDescending { it.preview.popularity ?: 0.0 }
            .thenBy { it.preview.name.lowercase() },
    )

    fun scoreFile(
        target: LocalMediaFilenameHint,
        fileName: String,
        caption: String = "",
        aliases: List<String> = emptyList(),
    ): Int? = listOfNotNull(
        LocalMediaFilenameParser.parse(fileName),
        LocalMediaFilenameParser.parse(caption),
    ).distinct().mapNotNull { parsed ->
        if (target.isEpisode) {
            if (!parsed.isEpisode || parsed.season != target.season || parsed.episode != target.episode) {
                return@mapNotNull null
            }
        } else if (parsed.isEpisode) {
            return@mapNotNull null
        }
        val titleScore = (listOf(target.title) + aliases)
            .maxOfOrNull { titleSimilarity(it, parsed.title) } ?: 0
        if (titleScore < MIN_TITLE_SCORE) return@mapNotNull null
        if (target.year != null && parsed.year != null &&
            kotlin.math.abs(target.year - parsed.year) > 1
        ) return@mapNotNull null
        val yearAdjustment = when {
            target.year == null || parsed.year == null -> 0
            target.year == parsed.year -> 12
            kotlin.math.abs(target.year - parsed.year) == 1 -> -8
            else -> -24
        }
        (titleScore + yearAdjustment).coerceIn(0, 100)
            .takeIf { it >= MIN_ACCEPTED_SCORE }
    }.maxOrNull()

    fun qualityScore(fileName: String): Int {
        val normalized = fileName.lowercase()
        return when {
            Regex("""(?i)(2160p|4k)""").containsMatchIn(normalized) -> 4
            Regex("""(?i)1080p""").containsMatchIn(normalized) -> 3
            Regex("""(?i)720p""").containsMatchIn(normalized) -> 2
            Regex("""(?i)480p""").containsMatchIn(normalized) -> 1
            else -> 0
        }
    }

    private fun titleSimilarity(left: String, right: String): Int {
        val a = normalize(left)
        val b = normalize(right)
        if (a.isBlank() || b.isBlank()) return 0
        if (a == b) return 88

        val aTokens = a.split(' ').filter(String::isNotBlank).toSet()
        val bTokens = b.split(' ').filter(String::isNotBlank).toSet()
        val overlap = aTokens.intersect(bTokens).size.toDouble()
        val tokenCoverage = overlap / maxOf(aTokens.size, bTokens.size, 1)
        val compactA = a.replace(" ", "")
        val compactB = b.replace(" ", "")
        val editSimilarity = 1.0 - levenshtein(compactA, compactB).toDouble() /
            maxOf(compactA.length, compactB.length, 1)
        return ((tokenCoverage * 52.0) + (editSimilarity * 48.0)).toInt().coerceIn(0, 100)
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace('&', ' ')
            .filter { it.isLetterOrDigit() || it.isWhitespace() }
            .split(Regex("""\s+"""))
            .filter(String::isNotBlank)
            .joinToString(" ")

    private fun levenshtein(left: String, right: String): Int {
        if (left == right) return 0
        if (left.isEmpty()) return right.length
        if (right.isEmpty()) return left.length
        var previous = IntArray(right.length + 1) { it }
        for (i in left.indices) {
            val current = IntArray(right.length + 1)
            current[0] = i + 1
            for (j in right.indices) {
                val substitution = previous[j] + if (left[i] == right[j]) 0 else 1
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, substitution)
            }
            previous = current
        }
        return previous[right.length]
    }

    private const val MIN_TITLE_SCORE = 62
    private const val MIN_ACCEPTED_SCORE = 66
}
