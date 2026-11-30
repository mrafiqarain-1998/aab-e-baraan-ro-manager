package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SwipeShortcutAction
import com.example.ui.theme.*

data class QuickActionOption(
    val id: String,
    val label: String,
    val urduLabel: String = "",
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

fun swipeActionIcon(action: SwipeShortcutAction): ImageVector = when (action) {
    SwipeShortcutAction.NONE -> Icons.Default.DoNotDisturbOn
    SwipeShortcutAction.APPROVE -> Icons.Default.CheckCircle
    SwipeShortcutAction.EDIT -> Icons.Default.Edit
    SwipeShortcutAction.PAY_NOW -> Icons.Default.Payments
    SwipeShortcutAction.SHARE_PDF -> Icons.Default.PictureAsPdf
    SwipeShortcutAction.VIEW_DETAIL -> Icons.Default.Visibility
    SwipeShortcutAction.DELETE -> Icons.Default.DeleteOutline
}

fun swipeActionColor(action: SwipeShortcutAction): Color = when (action) {
    SwipeShortcutAction.NONE -> Color(0xFF94A3B8)
    SwipeShortcutAction.APPROVE -> SuccessGreen
    SwipeShortcutAction.EDIT -> WaterNavyPrimary
    SwipeShortcutAction.PAY_NOW -> Color(0xFF0284C7)
    SwipeShortcutAction.SHARE_PDF -> Color(0xFF4F46E5)
    SwipeShortcutAction.VIEW_DETAIL -> WaterBlueDeep
    SwipeShortcutAction.DELETE -> ErrorRed
}

/**
 * Modern Material 3 swipe wrapper for Delivery & Expense cards.
 * Triggers configurable Left / Right shortcut actions with haptic feedback and smoothly snaps back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableTransactionCard(
    itemKey: String,
    isSelectionMode: Boolean,
    rightAction: SwipeShortcutAction,
    leftAction: SwipeShortcutAction,
    canExecuteRight: Boolean,
    canExecuteLeft: Boolean,
    hapticEnabled: Boolean = true,
    onSwipeRight: () -> Unit,
    onSwipeLeft: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val allowRight = !isSelectionMode && rightAction != SwipeShortcutAction.NONE && canExecuteRight
    val allowLeft = !isSelectionMode && leftAction != SwipeShortcutAction.NONE && canExecuteLeft

    if (!allowRight && !allowLeft) {
        Box(modifier = modifier) { content() }
        return
    }

    val haptic = LocalHapticFeedback.current
    val latestOnRight by rememberUpdatedState(onSwipeRight)
    val latestOnLeft by rememberUpdatedState(onSwipeLeft)
    val latestAllowRight by rememberUpdatedState(allowRight)
    val latestAllowLeft by rememberUpdatedState(allowLeft)
    val latestHapticEnabled by rememberUpdatedState(hapticEnabled)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            when (targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (latestAllowRight) {
                        if (latestHapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        latestOnRight()
                    }
                    false // Always snap back cleanly
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (latestAllowLeft) {
                        if (latestHapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        latestOnLeft()
                    }
                    false // Always snap back cleanly
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.34f }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = allowRight,
        enableDismissFromEndToStart = allowLeft,
        modifier = modifier.testTag("swipe_card_$itemKey"),
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val activeAction = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> rightAction
                SwipeToDismissBoxValue.EndToStart -> leftAction
                else -> SwipeShortcutAction.NONE
            }
            val bgColor by animateColorAsState(
                targetValue = if (activeAction == SwipeShortcutAction.NONE) {
                    Color.Transparent
                } else {
                    swipeActionColor(activeAction)
                },
                label = "swipe_bg_$itemKey"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) 1.16f else 0.92f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "swipe_icon_scale_$itemKey"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .padding(horizontal = 16.dp),
                contentAlignment = when (dir) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
            ) {
                if (activeAction != SwipeShortcutAction.NONE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.scale(iconScale)
                    ) {
                        if (dir == SwipeToDismissBoxValue.StartToEnd) {
                            Icon(
                                imageVector = swipeActionIcon(activeAction),
                                contentDescription = activeAction.label,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = activeAction.label,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else {
                            Text(
                                text = activeAction.label,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Icon(
                                imageVector = swipeActionIcon(activeAction),
                                contentDescription = activeAction.label,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    ) {
        content()
    }
}

/**
 * Modern floating contextual bulk-action bar for multi-selected Deliveries or Expenses.
 */
@Composable
fun MultiSelectActionBar(
    visible: Boolean,
    selectedCount: Int,
    totalCount: Int,
    canApprove: Boolean,
    approvableCount: Int,
    canDelete: Boolean,
    onToggleSelectAll: () -> Unit,
    onApproveSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = visible) {
        onClearSelection()
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = WaterNavyDark,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, WaterCyanBright.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("multi_select_action_bar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("multi_select_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Exit Selection Mode",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "$selectedCount Selected",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Tap cards to select or unselect",
                                color = WaterSkyLight.copy(alpha = 0.8f),
                                fontSize = 9.sp
                            )
                        }
                    }

                    val allSelected = totalCount > 0 && selectedCount >= totalCount
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clickable(onClick = onToggleSelectAll)
                            .testTag("multi_select_toggle_all_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                                contentDescription = if (allSelected) "Unselect All" else "Select All",
                                tint = WaterCyanBright,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (allSelected) "Clear All" else "Select All ($totalCount)",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canApprove) {
                        Button(
                            onClick = onApproveSelected,
                            enabled = selectedCount > 0 && approvableCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SuccessGreen,
                                contentColor = Color.White,
                                disabledContainerColor = Color.White.copy(alpha = 0.12f),
                                disabledContentColor = Color.White.copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("multi_select_approve_btn")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (approvableCount > 0) "Approve ($approvableCount)" else "Already Approved",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (canDelete) {
                        Button(
                            onClick = onDeleteSelected,
                            enabled = selectedCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ErrorRed,
                                contentColor = Color.White,
                                disabledContainerColor = Color.White.copy(alpha = 0.12f),
                                disabledContentColor = Color.White.copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("multi_select_delete_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Delete ($selectedCount)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Leading animated selection checkbox pill shown on cards in Multi-Select mode.
 */
@Composable
fun CardSelectionIndicator(
    isSelectionMode: Boolean,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = isSelectionMode, modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = if (isSelected) WaterNavyPrimary else Color.Transparent,
            border = BorderStroke(1.8.dp, if (isSelected) WaterNavyPrimary else TextMuted),
            modifier = Modifier
                .padding(end = 6.dp)
                .size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Modern Material 3 Modal Bottom Sheet triggered by Long-Press on any Delivery or Expense card.
 * Exposes detail-screen actions directly in a clean 2-column grid for instant productivity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionQuickActionSheet(
    voucherBadge: String,
    title: String,
    subtitle: String,
    amountText: String,
    amountColor: Color,
    actions: List<QuickActionOption>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = BorderLight) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Summary Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = WaterSkyLight.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WaterNavyPrimary
                            ) {
                                Text(
                                    text = voucherBadge,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            fontSize = 10.sp,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = amountText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = amountColor,
                        maxLines = 1
                    )
                }
            }

            // 2-Column Action Grid
            val visibleActions = actions.filter { it.enabled }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleActions.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { option ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = option.containerColor,
                                border = BorderStroke(1.dp, option.contentColor.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clickable {
                                        onDismiss()
                                        option.onClick()
                                    }
                                    .testTag("quick_action_${option.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = option.contentColor.copy(alpha = 0.14f),
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = option.icon,
                                                contentDescription = option.label,
                                                tint = option.contentColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = option.contentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (option.urduLabel.isNotBlank()) {
                                            Text(
                                                text = option.urduLabel,
                                                fontSize = 9.sp,
                                                color = option.contentColor.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Confirmation dialog for Bulk Delete of Deliveries or Expenses.
 */
@Composable
fun BulkDeleteConfirmationDialog(
    entityLabel: String,
    count: Int,
    totalAmount: Double,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = ErrorRed,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Delete $count $entityLabel?",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = WaterNavyDark
            )
        },
        text = {
            Text(
                text = "You are about to permanently delete $count selected $entityLabel (Total: Rs. ${kotlin.math.round(totalAmount).toLong()}). Related stock and customer balances will be reversed automatically.",
                fontSize = 11.5.sp,
                color = TextSecondaryDark,
                lineHeight = 16.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("confirm_bulk_delete_btn")
            ) {
                Text("Delete All ($count)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
            }
        },
        containerColor = Color.White,
        shape = RoundedCornerShape(16.dp)
    )
}
