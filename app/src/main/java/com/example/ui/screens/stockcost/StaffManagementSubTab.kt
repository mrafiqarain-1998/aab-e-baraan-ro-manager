package com.example.ui.screens.stockcost

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.*
import com.example.ui.components.CompactDropdownField
import com.example.ui.components.CompactFormTextField
import com.example.ui.components.MobileFormDialog
import com.example.ui.theme.*
import com.example.util.AppHaptics
import com.example.viewmodel.WaterPlantViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val WORKER_DESIGNATIONS = listOf(
    "Plant Operator",
    "Delivery Driver",
    "Delivery Rider",
    "Helper / Loader",
    "Supervisor",
    "Cashier / Clerk",
    "Security Guard",
    "Worker"
)

@Composable
fun StaffManagementSubTab(
    viewModel: WaterPlantViewModel,
    isAdmin: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val workers by viewModel.plantWorkers.collectAsState()
    val expenses by viewModel.expenses.collectAsState()

    val canAddStaff = isAdmin ||
        viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.ADD) ||
        viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.MANAGE)
    val canEditStaff = isAdmin ||
        viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.EDIT) ||
        viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.MANAGE)
    val canDeleteStaff = isAdmin ||
        viewModel.hasPermission(AppModule.PLANT_STAFF, PermissionAction.DELETE)

    var monthOffset by remember { mutableStateOf(0) }
    val selectedMonthKey = remember(monthOffset) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, monthOffset)
        SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
    }
    val selectedMonthLabel = remember(monthOffset) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, monthOffset)
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    var showAddWorkerDialog by remember { mutableStateOf(false) }
    var workerForDetails by remember { mutableStateOf<PlantWorker?>(null) }
    var workerToEdit by remember { mutableStateOf<PlantWorker?>(null) }
    var workerToToggleActive by remember { mutableStateOf<PlantWorker?>(null) }
    var workerToDelete by remember { mutableStateOf<PlantWorker?>(null) }

    val summariesByWorkerId = remember(workers, expenses, selectedMonthKey) {
        workers.associate { worker ->
            worker.id to viewModel.getWorkerMonthlySalarySummary(worker.id, selectedMonthKey)
        }
    }

    val activeWorkers = remember(workers) { workers.filter { it.active } }
    val activeWorkersInMonth = remember(activeWorkers, summariesByWorkerId) {
        activeWorkers.filter { summariesByWorkerId[it.id]?.joinedAfterMonth != true }
    }
    val totalMonthlyPayroll = remember(activeWorkers, summariesByWorkerId) {
        activeWorkers.sumOf { summariesByWorkerId[it.id]?.payableSalaryForMonth ?: 0.0 }
    }
    val totalPaidThisMonth = remember(activeWorkers, summariesByWorkerId) {
        activeWorkers.sumOf { summariesByWorkerId[it.id]?.paidOrAdvanceThisMonth ?: 0.0 }
    }
    val totalRemainingThisMonth = remember(activeWorkers, summariesByWorkerId) {
        activeWorkers.sumOf { summariesByWorkerId[it.id]?.remainingSalary ?: 0.0 }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(WaterSkySurface)
            .testTag("staff_management_sub_tab"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Payroll Summary Banner + Month Switcher
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = WaterNavyPrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Staff Payroll & Directory",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "عملے کی تفصیلات، عہدہ، شمولیت کی تاریخ، تنخواہ اور ایڈوانس",
                                color = WaterSkyLight,
                                fontSize = 9.5.sp
                            )
                        }
                        Icon(
                            Icons.Default.Badge,
                            contentDescription = null,
                            tint = WaterCyanBright,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Month selector strip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WaterNavyDark.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { monthOffset -= 1 },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous Month",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = selectedMonthLabel,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            IconButton(
                                onClick = { if (monthOffset < 0) monthOffset += 1 },
                                enabled = monthOffset < 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next Month",
                                    tint = if (monthOffset < 0) Color.White else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // 3 KPI tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StaffKpiTile(
                            label = "Payable Salary",
                            value = "Rs. ${totalMonthlyPayroll.toInt()}",
                            sub = "${activeWorkersInMonth.size}/${activeWorkers.size} Counted",
                            valueColor = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        StaffKpiTile(
                            label = "Paid / Advance",
                            value = "Rs. ${totalPaidThisMonth.toInt()}",
                            sub = selectedMonthKey,
                            valueColor = WaterSkyButton,
                            modifier = Modifier.weight(1f)
                        )
                        StaffKpiTile(
                            label = "Remaining",
                            value = "Rs. ${totalRemainingThisMonth.toInt()}",
                            sub = "Payable",
                            valueColor = Color(0xFFFDE68A),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Staff List Heading + Add Staff Button (matches User Accounts row)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Staff Members (${workers.size})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        color = WaterNavyDark
                    )
                    Text(
                        text = "${activeWorkers.size} Active • ${workers.size - activeWorkers.size} Inactive",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondaryDark
                    )
                }

                if (canAddStaff) {
                    Button(
                        onClick = { showAddWorkerDialog = true },
                        colors = waterPrimaryButtonColors(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("btn_add_plant_worker")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add Staff",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. Clean Structured Staff Table (matches User Management list table: S# | Initial | Name + Designation | Joining Date | Status | 3-Dots)
        if (workers.isEmpty()) {
            item {
                EmptyStateCard(
                    message = "No staff members added yet.",
                    urduMessage = "عملے کا نام، عہدہ، شمولیت کی تاریخ اور ماہانہ تنخواہ شامل کرنے کے لیے Add Staff دبائیں"
                )
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, BorderLight),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_table_card")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Table Header Bar
                        Surface(
                            color = WaterNavyPrimary.copy(alpha = 0.07f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "S#",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WaterNavyPrimary,
                                    modifier = Modifier.width(24.dp)
                                )
                                Text(
                                    text = "Staff & Designation",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WaterNavyPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Joined",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WaterNavyPrimary,
                                    modifier = Modifier.width(68.dp)
                                )
                                Text(
                                    text = "Status",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = WaterNavyPrimary,
                                    modifier = Modifier.width(50.dp)
                                )
                                Spacer(modifier = Modifier.width(28.dp))
                            }
                        }

                        HorizontalDivider(color = BorderLight)

                        workers.forEachIndexed { index, worker ->
                            val summary = summariesByWorkerId[worker.id] ?: WorkerSalarySummary(
                                workerId = worker.id,
                                workerName = worker.name,
                                month = selectedMonthKey,
                                monthlySalary = worker.monthlySalary,
                                fullMonthlySalary = worker.monthlySalary,
                                payableSalaryForMonth = worker.monthlySalary,
                                paidOrAdvanceThisMonth = 0.0,
                                remainingSalary = worker.monthlySalary
                            )
                            var showRowMenu by remember(worker.id) { mutableStateOf(false) }

                            val initialLetter = worker.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                            val circleBg = if (worker.active) Color(0xFFE0F2FE) else ErrorRedLight
                            val circleFg = if (worker.active) WaterNavyPrimary else ErrorRed

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (worker.active) Color.White else Color(0xFFFEF2F2).copy(alpha = 0.35f))
                                    .clickable { workerForDetails = worker }
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                                    .testTag("worker_row_${worker.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 1. S#
                                Text(
                                    text = "${index + 1}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondaryDark,
                                    modifier = Modifier.width(22.dp)
                                )

                                // 2. Initial Circle (matches User table)
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(circleBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initialLetter,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = circleFg
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // 3. Name + Designation stacked neatly
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(
                                        text = worker.name,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (worker.active) WaterNavyDark else TextSecondaryDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = worker.designation.ifBlank { "Worker" },
                                        fontSize = 9.sp,
                                        color = TextSecondaryDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // 4. Joining Date + Compact Salary line
                                Column(
                                    modifier = Modifier.width(68.dp).padding(end = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = worker.joiningDate.ifBlank { "—" },
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (summary.joinedAfterMonth) "Not joined" else "Rs.${summary.payableSalaryForMonth.toInt()}",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (summary.joinedAfterMonth) TextMuted else WaterBlueDeep,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // 5. Status Pill
                                Box(modifier = Modifier.width(50.dp), contentAlignment = Alignment.CenterStart) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (worker.active) SuccessGreenLight else ErrorRedLight
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (worker.active) SuccessGreen else ErrorRed)
                                            )
                                            Text(
                                                text = if (worker.active) "Active" else "Off",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (worker.active) SuccessGreen else ErrorRed,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                // 6. Action 3-Dots Menu
                                Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.CenterEnd) {
                                    IconButton(
                                        onClick = { showRowMenu = true },
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("worker_action_btn_${worker.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "Staff Actions",
                                            tint = WaterNavyPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showRowMenu,
                                        onDismissRequest = { showRowMenu = false },
                                        containerColor = Color.White
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Details & Salary", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary) },
                                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                showRowMenu = false
                                                workerForDetails = worker
                                            }
                                        )
                                        if (canEditStaff) {
                                            DropdownMenuItem(
                                                text = { Text("Edit Staff", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = WaterBlueDeep) },
                                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = WaterBlueDeep, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    showRowMenu = false
                                                    workerToEdit = worker
                                                }
                                            )
                                        }
                                        if (canEditStaff || canDeleteStaff) {
                                            HorizontalDivider(color = BorderLight.copy(alpha = 0.7f))
                                        }
                                        if (canEditStaff) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        if (worker.active) "Mark Inactive" else "Mark Active",
                                                        fontSize = 11.sp,
                                                        color = if (worker.active) WarningOrange else SuccessGreen,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        if (worker.active) Icons.Default.PauseCircle else Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (worker.active) WarningOrange else SuccessGreen,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showRowMenu = false
                                                    workerToToggleActive = worker
                                                }
                                            )
                                        }
                                        if (canDeleteStaff) {
                                            DropdownMenuItem(
                                                text = { Text("Delete", fontSize = 11.sp, color = ErrorRed, fontWeight = FontWeight.Bold) },
                                                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    showRowMenu = false
                                                    workerToDelete = worker
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (index < workers.lastIndex) {
                                HorizontalDivider(color = BorderLight.copy(alpha = 0.65f), thickness = 0.6.dp)
                            }
                        }
                    }
                }
            }
        }

        // 4. Compact Tip Footer
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = WaterSkyLight,
                border = BorderStroke(1.dp, WaterSkyButton.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = WaterNavyPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Tip: Expenses tab mein 'Staff Salary' select kar k staff chunein — salary ya advance khud remaining balance se minus ho jayegi.",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WaterNavyDark,
                        lineHeight = 12.5.sp
                    )
                }
            }
        }
    }

    // Staff Detail & Salary Window (opened on row tap or 3-dots -> "Details & Salary")
    workerForDetails?.let { clickedWorker ->
        val liveWorker = workers.find { it.id == clickedWorker.id } ?: clickedWorker
        val summary = summariesByWorkerId[liveWorker.id] ?: WorkerSalarySummary(
            workerId = liveWorker.id,
            workerName = liveWorker.name,
            month = selectedMonthKey,
            monthlySalary = liveWorker.monthlySalary,
            fullMonthlySalary = liveWorker.monthlySalary,
            payableSalaryForMonth = liveWorker.monthlySalary,
            paidOrAdvanceThisMonth = 0.0,
            remainingSalary = liveWorker.monthlySalary
        )
        StaffDetailDialog(
            worker = liveWorker,
            summary = summary,
            monthLabel = selectedMonthLabel,
            canEdit = canEditStaff,
            canDelete = canDeleteStaff,
            onDismiss = { workerForDetails = null },
            onEdit = {
                workerForDetails = null
                workerToEdit = liveWorker
            },
            onRequestToggleActive = {
                workerForDetails = null
                workerToToggleActive = liveWorker
            },
            onRequestDelete = {
                workerForDetails = null
                workerToDelete = liveWorker
            }
        )
    }

    // Add / Edit Worker Dialog
    if (showAddWorkerDialog || workerToEdit != null) {
        val editing = workerToEdit
        StaffWorkerFormDialog(
            existing = editing,
            onDismiss = {
                showAddWorkerDialog = false
                workerToEdit = null
            },
            onSave = { savedWorker ->
                if (editing == null) {
                    viewModel.addPlantWorker(savedWorker) { ok, msg ->
                        if (ok) AppHaptics.performSave(view)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        if (ok) showAddWorkerDialog = false
                    }
                } else {
                    viewModel.updatePlantWorker(savedWorker) { ok, msg ->
                        if (ok) AppHaptics.performSave(view)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        if (ok) workerToEdit = null
                    }
                }
            }
        )
    }

    // Confirmation Dialog for Mark Inactive / Active
    workerToToggleActive?.let { target ->
        val willDeactivate = target.active
        AlertDialog(
            onDismissRequest = { workerToToggleActive = null },
            containerColor = Color.White,
            titleContentColor = if (willDeactivate) WarningOrange else SuccessGreen,
            textContentColor = TextPrimaryDark,
            title = {
                Text(
                    text = if (willDeactivate) "Mark Staff Inactive?" else "Mark Staff Active?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = if (willDeactivate) WarningOrange else SuccessGreen
                )
            },
            text = {
                Text(
                    text = if (willDeactivate) {
                        "Mark '${target.name}' as Inactive? Their monthly salary will no longer be counted in active payroll.\nکیا آپ اس اسٹاف ممبر کو ان ایکٹو کرنا چاہتے ہیں؟"
                    } else {
                        "Mark '${target.name}' as Active again?\nکیا آپ اس اسٹاف ممبر کو دوبارہ ایکٹو کرنا چاہتے ہیں؟"
                    },
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePlantWorker(target.copy(active = !target.active)) { ok, msg ->
                            if (ok) AppHaptics.performSave(view)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (ok) workerToToggleActive = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (willDeactivate) WarningOrange else SuccessGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (willDeactivate) "Mark Inactive" else "Mark Active", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { workerToToggleActive = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }

    // Confirmation Dialog for Delete Staff Member
    workerToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { workerToDelete = null },
            containerColor = Color.White,
            titleContentColor = ErrorRed,
            textContentColor = TextPrimaryDark,
            title = {
                Text("Delete ${target.name}?", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = ErrorRed)
            },
            text = {
                Text(
                    "Delete '${target.name}' from Staff? Past salary vouchers in Expenses will remain safe.\nکیا آپ یہ اسٹاف ممبر حذف کرنا چاہتے ہیں؟",
                    fontSize = 11.sp,
                    color = TextPrimaryDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlantWorker(target.id) { ok, msg ->
                            if (ok) AppHaptics.performDelete(view)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (ok) workerToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { workerToDelete = null }) {
                    Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                }
            }
        )
    }
}

@Composable
private fun StaffDetailDialog(
    worker: PlantWorker,
    summary: WorkerSalarySummary,
    monthLabel: String,
    canEdit: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onRequestToggleActive: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val isJoinedAfterMonth = summary.joinedAfterMonth
    val isProrated = !isJoinedAfterMonth && summary.workingDaysInMonth in 1 until summary.totalDaysInMonth
    val isFullyPaid = !isJoinedAfterMonth && summary.payableSalaryForMonth > 0.0 && summary.remainingSalary <= 0.0
    val hasAdvance = summary.paidOrAdvanceThisMonth > 0.0
    val initialChar = worker.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WaterSkySurface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 480.dp)
                .testTag("staff_detail_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Surface(color = WaterNavyPrimary, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (worker.active) Color(0xFFE0F2FE) else ErrorRedLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initialChar,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (worker.active) WaterNavyPrimary else ErrorRed
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = worker.name,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (worker.active) SuccessGreen else ErrorRed
                                ) {
                                    Text(
                                        text = if (worker.active) "Active" else "Inactive",
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${worker.designation.ifBlank { "Worker" }} • Joined ${worker.joiningDate.ifBlank { "—" }}",
                                fontSize = 9.5.sp,
                                color = WaterCyanBright,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Profile Info Card
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Staff Details", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyPrimary)
                            StaffDetailInfoRow("Designation", worker.designation.ifBlank { "Worker" })
                            StaffDetailInfoRow("Joining Date", worker.joiningDate.ifBlank { "—" })
                            StaffDetailInfoRow("Base Monthly Salary", "Rs. ${worker.monthlySalary.toInt()}")
                            if (worker.phone.isNotBlank()) StaffDetailInfoRow("Phone", worker.phone)
                            if (worker.cnic.isNotBlank()) StaffDetailInfoRow("CNIC / NIC", worker.cnic)
                            if (worker.notes.isNotBlank()) StaffDetailInfoRow("Notes", worker.notes)
                        }
                    }

                    // Monthly Salary Breakdown Card
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Salary Breakdown", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = WaterNavyPrimary)
                                Surface(shape = RoundedCornerShape(6.dp), color = WaterSkyLight) {
                                    Text(
                                        text = monthLabel,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WaterNavyPrimary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (isJoinedAfterMonth) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFF1F5F9),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Joined on ${worker.joiningDate} — not counted in $monthLabel payroll.",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextSecondaryDark,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(0.6.dp, BorderLight),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = when {
                                                isJoinedAfterMonth -> "Payable (0d)"
                                                isProrated -> "Payable (${summary.workingDaysInMonth}/${summary.totalDaysInMonth}d)"
                                                else -> "Payable"
                                            },
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isProrated) WaterBlueDeep else TextSecondaryDark,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "Rs. ${summary.payableSalaryForMonth.toInt()}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isJoinedAfterMonth) TextMuted else WaterNavyDark
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (hasAdvance) WarningOrangeLight else Color(0xFFF8FAFC),
                                    border = BorderStroke(0.6.dp, if (hasAdvance) WarningOrange.copy(alpha = 0.4f) else BorderLight),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Paid / Adv", fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = if (hasAdvance) WarningOrange else TextSecondaryDark)
                                        Text(
                                            text = "Rs. ${summary.paidOrAdvanceThisMonth.toInt()}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (hasAdvance) WarningOrange else TextSecondaryDark
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isJoinedAfterMonth -> Color(0xFFF1F5F9)
                                        isFullyPaid -> SuccessGreenLight
                                        else -> WaterSkyLight
                                    },
                                    border = BorderStroke(
                                        0.6.dp,
                                        when {
                                            isJoinedAfterMonth -> BorderLight
                                            isFullyPaid -> SuccessGreen.copy(alpha = 0.4f)
                                            else -> WaterSkyButton.copy(alpha = 0.5f)
                                        }
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = if (isFullyPaid) "Settled ✓" else "Remaining",
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isFullyPaid) SuccessGreen else WaterNavyPrimary
                                        )
                                        Text(
                                            text = "Rs. ${summary.remainingSalary.toInt()}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isFullyPaid) SuccessGreen else WaterNavyPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Quick Action Buttons (Edit / Mark Inactive / Delete)
                    if (canEdit || canDelete) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (canEdit) {
                                OutlinedButton(
                                    onClick = onEdit,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    border = BorderStroke(1.dp, WaterNavyPrimary.copy(alpha = 0.4f)),
                                    modifier = Modifier.weight(1f).height(36.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = WaterNavyPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Edit", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WaterNavyPrimary)
                                }

                                FilledTonalButton(
                                    onClick = onRequestToggleActive,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (worker.active) WarningOrangeLight else SuccessGreenLight,
                                        contentColor = if (worker.active) WarningOrange else SuccessGreen
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1.25f).height(36.dp)
                                ) {
                                    Icon(
                                        if (worker.active) Icons.Default.PauseCircle else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        if (worker.active) "Inactive" else "Active",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            if (canDelete) {
                                FilledTonalButton(
                                    onClick = onRequestDelete,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = ErrorRedLight,
                                        contentColor = ErrorRed
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(0.95f).height(36.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffDetailInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 9.5.sp, color = TextSecondaryDark, fontWeight = FontWeight.Medium)
        Text(value, fontSize = 10.sp, color = WaterNavyDark, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StaffKpiTile(
    label: String,
    value: String,
    sub: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WaterNavyDark.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = WaterSkyLight, maxLines = 1)
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 8.sp, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        }
    }
}

@Composable
private fun StaffWorkerFormDialog(
    existing: PlantWorker?,
    onDismiss: () -> Unit,
    onSave: (PlantWorker) -> Unit
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var cnic by remember { mutableStateOf(existing?.cnic ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var designation by remember { mutableStateOf(existing?.designation?.ifBlank { WORKER_DESIGNATIONS.first() } ?: WORKER_DESIGNATIONS.first()) }
    var monthlySalary by remember { mutableStateOf(existing?.monthlySalary?.takeIf { it > 0.0 }?.toInt()?.toString() ?: "") }
    var joiningDate by remember { mutableStateOf(existing?.joiningDate?.ifBlank { dateFormat.format(Date()) } ?: dateFormat.format(Date())) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val hasUnsaved = name != (existing?.name ?: "") ||
        cnic != (existing?.cnic ?: "") ||
        phone != (existing?.phone ?: "") ||
        monthlySalary != (existing?.monthlySalary?.takeIf { it > 0.0 }?.toInt()?.toString() ?: "")

    MobileFormDialog(
        title = if (existing == null) "Add Staff Member" else "Edit Staff Member",
        subtitle = "ورکر کا نام، عہدہ، شمولیت کی تاریخ اور ماہانہ تنخواہ",
        hasUnsavedChanges = hasUnsaved,
        onDismiss = onDismiss,
        footerContent = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
            }
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val sal = monthlySalary.toDoubleOrNull() ?: 0.0
                    when {
                        cleanName.isEmpty() -> errorMsg = "Staff Name is required."
                        sal <= 0.0 -> errorMsg = "Please enter valid Monthly Salary."
                        else -> onSave(
                            (existing ?: PlantWorker()).copy(
                                name = cleanName,
                                cnic = cnic.trim(),
                                phone = phone.trim(),
                                designation = designation,
                                monthlySalary = sal,
                                joiningDate = joiningDate.trim().ifBlank { dateFormat.format(Date()) },
                                active = active,
                                notes = notes.trim()
                            )
                        )
                    }
                },
                colors = waterPrimaryButtonColors(),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("btn_save_plant_worker")
            ) {
                Text(if (existing == null) "Save Staff" else "Update Staff", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    ) {
        // Row 1: Staff Full Name (Compact)
        CompactFormTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = "Staff Full Name (نام)*",
            placeholder = "e.g. Muhammad Rashid",
            modifier = Modifier.fillMaxWidth().testTag("worker_name_input")
        )

        // Row 2: Designation + Mobile Phone (Smart 2-Column Alignment — exact 38.dp height match)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            var showDesignationMenu by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Designation (عہدہ)",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WaterNavyPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clickable { showDesignationMenu = true }
                            .testTag("worker_designation_dropdown")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = designation,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select Designation",
                                tint = WaterNavyPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showDesignationMenu,
                        onDismissRequest = { showDesignationMenu = false },
                        containerColor = Color.White
                    ) {
                        WORKER_DESIGNATIONS.forEach { roleOption ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = roleOption,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (roleOption == designation) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (roleOption == designation) WaterNavyPrimary else TextPrimaryDark
                                    )
                                },
                                onClick = {
                                    designation = roleOption
                                    showDesignationMenu = false
                                }
                            )
                        }
                    }
                }
            }
            CompactFormTextField(
                value = phone,
                onValueChange = { phone = it },
                label = "Mobile Phone",
                placeholder = "03XX-XXXXXXX",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                height = 38.dp,
                modifier = Modifier.weight(1f).testTag("worker_phone_input")
            )
        }

        // Row 3: Monthly Salary + Joining Date (Smart 2-Column Alignment)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            CompactFormTextField(
                value = monthlySalary,
                onValueChange = { monthlySalary = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                label = "Monthly Salary (Rs.)*",
                placeholder = "e.g. 25000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                height = 38.dp,
                modifier = Modifier.weight(0.95f).testTag("worker_salary_input")
            )
            Column(modifier = Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Joining Date (شمولیت)",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WaterNavyPrimary,
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clickable {
                            val cal = Calendar.getInstance()
                            try { dateFormat.parse(joiningDate)?.let { cal.time = it } } catch (_: Exception) {}
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    val picked = Calendar.getInstance().apply { set(y, m, d) }
                                    joiningDate = dateFormat.format(picked.time)
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = joiningDate.ifBlank { dateFormat.format(Date()) },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimaryDark,
                            maxLines = 1
                        )
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = "Pick Joining Date",
                            tint = WaterNavyPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Row 4: CNIC + Notes (Smart 2-Column Compact Row)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            CompactFormTextField(
                value = cnic,
                onValueChange = { cnic = it },
                label = "CNIC / NIC (شناختی کارڈ)",
                placeholder = "42101-1234567-1",
                modifier = Modifier.weight(1.05f).testTag("worker_cnic_input")
            )
            CompactFormTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (اختیاری)",
                placeholder = "Short note...",
                modifier = Modifier.weight(0.95f)
            )
        }

        if (existing != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WaterSkySurface,
                border = BorderStroke(0.6.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active Staff Member", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = WaterNavyDark)
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SuccessGreen
                        )
                    )
                }
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
