package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.SlipRequestRecord
import com.example.model.SlipReviewStatus
import com.example.model.SubscriptionPackage
import com.example.model.UserProfile
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.MonoPriceStyle
import java.text.SimpleDateFormat
import java.util.Locale

private enum class AdminDashboardTab(val label: String) {
    PENDING("Pending"),
    ALL_SLIPS("All Slips"),
    USERS("Users")
}

@Composable
fun AdminDashboardDialog(
    slips: List<SlipRequestRecord>,
    users: List<UserProfile>,
    errorMessage: String?,
    onReviewSlip: (SlipRequestRecord, Boolean) -> Unit,
    onUpdateUserPackage: (UserProfile, SubscriptionPackage) -> Unit,
    onClose: () -> Unit,
    onLockAdmin: () -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    var selectedTab by remember { mutableStateOf(AdminDashboardTab.PENDING) }
    var zoomedSlipBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val pendingSlips = remember(slips) {
        slips.filter { it.statusEnum == SlipReviewStatus.PENDING }
    }
    val approvedCount = remember(slips) {
        slips.count { it.statusEnum == SlipReviewStatus.APPROVED }
    }

    if (zoomedSlipBitmap != null) {
        Dialog(
            onDismissRequest = { zoomedSlipBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f)),
                color = Color.Black.copy(alpha = 0.92f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        bitmap = zoomedSlipBitmap!!,
                        contentDescription = "Zoomed payment slip preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                    IconButton(
                        onClick = { zoomedSlipBitmap = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close slip preview",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, pulseColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                    text = "Admin Slip Panel",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Accept slips to unlock Lite / Premium Auto Bot",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = onLockAdmin,
                                modifier = Modifier.testTag("admin_dashboard_lock_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Lock")
                            }
                            OutlinedButton(
                                onClick = onClose,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("admin_dashboard_close_button")
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Summary Strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryCountPill(
                            label = "Pending Slips",
                            count = pendingSlips.size,
                            accentColor = pulseColors.warning,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryCountPill(
                            label = "Approved",
                            count = approvedCount,
                            accentColor = pulseColors.bullish,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryCountPill(
                            label = "Users",
                            count = users.size,
                            accentColor = pulseColors.appleBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Tab Filter
                item {
                    AppleSegmentedControl(
                        items = AdminDashboardTab.entries,
                        selectedItem = selectedTab,
                        labelFor = { tab ->
                            when (tab) {
                                AdminDashboardTab.PENDING -> "Pending (${pendingSlips.size})"
                                AdminDashboardTab.ALL_SLIPS -> "All Slips (${slips.size})"
                                AdminDashboardTab.USERS -> "Users (${users.size})"
                            }
                        },
                        onSelect = { selectedTab = it },
                        testTagPrefix = "admin_tab"
                    )
                }

                if (errorMessage != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = pulseColors.bearishContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = pulseColors.bearish,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                when (selectedTab) {
                    AdminDashboardTab.PENDING, AdminDashboardTab.ALL_SLIPS -> {
                        val listToShow = if (selectedTab == AdminDashboardTab.PENDING) pendingSlips else slips
                        if (listToShow.isEmpty()) {
                            item {
                                AppleCard {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = if (selectedTab == AdminDashboardTab.PENDING) {
                                                "No pending payment slips waiting for approval."
                                            } else {
                                                "No payment slips have been uploaded yet."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(listToShow, key = { it.id }) { slip ->
                                AdminSlipItemCard(
                                    slip = slip,
                                    onZoomBitmap = { zoomedSlipBitmap = it },
                                    onAccept = { onReviewSlip(slip, true) },
                                    onReject = { onReviewSlip(slip, false) }
                                )
                            }
                        }
                    }

                    AdminDashboardTab.USERS -> {
                        if (users.isEmpty()) {
                            item {
                                AppleCard {
                                    Text(
                                        text = "No registered users loaded yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(users, key = { it.userId.ifBlank { it.id } }) { user ->
                                AdminUserAccessCard(
                                    user = user,
                                    onGrantPackage = { pkg -> onUpdateUserPackage(user, pkg) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCountPill(
    label: String,
    count: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalGoldPulseColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, pulseColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge.merge(MonoPriceStyle),
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdminSlipItemCard(
    slip: SlipRequestRecord,
    onZoomBitmap: (ImageBitmap) -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    val decodedBitmap = remember(slip.slipBase64) {
        runCatching {
            if (slip.slipBase64.isBlank()) null
            else {
                val bytes = Base64.decode(slip.slipBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()
    }
    val formattedDate = remember(slip.createdAt) {
        slip.createdAt?.toDate()?.let {
            SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(it)
        } ?: "Just now"
    }

    val statusColor = when (slip.statusEnum) {
        SlipReviewStatus.APPROVED -> pulseColors.bullish
        SlipReviewStatus.REJECTED -> pulseColors.bearish
        SlipReviewStatus.PENDING -> pulseColors.warning
    }

    val accessDesc = when (slip.requestedPackageEnum) {
        SubscriptionPackage.LITE_BTC -> "Grants BTC/USD Auto Bot (Bybit)"
        SubscriptionPackage.PREMIUM_ALL -> "Grants BTC/USD + XAU/USD Auto Bots"
        SubscriptionPackage.FREE -> "Free Signals"
    }

    AppleCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slip.userName.ifBlank { "Trader" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = slip.userEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.appleBlue
                )
                Text(
                    text = "Submitted: $formattedDate",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = statusColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = slip.statusEnum.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = pulseColors.cardBorder)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${slip.requestedPackageEnum.title} • \$${slip.amountUsd}/mo",
                    style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle),
                    fontWeight = FontWeight.Bold,
                    color = pulseColors.gold
                )
                Text(
                    text = accessDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (slip.bankReference.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Ref: ${slip.bankReference}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (decodedBitmap != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Image(
                bitmap = decodedBitmap,
                contentDescription = "Uploaded bank slip from ${slip.userEmail}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onZoomBitmap(decodedBitmap) }
            )
            Text(
                text = "Tap slip image to zoom full screen",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (slip.statusEnum == SlipReviewStatus.PENDING) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("admin_accept_slip_${slip.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pulseColors.bullish,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Accept & Grant Access", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(0.8f)
                        .height(50.dp)
                        .testTag("admin_reject_slip_${slip.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, pulseColors.bearish)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = pulseColors.bearish, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reject", color = pulseColors.bearish)
                }
            }
        } else if (slip.reviewedBy.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Reviewed by ${slip.reviewedBy}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdminUserAccessCard(
    user: UserProfile,
    onGrantPackage: (SubscriptionPackage) -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    val currentPkg = user.packageTier

    AppleCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.displayName.ifBlank { "Trader" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.appleBlue
                )
                Text(
                    text = "Status: ${user.statusEnum.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (currentPkg == SubscriptionPackage.FREE) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    pulseColors.goldContainer
                }
            ) {
                Text(
                    text = currentPkg.title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (currentPkg == SubscriptionPackage.FREE) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        pulseColors.gold
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onGrantPackage(SubscriptionPackage.FREE) },
                enabled = currentPkg != SubscriptionPackage.FREE,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Text("Free", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = { onGrantPackage(SubscriptionPackage.LITE_BTC) },
                enabled = currentPkg != SubscriptionPackage.LITE_BTC,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Text("Lite \$10", style = MaterialTheme.typography.labelSmall)
            }
            Button(
                onClick = { onGrantPackage(SubscriptionPackage.PREMIUM_ALL) },
                enabled = currentPkg != SubscriptionPackage.PREMIUM_ALL,
                modifier = Modifier.weight(1.1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = pulseColors.gold,
                    contentColor = Color.Black
                )
            ) {
                Text("Premium \$30", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}
