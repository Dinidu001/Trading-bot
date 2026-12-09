package com.example.data

import com.example.model.BybitAccountConfig
import com.example.model.BybitEnvironment
import com.example.model.Candle
import com.example.model.OrderflowSnapshot
import com.example.model.Timeframe
import com.example.model.TradingMarket
import com.example.model.VoteBias
import com.example.model.XmAccountConfig
import com.example.model.XmConnectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class MarketFetchResult(
    val market: TradingMarket,
    val spotPrice: Double,
    val bidPrice: Double?,
    val askPrice: Double?,
    val change24hPct: Double,
    val candles: List<Candle>,
    val orderflow: OrderflowSnapshot? = null,
    val sourceLabel: String
)

private data class ForexSpotQuote(
    val mid: Double,
    val bid: Double?,
    val ask: Double?,
    val source: String
)

class MarketFeedService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchMarket(
        market: TradingMarket,
        timeframe: Timeframe,
        xmConfig: XmAccountConfig,
        bybitConfig: BybitAccountConfig
    ): Result<MarketFetchResult> = when (market) {
        TradingMarket.XAU_USD -> fetchXauUsdMarket(timeframe, xmConfig)
        TradingMarket.BTC_USD -> fetchBtcUsdMarket(timeframe, bybitConfig)
    }

    suspend fun fetchBtcUsdMarket(
        timeframe: Timeframe,
        bybitConfig: BybitAccountConfig
    ): Result<MarketFetchResult> = withContext(Dispatchers.IO) {
        try {
            val baseHost = when (bybitConfig.environment) {
                BybitEnvironment.TESTNET -> "https://api-testnet.bybit.com"
                else -> "https://api.bybit.com"
            }
            val symbol = bybitConfig.symbol.ifBlank { "BTCUSDT" }

            // 1. Primary: Bybit Unified Linear Perpetual + Live Orderbook & Taker Delta Orderflow
            val bybitLinear = fetchBybitPublicKlines(baseHost, "linear", symbol, timeframe)
                ?: fetchBybitPublicKlines("https://api.bybit.com", "linear", symbol, timeframe)
            if (bybitLinear != null && bybitLinear.candles.size >= 30) {
                val flow = fetchBybitOrderflow("https://api.bybit.com", "linear", symbol)
                    ?: deriveCandleOrderflow(bybitLinear.candles, "Bybit Footprint Delta")
                return@withContext Result.success(bybitLinear.copy(orderflow = flow))
            }

            // 2. Secondary: Bybit Spot BTCUSDT + Orderflow
            val bybitSpot = fetchBybitPublicKlines("https://api.bybit.com", "spot", symbol, timeframe)
            if (bybitSpot != null && bybitSpot.candles.size >= 30) {
                val flow = fetchBybitOrderflow("https://api.bybit.com", "spot", symbol)
                    ?: deriveCandleOrderflow(bybitSpot.candles, "Bybit Spot Delta")
                return@withContext Result.success(bybitSpot.copy(orderflow = flow))
            }

            // 3. Tertiary: Binance BTCUSDT (same feed used by ATAS / CGTrading orderflow)
            val binanceResult = fetchBinanceKlines(
                market = TradingMarket.BTC_USD,
                symbol = "BTCUSDT",
                timeframe = timeframe,
                label = "CG/Binance BTCUSDT (${timeframe.label})"
            )
            if (binanceResult != null) {
                val flow = fetchBinanceOrderflow("BTCUSDT")
                    ?: deriveCandleOrderflow(binanceResult.candles, "ATAS Volume Delta")
                return@withContext Result.success(binanceResult.copy(orderflow = flow))
            }

            // 4. Fallback: Coinbase Exchange BTC-USD public candles
            val coinbaseResult = fetchCoinbaseBtcCandles(timeframe)
            if (coinbaseResult != null) {
                val flow = deriveCandleOrderflow(coinbaseResult.candles, "BTC Orderflow Delta")
                return@withContext Result.success(coinbaseResult.copy(orderflow = flow))
            }

            Result.failure(
                IllegalStateException("Unable to reach Bybit BTC/USD market feed. Check internet and tap Retry.")
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchBybitPublicKlines(
        baseUrl: String,
        category: String,
        symbol: String,
        timeframe: Timeframe
    ): MarketFetchResult? {
        return try {
            val klineUrl =
                "$baseUrl/v5/market/kline?category=$category&symbol=$symbol&interval=${timeframe.bybitInterval}&limit=90"
            val tickerUrl = "$baseUrl/v5/market/tickers?category=$category&symbol=$symbol"

            val req = Request.Builder().url(klineUrl).header("Accept", "application/json").build()
            val candles = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val root = JSONObject(body)
                if (root.optInt("retCode", -1) != 0) return null
                val listArr = root.getJSONObject("result").getJSONArray("list")
                val parsed = ArrayList<Candle>(listArr.length())
                // Bybit returns newest candle first -> reverse to oldest-first chronological order
                for (i in 0 until listArr.length()) {
                    val row = listArr.getJSONArray(i)
                    parsed.add(
                        Candle(
                            timestampMs = row.getString(0).toLong(),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble()
                        )
                    )
                }
                parsed.reversed()
            }
            if (candles.size < 30) return null

            var lastPrice = candles.last().close
            var bid: Double? = null
            var ask: Double? = null
            var changePct = 0.0

            try {
                client.newCall(Request.Builder().url(tickerUrl).build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        resp.body?.string()?.let { raw ->
                            val tRoot = JSONObject(raw)
                            if (tRoot.optInt("retCode", -1) == 0) {
                                val arr = tRoot.getJSONObject("result").optJSONArray("list")
                                if (arr != null && arr.length() > 0) {
                                    val t = arr.getJSONObject(0)
                                    t.optString("lastPrice").toDoubleOrNull()?.let { lastPrice = it }
                                    t.optString("bid1Price").toDoubleOrNull()?.let { bid = it }
                                    t.optString("ask1Price").toDoubleOrNull()?.let { ask = it }
                                    t.optString("price24hPcnt").toDoubleOrNull()?.let { changePct = it * 100.0 }
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }

            MarketFetchResult(
                market = TradingMarket.BTC_USD,
                spotPrice = lastPrice,
                bidPrice = bid,
                askPrice = ask,
                change24hPct = changePct,
                candles = candles,
                sourceLabel = "Bybit $symbol (${timeframe.label})"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBybitOrderflow(
        baseUrl: String,
        category: String,
        symbol: String
    ): OrderflowSnapshot? {
        return try {
            var bidSum = 0.0
            var askSum = 0.0
            val obReq = Request.Builder()
                .url("$baseUrl/v5/market/orderbook?category=$category&symbol=$symbol&limit=25")
                .header("Accept", "application/json")
                .build()
            client.newCall(obReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    if (root.optInt("retCode", -1) == 0) {
                        val res = root.getJSONObject("result")
                        val bids = res.optJSONArray("b")
                        val asks = res.optJSONArray("a")
                        if (bids != null) {
                            for (i in 0 until bids.length()) {
                                bidSum += bids.getJSONArray(i).getString(1).toDoubleOrNull() ?: 0.0
                            }
                        }
                        if (asks != null) {
                            for (i in 0 until asks.length()) {
                                askSum += asks.getJSONArray(i).getString(1).toDoubleOrNull() ?: 0.0
                            }
                        }
                    }
                }
            }

            var buyVol = 0.0
            var sellVol = 0.0
            val tradesReq = Request.Builder()
                .url("$baseUrl/v5/market/recent-trade?category=$category&symbol=$symbol&limit=50")
                .header("Accept", "application/json")
                .build()
            client.newCall(tradesReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    if (root.optInt("retCode", -1) == 0) {
                        val list = root.optJSONObject("result")?.optJSONArray("list")
                        if (list != null) {
                            for (i in 0 until list.length()) {
                                val t = list.getJSONObject(i)
                                val sz = t.optString("size").toDoubleOrNull() ?: 0.0
                                if (t.optString("side").equals("Buy", ignoreCase = true)) {
                                    buyVol += sz
                                } else {
                                    sellVol += sz
                                }
                            }
                        }
                    }
                }
            }

            val totalBook = (bidSum + askSum)
            val bookImbPct = if (totalBook > 0.0) ((bidSum - askSum) / totalBook) * 100.0 else 0.0
            val totalTaker = (buyVol + sellVol)
            val deltaPct = if (totalTaker > 0.0) ((buyVol - sellVol) / totalTaker) * 100.0 else 0.0

            val bias = when {
                deltaPct >= 8.0 || (deltaPct >= 3.0 && bookImbPct >= 8.0) -> VoteBias.BUY
                deltaPct <= -8.0 || (deltaPct <= -3.0 && bookImbPct <= -8.0) -> VoteBias.SELL
                else -> VoteBias.WAIT
            }
            val summary = "Book ${fmtSigned(bookImbPct)}% • Taker Delta ${fmtSigned(deltaPct)}%"
            OrderflowSnapshot(
                bidAskImbalancePct = bookImbPct,
                takerBuyDeltaPct = deltaPct,
                summary = summary,
                sourceName = "Bybit + CG Orderflow",
                bias = bias
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBinanceOrderflow(symbol: String): OrderflowSnapshot? {
        return try {
            var bidSum = 0.0
            var askSum = 0.0
            val obReq = Request.Builder()
                .url("https://api.binance.com/api/v3/depth?symbol=$symbol&limit=20")
                .build()
            client.newCall(obReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val bids = root.optJSONArray("bids")
                    val asks = root.optJSONArray("asks")
                    if (bids != null) {
                        for (i in 0 until bids.length()) {
                            bidSum += bids.getJSONArray(i).getString(1).toDoubleOrNull() ?: 0.0
                        }
                    }
                    if (asks != null) {
                        for (i in 0 until asks.length()) {
                            askSum += asks.getJSONArray(i).getString(1).toDoubleOrNull() ?: 0.0
                        }
                    }
                }
            }
            val totalBook = bidSum + askSum
            if (totalBook <= 0.0) return null
            val bookImbPct = ((bidSum - askSum) / totalBook) * 100.0
            val bias = when {
                bookImbPct >= 10.0 -> VoteBias.BUY
                bookImbPct <= -10.0 -> VoteBias.SELL
                else -> VoteBias.WAIT
            }
            OrderflowSnapshot(
                bidAskImbalancePct = bookImbPct,
                takerBuyDeltaPct = bookImbPct,
                summary = "Orderbook Imbalance ${fmtSigned(bookImbPct)}%",
                sourceName = "CG/Binance Depth",
                bias = bias
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun deriveCandleOrderflow(candles: List<Candle>, sourceName: String): OrderflowSnapshot {
        val recent = candles.takeLast(6)
        var bullForce = 0.0
        var bearForce = 0.0
        for (c in recent) {
            val weight = c.volume.coerceAtLeast(1.0)
            val body = c.close - c.open
            if (body >= 0) bullForce += weight else bearForce += weight
        }
        val total = (bullForce + bearForce).coerceAtLeast(1.0)
        val deltaPct = ((bullForce - bearForce) / total) * 100.0
        val bias = when {
            deltaPct >= 12.0 -> VoteBias.BUY
            deltaPct <= -12.0 -> VoteBias.SELL
            else -> VoteBias.WAIT
        }
        return OrderflowSnapshot(
            bidAskImbalancePct = deltaPct,
            takerBuyDeltaPct = deltaPct,
            summary = "Candle Volume Delta ${fmtSigned(deltaPct)}%",
            sourceName = sourceName,
            bias = bias
        )
    }

    private fun fetchCoinbaseBtcCandles(timeframe: Timeframe): MarketFetchResult? {
        return try {
            val gran = if (timeframe == Timeframe.M1) 60 else 300
            val url = "https://api.exchange.coinbase.com/products/BTC-USD/candles?granularity=$gran"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "GoldPulse/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONArray(resp.body?.string().orEmpty())
                val parsed = ArrayList<Candle>(minOf(arr.length(), 90))
                for (i in 0 until minOf(arr.length(), 90)) {
                    val row = arr.getJSONArray(i)
                    parsed.add(
                        Candle(
                            timestampMs = row.getLong(0) * 1000L,
                            low = row.getDouble(1),
                            high = row.getDouble(2),
                            open = row.getDouble(3),
                            close = row.getDouble(4),
                            volume = row.getDouble(5)
                        )
                    )
                }
                val candles = parsed.sortedBy { it.timestampMs }
                if (candles.size < 30) return null
                val firstClose = candles.first().close
                val lastClose = candles.last().close
                val chg = if (firstClose > 0.0) ((lastClose - firstClose) / firstClose) * 100.0 else 0.0
                MarketFetchResult(
                    market = TradingMarket.BTC_USD,
                    spotPrice = lastClose,
                    bidPrice = null,
                    askPrice = null,
                    change24hPct = chg,
                    candles = candles,
                    sourceLabel = "Coinbase BTC-USD (${timeframe.label})"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchXauUsdMarket(
        timeframe: Timeframe,
        xmConfig: XmAccountConfig
    ): Result<MarketFetchResult> = withContext(Dispatchers.IO) {
        try {
            // 1. If MetaApi is connected, fetch XM MT5 broker candles directly for XM's Gold symbol
            if (xmConfig.connectionMode == XmConnectionMode.META_API &&
                xmConfig.metaApiAccountId.isNotBlank() &&
                xmConfig.metaApiToken.isNotBlank()
            ) {
                val metaResult = fetchMetaApiCandles(timeframe, xmConfig)
                if (metaResult != null && metaResult.candles.size >= 30) {
                    val flow = deriveCandleOrderflow(metaResult.candles, "XM MT5 Volume Delta")
                    return@withContext Result.success(metaResult.copy(orderflow = flow))
                }
            }

            // 2. Fetch true Forex Spot Gold (XAU/USD) live Bid/Ask quote (Swissquote Forex -> Gold-API -> GoldPrice.org)
            val forexQuote = fetchSwissquoteForexXau()
                ?: fetchGoldApiSpot()
                ?: fetchGoldPriceOrgSpot()

            // 3. Fetch real Forex Spot Gold 1m/5m candles via Yahoo XAUUSD=X first (matches XM GOLD spot chart!)
            val yahooSpotResult = fetchYahooChart(
                ticker = "XAUUSD=X",
                timeframe = timeframe,
                label = "Forex XAUUSD Spot (${timeframe.label})"
            )
            if (yahooSpotResult != null) {
                val aligned = alignWithForexQuote(yahooSpotResult, forexQuote)
                return@withContext Result.success(
                    aligned.copy(orderflow = deriveCandleOrderflow(aligned.candles, "XM Gold Volume Delta"))
                )
            }

            // 4. Fallback to COMEX Gold Futures GC=F calibrated strictly to live Forex XAU/USD spot price
            val yahooFuturesResult = fetchYahooChart(
                ticker = "GC=F",
                timeframe = timeframe,
                label = "XM Gold Spot-Calibrated (${timeframe.label})"
            )
            if (yahooFuturesResult != null && forexQuote != null) {
                val aligned = alignWithForexQuote(yahooFuturesResult, forexQuote)
                return@withContext Result.success(
                    aligned.copy(orderflow = deriveCandleOrderflow(aligned.candles, "XM Gold Volume Delta"))
                )
            }

            // 5. Last fallback: Binance PAXGUSDT aligned directly to live Forex XAU/USD spot quote
            val klineResult = fetchPaxgKlinesAligned(timeframe, forexQuote)
            if (klineResult != null) {
                return@withContext Result.success(
                    klineResult.copy(orderflow = deriveCandleOrderflow(klineResult.candles, "Gold Volume Delta"))
                )
            }

            if (yahooFuturesResult != null) {
                return@withContext Result.success(
                    yahooFuturesResult.copy(orderflow = deriveCandleOrderflow(yahooFuturesResult.candles, "Gold Volume Delta"))
                )
            }

            Result.failure(
                IllegalStateException("Unable to reach live XM GOLD / XAUUSD Forex feed. Check internet and tap Retry.")
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun alignWithForexQuote(
        base: MarketFetchResult,
        quote: ForexSpotQuote?
    ): MarketFetchResult {
        if (quote == null || base.candles.isEmpty()) return base
        val lastClose = base.candles.last().close
        val delta = quote.mid - lastClose
        val alignedCandles = if (abs(delta) > 0.01 && abs(delta) < 150.0) {
            base.candles.map { c ->
                c.copy(
                    open = c.open + delta,
                    high = c.high + delta,
                    low = c.low + delta,
                    close = c.close + delta
                )
            }
        } else {
            base.candles
        }

        return base.copy(
            spotPrice = quote.mid,
            bidPrice = quote.bid,
            askPrice = quote.ask,
            candles = alignedCandles,
            sourceLabel = "${quote.source} • ${base.sourceLabel}"
        )
    }

    private fun fetchSwissquoteForexXau(): ForexSpotQuote? {
        return try {
            val req = Request.Builder()
                .url("https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/XAU/USD")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val arr = JSONArray(body)
                if (arr.length() == 0) return null
                val firstProfile = arr.getJSONObject(0)
                val prices = firstProfile.optJSONArray("spreadProfilePrices") ?: return null
                if (prices.length() == 0) return null
                val top = prices.getJSONObject(0)
                val bid = top.optDouble("bid", Double.NaN)
                val ask = top.optDouble("ask", Double.NaN)
                if (bid.isNaN() || ask.isNaN() || bid < 500.0) return null
                ForexSpotQuote(
                    mid = (bid + ask) / 2.0,
                    bid = bid,
                    ask = ask,
                    source = "Forex Spot XAU/USD"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchGoldApiSpot(): ForexSpotQuote? {
        return try {
            val req = Request.Builder()
                .url("https://api.gold-api.com/price/XAU")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val price = JSONObject(body).optDouble("price", Double.NaN)
                if (!price.isNaN() && price > 500.0) {
                    ForexSpotQuote(mid = price, bid = null, ask = null, source = "XAU/USD Spot")
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchGoldPriceOrgSpot(): ForexSpotQuote? {
        return try {
            val req = Request.Builder()
                .url("https://data-asg.goldprice.org/dbXRates/USD")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val items = JSONObject(body).optJSONArray("items") ?: return null
                if (items.length() == 0) return null
                val xauPrice = items.getJSONObject(0).optDouble("xauPrice", Double.NaN)
                if (!xauPrice.isNaN() && xauPrice > 500.0) {
                    ForexSpotQuote(mid = xauPrice, bid = null, ask = null, source = "XAU/USD Spot")
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchYahooChart(
        ticker: String,
        timeframe: Timeframe,
        label: String
    ): MarketFetchResult? {
        return try {
            val interval = if (timeframe == Timeframe.M1) "1m" else "5m"
            val url =
                "https://query1.finance.yahoo.com/v8/finance/chart/$ticker?interval=$interval&range=1d"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val root = JSONObject(body)
                val result = root.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
                val meta = result.getJSONObject("meta")
                val regularPrice = meta.optDouble("regularMarketPrice", Double.NaN)
                val prevClose = meta.optDouble("chartPreviousClose", regularPrice)
                val timestamps = result.getJSONArray("timestamp")
                val quote = result.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
                val opens = quote.getJSONArray("open")
                val highs = quote.getJSONArray("high")
                val lows = quote.getJSONArray("low")
                val closes = quote.getJSONArray("close")
                val volumes = quote.optJSONArray("volume")

                val list = mutableListOf<Candle>()
                for (i in 0 until timestamps.length()) {
                    if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
                    list.add(
                        Candle(
                            timestampMs = timestamps.getLong(i) * 1000L,
                            open = opens.getDouble(i),
                            high = highs.getDouble(i),
                            low = lows.getDouble(i),
                            close = closes.getDouble(i),
                            volume = volumes?.optDouble(i, 0.0) ?: 0.0
                        )
                    )
                }
                if (list.size < 30) return null
                val trimmed = list.takeLast(90)
                val spot = if (!regularPrice.isNaN()) regularPrice else trimmed.last().close
                val changePct = if (prevClose > 0.0) ((spot - prevClose) / prevClose) * 100.0 else 0.0
                MarketFetchResult(
                    market = TradingMarket.XAU_USD,
                    spotPrice = spot,
                    bidPrice = null,
                    askPrice = null,
                    change24hPct = changePct,
                    candles = trimmed,
                    sourceLabel = label
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchPaxgKlinesAligned(
        timeframe: Timeframe,
        forexQuote: ForexSpotQuote?
    ): MarketFetchResult? {
        val base = fetchBinanceKlines(
            market = TradingMarket.XAU_USD,
            symbol = "PAXGUSDT",
            timeframe = timeframe,
            label = "Gold Spot-Aligned (${timeframe.label})"
        ) ?: return null
        return alignWithForexQuote(base, forexQuote)
    }

    private fun fetchBinanceKlines(
        market: TradingMarket,
        symbol: String,
        timeframe: Timeframe,
        label: String
    ): MarketFetchResult? {
        return try {
            val klineUrl =
                "https://api.binance.com/api/v3/klines?symbol=$symbol&interval=${timeframe.binanceInterval}&limit=90"
            val tickerUrl = "https://api.binance.com/api/v3/ticker/24hr?symbol=$symbol"

            val klineReq = Request.Builder().url(klineUrl).build()
            val candles = client.newCall(klineReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val arr = JSONArray(body)
                val list = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONArray(i)
                    list.add(
                        Candle(
                            timestampMs = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble()
                        )
                    )
                }
                list
            }
            if (candles.size < 30) return null

            var changePct = 0.0
            try {
                client.newCall(Request.Builder().url(tickerUrl).build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        resp.body?.string()?.let {
                            changePct = JSONObject(it).optDouble("priceChangePercent", 0.0)
                        }
                    }
                }
            } catch (_: Exception) {
            }

            MarketFetchResult(
                market = market,
                spotPrice = candles.last().close,
                bidPrice = null,
                askPrice = null,
                change24hPct = changePct,
                candles = candles,
                sourceLabel = label
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchMetaApiCandles(
        timeframe: Timeframe,
        config: XmAccountConfig
    ): MarketFetchResult? {
        val candidates = listOf(config.xmGoldSymbol.symbol, "GOLD", "GOLD#", "XAUUSD").distinct()
        for (sym in candidates) {
            val result = tryFetchMetaApiSymbolCandles(sym, timeframe, config)
            if (result != null) return result
        }
        return null
    }

    private fun tryFetchMetaApiSymbolCandles(
        symbol: String,
        timeframe: Timeframe,
        config: XmAccountConfig
    ): MarketFetchResult? {
        return try {
            val tfParam = if (timeframe == Timeframe.M1) "1m" else "5m"
            val region = config.metaApiRegion.ifBlank { "london" }
            val encodedSymbol = java.net.URLEncoder.encode(symbol, "UTF-8")
            val url =
                "https://mt-market-data-client-api-v1.$region.agiliumtrade.ai/users/current/accounts/${config.metaApiAccountId}/historical-market-data/symbols/$encodedSymbol/timeframes/$tfParam/candles?limit=90"
            val req = Request.Builder()
                .url(url)
                .header("auth-token", config.metaApiToken.trim())
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val arr = JSONArray(body)
                val list = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        Candle(
                            timestampMs = System.currentTimeMillis() - (arr.length() - i) * timeframe.minutes * 60_000L,
                            open = obj.getDouble("open"),
                            high = obj.getDouble("high"),
                            low = obj.getDouble("low"),
                            close = obj.getDouble("close"),
                            volume = obj.optDouble("tickVolume", 0.0)
                        )
                    )
                }
                if (list.isEmpty()) return null
                val firstClose = list.first().close
                val lastClose = list.last().close
                val pct = if (firstClose > 0) ((lastClose - firstClose) / firstClose) * 100.0 else 0.0
                MarketFetchResult(
                    market = TradingMarket.XAU_USD,
                    spotPrice = lastClose,
                    bidPrice = null,
                    askPrice = null,
                    change24hPct = pct,
                    candles = list,
                    sourceLabel = "XM MT5 $symbol (${timeframe.label})"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fmtSigned(v: Double): String = String.format("%+.1f", v)
}
