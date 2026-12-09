package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BotDirectionMode
import com.example.model.MarketFeedState
import com.example.model.SubscriptionPackage
import com.example.model.SubscriptionStatus
import com.example.model.Timeframe
import com.example.model.TradeDirection
import com.example.model.TradeRecord
import com.example.model.TradeStatus
import com.example.model.TradingMarket
import com.example.model.VoteBias
import com.example.ui.BotEntryStatus
import com.example.ui.ChartDisplayMode
import com.example.ui.TradingUiState
import com.example.ui.components.AnalysisReasonRow
import com.example.ui.components.AppleCard
import com.example.ui.components.AppleSegmentedControl
import com.example.ui.components.CgOrderflowWebChart
import com.example.ui.components.DirectionBadge
import com.example.ui.components.IndicatorConsensusMatrix
import com.example.ui.components.NativeXauChart
import com.example.ui.components.TradingViewWebChart
import com.example.ui.components.XauPriceHeaderBar
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.MonoPriceStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AutoBotScreen(
    uiState: TradingUiState,
    onSelectMarket: (TradingMarket) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectChartMode: (ChartDisplayMode) -> Unit,
    onToggleBot: (Boolean) -> Unit,
    onOpenPlans: () -> Unit,
    onUpdateDirectionMode: (BotDirectionMode) -> Unit,
    onSaveBotTargets: (Boolean, Double, Double, Double, Double, Int) -> Unit,
    onCloseTrade: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRefreshMarket: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    var showRiskTune by remember { mutableStateOf(false) }
    val hasMarketBotAccess = uiState.approvedPackage.allowsBotOn(uiState.selectedMarket)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Market Price Header + XAU/USD / BTC/USD + M1/M5 Selector
        item {
            XauPriceHeaderBar(
                marketState = uiState.marketState,
                connectionState = uiState.connectionState,
                selectedMarket = uiState.selectedMarket,
                onSelectMarket = onSelectMarket,
                selectedTimeframe = uiState.selectedTimeframe,
                onSelectTimeframe = onSelectTimeframe,
                xmGoldSymbol = uiState.xmConfig.xmGoldSymbol.symbol,
                bybitSymbol = uiState.bybitConfig.symbol
            )
        }

        // 2. Account Equity ($15+ / $28) + Live Bot Entry Status Indicator Directly Underneath
        item {
            AccountDailyGoalCard(uiState = uiState)
        }

        // 3. Auto Bot Master Control Card (Gated behind Lite/Premium Subscriptions)
        item {
            AppleCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (uiState.botConfig.enabled) pulseColors.bullishContainer else pulseColors.goldContainer
                        ) {
                            Icon(
                                imageVector = if (uiState.botConfig.enabled) Icons.Rounded.Bolt else Icons.Rounded.AutoGraph,
                                contentDescription = "Auto Bot status",
                                tint = if (uiState.botConfig.enabled) pulseColors.bullish else pulseColors.gold,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(22.dp)
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (uiState.botConfig.enabled) {
                                        "${uiState.selectedMarket.pairLabel} Bot Active"
                                    } else {
                                        "${uiState.selectedMarket.pairLabel} Bot Paused"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            val sizeLabel = if (uiState.selectedMarket == TradingMarket.BTC_USD) {
                                "${uiState.botConfig.btcQty} BTC"
                            } else {
                                "${uiState.botConfig.lotSize} lot"
                            }
                            val targetLabel = if (uiState.botConfig.unlimitedDailyTarget) {
                                "Unlimited Daily"
                            } else {
                                "Cap +$${fmt2(uiState.botConfig.dailyProfitTargetUsd)}/day"
                            }
                            Text(
                                text = "$sizeLabel • Min ${uiState.botConfig.minConfidence}% confirm • $targetLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = uiState.botConfig.enabled,
                        onCheckedChange = onToggleBot,
                        modifier = Modifier.testTag("auto_bot_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = pulseColors.bullish
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Package Entitlement & Upgrade Strip
                val statusObj = uiState.userProfile?.statusEnum ?: SubscriptionStatus.NONE
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenPlans() }
                        .testTag("subscription_status_banner"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (hasMarketBotAccess) pulseColors.bullishContainer.copy(alpha = 0.7f) else pulseColors.goldContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (hasMarketBotAccess) Icons.Rounded.WorkspacePremium else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (hasMarketBotAccess) pulseColors.bullish else pulseColors.gold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    hasMarketBotAccess -> "Active Plan: ${uiState.approvedPackage.title} (${uiState.selectedMarket.pairLabel} Unlocked)"
                                    statusObj == SubscriptionStatus.PENDING -> "Payment Slip Pending Admin Approval • Tap to view"
                                    uiState.approvedPackage == SubscriptionPackage.LITE_BTC -> "Lite unlocks BTC/USD only • Upgrade to Premium ($30) for XAU/USD"
                                    else -> "Bot Locked • Lite ($10 BTC) or Premium ($30 BTC+XAUUSD)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasMarketBotAccess) pulseColors.bullish else pulseColors.gold
                            )
                        }
                        if (!hasMarketBotAccess) {
                            Text(
                                text = "Plans",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = pulseColors.appleBlue
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Short-duration trade direction selector
                Text(
                    text = "Scalp Mode (M1–M5 Only • No Swing Holding)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BotDirectionMode.entries.forEach { mode ->
                        val selected = uiState.botConfig.directionMode == mode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onUpdateDirectionMode(mode) }
                                .testTag("bot_mode_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = if (selected) BorderStroke(1.dp, pulseColors.gold) else null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) pulseColors.gold else MaterialTheme.colorScheme.outline
                                        )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onToggleBot(!uiState.botConfig.enabled) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_bot_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                uiState.botConfig.enabled -> pulseColors.bearish
                                hasMarketBotAccess -> pulseColors.bullish
                                else -> pulseColors.gold
                            },
                            contentColor = if (!uiState.botConfig.enabled && !hasMarketBotAccess) Color.Black else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = when {
                                uiState.botConfig.enabled -> Icons.Rounded.Stop
                                hasMarketBotAccess -> Icons.Rounded.PlayArrow
                                else -> Icons.Rounded.Lock
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                uiState.botConfig.enabled -> "Stop Bot"
                                hasMarketBotAccess -> "Start Auto Bot"
                                else -> "Start Bot (Choose Plan)"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = { showRiskTune = !showRiskTune },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tune_risk_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Risk Guard",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Risk Guard")
                    }
                }

                AnimatedVisibility(visible = showRiskTune) {
                    var unlimitedDaily by remember(uiState.botConfig.unlimitedDailyTarget) {
                        mutableStateOf(uiState.botConfig.unlimitedDailyTarget)
                    }
                    var targetProfit by remember(uiState.botConfig.dailyProfitTargetUsd) {
                        mutableFloatStateOf(uiState.botConfig.dailyProfitTargetUsd.toFloat())
                    }
                    var maxLoss by remember(uiState.botConfig.maxDailyLossUsd) {
                        mutableFloatStateOf(uiState.botConfig.maxDailyLossUsd.toFloat())
                    }
                    var lotSize by remember(uiState.botConfig.lotSize) {
                        mutableFloatStateOf(uiState.botConfig.lotSize.toFloat())
                    }
                    var btcQty by remember(uiState.botConfig.btcQty) {
                        mutableFloatStateOf(uiState.botConfig.btcQty.toFloat())
                    }
                    var minConfidence by remember(uiState.botConfig.minConfidence) {
                        mutableFloatStateOf(uiState.botConfig.minConfidence.toFloat())
                    }

                    Column(modifier = Modifier.padding(top = 14.dp)) {
                        HorizontalDivider(color = pulseColors.cardBorder)
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Unlimited Daily Profit",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Keep trading all confirmed setups without a \$5 daily cap",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = unlimitedDaily,
                                onCheckedChange = { unlimitedDaily = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = pulseColors.bullish)
                            )
                        }

                        if (!unlimitedDaily) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Custom Daily Cap: +$${fmt2(targetProfit.toDouble())}",
                                style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle)
                            )
                            Slider(
                                value = targetProfit,
                                onValueChange = { targetProfit = it },
                                valueRange = 5f..100f,
                                colors = SliderDefaults.colors(thumbColor = pulseColors.bullish, activeTrackColor = pulseColors.bullish)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Indicator Consensus Required: ${minConfidence.roundToInt()}% (0-Conflict Gate)",
                            style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle)
                        )
                        Slider(
                            value = minConfidence,
                            onValueChange = { minConfidence = it },
                            valueRange = 70f..100f,
                            steps = 5,
                            colors = SliderDefaults.colors(thumbColor = pulseColors.appleBlue, activeTrackColor = pulseColors.appleBlue)
                        )

                        Text(
                            text = "Max Daily Loss Guard: -$${fmt2(maxLoss.toDouble())}",
                            style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle)
                        )
                        Slider(
                            value = maxLoss,
                            onValueChange = { maxLoss = it },
                            valueRange = 2f..15f,
                            steps = 12,
                            colors = SliderDefaults.colors(thumbColor = pulseColors.bearish, activeTrackColor = pulseColors.bearish)
                        )

                        if (uiState.selectedMarket == TradingMarket.BTC_USD) {
                            Text(
                                text = "Bybit BTC Qty: ${String.format("%.3f", btcQty)} BTC (${if (btcQty <= 0.0015f) "Safe for \$15–\$25" else "Higher Risk"})",
                                style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle)
                            )
                            Slider(
                                value = btcQty,
                                onValueChange = { btcQty = ((it * 1000).roundToInt() / 1000f).coerceAtLeast(0.001f) },
                                valueRange = 0.001f..0.005f,
                                steps = 3,
                                colors = SliderDefaults.colors(thumbColor = pulseColors.gold, activeTrackColor = pulseColors.gold)
                            )
                        } else {
                            Text(
                                text = "XM Micro-Lot Size: ${String.format("%.2f", lotSize)} lot (${if (lotSize <= 0.015f) "Safe for \$15–\$20" else "Higher Risk"})",
                                style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle)
                            )
                            Slider(
                                value = lotSize,
                                onValueChange = { lotSize = ((it * 100).roundToInt() / 100f).coerceAtLeast(0.01f) },
                                valueRange = 0.01f..0.05f,
                                steps = 3,
                                colors = SliderDefaults.colors(thumbColor = pulseColors.gold, activeTrackColor = pulseColors.gold)
                            )
                        }

                        Button(
                            onClick = {
                                onSaveBotTargets(
                                    unlimitedDaily,
                                    targetProfit.toDouble(),
                                    maxLoss.toDouble(),
                                    lotSize.toDouble(),
                                    btcQty.toDouble(),
                                    minConfidence.roundToInt()
                                )
                                showRiskTune = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_risk_guard_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Save Entry & Risk Rules")
                        }
                    }
                }
            }
        }

        // 4. Chart + Transparent Bot Analysis Reasoning Card
        item {
            AppleCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.selectedMarket.pairLabel} Chart & Bot Reasoning",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onRefreshMarket,
                        modifier = Modifier.testTag("refresh_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh chart"
                        )
                    }
                }

                AppleSegmentedControl(
                    items = ChartDisplayMode.entries,
                    selectedItem = uiState.chartDisplayMode,
                    labelFor = { it.label },
                    onSelect = onSelectChartMode,
                    testTagPrefix = "chart_mode"
                )

                Spacer(modifier = Modifier.height(12.dp))

                when (val market = uiState.marketState) {
                    is MarketFeedState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = pulseColors.gold)
                        }
                    }

                    is MarketFeedState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = market.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = pulseColors.bearish
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onRefreshMarket) {
                                Text("Retry Feed")
                            }
                        }
                    }

                    is MarketFeedState.Ready -> {
                        when (uiState.chartDisplayMode) {
                            ChartDisplayMode.ANALYTICAL -> {
                                NativeXauChart(
                                    candles = market.candles,
                                    series = market.series,
                                    signal = market.currentSignal,
                                    openTrade = uiState.activeMarketOpenTrade
                                )
                            }
                            ChartDisplayMode.TRADING_VIEW -> {
                                TradingViewWebChart(
                                    timeframe = uiState.selectedTimeframe,
                                    market = uiState.selectedMarket
                                )
                            }
                            ChartDisplayMode.CG_ORDERFLOW -> {
                                CgOrderflowWebChart(
                                    timeframe = uiState.selectedTimeframe,
                                    market = uiState.selectedMarket
                                )
                            }
                        }

                        market.orderflow?.let { flow ->
                            Spacer(modifier = Modifier.height(10.dp))
                            val flowBg = when (flow.bias) {
                                VoteBias.BUY -> pulseColors.bullishContainer.copy(alpha = 0.7f)
                                VoteBias.SELL -> pulseColors.bearishContainer.copy(alpha = 0.7f)
                                VoteBias.WAIT -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            }
                            val flowFg = when (flow.bias) {
                                VoteBias.BUY -> pulseColors.bullish
                                VoteBias.SELL -> pulseColors.bearish
                                VoteBias.WAIT -> pulseColors.gold
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = flowBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = flow.sourceName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = flowFg
                                    )
                                    Text(
                                        text = flow.summary,
                                        style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = pulseColors.cardBorder)
                        Spacer(modifier = Modifier.height(12.dp))

                        val sig = market.currentSignal
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DirectionBadge(direction = sig.direction)
                            Text(
                                text = "${sig.confidencePercent}% Confidence",
                                style = MaterialTheme.typography.titleSmall.merge(MonoPriceStyle),
                                color = pulseColors.gold
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = sig.summaryHeadline,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniMetricChip("EMA 9/21", "${fmt2(sig.indicators.ema9)}/${fmt2(sig.indicators.ema21)}", Modifier.weight(1f))
                            MiniMetricChip("ADX / RSI", "${sig.indicators.adx14.roundToInt()} / ${sig.indicators.rsi14.roundToInt()}", Modifier.weight(1f))
                            MiniMetricChip("ATR(14)", "$${fmt2(sig.indicators.atr14)}", Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        IndicatorConsensusMatrix(signal = sig)

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Detailed Indicator Breakdown",
                            style = MaterialTheme.typography.labelLarge,
                            color = pulseColors.gold
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        sig.reasons.forEach { reason ->
                            AnalysisReasonRow(reason = reason)
                        }
                    }
                }
            }
        }

        // 5. Open Positions
        if (uiState.openTrades.isNotEmpty()) {
            item {
                Text(
                    text = "Active Scalping Positions (${uiState.openTrades.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(uiState.openTrades, key = { it.id }) { trade ->
                TradeItemCard(
                    trade = trade,
                    onClose = { onCloseTrade(trade.id) }
                )
            }
        }

        // 6. Recent Closed Trades & Bot Activity Log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bot & Signal Execution Log",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (uiState.closedTrades.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Clear closed trades"
                        )
                    }
                }
            }
        }

        if (uiState.closedTrades.isEmpty()) {
            item {
                AppleCard {
                    Text(
                        text = "No closed trades yet. Run Auto Bot or execute Free Manual Signals on XAU/USD or BTC/USD.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(uiState.closedTrades.take(15), key = { it.id }) { trade ->
                TradeItemCard(trade = trade, onClose = null)
            }
        }

        item {
            AppleCard {
                Text(
                    text = "Live Engine Feed",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                uiState.botActivityLog.take(6).forEach { logLine ->
                    Text(
                        text = "• $logLine",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountDailyGoalCard(uiState: TradingUiState) {
    val pulseColors = LocalGoldPulseColors.current
    val bot = uiState.botConfig
    val target = bot.dailyProfitTargetUsd.coerceAtLeast(1.0)
    val todayPnl = uiState.totalTodayPnl
    val progress = if (bot.unlimitedDailyTarget) 1f else (todayPnl / target).toFloat().coerceIn(0f, 1f)
    val isProfit = todayPnl >= 0

    val (statusBg, statusFg) = when (uiState.botEntryStatus) {
        BotEntryStatus.IN_TRADE -> pulseColors.bullishContainer to pulseColors.bullish
        BotEntryStatus.CONFIRMING -> pulseColors.goldContainer to pulseColors.gold
        BotEntryStatus.SCANNING -> MaterialTheme.colorScheme.surfaceVariant to pulseColors.appleBlue
        BotEntryStatus.PAUSED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) to MaterialTheme.colorScheme.onSurfaceVariant
    }

    AppleCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${uiState.selectedMarket.brokerLabel} Equity (\$15+ Ready)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$${fmt2(uiState.effectiveEquityUsd)}",
                    style = MaterialTheme.typography.headlineMedium.merge(MonoPriceStyle),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Today's P&L",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = String.format("%+.2f USD", todayPnl),
                    style = MaterialTheme.typography.titleLarge.merge(MonoPriceStyle),
                    color = if (isProfit) pulseColors.bullish else pulseColors.bearish
                )
            }
        }

        // Live Bot Entry / Confirmation Status Directly Under Equity ($28)
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bot_entry_status_banner"),
            shape = RoundedCornerShape(12.dp),
            color = statusBg
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusFg)
                )
                Text(
                    text = uiState.botEntryStatusText,
                    style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = statusFg
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (bot.unlimitedDailyTarget) "Daily Profit Limit: Unlimited" else "Daily Cap: +$${fmt2(target)}",
                style = MaterialTheme.typography.labelSmall,
                color = pulseColors.bullish
            )
            Text(
                text = "Auto BE Shield ON  •  Win rate ${uiState.winRatePercent}%",
                style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                color = pulseColors.gold
            )
        }
        if (!bot.unlimitedDailyTarget) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = if (todayPnl >= target) pulseColors.bullish else pulseColors.gold,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
private fun MiniMetricChip(title: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun TradeItemCard(
    trade: TradeRecord,
    onClose: (() -> Unit)?
) {
    val pulseColors = LocalGoldPulseColors.current
    val isBuy = trade.direction == TradeDirection.BUY
    val isWin = trade.pnlUsd >= 0
    val unit = if (trade.market == TradingMarket.BTC_USD) "BTC" else "lot"
    val timeText = remember(trade.openedAtMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(trade.openedAtMs))
    }

    AppleCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBuy) pulseColors.bullishContainer else pulseColors.bearishContainer
                ) {
                    Icon(
                        imageVector = if (isBuy) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                        contentDescription = trade.direction.label,
                        tint = if (isBuy) pulseColors.bullish else pulseColors.bearish,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "${trade.direction.label} ${trade.symbol} • ${trade.lotSize} $unit (${trade.timeframe.label})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${trade.broker.label} • ${trade.source.label} • ${trade.status.label} • $timeText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = String.format("%+.2f$", trade.pnlUsd),
                    style = MaterialTheme.typography.titleMedium.merge(MonoPriceStyle),
                    color = if (isWin) pulseColors.bullish else pulseColors.bearish
                )
                if (onClose != null && trade.status == TradeStatus.OPEN) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_trade_${trade.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close position",
                            tint = pulseColors.bearish
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Entry ${fmt2(trade.entryPrice)}  •  SL ${fmt2(trade.stopLoss)}  •  TP ${fmt2(trade.takeProfit)}  •  ${trade.reasonSummary}",
            style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun fmt2(v: Double): String = String.format("%.2f", v)
