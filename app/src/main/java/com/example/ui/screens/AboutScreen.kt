package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BankTransferDetails
import com.example.model.SlipReviewStatus
import com.example.model.SubscriptionPackage
import com.example.ui.TradingUiState
import com.example.ui.auth.verifyAdminCredentials
import com.example.ui.components.AppleCard
import com.example.ui.components.AppleSegmentedControl
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.ThemePreference

@Composable
fun AboutScreen(
    uiState: TradingUiState,
    onSelectTheme: (ThemePreference) -> Unit,
    onOpenPlans: () -> Unit,
    onSignOut: () -> Unit,
    onAdminLoginSuccess: () -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onAdminLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    val context = LocalContext.current
    var emailCopied by remember { mutableStateOf(false) }
    var showAdminLoginDialog by remember { mutableStateOf(false) }

    if (showAdminLoginDialog) {
        AdminLoginDialog(
            onDismiss = { showAdminLoginDialog = false },
            onAuthenticated = {
                showAdminLoginDialog = false
                onAdminLoginSuccess()
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Luxury Gold & Bitcoin Banner Hero
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_xau_banner_1796840264889),
                        contentDescription = "Gold Pulse XAUUSD and BTCUSD banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = "XAU/USD • BTC/USD • M1–M5 SCALP ENGINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = pulseColors.gold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Gold Pulse",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Precision Gold & Bitcoin Scalping for XM MT5 & Bybit",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // 2. Trader Account & Active Plan Card
        item {
            val activePkg = uiState.approvedPackage
            val pkgStatus = uiState.userProfile?.statusEnum
            AppleCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.currentUserName.ifBlank { "Signed-In Trader" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = uiState.currentUserEmail.ifBlank { uiState.currentUserId },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = if (activePkg == SubscriptionPackage.FREE) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            pulseColors.goldContainer
                        }
                    ) {
                        Text(
                            text = activePkg.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (activePkg == SubscriptionPackage.FREE) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                pulseColors.gold
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (pkgStatus != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Subscription Status: ${pkgStatus.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = pulseColors.appleBlue
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenPlans,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("about_upgrade_plan_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pulseColors.gold,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (activePkg == SubscriptionPackage.PREMIUM_ALL) "View Plans" else "Upgrade Bot",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        // 3. Prominent Admin Panel (Access Only) Card — Immediately Visible Without Scrolling
        item {
            val pendingCount = uiState.adminSlips.count { it.statusEnum == SlipReviewStatus.PENDING }
            AppleCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = "Admin Panel",
                            tint = pulseColors.gold,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = "Admin Panel (Access Only)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiState.adminLoggedIn) {
                                    "$pendingCount pending slip(s) • ${uiState.adminSlips.size} total requests"
                                } else {
                                    "Admin login to review slips & approve user bot access"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (uiState.adminLoggedIn) {
                        OutlinedButton(
                            onClick = onAdminLogout,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("admin_logout_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Lock")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!uiState.adminLoggedIn) {
                    Button(
                        onClick = { showAdminLoginDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_panel_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Admin Panel Access Only",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onOpenAdminDashboard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_admin_dashboard_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pulseColors.bullish,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Open Admin Slip Approval List ($pendingCount Pending)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 4. Creator / Owner Profile Card (Dinidu Sehan)
        item {
            AppleCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(56.dp),
                        shape = CircleShape,
                        color = pulseColors.goldContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Dinidu Sehan",
                                tint = pulseColors.gold,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Dinidu Sehan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Creator",
                                tint = pulseColors.appleBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Creator & XAUUSD / BTCUSD Architect",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "dinidusehan25@gmail.com",
                            style = MaterialTheme.typography.labelLarge,
                            color = pulseColors.appleBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:dinidusehan25@gmail.com")
                                putExtra(Intent.EXTRA_SUBJECT, "Gold Pulse Bot Inquiry")
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("contact_email_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Email Dinidu")
                    }

                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Creator Email", "dinidusehan25@gmail.com"))
                            emailCopied = true
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("copy_email_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy email", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (emailCopied) "Copied" else "Copy")
                    }
                }
            }
        }

        // 5. Strategy, Packages & Bank Specs Card
        item {
            AppleCard {
                Text(
                    text = "Strategy, Packages & Bank Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))

                SpecRow("Brokers & Markets", "XM MT5 (XAU/USD) • Bybit (BTC/USD)")
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("Manual Signals", "100% Free for All Users (M1 & M5)")
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("Lite Package", "\$10 / Month (BTC/USD Auto Bot)")
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("Premium Package", "\$30 / Month (BTC/USD + XAU/USD Bots)")
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("Capital Design", "\$15 – \$20+ (0.01 Lot / 0.001 BTC)")
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("Bank & Branch", "${BankTransferDetails.BANK_NAME} (${BankTransferDetails.BRANCH})")
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("Account No", BankTransferDetails.ACCOUNT_NUMBER)
                HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                SpecRow("WhatsApp Slips", BankTransferDetails.WHATSAPP_LOCAL)
            }
        }

        // 6. Apple Appearance Selector
        item {
            AppleCard {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                AppleSegmentedControl(
                    items = ThemePreference.entries,
                    selectedItem = uiState.themePreference,
                    labelFor = {
                        when (it) {
                            ThemePreference.SYSTEM -> "System"
                            ThemePreference.LIGHT -> "Apple Light"
                            ThemePreference.DARK -> "Obsidian"
                        }
                    },
                    onSelect = onSelectTheme,
                    testTagPrefix = "theme_select"
                )
            }
        }

        // 7. Risk Notice
        item {
            AppleCard {
                Text(
                    text = "Risk & Trading Notice",
                    style = MaterialTheme.typography.titleSmall,
                    color = pulseColors.warning
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Trading leveraged XAU/USD on XM MT5 and BTC/USD on Bybit carries substantial risk, especially on \$15–\$20 accounts. Technical signals and automated scalping bots do not guarantee profits. Test with Demo Sandbox first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AdminLoginDialog(
    onDismiss: () -> Unit,
    onAuthenticated: () -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    var loginName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loginError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = pulseColors.gold)
                Text("Admin Access Only")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter Admin login name and password to view slip uploads and approve user bot access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = loginName,
                    onValueChange = {
                        loginName = it
                        loginError = null
                    },
                    label = { Text("Login Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_username_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        loginError = null
                    },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_password_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                if (loginError != null) {
                    Text(
                        text = loginError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = pulseColors.bearish
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (verifyAdminCredentials(loginName, password)) {
                        onAuthenticated()
                    } else {
                        loginError = "Invalid Admin Login Name or Password."
                    }
                },
                modifier = Modifier.testTag("admin_login_submit_button")
            ) {
                Text("Unlock Admin Panel")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
