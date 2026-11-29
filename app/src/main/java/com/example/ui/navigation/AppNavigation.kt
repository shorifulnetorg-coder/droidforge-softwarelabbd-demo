package com.example.ui.navigation

import android.app.Application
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.signOutWithCleanup
import com.example.data.firebase.TelecomRepository
import com.example.data.model.AppSettings
import com.example.data.model.UiState
import com.example.ui.components.parseColorSafe
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DepositScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyUsersScreen
import com.example.ui.screens.OfferListScreen
import com.example.ui.screens.OperatorsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RechargeScreen
import com.example.ui.screens.ReferScreen
import com.example.ui.screens.SendCashScreen
import com.example.ui.screens.StatementScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.screens.UtilityServiceScreen
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.MyTelecomTheme
import com.example.ui.viewmodel.TelecomViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private data class TopLevelTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val TOP_TABS = listOf(
    TopLevelTab("home", "হোম", Icons.Filled.Home),
    TopLevelTab("statement", "স্টেটমেন্ট", Icons.AutoMirrored.Filled.ListAlt),
    TopLevelTab("support", "সাপোর্ট", Icons.Filled.HeadsetMic),
    TopLevelTab("profile", "প্রোফাইল", Icons.Filled.Person)
)

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(
    auth: FirebaseAuth = Firebase.auth
) {
    val authFlow = remember(auth) { auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val activeUser = currentUser
    if (activeUser == null) {
        MyTelecomTheme {
            AuthScreen(
                onAuthSuccess = {
                    // FirebaseAuth.AuthStateListener updates currentUser automatically
                }
            )
        }
    } else {
        key(activeUser.uid) {
            AuthenticatedTelecomApp(user = activeUser)
        }
    }
}

@Composable
private fun AuthenticatedTelecomApp(user: FirebaseUser) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: TelecomViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val repo = TelecomRepository(application)
                TelecomViewModel(
                    repository = repo,
                    currentUserId = user.uid,
                    userEmail = user.email.orEmpty(),
                    displayName = user.displayName ?: "MyTelecom ইউজার"
                )
            }
        }
    )

    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val operatorsState by viewModel.operatorsState.collectAsStateWithLifecycle()
    val offersState by viewModel.offersState.collectAsStateWithLifecycle()
    val bannersState by viewModel.bannersState.collectAsStateWithLifecycle()
    val campaignsState by viewModel.campaignsState.collectAsStateWithLifecycle()
    val referralsState by viewModel.referralsState.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val statementState by viewModel.statementState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminOrdersState.collectAsStateWithLifecycle()
    val adminDepositsState by viewModel.adminDepositsState.collectAsStateWithLifecycle()
    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val balanceVisible by viewModel.balanceVisible.collectAsStateWithLifecycle()

    val settings = (settingsState as? UiState.Success)?.data ?: AppSettings()
    val profile = (userProfileState as? UiState.Success)?.data
    val operators = (operatorsState as? UiState.Success)?.data ?: emptyList()
    val offers = (offersState as? UiState.Success)?.data ?: emptyList()
    val banners = (bannersState as? UiState.Success)?.data ?: emptyList()
    val campaigns = (campaignsState as? UiState.Success)?.data ?: emptyList()
    val referrals = (referralsState as? UiState.Success)?.data ?: emptyList()
    val ledger = (ledgerState as? UiState.Success)?.data ?: emptyList()
    val adminOrders = (adminOrdersState as? UiState.Success)?.data ?: emptyList()
    val adminDeposits = (adminDepositsState as? UiState.Success)?.data ?: emptyList()

    val primaryOverride = parseColorSafe(settings.primaryColor, BrandPrimary)
    val secondaryOverride = parseColorSafe(settings.secondaryColor, BrandSecondary)

    MyTelecomTheme(
        darkTheme = darkTheme,
        primaryColorOverride = primaryOverride,
        secondaryColorOverride = secondaryOverride
    ) {
        if (settings.maintenance && !viewModel.isAdmin) {
            StatusBlockingScreen(
                icon = Icons.Filled.Build,
                title = "রক্ষণাবেক্ষণ চলছে",
                message = settings.maintenanceMsg,
                onSignOut = { signOutWithCleanup(credentialManager, scope) {} }
            )
            return@MyTelecomTheme
        }

        if (profile?.blocked == true && !viewModel.isAdmin) {
            StatusBlockingScreen(
                icon = Icons.Filled.Block,
                title = "অ্যাকাউন্ট স্থগিত",
                message = "আপনার অ্যাকাউন্ট সাময়িকভাবে স্থগিত করা হয়েছে। সহায়তার জন্য সাপোর্টে যোগাযোগ করুন।",
                onSignOut = { signOutWithCleanup(credentialManager, scope) {} }
            )
            return@MyTelecomTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val isTopLevel = currentRoute in TOP_TABS.map { it.route }

        fun navigateTopTab(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        fun navigateTo(route: String) {
            if (route in TOP_TABS.map { it.route }) {
                navigateTopTab(route)
            } else {
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isTopLevel && useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        TOP_TABS.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTopTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (isTopLevel && !useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                TOP_TABS.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentRoute == tab.route,
                                        onClick = { navigateTopTab(tab.route) },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable("home") {
                            HomeScreen(
                                profile = profile,
                                settings = settings,
                                operators = operators,
                                banners = banners,
                                campaigns = campaigns,
                                balanceVisible = balanceVisible,
                                isAdmin = viewModel.isAdmin,
                                onToggleBalance = { viewModel.toggleBalanceVisibility() },
                                onNavigate = { route -> navigateTo(route) }
                            )
                        }
                        composable("statement") {
                            StatementScreen(
                                statementState = statementState,
                                onSupport = { navigateTopTab("support") }
                            )
                        }
                        composable("support") {
                            SupportScreen(
                                settings = settings,
                                onBack = { navigateTopTab("home") }
                            )
                        }
                        composable("profile") {
                            ProfileScreen(
                                profile = profile,
                                settings = settings,
                                darkTheme = darkTheme,
                                isAdmin = viewModel.isAdmin,
                                viewModel = viewModel,
                                onToggleTheme = { viewModel.toggleDarkTheme() },
                                onOpenRefer = { navigateTo("refer") },
                                onOpenAdmin = { navigateTo("admin") },
                                onSignedOut = {}
                            )
                        }
                        composable("offers") {
                            OperatorsScreen(
                                operators = operators,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onSelectOperator = { opId -> navigateTo("offers/$opId") }
                            )
                        }
                        composable(
                            route = "offers/{operatorId}",
                            arguments = listOf(navArgument("operatorId") { type = NavType.StringType })
                        ) { entry ->
                            val operatorId = entry.arguments?.getString("operatorId").orEmpty()
                            OfferListScreen(
                                operatorId = operatorId,
                                operators = operators,
                                offers = offers,
                                campaigns = campaigns,
                                profile = profile,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onNavigateStatement = { navigateTopTab("statement") }
                            )
                        }
                        composable("recharge") {
                            RechargeScreen(
                                settings = settings,
                                operators = operators,
                                campaigns = campaigns,
                                profile = profile,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onNavigateStatement = { navigateTopTab("statement") }
                            )
                        }
                        composable("send") {
                            SendCashScreen(
                                isCashOut = false,
                                settings = settings,
                                profile = profile,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onNavigateStatement = { navigateTopTab("statement") }
                            )
                        }
                        composable("cashout") {
                            SendCashScreen(
                                isCashOut = true,
                                settings = settings,
                                profile = profile,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onNavigateStatement = { navigateTopTab("statement") }
                            )
                        }
                        composable("deposit") {
                            DepositScreen(
                                settings = settings,
                                campaigns = campaigns,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onNavigateStatement = { navigateTopTab("statement") }
                            )
                        }
                        composable(
                            route = "service/{serviceKey}",
                            arguments = listOf(navArgument("serviceKey") { type = NavType.StringType })
                        ) { entry ->
                            val serviceKey = entry.arguments?.getString("serviceKey") ?: "bill"
                            UtilityServiceScreen(
                                serviceKey = serviceKey,
                                profile = profile,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onNavigateStatement = { navigateTopTab("statement") }
                            )
                        }
                        composable("refer") {
                            ReferScreen(
                                profile = profile,
                                settings = settings,
                                referrals = referrals,
                                ledger = ledger,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") }
                            )
                        }
                        composable("myusers") {
                            MyUsersScreen(
                                referrals = referrals,
                                onBack = { navController.popBackStack() },
                                onSupport = { navigateTopTab("support") },
                                onOpenRefer = { navigateTo("refer") }
                            )
                        }
                        composable("admin") {
                            if (viewModel.isAdmin) {
                                AdminPanelScreen(
                                    settings = settings,
                                    orders = adminOrders,
                                    deposits = adminDeposits,
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                navController.popBackStack()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBlockingScreen(
    icon: ImageVector,
    title: String,
    message: String,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(onClick = onSignOut) {
                    Text("লগআউট")
                }
            }
        }
    }
}
