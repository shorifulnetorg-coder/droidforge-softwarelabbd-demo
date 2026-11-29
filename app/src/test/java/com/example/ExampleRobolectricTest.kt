package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AutoDeletePreset
import com.example.data.model.ChatMessage
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Nexora Connect", appName)
  }

  @Test
  fun `expired messages report expired accurately`() {
    val now = 1_700_000_000_000L
    val expiredMsg = ChatMessage(expiresAt = Timestamp(Date(now - 5_000L)))
    val activeMsg = ChatMessage(expiresAt = Timestamp(Date(now + 30_000L)))
    val permanentMsg = ChatMessage(expiresAt = null)

    assertTrue(expiredMsg.isExpiredAt(now))
    assertFalse(activeMsg.isExpiredAt(now))
    assertFalse(permanentMsg.isExpiredAt(now))
  }

  @Test
  fun `auto delete preset formats durations cleanly`() {
    assertEquals("Off", AutoDeletePreset.formatSeconds(0))
    assertEquals("30s", AutoDeletePreset.formatSeconds(30))
    assertEquals("5m", AutoDeletePreset.formatSeconds(300))
    assertEquals("24h", AutoDeletePreset.formatSeconds(86400))
  }
}
