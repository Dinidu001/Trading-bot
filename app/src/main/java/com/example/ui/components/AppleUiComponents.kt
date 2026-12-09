package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AnalysisReason
import com.example.model.ConnectionState
import com.example.model.MarketFeedState
import com.example.model.Timeframe
import com.example.model.TradeDirection
import com.example.model.TradeSignal
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.MonoPriceStyle

@Composable
fun AppleCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, pulseColors.cardBorder),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun <T> AppleSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "segment"
) {
    val pulseColors = LocalGoldPulseColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.5.dp, pulseColors.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                val bgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    animationSpec = spring(),
                    label = "segment_bg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(11.dp))
                        .background(bgColor)
                        .clickable { onSelect(item) }
                        .testTag("${testTagPrefix}_${labelFor(item).lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelFor(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun XauPriceHeaderBar(
    marketState: MarketFeedState,
    connectionState: ConnectionState,
    selectedMarket: com.example.model.TradingMarket,
    onSelectMarket: (com.example.model.TradingMarket) -> Unit,
    selectedTimeframe: Timeframe,
    onSelectTimeframe: (Timeframe) -> Unit,
    xmGoldSymbol: String = "GOLD",
    bybitSymbol: String = "BTCUSDT",
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val marketBadge = when (selectedMarket) {
        com.example.model.TradingMarket.XAU_USD -> "XM $xmGoldSymbol • XAU/USD"
        com.example.model.TradingMarket.BTC_USD -> "Bybit $bybitSymbol • BTC/USD"
    }

    AppleCard(modifier = modifier) {
        AppleSegmentedControl(
            items = com.example.model.TradingMarket.entries,
            selectedItem = selectedMarket,
            labelFor = { "${it.pairLabel} (${it.brokerLabel})" },
            onSelect = onSelectMarket,
            testTagPrefix = "market_select"
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = pulseColors.goldContainer
                    ) {
                        Text(
                            text = marketBadge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = pulseColors.gold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    ConnectionStatusPill(
                        connectionState = connectionState,
                        brokerName = selectedMarket.brokerLabel
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                when (marketState) {
                    is MarketFeedState.Ready -> {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = String.format("$%.2f", marketState.spotPrice),
                                style = MaterialTheme.typography.displaySmall.merge(MonoPriceStyle),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val isUp = marketState.priceChange24hPct >= 0
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isUp) pulseColors.bullishContainer else pulseColors.bearishContainer
                            ) {
                                Text(
                                    text = String.format("%+.2f%%", marketState.priceChange24hPct),
                                    style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle),
                                    color = if (isUp) pulseColors.bullish else pulseColors.bearish,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Bid ${String.format("%.2f", marketState.bid)}  •  Ask ${String.format("%.2f", marketState.ask)}  •  ${marketState.feedSource}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    is MarketFeedState.Loading -> {
                        Text(
                            text = "Loading ${selectedMarket.pairLabel}…",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is MarketFeedState.Error -> {
                        Text(
                            text = "Feed Offline",
                            style = MaterialTheme.typography.headlineMedium,
                            color = pulseColors.bearish
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        AppleSegmentedControl(
            items = Timeframe.entries,
            selectedItem = selectedTimeframe,
            labelFor = { "${it.label.uppercase()} Scalp" },
            onSelect = onSelectTimeframe,
            testTagPrefix = "timeframe"
        )
    }
}

@Composable
fun ConnectionStatusPill(
    connectionState: ConnectionState,
    brokerName: String = "XM MT5"
) {
    val pulseColors = LocalGoldPulseColors.current
    val (dotColor, bgColor, textColor, label) = when (connectionState) {
        is ConnectionState.Connected -> Quad(
            pulseColors.bullish,
            pulseColors.bullishContainer,
            pulseColors.bullish,
            "$brokerName Ready"
        )
        is ConnectionState.Connecting -> Quad(
            pulseColors.warning,
            pulseColors.goldContainer,
            pulseColors.warning,
            "Connecting…"
        )
        is ConnectionState.Error -> Quad(
            pulseColors.bearish,
            pulseColors.bearishContainer,
            pulseColors.bearish,
            "$brokerName Error"
        )
        is ConnectionState.Disconnected -> Quad(
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Not Connected"
        )
    }

    Surface(
        shape = RoundedCornerShape(99.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun DirectionBadge(direction: TradeDirection) {
    val pulseColors = LocalGoldPulseColors.current
    val isBuy = direction == TradeDirection.BUY
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isBuy) pulseColors.bullishContainer else pulseColors.bearishContainer
    ) {
        Text(
            text = if (isBuy) "BUY • LONG SCALP" else "SELL • SHORT SCALP",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (isBuy) pulseColors.bullish else pulseColors.bearish,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun AnalysisReasonRow(reason: AnalysisReason) {
    val pulseColors = LocalGoldPulseColors.current
    val dotColor = when (reason.bullishImpact) {
        true -> pulseColors.bullish
        false -> pulseColors.bearish
        null -> pulseColors.gold
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = reason.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = reason.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun IndicatorConsensusMatrix(
    signal: TradeSignal,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val isUnanimous = signal.consensusCount == signal.consensusTotal && signal.isActionable

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "8-Indicator Consensus Engine",
                style = MaterialTheme.typography.labelLarge,
                color = pulseColors.gold
            )
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (isUnanimous) pulseColors.bullishContainer else pulseColors.goldContainer
            ) {
                Text(
                    text = if (isUnanimous) {
                        "8/8 CONFIRMED (${signal.direction.label})"
                    } else {
                        "${signal.consensusCount}/${signal.consensusTotal} ALIGNED"
                    },
                    style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                    fontWeight = FontWeight.Bold,
                    color = if (isUnanimous) pulseColors.bullish else pulseColors.warning,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        signal.indicatorVotes.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { item ->
                    val (bg, fg) = when (item.vote) {
                        com.example.model.VoteBias.BUY -> pulseColors.bullishContainer to pulseColors.bullish
                        com.example.model.VoteBias.SELL -> pulseColors.bearishContainer to pulseColors.bearish
                        com.example.model.VoteBias.WAIT -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.reading,
                                    style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = bg
                            ) {
                                Text(
                                    text = item.vote.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
