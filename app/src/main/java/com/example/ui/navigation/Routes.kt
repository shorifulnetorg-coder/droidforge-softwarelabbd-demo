package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object MainTabsRoute

@Serializable
data class ChatDetailRoute(val chatId: String)

@Serializable
data class GroupInfoRoute(val chatId: String)

@Serializable
data object CreateGroupRoute

@Serializable
data class CallScreenRoute(val callId: String)

@Serializable
data object UserProfileRoute

@Serializable
data object PrivacySettingsRoute

@Serializable
data object AppSettingsRoute

@Serializable
data object AdminPanelRoute

enum class MainTab(val label: String) {
    CHATS("Chats"),
    CALLS("Calls"),
    CONTACTS("Contacts"),
    GROUPS("Groups"),
    SETTINGS("Settings")
}
