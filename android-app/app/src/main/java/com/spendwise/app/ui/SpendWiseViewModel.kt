package com.spendwise.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spendwise.app.SpendWiseApplication
import com.spendwise.app.data.local.entity.GoalEntity
import com.spendwise.app.data.local.entity.NotificationLogEntity
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.data.local.entity.SubscriptionEntity
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.preferences.UserSettings
import com.spendwise.app.data.remote.AiInsightsResponse
import com.spendwise.app.data.remote.AuditEventDto
import com.spendwise.app.data.remote.SessionItemDto
import com.spendwise.app.data.repository.AuthResult
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.domain.intelligence.FinancialSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class AiChatMessage(
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val userId: String? = null,
    val userName: String = "",
    val userEmail: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val devResetCode: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class SpendWiseViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SpendWiseApplication
    private val authRepo = app.authRepository
    private val financeRepo = app.financeRepository
    private val prefsRepo = app.preferencesRepository

    private val _authState = MutableStateFlow(
        AuthUiState(
            isLoggedIn = authRepo.isLoggedIn(),
            userId = authRepo.currentUserId(),
            userName = authRepo.currentUserName().orEmpty(),
            userEmail = authRepo.currentUserEmail().orEmpty()
        )
    )
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _selectedMonth = MutableStateFlow(YearMonth.now().toString())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings()
    )

    val allTransactions: StateFlow<List<TransactionEntity>> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) {
                financeRepo.observeAllTransactions(uid)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingSyncCount: StateFlow<Int> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observePendingSyncCount(uid) else flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val failedSyncCount: StateFlow<Int> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observeFailedSyncCount(uid) else flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingDetections: StateFlow<List<PendingDetectionEntity>> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observePendingDetections(uid) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val goals: StateFlow<List<GoalEntity>> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observeGoals(uid) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscriptions: StateFlow<List<SubscriptionEntity>> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observeSubscriptions(uid) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notificationLogs: StateFlow<List<NotificationLogEntity>> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observeNotificationLogs(uid) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationCount: StateFlow<Int> = _authState
        .flatMapLatest { auth ->
            val uid = auth.userId
            if (auth.isLoggedIn && !uid.isNullOrBlank()) financeRepo.observeUnreadNotificationCount(uid) else flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _sessions = MutableStateFlow<List<SessionItemDto>>(emptyList())
    val sessions: StateFlow<List<SessionItemDto>> = _sessions.asStateFlow()

    private val _auditEvents = MutableStateFlow<List<AuditEventDto>>(emptyList())
    val auditEvents: StateFlow<List<AuditEventDto>> = _auditEvents.asStateFlow()

    private val _exportJsonPayload = MutableStateFlow<String?>(null)
    val exportJsonPayload: StateFlow<String?> = _exportJsonPayload.asStateFlow()

    private val _privacyStatusMessage = MutableStateFlow<String?>(null)
    val privacyStatusMessage: StateFlow<String?> = _privacyStatusMessage.asStateFlow()

    private val _securityMessage = MutableStateFlow<String?>(null)
    val securityMessage: StateFlow<String?> = _securityMessage.asStateFlow()

    private val _accountActionError = MutableStateFlow<String?>(null)
    val accountActionError: StateFlow<String?> = _accountActionError.asStateFlow()

    private val currentBudgetEntity = combine(_authState, _selectedMonth) { auth, month ->
        auth.userId to month
    }.flatMapLatest { (uid, month) ->
        if (!uid.isNullOrBlank()) financeRepo.observeBudgetForMonth(uid, month) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val financialSnapshot: StateFlow<FinancialSnapshot> = combine(
        _selectedMonth,
        allTransactions,
        currentBudgetEntity,
        settings
    ) { month, txns, budget, cfg ->
        FinancialIntelligenceEngine.analyzeMonth(
            month = month,
            transactions = txns,
            monthlyBudgetPaise = budget?.monthlyLimitPaise ?: 0L,
            categoryLimitsPaise = financeRepo.parseCategoryLimits(budget?.categoryLimitsJson),
            alertThresholds = cfg.budgetAlertThresholds,
            today = LocalDate.now()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        FinancialIntelligenceEngine.analyzeMonth(
            month = YearMonth.now().toString(),
            transactions = emptyList(),
            monthlyBudgetPaise = 0L
        )
    )

    // AI Assistant & Insights State
    private val _aiInsights = MutableStateFlow<AiInsightsResponse?>(null)
    val aiInsights: StateFlow<AiInsightsResponse?> = _aiInsights.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            AiChatMessage(
                isUser = false,
                text = "Hi! I am SpendWise AI. Ask me about your monthly budget, top spending categories, or practical savings tips."
            )
        )
    )
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    init {
        if (authRepo.isLoggedIn()) {
            financeRepo.scheduleBackgroundSync()
        }
    }

    // --- Month Navigation ---
    fun previousMonth() {
        val ym = runCatching { YearMonth.parse(_selectedMonth.value) }.getOrDefault(YearMonth.now())
        _selectedMonth.value = ym.minusMonths(1).toString()
        _aiInsights.value = null
    }

    fun nextMonth() {
        val ym = runCatching { YearMonth.parse(_selectedMonth.value) }.getOrDefault(YearMonth.now())
        _selectedMonth.value = ym.plusMonths(1).toString()
        _aiInsights.value = null
    }

    // --- Auth Actions ---
    fun clearAuthMessages() {
        _authState.value = _authState.value.copy(errorMessage = null, infoMessage = null)
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            when (val res = authRepo.login(email, password)) {
                is AuthResult.Success -> {
                    _authState.value = AuthUiState(
                        isLoggedIn = true,
                        userId = authRepo.currentUserId(),
                        userName = authRepo.currentUserName().orEmpty(),
                        userEmail = authRepo.currentUserEmail().orEmpty()
                    )
                    financeRepo.scheduleBackgroundSync()
                }
                is AuthResult.Error -> {
                    _authState.value = _authState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun register(name: String, email: String, password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            when (val res = authRepo.register(name, email, password)) {
                is AuthResult.Success -> {
                    _authState.value = AuthUiState(
                        isLoggedIn = true,
                        userId = authRepo.currentUserId(),
                        userName = authRepo.currentUserName().orEmpty(),
                        userEmail = authRepo.currentUserEmail().orEmpty()
                    )
                    financeRepo.scheduleBackgroundSync()
                }
                is AuthResult.Error -> {
                    _authState.value = _authState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun requestPasswordReset(email: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            when (val res = authRepo.forgotPassword(email)) {
                is AuthResult.Success -> {
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        infoMessage = res.data.first,
                        devResetCode = res.data.second
                    )
                }
                is AuthResult.Error -> {
                    _authState.value = _authState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun confirmPasswordReset(email: String, code: String, newPassword: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            when (val res = authRepo.resetPassword(email, code, newPassword)) {
                is AuthResult.Success -> {
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        infoMessage = res.data,
                        devResetCode = null
                    )
                }
                is AuthResult.Error -> {
                    _authState.value = _authState.value.copy(isLoading = false, errorMessage = res.message)
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepo.logout()
            _authState.value = AuthUiState(isLoggedIn = false)
            _aiInsights.value = null
        }
    }

    // --- Offline-First Transaction & Budget CRUD ---
    fun saveTransaction(
        existingClientId: String? = null,
        amountPaise: Long,
        type: String,
        category: String,
        date: String,
        description: String,
        paymentMethod: String = "UPI"
    ) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.saveTransactionOfflineFirst(
                userId = uid,
                existingClientId = existingClientId,
                amountPaise = amountPaise,
                type = type,
                category = category,
                date = date,
                description = description,
                paymentMethod = paymentMethod,
                currency = settings.value.currencyCode
            )
        }
    }

    fun deleteTransaction(clientId: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.deleteTransactionOfflineFirst(uid, clientId)
        }
    }

    fun saveBudget(monthlyLimitPaise: Long, categoryLimits: Map<String, Long>) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.saveBudgetOfflineFirst(
                userId = uid,
                month = _selectedMonth.value,
                monthlyLimitPaise = monthlyLimitPaise,
                categoryLimits = categoryLimits
            )
        }
    }

    fun triggerSyncNow() {
        financeRepo.scheduleBackgroundSync()
    }

    // --- Savings Goals & Subscriptions Offline-First CRUD ---
    fun createGoal(name: String, targetPaise: Long, savedPaise: Long, targetDate: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.saveGoalOfflineFirst(
                userId = uid,
                name = name,
                targetPaise = targetPaise,
                savedPaise = savedPaise,
                targetDate = targetDate
            )
        }
    }

    fun contributeToGoal(clientId: String, amountPaise: Long) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch { financeRepo.contributeToGoalOfflineFirst(uid, clientId, amountPaise) }
    }

    fun deleteGoal(clientId: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch { financeRepo.deleteGoalOfflineFirst(uid, clientId) }
    }

    fun saveSubscription(name: String, amountPaise: Long, cycle: String, nextDueDate: String, category: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.saveSubscriptionOfflineFirst(
                userId = uid,
                name = name,
                merchant = name,
                amountPaise = amountPaise,
                billingCycle = cycle,
                nextDueDate = nextDueDate,
                category = category
            )
        }
    }

    fun deleteSubscription(clientId: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch { financeRepo.deleteSubscriptionOfflineFirst(uid, clientId) }
    }

    // --- Notifications Center ---
    fun markAllNotificationsRead() {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch { financeRepo.markAllNotificationsRead(uid) }
    }

    fun clearNotificationLogs() {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch { financeRepo.clearNotificationLogs(uid) }
    }

    // --- Security, Sessions, Privacy Export & Account Deletion ---
    fun refreshSecurityCenter() {
        viewModelScope.launch {
            financeRepo.fetchActiveSessions().onSuccess { _sessions.value = it }
            financeRepo.fetchSecurityAuditLog().onSuccess { _auditEvents.value = it }
        }
    }

    fun revokeSession(familyId: String) {
        viewModelScope.launch {
            financeRepo.revokeRemoteSession(familyId)
                .onSuccess {
                    _securityMessage.value = it
                    refreshSecurityCenter()
                }
                .onFailure { _securityMessage.value = it.message }
        }
    }

    fun logoutAllDevices() {
        viewModelScope.launch {
            financeRepo.logoutAllDevices()
                .onSuccess {
                    authRepo.logout()
                    _authState.value = AuthUiState(isLoggedIn = false, infoMessage = "All sessions revoked safely.")
                }
                .onFailure { _securityMessage.value = it.message }
        }
    }

    fun exportAllUserData() {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.exportAllFinancialDataJson(uid)
                .onSuccess { json ->
                    _exportJsonPayload.value = json
                    _privacyStatusMessage.value = "Data export ready (${json.length} bytes). Use Share/Save below."
                }
                .onFailure { _privacyStatusMessage.value = it.message }
        }
    }

    fun deleteAccountPermanently(password: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            _accountActionError.value = null
            financeRepo.deleteAccountPermanently(uid, password)
                .onSuccess { msg ->
                    _authState.value = AuthUiState(isLoggedIn = false, infoMessage = msg)
                }
                .onFailure { err ->
                    _accountActionError.value = err.message ?: "Account deletion failed."
                }
        }
    }

    // --- Pending Auto-Detection Review Actions ---
    fun confirmDetection(
        detection: PendingDetectionEntity,
        amountPaise: Long,
        category: String,
        merchant: String,
        type: String,
        date: String
    ) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.confirmPendingDetection(uid, detection, amountPaise, category, merchant, type, date)
        }
    }

    fun rejectDetection(detectionId: String) {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            financeRepo.rejectPendingDetection(uid, detectionId)
        }
    }

    private val _parseFeedback = MutableStateFlow<String?>(null)
    val parseFeedback: StateFlow<String?> = _parseFeedback.asStateFlow()

    private val _scannerTestFeedback = MutableStateFlow<String?>(null)
    val scannerTestFeedback: StateFlow<String?> = _scannerTestFeedback.asStateFlow()

    fun clearParseFeedback() {
        _parseFeedback.value = null
    }

    fun clearScannerTestFeedback() {
        _scannerTestFeedback.value = null
    }

    fun runLiveNotificationScannerTest() {
        val uid = _authState.value.userId ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val sampleRef = "TST${(now % 10_000_000L).toString().padStart(7, '0')}"
            val res = financeRepo.processIncomingNotification(
                userId = uid,
                packageName = "com.google.android.apps.nbu.paisa.user",
                title = "Swiggy",
                text = "You paid ₹149.00 via UPI. Ref: $sampleRef",
                postTime = now,
                forceIgnoreSettingToggle = true
            )
            res.onSuccess { msg ->
                _scannerTestFeedback.value = "Test passed: $msg"
            }.onFailure { err ->
                _scannerTestFeedback.value = "Test result: ${err.message ?: "Unable to record test notification."}"
            }
        }
    }

    fun parseSharedOrPastedText(rawText: String, source: String = "paste") {
        val uid = _authState.value.userId ?: return
        if (rawText.isBlank()) return
        viewModelScope.launch {
            val res = financeRepo.stageSharedOrPastedTransaction(uid, rawText, source)
            res.onSuccess { staged ->
                _parseFeedback.value = "Extracted ${staged.merchant} (${FinancialIntelligenceEngine.formatMoney(staged.amountPaise, settings.value.currencyCode)}) — review below to confirm."
            }.onFailure { err ->
                _parseFeedback.value = err.message ?: "Unable to parse transaction."
            }
        }
    }

    // --- AI Financial Assistant ---
    fun loadAiMonthlyInsights() {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            val res = financeRepo.fetchAiInsights(_selectedMonth.value)
            res.onSuccess { _aiInsights.value = it }
                .onFailure { _aiError.value = it.message }
            _aiLoading.value = false
        }
    }

    fun sendAiQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        _chatMessages.value = _chatMessages.value + AiChatMessage(isUser = true, text = trimmed)

        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null

            val localAnswer = answerLocallyDeterministically(trimmed)
            if (!settings.value.aiCloudEnabled) {
                _chatMessages.value = _chatMessages.value + AiChatMessage(
                    isUser = false,
                    text = "[Offline Local Intelligence — Cloud AI disabled in Privacy Center]\n$localAnswer"
                )
                _aiLoading.value = false
                return@launch
            }

            val res = financeRepo.askAiAssistant(trimmed, _selectedMonth.value)
            res.onSuccess { reply ->
                _chatMessages.value = _chatMessages.value + AiChatMessage(isUser = false, text = reply)
            }.onFailure { err ->
                _chatMessages.value = _chatMessages.value + AiChatMessage(
                    isUser = false,
                    text = "Offline Local Intelligence (${err.message ?: "Cloud AI unavailable"}):\n$localAnswer"
                )
            }
            _aiLoading.value = false
        }
    }

    private fun answerLocallyDeterministically(question: String): String {
        val snap = financialSnapshot.value
        val currency = settings.value.currencyCode
        val lower = question.lowercase()

        // Affordability evaluation ("Can I afford ₹2,000?")
        val affordRegex = Regex("(?i)(?:afford|buy|spend|purchase).*?(?:₹|rs\\.?|inr)?\\s*([\\d,]+(?:\\.\\d{1,2})?)")
        val match = affordRegex.find(question)
        if (match != null) {
            val amountRupees = match.groupValues[1].replace(",", "").toDoubleOrNull()
            if (amountRupees != null && amountRupees > 0) {
                val res = FinancialIntelligenceEngine.evaluateAffordability(
                    requestedPaise = Math.round(amountRupees * 100.0),
                    snapshot = snap,
                    currencyCode = currency
                )
                return "${res.summary}\n(Period analyzed: ${snap.month})"
            }
        }

        if (lower.contains("today")) {
            return "Verified Fact (${snap.month}): You have spent ${FinancialIntelligenceEngine.formatMoney(snap.todayExpensePaise, currency)} today.\n" +
                if (snap.monthlyBudgetPaise > 0) {
                    "Estimate: Safe daily allowance for remaining ${snap.daysRemaining} day(s) is ${FinancialIntelligenceEngine.formatMoney(snap.dailySafeAllowancePaise, currency)}/day."
                } else ""
        }

        if (lower.contains("category") || lower.contains("most")) {
            val top = snap.categoryBreakdown.firstOrNull { it.spentPaise > 0 }
            return if (top != null) {
                "Verified Fact (${snap.month}): Your highest spending category is ${top.category} at ${FinancialIntelligenceEngine.formatMoney(top.spentPaise, currency)} (${String.format("%.1f", top.sharePercent)}% of total outflow across ${top.count} transactions)."
            } else {
                "No outgoing expenses recorded for ${snap.month} yet."
            }
        }

        return buildString {
            append("Verified Facts (${snap.month}):\n")
            append("• Outflow: ${FinancialIntelligenceEngine.formatMoney(snap.totalExpensePaise, currency)} (Today: ${FinancialIntelligenceEngine.formatMoney(snap.todayExpensePaise, currency)})\n")
            append("• Income: ${FinancialIntelligenceEngine.formatMoney(snap.totalIncomePaise, currency)} | Net: ${FinancialIntelligenceEngine.formatMoney(snap.netSavingsPaise, currency)}\n")
            if (snap.monthlyBudgetPaise > 0) {
                append("• Remaining Budget: ${FinancialIntelligenceEngine.formatMoney(snap.remainingBudgetPaise, currency)} (${String.format("%.0f", snap.budgetUtilizationPercent)}% used)\n")
                append("Estimate: Safe daily allowance is ${FinancialIntelligenceEngine.formatMoney(snap.dailySafeAllowancePaise, currency)}/day; projected month-end spend is ${FinancialIntelligenceEngine.formatMoney(snap.projectedMonthEndPaise, currency)}.\n")
            }
            snap.recommendations.firstOrNull()?.let { append("• Guidance: $it") }
        }
    }

    // --- Settings Actions ---
    fun completeOnboarding() = viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
    fun completeFinancialProfileSetup(currency: String, monthlyBudgetPaise: Long, monthlyIncomeTargetPaise: Long) {
        viewModelScope.launch {
            prefsRepo.setCurrencyCode(currency)
            prefsRepo.setMonthlyIncomeTargetPaise(monthlyIncomeTargetPaise)
            if (monthlyBudgetPaise > 0L) {
                val uid = _authState.value.userId
                if (!uid.isNullOrBlank()) {
                    financeRepo.saveBudgetOfflineFirst(uid, _selectedMonth.value, monthlyBudgetPaise, emptyMap())
                }
            }
            prefsRepo.setProfileSetupCompleted(true)
        }
    }
    fun skipFinancialProfileSetup() = viewModelScope.launch { prefsRepo.setProfileSetupCompleted(true) }
    fun updateBackendUrl(url: String) = viewModelScope.launch { prefsRepo.setBackendUrl(url) }
    fun updateCurrency(code: String) = viewModelScope.launch { prefsRepo.setCurrencyCode(code) }
    fun updateThemeMode(mode: String) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun updateSmsDetection(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSmsDetectionEnabled(enabled) }
    fun updateNotificationDetection(enabled: Boolean) = viewModelScope.launch { prefsRepo.setNotificationDetectionEnabled(enabled) }
    fun updateAutoRecordDetectedSpends(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoRecordDetectedSpends(enabled) }
    fun updateNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
    fun updateDailySummaryEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDailySummaryEnabled(enabled) }
    fun updateHideNotificationAmounts(hidden: Boolean) = viewModelScope.launch { prefsRepo.setHideNotificationAmounts(hidden) }
    fun updateBiometricLockEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setBiometricLockEnabled(enabled) }
    fun updateScreenSecurityEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setScreenSecurityEnabled(enabled) }
    fun updateAiCloudEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAiCloudEnabled(enabled) }
    fun updateBudgetThresholds(thresholds: List<Int>) = viewModelScope.launch { prefsRepo.setBudgetAlertThresholds(thresholds) }
}
