package com.spendwise.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.spendwise.app.data.local.entity.TransactionType
import com.spendwise.app.detection.BankNotificationListener
import com.spendwise.app.security.BiometricLockManager
import com.spendwise.app.ui.SpendWiseViewModel
import com.spendwise.app.ui.account.AccountManagementScreen
import com.spendwise.app.ui.analytics.AnalyticsScreen
import com.spendwise.app.ui.assistant.AiAssistantScreen
import com.spendwise.app.ui.auth.AuthScreen
import com.spendwise.app.ui.budgets.BudgetsScreen
import com.spendwise.app.ui.dashboard.DashboardScreen
import com.spendwise.app.ui.goals.GoalsScreen
import com.spendwise.app.ui.notifications.NotificationsCenterScreen
import com.spendwise.app.ui.onboarding.FinancialProfileSetupScreen
import com.spendwise.app.ui.onboarding.OnboardingScreen
import com.spendwise.app.ui.privacy.PrivacyCenterScreen
import com.spendwise.app.ui.review.PendingReviewScreen
import com.spendwise.app.ui.security.SecuritySettingsScreen
import com.spendwise.app.ui.settings.SettingsScreen
import com.spendwise.app.ui.subscriptions.SubscriptionsScreen
import com.spendwise.app.ui.sync.SyncManagementScreen
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing
import com.spendwise.app.ui.theme.SpendWiseTheme
import com.spendwise.app.ui.transactions.AddTransactionScreen
import com.spendwise.app.ui.transactions.TransactionDetailScreen
import com.spendwise.app.ui.transactions.TransactionsScreen

class MainActivity : FragmentActivity() {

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
    val goals by vm.goals.collectAsState()
    val subscriptions by vm.subscriptions.collectAsState()
    val notificationLogs by vm.notificationLogs.collectAsState()
    val unreadNotificationCount by vm.unreadNotificationCount.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val auditEvents by vm.auditEvents.collectAsState()
    val exportJsonPayload by vm.exportJsonPayload.collectAsState()
    val privacyStatusMessage by vm.privacyStatusMessage.collectAsState()
    val securityMessage by vm.securityMessage.collectAsState()
    val accountActionError by vm.accountActionError.collectAsState()

    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationAccessGranted by remember {
        mutableStateOf(BankNotificationListener.isNotificationAccessGranted(context))
    }
    var isAppUnlocked by remember { mutableStateOf(!settings.biometricLockEnabled) }
    var lockError by remember { mutableStateOf<String?>(null) }

    // Apply FLAG_SECURE screenshot & recents-thumbnail protection dynamically
    LaunchedEffect(settings.screenSecurityEnabled, activity) {
        if (settings.screenSecurityEnabled) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    LaunchedEffect(settings.biometricLockEnabled) {
        if (!settings.biometricLockEnabled) {
            isAppUnlocked = true
        }
    }

    DisposableEffect(lifecycleOwner, context, settings.biometricLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessGranted = BankNotificationListener.isNotificationAccessGranted(context)
            } else if (event == Lifecycle.Event.ON_STOP && settings.biometricLockEnabled) {
                isAppUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SpendWiseTheme(themeMode = settings.themeMode) {
        if (!settings.onboardingCompleted && !authState.isLoggedIn) {
            OnboardingScreen(onComplete = vm::completeOnboarding)
            return@SpendWiseTheme
        }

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

        if (settings.biometricLockEnabled && !isAppUnlocked && activity != null) {
            LaunchedEffect(Unit) {
                if (BiometricLockManager.canAuthenticate(activity)) {
                    BiometricLockManager.authenticate(
                        activity = activity,
                        onSuccess = {
                            isAppUnlocked = true
                            lockError = null
                        },
                        onError = { msg -> lockError = msg }
                    )
                } else {
                    isAppUnlocked = true
                }
            }
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpendWiseSpacing.xxl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "SpendWise Locked",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(top = SpendWiseSpacing.lg)
                    )
                    Text(
                        text = lockError ?: "Authenticate with biometrics or your device PIN to continue.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = SpendWiseSpacing.sm, bottom = SpendWiseSpacing.xl)
                    )
                    Button(
                        onClick = {
                            BiometricLockManager.authenticate(
                                activity = activity,
                                onSuccess = {
                                    isAppUnlocked = true
                                    lockError = null
                                },
                                onError = { msg -> lockError = msg }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = SpendWiseShapes.md
                    ) {
                        Text("Unlock SpendWise")
                    }
                }
            }
            return@SpendWiseTheme
        }

        if (!settings.profileSetupCompleted && allTransactions.isEmpty() && snapshot.monthlyBudgetPaise == 0L) {
            FinancialProfileSetupScreen(
                initialCurrency = settings.currencyCode,
                onSaveProfile = vm::completeFinancialProfileSetup,
                onSkip = vm::skipFinancialProfileSetup
            )
            return@SpendWiseTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: "home"
        val isSubScreen = currentRoute !in setOf("home", "transactions", "budgets", "analytics", "assistant")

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
                            IconButton(onClick = { navController.navigate("notifications") }) {
                                BadgedBox(
                                    badge = {
                                        val totalBadge = unreadNotificationCount + pendingDetections.size
                                        if (totalBadge > 0) {
                                            Badge { Text(totalBadge.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications & Alerts")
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
                            onOpenTransactionDetail = { cid -> navController.navigate("transaction_detail/$cid") },
                            onOpenAddExpense = { navController.navigate("add_transaction/${TransactionType.EXPENSE}") },
                            onOpenAddIncome = { navController.navigate("add_transaction/${TransactionType.INCOME}") },
                            onOpenGoals = { navController.navigate("goals") },
                            onOpenSubscriptions = { navController.navigate("subscriptions") },
                            onOpenBudgets = { navController.navigate("budgets") }
                        )
                    }
                    composable("transactions") {
                        TransactionsScreen(
                            transactions = allTransactions,
                            selectedMonth = selectedMonth,
                            currencyCode = settings.currencyCode,
                            onOpenTransactionDetail = { cid -> navController.navigate("transaction_detail/$cid") },
                            onSaveTransaction = vm::saveTransaction,
                            onDeleteTransaction = vm::deleteTransaction
                        )
                    }
                    composable("transaction_detail/{clientId}") { entry ->
                        val cid = entry.arguments?.getString("clientId").orEmpty()
                        val target = allTransactions.firstOrNull { it.clientId == cid }
                        TransactionDetailScreen(
                            transaction = target,
                            currencyCode = settings.currencyCode,
                            onBack = { navController.popBackStack() },
                            onEdit = { txn -> navController.navigate("edit_transaction/${txn.clientId}") },
                            onDelete = vm::deleteTransaction
                        )
                    }
                    composable("add_transaction/{type}") { entry ->
                        val type = entry.arguments?.getString("type") ?: TransactionType.EXPENSE
                        AddTransactionScreen(
                            initialType = type,
                            currencyCode = settings.currencyCode,
                            onBack = { navController.popBackStack() },
                            onSave = vm::saveTransaction
                        )
                    }
                    composable("edit_transaction/{clientId}") { entry ->
                        val cid = entry.arguments?.getString("clientId").orEmpty()
                        val target = allTransactions.firstOrNull { it.clientId == cid }
                        AddTransactionScreen(
                            initialType = target?.type ?: TransactionType.EXPENSE,
                            existingTransaction = target,
                            currencyCode = settings.currencyCode,
                            onBack = { navController.popBackStack() },
                            onSave = vm::saveTransaction
                        )
                    }
                    composable("goals") {
                        GoalsScreen(
                            goals = goals,
                            currencyCode = settings.currencyCode,
                            monthlyNetSavingsPaise = snapshot.netSavingsPaise,
                            onBack = { navController.popBackStack() },
                            onCreateGoal = vm::createGoal,
                            onContribute = vm::contributeToGoal,
                            onDeleteGoal = vm::deleteGoal
                        )
                    }
                    composable("subscriptions") {
                        val existingNames = subscriptions.map { it.name.lowercase() }.toSet()
                        val recurringCandidates = allTransactions
                            .filter { !it.isDeleted && it.type == TransactionType.EXPENSE }
                            .groupBy { (it.merchant ?: it.description).trim() }
                            .filter { (k, list) -> k.length >= 3 && list.size >= 2 && k.lowercase() !in existingNames }
                            .map { (k, list) -> k to (list.sumOf { it.amountPaise } / list.size) }
                        SubscriptionsScreen(
                            subscriptions = subscriptions,
                            detectedRecurringMerchants = recurringCandidates,
                            currencyCode = settings.currencyCode,
                            onBack = { navController.popBackStack() },
                            onSaveSubscription = vm::saveSubscription,
                            onDeleteSubscription = vm::deleteSubscription
                        )
                    }
                    composable("notifications") {
                        NotificationsCenterScreen(
                            logs = notificationLogs,
                            hideNotificationAmounts = settings.hideNotificationAmounts,
                            notificationsEnabled = settings.notificationsEnabled,
                            dailySummaryEnabled = settings.dailySummaryEnabled,
                            onBack = { navController.popBackStack() },
                            onMarkAllRead = vm::markAllNotificationsRead,
                            onClearAll = vm::clearNotificationLogs,
                            onToggleHideAmounts = vm::updateHideNotificationAmounts,
                            onToggleNotifications = vm::updateNotificationsEnabled,
                            onToggleDailySummary = vm::updateDailySummaryEnabled
                        )
                    }
                    composable("privacy") {
                        PrivacyCenterScreen(
                            settings = settings,
                            notificationAccessGranted = notificationAccessGranted,
                            exportJsonPayload = exportJsonPayload,
                            privacyStatusMessage = privacyStatusMessage,
                            onBack = { navController.popBackStack() },
                            onToggleAutoDetection = vm::updateNotificationDetection,
                            onToggleAiCloud = vm::updateAiCloudEnabled,
                            onExportData = vm::exportAllUserData,
                            onOpenAccountDeletion = { navController.navigate("account") },
                            onOpenSyncManagement = { navController.navigate("sync") }
                        )
                    }
                    composable("security") {
                        SecuritySettingsScreen(
                            settings = settings,
                            sessions = sessions,
                            auditEvents = auditEvents,
                            securityMessage = securityMessage,
                            onBack = { navController.popBackStack() },
                            onRefreshSecurityData = vm::refreshSecurityCenter,
                            onToggleBiometricLock = vm::updateBiometricLockEnabled,
                            onToggleScreenSecurity = vm::updateScreenSecurityEnabled,
                            onRevokeSession = vm::revokeSession,
                            onLogoutAllDevices = vm::logoutAllDevices
                        )
                    }
                    composable("sync") {
                        SyncManagementScreen(
                            settings = settings,
                            pendingSyncCount = pendingSyncCount,
                            failedSyncCount = failedSyncCount,
                            totalLocalTransactions = allTransactions.size,
                            totalLocalGoals = goals.size,
                            totalLocalSubscriptions = subscriptions.size,
                            onBack = { navController.popBackStack() },
                            onSaveBackendUrl = vm::updateBackendUrl,
                            onSyncNow = vm::triggerSyncNow
                        )
                    }
                    composable("account") {
                        AccountManagementScreen(
                            userName = authState.userName,
                            userEmail = authState.userEmail,
                            settings = settings,
                            accountActionError = accountActionError,
                            onBack = { navController.popBackStack() },
                            onUpdateCurrency = vm::updateCurrency,
                            onUpdateTheme = vm::updateThemeMode,
                            onLogout = vm::logout,
                            onDeleteAccount = vm::deleteAccountPermanently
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
                            onOpenGoals = { navController.navigate("goals") },
                            onOpenSubscriptions = { navController.navigate("subscriptions") },
                            onOpenNotificationsCenter = { navController.navigate("notifications") },
                            onOpenPrivacyCenter = { navController.navigate("privacy") },
                            onOpenSecuritySettings = { navController.navigate("security") },
                            onOpenSyncManagement = { navController.navigate("sync") },
                            onOpenAccountManagement = { navController.navigate("account") },
                            onLogout = vm::logout
                        )
                    }
                }
            }
        }
    }
}
