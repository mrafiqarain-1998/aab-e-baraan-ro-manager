package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.util.CloudOptimizationResult
import com.example.util.SparkStorageHealthReport
import com.example.util.SparkStorageOptimizer
import java.util.Locale

/**
 * Professional, plain-language Firebase Spark Free-Tier Storage Health & Zero-Data-Loss
 * Cloud Optimizer Card shown inside System Backup & Restore.
 */
@Composable
fun CloudFreeTierHealthCard(
    report: SparkStorageHealthReport,
    isAdmin: Boolean,
    isCloudConnected: Boolean,
    isOptimizing: Boolean,
    lastOptimizationResult: CloudOptimizationResult?,
    onOptimizeNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showBreakdown by remember { mutableStateOf(false) }

    val usedLabel = SparkStorageOptimizer.formatBytesCompact(report.totalEstimatedCloudBytes)
    val limitLabel = SparkStorageOptimizer.formatBytesCompact(report.sparkLimitBytes)
    val usagePctLabel = if (report.usagePercent < 0.1) "< 0.1%" else String.format(Locale.US, "%.1f%%", report.usagePercent)
    val yearsLabel = if (report.estimatedYearsRemaining >= 25.0) {
        "25+ Years Safe"
    } else {
        String.format(Locale.US, "~%.0f Years Safe", report.estimatedYearsRemaining.coerceAtLeast(1.0))
    }
    val barProgress = (report.usagePercent / 100.0).toFloat().coerceIn(0.015f, 1f)
    val statusColor = when {
        report.usagePercent < 50.0 -> SuccessGreen
        report.usagePercent < 80.0 -> WarningOrange
        else -> ErrorRed
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("spark_free_tier_health_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(WaterNavyPrimary, WaterCyanBright)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Firebase Free Tier Guard",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Firebase Free-Tier Guard",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = report.statusUrdu,
                            fontSize = 9.5.sp,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = yearsLabel,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Storage Progress Bar Panel
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WaterSkySurface,
                border = BorderStroke(0.8.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Estimated Cloud Space: $usedLabel / $limitLabel",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark
                        )
                        Text(
                            text = "$usagePctLabel used",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor
                        )
                    }

                    LinearProgressIndicator(
                        progress = { barProgress },
                        color = statusColor,
                        trackColor = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${report.totalRecords} total records • ${report.cloudBackupCount} cloud backups",
                            fontSize = 9.sp,
                            color = TextSecondaryDark
                        )
                        Text(
                            text = "Spark Free Plan",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterBlueDeep
                        )
                    }
                }
            }

            // 4 Automatic Smart Optimizations (2x2 Grid)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartGuardChip(
                        icon = Icons.Default.Compress,
                        title = "GZIP Backups",
                        subtitle = "-85% cloud size",
                        modifier = Modifier.weight(1f)
                    )
                    SmartGuardChip(
                        icon = Icons.Default.Speed,
                        title = "Lean Cloud Sync",
                        subtitle = "-50% per record",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartGuardChip(
                        icon = Icons.Default.NotificationsActive,
                        title = "Light Alerts Feed",
                        subtitle = "-99% monthly data",
                        modifier = Modifier.weight(1f)
                    )
                    SmartGuardChip(
                        icon = Icons.Default.Layers,
                        title = "Rolling 7 Cloud",
                        subtitle = "All local kept",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Expandable Storage Breakdown Toggle
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(0.7.dp, BorderLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showBreakdown = !showBreakdown }
                    .testTag("toggle_storage_breakdown_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PieChart,
                            contentDescription = null,
                            tint = WaterNavyPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (showBreakdown) "Hide Storage Breakdown" else "View Storage Breakdown (${report.categories.size} modules)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyPrimary
                        )
                    }
                    Icon(
                        imageVector = if (showBreakdown) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (showBreakdown) "Collapse" else "Expand",
                        tint = WaterNavyPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showBreakdown) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF8FAFC))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.categories.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.label,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WaterNavyDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${cat.urduLabel} • ${cat.recordCount} records",
                                    fontSize = 8.5.sp,
                                    color = TextSecondaryDark
                                )
                            }
                            Text(
                                text = SparkStorageOptimizer.formatBytesCompact(cat.estimatedBytes),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary
                            )
                        }
                    }
                    HorizontalDivider(color = BorderLight)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Compressed Cloud Backups (${report.cloudBackupCount} max 7)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WaterBlueDeep
                        )
                        Text(
                            text = SparkStorageOptimizer.formatBytesCompact(report.estimatedCloudBackupsBytes),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterBlueDeep
                        )
                    }
                }
            }

            // Last Optimization Result Feedback
            lastOptimizationResult?.let { res ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (res.success) SuccessGreenLight else ErrorRedLight,
                    border = BorderStroke(0.8.dp, if (res.success) SuccessGreen.copy(alpha = 0.4f) else ErrorRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (res.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (res.success) SuccessGreen else ErrorRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = res.message,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (res.success) WaterNavyDark else ErrorRed
                        )
                    }
                }
            }

            // One-Tap Zero-Data-Loss Optimize Button (Admin)
            if (isAdmin) {
                Button(
                    onClick = onOptimizeNow,
                    enabled = !isOptimizing && isCloudConnected,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WaterNavyPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("optimize_cloud_storage_btn")
                ) {
                    if (isOptimizing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Optimizing Cloud Safely...",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Optimize Cloud Space (0 Data Loss)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = "Zero Data Loss Guarantee: Sirf purane cloud backups compress/clean aur alert cache trim hota hai — aap ka koi bhi customer, delivery, payment, expense ya local backup delete nahi hota.",
                fontSize = 8.5.sp,
                lineHeight = 12.sp,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun SmartGuardChip(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SuccessGreenLight.copy(alpha = 0.55f),
        border = BorderStroke(0.6.dp, SuccessGreen.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SuccessGreen,
                modifier = Modifier.size(15.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = WaterNavyDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SuccessGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
