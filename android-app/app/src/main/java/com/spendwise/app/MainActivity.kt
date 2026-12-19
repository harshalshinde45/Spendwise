package com.spendwise.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.spendwise.app.detection.BankNotificationListener
import com.spendwise.app.ui.SpendWiseViewModel
import com.spendwise.app.ui.analytics.AnalyticsScreen
import com.spendwise.app.ui.assistant.AiAssistantScreen
import com.spendwise.app.ui.auth.AuthScreen
import com.spendwise.app.ui.budgets.BudgetsScreen
import com.spendwise.app.ui.dashboard.DashboardScreen
import com.spendwise.app.ui.review.PendingReviewScreen
import com.spendwise.app.ui.settings.SettingsScreen
import com.spendwise.app.ui.theme.SpendWiseTheme
import com.spendwise.app.ui.transactions.TransactionsScreen

class MainActivity : ComponentActivity() {

    private val incomingSharedText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        handleIncomingShareIntent(intent)
        enableEdgeToEdge()
        setContent {
            SpendWiseRoot(
                sharedText = incomingSharedText.value,
                onConsumeSharedText = { incomingSharedText.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                incomingSharedText.value = shared
            }
        }
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val MAIN_TABS = listOf(
    BottomNavTab("home", "Home", Icons.Default.Home),
    BottomNavTab("transactions", "History", Icons.AutoMirrored.Filled.ReceiptLong),
    BottomNavTab("budgets", "Budgets", Icons.Default.AccountBalanceWallet),
    BottomNavTab("analytics", "Analytics", Icons.Default.Analytics),
    BottomNavTab("assistant", "AI", Icons.Default.AutoAwesome)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpendWiseRoot(
    sharedText: String? = null,
    onConsumeSharedText: () -> Unit = {},
    vm: SpendWiseViewModel = viewModel()
) {
    val authState by vm.authState.collectAsState()
    val settings by vm.settings.collectAsState()
    val snapshot by vm.financialSnapshot.collectAsState()
    val allTransactions by vm.allTransactions.collectAsState()
    val pendingSyncCount by vm.pendingSyncCount.collectAsState()
    val failedSyncCount by vm.failedSyncCount.collectAsState()
    val pendingDetections by vm.pendingDetections.collectAsState()
    val selectedMonth by vm.selectedMonth.collectAsState()
    val aiInsights by vm.aiInsights.collectAsState()
    val chatMessages by vm.chatMessages.collectAsState()
    val aiLoading by vm.aiLoading.collectAsState()
    val aiError by vm.aiError.collectAsState()
    val parseFeedback by vm.parseFeedback.collectAsState()
    val scannerTestFeedback by vm.scannerTestFeedback.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationAccessGranted by remember {
        mutableStateOf(BankNotificationListener.isNotificationAccessGranted(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessGranted = BankNotificationListener.isNotificationAccessGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SpendWiseTheme(themeMode = settings.themeMode) {
        if (!authState.isLoggedIn) {
            AuthScreen(
                authState = authState,
                currentBackendUrl = settings.backendUrl,
                onLogin = vm::login,
                onRegister = vm::register,
                onRequestReset = vm::requestPasswordReset,
                onConfirmReset = vm::confirmPasswordReset,
                onSaveBackendUrl = vm::updateBackendUrl,
                onClearMessages = vm::clearAuthMessages
            )
            return@SpendWiseTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: "home"
        val isSubScreen = currentRoute == "settings" || currentRoute == "review"

        LaunchedEffect(sharedText, authState.isLoggedIn) {
            if (authState.isLoggedIn && !sharedText.isNullOrBlank()) {
                vm.parseSharedOrPastedText(sharedText, source = "share")
                onConsumeSharedText()
                navController.navigate("review")
            }
        }

        Scaffold(
            topBar = {
                if (!isSubScreen) {
                    TopAppBar(
                        title = {
                            Text(
                                text = "SpendWise",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        actions = {
                            IconButton(onClick = { navController.navigate("review") }) {
                                BadgedBox(
                                    badge = {
                                        if (pendingDetections.isNotEmpty()) {
                                            Badge { Text(pendingDetections.size.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Smart Import & Review")
                                }
                            }
                            IconButton(onClick = { navController.navigate("settings") }) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!isSubScreen) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MAIN_TABS.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    if (currentRoute != tab.route) {
                                        navController.navigate(tab.route) {
                                            popUpTo("home") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        DashboardScreen(
                            userName = authState.userName,
                            snapshot = snapshot,
                            recentTransactions = allTransactions.filter { it.date.startsWith(selectedMonth) },
                            currencyCode = settings.currencyCode,
                            pendingSyncCount = pendingSyncCount,
                            failedSyncCount = failedSyncCount,
                            pendingDetectionsCount = pendingDetections.size,
                            notificationScannerActive = notificationAccessGranted && settings.notificationDetectionEnabled,
                            onPreviousMonth = vm::previousMonth,
                            onNextMonth = vm::nextMonth,
                            onSyncNow = vm::triggerSyncNow,
                            onOpenReview = { navController.navigate("review") },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenTransactions = { navController.navigate("transactions") },
                            onOpenBudgets = { navController.navigate("budgets") }
                        )
                    }
                    composable("transactions") {
                        TransactionsScreen(
                            transactions = allTransactions,
                            selectedMonth = selectedMonth,
                            currencyCode = settings.currencyCode,
                            onSaveTransaction = vm::saveTransaction,
                            onDeleteTransaction = vm::deleteTransaction
                        )
                    }
                    composable("budgets") {
                        BudgetsScreen(
                            snapshot = snapshot,
                            currencyCode = settings.currencyCode,
                            alertThresholds = settings.budgetAlertThresholds,
                            onSaveBudget = vm::saveBudget,
                            onUpdateThresholds = vm::updateBudgetThresholds
                        )
                    }
                    composable("analytics") {
                        AnalyticsScreen(
                            snapshot = snapshot,
                            allTransactions = allTransactions,
                            currencyCode = settings.currencyCode
                        )
                    }
                    composable("assistant") {
                        AiAssistantScreen(
                            selectedMonth = selectedMonth,
                            insights = aiInsights,
                            chatMessages = chatMessages,
                            isLoading = aiLoading,
                            errorMessage = aiError,
                            onAnalyzeMonth = vm::loadAiMonthlyInsights,
                            onSendQuestion = vm::sendAiQuestion
                        )
                    }
                    composable("review") {
                        PendingReviewScreen(
                            detections = pendingDetections,
                            currencyCode = settings.currencyCode,
                            parseFeedback = parseFeedback,
                            onBack = { navController.popBackStack() },
                            onParsePastedText = { vm.parseSharedOrPastedText(it, source = "paste") },
                            onClearFeedback = vm::clearParseFeedback,
                            onConfirm = vm::confirmDetection,
                            onReject = vm::rejectDetection
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            userName = authState.userName,
                            userEmail = authState.userEmail,
                            settings = settings,
                            pendingSyncCount = pendingSyncCount,
                            pendingDetectionsCount = pendingDetections.size,
                            notificationAccessGranted = notificationAccessGranted,
                            scannerTestFeedback = scannerTestFeedback,
                            onBack = { navController.popBackStack() },
                            onUpdateCurrency = vm::updateCurrency,
                            onUpdateTheme = vm::updateThemeMode,
                            onUpdateNotificationDetection = vm::updateNotificationDetection,
                            onUpdateAutoRecordSpends = vm::updateAutoRecordDetectedSpends,
                            onRunScannerTest = vm::runLiveNotificationScannerTest,
                            onUpdateNotifications = vm::updateNotificationsEnabled,
                            onUpdateDailySummary = vm::updateDailySummaryEnabled,
                            onUpdateBackendUrl = vm::updateBackendUrl,
                            onSyncNow = vm::triggerSyncNow,
                            onOpenReview = { navController.navigate("review") },
                            onLogout = vm::logout
                        )
                    }
                }
            }
        }
    }
}
