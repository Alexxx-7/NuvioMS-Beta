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
        Regex("""(?i)^(.*?)[ ._ -]+S(\d{1,2})[ ._-]*E(\d{1,3})(?:E\d{1,3})?.*$"""),
        Regex("""(?i)^(.*?)[ ._ -]+Season[ ._-]*(\d{1,2})[ ._-]+Episode[ ._-]*(\d{1,3}).*$"""),
        Regex("""(?i)^(.*?)[ ._ -]+(\d{1,2})x(\d{1,3})(?:x\d{1,3})?.*$"""),
    )
    private val yearPattern = Regex("""(19\d{2}|20\d{2})""")
    private val releaseNoise = Regex(
        """(?i)\b(2160p|1080p|720p|480p|4k|8k|uhd|hdr10?|dv|web[- .]?dl|webrip|bluray|brrip|hdtv|x264|x265|h264|h265|hevc|av1|aac|dts|proper|repack|extended|unrated|limited|yify|rarbg)\b""",
    )
    private val separators = Regex("""[._]+""")
    private val whitespace = Regex("""\s+""")
    private val bracketedNoise = Regex("""\[[^]]*]|\([^)]*\)""")

    fun parse(fileName: String): LocalMediaFilenameHint? {
        val withoutExtension = fileName.substringBeforeLast('.', fileName).trim()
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

    private fun normalizeTitle(value: String): String =
        value.replace(separators, " ")
            .replace(releaseNoise, " ")
            .replace(bracketedNoise, " ")
            .replace(Regex("""[- ]+$"""), "")
            .replace(whitespace, " ")
            .trim()
}
