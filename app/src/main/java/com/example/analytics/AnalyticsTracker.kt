package com.example.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

object AnalyticsTracker {

    const val GA4_PROPERTY_NAME = "abk-monitor GA4"
    const val GA4_PROPERTY_ID = "564820540"

    @Volatile
    private var firebaseAnalytics: FirebaseAnalytics? = null

    @Volatile
    private var isEnabled: Boolean = true

    fun initialize(context: Context, enabled: Boolean = true) {
        isEnabled = enabled
        val appContext = context.applicationContext
        val instance = firebaseAnalytics ?: runCatching {
            FirebaseAnalytics.getInstance(appContext)
        }.getOrNull()?.also {
            firebaseAnalytics = it
            runCatching {
                it.setUserProperty("ga4_property_id", GA4_PROPERTY_ID)
                it.setUserProperty("ga4_property_name", GA4_PROPERTY_NAME)
                it.setDefaultEventParameters(
                    Bundle().apply {
                        putString("ga4_property_id", GA4_PROPERTY_ID)
                    }
                )
            }
        }
        runCatching {
            instance?.setAnalyticsCollectionEnabled(enabled)
        }
    }

    fun setCollectionEnabled(enabled: Boolean) {
        isEnabled = enabled
        runCatching {
            firebaseAnalytics?.setAnalyticsCollectionEnabled(enabled)
        }
    }

    fun logScreenView(screenName: String, screenClass: String = "MainActivity") {
        logEvent(
            FirebaseAnalytics.Event.SCREEN_VIEW,
            Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenClass)
            }
        )
    }

    fun logRadarRefresh(
        targetsCount: Int,
        alertRaionsCount: Int,
        isDemo: Boolean,
        silent: Boolean
    ) {
        logEvent(
            "radar_refresh",
            Bundle().apply {
                putInt("targets_count", targetsCount)
                putInt("alert_raions_count", alertRaionsCount)
                putString("mode", if (isDemo) "demo" else "live")
                putString("trigger", if (silent) "auto" else "manual")
            }
        )
    }

    fun logThreatFilter(filterName: String) {
        logEvent(
            "radar_filter_change",
            Bundle().apply {
                putString("threat_filter", filterName)
            }
        )
    }

    fun logTargetInspected(
        threatType: String,
        location: String,
        estimatedSpeedKmh: Int
    ) {
        logEvent(
            "target_inspected",
            Bundle().apply {
                putString("threat_type", threatType)
                putString("location", location.take(96))
                putInt("speed_kmh", estimatedSpeedKmh)
            }
        )
    }

    fun logHomeSectorChanged(label: String, level: String) {
        logEvent(
            "home_sector_changed",
            Bundle().apply {
                putString("sector_label", label.take(96))
                putString("sector_level", level)
            }
        )
    }

    fun logDemoModeChanged(enabled: Boolean) {
        logEvent(
            "demo_mode_toggled",
            Bundle().apply {
                putString("enabled", enabled.toString())
            }
        )
    }

    fun logShareTargetToChat(threatType: String, roomId: String) {
        logEvent(
            "target_shared_to_chat",
            Bundle().apply {
                putString("threat_type", threatType)
                putString("room_id", roomId)
            }
        )
    }

    fun logChatRoomSelected(roomId: String) {
        logEvent(
            "chat_room_selected",
            Bundle().apply {
                putString("room_id", roomId)
            }
        )
    }

    fun logChatMessageSent(roomId: String, hasAttachment: Boolean) {
        logEvent(
            "chat_message_sent",
            Bundle().apply {
                putString("room_id", roomId)
                putString("has_target_attachment", hasAttachment.toString())
            }
        )
    }

    fun logChannelToggled(username: String, enabled: Boolean) {
        logEvent(
            "channel_toggled",
            Bundle().apply {
                putString("channel_username", username.take(64))
                putString("enabled", enabled.toString())
            }
        )
    }

    fun logChannelAdded(username: String) {
        logEvent(
            "channel_added",
            Bundle().apply {
                putString("channel_username", username.take(64))
            }
        )
    }

    private fun logEvent(name: String, params: Bundle? = null) {
        if (!isEnabled) return
        val instance = firebaseAnalytics ?: return
        runCatching {
            instance.logEvent(name, params)
        }
    }
}
