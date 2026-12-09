package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferencesRepository
import com.example.data.BybitBridgeClient
import com.example.data.MarketFeedService
import com.example.data.Mt5BridgeClient
import com.example.data.SubscriptionRepository
import com.example.domain.XauTechnicalAnalyzer
import com.example.model.BotConfig
import com.example.model.BotDirectionMode
import com.example.model.BrokerType
import com.example.model.BybitAccountConfig
import com.example.model.ConnectionState
import com.example.model.MarketFeedState
import com.example.model.SlipRequestRecord
import com.example.model.SubscriptionPackage
import com.example.model.Timeframe
import com.example.model.TradeDirection
import com.example.model.TradeRecord
import com.example.model.TradeSignal
import com.example.model.TradeSource
import com.example.model.TradeStatus
import com.example.model.TradingMarket
import com.example.model.UserProfile
import com.example.model.XmAccountConfig
import com.example.ui.theme.ThemePreference
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import kotlin.math.abs

enum class ChartDisplayMode(val label: String) {
    ANALYTICAL("Analysis"),
    TRADING_VIEW("TradingView"),
    CG_ORDERFLOW("CG Orderflow")
}

enum class BotEntryStatus {
    IN_TRADE,
    CONFIRMING,
    SCANNING,
    PAUSED
}

data class TradingUiState(
    val currentUserId: String = "",
    val currentUserEmail: String = "",
    val currentUserName: String = "",
    val userProfile: UserProfile? = null,
    val userSlips: List<SlipRequestRecord> = emptyList(),
    val adminLoggedIn: Boolean = false,
    val showAdminDashboard: Boolean = false,
    val adminSlips: List<SlipRequestRecord> = emptyList(),
    val adminUsers: List<UserProfile> = emptyList(),
    val adminSlipsError: String? = null,
    val showSubscriptionSheet: Boolean = false,
    val suggestedPackage: SubscriptionPackage = SubscriptionPackage.LITE_BTC,
    val isSubmittingSlip: Boolean = false,
    val selectedMarket: TradingMarket = TradingMarket.XAU_USD,
    val selectedTimeframe: Timeframe = Timeframe.M1,
    val chartDisplayMode: ChartDisplayMode = ChartDisplayMode.ANALYTICAL,
    val marketState: MarketFeedState = MarketFeedState.Loading,
    val xmConfig: XmAccountConfig = XmAccountConfig(),
    val bybitConfig: BybitAccountConfig = BybitAccountConfig(),
    val xmConnectionState: ConnectionState = ConnectionState.Disconnected,
    val bybitConnectionState: ConnectionState = ConnectionState.Disconnected,
    val botConfig: BotConfig = BotConfig(),
    val trades: List<TradeRecord> = emptyList(),
    val signalHistory: List<TradeSignal> = emptyList(),
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val statusBannerMessage: String? = null,
    val confirmProgressCount: Int = 0,
    val confirmDirection: TradeDirection? = null,
    val botActivityLog: List<String> = listOf("Ready: XAU/USD (XM) & BTC/USD (Bybit) M1–M5 Engine initialized.")
) {
    val activeConnectionState: ConnectionState
        get() = when (selectedMarket) {
            TradingMarket.XAU_USD -> xmConnectionState
            TradingMarket.BTC_USD -> bybitConnectionState
        }

    // Preserve backward-compatible alias used by existing cards
    val connectionState: ConnectionState
        get() = activeConnectionState

    val approvedPackage: SubscriptionPackage
        get() = userProfile?.packageTier ?: SubscriptionPackage.FREE

    val openTrades: List<TradeRecord>
        get() = trades.filter { it.status == TradeStatus.OPEN }

    val activeMarketOpenTrade: TradeRecord?
        get() = openTrades.firstOrNull { it.market == selectedMarket } ?: openTrades.firstOrNull()

    val closedTrades: List<TradeRecord>
        get() = trades.filter { it.status != TradeStatus.OPEN }

    val todayTrades: List<TradeRecord>
        get() {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            return trades.filter { it.openedAtMs >= startOfDay }
        }

    val todayRealizedPnl: Double
        get() = todayTrades.filter { it.status != TradeStatus.OPEN }.sumOf { it.pnlUsd }

    val openUnrealizedPnl: Double
        get() = openTrades.sumOf { it.pnlUsd }

    val totalTodayPnl: Double
        get() = todayRealizedPnl + openUnrealizedPnl

    val winRatePercent: Int
        get() {
            val closed = closedTrades
            if (closed.isEmpty()) return 0
            val wins = closed.count { it.pnlUsd > 0 }
            return ((wins * 100.0) / closed.size).toInt()
        }

    val effectiveBalanceUsd: Double
        get() {
            val fallbackCap = when (selectedMarket) {
                TradingMarket.XAU_USD -> xmConfig.capitalUsd
                TradingMarket.BTC_USD -> bybitConfig.capitalUsd
            }
            val base = when (val c = activeConnectionState) {
                is ConnectionState.Connected -> c.balanceUsd
                else -> fallbackCap
            }
            val marketRealized = todayTrades
                .filter { it.status != TradeStatus.OPEN && it.market == selectedMarket }
                .sumOf { it.pnlUsd }
            return (base + marketRealized).coerceAtLeast(0.0)
        }

    val effectiveEquityUsd: Double
        get() {
            val marketUnrealized = openTrades
                .filter { it.market == selectedMarket }
                .sumOf { it.pnlUsd }
            return (effectiveBalanceUsd + marketUnrealized).coerceAtLeast(0.0)
        }

    val botEntryStatus: BotEntryStatus
        get() = when {
            activeMarketOpenTrade != null -> BotEntryStatus.IN_TRADE
            !botConfig.enabled -> BotEntryStatus.PAUSED
            confirmProgressCount > 0 && confirmDirection != null -> BotEntryStatus.CONFIRMING
            else -> BotEntryStatus.SCANNING
        }

    val botEntryStatusText: String
        get() {
            val activeTrade = activeMarketOpenTrade
            if (activeTrade != null) {
                return "IN TRADE: ${activeTrade.direction.label} ${activeTrade.symbol} @ ${String.format("%.2f", activeTrade.entryPrice)} (${String.format("%+.2f$", activeTrade.pnlUsd)})"
            }
            if (!botConfig.enabled) {
                return "BOT PAUSED • Free signals active (${selectedMarket.pairLabel})"
            }
            if (confirmProgressCount > 0 && confirmDirection != null) {
                return "CONFIRMING ENTRY ($confirmProgressCount/2) • ${confirmDirection.label} ${selectedMarket.pairLabel}"
            }
            val market = marketState as? MarketFeedState.Ready
            val consensus = market?.currentSignal?.let { "${it.consensusCount}/${it.consensusTotal}" } ?: "0/9"
            return "SCANNING FOR CONFIRMATION ($consensus aligned) • 0-Conflict Gate"
        }
}

class TradingViewModel(
    private val currentUserId: String,
    private val prefsRepo: AppPreferencesRepository,
    private val subscriptionRepo: SubscriptionRepository,
    private val marketService: MarketFeedService = MarketFeedService(),
    private val mt5Bridge: Mt5BridgeClient = Mt5BridgeClient(),
    private val bybitBridge: BybitBridgeClient = BybitBridgeClient()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TradingUiState(
            currentUserId = currentUserId,
            currentUserEmail = Firebase.auth.currentUser?.email.orEmpty(),
            currentUserName = Firebase.auth.currentUser?.displayName.orEmpty()
        )
    )
    val uiState: StateFlow<TradingUiState> = _uiState.asStateFlow()

    private var lastAutoTradeTimestampMs: Long = 0L
    private var pendingConfirmDirection: TradeDirection? = null
    private var pendingConfirmCount: Int = 0
    private val marketFetchMutex = Mutex()
    private var adminSlipsJob: Job? = null
    private var adminUsersJob: Job? = null

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                subscriptionRepo.ensureUserProfileExists(user)
            }

            val savedXm = prefsRepo.xmConfigFlow.first()
            val savedBybit = prefsRepo.bybitConfigFlow.first()
            val savedBot = prefsRepo.botConfigFlow.first()
            val savedTrades = prefsRepo.tradeHistoryFlow.first()
            val savedTheme = prefsRepo.themePreferenceFlow.first()

            _uiState.update {
                it.copy(
                    xmConfig = savedXm,
                    bybitConfig = savedBybit,
                    botConfig = savedBot,
                    selectedMarket = savedBot.activeMarket,
                    selectedTimeframe = savedBot.timeframe,
                    trades = savedTrades,
                    themePreference = savedTheme
                )
            }

            connectXmAccount(savedXm, silent = true)
            connectBybitAccount(savedBybit, silent = true)
            observeUserSubscriptionStreams()
            startMarketPollingLoop()
        }
    }

    private fun observeUserSubscriptionStreams() {
        viewModelScope.launch {
            subscriptionRepo.observeUserProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w("TradingVM", "Profile stream error", firestoreError ?: error)
                }
                .collect { profile ->
                    _uiState.update { it.copy(userProfile = profile) }
                }
        }

        viewModelScope.launch {
            subscriptionRepo.observeUserSlips(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w("TradingVM", "Slips stream error", firestoreError ?: error)
                }
                .collect { slips ->
                    _uiState.update { it.copy(userSlips = slips) }
                }
        }
    }

    fun startAdminSlipsObserver() {
        adminSlipsJob?.cancel()
        adminUsersJob?.cancel()
        _uiState.update { it.copy(adminLoggedIn = true, showAdminDashboard = true, adminSlipsError = null) }

        adminSlipsJob = viewModelScope.launch {
            subscriptionRepo.observeAllSlipsForAdmin()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    _uiState.update {
                        it.copy(
                            adminSlipsError = root.localizedMessage
                                ?: "Admin cloud permissions require signing in with Admin Google account (${it.currentUserEmail})."
                        )
                    }
                }
                .collect { slips ->
                    _uiState.update { it.copy(adminSlips = slips, adminSlipsError = null) }
                }
        }

        adminUsersJob = viewModelScope.launch {
            subscriptionRepo.observeAllUsersForAdmin()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w("TradingVM", "Admin users stream error", firestoreError ?: error)
                }
                .collect { users ->
                    _uiState.update { it.copy(adminUsers = users) }
                }
        }
    }

    fun openAdminDashboard() {
        if (_uiState.value.adminLoggedIn) {
            _uiState.update { it.copy(showAdminDashboard = true) }
        }
    }

    fun closeAdminDashboard() {
        _uiState.update { it.copy(showAdminDashboard = false) }
    }

    fun logoutAdminPanel() {
        adminSlipsJob?.cancel()
        adminUsersJob?.cancel()
        adminSlipsJob = null
        adminUsersJob = null
        _uiState.update {
            it.copy(
                adminLoggedIn = false,
                showAdminDashboard = false,
                adminSlips = emptyList(),
                adminUsers = emptyList(),
                adminSlipsError = null
            )
        }
    }

    fun reviewSlipAsAdmin(slip: SlipRequestRecord, approve: Boolean) {
        viewModelScope.launch {
            val reviewer = _uiState.value.currentUserEmail.ifBlank { "Admin" }
            val res = subscriptionRepo.reviewSlipRequest(slip, approve, reviewer)
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        statusBannerMessage = if (approve) {
                            "Accepted! ${slip.requestedPackageEnum.title} access enabled for ${slip.userEmail}"
                        } else {
                            "Rejected payment slip from ${slip.userEmail}"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusBannerMessage = err.localizedMessage ?: "Admin approval update failed.")
                }
            }
        }
    }

    fun adminUpdateUserPackage(user: UserProfile, pkg: SubscriptionPackage) {
        viewModelScope.launch {
            val uid = user.userId.ifBlank { user.id }
            val res = subscriptionRepo.updateUserPackageAsAdmin(uid, pkg)
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        statusBannerMessage = "Updated ${user.email} to ${pkg.title}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusBannerMessage = err.localizedMessage ?: "Failed to update user access.")
                }
            }
        }
    }

    fun submitSubscriptionSlip(
        requestedPackage: SubscriptionPackage,
        slipBase64: String,
        bankReference: String,
        onSubmittedSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingSlip = true) }
            val result = subscriptionRepo.submitSlipRequest(
                requestedPackage = requestedPackage,
                slipBase64 = slipBase64,
                bankReference = bankReference
            )
            _uiState.update { it.copy(isSubmittingSlip = false) }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        showSubscriptionSheet = false,
                        statusBannerMessage = "Slip uploaded for Admin approval & ready to send on WhatsApp!"
                    )
                }
                onSubmittedSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusBannerMessage = err.localizedMessage ?: "Failed to upload payment slip.")
                }
            }
        }
    }

    fun openSubscriptionSheet(suggested: SubscriptionPackage? = null) {
        val targetPkg = suggested ?: if (_uiState.value.selectedMarket == TradingMarket.BTC_USD) {
            SubscriptionPackage.LITE_BTC
        } else {
            SubscriptionPackage.PREMIUM_ALL
        }
        _uiState.update {
            it.copy(showSubscriptionSheet = true, suggestedPackage = targetPkg)
        }
    }

    fun closeSubscriptionSheet() {
        _uiState.update { it.copy(showSubscriptionSheet = false) }
    }

    private fun startMarketPollingLoop() {
        viewModelScope.launch {
            while (isActive) {
                refreshMarketOnce()
                delay(5_000L)
            }
        }
    }

    fun refreshMarketNow() {
        viewModelScope.launch {
            refreshMarketOnce()
        }
    }

    private suspend fun refreshMarketOnce() {
        marketFetchMutex.withLock {
            val snapshot = _uiState.value
            val tf = snapshot.selectedTimeframe
            val market = snapshot.selectedMarket
            val result = marketService.fetchMarket(
                market = market,
                timeframe = tf,
                xmConfig = snapshot.xmConfig,
                bybitConfig = snapshot.bybitConfig
            )

            // Discard if user switched market or timeframe while network call was in flight
            if (_uiState.value.selectedMarket != market || _uiState.value.selectedTimeframe != tf) {
                return@withLock
            }

            result.onSuccess { fetch ->
                val latestState = _uiState.value
                val symbolName = when (market) {
                    TradingMarket.XAU_USD -> latestState.xmConfig.xmGoldSymbol.symbol
                    TradingMarket.BTC_USD -> latestState.bybitConfig.symbol.ifBlank { "BTCUSDT" }
                }
                val series = XauTechnicalAnalyzer.computeIndicators(fetch.candles)
                val signal = XauTechnicalAnalyzer.analyzeXauUsdSetup(
                    candles = fetch.candles,
                    series = series,
                    timeframe = tf,
                    capitalUsd = latestState.effectiveBalanceUsd,
                    directionFilter = latestState.botConfig.directionMode,
                    symbolName = symbolName,
                    market = market,
                    orderflow = fetch.orderflow
                )

                val spread = signal.indicators.spreadEstimate
                val bid = fetch.bidPrice ?: (fetch.spotPrice - (spread / 2.0))
                val ask = fetch.askPrice ?: (fetch.spotPrice + (spread / 2.0))

                val updatedSignals = (listOf(signal) + latestState.signalHistory)
                    .distinctBy { it.id }
                    .take(15)

                _uiState.update { state ->
                    state.copy(
                        marketState = MarketFeedState.Ready(
                            market = market,
                            spotPrice = fetch.spotPrice,
                            priceChange24hPct = fetch.change24hPct,
                            bid = bid,
                            ask = ask,
                            candles = fetch.candles,
                            series = series,
                            currentSignal = signal,
                            orderflow = fetch.orderflow,
                            feedSource = fetch.sourceLabel,
                            lastUpdatedMs = System.currentTimeMillis()
                        ),
                        signalHistory = updatedSignals
                    )
                }

                evaluateOpenTrades(market, bid, ask)
                evaluateAutoBot(signal, bid, ask)
            }.onFailure { err ->
                if (_uiState.value.marketState !is MarketFeedState.Ready) {
                    _uiState.update {
                        it.copy(
                            marketState = MarketFeedState.Error(
                                err.message ?: "Unable to fetch live ${market.pairLabel} market data."
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun evaluateOpenTrades(market: TradingMarket, bid: Double, ask: Double) {
        val state = _uiState.value
        val now = System.currentTimeMillis()
        val maxHoldMs = state.botConfig.maxHoldMinutes * 60_000L
        var changed = false
        val newLogs = mutableListOf<String>()

        val updatedTrades = state.trades.map { trade ->
            if (trade.status != TradeStatus.OPEN || trade.market != market) return@map trade

            val currentExitPrice = if (trade.direction == TradeDirection.BUY) bid else ask
            val priceDiff = if (trade.direction == TradeDirection.BUY) {
                currentExitPrice - trade.entryPrice
            } else {
                trade.entryPrice - currentExitPrice
            }
            val multiplier = trade.market.contractMultiplier
            val livePnl = priceDiff * trade.lotSize * multiplier

            val beDelta = 0.25 / (trade.lotSize * multiplier).coerceAtLeast(0.001)
            val trailDelta = 1.00 / (trade.lotSize * multiplier).coerceAtLeast(0.001)

            var activeSl = trade.stopLoss
            if (livePnl >= 2.00) {
                val trailSl = if (trade.direction == TradeDirection.BUY) {
                    maxOf(trade.stopLoss, trade.entryPrice + trailDelta)
                } else {
                    minOf(trade.stopLoss, trade.entryPrice - trailDelta)
                }
                if (trailSl != activeSl) {
                    activeSl = trailSl
                    newLogs += "Profit Trail Shield locked +\$1.00 on ${trade.symbol}"
                }
            } else if (livePnl >= 1.10) {
                val beSl = if (trade.direction == TradeDirection.BUY) {
                    maxOf(trade.stopLoss, trade.entryPrice + beDelta)
                } else {
                    minOf(trade.stopLoss, trade.entryPrice - beDelta)
                }
                if (beSl != activeSl) {
                    activeSl = beSl
                    newLogs += "Breakeven Shield activated (+\$0.25 locked) on ${trade.symbol}"
                }
            }

            val hitTp = if (trade.direction == TradeDirection.BUY) {
                currentExitPrice >= trade.takeProfit
            } else {
                currentExitPrice <= trade.takeProfit
            }
            val hitSl = if (trade.direction == TradeDirection.BUY) {
                currentExitPrice <= activeSl
            } else {
                currentExitPrice >= activeSl
            }
            val hitMaxHold = (now - trade.openedAtMs) >= maxHoldMs

            when {
                hitTp -> {
                    changed = true
                    val closedPnl = abs(trade.takeProfit - trade.entryPrice) * trade.lotSize * multiplier
                    newLogs += "TP hit on ${trade.direction.label} ${trade.symbol}: +$${fmt2(closedPnl)}"
                    trade.copy(
                        exitPrice = trade.takeProfit,
                        stopLoss = activeSl,
                        pnlUsd = closedPnl,
                        status = TradeStatus.CLOSED_TP,
                        closedAtMs = now
                    )
                }
                hitSl -> {
                    changed = true
                    val closedPnl = if (trade.direction == TradeDirection.BUY) {
                        (activeSl - trade.entryPrice) * trade.lotSize * multiplier
                    } else {
                        (trade.entryPrice - activeSl) * trade.lotSize * multiplier
                    }
                    val statusOut = if (closedPnl >= 0) TradeStatus.CLOSED_TP else TradeStatus.CLOSED_SL
                    newLogs += "${if (closedPnl >= 0) "Shield Exit" else "SL hit"} on ${trade.direction.label} ${trade.symbol}: ${String.format("%+.2f$", closedPnl)}"
                    trade.copy(
                        exitPrice = activeSl,
                        stopLoss = activeSl,
                        pnlUsd = closedPnl,
                        status = statusOut,
                        closedAtMs = now
                    )
                }
                hitMaxHold -> {
                    changed = true
                    newLogs += "Scalp max-hold exit (${state.botConfig.maxHoldMinutes}m) at ${fmt2(livePnl)}"
                    trade.copy(
                        exitPrice = currentExitPrice,
                        stopLoss = activeSl,
                        pnlUsd = livePnl,
                        status = TradeStatus.CLOSED_TIME,
                        closedAtMs = now
                    )
                }
                else -> {
                    changed = true
                    trade.copy(stopLoss = activeSl, pnlUsd = livePnl)
                }
            }
        }

        if (changed) {
            _uiState.update { current ->
                current.copy(
                    trades = updatedTrades,
                    botActivityLog = (newLogs + current.botActivityLog).take(20)
                )
            }
            prefsRepo.saveTradeHistory(updatedTrades)
        }
    }

    private suspend fun evaluateAutoBot(signal: TradeSignal, bid: Double, ask: Double) {
        val state = _uiState.value
        val bot = state.botConfig
        if (!bot.enabled) {
            resetConfirmation()
            return
        }

        // Strict package entitlement guard at execution time too
        if (!state.approvedPackage.allowsBotOn(signal.market)) {
            appendLog("Bot paused: ${state.approvedPackage.title} does not include ${signal.market.pairLabel}.")
            forceStopBot()
            return
        }

        val brokerConn = when (signal.market) {
            TradingMarket.XAU_USD -> state.xmConnectionState
            TradingMarket.BTC_USD -> state.bybitConnectionState
        }
        if (brokerConn !is ConnectionState.Connected) return

        if (state.effectiveBalanceUsd < 15.0) {
            appendLog("Bot paused: Balance below \$15.00 safety minimum.")
            forceStopBot()
            return
        }

        if (!bot.unlimitedDailyTarget && state.todayRealizedPnl >= bot.dailyProfitTargetUsd) {
            appendLog("Custom daily target +$${fmt2(bot.dailyProfitTargetUsd)} reached! Bot auto-paused.")
            forceStopBot()
            return
        }

        if (state.todayRealizedPnl <= -bot.maxDailyLossUsd) {
            appendLog("Daily loss guard -$${fmt2(bot.maxDailyLossUsd)} reached. Bot paused for account safety.")
            forceStopBot()
            return
        }

        if (state.openTrades.any { it.market == signal.market }) {
            resetConfirmation()
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastAutoTradeTimestampMs < 60_000L) return

        if (!signal.isActionable || signal.confidencePercent < bot.minConfidence) {
            resetConfirmation()
            return
        }

        val immediateHighConfluence = signal.consensusCount >= (signal.consensusTotal - 1).coerceAtLeast(6)
        if (!immediateHighConfluence) {
            if (pendingConfirmDirection == signal.direction) {
                pendingConfirmCount += 1
            } else {
                pendingConfirmDirection = signal.direction
                pendingConfirmCount = 1
                _uiState.update {
                    it.copy(confirmProgressCount = 1, confirmDirection = signal.direction)
                }
                appendLog("Confirming ${signal.direction.label} ${signal.symbol} (1/2) at ${signal.confidencePercent}% confidence…")
                return
            }

            if (pendingConfirmCount < 2) return
        } else {
            appendLog("Strong ${signal.consensusCount}/${signal.consensusTotal} 0-Conflict alignment on ${signal.symbol} — immediate entry!")
        }

        resetConfirmation()
        lastAutoTradeTimestampMs = now
        val fillPrice = if (signal.direction == TradeDirection.BUY) ask else bid
        val size = if (signal.market == TradingMarket.BTC_USD) bot.btcQty else bot.lotSize
        executeOrder(
            signal = signal,
            fillPrice = fillPrice,
            size = size,
            source = TradeSource.AUTO_BOT
        )
    }

    private fun resetConfirmation() {
        pendingConfirmDirection = null
        pendingConfirmCount = 0
        if (_uiState.value.confirmProgressCount != 0 || _uiState.value.confirmDirection != null) {
            _uiState.update { it.copy(confirmProgressCount = 0, confirmDirection = null) }
        }
    }

    private suspend fun forceStopBot() {
        val updated = _uiState.value.botConfig.copy(enabled = false)
        resetConfirmation()
        _uiState.update { it.copy(botConfig = updated) }
        prefsRepo.saveBotConfig(updated)
    }

    fun executeManualSignal(signal: TradeSignal) {
        viewModelScope.launch {
            val state = _uiState.value
            val market = state.marketState as? MarketFeedState.Ready
            val fillPrice = if (market != null && market.market == signal.market) {
                if (signal.direction == TradeDirection.BUY) market.ask else market.bid
            } else {
                signal.entryPrice
            }
            executeOrder(
                signal = signal,
                fillPrice = fillPrice,
                size = signal.recommendedLot,
                source = TradeSource.MANUAL_SIGNAL
            )
        }
    }

    private suspend fun executeOrder(
        signal: TradeSignal,
        fillPrice: Double,
        size: Double,
        source: TradeSource
    ) {
        val state = _uiState.value
        val slDelta = abs(signal.entryPrice - signal.stopLoss)
        val tpDelta = abs(signal.takeProfit1 - signal.entryPrice)
        val adjustedSl = if (signal.direction == TradeDirection.BUY) fillPrice - slDelta else fillPrice + slDelta
        val adjustedTp = if (signal.direction == TradeDirection.BUY) fillPrice + tpDelta else fillPrice - tpDelta

        val result = when (signal.market) {
            TradingMarket.XAU_USD -> {
                if (state.xmConnectionState !is ConnectionState.Connected) {
                    _uiState.update {
                        it.copy(statusBannerMessage = "Connect your XM MT5 account first in the Brokers tab.")
                    }
                    return
                }
                mt5Bridge.placeXauOrder(
                    config = state.xmConfig,
                    direction = signal.direction,
                    lotSize = size,
                    entryPrice = fillPrice,
                    stopLoss = adjustedSl,
                    takeProfit = adjustedTp,
                    comment = "GP_${signal.timeframe.label}_${source.name.take(4)}"
                )
            }
            TradingMarket.BTC_USD -> {
                if (state.bybitConnectionState !is ConnectionState.Connected) {
                    _uiState.update {
                        it.copy(statusBannerMessage = "Connect your Bybit account first in the Brokers tab.")
                    }
                    return
                }
                bybitBridge.placeBtcOrder(
                    config = state.bybitConfig,
                    direction = signal.direction,
                    qtyBtc = size,
                    entryPrice = fillPrice,
                    stopLoss = adjustedSl,
                    takeProfit = adjustedTp
                )
            }
        }

        val broker = if (signal.market == TradingMarket.BTC_USD) BrokerType.BYBIT else BrokerType.XM_MT5
        val symbol = if (signal.market == TradingMarket.BTC_USD) {
            state.bybitConfig.symbol.ifBlank { "BTCUSDT" }
        } else {
            state.xmConfig.xmGoldSymbol.symbol
        }

        result.onSuccess { order ->
            val newTrade = TradeRecord(
                id = "TRD-${System.currentTimeMillis()}",
                symbol = symbol,
                market = signal.market,
                broker = broker,
                timeframe = signal.timeframe,
                direction = signal.direction,
                lotSize = size,
                entryPrice = fillPrice,
                stopLoss = adjustedSl,
                takeProfit = adjustedTp,
                status = TradeStatus.OPEN,
                source = source,
                openedAtMs = System.currentTimeMillis(),
                reasonSummary = signal.reasons.firstOrNull()?.title ?: signal.summaryHeadline,
                brokerTicket = order.ticketId
            )
            val updated = listOf(newTrade) + _uiState.value.trades
            _uiState.update {
                it.copy(
                    trades = updated,
                    statusBannerMessage = order.message,
                    botActivityLog = (listOf("${source.label}: ${signal.direction.label} $size $symbol @ ${fmt2(fillPrice)}") + it.botActivityLog).take(20)
                )
            }
            prefsRepo.saveTradeHistory(updated)
        }.onFailure { err ->
            _uiState.update {
                it.copy(statusBannerMessage = err.message ?: "Order execution failed.")
            }
            appendLog("Order error: ${err.message}")
        }
    }

    fun closeTradeManually(tradeId: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val market = state.marketState as? MarketFeedState.Ready
            val now = System.currentTimeMillis()
            val updated = state.trades.map { t ->
                if (t.id == tradeId && t.status == TradeStatus.OPEN) {
                    val exitPrice = if (market != null && market.market == t.market) {
                        if (t.direction == TradeDirection.BUY) market.bid else market.ask
                    } else {
                        t.entryPrice
                    }
                    val diff = if (t.direction == TradeDirection.BUY) exitPrice - t.entryPrice else t.entryPrice - exitPrice
                    val pnl = diff * t.lotSize * t.market.contractMultiplier
                    t.copy(
                        exitPrice = exitPrice,
                        pnlUsd = pnl,
                        status = TradeStatus.CLOSED_MANUAL,
                        closedAtMs = now
                    )
                } else {
                    t
                }
            }
            _uiState.update { it.copy(trades = updated, statusBannerMessage = "Position closed.") }
            prefsRepo.saveTradeHistory(updated)
        }
    }

    fun selectMarket(market: TradingMarket) {
        viewModelScope.launch {
            val state = _uiState.value
            val shouldDisableBot = state.botConfig.enabled && !state.approvedPackage.allowsBotOn(market)
            val newBot = state.botConfig.copy(
                activeMarket = market,
                enabled = if (shouldDisableBot) false else state.botConfig.enabled
            )
            resetConfirmation()
            _uiState.update {
                it.copy(
                    selectedMarket = market,
                    botConfig = newBot,
                    marketState = MarketFeedState.Loading,
                    statusBannerMessage = if (shouldDisableBot) {
                        "Auto Bot paused on switch: ${market.pairLabel} requires Premium ($30/mo)."
                    } else null
                )
            }
            prefsRepo.saveBotConfig(newBot)
            refreshMarketOnce()
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        viewModelScope.launch {
            val newBot = _uiState.value.botConfig.copy(timeframe = timeframe)
            _uiState.update {
                it.copy(
                    selectedTimeframe = timeframe,
                    botConfig = newBot,
                    marketState = MarketFeedState.Loading
                )
            }
            prefsRepo.saveBotConfig(newBot)
            refreshMarketOnce()
        }
    }

    fun setChartDisplayMode(mode: ChartDisplayMode) {
        _uiState.update { it.copy(chartDisplayMode = mode) }
    }

    fun toggleAutoBot(enabled: Boolean) {
        viewModelScope.launch {
            val state = _uiState.value
            if (enabled) {
                val pkg = state.approvedPackage
                if (!pkg.allowsBotOn(state.selectedMarket)) {
                    val suggested = if (state.selectedMarket == TradingMarket.BTC_USD) {
                        SubscriptionPackage.LITE_BTC
                    } else {
                        SubscriptionPackage.PREMIUM_ALL
                    }
                    _uiState.update {
                        it.copy(
                            showSubscriptionSheet = true,
                            suggestedPackage = suggested,
                            statusBannerMessage = if (pkg == SubscriptionPackage.LITE_BTC) {
                                "Lite Package covers BTC/USD only. Upgrade to Premium ($30) for XAU/USD."
                            } else {
                                "Select Lite ($10 BTC) or Premium ($30 BTC + XAU/USD) to run Auto Bot."
                            }
                        )
                    }
                    return@launch
                }

                if (state.activeConnectionState !is ConnectionState.Connected) {
                    _uiState.update {
                        it.copy(statusBannerMessage = "Connect your ${state.selectedMarket.brokerLabel} account in the Brokers tab first.")
                    }
                    return@launch
                }

                if (state.effectiveBalanceUsd < 15.0) {
                    _uiState.update {
                        it.copy(statusBannerMessage = "Minimum \$15.00 capital required to activate Auto Bot.")
                    }
                    return@launch
                }
            } else {
                resetConfirmation()
            }

            val updated = state.botConfig.copy(enabled = enabled)
            _uiState.update {
                it.copy(
                    botConfig = updated,
                    botActivityLog = (listOf(
                        if (enabled) "Auto Bot STARTED on ${state.selectedMarket.pairLabel} (${updated.timeframe.label})"
                        else "Auto Bot STOPPED by user"
                    ) + it.botActivityLog).take(20)
                )
            }
            prefsRepo.saveBotConfig(updated)
        }
    }

    fun updateBotDirectionMode(mode: BotDirectionMode) {
        viewModelScope.launch {
            val updated = _uiState.value.botConfig.copy(directionMode = mode)
            _uiState.update { it.copy(botConfig = updated) }
            prefsRepo.saveBotConfig(updated)
            refreshMarketOnce()
        }
    }

    fun updateBotTargets(
        unlimitedDaily: Boolean,
        dailyProfitTarget: Double,
        maxDailyLoss: Double,
        lotSize: Double,
        btcQty: Double,
        minConfidence: Int
    ) {
        viewModelScope.launch {
            val updated = _uiState.value.botConfig.copy(
                unlimitedDailyTarget = unlimitedDaily,
                dailyProfitTargetUsd = dailyProfitTarget.coerceIn(5.0, 200.0),
                maxDailyLossUsd = maxDailyLoss.coerceIn(1.0, 50.0),
                lotSize = lotSize.coerceIn(0.01, 0.20),
                btcQty = btcQty.coerceIn(0.001, 0.050),
                minConfidence = minConfidence.coerceIn(70, 100)
            )
            _uiState.update { it.copy(botConfig = updated, statusBannerMessage = "Bot entry & risk settings saved.") }
            prefsRepo.saveBotConfig(updated)
        }
    }

    fun connectXmAccount(config: XmAccountConfig, silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    xmConfig = config,
                    xmConnectionState = ConnectionState.Connecting
                )
            }
            prefsRepo.saveXmConfig(config)
            val result = mt5Bridge.connectAccount(config)
            _uiState.update { state ->
                val banner = if (silent) {
                    state.statusBannerMessage
                } else {
                    when (result) {
                        is ConnectionState.Connected -> "XM MT5 connected: ${result.serverName}"
                        is ConnectionState.Error -> result.message
                        else -> null
                    }
                }
                state.copy(
                    xmConnectionState = result,
                    statusBannerMessage = banner
                )
            }
            if (!silent && result is ConnectionState.Connected && !_uiState.value.botConfig.enabled) {
                selectMarket(TradingMarket.XAU_USD)
            }
        }
    }

    fun connectBybitAccount(config: BybitAccountConfig, silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    bybitConfig = config,
                    bybitConnectionState = ConnectionState.Connecting
                )
            }
            prefsRepo.saveBybitConfig(config)
            val result = bybitBridge.connectAccount(config)
            _uiState.update { state ->
                val banner = if (silent) {
                    state.statusBannerMessage
                } else {
                    when (result) {
                        is ConnectionState.Connected -> "Bybit connected: ${result.serverName}"
                        is ConnectionState.Error -> result.message
                        else -> null
                    }
                }
                state.copy(
                    bybitConnectionState = result,
                    statusBannerMessage = banner
                )
            }
            if (!silent && result is ConnectionState.Connected && !_uiState.value.botConfig.enabled) {
                selectMarket(TradingMarket.BTC_USD)
            }
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            _uiState.update { it.copy(themePreference = theme) }
            prefsRepo.saveThemePreference(theme)
        }
    }

    fun clearTradeHistory() {
        viewModelScope.launch {
            val onlyOpen = _uiState.value.trades.filter { it.status == TradeStatus.OPEN }
            _uiState.update { it.copy(trades = onlyOpen, statusBannerMessage = "Closed trade history cleared.") }
            prefsRepo.saveTradeHistory(onlyOpen)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun appendLog(msg: String) {
        _uiState.update {
            it.copy(botActivityLog = (listOf(msg) + it.botActivityLog).take(20))
        }
    }

    private fun fmt2(v: Double): String = String.format("%.2f", v)

    class Factory(
        private val currentUserId: String,
        private val prefsRepo: AppPreferencesRepository,
        private val subscriptionRepo: SubscriptionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TradingViewModel(
                currentUserId = currentUserId,
                prefsRepo = prefsRepo,
                subscriptionRepo = subscriptionRepo
            ) as T
        }
    }
}
