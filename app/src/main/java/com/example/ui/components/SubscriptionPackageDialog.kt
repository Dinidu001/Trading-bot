package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.BankTransferDetails
import com.example.model.SlipRequestRecord
import com.example.model.SubscriptionPackage
import com.example.model.SubscriptionStatus
import com.example.ui.auth.compressImageUriToBase64
import com.example.ui.auth.shareSlipToWhatsApp
import com.example.ui.theme.LocalGoldPulseColors
import com.example.ui.theme.MonoPriceStyle
import kotlinx.coroutines.launch

@Composable
fun SubscriptionPackageDialog(
    initialPackage: SubscriptionPackage,
    currentApprovedPackage: SubscriptionPackage,
    currentStatus: SubscriptionStatus,
    latestSlip: SlipRequestRecord?,
    userEmail: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmitSlip: (
        requestedPackage: SubscriptionPackage,
        slipBase64: String,
        bankReference: String,
        onSubmittedSuccess: () -> Unit
    ) -> Unit
) {
    val pulseColors = LocalGoldPulseColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedPkg by remember(initialPackage) {
        mutableStateOf(
            if (initialPackage == SubscriptionPackage.PREMIUM_ALL) SubscriptionPackage.PREMIUM_ALL
            else SubscriptionPackage.LITE_BTC
        )
    }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var compressedBase64 by remember { mutableStateOf<String?>(null) }
    var bankRef by remember { mutableStateOf("") }
    var copiedAcc by remember { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickerError = null
            scope.launch {
                val encoded = compressImageUriToBase64(context, uri)
                if (encoded == null) {
                    pickerError = "Could not process selected image. Try another screenshot."
                } else {
                    compressedBase64 = encoded
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, pulseColors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Activate Auto Bot Plan",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Manual Signals are FREE • Auto Bot requires Lite or Premium",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }

                if (currentStatus == SubscriptionStatus.PENDING || latestSlip != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pulseColors.goldContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Current Plan: ${currentApprovedPackage.title} (${currentStatus.label})",
                                style = MaterialTheme.typography.labelLarge,
                                color = pulseColors.gold
                            )
                            if (latestSlip != null) {
                                Text(
                                    text = "Last Slip: ${latestSlip.requestedPackageEnum.title} ($${latestSlip.amountUsd}) • ${latestSlip.status}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Package Options: Lite ($10 BTC) & Premium ($30 BTC + XAU/USD)
                PackageOptionCard(
                    pkg = SubscriptionPackage.LITE_BTC,
                    badgeText = "$10 / Month",
                    features = "• Bybit BTC/USD AI Auto Bot\n• 8/8 Consensus Scalping (M1–M5)\n• Free XAU/USD & BTC/USD Manual Signals",
                    selected = selectedPkg == SubscriptionPackage.LITE_BTC,
                    onSelect = { selectedPkg = SubscriptionPackage.LITE_BTC },
                    tag = "pkg_lite_btc"
                )

                PackageOptionCard(
                    pkg = SubscriptionPackage.PREMIUM_ALL,
                    badgeText = "$30 / Month",
                    features = "• Bybit BTC/USD + XM MT5 XAU/USD Auto Bots\n• Full Gold + Bitcoin Auto Trading\n• Free Signals + Priority Admin Approval",
                    selected = selectedPkg == SubscriptionPackage.PREMIUM_ALL,
                    onSelect = { selectedPkg = SubscriptionPackage.PREMIUM_ALL },
                    tag = "pkg_premium_all"
                )

                // Bank Transfer Details Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, pulseColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalance,
                                contentDescription = "Bank details",
                                tint = pulseColors.gold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Bank Transfer Details (${selectedPkg.billingLabel})",
                                style = MaterialTheme.typography.titleSmall,
                                color = pulseColors.gold
                            )
                        }
                        HorizontalDivider(color = pulseColors.cardBorder, modifier = Modifier.padding(vertical = 4.dp))
                        BankRow("Bank", BankTransferDetails.BANK_NAME)
                        BankRow("Branch", BankTransferDetails.BRANCH)
                        BankRow("Account No", BankTransferDetails.ACCOUNT_NUMBER)
                        BankRow("Account Name", BankTransferDetails.HOLDER_NAME)
                        BankRow("WhatsApp", BankTransferDetails.WHATSAPP_LOCAL)

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Account Number", BankTransferDetails.ACCOUNT_NUMBER))
                                copiedAcc = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("copy_bank_account_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedAcc) "Account Number Copied!" else "Copy Account No (${BankTransferDetails.ACCOUNT_NUMBER})")
                        }
                    }
                }

                // Upload Payment Slip Section
                Text(
                    text = "Upload Bank Payment Slip",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pick_slip_image_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (compressedBase64 != null) Icons.Rounded.CheckCircle else Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = if (compressedBase64 != null) pulseColors.bullish else pulseColors.appleBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (compressedBase64 != null) "Slip Image Attached (Tap to Change)" else "Select Payment Slip Screenshot",
                        color = if (compressedBase64 != null) pulseColors.bullish else MaterialTheme.colorScheme.onSurface
                    )
                }

                if (pickedUri != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = pulseColors.bullishContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = pulseColors.bullish, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Slip ready for Admin Panel & WhatsApp (${BankTransferDetails.WHATSAPP_LOCAL})",
                                style = MaterialTheme.typography.labelSmall,
                                color = pulseColors.bullish
                            )
                        }
                    }
                }

                if (pickerError != null) {
                    Text(
                        text = pickerError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = pulseColors.bearish
                    )
                }

                OutlinedTextField(
                    value = bankRef,
                    onValueChange = { bankRef = it },
                    label = { Text("Transfer Reference / Sender Name (Optional)") },
                    placeholder = { Text("e.g. TXN-448120") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = {
                        val b64 = compressedBase64
                        if (b64.isNullOrBlank()) {
                            pickerError = "Please select your bank payment slip image first."
                            return@Button
                        }
                        onSubmitSlip(selectedPkg, b64, bankRef) {
                            shareSlipToWhatsApp(
                                context = context,
                                slipUri = pickedUri,
                                requestedPackage = selectedPkg,
                                bankReference = bankRef,
                                userEmail = userEmail
                            )
                        }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_slip_whatsapp_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pulseColors.bullish,
                        contentColor = Color.White
                    )
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Upload Slip & Send WhatsApp (${BankTransferDetails.WHATSAPP_LOCAL})",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackageOptionCard(
    pkg: SubscriptionPackage,
    badgeText: String,
    features: String,
    selected: Boolean,
    onSelect: () -> Unit,
    tag: String
) {
    val pulseColors = LocalGoldPulseColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect() }
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) pulseColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) pulseColors.gold else pulseColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pkg.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) pulseColors.gold else MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge.merge(MonoPriceStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.Black else pulseColors.gold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = features,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BankRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.merge(MonoPriceStyle),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
