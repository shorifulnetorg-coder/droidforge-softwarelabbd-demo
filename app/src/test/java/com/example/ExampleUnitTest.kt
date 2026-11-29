package com.example

import com.example.data.model.AdminRole
import com.example.data.model.AutoDeletePreset
import com.example.data.model.ChatMessage
import com.example.data.model.GlobalAppSettings
import com.example.data.model.MediaMetadata
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun expiredMessagesAndMediaReportExpiredAccurately() {
    val now = 1_700_000_000_000L
    val expiredMsg = ChatMessage(expiresAt = Timestamp(Date(now - 5_000L)))
    val activeMsg = ChatMessage(expiresAt = Timestamp(Date(now + 30_000L)))
    val permanentMsg = ChatMessage(expiresAt = null)

    assertTrue(expiredMsg.isExpiredAt(now))
    assertFalse(activeMsg.isExpiredAt(now))
    assertFalse(permanentMsg.isExpiredAt(now))

    val expiredMedia = MediaMetadata(expiresAt = Timestamp(Date(now - 1_000L)))
    val activeMedia = MediaMetadata(expiresAt = Timestamp(Date(now + 10_000L)))
    assertTrue(expiredMedia.isExpiredAt(now))
    assertFalse(activeMedia.isExpiredAt(now))
  }

  @Test
  fun autoDeletePresetFormatsDurationsCleanly() {
    assertEquals("Off", AutoDeletePreset.formatSeconds(0))
    assertEquals("30s", AutoDeletePreset.formatSeconds(30))
    assertEquals("5m", AutoDeletePreset.formatSeconds(300))
    assertEquals("1h", AutoDeletePreset.formatSeconds(3600))
    assertEquals("1d", AutoDeletePreset.formatSeconds(86400))
  }

  @Test
  fun adminRolePermissionMatrixEnforcesLeastPrivilege() {
    assertTrue(AdminRole.SUPER_ADMIN.canManageRoles)
    assertTrue(AdminRole.SUPER_ADMIN.canAccessRecordings)
    assertTrue(AdminRole.ADMIN.canManageSettings)
    assertTrue(AdminRole.ADMIN.canAccessRecordings)

    assertTrue(AdminRole.MODERATOR.canModerateUsers)
    assertTrue(AdminRole.MODERATOR.canAccessChatContent)
    assertFalse(AdminRole.MODERATOR.canAccessRecordings)
    assertFalse(AdminRole.MODERATOR.canManageRoles)

    assertFalse(AdminRole.SUPPORT.canAccessChatContent)
    assertFalse(AdminRole.SUPPORT.canAccessRecordings)
    assertFalse(AdminRole.SUPPORT.canModerateUsers)
    assertFalse(AdminRole.SUPPORT.canManageSettings)

    assertTrue(AdminRole.CONTENT_REVIEWER.canAccessChatContent)
    assertTrue(AdminRole.CONTENT_REVIEWER.canAccessRecordings)
    assertFalse(AdminRole.CONTENT_REVIEWER.canManageRoles)
    assertFalse(AdminRole.CONTENT_REVIEWER.canManageSettings)
  }

  @Test
  fun globalAppSettingsDefaultsAreSafeAndOpen() {
    val defaults = GlobalAppSettings()
    assertTrue(defaults.registrationEnabled)
    assertTrue(defaults.messagingEnabled)
    assertTrue(defaults.audioCallingEnabled)
    assertTrue(defaults.videoCallingEnabled)
    assertTrue(defaults.groupCallingEnabled)
    assertTrue(defaults.recordingEnabled)
    assertFalse(defaults.maintenanceMode)
    assertEquals(50, defaults.maxUploadSizeMb)
    assertEquals(30, defaults.recordingRetentionDays)
  }
}
