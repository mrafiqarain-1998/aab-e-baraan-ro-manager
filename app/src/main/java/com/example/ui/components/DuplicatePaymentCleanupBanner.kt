package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.WaterPlantRepository
import com.example.ui.theme.*

/**
 * Compact alert card shown on Dashboard & Receive Payment screens ONLY when rapid burst
 * duplicate payments exist (e.g., from a phone hang causing multiple taps on Receive).
 * Provides a 1-tap safe cleanup & full ledger/cash-closing recalculation dialog.
 */
@Composable
fun DuplicatePaymentCleanupBanner(
    clusters: List<WaterPlantRepository.DuplicatePaymentCluster>,
    onCleanupCluster: (WaterPlantRepository.DuplicatePaymentCluster) -> Unit,
    onCleanupAll: (List<WaterPlantRepository.DuplicatePaymentCluster>) -> Unit,
    modifier: Modifier = Modifier
) {
    if (clusters.isEmpty()) return

    var showDialog by remember { mutableStateOf(false) }
    val totalDuplicates = remember(clusters) { clusters.sumOf { it.duplicateCount } }
    val totalExtraAmount = remember(clusters) { clusters.sumOf { it.extraAmountTotal } }
    val headlineDetail = remember(clusters) {
        if (clusters.size == 1) {
            val c = clusters.first()
            "${c.customerName}: ${c.totalCount}x Rs. ${c.amount.toInt()} (${c.duplicateCount} extra = Rs. ${c.extraAmountTotal.toInt()})"
        } else {
            "${clusters.size} customers • $totalDuplicates duplicate receipts (Rs. ${totalExtraAmount.toInt()} extra)"
        }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = ErrorRedLight),
        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("duplicate_payments_alert_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Duplicate Payments Alert",
                tint = ErrorRed,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Duplicate Payments Detected",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ErrorRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = headlineDetail,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimaryDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = { showDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("open_duplicate_cleanup_btn")
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Fix Now",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    if (showDialog) {
        DuplicatePaymentCleanupDialog(
            clusters = clusters,
            onCleanupCluster = { cluster ->
                onCleanupCluster(cluster)
                if (clusters.size <= 1) showDialog = false
            },
            onCleanupAll = {
                onCleanupAll(clusters)
                showDialog = false
            },
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
private fun DuplicatePaymentCleanupDialog(
    clusters: List<WaterPlantRepository.DuplicatePaymentCluster>,
    onCleanupCluster: (WaterPlantRepository.DuplicatePaymentCluster) -> Unit,
    onCleanupAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalDuplicates = clusters.sumOf { it.duplicateCount }
    val totalExtraAmount = clusters.sumOf { it.extraAmountTotal }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.AutoFixHigh,
                        contentDescription = null,
                        tint = ErrorRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fix Duplicate Payments",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyDark
                        )
                        Text(
                            text = "Keep 1 real payment & recalculate full ledger",
                            fontSize = 10.sp,
                            color = TextSecondaryDark
                        )
                    }
                }

                HorizontalDivider(color = BorderLight)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    clusters.forEach { cluster ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = WaterSkySurface,
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cluster.customerName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = cluster.date,
                                        fontSize = 10.sp,
                                        color = TextSecondaryDark
                                    )
                                }
                                Text(
                                    text = "${cluster.totalCount}x Rs. ${cluster.amount.toInt()} (${cluster.paymentMethod.label.split(" ")[0]})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimaryDark
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Keep 1 (${cluster.keepPayment.receiptNumber}) • Remove ${cluster.duplicateCount} extra",
                                            fontSize = 10.sp,
                                            color = SuccessGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Cash & Balance fix: Rs. ${cluster.extraAmountTotal.toInt()}",
                                            fontSize = 10.sp,
                                            color = ErrorRed,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (clusters.size > 1) {
                                        OutlinedButton(
                                            onClick = { onCleanupCluster(cluster) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("Fix", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SuccessGreenLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Customer balance, unpaid bills, today's Cash Collection, and Cash Closing will update automatically.",
                            fontSize = 10.sp,
                            color = TextPrimaryDark,
                            lineHeight = 13.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = TextSecondaryDark, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = onCleanupAll,
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("confirm_cleanup_duplicates_btn")
                    ) {
                        Text(
                            text = "Fix All (-$totalDuplicates • Rs. ${totalExtraAmount.toInt()})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
