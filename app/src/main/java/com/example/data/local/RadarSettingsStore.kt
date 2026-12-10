package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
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

        val ALERT_SOUND_ENABLED = booleanPreferencesKey("alert_sound_enabled")
        val ALERT_SOUND_PROFILE = stringPreferencesKey("alert_sound_profile")
        val ALERT_VOLUME_PCT = intPreferencesKey("alert_volume_pct")
        val ALERT_NOTIF_ENABLED = booleanPreferencesKey("alert_notif_enabled")
        val ALERT_WATCHLIST_ONLY = booleanPreferencesKey("alert_watchlist_only")
        val ALERT_BALLISTIC_MISSILE = booleanPreferencesKey("alert_ballistic_missile")
        val ALERT_UAV_CAB = booleanPreferencesKey("alert_uav_cab")
        val ALERT_ALL_CLEAR = booleanPreferencesKey("alert_all_clear")
        val ALERT_RESPECT_SILENT = booleanPreferencesKey("alert_respect_silent")
    }

    val settingsFlow: Flow<RadarSettings> = context.radarDataStore.data.map { prefs ->
        val profile = prefs[Keys.ALERT_SOUND_PROFILE]?.let { raw ->
            runCatching { AlertSoundProfile.valueOf(raw) }.getOrNull()
        } ?: AlertSoundProfile.TACTICAL_BEEP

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
            ),
            alerts = AlertSettings(
                soundAlertsEnabled = prefs[Keys.ALERT_SOUND_ENABLED] ?: true,
                soundProfile = profile,
                alertVolumePercent = (prefs[Keys.ALERT_VOLUME_PCT] ?: 80).coerceIn(20, 100),
                notificationsEnabled = prefs[Keys.ALERT_NOTIF_ENABLED] ?: true,
                notifyScopeWatchlistOnly = prefs[Keys.ALERT_WATCHLIST_ONLY] ?: false,
                notifyOnBallisticAndMissiles = prefs[Keys.ALERT_BALLISTIC_MISSILE] ?: true,
                notifyOnUavAndCab = prefs[Keys.ALERT_UAV_CAB] ?: true,
                notifyOnAllClear = prefs[Keys.ALERT_ALL_CLEAR] ?: true,
                respectSilentMode = prefs[Keys.ALERT_RESPECT_SILENT] ?: true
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

    suspend fun updateAlertSettings(transform: (AlertSettings) -> AlertSettings) {
        context.radarDataStore.edit { prefs ->
            val profile = prefs[Keys.ALERT_SOUND_PROFILE]?.let { raw ->
                runCatching { AlertSoundProfile.valueOf(raw) }.getOrNull()
            } ?: AlertSoundProfile.TACTICAL_BEEP
            val current = AlertSettings(
                soundAlertsEnabled = prefs[Keys.ALERT_SOUND_ENABLED] ?: true,
                soundProfile = profile,
                alertVolumePercent = (prefs[Keys.ALERT_VOLUME_PCT] ?: 80).coerceIn(20, 100),
                notificationsEnabled = prefs[Keys.ALERT_NOTIF_ENABLED] ?: true,
                notifyScopeWatchlistOnly = prefs[Keys.ALERT_WATCHLIST_ONLY] ?: false,
                notifyOnBallisticAndMissiles = prefs[Keys.ALERT_BALLISTIC_MISSILE] ?: true,
                notifyOnUavAndCab = prefs[Keys.ALERT_UAV_CAB] ?: true,
                notifyOnAllClear = prefs[Keys.ALERT_ALL_CLEAR] ?: true,
                respectSilentMode = prefs[Keys.ALERT_RESPECT_SILENT] ?: true
            )
            val next = transform(current)
            prefs[Keys.ALERT_SOUND_ENABLED] = next.soundAlertsEnabled
            prefs[Keys.ALERT_SOUND_PROFILE] = next.soundProfile.name
            prefs[Keys.ALERT_VOLUME_PCT] = next.alertVolumePercent.coerceIn(20, 100)
            prefs[Keys.ALERT_NOTIF_ENABLED] = next.notificationsEnabled
            prefs[Keys.ALERT_WATCHLIST_ONLY] = next.notifyScopeWatchlistOnly
            prefs[Keys.ALERT_BALLISTIC_MISSILE] = next.notifyOnBallisticAndMissiles
            prefs[Keys.ALERT_UAV_CAB] = next.notifyOnUavAndCab
            prefs[Keys.ALERT_ALL_CLEAR] = next.notifyOnAllClear
            prefs[Keys.ALERT_RESPECT_SILENT] = next.respectSilentMode
        }
    }
}
