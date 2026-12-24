package com.nuvio.app.features.home

import com.nuvio.app.features.details.MetaDetails
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class StoredHomeCatalogItems(
    val items: List<MetaPreview> = emptyList(),
    val availableItemCount: Int = 0,
    val hasMore: Boolean = false,
)

@Serializable
internal data class StoredMetaDetailsEntry(
    val baseMeta: MetaDetails,
    val metaScreenMeta: MetaDetails? = null,
    val metaScreenSettingsFingerprint: String? = null,
)

internal object OfflineMetadataCache {
    private var cachedDetailsEntries: Map<String, StoredMetaDetailsEntry>? = null

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadHomeSections(): Map<String, StoredHomeCatalogItems> =
        decode("home_sections_v1", emptyMap())

    fun saveHomeSections(sections: Map<String, StoredHomeCatalogItems>) {
        encode("home_sections_v1", sections)
    }

    fun loadCollectionHeroItems(): List<MetaPreview> =
        decode("collection_hero_v1", emptyList())

    fun saveCollectionHeroItems(items: List<MetaPreview>) {
        encode("collection_hero_v1", items)
    }

    fun loadMatchedMedia(): Map<String, List<MetaPreview>> =
        decode("matched_media_v1", emptyMap())

    fun saveMatchedMedia(matches: Map<String, List<MetaPreview>>) {
        encode("matched_media_v1", matches)
    }

    fun loadDetails(requestKey: String): StoredMetaDetailsEntry? =
        loadDetailsEntries()[requestKey]

    fun saveDetails(requestKey: String, entry: StoredMetaDetailsEntry) {
        val entries = loadDetailsEntries().toMutableMap()
        entries[requestKey] = entry
        // Bound the persistent detail cache to the most recently updated 250 entries.
        val bounded = entries.entries.toList().takeLast(250).associate { it.toPair() }
        cachedDetailsEntries = bounded
        encode("details_v1", bounded)
    }

    fun clearHomeSections() {
        HomeCatalogSettingsStorage.clearOfflinePayload("home_sections_v1")
    }

    fun clearCollectionHeroItems() {
        HomeCatalogSettingsStorage.clearOfflinePayload("collection_hero_v1")
    }

    fun clearDetails() {
        cachedDetailsEntries = emptyMap()
        HomeCatalogSettingsStorage.clearOfflinePayload("details_v1")
    }

    private fun loadDetailsEntries(): Map<String, StoredMetaDetailsEntry> =
        cachedDetailsEntries ?: decode<Map<String, StoredMetaDetailsEntry>>("details_v1", emptyMap<String, StoredMetaDetailsEntry>()).also {
            cachedDetailsEntries = it
        }

    private inline fun <reified T> decode(key: String, fallback: T): T {
        val payload = HomeCatalogSettingsStorage.loadOfflinePayload(key) ?: return fallback
        return runCatching { json.decodeFromString<T>(payload) }.getOrDefault(fallback)
    }

    private inline fun <reified T> encode(key: String, value: T) {
        runCatching { json.encodeToString(value) }
            .onSuccess { HomeCatalogSettingsStorage.saveOfflinePayload(key, it) }
    }
}
