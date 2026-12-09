package com.example

import com.example.domain.XauTechnicalAnalyzer
import com.example.model.BotDirectionMode
import com.example.model.Candle
import com.example.model.Timeframe
import com.example.model.TradeDirection
import com.example.model.TradingMarket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XauTechnicalAnalyzerTest {

    @Test
    fun analyzeSmallCapitalBearishSetup_sizesMicroLotAndShortLevelsCorrectly() {
        val candles = (0 until 45).map { idx ->
            val base = 2665.0 - idx * 0.45
            Candle(
                timestampMs = 1_700_000_000_000L + idx * 60_000L,
                open = base + 0.30,
                high = base + 0.60,
                low = base - 0.55,
                close = base - 0.20,
                volume = 120.0
            )
        }

        val series = XauTechnicalAnalyzer.computeIndicators(candles)
        val signal = XauTechnicalAnalyzer.analyzeXauUsdSetup(
            candles = candles,
            series = series,
            timeframe = Timeframe.M1,
            capitalUsd = 20.0,
            directionFilter = BotDirectionMode.SHORT_SELL_ONLY
        )

        assertEquals("GOLD", signal.symbol)
        assertEquals(8, signal.consensusTotal)
        assertEquals(8, signal.indicatorVotes.size)
        assertEquals(TradeDirection.SELL, signal.direction)
        assertEquals(0.01, signal.recommendedLot, 0.0001)
        assertTrue("SL must be above entry for SELL", signal.stopLoss > signal.entryPrice)
        assertTrue("TP1 must be below entry for SELL", signal.takeProfit1 < signal.entryPrice)
        assertTrue("TP2 must be below TP1 for SELL", signal.takeProfit2 < signal.takeProfit1)
        assertTrue("Signal should include reasoning bullets", signal.reasons.isNotEmpty())
    }

    @Test
    fun analyzeBtcUsdBearishSetup_sizesMicroBtcQtyCorrectly() {
        val candles = (0 until 45).map { idx ->
            val base = 95_000.0 - idx * 35.0
            Candle(
                timestampMs = 1_700_000_000_000L + idx * 60_000L,
                open = base + 22.0,
                high = base + 45.0,
                low = base - 40.0,
                close = base - 18.0,
                volume = 42.0
            )
        }

        val series = XauTechnicalAnalyzer.computeIndicators(candles)
        val signal = XauTechnicalAnalyzer.analyzeXauUsdSetup(
            candles = candles,
            series = series,
            timeframe = Timeframe.M1,
            capitalUsd = 20.0,
            directionFilter = BotDirectionMode.SHORT_SELL_ONLY,
            symbolName = "BTCUSDT",
            market = TradingMarket.BTC_USD
        )

        assertEquals("BTCUSDT", signal.symbol)
        assertEquals(TradingMarket.BTC_USD, signal.market)
        assertEquals(TradeDirection.SELL, signal.direction)
        assertEquals(0.001, signal.recommendedLot, 0.0001)
        assertTrue("SL must be above entry for BTC SELL", signal.stopLoss > signal.entryPrice)
        assertTrue("TP1 must be below entry for BTC SELL", signal.takeProfit1 < signal.entryPrice)
    }

    @Test
    fun strictEntryGate_blocksChoppyDojiEntryToAvoidLoss() {
        // Flat choppy candles with a tiny Doji body at the end
        val candles = (0 until 44).map { idx ->
            val base = 2650.0 + if (idx % 2 == 0) 0.25 else -0.25
            Candle(
                timestampMs = 1_700_000_000_000L + idx * 60_000L,
                open = base,
                high = base + 0.55,
                low = base - 0.55,
                close = base + if (idx % 2 == 0) 0.15 else -0.15,
                volume = 90.0
            )
        } + Candle(
            timestampMs = 1_700_000_000_000L + 44 * 60_000L,
            open = 2650.00,
            high = 2651.20,
            low = 2648.80,
            close = 2650.04, // tiny body ratio < 0.24
            volume = 80.0
        )

        val series = XauTechnicalAnalyzer.computeIndicators(candles)
        val signal = XauTechnicalAnalyzer.analyzeXauUsdSetup(
            candles = candles,
            series = series,
            timeframe = Timeframe.M1,
            capitalUsd = 20.0,
            directionFilter = BotDirectionMode.SCALP_BOTH
        )

        assertFalse("Choppy Doji candle must be rejected by strict 4/4 entry gate", signal.isActionable)
    }

    @Test
    fun btcOrderflowVote_integratesAsNinthIndicatorAndConfirmsZeroConflictTrend() {
        val candles = (0 until 45).map { idx ->
            val base = 92_000.0 + idx * 45.0
            Candle(
                timestampMs = 1_700_000_000_000L + idx * 60_000L,
                open = base - 25.0,
                high = base + 50.0,
                low = base - 40.0,
                close = base + 25.0,
                volume = 60.0 + idx
            )
        }
        val orderflow = com.example.model.OrderflowSnapshot(
            bidAskImbalancePct = 18.4,
            takerBuyDeltaPct = 22.0,
            summary = "Book +18% • Delta +22%",
            sourceName = "Bybit & CG Orderflow",
            bias = com.example.model.VoteBias.BUY
        )

        val series = XauTechnicalAnalyzer.computeIndicators(candles)
        val signal = XauTechnicalAnalyzer.analyzeXauUsdSetup(
            candles = candles,
            series = series,
            timeframe = Timeframe.M1,
            capitalUsd = 20.0,
            directionFilter = BotDirectionMode.SCALP_BOTH,
            symbolName = "BTCUSDT",
            market = TradingMarket.BTC_USD,
            orderflow = orderflow
        )

        assertEquals(9, signal.consensusTotal)
        assertEquals(9, signal.indicatorVotes.size)
        assertEquals(TradeDirection.BUY, signal.direction)
        assertTrue("Strong uptrend with bullish Orderflow should be actionable", signal.isActionable)
        assertTrue("Confidence should be >= 75%", signal.confidencePercent >= 75)
    }
}
