package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.firebase.NexoraRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOutUser
import com.example.data.model.CallStatus
import com.example.data.model.UiState
import com.example.ui.navigation.AdminPanelRoute
import com.example.ui.navigation.AppSettingsRoute
import com.example.ui.navigation.CallScreenRoute
import com.example.ui.navigation.ChatDetailRoute
import com.example.ui.navigation.CreateGroupRoute
import com.example.ui.navigation.GroupInfoRoute
import com.example.ui.navigation.MainTabsRoute
import com.example.ui.navigation.PrivacySettingsRoute
import com.example.ui.navigation.UserProfileRoute
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.CreateGroupScreen
import com.example.ui.screens.GroupInfoScreen
import com.example.ui.screens.MainHomeScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.NexoraUserTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.CallViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialCallId = intent?.getStringExtra("callId")
        val initialChatId = intent?.getStringExtra("chatId")

        setContent {
            NexoraRootApp(
                initialCallId = initialCallId,
                initialChatId = initialChatId
            )
        }
    }
}

@Composable
fun NexoraRootApp(
    initialCallId: String? = null,
    initialChatId: String? = null
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var splashCompleted by remember { mutableStateOf(false) }

    if (!splashCompleted) {
        NexoraUserTheme {
            SplashScreen(
                onAuthenticated = { splashCompleted = true },
                onRequireAuth = { splashCompleted = true }
            )
        }
        return
    }

    val user = currentUser
    if (user == null) {
        NexoraUserTheme {
            AuthScreen(onAuthSuccess = { })
        }
    } else {
        key(user.uid) {
            AuthenticatedNexoraFlow(
                currentUserId = user.uid,
                initialCallId = initialCallId,
                initialChatId = initialChatId
            )
        }
    }
}

@Composable
private fun AuthenticatedNexoraFlow(
    currentUserId: String,
    initialCallId: String?,
    initialChatId: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(NexoraRepository(db), currentUserId)
            }
        }
    )

    val privateSettingsState by mainViewModel.privateSettings.collectAsStateWithLifecycle()
    val darkModeOverride = (privateSettingsState as? UiState.Success)?.data?.darkMode
    val useDarkTheme = darkModeOverride ?: isSystemInDarkTheme()

    DisposableEffect(currentUserId) {
        mainViewModel.setOnline(true)
        onDispose {
            mainViewModel.setOnline(false)
        }
    }

    NexoraUserTheme(darkTheme = useDarkTheme) {
        val navController = rememberNavController()
        val callsState by mainViewModel.calls.collectAsStateWithLifecycle()
        var handledIncomingCallIds by remember { mutableStateOf<Set<String>>(emptySet()) }

        LaunchedEffect(initialCallId, initialChatId) {
            if (!initialCallId.isNullOrBlank()) {
                handledIncomingCallIds = handledIncomingCallIds + initialCallId
                navController.navigate(CallScreenRoute(initialCallId))
            } else if (!initialChatId.isNullOrBlank()) {
                navController.navigate(ChatDetailRoute(initialChatId))
            }
        }

        LaunchedEffect(callsState) {
            val incoming = (callsState as? UiState.Success)?.data?.firstOrNull { call ->
                call.resolvedStatus() == CallStatus.RINGING &&
                    call.callerId != currentUserId &&
                    call.id !in handledIncomingCallIds
            }
            if (incoming != null) {
                handledIncomingCallIds = handledIncomingCallIds + incoming.id
                navController.navigate(CallScreenRoute(incoming.id))
            }
        }

        NavHost(
            navController = navController,
            startDestination = MainTabsRoute
        ) {
            composable<MainTabsRoute> {
                MainHomeScreen(
                    viewModel = mainViewModel,
                    onOpenChat = { chatId -> navController.navigate(ChatDetailRoute(chatId)) },
                    onOpenCreateGroup = { navController.navigate(CreateGroupRoute) },
                    onOpenCall = { callId -> navController.navigate(CallScreenRoute(callId)) },
                    onOpenProfile = { navController.navigate(UserProfileRoute) },
                    onOpenPrivacy = { navController.navigate(PrivacySettingsRoute) },
                    onOpenAppSettings = { navController.navigate(AppSettingsRoute) },
                    onOpenAdminPanel = { navController.navigate(AdminPanelRoute) },
                    onSignOut = {
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope,
                            onBeforeSignOut = {
                                NexoraRepository(context).updatePresence(false)
                            }
                        )
                    }
                )
            }

            composable<ChatDetailRoute> { entry ->
                val route = entry.toRoute<ChatDetailRoute>()
                val chatViewModel: ChatViewModel = viewModel(
                    key = "${currentUserId}_${route.chatId}",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            ChatViewModel(NexoraRepository(db), route.chatId, currentUserId)
                        }
                    }
                )
                ChatDetailScreen(
                    chatViewModel = chatViewModel,
                    mainViewModel = mainViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenGroupInfo = { cid -> navController.navigate(GroupInfoRoute(cid)) },
                    onOpenCall = { callId -> navController.navigate(CallScreenRoute(callId)) }
                )
            }

            composable<GroupInfoRoute> { entry ->
                val route = entry.toRoute<GroupInfoRoute>()
                val chatViewModel: ChatViewModel = viewModel(
                    key = "${currentUserId}_info_${route.chatId}",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            ChatViewModel(NexoraRepository(db), route.chatId, currentUserId)
                        }
                    }
                )
                GroupInfoScreen(
                    chatViewModel = chatViewModel,
                    mainViewModel = mainViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenCall = { callId -> navController.navigate(CallScreenRoute(callId)) }
                )
            }

            composable<CreateGroupRoute> {
                CreateGroupScreen(
                    viewModel = mainViewModel,
                    onBack = { navController.popBackStack() },
                    onGroupCreated = { chatId ->
                        navController.popBackStack()
                        navController.navigate(ChatDetailRoute(chatId))
                    }
                )
            }

            composable<CallScreenRoute> { entry ->
                val route = entry.toRoute<CallScreenRoute>()
                val callViewModel: CallViewModel = viewModel(
                    key = "${currentUserId}_call_${route.callId}",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            CallViewModel(
                                repository = NexoraRepository(db),
                                appContext = app,
                                callId = route.callId,
                                currentUserId = currentUserId
                            )
                        }
                    }
                )
                CallScreen(
                    viewModel = callViewModel,
                    onCallClosed = { navController.popBackStack() }
                )
            }

            composable<UserProfileRoute> {
                UserProfileScreen(viewModel = mainViewModel, onBack = { navController.popBackStack() })
            }

            composable<PrivacySettingsRoute> {
                PrivacySettingsScreen(viewModel = mainViewModel, onBack = { navController.popBackStack() })
            }

            composable<AppSettingsRoute> {
                AppSettingsScreen(viewModel = mainViewModel, onBack = { navController.popBackStack() })
            }

            composable<AdminPanelRoute> {
                val adminViewModel: AdminViewModel = viewModel(
                    key = "${currentUserId}_admin",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            AdminViewModel(NexoraRepository(db), currentUserId)
                        }
                    }
                )
                AdminPanelScreen(
                    viewModel = adminViewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
