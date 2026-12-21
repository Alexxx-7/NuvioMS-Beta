package com.nuvio.app.features.library

/**
 * A stable, UI-independent projection of local video files into series, seasons and episodes.
 * Files without a reliable SxxExx hint are kept in [unclassified] instead of being guessed.
 */
data class LocalMediaSeriesGroup(
    val title: String,
    val seasons: List<LocalMediaSeasonGroup>,
)

data class LocalMediaSeasonGroup(
    val seasonNumber: Int,
    val episodes: List<LocalMediaEntry>,
)

data class LocalMediaGrouping(
    val series: List<LocalMediaSeriesGroup>,
    val unclassified: List<LocalMediaEntry>,
)

fun groupLocalMediaEntries(entries: List<LocalMediaEntry>): LocalMediaGrouping {
    val seriesEntries = entries.filter { it.hint?.isEpisode == true }
    val unclassified = entries.filter { it.hint?.isEpisode != true }

    val series = seriesEntries
        .groupBy { normalizeSeriesKey(it.hint!!.title) }
        .entries
        .sortedBy { it.key }
        .map { (_, episodes) ->
            val title = episodes.first().hint!!.title.trim().replace(Regex("""\\s+"""), " ")
            val seasons = episodes
                .groupBy { it.hint!!.season!! }
                .toSortedMap()
                .map { (seasonNumber, seasonEpisodes) ->
                    LocalMediaSeasonGroup(
                        seasonNumber = seasonNumber,
                        episodes = seasonEpisodes.sortedWith(
                            compareBy<LocalMediaEntry> { it.hint!!.episode }
                                .thenBy { it.displayName.lowercase() },
                        ),
                    )
                }
            LocalMediaSeriesGroup(title = title, seasons = seasons)
        }

    return LocalMediaGrouping(series = series, unclassified = unclassified)
}

private fun normalizeSeriesKey(title: String): String =
    title.trim().replace(Regex("""\\s+"""), " ").lowercase()
