package com.example.data

import com.example.model.BybitAccountConfig
import com.example.model.BybitEnvironment
import com.example.model.ConnectionState
import com.example.model.TradeDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class BybitBridgeClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val recvWindow = "10000"

    private fun fetchBybitServerTimestampMs(baseUrl: String): String {
        return try {
            val req = Request.Builder()
                .url("$baseUrl/v5/market/time")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val timeMs = root.optLong("time", 0L)
                    if (timeMs > 1_600_000_000_000L) {
                        return timeMs.toString()
                    }
                }
            }
            System.currentTimeMillis().toString()
        } catch (_: Exception) {
            System.currentTimeMillis().toString()
        }
    }

    private fun fetchLiveBtcTickerPrice(baseUrl: String, symbol: String): Double? {
        return try {
            val req = Request.Builder()
                .url("$baseUrl/v5/market/tickers?category=linear&symbol=$symbol")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.optInt("retCode", -1) != 0) return null
                val arr = root.optJSONObject("result")?.optJSONArray("list") ?: return null
                if (arr.length() == 0) return null
                arr.getJSONObject(0).optString("lastPrice").toDoubleOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun connectAccount(config: BybitAccountConfig): ConnectionState = withContext(Dispatchers.IO) {
        if (config.capitalUsd < 15.0) {
            return@withContext ConnectionState.Error(
                "Minimum \$15.00 USDT capital is required to safely run BTC/USD 0.001 BTC scalps."
            )
        }

        val symbol = config.symbol.ifBlank { "BTCUSDT" }
        if (config.environment == BybitEnvironment.DEMO_SANDBOX) {
            val livePrice = fetchLiveBtcTickerPrice("https://api.bybit.com", symbol)
            val priceSuffix = livePrice?.let { " • BTC $${String.format("%.1f", it)}" } ?: ""
            return@withContext ConnectionState.Connected(
                balanceUsd = config.capitalUsd,
                equityUsd = config.capitalUsd,
                freeMarginUsd = config.capitalUsd,
                leverage = "${config.leverage}x",
                serverName = "Bybit Demo Unified ($symbol$priceSuffix)",
                modeLabel = "Bybit Demo Sandbox • Live BTC"
            )
        }

        if (config.apiKey.isBlank() || config.apiSecret.isBlank()) {
            return@withContext ConnectionState.Error(
                "Enter both Bybit API Key and API Secret to connect ${config.environment.title}."
            )
        }

        val baseUrl = config.environment.baseUrl
        val serverTimestamp = fetchBybitServerTimestampMs(baseUrl)
        val accountTypes = listOf("UNIFIED", "CONTRACT", "SPOT")
        var lastErrorMsg = "Unable to verify Bybit wallet."

        for (accType in accountTypes) {
            try {
                val queryString = "accountType=$accType"
                val sign = hmacSha256(
                    secret = config.apiSecret.trim(),
                    payload = "$serverTimestamp${config.apiKey.trim()}$recvWindow$queryString"
                )

                val req = Request.Builder()
                    .url("$baseUrl/v5/account/wallet-balance?$queryString")
                    .header("X-BAPI-API-KEY", config.apiKey.trim())
                    .header("X-BAPI-TIMESTAMP", serverTimestamp)
                    .header("X-BAPI-RECV-WINDOW", recvWindow)
                    .header("X-BAPI-SIGN", sign)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        lastErrorMsg = "Bybit HTTP ${resp.code}: Verify API key, IP whitelist & environment (${config.environment.badge})."
                        return@use
                    }
                    val root = JSONObject(body)
                    val retCode = root.optInt("retCode", -1)
                    if (retCode != 0) {
                        lastErrorMsg = "Bybit ($retCode): ${root.optString("retMsg")}"
                        return@use
                    }
                    val walletList = root.optJSONObject("result")?.optJSONArray("list")
                    val wallet = if (walletList != null && walletList.length() > 0) walletList.getJSONObject(0) else null
                    val equity = wallet?.optString("totalEquity")?.toDoubleOrNull() ?: config.capitalUsd
                    val balance = wallet?.optString("totalWalletBalance")?.toDoubleOrNull() ?: equity
                    val freeMargin = wallet?.optString("totalAvailableBalance")?.toDoubleOrNull() ?: equity

                    return@withContext ConnectionState.Connected(
                        balanceUsd = if (balance > 0.0) balance else config.capitalUsd,
                        equityUsd = if (equity > 0.0) equity else config.capitalUsd,
                        freeMarginUsd = if (freeMargin > 0.0) freeMargin else config.capitalUsd,
                        leverage = "${config.leverage}x",
                        serverName = "Bybit ${config.environment.badge} ($symbol • $accType)",
                        modeLabel = "Bybit ${config.environment.badge} Connected"
                    )
                }
            } catch (e: Exception) {
                lastErrorMsg = "Bybit connection failed: ${e.localizedMessage ?: "Network error"}"
            }
        }

        ConnectionState.Error(lastErrorMsg)
    }

    suspend fun placeBtcOrder(
        config: BybitAccountConfig,
        direction: TradeDirection,
        qtyBtc: Double,
        entryPrice: Double,
        stopLoss: Double,
        takeProfit: Double
    ): Result<BrokerOrderResult> = withContext(Dispatchers.IO) {
        if (config.environment == BybitEnvironment.DEMO_SANDBOX) {
            val ticket = "BYB-SIM-${System.currentTimeMillis().toString().takeLast(6)}"
            return@withContext Result.success(
                BrokerOrderResult(
                    ticketId = ticket,
                    executedPrice = entryPrice,
                    message = "Filled on Bybit Demo Sandbox ($ticket)"
                )
            )
        }

        try {
            val baseUrl = config.environment.baseUrl
            val timestamp = fetchBybitServerTimestampMs(baseUrl)
            val payload = JSONObject().apply {
                put("category", "linear")
                put("symbol", config.symbol.ifBlank { "BTCUSDT" })
                put("side", if (direction == TradeDirection.BUY) "Buy" else "Sell")
                put("orderType", "Market")
                put("qty", String.format("%.3f", qtyBtc))
                put("takeProfit", String.format("%.2f", takeProfit))
                put("stopLoss", String.format("%.2f", stopLoss))
                put("tpslMode", "Full")
                put("positionIdx", 0)
            }.toString()

            val sign = hmacSha256(
                secret = config.apiSecret.trim(),
                payload = "$timestamp${config.apiKey.trim()}$recvWindow$payload"
            )

            val req = Request.Builder()
                .url("$baseUrl/v5/order/create")
                .header("X-BAPI-API-KEY", config.apiKey.trim())
                .header("X-BAPI-TIMESTAMP", timestamp)
                .header("X-BAPI-RECV-WINDOW", recvWindow)
                .header("X-BAPI-SIGN", sign)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Bybit HTTP ${resp.code}: $body")
                    )
                }
                val root = JSONObject(body)
                if (root.optInt("retCode", -1) != 0) {
                    return@withContext Result.failure(
                        IllegalStateException("Bybit order rejected: ${root.optString("retMsg")}")
                    )
                }
                val orderId = root.optJSONObject("result")?.optString("orderId")
                    ?.takeIf { it.isNotBlank() }
                    ?: "BYB-${System.currentTimeMillis().toString().takeLast(6)}"
                Result.success(
                    BrokerOrderResult(
                        ticketId = orderId,
                        executedPrice = entryPrice,
                        message = "Executed on Bybit ($orderId)"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun hmacSha256(secret: String, payload: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val BYBIT_SETUP_GUIDE = """// GoldPulse Bybit Unified & Demo Trading Guide:
1. For instant live BTC/USD signals & test fills, use Bybit Demo Sandbox (no key needed).
2. For real/demo API keys: open Bybit -> API Management -> Create System-generated Key.
3. Choose 'Bybit Demo API Key' for Demo Trading keys or 'Bybit Unified Live API' for Mainnet.
4. Enable 'Contract - Orders & Positions' (Read-Write) & ensure >= $15 USDT in Unified Wallet."""
    }
}
