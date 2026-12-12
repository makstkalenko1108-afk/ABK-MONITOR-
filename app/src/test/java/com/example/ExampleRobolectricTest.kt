package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.ThreatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
  fun `chat room recommendation and attachment bounds behave as expected`() {
    assertEquals(ChatRoom.KYIV, ChatRoom.recommendForOblast("kyiv_city"))
    assertEquals(ChatRoom.SOUTH, ChatRoom.recommendForOblast("odesa"))
    assertEquals(ChatRoom.GENERAL, ChatRoom.recommendForOblast(null))

    val validMsg = ChatMessage(
      id = "m1",
      senderId = "u1",
      senderName = "Test",
      roomId = ChatRoom.KYIV.id,
      text = "Шахед біля Броварів",
      attachedTargetLabel = "Бровари",
      attachedThreatType = ThreatType.UAV.name,
      attachedLat = 50.51,
      attachedLon = 30.79
    )
    assertNotNull(validMsg.attachmentCoordinate())
    assertEquals(ThreatType.UAV, validMsg.resolvedThreatType())

    val outOfBoundsMsg = validMsg.copy(attachedLat = 10.0, attachedLon = 10.0)
    assertNull(outOfBoundsMsg.attachmentCoordinate())
  }
}
