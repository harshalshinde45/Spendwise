package com.spendwise.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spendwise.app.SpendWiseApplication
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.preferences.UserSettings
import com.spendwise.app.data.remote.AiInsightsResponse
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
            val res = financeRepo.askAiAssistant(trimmed, _selectedMonth.value)
            res.onSuccess { reply ->
                _chatMessages.value = _chatMessages.value + AiChatMessage(isUser = false, text = reply)
            }.onFailure { err ->
                // Graceful offline/unconfigured fallback using verified local financial intelligence
                val snap = financialSnapshot.value
                val currency = settings.value.currencyCode
                val localFallback = buildString {
                    append("Gemini is currently offline (${err.message ?: "unavailable"}). Here is your local summary for ${snap.month}:\n")
                    append("• Expenses: ${FinancialIntelligenceEngine.formatMoney(snap.totalExpensePaise, currency)}\n")
                    append("• Income: ${FinancialIntelligenceEngine.formatMoney(snap.totalIncomePaise, currency)}\n")
                    if (snap.monthlyBudgetPaise > 0) {
                        append("• Remaining Budget: ${FinancialIntelligenceEngine.formatMoney(snap.remainingBudgetPaise, currency)} ")
                        append("(Safe daily allowance: ${FinancialIntelligenceEngine.formatMoney(snap.dailySafeAllowancePaise, currency)}/day)\n")
                    }
                    snap.recommendations.firstOrNull()?.let { append("• Tip: $it") }
                }
                _chatMessages.value = _chatMessages.value + AiChatMessage(isUser = false, text = localFallback)
            }
            _aiLoading.value = false
        }
    }

    // --- Settings Actions ---
    fun updateBackendUrl(url: String) = viewModelScope.launch { prefsRepo.setBackendUrl(url) }
    fun updateCurrency(code: String) = viewModelScope.launch { prefsRepo.setCurrencyCode(code) }
    fun updateThemeMode(mode: String) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun updateSmsDetection(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSmsDetectionEnabled(enabled) }
    fun updateNotificationDetection(enabled: Boolean) = viewModelScope.launch { prefsRepo.setNotificationDetectionEnabled(enabled) }
    fun updateAutoRecordDetectedSpends(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoRecordDetectedSpends(enabled) }
    fun updateNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
    fun updateDailySummaryEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDailySummaryEnabled(enabled) }
    fun updateBudgetThresholds(thresholds: List<Int>) = viewModelScope.launch { prefsRepo.setBudgetAlertThresholds(thresholds) }
}
