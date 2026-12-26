package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamSubtitle

internal fun String.isLocalSubtitleUri(): Boolean {
    val trimmed = trim()
    val scheme = trimmed.substringBefore(':', missingDelimiterValue = "")
        .lowercase()
    return when {
        scheme == "file" || scheme == "content" || scheme == "android.resource" -> true
        ':' !in trimmed && trimmed.startsWith("/") -> true
        else -> false
    }
}

internal fun StreamSubtitle.toAddonSubtitle(): AddonSubtitle = AddonSubtitle(
    id = url,
    url = url,
    language = language,
    display = name?.takeIf { it.isNotBlank() } ?: language,
    addonName = name,
)

internal fun mergeStreamAndAddonSubtitles(
    addonSubtitles: List<AddonSubtitle>,
    streamSubtitles: List<StreamSubtitle>,
    cachedAddonSubtitles: List<AddonSubtitle> = emptyList(),
): List<AddonSubtitle> {
    // Local sidecars are often the already-downloaded/offline copy of an online subtitle.
    // Excluding file:// and content:// here made saved translations disappear from the picker.
    if (streamSubtitles.isEmpty()) return addonSubtitles
    return (streamSubtitles.map { it.toAddonSubtitle() } + cachedAddonSubtitles + addonSubtitles)
        .distinctBy { "${it.id}|${it.url}" }
}
