package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AutoDeletePreset
import com.example.data.model.CallQualityPreset
import com.example.data.model.UiState
import com.example.ui.components.UserAvatar
import com.example.ui.theme.AdminNavyBg
import com.example.ui.theme.AdminPurplePrimary
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.viewmodel.MainViewModel

@Composable
fun SettingsTab(
    viewModel: MainViewModel,
    isAdmin: Boolean,
    onOpenProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSignOut: () -> Unit
) {
    val profileState by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            onClick = onOpenProfile,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(16.dp)
            ) {
                UserAvatar(
                    name = profile?.displayName ?: "Nexora User",
                    avatarUrl = profile?.avatarUrl.orEmpty(),
                    size = 62.dp,
                    showOnlineBadge = true,
                    isOnline = profile?.online ?: true
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName ?: "My Profile",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = profile?.bio?.ifBlank { "Tap to edit profile & bio" } ?: "Tap to edit profile",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isAdmin) {
            Card(
                onClick = onOpenAdminPanel,
                colors = CardDefaults.cardColors(containerColor = AdminNavyBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("open_admin_panel_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = AdminPurplePrimary,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Admin Console",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Content audit, expired message policy & call recordings",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }

        SettingsNavRow(
            icon = Icons.Filled.Person,
            title = "User Profile",
            subtitle = "Photo, display name, @username, and bio",
            onClick = onOpenProfile,
            testTag = "settings_profile_row"
        )
        SettingsNavRow(
            icon = Icons.Filled.Lock,
            title = "Privacy Settings",
            subtitle = "Last Seen, Online Status, Read Receipts, Blocked Users",
            onClick = onOpenPrivacy,
            testTag = "settings_privacy_row"
        )
        SettingsNavRow(
            icon = Icons.Filled.Tune,
            title = "Application Settings",
            subtitle = "Notifications, media auto-download, theme, call quality, default auto-delete",
            onClick = onOpenAppSettings,
            testTag = "settings_app_row"
        )

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = onSignOut,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NexoraDangerRed),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Sign Out", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val profileState by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val actionMsg by viewModel.actionMessage.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data

    var displayName by remember(profile?.userId) { mutableStateOf(profile?.displayName.orEmpty()) }
    var username by remember(profile?.userId) { mutableStateOf(profile?.username.orEmpty()) }
    var bio by remember(profile?.userId) { mutableStateOf(profile?.bio.orEmpty()) }

    LaunchedEffect(profile?.displayName, profile?.username, profile?.bio) {
        if (profile != null) {
            displayName = profile.displayName
            username = profile.username
            bio = profile.bio
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadAvatar(uri)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("User Profile") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                UserAvatar(
                    name = displayName.ifBlank { "Nexora User" },
                    avatarUrl = profile?.avatarUrl.orEmpty(),
                    size = 104.dp
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = "Upload profile picture", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (!actionMsg.isNullOrBlank()) {
                Text(actionMsg!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                prefix = { Text("@") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_username_input")
            )
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("Bio") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("profile_bio_input")
            )

            Button(
                onClick = { viewModel.updateProfile(displayName, username, bio) },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_profile_button")
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                else {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Profile")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val profileState by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val privateState by viewModel.privateSettings.collectAsStateWithLifecycle()
    val contactsState by viewModel.contacts.collectAsStateWithLifecycle()
    val actionMsg by viewModel.actionMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val blockedUids = (privateState as? UiState.Success)?.data?.blockedUids.orEmpty()
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()

    var showOnline by remember(profile?.userId) { mutableStateOf(profile?.showOnlineStatus ?: true) }
    var showLastSeen by remember(profile?.userId) { mutableStateOf(profile?.showLastSeen ?: true) }
    var readReceipts by remember(profile?.userId) { mutableStateOf(profile?.readReceiptsEnabled ?: true) }
    var discoverable by remember(profile?.userId) { mutableStateOf(profile?.discoverable ?: true) }

    LaunchedEffect(profile) {
        if (profile != null) {
            showOnline = profile.showOnlineStatus
            showLastSeen = profile.showLastSeen
            readReceipts = profile.readReceiptsEnabled
            discoverable = profile.discoverable
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Privacy Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!actionMsg.isNullOrBlank()) {
                item {
                    Text(actionMsg!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                PrivacyToggleRow("Show Online Status", "Let contacts see when you are active", showOnline) {
                    showOnline = it
                    viewModel.updatePrivacy(showOnline, showLastSeen, readReceipts, discoverable)
                }
                PrivacyToggleRow("Show Last Seen", "Share your last active timestamp", showLastSeen) {
                    showLastSeen = it
                    viewModel.updatePrivacy(showOnline, showLastSeen, readReceipts, discoverable)
                }
                PrivacyToggleRow("Read Receipts", "Show blue double-ticks when you read messages", readReceipts) {
                    readReceipts = it
                    viewModel.updatePrivacy(showOnline, showLastSeen, readReceipts, discoverable)
                }
                PrivacyToggleRow("Discoverable in Contacts", "Allow other users to find your profile", discoverable) {
                    discoverable = it
                    viewModel.updatePrivacy(showOnline, showLastSeen, readReceipts, discoverable)
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                Text("Block / Unblock Contacts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(contacts, key = { it.userId }) { contact ->
                val isBlocked = contact.userId in blockedUids
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    UserAvatar(name = contact.displayName, avatarUrl = contact.avatarUrl, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("@${contact.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(
                        onClick = { viewModel.toggleBlockUser(contact.userId, !isBlocked) }
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, tint = if (isBlocked) MaterialTheme.colorScheme.primary else NexoraDangerRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isBlocked) "Unblock" else "Block")
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val privateState by viewModel.privateSettings.collectAsStateWithLifecycle()
    val actionMsg by viewModel.actionMessage.collectAsStateWithLifecycle()
    val settings = (privateState as? UiState.Success)?.data

    var notifications by remember(settings?.userId) { mutableStateOf(settings?.notificationsEnabled ?: true) }
    var autoDownload by remember(settings?.userId) { mutableStateOf(settings?.autoDownloadMedia ?: true) }
    var darkMode by remember(settings?.userId) { mutableStateOf(settings?.darkMode ?: false) }
    var defaultTimer by remember(settings?.userId) { mutableIntStateOf(settings?.defaultAutoDeleteSeconds ?: 0) }
    var quality by remember(settings?.userId) {
        mutableStateOf(
            enumValues<CallQualityPreset>().firstOrNull { it.name == settings?.preferredCallQuality } ?: CallQualityPreset.AUTO
        )
    }

    LaunchedEffect(settings) {
        if (settings != null) {
            notifications = settings.notificationsEnabled
            autoDownload = settings.autoDownloadMedia
            darkMode = settings.darkMode
            defaultTimer = settings.defaultAutoDeleteSeconds
            quality = enumValues<CallQualityPreset>().firstOrNull { it.name == settings.preferredCallQuality } ?: CallQualityPreset.AUTO
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Application Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!actionMsg.isNullOrBlank()) {
                Text(actionMsg!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }

            PrivacyToggleRow("Push Notifications", "Receive message and incoming call notifications", notifications) {
                notifications = it
                viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
            }
            PrivacyToggleRow("Auto-Download Media", "Automatically download photos & voice notes", autoDownload) {
                autoDownload = it
                viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
            }
            PrivacyToggleRow("Dark Mode", "Switch between Light and Dark WhatsApp theme", darkMode) {
                darkMode = it
                viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
            }

            HorizontalDivider()
            Text("Default Call Video Quality", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            CallQualityPreset.entries.forEach { preset ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            quality = preset
                            viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
                        }
                ) {
                    RadioButton(
                        selected = quality == preset,
                        onClick = {
                            quality = preset
                            viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
                        }
                    )
                    Text(preset.label)
                }
            }

            HorizontalDivider()
            Text("Default Disappearing Message Timer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            AutoDeletePreset.entries.filter { it != AutoDeletePreset.CUSTOM }.forEach { preset ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            defaultTimer = preset.seconds
                            viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
                        }
                ) {
                    RadioButton(
                        selected = defaultTimer == preset.seconds,
                        onClick = {
                            defaultTimer = preset.seconds
                            viewModel.updateAppSettings(notifications, autoDownload, darkMode, defaultTimer, quality)
                        }
                    )
                    Text(preset.label)
                }
            }
        }
    }
}
