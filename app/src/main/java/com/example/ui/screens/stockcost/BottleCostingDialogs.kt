package com.example.ui.screens.stockcost

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.*
import com.example.ui.components.CompactFormTextField
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.abs

internal fun cleanCostingNumber(value: Double): String {
    if (value == 0.0) return ""
    return if (abs(value - value.toLong().toDouble()) < 0.001) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}

internal fun filterCostingDecimal(input: String): String {
    var dotSeen = false
    return buildString {
        input.forEach { ch ->
            when {
                ch.isDigit() -> append(ch)
                ch == '.' && !dotSeen -> {
                    dotSeen = true
                    append(ch)
                }
            }
        }
    }
}

internal fun defaultPackQtyFor(size: BottleSize, packingType: CostingPackingType): Int {
    return when (packingType) {
        CostingPackingType.SINGLE -> 1
        CostingPackingType.PACKET -> when {
            size.id.equals("size_500ml", ignoreCase = true) || size.name.contains("500", ignoreCase = true) -> 12
            size.id.equals("size_1_5l", ignoreCase = true) || size.name.contains("1.5", ignoreCase = true) -> 6
            size.packQuantity > 1 -> size.packQuantity
            else -> 6
        }
        CostingPackingType.CARTON -> when {
            size.id.equals("size_500ml", ignoreCase = true) || size.name.contains("500", ignoreCase = true) -> 24
            size.id.equals("size_1_5l", ignoreCase = true) || size.name.contains("1.5", ignoreCase = true) -> 12
            size.packQuantity > 1 -> size.packQuantity
            else -> 12
        }
    }
}

/**
 * Compact Bottle Size Picker Modal shown when tapping the "Bottle Costing" button.
 * Lists every active bottle size and lets the user pick Single, Packet, or Carton in one tap.
 */
@Composable
fun BottleSizePickerDialog(
    bottleSizes: List<BottleSize>,
    savedCostings: List<BottleCostingRecord>,
    onDismiss: () -> Unit,
    onSelectSizeAndPacking: (BottleSize, CostingPackingType) -> Unit
) {
    val activeSizes = remember(bottleSizes) { bottleSizes.filter { it.active } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .testTag("bottle_size_picker_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WaterNavyPrimary)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalDrink,
                            contentDescription = null,
                            tint = WaterMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Select Bottle Size",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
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

                // Size Rows
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeSizes.isEmpty()) {
                        Text(
                            text = "No bottle sizes found.",
                            fontSize = 11.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        activeSizes.forEach { size ->
                            val cleanName = cleanBaseBottleName(size.name)
                            val isReturnableBig = (size.usageType == BottleUsageType.MULTIPLE_TIME || size.isReturnableBottle) &&
                                size.capacityLitres >= 10.0
                            val modes = if (isReturnableBig) {
                                listOf(CostingPackingType.SINGLE)
                            } else {
                                listOf(CostingPackingType.SINGLE, CostingPackingType.PACKET, CostingPackingType.CARTON)
                            }

                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = cleanName,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaterNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        modes.forEach { mode ->
                                            val saved = savedCostings.find {
                                                it.bottleSizeId.equals(size.id, ignoreCase = true) && it.packingType == mode
                                            }
                                            val hasSaved = saved != null
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (hasSaved) SuccessGreenLight else Color.White,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (hasSaved) SuccessGreen.copy(alpha = 0.45f) else WaterNavyPrimary.copy(alpha = 0.28f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 38.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onSelectSizeAndPacking(size, mode) }
                                                    .testTag("pick_size_${size.id}_${mode.name.lowercase(Locale.ENGLISH)}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = mode.shortLabel,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (hasSaved) SuccessGreen else WaterNavyPrimary,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = if (saved != null) "Rs. ${formatPnlAmount(saved.effectiveUnitCostForPnl())}" else "Set Cost",
                                                        fontSize = 8.5.sp,
                                                        fontWeight = if (hasSaved) FontWeight.ExtraBold else FontWeight.Medium,
                                                        color = if (hasSaved) SuccessGreen else TextSecondaryDark,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Smart-Aligned Bottle Costing Form Dialog.
 * Supports Single, Packet, and Carton costing for any bottle size with:
 * - Individual Cost (Bottle, Label, Seal, Water, Cap)
 * - Packet / Carton Cost (Carton/Poly, Carton Tape, Labor, Delivery, Misc)
 * - Live Auto Total calculation
 * - Editable Confirm Bottle/Packet/Carton Price override
 */
@Composable
fun BottleCostingFormDialog(
    bottleSize: BottleSize,
    initialPackingType: CostingPackingType,
    savedCostings: List<BottleCostingRecord>,
    todayDate: String,
    onDismiss: () -> Unit,
    onSave: (BottleCostingRecord) -> Unit
) {
    val cleanSizeName = remember(bottleSize) { cleanBaseBottleName(bottleSize.name) }
    val isMultiTimeUse = remember(bottleSize) {
        bottleSize.usageType == BottleUsageType.MULTIPLE_TIME || bottleSize.isReturnableBottle
    }

    var packingType by remember(bottleSize.id, initialPackingType) { mutableStateOf(initialPackingType) }
    val existingRecord = remember(savedCostings, bottleSize.id, packingType) {
        savedCostings.find {
            it.bottleSizeId.equals(bottleSize.id, ignoreCase = true) && it.packingType == packingType
        }
    }

    var packQtyText by remember { mutableStateOf("1") }
    var bottlePriceText by remember { mutableStateOf("") }
    var labelPriceText by remember { mutableStateOf("") }
    var sealPriceText by remember { mutableStateOf("") }
    var waterText by remember { mutableStateOf("") }
    var capText by remember { mutableStateOf("") }

    var cartonPolyText by remember { mutableStateOf("") }
    var cartonTapeText by remember { mutableStateOf("") }
    var laborText by remember { mutableStateOf("") }
    var deliveryText by remember { mutableStateOf("") }
    var miscText by remember { mutableStateOf("") }

    var confirmedPriceText by remember { mutableStateOf("") }
    var confirmedManuallyEdited by remember { mutableStateOf(false) }

    LaunchedEffect(bottleSize.id, packingType, existingRecord?.timestamp) {
        val rec = existingRecord
        if (rec != null) {
            packQtyText = (if (packingType == CostingPackingType.SINGLE) 1 else rec.packQty.coerceAtLeast(1)).toString()
            bottlePriceText = cleanCostingNumber(if (rec.usesDetailedCosting) rec.bottlePrice else rec.bottlePurchaseRate)
            labelPriceText = cleanCostingNumber(rec.labelPrice)
            sealPriceText = cleanCostingNumber(rec.sealPrice)
            waterText = cleanCostingNumber(if (rec.usesDetailedCosting) rec.waterFillingCost else rec.fillingRate)
            capText = cleanCostingNumber(rec.capCost)
            cartonPolyText = cleanCostingNumber(if (rec.usesDetailedCosting) rec.cartonCost else rec.cartonPolytheneCost)
            cartonTapeText = cleanCostingNumber(rec.tapeCost)
            laborText = cleanCostingNumber(rec.labourCost)
            deliveryText = cleanCostingNumber(rec.deliveryCost)
            miscText = cleanCostingNumber(rec.miscCost)
            val savedConfirmed = rec.confirmedPacketCost.takeIf { it > 0.0 } ?: rec.effectiveUnitCostForPnl()
            confirmedPriceText = cleanCostingNumber(savedConfirmed)
            confirmedManuallyEdited = rec.confirmedPacketCost > 0.0 &&
                abs(rec.confirmedPacketCost - rec.calculatedPackCost) > 0.01
        } else {
            packQtyText = defaultPackQtyFor(bottleSize, packingType).toString()
            bottlePriceText = ""
            labelPriceText = ""
            sealPriceText = ""
            waterText = ""
            capText = ""
            cartonPolyText = ""
            cartonTapeText = ""
            laborText = ""
            deliveryText = ""
            miscText = ""
            confirmedPriceText = ""
            confirmedManuallyEdited = false
        }
    }

    val effectivePackQty = if (packingType == CostingPackingType.SINGLE) {
        1
    } else {
        (packQtyText.toIntOrNull() ?: defaultPackQtyFor(bottleSize, packingType)).coerceAtLeast(1)
    }

    val bottleVal = bottlePriceText.toDoubleOrNull() ?: 0.0
    val labelVal = labelPriceText.toDoubleOrNull() ?: 0.0
    val sealVal = sealPriceText.toDoubleOrNull() ?: 0.0
    val waterVal = waterText.toDoubleOrNull() ?: 0.0
    val capVal = capText.toDoubleOrNull() ?: 0.0

    val cartonVal = cartonPolyText.toDoubleOrNull() ?: 0.0
    val tapeVal = cartonTapeText.toDoubleOrNull() ?: 0.0
    val laborVal = laborText.toDoubleOrNull() ?: 0.0
    val deliveryVal = deliveryText.toDoubleOrNull() ?: 0.0
    val miscVal = miscText.toDoubleOrNull() ?: 0.0

    val individualPerBottle = bottleVal + labelVal + sealVal + waterVal + capVal
    val packCostSum = cartonVal + tapeVal + laborVal + deliveryVal + miscVal
    val autoTotal = (individualPerBottle * effectivePackQty) + packCostSum

    LaunchedEffect(autoTotal) {
        if (!confirmedManuallyEdited) {
            confirmedPriceText = cleanCostingNumber(autoTotal)
        }
    }

    val confirmLabel = when (packingType) {
        CostingPackingType.SINGLE -> "Confirm Bottle Price (Rs.)"
        CostingPackingType.PACKET -> "Confirm Packet Price (Rs.)"
        CostingPackingType.CARTON -> "Confirm Carton Price (Rs.)"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 480.dp)
                .testTag("bottle_costing_form_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WaterNavyPrimary)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$cleanSizeName • ${packingType.label}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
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

                // Compact Scrollable Form Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Packing Mode Selector (Single | Packet | Carton)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CostingPackingType.values().forEach { mode ->
                            val selected = packingType == mode
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) WaterNavyPrimary else Color(0xFFF1F5F9),
                                border = if (selected) null else BorderStroke(1.dp, BorderLight),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { packingType = mode }
                                    .testTag("packing_mode_${mode.name.lowercase(Locale.ENGLISH)}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mode.shortLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color.White else WaterNavyPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Bottles per Packet / Carton selector (hidden for Single)
                    if (packingType != CostingPackingType.SINGLE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bottles / ${packingType.shortLabel}:",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyDark
                            )
                            listOf(6, 12, 24).forEach { count ->
                                val isSel = effectivePackQty == count
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (isSel) WaterNavyPrimary else Color(0xFFF8FAFC),
                                    border = if (isSel) null else BorderStroke(1.dp, BorderLight),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { packQtyText = count.toString() }
                                        .testTag("pack_qty_chip_$count")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = "$count",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSel) Color.White else WaterNavyPrimary
                                        )
                                    }
                                }
                            }
                            CompactFormTextField(
                                value = packQtyText,
                                onValueChange = { packQtyText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = "Qty",
                                placeholder = "12",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                height = 34.dp,
                                modifier = Modifier
                                    .width(64.dp)
                                    .testTag("pack_qty_input")
                            )
                        }
                    }

                    // HEADING 1: Individual Cost (Per Bottle)
                    CostingSectionLabel(
                        title = "Individual Cost",
                        trailing = if (effectivePackQty > 1) "Rs. ${formatPnlAmount(individualPerBottle)} × $effectivePackQty" else "Rs. ${formatPnlAmount(individualPerBottle)}"
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactCostField("Bottle Price", bottlePriceText, { bottlePriceText = filterCostingDecimal(it) }, "cost_bottle_price", Modifier.weight(1f))
                        CompactCostField("Label Price", labelPriceText, { labelPriceText = filterCostingDecimal(it) }, "cost_label_price", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactCostField("Seal Price", sealPriceText, { sealPriceText = filterCostingDecimal(it) }, "cost_seal_price", Modifier.weight(1f))
                        CompactCostField("Water", waterText, { waterText = filterCostingDecimal(it) }, "cost_water_filling", Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        CompactCostField("Cap", capText, { capText = filterCostingDecimal(it) }, "cost_cap_price", Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WaterSkyLight,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Per Bottle", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = TextSecondaryDark)
                                Text("Rs. ${formatPnlAmount(individualPerBottle)}", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyPrimary)
                            }
                        }
                    }

                    // HEADING 2: Packet / Carton Cost
                    CostingSectionLabel(
                        title = "Packet / Carton Cost",
                        trailing = "Rs. ${formatPnlAmount(packCostSum)}"
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactCostField("Carton / Poly Price", cartonPolyText, { cartonPolyText = filterCostingDecimal(it) }, "cost_carton", Modifier.weight(1f))
                        CompactCostField("Carton Tape", cartonTapeText, { cartonTapeText = filterCostingDecimal(it) }, "cost_tape", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactCostField("Labor Cost", laborText, { laborText = filterCostingDecimal(it) }, "cost_labor", Modifier.weight(1f))
                        CompactCostField("Delivery Cost", deliveryText, { deliveryText = filterCostingDecimal(it) }, "cost_delivery", Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        CompactCostField("Misc Cost", miscText, { miscText = filterCostingDecimal(it) }, "cost_misc", Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF1F5F9),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Pack Cost", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = TextSecondaryDark)
                                Text("Rs. ${formatPnlAmount(packCostSum)}", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyDark)
                            }
                        }
                    }

                    // Auto Calculated Total Strip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WaterSkyLight,
                        border = BorderStroke(1.dp, WaterAqua.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bottle_costing_auto_total")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto Total (${packingType.shortLabel})",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaterNavyDark
                            )
                            Text(
                                text = "Rs. ${formatPnlAmount(autoTotal)}",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary
                            )
                        }
                    }

                    // Confirm Bottle / Packet / Carton Price (Editable Override)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        CompactFormTextField(
                            value = confirmedPriceText,
                            onValueChange = {
                                confirmedPriceText = filterCostingDecimal(it)
                                confirmedManuallyEdited = true
                            },
                            label = confirmLabel,
                            placeholder = formatPnlAmount(autoTotal),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            height = 40.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_packet_cost_input")
                        )
                        if (confirmedManuallyEdited) {
                            OutlinedButton(
                                onClick = {
                                    confirmedManuallyEdited = false
                                    confirmedPriceText = cleanCostingNumber(autoTotal)
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("reset_auto_price_btn")
                            ) {
                                Text("Auto", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                            }
                        }
                    }
                }

                // Compact Action Footer
                HorizontalDivider(color = BorderLight)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                    }
                    Button(
                        onClick = {
                            val finalConfirmed = (confirmedPriceText.toDoubleOrNull() ?: autoTotal).coerceAtLeast(0.0)
                            val record = BottleCostingRecord(
                                id = existingRecord?.id ?: "",
                                bottleSizeId = bottleSize.id,
                                bottleSizeName = cleanSizeName,
                                packingType = packingType,
                                isMultiTimeUse = isMultiTimeUse,
                                packQty = effectivePackQty,
                                bottlePrice = bottleVal,
                                labelPrice = labelVal,
                                sealPrice = sealVal,
                                waterFillingCost = waterVal,
                                capCost = capVal,
                                cartonCost = cartonVal,
                                tapeCost = tapeVal,
                                labourCost = laborVal,
                                deliveryCost = deliveryVal,
                                miscCost = miscVal,
                                calculatedPackCost = autoTotal,
                                confirmedPacketCost = finalConfirmed,
                                usesDetailedCosting = true,
                                totalCostPerPackOrBottle = finalConfirmed,
                                salePrice = existingRecord?.salePrice?.takeIf { it > 0.0 } ?: bottleSize.defaultRefillPrice,
                                date = todayDate
                            )
                            onSave(record)
                        },
                        colors = waterPrimaryButtonColors(),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("save_bottle_costing_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Save", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CostingSectionLabel(
    title: String,
    trailing: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = WaterNavyPrimary
        )
        Text(
            text = trailing,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = WaterBlueDeep
        )
    }
}

@Composable
private fun CompactCostField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    CompactFormTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        placeholder = "0",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        height = 38.dp,
        modifier = modifier.testTag(tag)
    )
}
