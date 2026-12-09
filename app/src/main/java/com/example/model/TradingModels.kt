package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.squareup.moshi.JsonClass

enum class Timeframe(
    val label: String,
    val tvInterval: String,
    val binanceInterval: String,
    val bybitInterval: String,
    val minutes: Int
) {
    M1("1m", "1", "1m", "1", 1),
    M5("5m", "5", "5m", "5", 5)
}

enum class TradingMarket(
    val pairLabel: String,
    val displayTitle: String,
    val brokerLabel: String,
    val contractMultiplier: Double
) {
    XAU_USD("XAU/USD", "Gold Spot", "XM MT5", 100.0),
    BTC_USD("BTC/USD", "Bitcoin USDT", "Bybit", 1.0)
}

enum class BrokerType(val label: String) {
    XM_MT5("XM MT5"),
    BYBIT("Bybit")
}

enum class TradeDirection(val label: String) {
    BUY("BUY"),
    SELL("SELL")
}

enum class BotDirectionMode(val title: String, val subtitle: String) {
    SCALP_BOTH("M1–M5 Quick Scalps (Buy & Sell)", "Short-duration scalps only • Auto exit ≤ 12m"),
    SHORT_SELL_ONLY("Sell Scalps Only (Short)", "Only short/sell positions • No long entries"),
    BUY_ONLY("Buy Scalps Only", "Only quick buy scalps • No long-hold swing")
}

enum class XmConnectionMode(val title: String, val badge: String) {
    DEMO_SANDBOX("XM Demo Sandbox (Live Feed)", "Practice"),
    META_API("MetaApi Cloud (XM MT5)", "Live API"),
    CUSTOM_BRIDGE("Custom MT5 EA Bridge", "Webhook")
}

enum class XmAccountType(val label: String) {
    DEMO("Demo"),
    REAL("Real")
}

enum class XmGoldSymbol(val symbol: String, val accountTier: String) {
    GOLD("GOLD", "XM Standard"),
    GOLD_HASH("GOLD#", "XM Ultra Low"),
    GOLD_MICRO("GOLDmicro", "XM Micro"),
    XAUUSD("XAUUSD", "Generic MT5")
}

enum class BybitEnvironment(val title: String, val badge: String, val baseUrl: String) {
    DEMO_SANDBOX("Bybit Demo Sandbox (Live BTC)", "Practice", "https://api.bybit.com"),
    DEMO_API("Bybit Demo Trading API Key", "Demo API", "https://api-demo.bybit.com"),
    TESTNET("Bybit Testnet API", "Testnet", "https://api-testnet.bybit.com"),
    MAINNET("Bybit Unified Live API", "Live API", "https://api.bybit.com")
}

enum class SubscriptionPackage(
    val title: String,
    val priceUsd: Int,
    val summary: String,
    val billingLabel: String
) {
    FREE("Free Signals", 0, "Free live XAU/USD & BTC/USD signals", "Free"),
    LITE_BTC("Lite Package", 10, "BTC/USD Auto Bot + Free Signals", "$10 / month"),
    PREMIUM_ALL("Premium Package", 30, "BTC/USD + XAU/USD Auto Bots + Free Signals", "$30 / month");

    fun allowsBotOn(market: TradingMarket): Boolean = when (this) {
        FREE -> false
        LITE_BTC -> market == TradingMarket.BTC_USD
        PREMIUM_ALL -> true
    }

    companion object {
        fun fromRaw(raw: String?): SubscriptionPackage =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class SubscriptionStatus(val label: String) {
    NONE("Free Plan"),
    PENDING("Slip Pending Review"),
    APPROVED("Active Subscription"),
    REJECTED("Slip Declined");

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class SlipReviewStatus(val label: String) {
    PENDING("PENDING"),
    APPROVED("APPROVED"),
    REJECTED("REJECTED");

    companion object {
        fun fromRaw(raw: String?): SlipReviewStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val approvedPackage: String = SubscriptionPackage.FREE.name,
    val subscriptionStatus: String = SubscriptionStatus.NONE.name,
    @ServerTimestamp val approvedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val packageTier: SubscriptionPackage
        get() = SubscriptionPackage.fromRaw(approvedPackage)

    val statusEnum: SubscriptionStatus
        get() = SubscriptionStatus.fromRaw(subscriptionStatus)
}

@Keep
@IgnoreExtraProperties
data class SlipRequestRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val requestedPackage: String = SubscriptionPackage.LITE_BTC.name,
    val amountUsd: Long = 10L,
    val slipBase64: String = "",
    val bankReference: String = "",
    val status: String = SlipReviewStatus.PENDING.name,
    val reviewedBy: String = "",
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val requestedPackageEnum: SubscriptionPackage
        get() = SubscriptionPackage.fromRaw(requestedPackage)

    val statusEnum: SlipReviewStatus
        get() = SlipReviewStatus.fromRaw(status)
}

@JsonClass(generateAdapter = true)
data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

enum class VoteBias(val label: String) {
    BUY("BUY"),
    SELL("SELL"),
    WAIT("WAIT")
}

data class OrderflowSnapshot(
    val bidAskImbalancePct: Double,
    val takerBuyDeltaPct: Double,
    val summary: String,
    val sourceName: String,
    val bias: VoteBias
)

data class IndicatorVote(
    val name: String,
    val reading: String,
    val vote: VoteBias
)

data class IndicatorSeries(
    val ema9: List<Double>,
    val ema21: List<Double>,
    val ema50: List<Double>,
    val rsi14: List<Double>,
    val macdLine: List<Double>,
    val macdSignal: List<Double>,
    val macdHist: List<Double>,
    val bbUpper: List<Double>,
    val bbMiddle: List<Double>,
    val bbLower: List<Double>,
    val atr14: List<Double>,
    val supertrend: List<Double>,
    val supertrendBullish: List<Boolean>,
    val adx14: List<Double>,
    val stochK: List<Double>,
    val stochD: List<Double>
)

data class IndicatorSnapshot(
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val bbUpper: Double,
    val bbMiddle: Double,
    val bbLower: Double,
    val atr14: Double,
    val supertrendValue: Double,
    val supertrendBullish: Boolean,
    val adx14: Double,
    val plusDi: Double,
    val minusDi: Double,
    val stochK: Double,
    val stochD: Double,
    val spreadEstimate: Double,
    val trendBias: String,
    val candlePattern: String
)

data class AnalysisReason(
    val title: String,
    val detail: String,
    val bullishImpact: Boolean? // true = bullish, false = bearish, null = neutral/risk filter
)

data class TradeSignal(
    val id: String,
    val symbol: String = "GOLD",
    val market: TradingMarket = TradingMarket.XAU_USD,
    val timeframe: Timeframe,
    val direction: TradeDirection,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val confidencePercent: Int,
    val consensusCount: Int,
    val consensusTotal: Int,
    val indicatorVotes: List<IndicatorVote>,
    val recommendedLot: Double,
    val riskReward: Double,
    val estimatedProfitUsd: Double,
    val estimatedRiskUsd: Double,
    val timestampMs: Long,
    val triggerCandleIndex: Int,
    val summaryHeadline: String,
    val indicators: IndicatorSnapshot,
    val reasons: List<AnalysisReason>,
    val isActionable: Boolean
)

@JsonClass(generateAdapter = true)
data class XmAccountConfig(
    val accountType: XmAccountType = XmAccountType.DEMO,
    val server: String = "XMGlobal-MT5 3",
    val xmGoldSymbol: XmGoldSymbol = XmGoldSymbol.GOLD,
    val mt5Login: String = "",
    val mt5Password: String = "",
    val capitalUsd: Double = 20.0,
    val connectionMode: XmConnectionMode = XmConnectionMode.DEMO_SANDBOX,
    val metaApiAccountId: String = "",
    val metaApiToken: String = "",
    val metaApiRegion: String = "london",
    val customBridgeUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class BybitAccountConfig(
    val environment: BybitEnvironment = BybitEnvironment.DEMO_SANDBOX,
    val apiKey: String = "",
    val apiSecret: String = "",
    val symbol: String = "BTCUSDT",
    val capitalUsd: Double = 20.0,
    val leverage: Int = 20
)

@JsonClass(generateAdapter = true)
data class BotConfig(
    val enabled: Boolean = false,
    val activeMarket: TradingMarket = TradingMarket.XAU_USD,
    val timeframe: Timeframe = Timeframe.M1,
    val directionMode: BotDirectionMode = BotDirectionMode.SCALP_BOTH,
    val unlimitedDailyTarget: Boolean = true,
    val dailyProfitTargetUsd: Double = 25.0,
    val maxDailyLossUsd: Double = 4.0,
    val lotSize: Double = 0.01,
    val btcQty: Double = 0.001,
    val maxHoldMinutes: Int = 12,
    val minConfidence: Int = 75
)

enum class TradeStatus(val label: String) {
    OPEN("OPEN"),
    CLOSED_TP("TP HIT"),
    CLOSED_SL("SL HIT"),
    CLOSED_TIME("TIME EXIT"),
    CLOSED_MANUAL("CLOSED")
}

enum class TradeSource(val label: String) {
    AUTO_BOT("Auto Bot"),
    MANUAL_SIGNAL("Manual Signal")
}

@JsonClass(generateAdapter = true)
data class TradeRecord(
    val id: String,
    val symbol: String = "GOLD",
    val market: TradingMarket = TradingMarket.XAU_USD,
    val broker: BrokerType = BrokerType.XM_MT5,
    val timeframe: Timeframe,
    val direction: TradeDirection,
    val lotSize: Double,
    val entryPrice: Double,
    val exitPrice: Double? = null,
    val stopLoss: Double,
    val takeProfit: Double,
    val pnlUsd: Double = 0.0,
    val status: TradeStatus = TradeStatus.OPEN,
    val source: TradeSource,
    val openedAtMs: Long,
    val closedAtMs: Long? = null,
    val reasonSummary: String,
    val brokerTicket: String
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(
        val balanceUsd: Double,
        val equityUsd: Double,
        val freeMarginUsd: Double,
        val leverage: String,
        val serverName: String,
        val modeLabel: String
    ) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

sealed interface MarketFeedState {
    data object Loading : MarketFeedState
    data class Ready(
        val market: TradingMarket,
        val spotPrice: Double,
        val priceChange24hPct: Double,
        val bid: Double,
        val ask: Double,
        val candles: List<Candle>,
        val series: IndicatorSeries,
        val currentSignal: TradeSignal,
        val orderflow: OrderflowSnapshot? = null,
        val feedSource: String,
        val lastUpdatedMs: Long
    ) : MarketFeedState
    data class Error(val message: String) : MarketFeedState
}

object BankTransferDetails {
    const val BANK_NAME = "People's Bank"
    const val BRANCH = "Homagama"
    const val ACCOUNT_NUMBER = "049200190085310"
    const val HOLDER_NAME = "DINIDU SEHAN MADAPATHA KANKANAMALAGE"
    const val WHATSAPP_LOCAL = "0787209063"
    const val WHATSAPP_E164 = "94787209063"
    const val OWNER_EMAIL = "dinidusehan25@gmail.com"
}
