package com.nuvio.app.features.home

import com.nuvio.app.features.catalog.CatalogTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class HomeOfflineRestoreTest {
    @Test
    fun addonCatalogSectionKeepsItsDisplayAndTargetDataAcrossOfflineStorage() {
        val original = HomeCatalogSection(
            key = "addon:movie:popular",
            title = "Popular Movies",
            subtitle = "Example Addon",
            addonName = "Example Addon",
            target = CatalogTarget.Addon(
                manifestUrl = "https://addon.example/manifest.json",
                contentType = "movie",
                catalogId = "popular",
                genre = "action",
                supportsPagination = true,
            ),
            items = listOf(MetaPreview(id = "tt123", type = "movie", name = "Example")),
            availableItemCount = 40,
            hasMore = true,
        )

        val restored = original.toStoredHomeCatalogItems().toHomeCatalogSection(original.key)

        assertEquals(original.key, restored?.key)
        assertEquals(original.title, restored?.title)
        assertEquals(original.subtitle, restored?.subtitle)
        assertEquals(original.addonName, restored?.addonName)
        assertEquals(original.items, restored?.items)
        assertEquals(original.availableItemCount, restored?.availableItemCount)
        assertEquals(original.hasMore, restored?.hasMore)
        val target = assertIs<CatalogTarget.Addon>(restored?.target)
        assertEquals("https://addon.example/manifest.json", target.manifestUrl)
        assertEquals("popular", target.catalogId)
        assertEquals("action", target.genre)
        assertEquals(true, target.supportsPagination)
    }

    @Test
    fun serverCatalogSectionKeepsItsTargetAcrossOfflineStorage() {
        val original = HomeCatalogSection(
            key = "server:library:series",
            title = "Series",
            subtitle = "Media Server",
            addonName = "Media Server",
            target = CatalogTarget.Server(
                connectionId = "connection-1",
                libraryId = "library-2",
                contentType = "series",
                collectionId = "collection-3",
            ),
            items = listOf(MetaPreview(id = "tmdb:456", type = "series", name = "Example Series")),
        )

        val restored = original.toStoredHomeCatalogItems().toHomeCatalogSection(original.key)

        val target = assertIs<CatalogTarget.Server>(restored?.target)
        assertEquals("connection-1", target.connectionId)
        assertEquals("library-2", target.libraryId)
        assertEquals("collection-3", target.collectionId)
        assertEquals("series", target.contentType)
    }

    @Test
    fun cachedHomeSectionsRemainVisibleWhenSettingsHaveNoLiveCatalogDefinitions() {
        val section = HomeCatalogSection(
            key = "cached:movie:popular",
            title = "Popular",
            subtitle = "Offline Addon",
            addonName = "Offline Addon",
            target = CatalogTarget.Addon("", "movie", "popular"),
            items = listOf(MetaPreview(id = "tt1", type = "movie", name = "Cached Movie")),
        )

        val items = buildEnabledHomeCatalogItems(
            settingsItems = emptyList(),
            cachedSections = listOf(section),
        )

        assertEquals(listOf(section.key), items.map { it.key })
        assertEquals(false, items.single().isCollection)
        assertEquals("Popular", items.single().defaultTitle)
    }

    @Test
    fun cachedSectionsDoNotOverrideExplicitlyConfiguredOrDisabledSettings() {
        val enabled = HomeCatalogSettingsItem(
            key = "configured",
            defaultTitle = "Configured",
            addonName = "Addon",
            enabled = true,
        )
        val disabled = HomeCatalogSettingsItem(
            key = "disabled",
            defaultTitle = "Disabled",
            addonName = "Addon",
            enabled = false,
        )
        val cached = listOf(
            HomeCatalogSection("configured", "Configured cached", "Addon", "Addon", CatalogTarget.Addon("", "movie", "one"), emptyList()),
            HomeCatalogSection("disabled", "Disabled cached", "Addon", "Addon", CatalogTarget.Addon("", "movie", "two"), emptyList()),
            HomeCatalogSection("offline-only", "Offline only", "Addon", "Addon", CatalogTarget.Addon("", "movie", "three"), emptyList()),
        )

        val items = buildEnabledHomeCatalogItems(
            settingsItems = listOf(enabled, disabled),
            cachedSections = cached,
        )

        assertEquals(listOf("configured", "offline-only"), items.map { it.key })
    }
}
