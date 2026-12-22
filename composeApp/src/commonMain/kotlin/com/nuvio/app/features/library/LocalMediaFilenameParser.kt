package com.nuvio.app.features.library

/**
 * A filename-only hint used before metadata lookup. It deliberately does not
 * claim a TMDB match: callers must confirm candidates against metadata results.
 */
data class LocalMediaFilenameHint(
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
) {
    val isEpisode: Boolean
        get() = season != null && episode != null
}

object LocalMediaFilenameParser {
    private val episodePatterns = listOf(
        Regex("""(?i)^(.*?)[ ._ -]+S(\\d{1,2})[ ._-]*E(\\d{1,3})(?:E\\d{1,3})?.*$"""),
        Regex("""(?i)^(.*?)[ ._ -]+Season[ ._-]*(\\d{1,2})[ ._-]+Episode[ ._-]*(\\d{1,3}).*$"""),
        Regex("""(?i)^(.*?)[ ._ -]+(\\d{1,2})x(\\d{1,3})(?:x\\d{1,3})?.*$"""),
    )
    private val yearPattern = Regex("""(?<!\\d)(19\\d{2}|20\\d{2})(?!\\d)""")
    private val releaseNoise = Regex(
        """(?i)\\b(2160p|1080p|720p|480p|360p|4k|8k|uhd|hdr10?\\+?|dv|web[- .]?dl|webrip|bluray|brrip|hdtv|x264|x265|h264|h265|hevc|av1|aac|dts|proper|repack|extended|unrated|limited|yify|rarbg|remux|10bit|8bit|ddp?5?\\.?1|atmos)\\b""",
    )
    private val separators = Regex("""[._]+""")
    private val whitespace = Regex("""\\s+""")
    private val bracketToken = Regex("""\\[([^]]*)]|\\(([^)]*)\\)""")
    private val knownReleaseGroups = setOf(
        "yts", "yify", "rarbg", "eztv", "ettv", "psa", "pahe", "qxr",
        "tigole", "galaxyrg", "tgx", "t4tsa", "subsplease", "nyaa",
    )

    fun parse(fileName: String): LocalMediaFilenameHint? {
        val withoutExtension = fileName.substringBeforeLast('.', fileName).trim()
            .trimStart('_', '.', ' ')
        if (withoutExtension.isBlank()) return null

        for (pattern in episodePatterns) {
            val match = pattern.find(withoutExtension) ?: continue
            val title = normalizeTitle(match.groupValues[1])
            val season = match.groupValues[2].toIntOrNull()
            val episode = match.groupValues[3].toIntOrNull()
            if (title.isNotBlank() && season != null && episode != null) {
                return LocalMediaFilenameHint(title = title, season = season, episode = episode)
            }
        }

        // Some release names put the actual title and year in separate bracket groups:
        // [Hope] [2026] [480p] [WEB-DL]. Keep the title group instead of deleting all brackets.
        val bracketGroups = bracketToken.findAll(withoutExtension).mapNotNull { match ->
            (match.groups[1]?.value ?: match.groups[2]?.value)?.trim()?.takeIf { it.isNotBlank() }
        }.toList()
        if (bracketGroups.isNotEmpty()) {
            val year = bracketGroups.firstNotNullOfOrNull { group ->
                yearPattern.find(group)?.groupValues?.getOrNull(1)?.toIntOrNull()
            } ?: yearPattern.find(withoutExtension)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val titleGroup = bracketGroups.firstOrNull { group ->
                !isReleaseNoise(group) && yearPattern.containsMatchIn(group).not() &&
                    normalizeTitle(group).isNotBlank()
            }
            if (titleGroup != null) {
                val title = normalizeTitle(titleGroup)
                if (title.isNotBlank()) return LocalMediaFilenameHint(title = title, year = year)
            }
        }

        val yearMatch = yearPattern.find(withoutExtension)
        val year = yearMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val titlePart = if (yearMatch != null) {
            withoutExtension.substring(0, yearMatch.range.first)
        } else {
            withoutExtension
        }
        val title = normalizeTitle(titlePart)
        return title.takeIf { it.isNotBlank() }?.let {
            LocalMediaFilenameHint(title = it, year = year)
        }
    }

    private fun isReleaseNoise(value: String): Boolean {
        val normalized = normalizeTitle(value).lowercase()
        return normalized.isBlank() ||
            normalized in knownReleaseGroups ||
            normalized.matches(Regex("""\\d{3,4}p""")) ||
            yearPattern.matches(normalized) ||
            releaseNoise.containsMatchIn(normalized) ||
            normalized in setOf("web dl", "web rip", "blu ray", "hdr", "hevc", "x265", "x264")
    }

    private fun normalizeTitle(value: String): String =
        value.replace(bracketToken, " ")
            .replace(releaseNoise, " ")
            .replace(Regex("""(?i)\\b(?:www\\.)?[a-z0-9-]+\\.(?:com|net|org)\\b"""), " ")
            .replace(separators, " ")
            .replace(Regex("""[- ]+$"""), "")
            .replace(whitespace, " ")
            .trim()
}
