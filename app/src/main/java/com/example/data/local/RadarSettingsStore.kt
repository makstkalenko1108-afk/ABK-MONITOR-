package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.MapLayersConfig
import com.example.data.model.RadarSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.radarDataStore by preferencesDataStore(name = "skyradar_settings")

class RadarSettingsStore(private val context: Context) {

    private object Keys {
        val RADAR_TITLE = stringPreferencesKey("radar_title")
        val REFRESH_INTERVAL = intPreferencesKey("refresh_interval_sec")
        val RETENTION_MINUTES = intPreferencesKey("retention_minutes")
        val VIBRATE_WATCHLIST = booleanPreferencesKey("vibrate_watchlist")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val LAYER_OBLASTS = booleanPreferencesKey("layer_oblasts")
        val LAYER_CITY_BORDERS = booleanPreferencesKey("layer_city_borders")
        val LAYER_CITY_LABELS = booleanPreferencesKey("layer_city_labels")
        val LAYER_RIVERS_GRID = booleanPreferencesKey("layer_rivers_grid")
        val LAYER_SWEEP = booleanPreferencesKey("layer_sweep")
        val LAYER_VECTORS = booleanPreferencesKey("layer_vectors")
        val LAYER_ALERT_FILLS = booleanPreferencesKey("layer_alert_fills")
    }

    val settingsFlow: Flow<RadarSettings> = context.radarDataStore.data.map { prefs ->
        RadarSettings(
            radarTitle = prefs[Keys.RADAR_TITLE]?.takeIf { it.isNotBlank() } ?: "SKYRADAR",
            refreshIntervalSeconds = prefs[Keys.REFRESH_INTERVAL] ?: 30,
            targetRetentionMinutes = prefs[Keys.RETENTION_MINUTES] ?: 35,
            vibrateOnWatchlistThreat = prefs[Keys.VIBRATE_WATCHLIST] ?: true,
            isDemoMode = prefs[Keys.DEMO_MODE] ?: false,
            layers = MapLayersConfig(
                showOblastBorders = prefs[Keys.LAYER_OBLASTS] ?: true,
                showCityBoundaries = prefs[Keys.LAYER_CITY_BORDERS] ?: true,
                showCityLabels = prefs[Keys.LAYER_CITY_LABELS] ?: true,
                showRiversAndGrid = prefs[Keys.LAYER_RIVERS_GRID] ?: true,
                showRadarSweep = prefs[Keys.LAYER_SWEEP] ?: true,
                showTrajectoryVectors = prefs[Keys.LAYER_VECTORS] ?: true,
                showAlertFills = prefs[Keys.LAYER_ALERT_FILLS] ?: true
            )
        )
    }

    suspend fun updateTitle(title: String) {
        context.radarDataStore.edit { it[Keys.RADAR_TITLE] = title.trim().ifBlank { "SKYRADAR" } }
    }

    suspend fun updateRefreshInterval(seconds: Int) {
        context.radarDataStore.edit { it[Keys.REFRESH_INTERVAL] = seconds }
    }

    suspend fun updateRetentionMinutes(minutes: Int) {
        context.radarDataStore.edit { it[Keys.RETENTION_MINUTES] = minutes }
    }

    suspend fun updateVibrateWatchlist(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.VIBRATE_WATCHLIST] = enabled }
    }

    suspend fun updateDemoMode(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.DEMO_MODE] = enabled }
    }

    suspend fun updateLayers(transform: (MapLayersConfig) -> MapLayersConfig) {
        context.radarDataStore.edit { prefs ->
            val current = MapLayersConfig(
                showOblastBorders = prefs[Keys.LAYER_OBLASTS] ?: true,
                showCityBoundaries = prefs[Keys.LAYER_CITY_BORDERS] ?: true,
                showCityLabels = prefs[Keys.LAYER_CITY_LABELS] ?: true,
                showRiversAndGrid = prefs[Keys.LAYER_RIVERS_GRID] ?: true,
                showRadarSweep = prefs[Keys.LAYER_SWEEP] ?: true,
                showTrajectoryVectors = prefs[Keys.LAYER_VECTORS] ?: true,
                showAlertFills = prefs[Keys.LAYER_ALERT_FILLS] ?: true
            )
            val next = transform(current)
            prefs[Keys.LAYER_OBLASTS] = next.showOblastBorders
            prefs[Keys.LAYER_CITY_BORDERS] = next.showCityBoundaries
            prefs[Keys.LAYER_CITY_LABELS] = next.showCityLabels
            prefs[Keys.LAYER_RIVERS_GRID] = next.showRiversAndGrid
            prefs[Keys.LAYER_SWEEP] = next.showRadarSweep
            prefs[Keys.LAYER_VECTORS] = next.showTrajectoryVectors
            prefs[Keys.LAYER_ALERT_FILLS] = next.showAlertFills
        }
    }
}
