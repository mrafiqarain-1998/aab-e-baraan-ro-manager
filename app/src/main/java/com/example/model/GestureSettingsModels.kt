package com.example.model

enum class SwipeShortcutAction(
    val label: String,
    val urduLabel: String,
    val deliverySupported: Boolean = true,
    val expenseSupported: Boolean = true
) {
    NONE("Disabled (Off)", "بند", true, true),
    APPROVE("Approve / Clear", "منظور / کلیئر", true, true),
    EDIT("Edit", "ایڈٹ کریں", true, true),
    PAY_NOW("Pay Now", "ادائیگی وصول", true, false),
    SHARE_PDF("Share PDF", "PDF شیئر", true, true),
    VIEW_DETAIL("Open Details", "تفصیل کھولیں", true, true),
    DELETE("Delete", "ڈیلیٹ کریں", true, true);

    companion object {
        fun deliveryOptions(): List<SwipeShortcutAction> = entries.filter { it.deliverySupported }
        fun expenseOptions(): List<SwipeShortcutAction> = entries.filter { it.expenseSupported }
    }
}

data class GestureShortcutSettings(
    val deliverySwipeRight: SwipeShortcutAction = SwipeShortcutAction.APPROVE,
    val deliverySwipeLeft: SwipeShortcutAction = SwipeShortcutAction.EDIT,
    val expenseSwipeRight: SwipeShortcutAction = SwipeShortcutAction.APPROVE,
    val expenseSwipeLeft: SwipeShortcutAction = SwipeShortcutAction.EDIT,
    val hapticFeedbackEnabled: Boolean = true
)
