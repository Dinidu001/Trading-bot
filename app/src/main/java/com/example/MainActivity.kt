package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.AppPreferencesRepository
import com.example.data.SubscriptionRepository
import com.example.model.SubscriptionStatus
import com.example.ui.TradingUiState
import com.example.ui.TradingViewModel
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOut
import com.example.ui.components.AdminDashboardDialog
import com.example.ui.components.SubscriptionPackageDialog
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutoBotScreen
import com.example.ui.screens.SignalsScreen
import com.example.ui.screens.XmConnectionScreen
import com.example.ui.theme.GoldPulseTheme
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.ThemePreference
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private object Routes {
    const val AUTO_BOT = "auto_bot"
    const val SIGNALS = "signals"
    const val BROKERS = "xm_mt5"
    const val ABOUT = "about"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_TABS = listOf(
    NavTab(Routes.AUTO_BOT, "Auto Bot", Icons.Filled.AutoGraph, Icons.Outlined.AutoGraph),
    NavTab(Routes.SIGNALS, "Signals", Icons.Filled.ShowChart, Icons.Outlined.ShowChart),
    NavTab(Routes.BROKERS, "Brokers", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavTab(Routes.ABOUT, "About", Icons.Filled.Info, Icons.Outlined.Info)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val currentUser by Firebase.auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            val user = currentUser
            if (user == null) {
                GoldPulseTheme(themePreference = ThemePreference.SYSTEM) {
                    AuthScreen(onAuthSuccess = {})
                }
            } else {
                key(user.uid) {
                    val context = LocalContext.current.applicationContext
                    val prefsRepo = remember(context) { AppPreferencesRepository(context) }
                    val subscriptionRepo = remember(context) { SubscriptionRepository(context) }
                    val viewModel: TradingViewModel = viewModel(
                        key = user.uid,
                        factory = TradingViewModel.Factory(
                            currentUserId = user.uid,
                            prefsRepo = prefsRepo,
                            subscriptionRepo = subscriptionRepo
                        )
                    )
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                    GoldPulseTheme(themePreference = uiState.themePreference) {
                        GoldPulseApp(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoldPulseApp(
    viewModel: TradingViewModel,
    uiState: TradingUiState
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val pulseColors = LocalGoldPulseColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    LaunchedEffect(uiState.statusBannerMessage) {
        val msg = uiState.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    if (uiState.showSubscriptionSheet) {
        SubscriptionPackageDialog(
            initialPackage = uiState.suggestedPackage,
            currentApprovedPackage = uiState.approvedPackage,
            currentStatus = uiState.userProfile?.statusEnum ?: SubscriptionStatus.NONE,
            latestSlip = uiState.userSlips.firstOrNull(),
            userEmail = uiState.currentUserEmail,
            isSubmitting = uiState.isSubmittingSlip,
            onDismiss = viewModel::closeSubscriptionSheet,
            onSubmitSlip = viewModel::submitSubscriptionSlip
        )
    }

    if (uiState.showAdminDashboard && uiState.adminLoggedIn) {
        AdminDashboardDialog(
            slips = uiState.adminSlips,
            users = uiState.adminUsers,
            errorMessage = uiState.adminSlipsError,
            onReviewSlip = viewModel::reviewSlipAsAdmin,
            onUpdateUserPackage = viewModel::adminUpdateUserPackage,
            onClose = viewModel::closeAdminDashboard,
            onLockAdmin = viewModel::logoutAdminPanel
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Text(
                            text = "Gold Pulse • ${uiState.selectedMarket.pairLabel}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        Surface(
                            modifier = Modifier.padding(end = 12.dp),
                            shape = RoundedCornerShape(99.dp),
                            color = if (uiState.botConfig.enabled) pulseColors.bullishContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (uiState.botConfig.enabled) "BOT ON" else "BOT OFF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.botConfig.enabled) pulseColors.bullish else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = pulseColors.gold,
                                    selectedTextColor = pulseColors.gold,
                                    indicatorColor = pulseColors.goldContainer
                                )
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
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.AUTO_BOT,
                        modifier = Modifier.widthIn(max = 760.dp)
                    ) {
                        composable(Routes.AUTO_BOT) {
                            AutoBotScreen(
                                uiState = uiState,
                                onSelectMarket = viewModel::selectMarket,
                                onSelectTimeframe = viewModel::selectTimeframe,
                                onSelectChartMode = viewModel::setChartDisplayMode,
                                onToggleBot = viewModel::toggleAutoBot,
                                onOpenPlans = { viewModel.openSubscriptionSheet() },
                                onUpdateDirectionMode = viewModel::updateBotDirectionMode,
                                onSaveBotTargets = viewModel::updateBotTargets,
                                onCloseTrade = viewModel::closeTradeManually,
                                onClearHistory = viewModel::clearTradeHistory,
                                onRefreshMarket = viewModel::refreshMarketNow
                            )
                        }
                        composable(Routes.SIGNALS) {
                            SignalsScreen(
                                uiState = uiState,
                                onSelectMarket = viewModel::selectMarket,
                                onSelectTimeframe = viewModel::selectTimeframe,
                                onSelectChartMode = viewModel::setChartDisplayMode,
                                onExecuteManualSignal = viewModel::executeManualSignal,
                                onRefreshMarket = viewModel::refreshMarketNow
                            )
                        }
                        composable(Routes.BROKERS) {
                            XmConnectionScreen(
                                uiState = uiState,
                                onConnectXm = viewModel::connectXmAccount,
                                onConnectBybit = viewModel::connectBybitAccount
                            )
                        }
                        composable(Routes.ABOUT) {
                            AboutScreen(
                                uiState = uiState,
                                onSelectTheme = viewModel::setThemePreference,
                                onOpenPlans = { viewModel.openSubscriptionSheet() },
                                onSignOut = { signOut(credentialManager, scope) },
                                onAdminLoginSuccess = viewModel::startAdminSlipsObserver,
                                onOpenAdminDashboard = viewModel::openAdminDashboard,
                                onAdminLogout = viewModel::logoutAdminPanel
                            )
                        }
                    }
                }
            }
        }
    }
}
