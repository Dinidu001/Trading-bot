package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.Timeframe
import com.example.model.TradingMarket
import com.example.ui.theme.LocalGoldPulseColors
import java.net.URLEncoder

private data class TvChartFeed(val label: String, val tvSymbol: String)

private val GOLD_FEEDS = listOf(
    TvChartFeed("Spot XAUUSD", "FOREXCOM:XAUUSD"),
    TvChartFeed("Global GOLD", "TVC:GOLD"),
    TvChartFeed("OANDA Gold", "OANDA:XAUUSD")
)

private val BTC_FEEDS = listOf(
    TvChartFeed("Bybit BTCUSDT", "BYBIT:BTCUSDT.P"),
    TvChartFeed("Spot BTCUSDT", "BINANCE:BTCUSDT"),
    TvChartFeed("Coinbase BTC", "COINBASE:BTCUSD")
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TradingViewWebChart(
    timeframe: Timeframe,
    market: TradingMarket = TradingMarket.XAU_USD,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val isDark = pulseColors.isDark
    val availableFeeds = if (market == TradingMarket.BTC_USD) BTC_FEEDS else GOLD_FEEDS
    var selectedFeed by remember(market) { mutableStateOf(availableFeeds.first()) }
    var isLoading by remember { mutableStateOf(true) }
    var renderCrashed by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val chartKey = "${selectedFeed.tvSymbol}_${timeframe.tvInterval}_${isDark}_$reloadNonce"
    val tvUrl = remember(selectedFeed, timeframe, isDark) {
        val tvTheme = if (isDark) "dark" else "light"
        val encodedSym = URLEncoder.encode(selectedFeed.tvSymbol, "UTF-8")
        "https://s.tradingview.com/widgetembed/" +
            "?frameElementId=tv_chart" +
            "&symbol=$encodedSym" +
            "&interval=${timeframe.tvInterval}" +
            "&hidesidetoolbar=1" +
            "&symboledit=0" +
            "&saveimage=0" +
            "&theme=$tvTheme" +
            "&style=1" +
            "&timezone=Asia%2FColombo" +
            "&locale=en"
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            availableFeeds.forEach { feed ->
                val active = feed == selectedFeed
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (selectedFeed != feed) {
                                selectedFeed = feed
                                isLoading = true
                            }
                        },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = feed.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) pulseColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        ) {
            if (renderCrashed) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TradingView renderer paused by device memory.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            renderCrashed = false
                            isLoading = true
                            reloadNonce++
                        }
                    ) {
                        Text("Reload TradingView")
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    renderCrashed = true
                                    isLoading = false
                                    view?.let {
                                        (it.parent as? ViewGroup)?.removeView(it)
                                        it.destroy()
                                    }
                                    return true
                                }
                            }
                            tag = chartKey
                            loadUrl(tvUrl)
                        }
                    },
                    update = { webView ->
                        if (webView.tag != chartKey) {
                            webView.tag = chartKey
                            isLoading = true
                            webView.loadUrl(tvUrl)
                        }
                    },
                    onRelease = { webView ->
                        webView.stopLoading()
                        webView.loadUrl("about:blank")
                        webView.destroy()
                    }
                )

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = pulseColors.gold
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CgOrderflowWebChart(
    timeframe: Timeframe,
    market: TradingMarket = TradingMarket.BTC_USD,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val targetSymbol = if (market == TradingMarket.BTC_USD) "BTCUSDT" else "PAXGUSDT"
    val targetTf = if (timeframe == Timeframe.M5) "5m" else "1m"

    var isLoading by remember { mutableStateOf(true) }
    var renderCrashed by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    val pageKey = "${targetSymbol}_${targetTf}_$reloadNonce"

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = pulseColors.goldContainer
            ) {
                Text(
                    text = "CGTrading.lk ATAS Orderflow • $targetSymbol ($targetTf)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = pulseColors.gold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        runCatching { uriHandler.openUri("https://cgtrading.lk/") }
                    },
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Text(
                    text = "Open Full Site",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = pulseColors.appleBlue,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        ) {
            if (renderCrashed) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "CGTrading Orderflow renderer paused by device memory.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            renderCrashed = false
                            isLoading = true
                            reloadNonce++
                        }
                    ) {
                        Text("Reload CG Orderflow")
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    val syncJs = """
                                        (function() {
                                            try {
                                                var sym = document.getElementById('symbol-input');
                                                if (sym && sym.value !== '$targetSymbol') {
                                                    sym.value = '$targetSymbol';
                                                    sym.dispatchEvent(new Event('change', { bubbles: true }));
                                                }
                                                var tf = document.getElementById('tf-select');
                                                if (tf && tf.value !== '$targetTf') {
                                                    tf.value = '$targetTf';
                                                    tf.dispatchEvent(new Event('change', { bubbles: true }));
                                                }
                                            } catch(e) {}
                                        })();
                                    """.trimIndent()
                                    view?.evaluateJavascript(syncJs, null)
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    renderCrashed = true
                                    isLoading = false
                                    view?.let {
                                        (it.parent as? ViewGroup)?.removeView(it)
                                        it.destroy()
                                    }
                                    return true
                                }
                            }
                            tag = pageKey
                            loadUrl("https://cgtrading.lk/")
                        }
                    },
                    update = { webView ->
                        if (webView.tag != pageKey) {
                            webView.tag = pageKey
                            val syncJs = """
                                (function() {
                                    try {
                                        var sym = document.getElementById('symbol-input');
                                        if (sym && sym.value !== '$targetSymbol') {
                                            sym.value = '$targetSymbol';
                                            sym.dispatchEvent(new Event('change', { bubbles: true }));
                                        }
                                        var tf = document.getElementById('tf-select');
                                        if (tf && tf.value !== '$targetTf') {
                                            tf.value = '$targetTf';
                                            tf.dispatchEvent(new Event('change', { bubbles: true }));
                                        }
                                    } catch(e) {}
                                })();
                            """.trimIndent()
                            webView.evaluateJavascript(syncJs, null)
                        }
                    },
                    onRelease = { webView ->
                        webView.stopLoading()
                        webView.loadUrl("about:blank")
                        webView.destroy()
                    }
                )

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = pulseColors.gold
                    )
                }
            }
        }
    }
}

