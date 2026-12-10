package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.example.util.TransactionNotificationHelper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.AppHaptics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ai.configureAppCheck
import com.example.auth.GoogleSignInHelper
import com.example.data.AppUpdateChecker
import com.example.model.AiAlertItem
import com.example.model.AiFixActionType
import com.example.model.AutoUpdateSchedule
import com.example.model.Customer
import com.example.model.CustomerOrder
import kotlinx.coroutines.delay
import com.example.ui.components.AabLogoWatermarkOverlay
import com.example.ui.components.AabTopAppBar
import com.example.ui.components.AiAlertsInsightsDialog
import com.example.ui.screens.*
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkTextSecondary
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenLight
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WaterAqua
import com.example.ui.theme.WaterBlueDeep
import com.example.ui.theme.WaterCyanBright
import com.example.ui.theme.WaterMint
import com.example.ui.theme.WaterNavyPrimary
import com.example.ui.theme.WaterSkySurface
import com.example.viewmodel.WaterPlantViewModel
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

enum class AppScreen(
    val title: String,
    val urduTitle: String,
    val icon: ImageVector,
    val accentColor: Color = WaterNavyPrimary,
    val softBgColor: Color = Color(0xFFEFF6FF)
) {
    DASHBOARD("Dashboard", "ڈیش بورڈ", Icons.Default.Dashboard, Color(0xFF1D4ED8), Color(0xFFEFF6FF)),
    DELIVERIES("Deliveries", "ترسیلات", Icons.Default.LocalShipping, Color(0xFF0D9488), Color(0xFFF0FDFA)),
    CUSTOMERS("Customers", "گاہک", Icons.Default.People, Color(0xFF7C3AED), Color(0xFFF5F3FF)),
    STOCK("Stock & Cost", "اسٹاک و لاگت", Icons.Default.Inventory2, Color(0xFF059669), Color(0xFFECFDF5)),
    SETTINGS("Other", "دیگر", Icons.Default.Settings, Color(0xFFD97706), Color(0xFFFFFBEB)),
    CASH_CLOSING("Cash Closing", "کیش بندش", Icons.Default.PointOfSale, Color(0xFF0284C7), Color(0xFFF0F9FF)),
    EXPENSES("Expenses", "اخراجات", Icons.Default.ReceiptLong, Color(0xFFE11D48), Color(0xFFFFF1F2)),
    REPORTS("Reports", "رپورٹ", Icons.Default.Assessment, Color(0xFF2563EB), Color(0xFFEFF6FF)),
    NEW_DELIVERY("New Delivery", "نئی ڈیلیوری", Icons.Default.AddShoppingCart, Color(0xFF0D9488), Color(0xFFF0FDFA)),
    RECEIVE_PAYMENT("Receive Payment", "وصولی", Icons.Default.Payments, Color(0xFF059669), Color(0xFFECFDF5)),
    CUSTOMER_DETAIL("Customer Details", "گاہک کھاتہ", Icons.Default.Person, Color(0xFF7C3AED), Color(0xFFF5F3FF)),
    BOTTLE_SIZES("Bottle Sizes & Rates", "سائز و ریٹ", Icons.Default.Tune, Color(0xFF059669), Color(0xFFECFDF5)),
    USER_MANAGEMENT("Staff Login Accounts", "عملہ لاگ ان", Icons.Default.AdminPanelSettings, Color(0xFFD97706), Color(0xFFFFFBEB)),
    BACKUP_RESTORE("Backup & Restore", "بیک اپ اور بحالی", Icons.Default.CloudSync, Color(0xFF0284C7), Color(0xFFF0F9FF)),
    AUDIT_HISTORY("Audit Trail", "آڈٹ ریکارڈ", Icons.Default.History, Color(0xFF4F46E5), Color(0xFFEEF2FF)),
    SYNC_CENTER("Sync & Updates", "سنک اور اپڈیٹس", Icons.Default.CloudDone, Color(0xFF0284C7), Color(0xFFF0F9FF)),
    APPROVALS("Approvals", "منظوریاں", Icons.Default.FactCheck, Color(0xFFEA580C), Color(0xFFFFF7ED))
}

class MainActivity : ComponentActivity() {

    private val viewModel: WaterPlantViewModel by viewModels()
    private val pendingNotificationRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        TransactionNotificationHelper.createNotificationChannel(applicationContext)
        TransactionNotificationHelper.scheduleBackgroundSyncWorker(applicationContext)
        com.example.util.CashClosingReminderScheduler.checkAndNotifyDuePromisedPayments(applicationContext)
        pendingNotificationRoute.value = intent?.getStringExtra("notification_tx_type")

        setContent {
            val context = LocalContext.current
            val coroutineScope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(context) }

            MyApplicationTheme(darkTheme = false) {
                var isAuthenticated by remember { mutableStateOf(viewModel.isUserLoggedIn()) }
                var showBrandSplash by rememberSaveable { mutableStateOf(true) }
                val notificationRoute = pendingNotificationRoute.value

                Box(modifier = Modifier.fillMaxSize()) {
                    if (!isAuthenticated) {
                        AuthScreen(
                            viewModel = viewModel,
                            onAuthSuccess = { isAuthenticated = true }
                        )
                    } else {
                        MainAppScaffold(
                            viewModel = viewModel,
                            initialNotificationType = notificationRoute,
                            onNotificationRouteConsumed = { pendingNotificationRoute.value = null },
                            onLogout = {
                                GoogleSignInHelper.clearAndSignOut(
                                    credentialManager = credentialManager,
                                    scope = coroutineScope,
                                    onComplete = {
                                        viewModel.logout()
                                        isAuthenticated = false
                                    }
                                )
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = showBrandSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 260))
                    ) {
                        BrandSplashScreen(
                            onFinished = { showBrandSplash = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("notification_tx_type")?.takeIf { it.isNotBlank() }?.let { route ->
            pendingNotificationRoute.value = route
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    viewModel: WaterPlantViewModel,
    initialNotificationType: String? = null,
    onNotificationRouteConsumed: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val isCloudConnected by viewModel.isCloudConnected.collectAsState()
    val cloudUserEmail by viewModel.cloudUserEmail.collectAsState()
    val feedbackMessage by viewModel.userFeedbackMessage.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val syncQueueItems by viewModel.syncQueueItems.collectAsState()
    val isDeviceOnline by viewModel.isDeviceOnline.collectAsState()
    val plantBranches by viewModel.plantBranches.collectAsState()
    val activePlantId by viewModel.activePlantId.collectAsState()
    val availableAppUpdate by viewModel.availableAppUpdate.collectAsState()
    var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }

    val pendingSyncCount = remember(syncQueueItems) {
        syncQueueItems
            .filter { it.status != com.example.model.SyncQueueStatus.SYNCED }
            .map { it.actionGroupId.ifBlank { it.id } }
            .distinct()
            .size
    }
    val activeBranchName = remember(plantBranches, activePlantId) {
        plantBranches.find { it.id == activePlantId }?.name.orEmpty()
    }
    val canViewDashboard = viewModel.hasPermission(com.example.model.AppModule.DASHBOARD, com.example.model.PermissionAction.VIEW)
    val canViewDeliveries = viewModel.hasPermission(com.example.model.AppModule.DELIVERIES, com.example.model.PermissionAction.VIEW)
    val canViewCustomers = viewModel.hasPermission(com.example.model.AppModule.CUSTOMERS, com.example.model.PermissionAction.VIEW)
    val canViewExpenses = viewModel.hasPermission(com.example.model.AppModule.EXPENSES, com.example.model.PermissionAction.VIEW)
    val canViewStock = viewModel.hasPermission(com.example.model.AppModule.BOTTLE_STOCK, com.example.model.PermissionAction.VIEW) ||
        viewModel.hasPermission(com.example.model.AppModule.COSTING_PNL, com.example.model.PermissionAction.VIEW) ||
        viewModel.hasPermission(com.example.model.AppModule.FACTORY_MATERIALS, com.example.model.PermissionAction.VIEW) ||
        viewModel.hasPermission(com.example.model.AppModule.BOTTLE_ISSUE, com.example.model.PermissionAction.VIEW) ||
        viewModel.hasPermission(com.example.model.AppModule.REFILL_BATCHES, com.example.model.PermissionAction.VIEW)
    val canViewReports = viewModel.hasPermission(com.example.model.AppModule.REPORTS, com.example.model.PermissionAction.VIEW)
    val canAddDelivery = viewModel.hasPermission(com.example.model.AppModule.DELIVERIES, com.example.model.PermissionAction.ADD)
    val canViewPayments = viewModel.hasPermission(com.example.model.AppModule.PAYMENTS_BALANCES, com.example.model.PermissionAction.VIEW)
    val canAddPayment = viewModel.hasPermission(com.example.model.AppModule.PAYMENTS_BALANCES, com.example.model.PermissionAction.ADD)
    val canManageSizes = viewModel.hasPermission(com.example.model.AppModule.BOTTLE_STOCK, com.example.model.PermissionAction.MANAGE)
    val canManageStaff = viewModel.hasPermission(com.example.model.AppModule.STAFF_MANAGEMENT, com.example.model.PermissionAction.VIEW) ||
        viewModel.hasPermission(com.example.model.AppModule.PLANT_STAFF, com.example.model.PermissionAction.VIEW)
    val canViewAiAssistant = viewModel.hasPermission(com.example.model.AppModule.AI_ASSISTANT, com.example.model.PermissionAction.VIEW)
    val canManageBackup = viewModel.hasPermission(com.example.model.AppModule.SETTINGS, com.example.model.PermissionAction.VIEW)
    val canViewAudit = viewModel.hasPermission(com.example.model.AppModule.AUDIT_HISTORY, com.example.model.PermissionAction.VIEW)
    val canAccessApprovals = currentUser.role == com.example.model.UserRole.ADMIN ||
        viewModel.hasPermission(com.example.model.AppModule.EXPENSES, com.example.model.PermissionAction.APPROVE) ||
        viewModel.hasPermission(com.example.model.AppModule.PAYMENTS_BALANCES, com.example.model.PermissionAction.APPROVE) ||
        viewModel.hasPermission(com.example.model.AppModule.STAFF_MANAGEMENT, com.example.model.PermissionAction.MANAGE)
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val gestureSettings by viewModel.gestureSettings.collectAsState()
    val allAiAlerts by viewModel.allAiAlerts.collectAsState()
    val onlineAiState by viewModel.onlineAiState.collectAsState()
    val aiChatMessages by viewModel.aiChatMessages.collectAsState()
    val isAiChatStreaming by viewModel.isAiChatStreaming.collectAsState()
    val dashboardStats by viewModel.dashboardStats.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val isAdmin = currentUser.isSuperAdmin || currentUser.role == com.example.model.UserRole.ADMIN

    val permittedNavItems = remember(
        currentUser,
        canViewDashboard,
        canViewDeliveries,
        canViewExpenses,
        canViewCustomers,
        canViewStock
    ) {
        buildList {
            if (canViewDashboard) add(AppScreen.DASHBOARD)
            if (canViewDeliveries) add(AppScreen.DELIVERIES)
            if (canViewExpenses) add(AppScreen.EXPENSES)
            if (canViewCustomers) add(AppScreen.CUSTOMERS)
            if (canViewStock) add(AppScreen.STOCK)
            add(AppScreen.SETTINGS)
        }
    }

    fun isScreenPermitted(screen: AppScreen): Boolean = when (screen) {
        AppScreen.DASHBOARD -> canViewDashboard
        AppScreen.DELIVERIES -> canViewDeliveries
        AppScreen.CUSTOMERS, AppScreen.CUSTOMER_DETAIL -> canViewCustomers
        AppScreen.EXPENSES -> canViewExpenses
        AppScreen.STOCK -> canViewStock
        AppScreen.SETTINGS -> true
        AppScreen.REPORTS -> canViewReports
        AppScreen.NEW_DELIVERY -> canAddDelivery
        AppScreen.RECEIVE_PAYMENT -> canAddPayment
        AppScreen.CASH_CLOSING -> canViewPayments || canAddPayment
        AppScreen.BOTTLE_SIZES -> canManageSizes
        AppScreen.USER_MANAGEMENT -> canManageStaff
        AppScreen.BACKUP_RESTORE -> canManageBackup
        AppScreen.AUDIT_HISTORY -> canViewAudit
        AppScreen.SYNC_CENTER -> true
        AppScreen.APPROVALS -> canAccessApprovals
    }

    val homeTab = if (AppScreen.DASHBOARD in permittedNavItems) {
        AppScreen.DASHBOARD
    } else {
        permittedNavItems.firstOrNull() ?: AppScreen.SETTINGS
    }
    var currentScreen by remember { mutableStateOf(homeTab) }
    var screenStack by remember { mutableStateOf(listOf(homeTab)) }
    var activeCustomerForAction by remember { mutableStateOf<Customer?>(null) }
    var activeOrderForDelivery by remember { mutableStateOf<CustomerOrder?>(null) }
    var tabReselectCounter by remember { mutableStateOf(0) }
    var showAiInsightsPanel by remember { mutableStateOf(false) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var settingsInitialTab by remember { mutableStateOf<SettingsSubTab?>(null) }
    var settingsNavNonce by remember { mutableIntStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }
    val pendingUndoAction by viewModel.pendingUndoAction.collectAsState()
    val localView = LocalView.current

    LaunchedEffect(pendingUndoAction?.id) {
        val undo = pendingUndoAction
        if (undo != null) {
            if (undo.message.startsWith("Deleted", ignoreCase = true)) {
                AppHaptics.performDelete(localView)
            } else {
                AppHaptics.performSave(localView)
            }
        }
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (msg != null) {
            if (pendingUndoAction == null) {
                val lower = msg.lowercase()
                when {
                    lower.contains("deleted") || lower.contains("removed") -> AppHaptics.performDelete(localView)
                    lower.contains("saved") || lower.contains("updated") || lower.contains("added") ||
                        lower.contains("generated") || lower.contains("submitted") || lower.contains("restored") ->
                        AppHaptics.performSave(localView)
                }
                snackbarHostState.showSnackbar(msg)
            }
            viewModel.clearFeedback()
        }
    }

    // Automatic App Update Checker: runs silently on launch, when internet reconnects, or when schedule changes
    LaunchedEffect(isDeviceOnline, gestureSettings.autoUpdateSchedule) {
        if (isDeviceOnline && gestureSettings.autoUpdateSchedule != AutoUpdateSchedule.OFF) {
            viewModel.checkForAppUpdate(force = false)
        }
    }

    // Periodic foreground check (every 30 mins) for always-open plant phones/tablets — respects Daily / Weekly / Har Launch schedule
    LaunchedEffect(gestureSettings.autoUpdateSchedule) {
        if (gestureSettings.autoUpdateSchedule == AutoUpdateSchedule.OFF) return@LaunchedEffect
        while (true) {
            delay(30L * 60L * 1000L)
            if (viewModel.isDeviceOnline.value) {
                viewModel.checkForAppUpdate(force = false)
            }
        }
    }

    // Check automatically whenever app returns to foreground (e.g. next day or next week without restarting)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, gestureSettings.autoUpdateSchedule) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                gestureSettings.autoUpdateSchedule != AutoUpdateSchedule.OFF &&
                viewModel.isDeviceOnline.value
            ) {
                viewModel.checkForAppUpdate(force = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun navigateTo(screen: AppScreen) {
        if (!isScreenPermitted(screen)) return
        if (currentScreen != screen) {
            screenStack = screenStack + screen
            currentScreen = screen
        }
    }

    LaunchedEffect(initialNotificationType, currentUser.id) {
        val targetType = initialNotificationType?.trim()?.lowercase() ?: return@LaunchedEffect
        val targetScreen = when (targetType) {
            "cash_closing" -> AppScreen.CASH_CLOSING
            "expense" -> AppScreen.EXPENSES
            "delivery", "payment" -> AppScreen.DELIVERIES
            "customer" -> AppScreen.CUSTOMERS
            else -> null
        }
        if (targetScreen != null && isScreenPermitted(targetScreen)) {
            navigateTo(targetScreen)
        }
        onNotificationRouteConsumed()
    }

    fun navigateBack() {
        if (currentScreen == AppScreen.NEW_DELIVERY) {
            activeOrderForDelivery = null
        }
        if (screenStack.size > 1) {
            val newStack = screenStack.dropLast(1)
            val target = newStack.last()
            if (isScreenPermitted(target)) {
                screenStack = newStack
                currentScreen = target
                return
            }
        }
        if (currentScreen != homeTab) {
            screenStack = listOf(homeTab)
            currentScreen = homeTab
        }
    }

    fun handleAiFixAction(alert: AiAlertItem) {
        when (alert.fixActionType) {
            AiFixActionType.OPEN_CASH_CLOSING -> {
                showAiInsightsPanel = false
                navigateTo(AppScreen.CASH_CLOSING)
            }
            AiFixActionType.OPEN_RECEIVE_PAYMENT -> {
                showAiInsightsPanel = false
                val targetCustomer = customers.find {
                    it.id == alert.fixPayload || it.id == alert.targetId
                }
                activeCustomerForAction = targetCustomer
                navigateTo(AppScreen.RECEIVE_PAYMENT)
            }
            AiFixActionType.OPEN_INVENTORY -> {
                showAiInsightsPanel = false
                navigateTo(AppScreen.STOCK)
            }
            else -> {
                viewModel.applyAiAlertFix(alert)
            }
        }
    }

    // Back press from any sub-screen pops stack; from any non-Dashboard tab goes to Dashboard first; from Dashboard exits app.
    BackHandler(enabled = screenStack.size > 1 || currentScreen != homeTab) {
        navigateBack()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted && notificationsEnabled) {
                TransactionNotificationHelper.scheduleBackgroundSyncWorker(context.applicationContext)
            }
        }
    )

    LaunchedEffect(notificationsEnabled) {
        if (notificationsEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !TransactionNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(currentUser.id, activePlantId) {
        viewModel.syncNotificationUserContext()
        val hasEmail = currentUser.email.contains("@")
        val firebaseSignedIn = try {
            com.google.firebase.Firebase.auth.currentUser != null
        } catch (_: Exception) {
            false
        }
        if (hasEmail && !firebaseSignedIn) {
            GoogleSignInHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { uid, email, displayName ->
                    viewModel.connectGoogleCloudSession(uid, email, displayName)
                },
                onUnauthenticated = {},
                scope = coroutineScope
            )
        }
    }

    LaunchedEffect(currentUser, currentScreen, permittedNavItems) {
        if (!isScreenPermitted(currentScreen)) {
            val fallback = permittedNavItems.firstOrNull() ?: AppScreen.SYNC_CENTER
            screenStack = listOf(fallback)
            currentScreen = fallback
        }
    }

    val isSubScreen = currentScreen in listOf(
        AppScreen.NEW_DELIVERY,
        AppScreen.RECEIVE_PAYMENT,
        AppScreen.CUSTOMER_DETAIL,
        AppScreen.CASH_CLOSING,
        AppScreen.REPORTS,
        AppScreen.BOTTLE_SIZES,
        AppScreen.USER_MANAGEMENT,
        AppScreen.BACKUP_RESTORE,
        AppScreen.AUDIT_HISTORY,
        AppScreen.SYNC_CENTER,
        AppScreen.APPROVALS
    )

    Scaffold(
        topBar = {
            if (currentScreen != AppScreen.CUSTOMER_DETAIL) {
                AabTopAppBar(
                    title = currentScreen.title,
                    subtitle = currentScreen.urduTitle,
                    currentRole = currentUser.role,
                    currentUserName = currentUser.name,
                    syncStatus = syncStatus,
                    isCloudConnected = isCloudConnected,
                    cloudUserEmail = cloudUserEmail,
                    onConnectGoogleCloud = {
                        GoogleSignInHelper.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = { uid, email, displayName ->
                                viewModel.connectGoogleCloudSession(uid, email, displayName)
                            },
                            onAuthError = { err ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Google Cloud link error: $err")
                                }
                            },
                            scope = coroutineScope
                        )
                    },
                    onSwitchRole = { newRole -> viewModel.switchRole(newRole) },
                    onVerifyAdminPassword = { pwd -> viewModel.verifyAdminPassword(pwd) },
                    onVerifyRolePassword = { role, pwd -> viewModel.verifyRolePassword(role, pwd) },
                    onSwitchUserCredentials = { u, p, onRes -> viewModel.switchUserWithCredentials(u, p, onRes) },
                    onRefreshCloud = { viewModel.refreshDataFromCloud() },
                    onNavigateToUserManagement = { navigateTo(AppScreen.USER_MANAGEMENT) },
                    onNavigateToBackupRestore = { navigateTo(AppScreen.BACKUP_RESTORE) },
                    onNavigateToAuditHistory = { navigateTo(AppScreen.AUDIT_HISTORY) },
                    onNavigateToSyncCenter = { navigateTo(AppScreen.SYNC_CENTER) },
                    canManageStaff = canManageStaff,
                    canManageBackup = canManageBackup,
                    canViewAudit = canViewAudit,
                    pendingSyncCount = pendingSyncCount,
                    isDeviceOnline = isDeviceOnline,
                    activeBranchName = activeBranchName,
                    notificationsEnabled = notificationsEnabled,
                    onToggleNotifications = { viewModel.setNotificationsEnabled(it) },
                    onLogout = onLogout,
                    navigationIcon = if (isSubScreen) {
                        {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }
                        }
                    } else null,
                    actions = {
                        if (canViewAiAssistant) {
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                tooltip = { PlainTooltip { Text("AI Alerts & Insights") } },
                                state = rememberTooltipState()
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    IconButton(
                                        onClick = { showAiInsightsPanel = true },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("topbar_ai_insights_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "AI Alerts & Insights",
                                            tint = if (aiSettings.enabled) WaterCyanBright else Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (aiSettings.enabled && allAiAlerts.isNotEmpty()) {
                                        val hasAudit = allAiAlerts.any { it.isAuditHighlight }
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 2.dp, end = 2.dp)
                                                .size(15.dp)
                                                .clip(CircleShape)
                                                .background(if (hasAudit) ErrorRed else WarningAmber),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (allAiAlerts.size > 9) "9+" else allAiAlerts.size.toString(),
                                                color = Color.White,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (canViewReports) {
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                tooltip = { PlainTooltip { Text("Share Report / Analytics") } },
                                state = rememberTooltipState()
                            ) {
                                IconButton(
                                    onClick = { navigateTo(AppScreen.REPORTS) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("topbar_share_report_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Assessment,
                                        contentDescription = "Share Report",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!isSubScreen && permittedNavItems.isNotEmpty()) {
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = Color(0xFFE2E8F0)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            permittedNavItems.forEach { screen ->
                                val isSelected = currentScreen == screen
                                val tabAccent = screen.accentColor
                                val tabBg = if (isSelected) tabAccent else screen.softBgColor
                                val tabBorder = if (isSelected) {
                                    BorderStroke(1.dp, tabAccent)
                                } else {
                                    BorderStroke(0.8.dp, tabAccent.copy(alpha = 0.22f))
                                }
                                val iconTint = if (isSelected) Color.White else tabAccent
                                val titleTint = if (isSelected) Color.White else tabAccent
                                val urduTint = if (isSelected) Color.White.copy(alpha = 0.9f) else tabAccent.copy(alpha = 0.78f)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = tabBg,
                                    border = tabBorder,
                                    shadowElevation = if (isSelected) 3.dp else 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            AppHaptics.performFilter(localView)
                                            if (currentScreen == screen) {
                                                if (screen == AppScreen.SETTINGS) {
                                                    settingsInitialTab = null
                                                }
                                                tabReselectCounter += 1
                                            } else {
                                                if (screen == AppScreen.SETTINGS) {
                                                    settingsInitialTab = null
                                                }
                                                screenStack = if (screen == homeTab) listOf(homeTab) else listOf(homeTab, screen)
                                                currentScreen = screen
                                            }
                                        }
                                        .testTag("bottom_nav_${screen.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp, vertical = 5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.5.dp, Alignment.CenterVertically)
                                    ) {
                                        Icon(
                                            imageVector = screen.icon,
                                            contentDescription = screen.title,
                                            tint = iconTint,
                                            modifier = Modifier.size(if (isSelected) 19.5.dp else 18.dp)
                                        )
                                        Text(
                                            text = screen.title,
                                            maxLines = 1,
                                            fontSize = 8.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                            color = titleTint,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = screen.urduTitle,
                                            maxLines = 1,
                                            fontSize = 7.2.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = urduTint,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = WaterSkySurface
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val updateInfo = availableAppUpdate
            val updateKey = updateInfo?.let { "${it.versionCode}_${it.versionName}" }
            if (updateInfo != null && (updateInfo.mandatory || dismissedUpdateVersion != updateKey)) {
                Surface(
                    color = SuccessGreenLight,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_update_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = "App Update Available",
                            tint = SuccessGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "New Update v${updateInfo.versionName.ifBlank { updateInfo.versionCode.toString() }} Available",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaterNavyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = updateInfo.releaseNotes.ifBlank { "Tap Update to download & install the latest APK" },
                                fontSize = 9.5.sp,
                                color = TextSecondaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                val opened = AppUpdateChecker.openUpdateUrl(context, updateInfo.downloadUrl)
                                if (!opened) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Unable to open update link. Check URL in Sync & Updates.")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SuccessGreen,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("banner_update_now_btn")
                        ) {
                            Text("Update", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (!updateInfo.mandatory) {
                            IconButton(
                                onClick = { dismissedUpdateVersion = updateKey },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss update banner",
                                    tint = TextSecondaryDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            PullToRefreshBox(
                isRefreshing = isPullRefreshing,
                onRefresh = {
                    if (!isPullRefreshing) {
                        AppHaptics.performFilter(localView)
                        isPullRefreshing = true
                        viewModel.refreshDataFromCloud()
                        coroutineScope.launch {
                            delay(850L)
                            isPullRefreshing = false
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("global_pull_to_refresh")
            ) {
            when (currentScreen) {
                AppScreen.DASHBOARD -> {
                    DashboardScreen(
                        viewModel = viewModel,
                        tabReselectCounter = tabReselectCounter,
                        onNavigateToNewDelivery = {
                            activeCustomerForAction = null
                            activeOrderForDelivery = null
                            navigateTo(AppScreen.NEW_DELIVERY)
                        },
                        onNavigateToCustomers = { navigateTo(AppScreen.CUSTOMERS) },
                        onNavigateToReceivePayment = {
                            activeCustomerForAction = null
                            navigateTo(AppScreen.RECEIVE_PAYMENT)
                        },
                        onNavigateToExpenses = { navigateTo(AppScreen.EXPENSES) },
                        onNavigateToCashClosing = { navigateTo(AppScreen.CASH_CLOSING) },
                        onNavigateToInventory = { navigateTo(AppScreen.STOCK) },
                        onNavigateToSizes = { navigateTo(AppScreen.BOTTLE_SIZES) },
                        onNavigateToUserManagement = { navigateTo(AppScreen.USER_MANAGEMENT) },
                        onNavigateToReports = { navigateTo(AppScreen.REPORTS) },
                        onNavigateToBackupRestore = { navigateTo(AppScreen.BACKUP_RESTORE) },
                        onNavigateToApprovals = { navigateTo(AppScreen.APPROVALS) }
                    )
                }

                AppScreen.DELIVERIES -> {
                    DeliveriesListScreen(
                        viewModel = viewModel,
                        tabReselectCounter = tabReselectCounter,
                        onNewDeliveryClick = {
                            activeCustomerForAction = null
                            activeOrderForDelivery = null
                            navigateTo(AppScreen.NEW_DELIVERY)
                        },
                        onDeliverOrder = { order ->
                            activeCustomerForAction = null
                            activeOrderForDelivery = order
                            navigateTo(AppScreen.NEW_DELIVERY)
                        }
                    )
                }

                AppScreen.CUSTOMERS -> {
                    CustomerListScreen(
                        viewModel = viewModel,
                        tabReselectCounter = tabReselectCounter,
                        onCustomerClick = { customer ->
                            activeCustomerForAction = customer
                            navigateTo(AppScreen.CUSTOMER_DETAIL)
                        },
                        onNavigateToNewDelivery = { customer ->
                            activeCustomerForAction = customer
                            activeOrderForDelivery = null
                            navigateTo(AppScreen.NEW_DELIVERY)
                        },
                        onNavigateToReceivePayment = { customer ->
                            activeCustomerForAction = customer
                            navigateTo(AppScreen.RECEIVE_PAYMENT)
                        }
                    )
                }

                AppScreen.CUSTOMER_DETAIL -> {
                    if (activeCustomerForAction != null) {
                        CustomerDetailScreen(
                            customer = activeCustomerForAction!!,
                            viewModel = viewModel,
                            onBack = { navigateBack() },
                            onDeliver = { cust ->
                                activeCustomerForAction = cust
                                activeOrderForDelivery = null
                                navigateTo(AppScreen.NEW_DELIVERY)
                            },
                            onReceivePayment = { cust ->
                                activeCustomerForAction = cust
                                navigateTo(AppScreen.RECEIVE_PAYMENT)
                            }
                        )
                    } else {
                        LaunchedEffect(Unit) {
                            navigateBack()
                        }
                    }
                }

                AppScreen.NEW_DELIVERY -> {
                    NewDeliveryScreen(
                        viewModel = viewModel,
                        preSelectedCustomer = activeCustomerForAction,
                        preSelectedOrder = activeOrderForDelivery,
                        onDeliverySaved = {
                            activeOrderForDelivery = null
                            navigateBack()
                        }
                    )
                }

                AppScreen.RECEIVE_PAYMENT -> {
                    ReceivePaymentScreen(
                        viewModel = viewModel,
                        preSelectedCustomer = activeCustomerForAction,
                        onPaymentCompleted = {
                            navigateBack()
                        }
                    )
                }

                AppScreen.STOCK -> {
                    InventoryScreen(
                        viewModel = viewModel,
                        tabReselectCounter = tabReselectCounter,
                        onManageSizesClick = { navigateTo(AppScreen.BOTTLE_SIZES) }
                    )
                }

                AppScreen.BOTTLE_SIZES -> {
                    BottleSizesScreen(viewModel = viewModel)
                }

                AppScreen.USER_MANAGEMENT -> {
                    UserManagementScreen(viewModel = viewModel)
                }

                AppScreen.CASH_CLOSING -> {
                    DailyCashClosingScreen(
                        viewModel = viewModel,
                        onClosingSubmitted = {
                            navigateBack()
                        }
                    )
                }

                AppScreen.EXPENSES -> {
                    ExpensesScreen(
                        viewModel = viewModel,
                        tabReselectCounter = tabReselectCounter
                    )
                }

                AppScreen.REPORTS -> {
                    ReportsScreen(viewModel = viewModel)
                }

                AppScreen.BACKUP_RESTORE -> {
                    BackupRestoreScreen(viewModel = viewModel)
                }

                AppScreen.AUDIT_HISTORY -> {
                    AuditHistoryScreen(viewModel = viewModel)
                }

                AppScreen.SYNC_CENTER -> {
                    SyncAndUpdatesScreen(viewModel = viewModel)
                }

                AppScreen.APPROVALS -> {
                    AdminApprovalsScreen(viewModel = viewModel)
                }

                AppScreen.SETTINGS -> {
                    SettingsScreen(
                        viewModel = viewModel,
                        initialSubTab = settingsInitialTab,
                        settingsNavNonce = settingsNavNonce,
                        tabReselectCounter = tabReselectCounter,
                        canManageStaff = canManageStaff,
                        canManageBackup = canManageBackup,
                        canViewAudit = canViewAudit,
                        canManageSizes = canManageSizes,
                        canAccessApprovals = canAccessApprovals,
                        onOpenAiInsights = { showAiInsightsPanel = true },
                        onNavigateToAuditHistory = { navigateTo(AppScreen.AUDIT_HISTORY) },
                        onNavigateToBottleSizes = { navigateTo(AppScreen.BOTTLE_SIZES) },
                        onNavigateToApprovals = { navigateTo(AppScreen.APPROVALS) }
                    )
                }
            }
            AabLogoWatermarkOverlay()

            // Clean 5-Second Floating Undo Bar (for accidental Delete / Edit recovery)
            androidx.compose.animation.AnimatedVisibility(
                visible = pendingUndoAction != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                pendingUndoAction?.let { undoBanner ->
                    val progress = remember(undoBanner.id) { Animatable(1f) }
                    LaunchedEffect(undoBanner.id) {
                        progress.snapTo(1f)
                        progress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = undoBanner.durationMs.toInt(),
                                easing = LinearEasing
                            )
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0F2537),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 480.dp)
                            .testTag("floating_undo_bar")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = null,
                                    tint = WaterCyanBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = undoBanner.message,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        AppHaptics.performSave(localView)
                                        viewModel.performUndo()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .testTag("floating_undo_btn")
                                ) {
                                    Text(
                                        text = "UNDO",
                                        color = WaterCyanBright,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.dismissUndo() },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss undo",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { progress.value },
                                color = WaterCyanBright,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showAiInsightsPanel) {
        val todayCashSummaryForAi = remember(dashboardStats, allAiAlerts, showAiInsightsPanel) {
            viewModel.getDailyCashSummary()
        }
        val todaySummaryForAi = remember(dashboardStats, allAiAlerts, aiSettings, showAiInsightsPanel) {
            viewModel.buildTodaySummaryForShare()
        }
        AiAlertsInsightsDialog(
            alerts = allAiAlerts,
            settings = aiSettings,
            onlineAiState = onlineAiState,
            isAdmin = isAdmin,
            chatMessages = aiChatMessages,
            isChatStreaming = isAiChatStreaming,
            todaySummaryText = todaySummaryForAi,
            dailyBrief = com.example.ui.components.AiDailyBriefStats(
                todaySales = dashboardStats.todaySales,
                todayDeliveriesCount = dashboardStats.deliveryCount,
                todayExpenses = dashboardStats.todayExpenses,
                liveCashInHand = todayCashSummaryForAi.liveCashInHand
            ),
            onSendChatMessage = { q -> viewModel.sendAiChatMessage(q) },
            onClearChat = { viewModel.clearAiChat() },
            onShareText = { textToShare ->
                com.example.util.PdfGenerator.shareText(
                    context = context,
                    text = textToShare,
                    subject = "Aab e Baraan — Daily Summary",
                    chooserTitle = "Share AI Summary"
                )
            },
            onToggleLanguage = { viewModel.toggleAiLanguage() },
            onRunOnlineAnalysis = { viewModel.runOnlineAiAnalysis() },
            onApplyFix = { alert -> handleAiFixAction(alert) },
            onMarkAsLearned = { alert -> viewModel.ignoreAiAlertException(alert, com.example.model.AiExceptionScope.ONE_TIME) },
            onMarkAsLearnedScoped = { alert, scope -> viewModel.ignoreAiAlertException(alert, scope) },
            onOpenAiSettings = {
                if (isAdmin) {
                    showAiInsightsPanel = false
                    settingsInitialTab = SettingsSubTab.AI
                    settingsNavNonce++
                    screenStack = listOf(homeTab, AppScreen.SETTINGS)
                    currentScreen = AppScreen.SETTINGS
                }
            },
            onDismiss = { showAiInsightsPanel = false }
        )
    }
}
