package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AdminRole
import com.example.data.model.UiState
import com.example.ui.theme.AdminBlueSecondary
import com.example.ui.theme.AdminCyanAccent
import com.example.ui.theme.AdminNavyBg
import com.example.ui.theme.AdminNavyCard
import com.example.ui.theme.AdminNavySurface
import com.example.ui.theme.AdminPurplePrimary
import com.example.ui.theme.AdminTextMuted
import com.example.ui.theme.AdminTextPrimary
import com.example.ui.theme.NexoraAdminTheme
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.theme.NexoraWarningAmber
import com.example.ui.viewmodel.AdminDashboardStats
import com.example.ui.viewmodel.AdminDateRange
import com.example.ui.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    NexoraAdminTheme {
        val currentRole by viewModel.currentAdminRole.collectAsStateWithLifecycle()
        val usersState by viewModel.allUsers.collectAsStateWithLifecycle()
        val chatsState by viewModel.allChats.collectAsStateWithLifecycle()
        val allMessagesState by viewModel.allMessages.collectAsStateWithLifecycle()
        val mediaState by viewModel.allMedia.collectAsStateWithLifecycle()
        val callsState by viewModel.allCalls.collectAsStateWithLifecycle()
        val recordingsState by viewModel.callRecordings.collectAsStateWithLifecycle()
        val adminsState by viewModel.adminsList.collectAsStateWithLifecycle()
        val auditLogsState by viewModel.auditLogs.collectAsStateWithLifecycle()
        val deletionLogsState by viewModel.deletionLogs.collectAsStateWithLifecycle()
        val globalSettings by viewModel.globalAppSettings.collectAsStateWithLifecycle()
        val liveKitConfig by viewModel.liveKitConfig.collectAsStateWithLifecycle()
        val systemDiagnostics by viewModel.systemDiagnostics.collectAsStateWithLifecycle()
        val lastPurgeSummary by viewModel.lastPurgeSummary.collectAsStateWithLifecycle()
        val setupOperationInProgress by viewModel.setupOperationInProgress.collectAsStateWithLifecycle()
        val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
        val selectedMessagesState by viewModel.selectedChatMessages.collectAsStateWithLifecycle()
        val dashboardStats by viewModel.dashboardStats.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val dateRange by viewModel.dateRange.collectAsStateWithLifecycle()
        val banner by viewModel.adminBanner.collectAsStateWithLifecycle()
        val activePlaybackUrl by viewModel.activePlaybackUrl.collectAsStateWithLifecycle()
        val activePlaybackTitle by viewModel.activePlaybackTitle.collectAsStateWithLifecycle()

        var tabIndex by remember { mutableIntStateOf(0) }
        val tabTitles = listOf(
            "Dashboard",
            "Users",
            "Chats & Msgs",
            "Media & Storage",
            "Groups",
            "Calls",
            "Recordings",
            "Settings & Auto-Del",
            "Setup & Cache",
            "Roles",
            "Audit Logs"
        )

        Scaffold(
            containerColor = AdminNavyBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = AdminPurplePrimary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Nexora Admin Console", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                if (currentRole != null) {
                                    Text(
                                        text = "Role: ${currentRole!!.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AdminCyanAccent
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to User App")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = AdminNavySurface,
                        titleContentColor = AdminTextPrimary,
                        navigationIconContentColor = AdminTextPrimary
                    )
                )
            }
        ) { padding ->
            val role = currentRole
            if (role == null) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AdminPurplePrimary)
                }
                return@Scaffold
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                ScrollableTabRow(
                    selectedTabIndex = tabIndex,
                    containerColor = AdminNavySurface,
                    contentColor = AdminTextPrimary,
                    edgePadding = 8.dp
                ) {
                    tabTitles.forEachIndexed { idx, title ->
                        Tab(
                            selected = tabIndex == idx,
                            onClick = { tabIndex = idx },
                            text = { Text(title, maxLines = 1) }
                        )
                    }
                }

                // Shared Search + Date Range Bar across modules
                Column(modifier = Modifier.fillMaxWidth().background(AdminNavySurface).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = { Text("Search users, chats, messages, media, calls, logs...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = AdminTextMuted) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = AdminTextMuted)
                                }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AdminTextPrimary,
                            unfocusedTextColor = AdminTextPrimary,
                            focusedBorderColor = AdminPurplePrimary,
                            unfocusedBorderColor = AdminNavyCard
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("admin_search_input")
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        AdminDateRange.entries.forEach { r ->
                            AdminFilterChip(selected = dateRange == r, label = r.label) {
                                viewModel.setDateRange(r)
                            }
                        }
                    }
                }

                if (!banner.isNullOrBlank()) {
                    Surface(
                        color = AdminPurplePrimary.copy(alpha = 0.28f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(banner!!, color = AdminTextPrimary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = viewModel::clearBanner, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = AdminTextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                val usersList = (usersState as? UiState.Success)?.data.orEmpty()
                val usersByUid = remember(usersList) { usersList.associateBy { it.userId } }
                val chatsList = (chatsState as? UiState.Success)?.data.orEmpty()
                val callsList = (callsState as? UiState.Success)?.data.orEmpty()
                val recordingsList = (recordingsState as? UiState.Success)?.data.orEmpty()
                val adminsList = (adminsState as? UiState.Success)?.data.orEmpty()
                val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
                val deletionLogs = (deletionLogsState as? UiState.Success)?.data.orEmpty()

                when (tabIndex) {
                    0 -> AdminDashboardTab(
                        stats = dashboardStats,
                        storageLimitGb = globalSettings.storageLimitGb,
                        unlimitedStorage = globalSettings.unlimitedStorage,
                        livekitConfigured = liveKitConfig.isComplete || globalSettings.livekitConfigured,
                        role = role,
                        onOpenSetupAndCache = { tabIndex = 8 }
                    )
                    1 -> AdminUsersModuleTab(users = usersList, searchQuery = searchQuery, adminRole = role, viewModel = viewModel)
                    2 -> AdminChatsAndMessagesModuleTab(
                        chats = chatsList,
                        allMessagesState = allMessagesState,
                        selectedChatId = selectedChatId,
                        selectedChatMessagesState = selectedMessagesState,
                        usersByUid = usersByUid,
                        searchQuery = searchQuery,
                        dateRange = dateRange,
                        adminRole = role,
                        viewModel = viewModel
                    )
                    3 -> AdminMediaStorageModuleTab(
                        mediaState = mediaState,
                        storageLimitGb = globalSettings.storageLimitGb,
                        unlimitedStorage = globalSettings.unlimitedStorage,
                        searchQuery = searchQuery,
                        dateRange = dateRange,
                        adminRole = role,
                        viewModel = viewModel,
                        onOpenSetupAndCache = { tabIndex = 8 }
                    )
                    4 -> AdminGroupsModuleTab(
                        chats = chatsList,
                        searchQuery = searchQuery,
                        adminRole = role,
                        viewModel = viewModel,
                        onInspectGroup = { gid ->
                            viewModel.selectChat(gid)
                            tabIndex = 2
                        }
                    )
                    5 -> AdminCallsModuleTab(calls = callsList, searchQuery = searchQuery, dateRange = dateRange)
                    6 -> AdminRecordingsModuleTab(
                        recordings = recordingsList,
                        searchQuery = searchQuery,
                        adminRole = role,
                        activePlaybackUrl = activePlaybackUrl,
                        activePlaybackTitle = activePlaybackTitle,
                        viewModel = viewModel
                    )
                    7 -> AdminGlobalSettingsModuleTab(currentSettings = globalSettings, adminRole = role, viewModel = viewModel)
                    8 -> AdminSystemSetupAndCacheTab(
                        currentSettings = globalSettings,
                        liveKitConfig = liveKitConfig,
                        diagnostics = systemDiagnostics,
                        lastPurgeSummary = lastPurgeSummary,
                        inProgress = setupOperationInProgress,
                        adminRole = role,
                        viewModel = viewModel
                    )
                    9 -> AdminRolesModuleTab(admins = adminsList, users = usersList, callerRole = role, viewModel = viewModel)
                    10 -> AdminAuditLogsModuleTab(auditLogs = auditLogs, deletionLogs = deletionLogs, searchQuery = searchQuery)
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardTab(
    stats: AdminDashboardStats,
    storageLimitGb: Int,
    unlimitedStorage: Boolean,
    livekitConfigured: Boolean,
    role: AdminRole,
    onOpenSetupAndCache: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().padding(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(AdminPurplePrimary, AdminBlueSecondary)))
                        .padding(18.dp)
                ) {
                    Column {
                        Text(
                            text = "Communication Dashboard",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Role: ${role.label} • Live Firebase metrics with RBAC & backend TTL purge.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AdminStatCard("Total Users", stats.totalUsers.toString(), AdminBlueSecondary, Modifier.weight(1f))
                AdminStatCard("Active Users", stats.activeUsers.toString(), NexoraOnlineGreen, Modifier.weight(1f))
                AdminStatCard("Online Users", stats.onlineUsers.toString(), AdminCyanAccent, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AdminStatCard("Total Chats", stats.totalChats.toString(), AdminPurplePrimary, Modifier.weight(1f))
                AdminStatCard(
                    label = "Total Messages",
                    value = if (stats.contentRestrictedByRole) "Restricted" else stats.totalMessages.toString(),
                    accent = AdminBlueSecondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AdminStatCard(
                    label = "Images & Videos",
                    value = if (stats.contentRestrictedByRole) "Restricted" else stats.imagesAndVideosCount.toString(),
                    accent = AdminPurplePrimary,
                    modifier = Modifier.weight(1f)
                )
                AdminStatCard(
                    label = "Audio Messages",
                    value = if (stats.contentRestrictedByRole) "Restricted" else stats.audioMessagesCount.toString(),
                    accent = AdminCyanAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AdminStatCard("Active Calls", stats.activeCalls.toString(), NexoraOnlineGreen, Modifier.weight(1f))
                AdminStatCard("Completed Calls", stats.completedCalls.toString(), AdminBlueSecondary, Modifier.weight(1f))
                AdminStatCard("Missed Calls", stats.missedCalls.toString(), NexoraDangerRed, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AdminStatCard(
                    label = "Recorded Calls",
                    value = if (stats.recordingsRestrictedByRole) "Restricted" else stats.recordedCalls.toString(),
                    accent = AdminPurplePrimary,
                    modifier = Modifier.weight(1f)
                )
                AdminStatCard(
                    label = "Storage Usage",
                    value = if (stats.contentRestrictedByRole) {
                        "Restricted"
                    } else if (unlimitedStorage) {
                        "${formatBytes(stats.storageUsageBytes)} / Unlimited"
                    } else {
                        "${formatBytes(stats.storageUsageBytes)} / ${storageLimitGb}GB"
                    },
                    accent = AdminCyanAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            AdminStatCard(
                label = "Expired Messages Purged",
                value = stats.expiredMessagesCount.toString(),
                accent = NexoraWarningAmber,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (role.canManageSettings) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AdminNavyCard),
                    shape = RoundedCornerShape(16.dp),
                    onClick = onOpenSetupAndCache,
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_setup_cache_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (livekitConfigured) "LiveKit & System Setup • Configured (Tap to Verify / Purge Cache)" else "Setup Calling (LiveKit), Links & Cache Purge →",
                            color = if (livekitConfigured) NexoraOnlineGreen else NexoraWarningAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Configure LiveKit credentials, view direct Firebase setup links, toggle Unlimited storage, or clear cache & wipe all messages/calls.",
                            color = AdminTextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AdminNavyCard),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}
