package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.SentinelRepository
import com.example.data.ai.FirebaseAiAnalystRepository
import com.example.data.local.SentinelPrefs
import com.example.data.pdf.PdfReportGenerator
import com.example.data.remote.OsintScannerEngine
import com.example.ui.AppMode
import com.example.ui.FirestoreListState
import com.example.ui.ScanUiState
import com.example.ui.SentinelViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutSentinel
import com.example.ui.components.LegalCharterDialog
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MissionDashboardScreen
import com.example.ui.screens.SurveillanceScreen
import com.example.ui.theme.LocalSentinelColors
import com.example.ui.theme.SentinelTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            SentinelTheme {
                SentinelRoot()
            }
        }
    }
}

@Composable
fun SentinelRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val viewModel: SentinelViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        SentinelViewModel(
                            repository = SentinelRepository(db, Firebase.auth),
                            scannerEngine = OsintScannerEngine(),
                            aiAnalyst = FirebaseAiAnalystRepository(),
                            pdfGenerator = PdfReportGenerator(app),
                            prefs = SentinelPrefs(app),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            SentinelApp(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentinelApp(viewModel: SentinelViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val legalAccepted by viewModel.legalAccepted.collectAsStateWithLifecycle()
    val showLegalSheet by viewModel.showLegalSheet.collectAsStateWithLifecycle()
    val currentMode by viewModel.currentMode.collectAsStateWithLifecycle()
    val openedFromHistory by viewModel.openedFromHistory.collectAsStateWithLifecycle()
    val targetInput by viewModel.targetInput.collectAsStateWithLifecycle()
    val selectedType by viewModel.selectedTargetType.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedDashboardTab.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val copilotMessages by viewModel.copilotMessages.collectAsStateWithLifecycle()
    val copilotStreaming by viewModel.copilotStreaming.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val watchedState by viewModel.watchedTargetsState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadAlertCount.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalSentinelColors.current

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = openedFromHistory || currentMode != AppMode.MISSION) {
        if (openedFromHistory) {
            viewModel.returnFromHistoryDetail()
        } else {
            viewModel.setMode(AppMode.MISSION)
        }
    }

    val currentScanTarget = (scanState as? ScanUiState.Result)?.scan?.normalizedTarget
    val watchedList = (watchedState as? FirestoreListState.Success)?.data.orEmpty()
    val isCurrentWatched = currentScanTarget != null && watchedList.any { it.displayTarget == currentScanTarget }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name).uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.sentinel_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        Surface(
                            onClick = { viewModel.toggleLegalSheet(true) },
                            color = ext.emeraldContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ext.emeraldSafe.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("legal_badge_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Gavel,
                                    contentDescription = "Charte légale",
                                    tint = ext.emeraldSafe,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.legal_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.emeraldSafe
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                signOutSentinel(credentialManager, scope)
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Se déconnecter",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        AppMode.entries.forEach { mode ->
                            val selected = currentMode == mode
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.setMode(mode) },
                                icon = {
                                    ModeIcon(mode = mode, selected = selected, unreadCount = unreadCount)
                                },
                                label = { Text(mode.title, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${mode.name.lowercase()}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.size(12.dp))
                        AppMode.entries.forEach { mode ->
                            val selected = currentMode == mode
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.setMode(mode) },
                                icon = {
                                    ModeIcon(mode = mode, selected = selected, unreadCount = unreadCount)
                                },
                                label = { Text(mode.title, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("rail_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 860.dp)) {
                        when (currentMode) {
                            AppMode.MISSION -> MissionDashboardScreen(
                                targetInput = targetInput,
                                selectedType = selectedType,
                                selectedTab = selectedTab,
                                scanState = scanState,
                                aiState = aiState,
                                copilotMessages = copilotMessages,
                                copilotStreaming = copilotStreaming,
                                isWatched = isCurrentWatched,
                                openedFromHistory = openedFromHistory,
                                onTargetInputChange = viewModel::setTargetInput,
                                onTargetTypeSelect = viewModel::setTargetType,
                                onTabSelect = viewModel::setDashboardTab,
                                onLaunchScan = { viewModel.launchScan() },
                                onQuickScan = { value, type -> viewModel.launchScan(value, type) },
                                onToggleWatch = viewModel::toggleWatchCurrentScan,
                                onExportPdf = viewModel::exportCurrentPdf,
                                onRetryGemini = viewModel::retryGeminiAnalysis,
                                onSendCopilot = viewModel::sendCopilotQuestion,
                                onBackFromHistory = viewModel::returnFromHistoryDetail
                            )

                            AppMode.SURVEILLANCE -> SurveillanceScreen(
                                watchedState = watchedState,
                                onRecheck = viewModel::recheckWatchedTarget,
                                onRemove = viewModel::removeWatchedTarget
                            )

                            AppMode.HISTORY -> HistoryScreen(
                                historyState = historyState,
                                onOpenScan = viewModel::openScanFromHistory,
                                onDeleteScan = viewModel::deleteHistoryScan
                            )

                            AppMode.ALERTS -> AlertsScreen(
                                alertsState = alertsState,
                                onMarkRead = viewModel::markAlertRead,
                                onMarkAllRead = viewModel::markAllAlertsRead,
                                onClearAll = viewModel::clearAlerts
                            )
                        }
                    }
                }
            }
        }
    }

    if (legalAccepted == false || showLegalSheet) {
        LegalCharterDialog(
            requireAcceptance = legalAccepted == false,
            onAccept = { viewModel.acceptLegalTerms() },
            onDismiss = { viewModel.toggleLegalSheet(false) }
        )
    }
}

@Composable
private fun ModeIcon(mode: AppMode, selected: Boolean, unreadCount: Int) {
    val icon = when (mode) {
        AppMode.MISSION -> if (selected) Icons.Filled.Radar else Icons.Outlined.Radar
        AppMode.SURVEILLANCE -> if (selected) Icons.Filled.RemoveRedEye else Icons.Outlined.RemoveRedEye
        AppMode.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
        AppMode.ALERTS -> if (selected) Icons.Filled.Notifications else Icons.Outlined.Notifications
    }
    if (mode == AppMode.ALERTS && unreadCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (unreadCount > 9) "9+" else "$unreadCount")
                }
            }
        ) {
            Icon(icon, contentDescription = mode.title)
        }
    } else {
        Icon(icon, contentDescription = mode.title)
    }
}
