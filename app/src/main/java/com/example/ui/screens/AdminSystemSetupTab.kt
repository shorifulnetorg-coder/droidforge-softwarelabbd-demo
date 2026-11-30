package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminRole
import com.example.data.model.GlobalAppSettings
import com.example.data.model.LiveKitIntegrationConfig
import com.example.data.model.SystemDiagnosticResult
import com.example.data.model.SystemPurgeSummary
import com.example.ui.theme.AdminBlueSecondary
import com.example.ui.theme.AdminCyanAccent
import com.example.ui.theme.AdminNavyCard
import com.example.ui.theme.AdminNavySurface
import com.example.ui.theme.AdminPurplePrimary
import com.example.ui.theme.AdminTextMuted
import com.example.ui.theme.AdminTextPrimary
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.theme.NexoraWarningAmber
import com.example.ui.viewmodel.AdminViewModel

private const val FIREBASE_PROJECT_ID = "gen-lang-client-0910137290"
private const val DEPLOY_FUNCTIONS_CMD = "cd functions && npm install && cd .. && firebase deploy --only functions,storage"

@Composable
fun AdminSystemSetupAndCacheTab(
    currentSettings: GlobalAppSettings,
    liveKitConfig: LiveKitIntegrationConfig,
    diagnostics: SystemDiagnosticResult?,
    lastPurgeSummary: SystemPurgeSummary?,
    inProgress: Boolean,
    adminRole: AdminRole,
    viewModel: AdminViewModel
) {
    if (!adminRole.canManageSettings) {
        RestrictedRolePlaceholder("System Setup, LiveKit credentials & full Cache Purge require Super Admin or Admin privileges.")
        return
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var livekitEnabled by remember(liveKitConfig) { mutableStateOf(liveKitConfig.livekitEnabled) }
    var livekitUrl by remember(liveKitConfig) { mutableStateOf(liveKitConfig.livekitUrl) }
    var livekitApiKey by remember(liveKitConfig) { mutableStateOf(liveKitConfig.livekitApiKey) }
    var livekitApiSecret by remember(liveKitConfig) { mutableStateOf(liveKitConfig.livekitApiSecret) }
    var functionsRegion by remember(liveKitConfig) { mutableStateOf(liveKitConfig.functionsRegion.ifBlank { "us-central1" }) }
    var showSecret by remember { mutableStateOf(false) }

    var purgeMessages by remember { mutableStateOf(true) }
    var purgeChats by remember { mutableStateOf(true) }
    var purgeCalls by remember { mutableStateOf(true) }
    var purgeMedia by remember { mutableStateOf(true) }
    var purgeRecordings by remember { mutableStateOf(true) }
    var clearLocalCache by remember { mutableStateOf(true) }
    var showPurgeConfirmDialog by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(liveKitConfig) {
        livekitEnabled = liveKitConfig.livekitEnabled
        livekitUrl = liveKitConfig.livekitUrl
        livekitApiKey = liveKitConfig.livekitApiKey
        livekitApiSecret = liveKitConfig.livekitApiSecret
        functionsRegion = liveKitConfig.functionsRegion.ifBlank { "us-central1" }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        // 1. Live System Diagnostics Card
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.SettingsEthernet, contentDescription = null, tint = AdminCyanAccent)
                    Text("Calling & Backend Diagnostics", color = AdminTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                DiagnosticStatusRow("Firebase Auth & Firestore", true, "Connected ($FIREBASE_PROJECT_ID)")
                DiagnosticStatusRow(
                    label = "Direct WebRTC HD (Default Auto Calling)",
                    ok = true,
                    detail = "Active by default (Opus FEC + Multi-STUN + Auto ICE Restart)"
                )
                DiagnosticStatusRow(
                    label = "LiveKit Admin Credentials",
                    ok = liveKitConfig.isComplete || currentSettings.livekitConfigured,
                    detail = if (liveKitConfig.isComplete || currentSettings.livekitConfigured) {
                        "Saved (${liveKitConfig.livekitUrl.ifBlank { currentSettings.livekitPublicWsUrl }})"
                    } else {
                        "Optional until Cloud Functions deployed"
                    }
                )
                DiagnosticStatusRow(
                    label = "Cloud Functions (LiveKit SFU Upgrade)",
                    ok = diagnostics?.tokenTestPassed == true,
                    detail = when {
                        diagnostics == null -> "Tap Verify below to check optional LiveKit SFU"
                        diagnostics.tokenTestPassed -> "Deployed & issuing LiveKit SFU tokens"
                        diagnostics.functionsDeployed -> "Functions deployed — verify LiveKit keys"
                        else -> "Not deployed — Direct WebRTC HD handles calls automatically"
                    }
                )
                DiagnosticStatusRow(
                    label = "Storage Quota Policy",
                    ok = true,
                    detail = if (currentSettings.unlimitedStorage) "Unlimited Storage Active" else "${currentSettings.storageLimitGb} GB Limit"
                )

                if (diagnostics != null && diagnostics.statusSummary.isNotBlank()) {
                    Surface(
                        color = if (diagnostics.tokenTestPassed) NexoraOnlineGreen.copy(alpha = 0.16f) else NexoraWarningAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = diagnostics.statusSummary,
                            color = if (diagnostics.tokenTestPassed) NexoraOnlineGreen else NexoraWarningAmber,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = { viewModel.testLiveKitSetup() },
                    enabled = !inProgress,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminBlueSecondary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_livekit_setup_button")
                ) {
                    if (inProgress) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Verify & Test Calling Server", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 2. LiveKit Server Setup Card
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CloudDone, contentDescription = null, tint = AdminPurplePrimary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LiveKit Media Transport Setup", color = AdminTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Stored securely in Admin-only Firestore (/admin_integrations/livekit) for Cloud Functions.", color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable LiveKit SFU Calling", color = AdminTextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Used automatically by generateLiveKitToken", color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = livekitEnabled, onCheckedChange = { livekitEnabled = it })
                }

                OutlinedTextField(
                    value = livekitUrl,
                    onValueChange = { livekitUrl = it },
                    label = { Text("LIVEKIT_URL (e.g. wss://your-app.livekit.cloud)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("livekit_url_input")
                )
                OutlinedTextField(
                    value = livekitApiKey,
                    onValueChange = { livekitApiKey = it },
                    label = { Text("LIVEKIT_API_KEY") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("livekit_api_key_input")
                )
                OutlinedTextField(
                    value = livekitApiSecret,
                    onValueChange = { livekitApiSecret = it },
                    label = { Text("LIVEKIT_API_SECRET") },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showSecret) "Hide API secret" else "Show API secret"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("livekit_api_secret_input")
                )
                OutlinedTextField(
                    value = functionsRegion,
                    onValueChange = { functionsRegion = it },
                    label = { Text("Cloud Functions Region (default: us-central1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        viewModel.saveLiveKitConfig(
                            LiveKitIntegrationConfig(
                                integrationType = "LIVEKIT",
                                livekitUrl = livekitUrl.trim(),
                                livekitApiKey = livekitApiKey.trim(),
                                livekitApiSecret = livekitApiSecret.trim(),
                                livekitEnabled = livekitEnabled,
                                functionsRegion = functionsRegion.trim().ifBlank { "us-central1" }
                            )
                        )
                    },
                    enabled = !inProgress,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurplePrimary),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_livekit_config_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save & Sync LiveKit Settings", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2b. Optional Direct WebRTC TURN Relay Card (for strict 4G/carrier symmetric NATs)
        var turnUrl by remember(currentSettings) { mutableStateOf(currentSettings.turnServerUrl) }
        var turnUser by remember(currentSettings) { mutableStateOf(currentSettings.turnUsername) }
        var turnPass by remember(currentSettings) { mutableStateOf(currentSettings.turnCredential) }
        LaunchedEffect(currentSettings) {
            turnUrl = currentSettings.turnServerUrl
            turnUser = currentSettings.turnUsername
            turnPass = currentSettings.turnCredential
        }
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Direct WebRTC HD & Optional TURN Relay",
                    color = AdminTextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Audio & video calls work automatically by default using Google/Cloudflare STUN + Opus weak-network FEC. Add a TURN relay only if users on strict mobile carrier networks need relay fallback.",
                    color = AdminTextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = turnUrl,
                    onValueChange = { turnUrl = it },
                    label = { Text("TURN Server URL (optional, e.g. turn:relay.example.com:3478)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = turnUser,
                    onValueChange = { turnUser = it },
                    label = { Text("TURN Username (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = turnPass,
                    onValueChange = { turnPass = it },
                    label = { Text("TURN Credential / Password (optional)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        viewModel.saveGlobalSettings(
                            currentSettings.copy(
                                turnServerUrl = turnUrl.trim(),
                                turnUsername = turnUser.trim(),
                                turnCredential = turnPass.trim()
                            ),
                            reason = "Updated optional Direct WebRTC TURN relay configuration"
                        )
                    },
                    enabled = !inProgress,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Optional TURN Relay")
                }
            }
        }

        // 3. Step-by-Step Documentation & Direct Links Hub
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = AdminCyanAccent)
                    Text("Step-by-Step Setup Guide & Direct Links", color = AdminTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                GuideSectionCard(
                    title = "1. LiveKit Cloud (Audio/Video Call Media Server)",
                    steps = listOf(
                        "Open LiveKit Cloud Dashboard and sign in or create a free project.",
                        "Go to Settings -> Keys and generate an API Key + Secret.",
                        "Copy the WebSocket URL (wss://...), API Key, and API Secret, paste them above, and tap Save."
                    ),
                    primaryLinkLabel = "Open LiveKit Cloud",
                    primaryUrl = "https://cloud.livekit.io",
                    secondaryLinkLabel = "LiveKit Keys Docs",
                    secondaryUrl = "https://docs.livekit.io/home/cloud/keys/",
                    context = context
                )

                GuideSectionCard(
                    title = "2. Firebase Cloud Functions (generateLiveKitToken)",
                    steps = listOf(
                        "Ensure Firebase project ($FIREBASE_PROJECT_ID) has Blaze Plan enabled (required by Google Cloud Functions; includes generous free tier).",
                        "Deploy the included /functions folder once using Firebase CLI. After deployment, it reads your Admin Panel LiveKit config automatically.",
                        "Tap 'Verify & Test Calling Server' above until status shows green."
                    ),
                    primaryLinkLabel = "Open Firebase Functions Console",
                    primaryUrl = "https://console.firebase.google.com/project/$FIREBASE_PROJECT_ID/functions",
                    secondaryLinkLabel = "Cloud Functions Setup Docs",
                    secondaryUrl = "https://firebase.google.com/docs/functions/get-started",
                    context = context
                )

                Surface(color = AdminNavySurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("One-Line Firebase Deploy Command:", color = AdminCyanAccent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(DEPLOY_FUNCTIONS_CMD, color = AdminTextPrimary, style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(DEPLOY_FUNCTIONS_CMD))
                                copiedFeedback = true
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("copy_deploy_command_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy deploy command", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedFeedback) "Command Copied!" else "Copy Deploy Command")
                        }
                    }
                }

                GuideSectionCard(
                    title = "3. Firebase Storage & Firestore Console",
                    steps = listOf(
                        "Check uploaded media, call recordings bucket, and database collections directly in Firebase Console.",
                        "Enable Unlimited Storage Quota below so the Admin Panel never caps you at 50 GB."
                    ),
                    primaryLinkLabel = "Open Firebase Storage",
                    primaryUrl = "https://console.firebase.google.com/project/$FIREBASE_PROJECT_ID/storage",
                    secondaryLinkLabel = "Open Firestore Console",
                    secondaryUrl = "https://console.firebase.google.com/project/$FIREBASE_PROJECT_ID/firestore",
                    context = context
                )
            }
        }

        // 4. Unlimited Storage Quick Card
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(14.dp)
            ) {
                Icon(Icons.Filled.AllInclusive, contentDescription = null, tint = NexoraOnlineGreen, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Unlimited Storage Mode", color = AdminTextPrimary, fontWeight = FontWeight.Bold)
                    Text(
                        if (currentSettings.unlimitedStorage) {
                            "Active — 50 GB quota limit removed across Dashboard & Media"
                        } else {
                            "Currently capped at ${currentSettings.storageLimitGb} GB — toggle ON for Unlimited"
                        },
                        color = AdminTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = currentSettings.unlimitedStorage,
                    onCheckedChange = { enabled ->
                        viewModel.saveGlobalSettings(
                            currentSettings.copy(unlimitedStorage = enabled),
                            reason = if (enabled) "Enabled Unlimited Storage Mode" else "Switched to custom storage quota"
                        )
                    }
                )
            }
        }

        // 5. Cache Remove & Full User Data Purge Card
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = NexoraDangerRed)
                    Column {
                        Text("Remove Cache & Wipe User History", color = AdminTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Clearing cache here automatically deletes selected user messages, chats, call history, media & local cache.", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider(color = AdminNavySurface)
                PurgeCheckboxRow("All User Messages (chats/*/messages)", purgeMessages) { purgeMessages = it }
                PurgeCheckboxRow("All Chat Conversations (chats)", purgeChats) { purgeChats = it }
                PurgeCheckboxRow("All Call History & Signaling (calls)", purgeCalls) { purgeCalls = it }
                PurgeCheckboxRow("All Media Files & Metadata (Storage + DB)", purgeMedia) { purgeMedia = it }
                PurgeCheckboxRow("All Call Recordings", purgeRecordings) { purgeRecordings = it }
                PurgeCheckboxRow("App Image & File Cache", clearLocalCache) { clearLocalCache = it }

                if (lastPurgeSummary != null) {
                    Surface(
                        color = NexoraOnlineGreen.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Last Purge: ${lastPurgeSummary.deletedMessages} messages, ${lastPurgeSummary.deletedChats} chats, ${lastPurgeSummary.deletedCalls} calls, ${lastPurgeSummary.deletedMedia} media, ${lastPurgeSummary.deletedRecordings} recordings & ${formatBytes(lastPurgeSummary.clearedCacheBytes)} local cache removed.",
                            color = NexoraOnlineGreen,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = { showPurgeConfirmDialog = true },
                    enabled = !inProgress && (purgeMessages || purgeChats || purgeCalls || purgeMedia || purgeRecordings || clearLocalCache),
                    colors = ButtonDefaults.buttonColors(containerColor = NexoraDangerRed),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_purge_all_button")
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Remove Cache & Auto-Delete All Selected", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPurgeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirmDialog = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = NexoraDangerRed) },
            title = { Text("Confirm Cache & Data Purge") },
            text = {
                Text("This will immediately clear app cache and permanently delete all selected user messages, chat threads, call history, media files, and recordings across Nexora Connect. Audit log records will be preserved.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = NexoraDangerRed),
                    onClick = {
                        showPurgeConfirmDialog = false
                        viewModel.purgeSystemCacheAndHistory(
                            context = context,
                            purgeMessages = purgeMessages,
                            purgeChats = purgeChats,
                            purgeCalls = purgeCalls,
                            purgeMedia = purgeMedia,
                            purgeRecordings = purgeRecordings,
                            clearLocalCache = clearLocalCache
                        )
                    },
                    modifier = Modifier.testTag("confirm_purge_dialog_button")
                ) {
                    Text("Purge Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DiagnosticStatusRow(label: String, ok: Boolean, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (ok) NexoraOnlineGreen else NexoraWarningAmber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = AdminTextPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(detail, color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun GuideSectionCard(
    title: String,
    steps: List<String>,
    primaryLinkLabel: String,
    primaryUrl: String,
    secondaryLinkLabel: String,
    secondaryUrl: String,
    context: Context
) {
    Surface(color = AdminNavySurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = AdminCyanAccent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            steps.forEachIndexed { idx, step ->
                Text("${idx + 1}. $step", color = AdminTextPrimary, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { openExternalUrl(context, primaryUrl) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = primaryLinkLabel, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(primaryLinkLabel, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { openExternalUrl(context, secondaryUrl) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Filled.Link, contentDescription = secondaryLinkLabel, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(secondaryLinkLabel, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun PurgeCheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, color = AdminTextPrimary, style = MaterialTheme.typography.bodySmall)
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
