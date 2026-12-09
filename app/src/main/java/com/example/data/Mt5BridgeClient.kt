package com.example.data

import com.example.model.ConnectionState
import com.example.model.TradeDirection
import com.example.model.XmAccountConfig
import com.example.model.XmConnectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BrokerOrderResult(
    val ticketId: String,
    val executedPrice: Double,
    val message: String
)

class Mt5BridgeClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun connectAccount(config: XmAccountConfig): ConnectionState = withContext(Dispatchers.IO) {
        if (config.capitalUsd < 15.0) {
            return@withContext ConnectionState.Error(
                "Minimum \$15.00 capital is required to safely run XAUUSD 0.01 lot scalps."
            )
        }

        when (config.connectionMode) {
            XmConnectionMode.DEMO_SANDBOX -> {
                val loginDisplay = config.mt5Login.ifBlank { "XM-DEMO-LIVE" }
                ConnectionState.Connected(
                    balanceUsd = config.capitalUsd,
                    equityUsd = config.capitalUsd,
                    freeMarginUsd = config.capitalUsd,
                    leverage = "1:1000",
                    serverName = "${config.server} ($loginDisplay)",
                    modeLabel = "XM Demo Sandbox • Live Market"
                )
            }

            XmConnectionMode.META_API -> {
                if (config.metaApiAccountId.isBlank() || config.metaApiToken.isBlank()) {
                    return@withContext ConnectionState.Error(
                        "Enter both MetaApi Account ID and Auth Token to connect your XM MT5 account."
                    )
                }
                connectViaMetaApi(config)
            }

            XmConnectionMode.CUSTOM_BRIDGE -> {
                val url = config.customBridgeUrl.trim().trimEnd('/')
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return@withContext ConnectionState.Error(
                        "Enter a valid http:// or https:// MT5 Bridge EA URL."
                    )
                }
                connectViaCustomBridge(url, config)
            }
        }
    }

    private fun connectViaMetaApi(config: XmAccountConfig): ConnectionState {
        return try {
            val region = config.metaApiRegion.ifBlank { "london" }
            val url =
                "https://mt-client-api-v1.$region.agiliumtrade.ai/users/current/accounts/${config.metaApiAccountId.trim()}/account-information"
            val req = Request.Builder()
                .url(url)
                .header("auth-token", config.metaApiToken.trim())
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return ConnectionState.Error("MetaApi error (${resp.code}): Check Account ID, Token, and Region.")
                }
                val json = JSONObject(body)
                val balance = json.optDouble("balance", config.capitalUsd)
                val equity = json.optDouble("equity", balance)
                val freeMargin = json.optDouble("freeMargin", equity)
                val leverageNum = json.optInt("leverage", 888)
                val server = json.optString("server", config.server)
                ConnectionState.Connected(
                    balanceUsd = balance,
                    equityUsd = equity,
                    freeMarginUsd = freeMargin,
                    leverage = "1:$leverageNum",
                    serverName = server,
                    modeLabel = "XM MT5 Live via MetaApi"
                )
            }
        } catch (e: Exception) {
            ConnectionState.Error("MetaApi connection failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    private fun connectViaCustomBridge(baseUrl: String, config: XmAccountConfig): ConnectionState {
        return try {
            val req = Request.Builder()
                .url("$baseUrl/status")
                .header("Accept", "application/json")
                .apply {
                    if (config.mt5Login.isNotBlank()) header("X-MT5-Login", config.mt5Login.trim())
                    if (config.mt5Password.isNotBlank()) header("X-MT5-Password", config.mt5Password)
                    header("X-MT5-Server", config.server)
                }
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return ConnectionState.Error("Bridge returned HTTP ${resp.code}. Verify EA bridge is running.")
                }
                val body = resp.body?.string().orEmpty()
                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                val balance = json.optDouble("balance", config.capitalUsd)
                val equity = json.optDouble("equity", balance)
                val freeMargin = json.optDouble("freeMargin", equity)
                val server = json.optString("server", config.server)
                ConnectionState.Connected(
                    balanceUsd = balance,
                    equityUsd = equity,
                    freeMarginUsd = freeMargin,
                    leverage = json.optString("leverage", "1:1000"),
                    serverName = server,
                    modeLabel = "XM MT5 EA Bridge Connected"
                )
            }
        } catch (e: Exception) {
            ConnectionState.Error("Bridge unreachable: ${e.localizedMessage ?: "Connection failed"}")
        }
    }

    suspend fun placeXauOrder(
        config: XmAccountConfig,
        direction: TradeDirection,
        lotSize: Double,
        entryPrice: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): Result<BrokerOrderResult> = withContext(Dispatchers.IO) {
        when (config.connectionMode) {
            XmConnectionMode.DEMO_SANDBOX -> {
                val ticket = "XM-SIM-${System.currentTimeMillis().toString().takeLast(6)}"
                Result.success(
                    BrokerOrderResult(
                        ticketId = ticket,
                        executedPrice = entryPrice,
                        message = "Filled on XM Demo Sandbox ($ticket)"
                    )
                )
            }

            XmConnectionMode.META_API -> {
                try {
                    val region = config.metaApiRegion.ifBlank { "london" }
                    val url =
                        "https://mt-client-api-v1.$region.agiliumtrade.ai/users/current/accounts/${config.metaApiAccountId.trim()}/trade"
                    val actionType = if (direction == TradeDirection.BUY) "ORDER_TYPE_BUY" else "ORDER_TYPE_SELL"
                    val payload = JSONObject().apply {
                        put("actionType", actionType)
                        put("symbol", config.xmGoldSymbol.symbol)
                        put("volume", lotSize)
                        put("stopLoss", (stopLoss * 100).toLong() / 100.0)
                        put("takeProfit", (takeProfit * 100).toLong() / 100.0)
                        put("comment", comment.take(28))
                    }
                    val req = Request.Builder()
                        .url(url)
                        .header("auth-token", config.metaApiToken.trim())
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException("MetaApi order rejected (${resp.code}): $body")
                            )
                        }
                        val json = JSONObject(body)
                        val orderId = json.optString("orderId", "MT5-${System.currentTimeMillis().toString().takeLast(6)}")
                        Result.success(
                            BrokerOrderResult(
                                ticketId = orderId,
                                executedPrice = entryPrice,
                                message = "Executed on XM MT5 ($orderId)"
                            )
                        )
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }

            XmConnectionMode.CUSTOM_BRIDGE -> {
                try {
                    val baseUrl = config.customBridgeUrl.trim().trimEnd('/')
                    val payload = JSONObject().apply {
                        put("login", config.mt5Login)
                        if (config.mt5Password.isNotBlank()) put("password", config.mt5Password)
                        put("server", config.server)
                        put("symbol", config.xmGoldSymbol.symbol)
                        put("side", direction.label)
                        put("volume", lotSize)
                        put("sl", (stopLoss * 100).toLong() / 100.0)
                        put("tp", (takeProfit * 100).toLong() / 100.0)
                        put("comment", comment)
                    }
                    val req = Request.Builder()
                        .url("$baseUrl/trade")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException("MT5 Bridge rejected (${resp.code}): $body")
                            )
                        }
                        val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                        val ticket = json.optString("ticket", "EA-${System.currentTimeMillis().toString().takeLast(6)}")
                        Result.success(
                            BrokerOrderResult(
                                ticketId = ticket,
                                executedPrice = entryPrice,
                                message = "Sent to XM MT5 Bridge ($ticket)"
                            )
                        )
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }
    }

    companion object {
        val XM_SERVERS = listOf(
            "XMGlobal-MT5",
            "XMGlobal-MT5 2",
            "XMGlobal-MT5 3",
            "XMGlobal-MT5 4",
            "XMGlobal-Demo",
            "XMGlobal-Demo 2"
        )

        val META_API_REGIONS = listOf("london", "new-york", "singapore", "vint-hill")

        const val MQL5_BRIDGE_GUIDE = """// GoldPulse XM MT5 Bridge Guide:
1. Open XM MT5 Terminal (Demo or Real) on PC/VPS.
2. Add your XM MT5 account to MetaApi.cloud (supports XMGlobal MT5) OR run a local REST EA bridge.
3. Paste your MetaApi Account ID + Token in the MetaApi tab above.
4. XM names Gold as 'GOLD' (Standard), 'GOLD#' (Ultra Low), or 'GOLDmicro' (Micro) — select your matching XM Gold symbol above and enable Algo Trading."""
    }
}
