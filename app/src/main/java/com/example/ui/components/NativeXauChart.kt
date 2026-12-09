package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Candle
import com.example.model.IndicatorSeries
import com.example.model.TradeDirection
import com.example.model.TradeRecord
import com.example.model.TradeSignal
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.MonoPriceStyle
import kotlin.math.max
import kotlin.math.min

@Composable
fun NativeXauChart(
    candles: List<Candle>,
    series: IndicatorSeries,
    signal: TradeSignal,
    openTrade: TradeRecord? = null,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val visibleCount = 42
    val startIdx = (candles.size - visibleCount).coerceAtLeast(0)
    val visibleCandles = candles.subList(startIdx, candles.size)
    val ema9Vis = series.ema9.subList(startIdx, series.ema9.size)
    val ema21Vis = series.ema21.subList(startIdx, series.ema21.size)
    val bbUpperVis = series.bbUpper.subList(startIdx, series.bbUpper.size)
    val bbLowerVis = series.bbLower.subList(startIdx, series.bbLower.size)
    val stVis = series.supertrend.subList(startIdx, series.supertrend.size)
    val stBullVis = series.supertrendBullish.subList(startIdx, series.supertrendBullish.size)
    val rsiVis = series.rsi14.subList(startIdx, series.rsi14.size)

    var selectedLocalIdx by remember(candles.lastOrNull()?.timestampMs) { mutableStateOf<Int?>(null) }
    val inspectedIdx = selectedLocalIdx?.coerceIn(0, visibleCandles.lastIndex) ?: visibleCandles.lastIndex
    val inspectedCandle = visibleCandles.getOrNull(inspectedIdx)
    val inspectedRsi = rsiVis.getOrNull(inspectedIdx) ?: 50.0

    val gridColor = pulseColors.cardBorder.copy(alpha = 0.7f)
    val bbColor = pulseColors.appleBlue.copy(alpha = 0.14f)
    val ema9Color = pulseColors.appleBlue
    val ema21Color = pulseColors.gold
    val bullishColor = pulseColors.bullish
    val bearishColor = pulseColors.bearish
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant

    val displayEntry = openTrade?.entryPrice ?: signal.entryPrice
    val displaySl = openTrade?.stopLoss ?: signal.stopLoss
    val displayTp = openTrade?.takeProfit ?: signal.takeProfit1

    Column(modifier = modifier.fillMaxWidth()) {
        // Selected Candle OHLC + Legend Bar
        if (inspectedCandle != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "O ${fmt(inspectedCandle.open)}  H ${fmt(inspectedCandle.high)}  L ${fmt(inspectedCandle.low)}  C ${fmt(inspectedCandle.close)}",
                    style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "RSI ${String.format("%.1f", inspectedRsi)}",
                    style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                    color = when {
                        inspectedRsi >= 70 -> bearishColor
                        inspectedRsi <= 30 -> bullishColor
                        else -> pulseColors.gold
                    }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Main Candlestick + Indicator + Live Green Trade Line Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(225.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .pointerInput(visibleCandles.size) {
                    detectTapGestures { offset ->
                        if (visibleCandles.isNotEmpty()) {
                            val step = size.width.toFloat() / visibleCandles.size
                            val idx = (offset.x / step).toInt().coerceIn(0, visibleCandles.lastIndex)
                            selectedLocalIdx = if (selectedLocalIdx == idx) null else idx
                        }
                    }
                }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
                    .padding(top = 14.dp, bottom = 10.dp, start = 6.dp, end = 66.dp)
            ) {
                if (visibleCandles.isEmpty()) return@Canvas

                val candleMin = visibleCandles.minOf { it.low }
                val candleMax = visibleCandles.maxOf { it.high }
                val bbMin = bbLowerVis.minOrNull() ?: candleMin
                val bbMax = bbUpperVis.maxOrNull() ?: candleMax

                val levelsMin = min(displayEntry, min(displaySl, displayTp))
                val levelsMax = max(displayEntry, max(displaySl, displayTp))

                val minPrice = min(min(candleMin, bbMin), levelsMin)
                val maxPrice = max(max(candleMax, bbMax), levelsMax)
                val range = (maxPrice - minPrice).coerceAtLeast(0.50)

                fun yFor(price: Double): Float {
                    val norm = ((price - minPrice) / range).toFloat()
                    return size.height * (1f - norm)
                }

                // Horizontal Price Grid
                for (i in 0..3) {
                    val y = size.height * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                }

                val stepX = size.width / visibleCandles.size.toFloat()

                // Bollinger Band Shaded Envelope
                if (bbUpperVis.size == visibleCandles.size && bbLowerVis.size == visibleCandles.size) {
                    val bbFill = Path().apply {
                        for (i in visibleCandles.indices) {
                            val x = (i + 0.5f) * stepX
                            val y = yFor(bbUpperVis[i])
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        for (i in visibleCandles.indices.reversed()) {
                            val x = (i + 0.5f) * stepX
                            val y = yFor(bbLowerVis[i])
                            lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(path = bbFill, color = bbColor)
                }

                // Signal or Active Trade Horizontal Levels: Entry, SL, TP
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                val entryY = yFor(displayEntry)
                val slY = yFor(displaySl)
                val tpY = yFor(displayTp)

                // Soft Green Profit/Zone Shading when an actual trade is OPEN
                if (openTrade != null) {
                    val zoneTop = min(entryY, tpY)
                    val zoneHeight = kotlin.math.abs(tpY - entryY)
                    drawRect(
                        color = bullishColor.copy(alpha = 0.08f),
                        topLeft = Offset(0f, zoneTop),
                        size = Size(size.width, zoneHeight)
                    )
                }

                // SL Line (green/gold if Breakeven Shield moved SL into profit!)
                val slProtected = openTrade != null && (
                    (openTrade.direction == TradeDirection.BUY && openTrade.stopLoss >= openTrade.entryPrice) ||
                        (openTrade.direction == TradeDirection.SELL && openTrade.stopLoss <= openTrade.entryPrice)
                    )
                drawLine(
                    color = if (slProtected) bullishColor else bearishColor,
                    start = Offset(0f, slY),
                    end = Offset(size.width, slY),
                    strokeWidth = 2f,
                    pathEffect = dash
                )

                // TP Line
                drawLine(
                    color = bullishColor,
                    start = Offset(0f, tpY),
                    end = Offset(size.width, tpY),
                    strokeWidth = 2f,
                    pathEffect = dash
                )

                // Entry Line: Bright SOLID GREEN LINE when a trade is active!
                if (openTrade != null) {
                    // Subtle glow behind green entry line
                    drawLine(
                        color = bullishColor.copy(alpha = 0.25f),
                        start = Offset(0f, entryY),
                        end = Offset(size.width, entryY),
                        strokeWidth = 9f
                    )
                    drawLine(
                        color = bullishColor,
                        start = Offset(0f, entryY),
                        end = Offset(size.width, entryY),
                        strokeWidth = 3.8f
                    )
                    // Green marker dot at right edge of active entry line
                    drawCircle(
                        color = bullishColor,
                        radius = 6f,
                        center = Offset(size.width, entryY)
                    )
                } else {
                    drawLine(
                        color = pulseColors.gold,
                        start = Offset(0f, entryY),
                        end = Offset(size.width, entryY),
                        strokeWidth = 2f,
                        pathEffect = dash
                    )
                }

                // Candlesticks
                val bodyWidth = (stepX * 0.58f).coerceIn(3f, 16f)
                visibleCandles.forEachIndexed { i, candle ->
                    val cx = (i + 0.5f) * stepX
                    val isBull = candle.close >= candle.open
                    val cColor = if (isBull) bullishColor else bearishColor

                    val yHigh = yFor(candle.high)
                    val yLow = yFor(candle.low)
                    val yOpen = yFor(candle.open)
                    val yClose = yFor(candle.close)

                    drawLine(
                        color = cColor,
                        start = Offset(cx, yHigh),
                        end = Offset(cx, yLow),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )

                    val top = min(yOpen, yClose)
                    val bottom = max(yOpen, yClose)
                    val rectH = (bottom - top).coerceAtLeast(2.5f)
                    drawRect(
                        color = cColor,
                        topLeft = Offset(cx - bodyWidth / 2f, top),
                        size = Size(bodyWidth, rectH)
                    )
                }

                // EMA 9 and EMA 21 Curves
                fun drawCurve(values: List<Double>, color: Color) {
                    if (values.size < 2) return
                    val path = Path()
                    values.forEachIndexed { i, v ->
                        val x = (i + 0.5f) * stepX
                        val y = yFor(v)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path = path, color = color, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                }
                drawCurve(ema21Vis, ema21Color)
                drawCurve(ema9Vis, ema9Color)

                // Supertrend Trailing Line (Bullish Green / Bearish Red segments)
                for (i in 1 until stVis.size) {
                    val x0 = (i - 0.5f) * stepX
                    val x1 = (i + 0.5f) * stepX
                    val y0 = yFor(stVis[i - 1])
                    val y1 = yFor(stVis[i])
                    val segColor = if (stBullVis[i]) bullishColor.copy(alpha = 0.75f) else bearishColor.copy(alpha = 0.75f)
                    drawLine(
                        color = segColor,
                        start = Offset(x0, y0),
                        end = Offset(x1, y1),
                        strokeWidth = 2.2f
                    )
                }

                // Signal Trigger Marker on Latest Candle
                val trigX = (visibleCandles.lastIndex + 0.5f) * stepX
                val trigY = if (signal.direction == TradeDirection.BUY) {
                    yFor(visibleCandles.last().low) + 10f
                } else {
                    yFor(visibleCandles.last().high) - 10f
                }.coerceIn(8f, size.height - 8f)
                drawCircle(
                    color = if (signal.direction == TradeDirection.BUY) bullishColor else bearishColor,
                    radius = 7f,
                    center = Offset(trigX, trigY)
                )

                // Interactive Crosshair on Tap
                selectedLocalIdx?.let { sel ->
                    val sx = (sel + 0.5f) * stepX
                    drawLine(
                        color = textSecondary.copy(alpha = 0.6f),
                        start = Offset(sx, 0f),
                        end = Offset(sx, size.height),
                        strokeWidth = 1.5f
                    )
                }
            }

            // Active Open Trade Green Badge at Top-Left
            if (openTrade != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = bullishColor.copy(alpha = 0.18f)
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
                                .background(bullishColor)
                        )
                        Text(
                            text = "LIVE ${openTrade.direction.label} @ ${fmt(openTrade.entryPrice)}  (${String.format("%+.2f$", openTrade.pnlUsd)})",
                            style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
                            fontWeight = FontWeight.Bold,
                            color = bullishColor
                        )
                    }
                }
            }

            // Right Axis Level Tags (TP / LIVE Entry / SL)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                AxisTag(label = "TP ${fmt(displayTp)}", color = bullishColor)
                AxisTag(
                    label = if (openTrade != null) "IN ${fmt(displayEntry)}" else "EN ${fmt(displayEntry)}",
                    color = if (openTrade != null) bullishColor else pulseColors.gold,
                    solid = openTrade != null
                )
                AxisTag(label = "SL ${fmt(displaySl)}", color = bearishColor)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // RSI(14) Mini Oscillator Strip
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            if (rsiVis.size < 2) return@Canvas
            val y70 = size.height * (1f - 0.70f)
            val y30 = size.height * (1f - 0.30f)
            drawLine(bearishColor.copy(alpha = 0.4f), Offset(0f, y70), Offset(size.width, y70), 1f)
            drawLine(bullishColor.copy(alpha = 0.4f), Offset(0f, y30), Offset(size.width, y30), 1f)

            val stepX = size.width / rsiVis.size.toFloat()
            val rsiPath = Path()
            rsiVis.forEachIndexed { i, v ->
                val x = (i + 0.5f) * stepX
                val y = size.height * (1f - (v.toFloat() / 100f)).coerceIn(0f, 1f)
                if (i == 0) rsiPath.moveTo(x, y) else rsiPath.lineTo(x, y)
            }
            drawPath(rsiPath, color = pulseColors.gold, style = Stroke(width = 2.2f))
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Compact Indicator Legend Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendChip("EMA 9", ema9Color)
            LegendChip("EMA 21", ema21Color)
            LegendChip("BB(20)", ema9Color.copy(alpha = 0.55f))
            LegendChip("RSI(14)", pulseColors.gold)
            if (openTrade != null) {
                LegendChip("Trade Entry", bullishColor)
            }
        }
    }
}

@Composable
private fun AxisTag(label: String, color: Color, solid: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (solid) color else color.copy(alpha = 0.16f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.merge(MonoPriceStyle),
            fontWeight = FontWeight.Bold,
            color = if (solid) Color.White else color,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun fmt(v: Double): String = String.format("%.2f", v)
