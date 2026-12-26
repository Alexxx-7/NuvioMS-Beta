package com.nuvio.app.features.home

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.catalog.CatalogTarget
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class StoredHomeCatalogItems(
    val items: List<MetaPreview> = emptyList(),
    val availableItemCount: Int = 0,
    val hasMore: Boolean = false,
    val title: String? = null,
    val subtitle: String? = null,
    val addonName: String? = null,
    val targetKind: String? = null,
    val manifestUrl: String? = null,
    val contentType: String? = null,
    val catalogId: String? = null,
    val genre: String? = null,
    val supportsPagination: Boolean = false,
    val serverConnectionId: String? = null,
    val serverLibraryId: String? = null,
    val serverCollectionId: String? = null,
)

internal fun StoredHomeCatalogItems.toHomeCatalogSection(key: String): HomeCatalogSection? {
    val type = contentType?.takeIf { it.isNotBlank() } ?: items.firstOrNull()?.type ?: return null
    val target = when (targetKind?.lowercase()) {
        "server" -> serverConnectionId?.takeIf { it.isNotBlank() }?.let { connectionId ->
            CatalogTarget.Server(connectionId, serverLibraryId ?: catalogId, type, serverCollectionId)
        }
        else -> CatalogTarget.Addon(
            manifestUrl = manifestUrl.orEmpty(),
            contentType = type,
            catalogId = catalogId?.takeIf { it.isNotBlank() } ?: key,
            genre = genre,
            supportsPagination = supportsPagination,
        )
    } ?: CatalogTarget.Addon(
        manifestUrl = manifestUrl.orEmpty(),
        contentType = type,
        catalogId = catalogId?.takeIf { it.isNotBlank() } ?: key,
        genre = genre,
        supportsPagination = supportsPagination,
    )
    return HomeCatalogSection(
        key = key,
        title = title?.takeIf { it.isNotBlank() } ?: key,
        subtitle = subtitle ?: addonName.orEmpty(),
        addonName = addonName.orEmpty(),
        target = target,
        items = items,
        availableItemCount = availableItemCount,
        hasMore = hasMore,
    )
}

internal fun HomeCatalogSection.toStoredHomeCatalogItems(): StoredHomeCatalogItems {
    val targetFields = when (val value = target) {
        is CatalogTarget.Addon -> StoredHomeCatalogItems(
            title = title,
            subtitle = subtitle,
            addonName = addonName,
            targetKind = "addon",
            manifestUrl = value.manifestUrl,
            contentType = value.contentType,
            catalogId = value.catalogId,
            genre = value.genre,
            supportsPagination = value.supportsPagination,
        )
        is CatalogTarget.Server -> StoredHomeCatalogItems(
            title = title,
            subtitle = subtitle,
            addonName = addonName,
            targetKind = "server",
            contentType = value.contentType,
            catalogId = value.libraryId,
            supportsPagination = value.supportsPagination,
            serverConnectionId = value.connectionId,
            serverLibraryId = value.libraryId,
            serverCollectionId = value.collectionId,
        )
        else -> StoredHomeCatalogItems(
            title = title,
            subtitle = subtitle,
            addonName = addonName,
            contentType = value.contentType,
            supportsPagination = value.supportsPagination,
        )
    }
    return targetFields.copy(
        items = items,
        availableItemCount = availableItemCount,
        hasMore = hasMore,
    )
}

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
