package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.style.TextAlign
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.UiState
import com.example.ui.navigation.MainTab
import com.example.ui.theme.AdminPurplePrimary
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.theme.NexoraWarningAmber
import com.example.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainHomeScreen(
    viewModel: MainViewModel,
    onOpenChat: (String) -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenCall: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSignOut: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.CHATS) }
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val callsState by viewModel.calls.collectAsStateWithLifecycle()
    val globalSettings by viewModel.globalAppSettings.collectAsStateWithLifecycle()
    val profileState by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val currentUserProfile = (profileState as? UiState.Success)?.data
    val context = LocalContext.current

    // Request notification permission once on Android 13+ when entering the main messaging workspace
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val incomingCall = remember(callsState, viewModel.currentUserId) {
        (callsState as? UiState.Success)?.data?.firstOrNull { call ->
            call.resolvedStatus() == CallStatus.RINGING && call.callerId != viewModel.currentUserId
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (selectedTab == MainTab.CHATS) "Nexora Connect" else selectedTab.label,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    actions = {
                        if (isAdmin) {
                            IconButton(
                                onClick = onOpenAdminPanel,
                                modifier = Modifier.testTag("admin_panel_shortcut")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = "Open Admin Panel"
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (!actionMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = actionMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = viewModel::clearMessage,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    if (globalSettings.maintenanceMode && !isAdmin) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp)
                                .testTag("maintenance_mode_notice")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = "Maintenance mode",
                                tint = NexoraWarningAmber,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(Modifier.size(16.dp))
                            Text(
                                text = "System Maintenance",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "Nexora Connect is temporarily paused by an Administrator for maintenance. Messaging and calling will resume shortly.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.size(20.dp))
                            OutlinedButton(onClick = onSignOut) {
                                Text("Sign Out")
                            }
                        }
                        return@Column
                    }

                    if (currentUserProfile?.suspended == true && !isAdmin) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp)
                                .testTag("account_suspended_notice")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Account suspended",
                                tint = NexoraDangerRed,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(Modifier.size(16.dp))
                            Text(
                                text = "Account Suspended",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = NexoraDangerRed
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = currentUserProfile.suspendedReason.ifBlank {
                                    "Your account has been suspended by a Nexora Administrator."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.size(20.dp))
                            OutlinedButton(onClick = onSignOut) {
                                Text("Sign Out")
                            }
                        }
                        return@Column
                    }

                    if (globalSettings.maintenanceMode && isAdmin) {
                        Surface(
                            color = NexoraWarningAmber.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Maintenance Mode is ON (visible to regular users; bypassed for Admins).",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (incomingCall != null) {
                        Surface(
                            color = Color(0xFF0A1F1B),
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Incoming ${if (incomingCall.resolvedCallType() == CallType.VIDEO) "Video" else "Audio"} Call",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NexoraOnlineGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = incomingCall.callerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(
                                        onClick = { viewModel.rejectIncomingCall(incomingCall.id) },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .background(NexoraDangerRed, RoundedCornerShape(50))
                                    ) {
                                        Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", tint = Color.White)
                                    }
                                    Button(
                                        onClick = { onOpenCall(incomingCall.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = NexoraOnlineGreen),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Open", color = Color(0xFF04261E), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            MainTab.CHATS -> ChatsTab(
                                viewModel = viewModel,
                                onOpenChat = onOpenChat,
                                onOpenContacts = { selectedTab = MainTab.CONTACTS },
                                onOpenCreateGroup = onOpenCreateGroup
                            )
                            MainTab.CALLS -> CallsTab(
                                viewModel = viewModel,
                                onOpenCall = onOpenCall
                            )
                            MainTab.CONTACTS -> ContactsTab(
                                viewModel = viewModel,
                                onOpenChat = onOpenChat,
                                onOpenCall = onOpenCall
                            )
                            MainTab.GROUPS -> GroupsTab(
                                viewModel = viewModel,
                                onOpenChat = onOpenChat,
                                onOpenCreateGroup = onOpenCreateGroup
                            )
                            MainTab.SETTINGS -> SettingsTab(
                                viewModel = viewModel,
                                isAdmin = isAdmin,
                                onOpenProfile = onOpenProfile,
                                onOpenPrivacy = onOpenPrivacy,
                                onOpenAppSettings = onOpenAppSettings,
                                onOpenAdminPanel = onOpenAdminPanel,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.CHATS -> if (selected) Icons.Filled.Chat else Icons.Outlined.Chat
    MainTab.CALLS -> if (selected) Icons.Filled.Call else Icons.Outlined.Call
    MainTab.CONTACTS -> if (selected) Icons.Filled.Contacts else Icons.Outlined.Contacts
    MainTab.GROUPS -> if (selected) Icons.Filled.Groups else Icons.Outlined.Groups
    MainTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}
