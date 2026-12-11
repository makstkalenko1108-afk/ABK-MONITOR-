package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsTracker
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("ABK_MONITOR", appName)
  }

  @Test
  fun `analytics tracker initializes safely and exposes GA4 property id`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("564820540", AnalyticsTracker.GA4_PROPERTY_ID)
    assertEquals("abk-monitor GA4", AnalyticsTracker.GA4_PROPERTY_NAME)
    AnalyticsTracker.initialize(context, enabled = true)
    AnalyticsTracker.logScreenView("Radar")
    AnalyticsTracker.logRadarRefresh(targetsCount = 3, alertRaionsCount = 2, isDemo = false, silent = false)
    AnalyticsTracker.setCollectionEnabled(false)
    AnalyticsTracker.logScreenView("Settings")
  }
}
