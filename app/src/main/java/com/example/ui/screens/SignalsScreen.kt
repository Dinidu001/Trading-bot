package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MarketFeedState
import com.example.model.Timeframe
import com.example.model.TradeDirection
import com.example.model.TradeSignal
import com.example.model.TradingMarket
import com.example.model.VoteBias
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

@Composable
fun SignalsScreen(
    uiState: TradingUiState,
    onSelectMarket: (TradingMarket) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectChartMode: (ChartDisplayMode) -> Unit,
    onExecuteManualSignal: (TradeSignal) -> Unit,
    onRefreshMarket: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val context = LocalContext.current
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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

        when (val market = uiState.marketState) {
            is MarketFeedState.Loading -> {
                item {
                    AppleCard {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = pulseColors.gold)
                        }
                    }
                }
            }

            is MarketFeedState.Error -> {
                item {
                    AppleCard {
                        Text(
                            text = market.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = pulseColors.bearish
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = onRefreshMarket) {
                            Text("Retry Signal Scan")
                        }
                    }
                }
            }

            is MarketFeedState.Ready -> {
                val signal = market.currentSignal
                val sizeUnit = if (signal.market == TradingMarket.BTC_USD) "BTC" else "lot"

                // Featured Live Free Manual Signal Card
                item {
                    AppleCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = pulseColors.bullishContainer
                            ) {
                                Text(
                                    text = "FREE SIGNALS • ${signal.market.pairLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = pulseColors.bullish,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = pulseColors.goldContainer
                                ) {
                                    Text(
                                        text = "${signal.confidencePercent}% Match",
                                        style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle),
                                        color = pulseColors.gold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onRefreshMarket,
                                    modifier = Modifier.testTag("refresh_signal_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Scan live signal"
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        DirectionBadge(direction = signal.direction)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = signal.summaryHeadline,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SignalPriceBox("Entry", fmt2(signal.entryPrice), pulseColors.gold, Modifier.weight(1f))
                            SignalPriceBox("Stop Loss", fmt2(signal.stopLoss), pulseColors.bearish, Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SignalPriceBox("TP 1 (Scalp)", fmt2(signal.takeProfit1), pulseColors.bullish, Modifier.weight(1f))
                            SignalPriceBox("TP 2 (Stretch)", fmt2(signal.takeProfit2), pulseColors.bullish, Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Size: ${signal.recommendedLot} $sizeUnit (\$15+ Safe)",
                                    style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle)
                                )
                                Text(
                                    text = "Est. +$${fmt2(signal.estimatedProfitUsd)} / -$${fmt2(signal.estimatedRiskUsd)}",
                                    style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle),
                                    color = pulseColors.gold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onExecuteManualSignal(signal) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("execute_manual_signal_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (signal.direction == TradeDirection.BUY) pulseColors.bullish else pulseColors.bearish,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (signal.isActionable) "Execute Confirmed (${signal.consensusCount}/${signal.consensusTotal})"
                                    else "Execute (${signal.consensusCount}/${signal.consensusTotal} Aligned)"
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    copySignalToClipboard(context, signal)
                                    copiedMessage = "Signal copied for ${signal.market.brokerLabel} manual entry"
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("copy_signal_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy signal",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy")
                            }
                        }

                        if (copiedMessage != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = copiedMessage!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = pulseColors.bullish
                            )
                        }
                    }
                }

                item {
                    AppleCard {
                        Text(
                            text = "Chart Analysis & Signal Reasons",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        AppleSegmentedControl(
                            items = ChartDisplayMode.entries,
                            selectedItem = uiState.chartDisplayMode,
                            labelFor = { it.label },
                            onSelect = onSelectChartMode,
                            testTagPrefix = "signal_chart_mode"
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        when (uiState.chartDisplayMode) {
                            ChartDisplayMode.ANALYTICAL -> {
                                NativeXauChart(
                                    candles = market.candles,
                                    series = market.series,
                                    signal = signal,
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

                        IndicatorConsensusMatrix(signal = signal)

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Technical Breakdown (${signal.indicators.trendBias} • ${signal.indicators.candlePattern})",
                            style = MaterialTheme.typography.labelLarge,
                            color = pulseColors.gold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        signal.reasons.forEach { reason ->
                            AnalysisReasonRow(reason = reason)
                        }
                    }
                }
            }
        }

        if (uiState.signalHistory.size > 1) {
            item {
                Text(
                    text = "Recent Free Signal Scans",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(uiState.signalHistory.drop(1).take(8), key = { it.id }) { pastSignal ->
                val timeStr = remember(pastSignal.timestampMs) {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(pastSignal.timestampMs))
                }
                AppleCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pastSignal.direction.label} ${pastSignal.symbol} (${pastSignal.timeframe.label}) • ${pastSignal.confidencePercent}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (pastSignal.direction == TradeDirection.BUY) pulseColors.bullish else pulseColors.bearish
                            )
                            Text(
                                text = "Entry ${fmt2(pastSignal.entryPrice)}  SL ${fmt2(pastSignal.stopLoss)}  TP ${fmt2(pastSignal.takeProfit1)}",
                                style = MaterialTheme.typography.bodySmall.merge(MonoPriceStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = timeStr,
                            style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalPriceBox(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.11f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$$value",
                style = MaterialTheme.typography.titleMedium.merge(MonoPriceStyle),
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

private fun copySignalToClipboard(context: Context, signal: TradeSignal) {
    val text = buildString {
        appendLine("${signal.market.pairLabel} (${signal.symbol}) ${signal.direction.label} (${signal.timeframe.label})")
        appendLine("Entry: ${fmt2(signal.entryPrice)}")
        appendLine("SL: ${fmt2(signal.stopLoss)}")
        appendLine("TP1: ${fmt2(signal.takeProfit1)}")
        appendLine("TP2: ${fmt2(signal.takeProfit2)}")
        appendLine("Size: ${signal.recommendedLot} | Confidence: ${signal.confidencePercent}%")
        appendLine("Reason: ${signal.reasons.firstOrNull()?.title ?: signal.summaryHeadline}")
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Signal", text))
}

private fun fmt2(v: Double): String = String.format("%.2f", v)
