package com.nuvio.app.features.home

internal expect object HomeCatalogSettingsStorage {
    fun loadPayload(): String?
    fun savePayload(payload: String)
    fun loadOfflinePayload(key: String): String?
    fun saveOfflinePayload(key: String, payload: String)
    fun clearOfflinePayload(key: String)
}
