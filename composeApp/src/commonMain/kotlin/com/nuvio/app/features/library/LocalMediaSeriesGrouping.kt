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

enum class LocalMediaSortOption(val label: String) {
    NAME_ASC("Name A–Z"),
    RECENT_FIRST("Recently added"),
    OLDEST_FIRST("Oldest first"),
    LARGEST_FIRST("Largest first"),
    SMALLEST_FIRST("Smallest first"),
}

fun groupLocalMediaEntries(
    entries: List<LocalMediaEntry>,
    sortOption: LocalMediaSortOption = LocalMediaSortOption.NAME_ASC,
): LocalMediaGrouping {
    val seriesEntries = entries.filter { it.hint?.isEpisode == true }
    val unclassified = entries.filter { it.hint?.isEpisode != true }

    val series = seriesEntries
        .groupBy { normalizeSeriesKey(it.hint!!.title) }
        .entries
        .sortedBy { it.key }
        .map { (_, episodes) ->
            val title = episodes.first().hint!!.title.trim().replace(Regex("""\s+"""), " ")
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

    val sortedSeries = when (sortOption) {
        LocalMediaSortOption.NAME_ASC -> series.sortedBy { it.title.lowercase() }
        LocalMediaSortOption.RECENT_FIRST -> series.sortedWith(
            compareByDescending<LocalMediaSeriesGroup> { group ->
                group.seasons.flatMap { it.episodes }.mapNotNull { it.modifiedAtMillis }.maxOrNull()
                    ?: Long.MIN_VALUE
            }.thenBy { it.title.lowercase() },
        )
        LocalMediaSortOption.OLDEST_FIRST -> series.sortedWith(
            compareBy<LocalMediaSeriesGroup> { group ->
                group.seasons.flatMap { it.episodes }.mapNotNull { it.modifiedAtMillis }.minOrNull()
                    ?: Long.MAX_VALUE
            }.thenBy { it.title.lowercase() },
        )
        LocalMediaSortOption.LARGEST_FIRST -> series.sortedWith(
            compareByDescending<LocalMediaSeriesGroup> { group ->
                group.seasons.flatMap { it.episodes }.sumOf { it.sizeBytes ?: 0L }
            }.thenBy { it.title.lowercase() },
        )
        LocalMediaSortOption.SMALLEST_FIRST -> series.sortedWith(
            compareBy<LocalMediaSeriesGroup> { group ->
                group.seasons.flatMap { it.episodes }.sumOf { it.sizeBytes ?: 0L }
            }.thenBy { it.title.lowercase() },
        )
    }

    return LocalMediaGrouping(
        series = sortedSeries,
        unclassified = sortLocalMediaEntries(unclassified, sortOption),
    )
}

private fun sortLocalMediaEntries(
    entries: List<LocalMediaEntry>,
    sortOption: LocalMediaSortOption,
): List<LocalMediaEntry> = when (sortOption) {
    LocalMediaSortOption.NAME_ASC -> entries.sortedBy { it.displayName.lowercase() }
    LocalMediaSortOption.RECENT_FIRST -> entries.sortedWith(
        compareByDescending<LocalMediaEntry> { it.modifiedAtMillis ?: Long.MIN_VALUE }
            .thenBy { it.displayName.lowercase() },
    )
    LocalMediaSortOption.OLDEST_FIRST -> entries.sortedWith(
        compareBy<LocalMediaEntry> { it.modifiedAtMillis ?: Long.MAX_VALUE }
            .thenBy { it.displayName.lowercase() },
    )
    LocalMediaSortOption.LARGEST_FIRST -> entries.sortedWith(
        compareByDescending<LocalMediaEntry> { it.sizeBytes ?: -1L }
            .thenBy { it.displayName.lowercase() },
    )
    LocalMediaSortOption.SMALLEST_FIRST -> entries.sortedWith(
        compareBy<LocalMediaEntry> { it.sizeBytes ?: Long.MAX_VALUE }
            .thenBy { it.displayName.lowercase() },
    )
}

private fun normalizeSeriesKey(title: String): String =
    title.trim().replace(Regex("""\s+"""), " ").lowercase()
