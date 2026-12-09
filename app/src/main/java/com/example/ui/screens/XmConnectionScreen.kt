package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.BybitBridgeClient
import com.example.data.Mt5BridgeClient
import com.example.model.BrokerType
import com.example.model.BybitAccountConfig
import com.example.model.BybitEnvironment
import com.example.model.ConnectionState
import com.example.model.TradingMarket
import com.example.model.XmAccountConfig
import com.example.model.XmAccountType
import com.example.model.XmConnectionMode
import com.example.model.XmGoldSymbol
import com.example.ui.TradingUiState
import com.example.ui.components.AppleCard
import com.example.ui.components.AppleSegmentedControl
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.MonoPriceStyle

@Composable
fun XmConnectionScreen(
    uiState: TradingUiState,
    onConnectXm: (XmAccountConfig) -> Unit,
    onConnectBybit: (BybitAccountConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedBroker by remember {
        mutableStateOf(
            if (uiState.selectedMarket == TradingMarket.BTC_USD) BrokerType.BYBIT else BrokerType.XM_MT5
        )
    }

    LaunchedEffect(uiState.selectedMarket) {
        selectedBroker = if (uiState.selectedMarket == TradingMarket.BTC_USD) BrokerType.BYBIT else BrokerType.XM_MT5
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            AppleCard {
                Text(
                    text = "Select Broker Connection",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                AppleSegmentedControl(
                    items = BrokerType.entries,
                    selectedItem = selectedBroker,
                    labelFor = {
                        when (it) {
                            BrokerType.XM_MT5 -> "XM MT5 (Gold)"
                            BrokerType.BYBIT -> "Bybit (BTC/USD)"
                        }
                    },
                    onSelect = { selectedBroker = it },
                    testTagPrefix = "broker_tab"
                )
            }
        }

        if (selectedBroker == BrokerType.XM_MT5) {
            item {
                XmAccountSection(
                    uiState = uiState,
                    onConnectXm = onConnectXm
                )
            }
        } else {
            item {
                BybitAccountSection(
                    uiState = uiState,
                    onConnectBybit = onConnectBybit
                )
            }
        }
    }
}

@Composable
private fun XmAccountSection(
    uiState: TradingUiState,
    onConnectXm: (XmAccountConfig) -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    val context = LocalContext.current

    var accountType by remember(uiState.xmConfig.accountType) { mutableStateOf(uiState.xmConfig.accountType) }
    var connectionMode by remember(uiState.xmConfig.connectionMode) { mutableStateOf(uiState.xmConfig.connectionMode) }
    var server by remember(uiState.xmConfig.server) { mutableStateOf(uiState.xmConfig.server) }
    var xmGoldSymbol by remember(uiState.xmConfig.xmGoldSymbol) { mutableStateOf(uiState.xmConfig.xmGoldSymbol) }
    var mt5Login by remember(uiState.xmConfig.mt5Login) { mutableStateOf(uiState.xmConfig.mt5Login) }
    var mt5Password by remember(uiState.xmConfig.mt5Password) { mutableStateOf(uiState.xmConfig.mt5Password) }
    var capitalInput by remember(uiState.xmConfig.capitalUsd) {
        mutableStateOf(String.format("%.2f", uiState.xmConfig.capitalUsd))
    }
    var metaApiAccountId by remember(uiState.xmConfig.metaApiAccountId) { mutableStateOf(uiState.xmConfig.metaApiAccountId) }
    var metaApiToken by remember(uiState.xmConfig.metaApiToken) { mutableStateOf(uiState.xmConfig.metaApiToken) }
    var metaApiRegion by remember(uiState.xmConfig.metaApiRegion) { mutableStateOf(uiState.xmConfig.metaApiRegion) }
    var customBridgeUrl by remember(uiState.xmConfig.customBridgeUrl) { mutableStateOf(uiState.xmConfig.customBridgeUrl) }

    var showServerMenu by remember { mutableStateOf(false) }
    var showRegionMenu by remember { mutableStateOf(false) }
    var guideCopied by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppleCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pulseColors.goldContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "XM MT5 Account",
                            tint = pulseColors.gold,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "XM MT5 Account Hub",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "XAU/USD • \$15+ Minimum Capital",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ConnectionStatusPill(connectionState = uiState.xmConnectionState, brokerName = "XM MT5")
            }

            Spacer(modifier = Modifier.height(12.dp))
            ConnectionDetailsBox(connectionState = uiState.xmConnectionState)
        }

        AppleCard {
            Text(
                text = "1. XM Connection Method",
                style = MaterialTheme.typography.labelLarge,
                color = pulseColors.gold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                XmConnectionMode.entries.forEach { mode ->
                    val selected = connectionMode == mode
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { connectionMode = mode }
                            .testTag("xm_mode_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (selected) BorderStroke(1.dp, pulseColors.gold) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    text = mode.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pulseColors.gold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "2. XM MT5 Account Details",
                style = MaterialTheme.typography.labelLarge,
                color = pulseColors.gold
            )
            Spacer(modifier = Modifier.height(8.dp))

            AppleSegmentedControl(
                items = XmAccountType.entries,
                selectedItem = accountType,
                labelFor = { "${it.label} Account" },
                onSelect = {
                    accountType = it
                    if (it == XmAccountType.DEMO && !server.contains("Demo")) {
                        server = "XMGlobal-Demo"
                    } else if (it == XmAccountType.REAL && server.contains("Demo")) {
                        server = "XMGlobal-MT5 3"
                    }
                },
                testTagPrefix = "xm_account_type"
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showServerMenu = true }
                    .testTag("xm_server_selector"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, pulseColors.cardBorder),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("XM Broker Server", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(server, style = MaterialTheme.typography.bodyLarge)
                    }
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Select XM server")
                }
                DropdownMenu(expanded = showServerMenu, onDismissRequest = { showServerMenu = false }) {
                    Mt5BridgeClient.XM_SERVERS.forEach { srv ->
                        DropdownMenuItem(text = { Text(srv) }, onClick = { server = srv; showServerMenu = false })
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("XM Gold Symbol (Market Watch)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                XmGoldSymbol.entries.forEach { sym ->
                    val active = xmGoldSymbol == sym
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { xmGoldSymbol = sym }
                            .testTag("xm_symbol_${sym.name.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (active) BorderStroke(1.dp, pulseColors.gold) else null
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(sym.symbol, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (active) pulseColors.gold else MaterialTheme.colorScheme.onSurface)
                            Text(sym.accountTier, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = mt5Login,
                    onValueChange = { mt5Login = it },
                    label = { Text("XM MT5 Login ID") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("xm_login_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = capitalInput,
                    onValueChange = { capitalInput = it },
                    label = { Text("Capital (USD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(0.85f).testTag("xm_capital_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
            if (connectionMode != XmConnectionMode.DEMO_SANDBOX) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = mt5Password,
                    onValueChange = { mt5Password = it },
                    label = { Text("XM MT5 Password (Optional / Bridge)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("xm_password_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("15.00", "20.00", "50.00", "100.00").forEach { preset ->
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { capitalInput = preset },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text("$$preset", style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }

            if (connectionMode == XmConnectionMode.META_API) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = metaApiAccountId,
                    onValueChange = { metaApiAccountId = it },
                    label = { Text("MetaApi Account ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("metaapi_account_id_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = metaApiToken,
                    onValueChange = { metaApiToken = it },
                    label = { Text("MetaApi Auth Token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("metaapi_token_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { showRegionMenu = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, pulseColors.cardBorder),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("MetaApi Region: $metaApiRegion", style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Select region")
                    }
                    DropdownMenu(expanded = showRegionMenu, onDismissRequest = { showRegionMenu = false }) {
                        Mt5BridgeClient.META_API_REGIONS.forEach { reg ->
                            DropdownMenuItem(text = { Text(reg) }, onClick = { metaApiRegion = reg; showRegionMenu = false })
                        }
                    }
                }
            }

            if (connectionMode == XmConnectionMode.CUSTOM_BRIDGE) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = customBridgeUrl,
                    onValueChange = { customBridgeUrl = it },
                    label = { Text("MT5 EA Bridge Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_bridge_url_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val parsedCap = capitalInput.toDoubleOrNull() ?: 20.0
                    onConnectXm(
                        XmAccountConfig(
                            accountType = accountType,
                            server = server,
                            xmGoldSymbol = xmGoldSymbol,
                            mt5Login = mt5Login.trim(),
                            mt5Password = mt5Password,
                            capitalUsd = parsedCap,
                            connectionMode = connectionMode,
                            metaApiAccountId = metaApiAccountId.trim(),
                            metaApiToken = metaApiToken.trim(),
                            metaApiRegion = metaApiRegion,
                            customBridgeUrl = customBridgeUrl.trim()
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("connect_xm_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Connect XM MT5 Account", style = MaterialTheme.typography.labelLarge)
            }
        }

        AppleCard {
            Text("XM MT5 Demo & Real Connection Guide", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(Mt5BridgeClient.MQL5_BRIDGE_GUIDE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("XM MT5 Guide", Mt5BridgeClient.MQL5_BRIDGE_GUIDE))
                    guideCopied = true
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (guideCopied) "Guide Copied!" else "Copy Setup Steps")
            }
        }
    }
}

@Composable
private fun BybitAccountSection(
    uiState: TradingUiState,
    onConnectBybit: (BybitAccountConfig) -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    val context = LocalContext.current

    var environment by remember(uiState.bybitConfig.environment) { mutableStateOf(uiState.bybitConfig.environment) }
    var apiKey by remember(uiState.bybitConfig.apiKey) { mutableStateOf(uiState.bybitConfig.apiKey) }
    var apiSecret by remember(uiState.bybitConfig.apiSecret) { mutableStateOf(uiState.bybitConfig.apiSecret) }
    var capitalInput by remember(uiState.bybitConfig.capitalUsd) {
        mutableStateOf(String.format("%.2f", uiState.bybitConfig.capitalUsd))
    }
    var leverage by remember(uiState.bybitConfig.leverage) { mutableStateOf(uiState.bybitConfig.leverage) }
    var guideCopied by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppleCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pulseColors.goldContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CurrencyBitcoin,
                            contentDescription = "Bybit Account",
                            tint = pulseColors.gold,
                            modifier = Modifier.padding(10.dp).size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Bybit Unified Hub (BTC/USD)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "BTCUSDT Perpetual • \$15+ Ready",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ConnectionStatusPill(connectionState = uiState.bybitConnectionState, brokerName = "Bybit")
            }

            Spacer(modifier = Modifier.height(12.dp))
            ConnectionDetailsBox(connectionState = uiState.bybitConnectionState)
        }

        AppleCard {
            Text(
                text = "1. Bybit Environment",
                style = MaterialTheme.typography.labelLarge,
                color = pulseColors.gold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BybitEnvironment.entries.forEach { env ->
                    val selected = environment == env
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { environment = env }
                            .testTag("bybit_env_${env.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (selected) BorderStroke(1.dp, pulseColors.gold) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(env.title, style = MaterialTheme.typography.labelLarge)
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                                Text(
                                    text = env.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pulseColors.gold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = capitalInput,
                    onValueChange = { capitalInput = it },
                    label = { Text("Capital (USDT)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("bybit_capital_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(10, 20, 50).forEach { lev ->
                        val active = leverage == lev
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { leverage = lev },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (active) BorderStroke(1.dp, pulseColors.gold) else null
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Text("${lev}x", style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle))
                            }
                        }
                    }
                }
            }

            if (environment != BybitEnvironment.DEMO_SANDBOX) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Bybit API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bybit_api_key_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiSecret,
                    onValueChange = { apiSecret = it },
                    label = { Text("Bybit API Secret") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("bybit_api_secret_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    val cap = capitalInput.toDoubleOrNull() ?: 20.0
                    onConnectBybit(
                        BybitAccountConfig(
                            environment = environment,
                            apiKey = apiKey.trim(),
                            apiSecret = apiSecret.trim(),
                            symbol = "BTCUSDT",
                            capitalUsd = cap,
                            leverage = leverage
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("connect_bybit_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Connect Bybit Account", style = MaterialTheme.typography.labelLarge)
            }
        }

        AppleCard {
            Text("Bybit BTCUSDT API Guide", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(BybitBridgeClient.BYBIT_SETUP_GUIDE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Bybit Guide", BybitBridgeClient.BYBIT_SETUP_GUIDE))
                    guideCopied = true
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (guideCopied) "Guide Copied!" else "Copy Bybit Guide")
            }
        }
    }
}

@Composable
private fun ConnectionDetailsBox(connectionState: ConnectionState) {
    val pulseColors = LocalGoldPulseColors.current
    when (connectionState) {
        is ConnectionState.Connected -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = pulseColors.bullishContainer.copy(alpha = 0.7f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = pulseColors.bullish,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = connectionState.modeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = pulseColors.bullish
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Server: ${connectionState.serverName}  •  Leverage: ${connectionState.leverage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Balance: $${fmt2(connectionState.balanceUsd)}   |   Equity: $${fmt2(connectionState.equityUsd)}",
                        style = MaterialTheme.typography.titleSmall.merge(MonoPriceStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        is ConnectionState.Error -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = pulseColors.bearishContainer
            ) {
                Text(
                    text = connectionState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.bearish,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        is ConnectionState.Connecting -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = pulseColors.gold)
                Text("Verifying broker connection…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        is ConnectionState.Disconnected -> {
            Text(
                text = "Choose Demo Sandbox for live market testing or enter your live broker credentials.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun fmt2(v: Double): String = String.format("%.2f", v)
