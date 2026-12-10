package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.example.model.BottleSize
import com.example.model.BottleUsageType
import com.example.model.Customer
import com.example.ui.screens.shortBottleLabel
import com.example.ui.theme.*

enum class CustomerDueFilter(val label: String, val urduLabel: String) {
    ALL("All", "تمام"),
    DUE("With Dues", "ادھار والے"),
    CLEAR("Clear", "کلیئر")
}

enum class CustomerBottleHoldFilter(val label: String, val urduLabel: String) {
    ALL("All", "تمام"),
    HOLDING_ANY("Holding (1+)", "بوتل موجود"),
    HOLDING_1_TO_5("1 – 5", "1 تا 5"),
    HOLDING_6_PLUS("6+", "6 یا زیادہ"),
    ZERO_HELD("No Bottles (0)", "کوئی نہیں")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerFilterDialog(
    customers: List<Customer>,
    bottleSizes: List<BottleSize>,
    initialAreas: Set<String>,
    initialDueFilter: CustomerDueFilter,
    initialHoldFilter: CustomerBottleHoldFilter,
    initialHeldSizeIds: Set<String>,
    onApply: (
        areas: Set<String>,
        dueFilter: CustomerDueFilter,
        holdFilter: CustomerBottleHoldFilter,
        heldSizeIds: Set<String>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedAreas by remember(initialAreas) { mutableStateOf(initialAreas) }
    var selectedDue by remember(initialDueFilter) { mutableStateOf(initialDueFilter) }
    var selectedHold by remember(initialHoldFilter) { mutableStateOf(initialHoldFilter) }
    var selectedSizeIds by remember(initialHeldSizeIds) { mutableStateOf(initialHeldSizeIds) }

    val areaCounts = remember(customers) {
        val grouped = mutableMapOf<String, Int>()
        customers.forEach { c ->
            val key = c.area.trim().ifBlank { "No Area" }
            grouped[key] = (grouped[key] ?: 0) + 1
        }
        grouped.entries.sortedWith(
            compareBy<Map.Entry<String, Int>> { it.key == "No Area" }
                .thenByDescending { it.value }
                .thenBy { it.key.lowercase() }
        )
    }

    val returnableSizes = remember(bottleSizes) {
        bottleSizes.filter { size ->
            size.active && (
                size.usageType == BottleUsageType.MULTIPLE_TIME ||
                    (size.usageType == BottleUsageType.CUSTOM && size.isReturnableBottle) ||
                    size.id in listOf("size_19l", "size_12l")
                )
        }
    }

    val draftActiveCount = selectedAreas.size +
        (if (selectedDue != CustomerDueFilter.ALL) 1 else 0) +
        (if (selectedHold != CustomerBottleHoldFilter.ALL) 1 else 0) +
        selectedSizeIds.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 560.dp)
                .testTag("customer_filter_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = null,
                                tint = WaterCyanBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Filter Customers",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "علاقہ، ادھار اور ہولڈ بوتلوں کے حساب سے فلٹر کریں",
                                    fontSize = 9.sp,
                                    color = WaterSkyLight
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. DUES / CLEAR FILTER
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Balance Status (ادھار / کلیئر)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomerDueFilter.entries.forEach { option ->
                                val isSel = selectedDue == option
                                val activeBg = when (option) {
                                    CustomerDueFilter.DUE -> ErrorRed
                                    CustomerDueFilter.CLEAR -> SuccessGreen
                                    CustomerDueFilter.ALL -> WaterNavyPrimary
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) activeBg else Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, if (isSel) activeBg else BorderLight),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clickable { selectedDue = option }
                                        .testTag("filter_due_${option.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = option.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSel) Color.White else TextPrimaryDark,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BorderLight.copy(alpha = 0.65f))

                    // 2. BOTTLES HELD FILTER (Count + Specific Bottle Size)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Bottles Held (ہولڈ کی گئی بوتلیں)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CustomerBottleHoldFilter.entries.forEach { option ->
                                val isSel = selectedHold == option
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) Color(0xFF0D9488) else Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, if (isSel) Color(0xFF0D9488) else BorderLight),
                                    modifier = Modifier
                                        .clickable { selectedHold = option }
                                        .testTag("filter_hold_${option.name.lowercase()}")
                                ) {
                                    Text(
                                        text = option.label,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else TextPrimaryDark,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        if (returnableSizes.isNotEmpty()) {
                            Text(
                                text = "Holding Specific Bottle Size:",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondaryDark,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                returnableSizes.forEach { size ->
                                    val isSel = size.id in selectedSizeIds
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSel) WaterNavyPrimary else WaterSkyLight.copy(alpha = 0.55f),
                                        border = BorderStroke(
                                            0.8.dp,
                                            if (isSel) WaterNavyPrimary else WaterNavyPrimary.copy(alpha = 0.25f)
                                        ),
                                        modifier = Modifier
                                            .clickable {
                                                selectedSizeIds = if (isSel) {
                                                    selectedSizeIds - size.id
                                                } else {
                                                    selectedSizeIds + size.id
                                                }
                                            }
                                            .testTag("filter_hold_size_${size.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.WaterDrop,
                                                contentDescription = null,
                                                tint = if (isSel) WaterCyanBright else WaterNavyPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "${shortBottleLabel(size)} Held",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSel) Color.White else WaterNavyPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BorderLight.copy(alpha = 0.65f))

                    // 3. AREA-WISE FILTER (Multi-Select)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Area-wise (علاقہ منتخب کریں)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary
                            )
                            if (selectedAreas.isNotEmpty()) {
                                Text(
                                    text = "Clear Areas",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ErrorRed,
                                    modifier = Modifier.clickable { selectedAreas = emptySet() }
                                )
                            }
                        }

                        if (areaCounts.isEmpty()) {
                            Text(
                                text = "No areas saved yet",
                                fontSize = 10.sp,
                                color = TextMuted
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                areaCounts.forEach { (areaName, count) ->
                                    val isSel = areaName in selectedAreas
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSel) Color(0xFF7C3AED) else Color(0xFFF8FAFC),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSel) Color(0xFF7C3AED) else BorderLight
                                        ),
                                        modifier = Modifier
                                            .clickable {
                                                selectedAreas = if (isSel) {
                                                    selectedAreas - areaName
                                                } else {
                                                    selectedAreas + areaName
                                                }
                                            }
                                            .testTag("filter_area_$areaName")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = areaName,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSel) Color.White else WaterNavyDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = if (isSel) Color.White.copy(alpha = 0.22f) else WaterSkyLight
                                            ) {
                                                Text(
                                                    text = "$count",
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isSel) Color.White else WaterNavyPrimary,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderLight)

                // Footer Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedAreas = emptySet()
                            selectedDue = CustomerDueFilter.ALL
                            selectedHold = CustomerBottleHoldFilter.ALL
                            selectedSizeIds = emptySet()
                            onApply(emptySet(), CustomerDueFilter.ALL, CustomerBottleHoldFilter.ALL, emptySet())
                        },
                        modifier = Modifier.testTag("customer_filter_reset_btn")
                    ) {
                        Text(
                            text = "Reset All",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ErrorRed
                        )
                    }

                    Button(
                        onClick = {
                            onApply(selectedAreas, selectedDue, selectedHold, selectedSizeIds)
                        },
                        colors = waterPrimaryButtonColors(),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("customer_filter_apply_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (draftActiveCount > 0) "Apply ($draftActiveCount)" else "Apply Filter",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}
