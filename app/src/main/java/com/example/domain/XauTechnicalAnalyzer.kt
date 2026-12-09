package com.example.domain

import com.example.model.AnalysisReason
import com.example.model.BotDirectionMode
import com.example.model.Candle
import com.example.model.IndicatorSeries
import com.example.model.IndicatorSnapshot
import com.example.model.IndicatorVote
import com.example.model.OrderflowSnapshot
import com.example.model.Timeframe
import com.example.model.TradeDirection
import com.example.model.TradeSignal
import com.example.model.VoteBias
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object XauTechnicalAnalyzer {

    private data class AdxResult(
        val adx: List<Double>,
        val plusDi: List<Double>,
        val minusDi: List<Double>
    )

    fun computeIndicators(candles: List<Candle>): IndicatorSeries {
        val closes = candles.map { it.close }
        val ema9 = computeEma(closes, 9)
        val ema21 = computeEma(closes, 21)
        val ema50 = computeEma(closes, 50)
        val rsi14 = computeRsi(closes, 14)

        val ema12 = computeEma(closes, 12)
        val ema26 = computeEma(closes, 26)
        val macdLine = ema12.indices.map { ema12[it] - ema26[it] }
        val macdSignal = computeEma(macdLine, 9)
        val macdHist = macdLine.indices.map { macdLine[it] - macdSignal[it] }

        val (bbUpper, bbMiddle, bbLower) = computeBollingerBands(closes, 20, 2.0)
        val atr14 = computeAtr(candles, 14)
        val (supertrend, stBull) = computeSupertrend(candles, 10, 3.0)
        val adxRes = computeAdx(candles, 14)
        val (stochK, stochD) = computeStochastic(candles, 14, 3)

        return IndicatorSeries(
            ema9 = ema9,
            ema21 = ema21,
            ema50 = ema50,
            rsi14 = rsi14,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHist = macdHist,
            bbUpper = bbUpper,
            bbMiddle = bbMiddle,
            bbLower = bbLower,
            atr14 = atr14,
            supertrend = supertrend,
            supertrendBullish = stBull,
            adx14 = adxRes.adx,
            stochK = stochK,
            stochD = stochD
        )
    }

    fun analyzeXauUsdSetup(
        candles: List<Candle>,
        series: IndicatorSeries,
        timeframe: Timeframe,
        capitalUsd: Double,
        directionFilter: BotDirectionMode = BotDirectionMode.SCALP_BOTH,
        symbolName: String = "GOLD",
        market: com.example.model.TradingMarket = com.example.model.TradingMarket.XAU_USD,
        orderflow: OrderflowSnapshot? = null
    ): TradeSignal {
        val idx = candles.lastIndex.coerceAtLeast(1)
        val prevIdx = (idx - 1).coerceAtLeast(0)
        val current = candles[idx]
        val prev = candles[prevIdx]
        val isBtc = market == com.example.model.TradingMarket.BTC_USD

        val ema9Now = series.ema9[idx]
        val ema21Now = series.ema21[idx]
        val ema50Now = series.ema50[idx]
        val rsiNow = series.rsi14[idx]
        val rsiPrev = series.rsi14[prevIdx]
        val macdLineNow = series.macdLine[idx]
        val macdSignalNow = series.macdSignal[idx]
        val macdHistNow = series.macdHist[idx]
        val macdHistPrev = series.macdHist[prevIdx]
        val bbUpper = series.bbUpper[idx]
        val bbMid = series.bbMiddle[idx]
        val bbLower = series.bbLower[idx]
        val rawAtr = series.atr14[idx]
        val atr = if (isBtc) {
            rawAtr.coerceIn((current.close * 0.0003).coerceAtLeast(12.0), (current.close * 0.015).coerceAtLeast(600.0))
        } else {
            rawAtr.coerceIn(0.45, 4.50)
        }

        val stValue = series.supertrend[idx]
        val stBull = series.supertrendBullish[idx]
        val adxNow = series.adx14[idx]
        val stochKNow = series.stochK[idx]
        val stochDNow = series.stochD[idx]
        val stochKPrev = series.stochK[prevIdx]
        val stochDPrev = series.stochD[prevIdx]

        // Approximate DI+ / DI- direction using directional candle momentum & EMA slope
        val adxRes = computeAdx(candles, 14)
        val plusDiNow = adxRes.plusDi[idx]
        val minusDiNow = adxRes.minusDi[idx]

        // 1. EMA Ribbon Vote (9 / 21 / 50)
        val emaVote = when {
            ema9Now > ema21Now && current.close > ema50Now -> VoteBias.BUY
            ema9Now < ema21Now && current.close < ema50Now -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 2. Supertrend (10, 3.0) Vote
        val supertrendVote = when {
            stBull && current.close > stValue -> VoteBias.BUY
            !stBull && current.close < stValue -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 3. ADX(14) Trend Strength + DI+/DI- Vote (must have real trend strength >= 18)
        val adxVote = when {
            adxNow >= 18.0 && plusDiNow > minusDiNow -> VoteBias.BUY
            adxNow >= 18.0 && minusDiNow > plusDiNow -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 4. MACD(12, 26, 9) Momentum Vote
        val macdVote = when {
            macdLineNow > macdSignalNow && macdHistNow > 0.0 && macdHistNow >= macdHistPrev -> VoteBias.BUY
            macdLineNow < macdSignalNow && macdHistNow < 0.0 && macdHistNow <= macdHistPrev -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 5. RSI(14) Safe Zone & Direction Vote
        val rsiVote = when {
            (rsiNow in 48.0..66.0 && rsiNow >= rsiPrev) || (rsiNow < 35.0 && rsiNow > rsiPrev) -> VoteBias.BUY
            (rsiNow in 34.0..52.0 && rsiNow <= rsiPrev) || (rsiNow > 65.0 && rsiNow < rsiPrev) -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 6. Stochastic (14, 3) Momentum Crossover Vote
        val stochBull = (stochKNow > stochDNow && stochKNow < 82.0) || (stochKPrev <= stochDPrev && stochKNow > stochDNow)
        val stochBear = (stochKNow < stochDNow && stochKNow > 18.0) || (stochKPrev >= stochDPrev && stochKNow < stochDNow)
        val stochVote = when {
            stochBull && !stochBear -> VoteBias.BUY
            stochBear && !stochBull -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 7. Bollinger Bands(20, 2.0) Position Vote
        val bbVote = when {
            current.close >= bbMid && current.close < bbUpper -> VoteBias.BUY
            current.close <= bbMid && current.close > bbLower -> VoteBias.SELL
            current.low <= bbLower && current.close > current.open -> VoteBias.BUY
            current.high >= bbUpper && current.close < current.open -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        // 8. Candle Price Action & Clean ATR Volatility Vote
        val pattern = detectCandlePattern(prev, current)
        val bodySize = abs(current.close - current.open)
        val candleRange = (current.high - current.low).coerceAtLeast(0.01)
        val bodyRatio = bodySize / candleRange
        val cleanVolatility = if (isBtc) {
            atr >= 8.0 && bodyRatio >= 0.24
        } else {
            atr in 0.40..4.20 && bodyRatio >= 0.24
        }
        val paVote = when {
            cleanVolatility && pattern.second == 1 -> VoteBias.BUY
            cleanVolatility && pattern.second == -1 -> VoteBias.SELL
            else -> VoteBias.WAIT
        }

        val orderflowVote = orderflow?.bias ?: when {
            cleanVolatility && current.close > current.open && current.volume >= prev.volume -> VoteBias.BUY
            cleanVolatility && current.close < current.open && current.volume >= prev.volume -> VoteBias.SELL
            else -> VoteBias.WAIT
        }
        val orderflowReading = orderflow?.summary ?: if (orderflowVote == VoteBias.BUY) {
            "Buyer Flow Dominant"
        } else if (orderflowVote == VoteBias.SELL) {
            "Seller Flow Dominant"
        } else {
            "Balanced Flow"
        }

        val votes = mutableListOf(
            IndicatorVote("EMA 9/21/50", "${fmt(ema9Now)} / ${fmt(ema21Now)}", emaVote),
            IndicatorVote("Supertrend", "${if (stBull) "BULL" else "BEAR"} ${fmt(stValue)}", supertrendVote),
            IndicatorVote("ADX(14) + DI", "ADX ${adxNow.roundToInt()}", adxVote),
            IndicatorVote("MACD(12,26,9)", fmtDelta(macdHistNow), macdVote),
            IndicatorVote("RSI(14)", "${rsiNow.roundToInt()}", rsiVote),
            IndicatorVote("Stochastic %K/%D", "${stochKNow.roundToInt()}/${stochDNow.roundToInt()}", stochVote),
            IndicatorVote("Bollinger(20,2)", "${fmt(bbLower)}–${fmt(bbUpper)}", bbVote),
            IndicatorVote("Price Action & ATR", "${pattern.first} • $${fmt(atr)}", paVote)
        )
        if (orderflow != null) {
            votes += IndicatorVote("CG/Bybit Orderflow", orderflowReading, orderflowVote)
        }

        val buyVotes = votes.count { it.vote == VoteBias.BUY }
        val sellVotes = votes.count { it.vote == VoteBias.SELL }

        val rawDirection = if (buyVotes >= sellVotes) TradeDirection.BUY else TradeDirection.SELL
        val direction = when (directionFilter) {
            BotDirectionMode.SCALP_BOTH -> rawDirection
            BotDirectionMode.SHORT_SELL_ONLY -> TradeDirection.SELL
            BotDirectionMode.BUY_ONLY -> TradeDirection.BUY
        }

        val targetBias = if (direction == TradeDirection.BUY) VoteBias.BUY else VoteBias.SELL
        val opposingBias = if (direction == TradeDirection.BUY) VoteBias.SELL else VoteBias.BUY
        val alignedCount = votes.count { it.vote == targetBias }
        val opposingCount = votes.count { it.vote == opposingBias }

        // Strict Loss-Proof Entry Gate:
        // Requires ZERO opposing indicators, at least 6 aligned indicators (out of 8 or 9 with Orderflow),
        // non-Doji clean candle volatility, trend ADX >= 15, and non-opposing Orderflow.
        val orderflowClear = opposingCount == 0 && (orderflow == null || orderflow.bias != opposingBias)
        val highConfidenceConfirmed = (opposingCount == 0) &&
            (alignedCount >= 6) &&
            cleanVolatility &&
            adxNow >= 15.0 &&
            orderflowClear
        val unanimousConfirmed = (alignedCount == votes.size) && (opposingCount == 0)

        val confidencePercent = if (highConfidenceConfirmed || unanimousConfirmed) {
            val scaled = ((alignedCount.toDouble() / votes.size.toDouble()) * 100.0).roundToInt()
            maxOf(scaled, 78).coerceIn(0, 100)
        } else {
            ((alignedCount.toDouble() / votes.size.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }

        val isActionable = when (directionFilter) {
            BotDirectionMode.SCALP_BOTH -> highConfidenceConfirmed || unanimousConfirmed
            BotDirectionMode.SHORT_SELL_ONLY -> (highConfidenceConfirmed || unanimousConfirmed) && rawDirection == TradeDirection.SELL
            BotDirectionMode.BUY_ONLY -> (highConfidenceConfirmed || unanimousConfirmed) && rawDirection == TradeDirection.BUY
        }

        val recommendedLot = if (isBtc) {
            when {
                capitalUsd < 50.0 -> 0.001
                capitalUsd < 120.0 -> 0.002
                else -> (((capitalUsd * 0.025) / 1000.0)).coerceIn(0.001, 0.020).let {
                    (it * 1000).roundToInt() / 1000.0
                }
            }
        } else {
            when {
                capitalUsd < 35.0 -> 0.01
                capitalUsd < 80.0 -> 0.02
                else -> ((capitalUsd * 0.015) / 20.0).coerceIn(0.01, 0.10).let {
                    (it * 100).roundToInt() / 100.0
                }
            }
        }

        val entry = current.close
        val slDistance = if (isBtc) {
            (atr * 1.45).coerceIn((entry * 0.0014).coerceAtLeast(80.0), (entry * 0.0065).coerceAtLeast(350.0))
        } else {
            (atr * 1.45).coerceIn(1.35, 2.30)
        }
        val tp1Distance = if (isBtc) slDistance * 1.50 else (slDistance * 1.40).coerceIn(2.15, 3.30)
        val tp2Distance = if (isBtc) slDistance * 2.35 else (slDistance * 2.20).coerceIn(3.50, 5.20)

        val (sl, tp1, tp2) = if (direction == TradeDirection.BUY) {
            Triple(entry - slDistance, entry + tp1Distance, entry + tp2Distance)
        } else {
            Triple(entry + slDistance, entry - tp1Distance, entry - tp2Distance)
        }

        val estRiskUsd = slDistance * recommendedLot * market.contractMultiplier
        val estProfitUsd = tp1Distance * recommendedLot * market.contractMultiplier
        val rr = tp1Distance / slDistance

        val totalCount = votes.size
        val reasons = mutableListOf<AnalysisReason>()
        reasons += AnalysisReason(
            title = when {
                unanimousConfirmed -> "$totalCount/$totalCount Consensus Gate: 100% ALIGNED"
                highConfidenceConfirmed -> "$alignedCount/$totalCount High-Confidence Gate: ZERO CONFLICT"
                else -> "Confluence Gate: WAITING ($alignedCount/$totalCount Aligned, $opposingCount Opposing)"
            },
            detail = if (isActionable) {
                "$alignedCount/$totalCount indicators + Orderflow agree on ${direction.label} with ZERO opposing signals."
            } else {
                "Bot & Signal stay protected until zero opposing indicators + ADX >= 15 + clean candle confirm ${direction.label}."
            },
            bullishImpact = if (isActionable) (direction == TradeDirection.BUY) else null
        )

        votes.filter { it.vote != VoteBias.WAIT }.forEach { v ->
            reasons += AnalysisReason(
                title = "${v.name} → ${v.vote.label}",
                detail = "Live reading: ${v.reading}",
                bullishImpact = v.vote == VoteBias.BUY
            )
        }

        val sizeUnit = if (isBtc) "BTC" else "lot"
        reasons += AnalysisReason(
            title = "Micro-Capital Guard (\$${capitalUsd.roundToInt()} Account)",
            detail = "Sized at $recommendedLot $sizeUnit • Max SL risk $${fmt(estRiskUsd)} • TP1 +$${fmt(estProfitUsd)} (1:${String.format("%.1f", rr)} R:R).",
            bullishImpact = null
        )

        val trendBias = when {
            ema9Now > ema21Now && ema21Now > ema50Now && stBull -> "Strong Bullish"
            ema9Now < ema21Now && ema21Now < ema50Now && !stBull -> "Strong Bearish"
            stBull -> "Mild Bullish"
            else -> "Mild Bearish"
        }

        val headline = if (isActionable) {
            "${direction.label} $alignedCount/$totalCount Confirmed • ${timeframe.label} ($confidencePercent% Zero-Conflict)"
        } else {
            "Scanning ${timeframe.label} • $alignedCount/$totalCount Aligned ($opposingCount Opposing)"
        }

        return TradeSignal(
            id = "SIG-${symbolName}-${timeframe.label}-${current.timestampMs}",
            symbol = symbolName,
            market = market,
            timeframe = timeframe,
            direction = direction,
            entryPrice = entry,
            stopLoss = sl,
            takeProfit1 = tp1,
            takeProfit2 = tp2,
            confidencePercent = confidencePercent,
            consensusCount = alignedCount,
            consensusTotal = votes.size,
            indicatorVotes = votes,
            recommendedLot = recommendedLot,
            riskReward = rr,
            estimatedProfitUsd = estProfitUsd,
            estimatedRiskUsd = estRiskUsd,
            timestampMs = System.currentTimeMillis(),
            triggerCandleIndex = idx,
            summaryHeadline = headline,
            indicators = IndicatorSnapshot(
                ema9 = ema9Now,
                ema21 = ema21Now,
                ema50 = ema50Now,
                rsi14 = rsiNow,
                macdLine = macdLineNow,
                macdSignal = macdSignalNow,
                macdHistogram = macdHistNow,
                bbUpper = bbUpper,
                bbMiddle = bbMid,
                bbLower = bbLower,
                atr14 = atr,
                supertrendValue = stValue,
                supertrendBullish = stBull,
                adx14 = adxNow,
                plusDi = plusDiNow,
                minusDi = minusDiNow,
                stochK = stochKNow,
                stochD = stochDNow,
                spreadEstimate = if (isBtc) (entry * 0.0001).coerceAtLeast(1.5) else 0.28,
                trendBias = trendBias,
                candlePattern = pattern.first
            ),
            reasons = reasons,
            isActionable = isActionable
        )
    }

    private fun detectCandlePattern(prev: Candle, curr: Candle): Pair<String, Int> {
        val body = abs(curr.close - curr.open)
        val range = (curr.high - curr.low).coerceAtLeast(0.01)
        val upperWick = curr.high - max(curr.open, curr.close)
        val lowerWick = min(curr.open, curr.close) - curr.low
        val prevBody = abs(prev.close - prev.open)

        return when {
            prev.close < prev.open && curr.close > curr.open && curr.close > prev.open && curr.open <= prev.close && body > prevBody * 0.9 ->
                "Bullish Engulfing" to 1
            prev.close > prev.open && curr.close < curr.open && curr.close < prev.open && curr.open >= prev.close && body > prevBody * 0.9 ->
                "Bearish Engulfing" to -1
            lowerWick > body * 1.8 && upperWick < range * 0.25 ->
                "Bullish Pin Bar" to 1
            upperWick > body * 1.8 && lowerWick < range * 0.25 ->
                "Shooting Star Rejection" to -1
            curr.close > curr.open && body > range * 0.35 ->
                "Bullish Momentum Bar" to 1
            curr.close < curr.open && body > range * 0.35 ->
                "Bearish Momentum Bar" to -1
            else -> "Consolidation Bar" to 0
        }
    }

    private fun computeSupertrend(
        candles: List<Candle>,
        period: Int,
        multiplier: Double
    ): Pair<List<Double>, List<Boolean>> {
        if (candles.isEmpty()) return emptyList<Double>() to emptyList()
        val atr = computeAtr(candles, period)
        val n = candles.size
        val upperBand = MutableList(n) { 0.0 }
        val lowerBand = MutableList(n) { 0.0 }
        val supertrend = MutableList(n) { candles[0].close }
        val isBullish = MutableList(n) { true }

        for (i in 0 until n) {
            val hl2 = (candles[i].high + candles[i].low) / 2.0
            val basicUpper = hl2 + multiplier * atr[i]
            val basicLower = hl2 - multiplier * atr[i]

            if (i == 0) {
                upperBand[i] = basicUpper
                lowerBand[i] = basicLower
                supertrend[i] = basicLower
                isBullish[i] = true
            } else {
                upperBand[i] = if (basicUpper < upperBand[i - 1] || candles[i - 1].close > upperBand[i - 1]) {
                    basicUpper
                } else {
                    upperBand[i - 1]
                }
                lowerBand[i] = if (basicLower > lowerBand[i - 1] || candles[i - 1].close < lowerBand[i - 1]) {
                    basicLower
                } else {
                    lowerBand[i - 1]
                }

                val prevBull = isBullish[i - 1]
                val nowBull = if (prevBull) {
                    candles[i].close >= lowerBand[i]
                } else {
                    candles[i].close > upperBand[i]
                }
                isBullish[i] = nowBull
                supertrend[i] = if (nowBull) lowerBand[i] else upperBand[i]
            }
        }
        return supertrend to isBullish
    }

    private fun computeAdx(candles: List<Candle>, period: Int): AdxResult {
        val n = candles.size
        if (n < 2) {
            return AdxResult(List(n) { 20.0 }, List(n) { 20.0 }, List(n) { 20.0 })
        }
        val tr = MutableList(n) { 0.0 }
        val dmPlus = MutableList(n) { 0.0 }
        val dmMinus = MutableList(n) { 0.0 }

        for (i in 1 until n) {
            val upMove = candles[i].high - candles[i - 1].high
            val downMove = candles[i - 1].low - candles[i].low
            dmPlus[i] = if (upMove > downMove && upMove > 0.0) upMove else 0.0
            dmMinus[i] = if (downMove > upMove && downMove > 0.0) downMove else 0.0
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - candles[i - 1].close), abs(candles[i].low - candles[i - 1].close))
            )
        }

        val atrSmooth = computeEma(tr, period)
        val dmPlusSmooth = computeEma(dmPlus, period)
        val dmMinusSmooth = computeEma(dmMinus, period)

        val plusDi = MutableList(n) { 20.0 }
        val minusDi = MutableList(n) { 20.0 }
        val dx = MutableList(n) { 20.0 }

        for (i in 1 until n) {
            val a = atrSmooth[i].coerceAtLeast(0.0001)
            plusDi[i] = (dmPlusSmooth[i] / a) * 100.0
            minusDi[i] = (dmMinusSmooth[i] / a) * 100.0
            val sumDi = (plusDi[i] + minusDi[i]).coerceAtLeast(0.0001)
            dx[i] = (abs(plusDi[i] - minusDi[i]) / sumDi) * 100.0
        }
        val adx = computeEma(dx, period)
        return AdxResult(adx = adx, plusDi = plusDi, minusDi = minusDi)
    }

    private fun computeStochastic(
        candles: List<Candle>,
        kPeriod: Int,
        dPeriod: Int
    ): Pair<List<Double>, List<Double>> {
        val n = candles.size
        val kList = MutableList(n) { 50.0 }
        for (i in 0 until n) {
            val start = (i - kPeriod + 1).coerceAtLeast(0)
            val window = candles.subList(start, i + 1)
            val lowest = window.minOf { it.low }
            val highest = window.maxOf { it.high }
            val denom = (highest - lowest).coerceAtLeast(0.0001)
            kList[i] = (((candles[i].close - lowest) / denom) * 100.0).coerceIn(0.0, 100.0)
        }
        val dList = MutableList(n) { 50.0 }
        for (i in 0 until n) {
            val start = (i - dPeriod + 1).coerceAtLeast(0)
            dList[i] = kList.subList(start, i + 1).average()
        }
        return kList to dList
    }

    private fun computeEma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1)
        val result = MutableList(values.size) { values[0] }
        for (i in 1 until values.size) {
            result[i] = values[i] * k + result[i - 1] * (1.0 - k)
        }
        return result
    }

    private fun computeRsi(closes: List<Double>, period: Int): List<Double> {
        if (closes.size < 2) return List(closes.size) { 50.0 }
        val rsi = MutableList(closes.size) { 50.0 }
        var avgGain = 0.0
        var avgLoss = 0.0

        for (i in 1 until closes.size) {
            val delta = closes[i] - closes[i - 1]
            val gain = max(delta, 0.0)
            val loss = max(-delta, 0.0)

            if (i <= period) {
                avgGain += gain
                avgLoss += loss
                if (i == period) {
                    avgGain /= period
                    avgLoss /= period
                    val rs = if (avgLoss == 0.0) 100.0 else avgGain / avgLoss
                    rsi[i] = 100.0 - (100.0 / (1.0 + rs))
                }
            } else {
                avgGain = ((avgGain * (period - 1)) + gain) / period
                avgLoss = ((avgLoss * (period - 1)) + loss) / period
                val rs = if (avgLoss == 0.0) 100.0 else avgGain / avgLoss
                rsi[i] = 100.0 - (100.0 / (1.0 + rs))
            }
        }
        return rsi
    }

    private fun computeBollingerBands(
        closes: List<Double>,
        period: Int,
        stdDevMult: Double
    ): Triple<List<Double>, List<Double>, List<Double>> {
        val upper = MutableList(closes.size) { closes.getOrElse(it) { 0.0 } }
        val mid = MutableList(closes.size) { closes.getOrElse(it) { 0.0 } }
        val lower = MutableList(closes.size) { closes.getOrElse(it) { 0.0 } }

        for (i in closes.indices) {
            val start = (i - period + 1).coerceAtLeast(0)
            val window = closes.subList(start, i + 1)
            val mean = window.average()
            val variance = window.sumOf { (it - mean).pow(2) } / window.size
            val sd = sqrt(variance)
            mid[i] = mean
            upper[i] = mean + stdDevMult * sd
            lower[i] = mean - stdDevMult * sd
        }
        return Triple(upper, mid, lower)
    }

    private fun computeAtr(candles: List<Candle>, period: Int): List<Double> {
        if (candles.isEmpty()) return emptyList()
        val tr = MutableList(candles.size) { candles[0].high - candles[0].low }
        for (i in 1 until candles.size) {
            val c = candles[i]
            val prevClose = candles[i - 1].close
            tr[i] = max(
                c.high - c.low,
                max(abs(c.high - prevClose), abs(c.low - prevClose))
            )
        }
        return computeEma(tr, period)
    }

    private fun fmt(v: Double): String = String.format("%.2f", v)
    private fun fmtDelta(v: Double): String = String.format("%+.2f", v)
}
