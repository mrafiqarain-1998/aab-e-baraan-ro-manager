package com.example.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.example.model.ExpenseCategory
import com.example.model.ExpenseType
import com.example.model.PaymentSource
import com.example.ui.screens.ExpenseStatusFilter
import com.example.ui.theme.*

@Composable
fun ExpenseFilterDialog(
    categories: List<ExpenseCategory>,
    initialTypes: Set<ExpenseType>,
    initialCategoryIds: Set<String>,
    initialStatuses: Set<ExpenseStatusFilter>,
    initialPaymentSources: Set<PaymentSource>,
    onApply: (
        types: Set<ExpenseType>,
        categoryIds: Set<String>,
        statuses: Set<ExpenseStatusFilter>,
        sources: Set<PaymentSource>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var tempTypes by remember { mutableStateOf(initialTypes) }
    var tempCategoryIds by remember { mutableStateOf(initialCategoryIds) }
    var tempStatuses by remember { mutableStateOf(initialStatuses) }
    var tempSources by remember { mutableStateOf(initialPaymentSources) }

    val typeItems = remember {
        listOf(
            MultiSelectDropdownItem(ExpenseType.OPEX, "OPEX", WaterNavyPrimary),
            MultiSelectDropdownItem(ExpenseType.CAPEX, "CAPEX", Color(0xFF6A1B9A))
        )
    }

    val categoryItems = remember(categories, tempTypes) {
        categories
            .filter { cat -> tempTypes.isEmpty() || cat.type in tempTypes }
            .distinctBy { it.name.trim().lowercase() }
            .sortedBy { it.name.lowercase() }
            .map { cat ->
                MultiSelectDropdownItem(
                    value = cat.id,
                    label = cat.name,
                    badgeColor = WaterNavyPrimary
                )
            }
    }

    val statusItems = remember {
        listOf(
            MultiSelectDropdownItem(ExpenseStatusFilter.VERIFIED, "Verified", SuccessGreen),
            MultiSelectDropdownItem(ExpenseStatusFilter.PENDING, "Pending", WarningOrange)
        )
    }

    val sourceItems = remember {
        listOf(
            MultiSelectDropdownItem(PaymentSource.PAY_FROM_SALE, "From Sale", WaterNavyPrimary),
            MultiSelectDropdownItem(PaymentSource.PAY_FROM_INVESTMENT, "Investment", Color(0xFF00796B))
        )
    }

    CompactFilterDialogContainer(
        title = "Filter Expenses",
        hasActiveFilters = tempTypes.isNotEmpty() || tempCategoryIds.isNotEmpty() ||
            tempStatuses.isNotEmpty() || tempSources.isNotEmpty(),
        onClearAll = {
            tempTypes = emptySet()
            tempCategoryIds = emptySet()
            tempStatuses = emptySet()
            tempSources = emptySet()
        },
        onApply = {
            onApply(tempTypes, tempCategoryIds, tempStatuses, tempSources)
        },
        onDismiss = onDismiss,
        testTag = "expense_filter_dialog"
    ) {
        MultiSelectDropdownField(
            label = "Expense Type",
            placeholder = "All",
            items = typeItems,
            selectedValues = tempTypes,
            onToggleValue = { t ->
                val nextTypes = if (t in tempTypes) tempTypes - t else tempTypes + t
                tempTypes = nextTypes
                if (nextTypes.isNotEmpty() && tempCategoryIds.isNotEmpty()) {
                    val allowedIds = categories
                        .filter { it.type in nextTypes }
                        .map { it.id }
                        .toSet()
                    tempCategoryIds = tempCategoryIds.intersect(allowedIds)
                }
            },
            searchable = false,
            fieldTestTag = "expense_filter_type_dropdown"
        )

        MultiSelectDropdownField(
            label = "Category",
            placeholder = "All Categories",
            items = categoryItems,
            selectedValues = tempCategoryIds,
            onToggleValue = { id ->
                tempCategoryIds = if (id in tempCategoryIds) tempCategoryIds - id else tempCategoryIds + id
            },
            searchable = true,
            fieldTestTag = "expense_filter_category_dropdown"
        )

        MultiSelectDropdownField(
            label = "Verification Status",
            placeholder = "All",
            items = statusItems,
            selectedValues = tempStatuses,
            onToggleValue = { st ->
                tempStatuses = if (st in tempStatuses) tempStatuses - st else tempStatuses + st
            },
            searchable = false,
            fieldTestTag = "expense_filter_status_dropdown"
        )

        MultiSelectDropdownField(
            label = "Payment Source",
            placeholder = "All",
            items = sourceItems,
            selectedValues = tempSources,
            onToggleValue = { src ->
                tempSources = if (src in tempSources) tempSources - src else tempSources + src
            },
            searchable = false,
            fieldTestTag = "expense_filter_source_dropdown"
        )
    }
}
