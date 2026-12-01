package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*

data class MultiSelectDropdownItem<T>(
    val value: T,
    val label: String,
    val badgeColor: Color = WaterNavyPrimary
)

/**
 * Smart, compact, center-aligned filter dialog container with minimal chrome and zero clutter.
 */
@Composable
fun CompactFilterDialogContainer(
    title: String,
    hasActiveFilters: Boolean,
    onClearAll: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp)
                    .heightIn(max = 560.dp)
                    .testTag(testTag)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header: Centered title + optional Clear action
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaterNavyDark,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.Center)
                        )
                        if (hasActiveFilters) {
                            Text(
                                text = "Clear",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ErrorRed,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .clickable { onClearAll() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("${testTag}_clear_btn")
                            )
                        }
                    }

                    HorizontalDivider(color = DividerColor)

                    // Filter Fields (scrollable so Cancel/Apply remain visible even with many selected chips)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )

                    HorizontalDivider(color = DividerColor)

                    // Bottom Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, BorderLight),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondaryDark,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = onApply,
                            colors = waterPrimaryButtonColors(),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("${testTag}_apply_btn")
                        ) {
                            Text(
                                text = "Apply",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact multi-select dropdown field:
 * - Shows selected items as removable pills inside the field itself (1st, 2nd, etc.).
 * - Tapping opens a dropdown menu with checkboxes; selecting an item keeps the dropdown open
 *   so multiple items can be picked seamlessly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MultiSelectDropdownField(
    label: String,
    placeholder: String,
    items: List<MultiSelectDropdownItem<T>>,
    selectedValues: Set<T>,
    onToggleValue: (T) -> Unit,
    searchable: Boolean = false,
    fieldTestTag: String = "",
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }

    val selectedItems = remember(items, selectedValues) {
        items.filter { it.value in selectedValues }
    }
    val visibleDropdownItems = remember(items, searchText, searchable) {
        val q = searchText.trim().lowercase()
        if (!searchable || q.isEmpty()) items
        else items.filter { it.label.lowercase().contains(q) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = WaterNavyPrimary,
            maxLines = 1
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = WaterSkySurface.copy(alpha = 0.55f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (expanded || selectedItems.isNotEmpty()) WaterNavyPrimary else BorderLight
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable { expanded = true }
                    .let { if (fieldTestTag.isNotBlank()) it.testTag(fieldTestTag) else it }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (selectedItems.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 11.sp,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            selectedItems.forEach { sel ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = sel.badgeColor.copy(alpha = 0.13f),
                                    border = BorderStroke(0.7.dp, sel.badgeColor.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = sel.label,
                                            fontSize = 9.8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = sel.badgeColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove ${sel.label}",
                                            tint = sel.badgeColor,
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clickable { onToggleValue(sel.value) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Open $label",
                        tint = WaterNavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = {
                    expanded = false
                    searchText = ""
                },
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 300.dp)
                    .heightIn(max = 260.dp)
                    .background(Color.White)
            ) {
                if (searchable) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        CompactFormTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            placeholder = "Search...",
                            height = 34.dp,
                            trailingIcon = if (searchText.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchText = "" },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Clear",
                                            tint = TextSecondaryDark,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    HorizontalDivider(color = DividerColor)
                }

                if (visibleDropdownItems.isEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "No match",
                                fontSize = 10.5.sp,
                                color = TextMuted
                            )
                        },
                        onClick = {},
                        enabled = false
                    )
                } else {
                    visibleDropdownItems.forEach { item ->
                        val isChecked = item.value in selectedValues
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (isChecked) item.badgeColor else TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isChecked) WaterNavyDark else TextPrimaryDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            },
                            onClick = { onToggleValue(item.value) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }

                HorizontalDivider(color = DividerColor)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expanded = false
                            searchText = ""
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Done",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = WaterNavyPrimary
                    )
                }
            }
        }
    }
}
