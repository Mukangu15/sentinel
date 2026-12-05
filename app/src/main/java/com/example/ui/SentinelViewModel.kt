package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SentinelRepository
import com.example.data.ai.AiAnalystRepository
import com.example.data.ai.AiStreamState
import com.example.data.local.SentinelPrefs
import com.example.data.model.ChangeAlert
import com.example.data.model.CopilotMessage
import com.example.data.model.DashboardTab
import com.example.data.model.OsintScanResult
import com.example.data.model.TargetType
import com.example.data.model.WatchedTarget
import com.example.data.pdf.PdfReportGenerator
import com.example.data.remote.OsintScannerEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class AppMode(val title: String) {
    MISSION("Mission"),
    SURVEILLANCE("Surveillance"),
    HISTORY("Historique"),
    ALERTS("Alertes")
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(val stepTitle: String, val progress: Float) : ScanUiState
    data class Result(val scan: OsintScanResult) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface FirestoreListState<out T> {
    data object Loading : FirestoreListState<Nothing>
    data class Success<T>(val data: T) : FirestoreListState<T>
    data class Error(val message: String) : FirestoreListState<Nothing>
}

class SentinelViewModel(
    private val repository: SentinelRepository,
    private val scannerEngine: OsintScannerEngine,
    private val aiAnalyst: AiAnalystRepository,
    private val pdfGenerator: PdfReportGenerator,
    private val prefs: SentinelPrefs,
    private val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "SentinelVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }

    val legalAccepted: StateFlow<Boolean?> = prefs.legalAccepted
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val historyState: StateFlow<FirestoreListState<List<OsintScanResult>>> =
        repository.observeScans(currentUserId)
            .map<List<OsintScanResult>, FirestoreListState<List<OsintScanResult>>> {
                FirestoreListState.Success(it)
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Error observing scans", root)
                emit(FirestoreListState.Error(root.message ?: "Impossible de charger l'historique cloud."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FirestoreListState.Loading)

    val watchedTargetsState: StateFlow<FirestoreListState<List<WatchedTarget>>> =
        repository.observeWatchedTargets(currentUserId)
            .map<List<WatchedTarget>, FirestoreListState<List<WatchedTarget>>> {
                FirestoreListState.Success(it)
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Error observing watchedTargets", root)
                emit(FirestoreListState.Error(root.message ?: "Impossible de charger la surveillance."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FirestoreListState.Loading)

    val alertsState: StateFlow<FirestoreListState<List<ChangeAlert>>> =
        repository.observeAlerts(currentUserId)
            .map<List<ChangeAlert>, FirestoreListState<List<ChangeAlert>>> {
                FirestoreListState.Success(it)
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Error observing alerts", root)
                emit(FirestoreListState.Error(root.message ?: "Impossible de charger les alertes."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FirestoreListState.Loading)

    val unreadAlertCount: StateFlow<Int> = alertsState
        .map { st -> (st as? FirestoreListState.Success)?.data?.count { !it.readStatus } ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    private val _currentMode = MutableStateFlow(AppMode.MISSION)
    val currentMode: StateFlow<AppMode> = _currentMode.asStateFlow()

    private val _openedFromHistory = MutableStateFlow(false)
    val openedFromHistory: StateFlow<Boolean> = _openedFromHistory.asStateFlow()

    private val _targetInput = MutableStateFlow("")
    val targetInput: StateFlow<String> = _targetInput.asStateFlow()

    private val _selectedTargetType = MutableStateFlow(TargetType.DOMAIN)
    val selectedTargetType: StateFlow<TargetType> = _selectedTargetType.asStateFlow()

    private val _selectedDashboardTab = MutableStateFlow(DashboardTab.MAP)
    val selectedDashboardTab: StateFlow<DashboardTab> = _selectedDashboardTab.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _aiState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiState: StateFlow<AiStreamState> = _aiState.asStateFlow()

    private val _copilotMessages = MutableStateFlow<List<CopilotMessage>>(emptyList())
    val copilotMessages: StateFlow<List<CopilotMessage>> = _copilotMessages.asStateFlow()

    private val _copilotStreaming = MutableStateFlow(false)
    val copilotStreaming: StateFlow<Boolean> = _copilotStreaming.asStateFlow()

    private val _showLegalSheet = MutableStateFlow(false)
    val showLegalSheet: StateFlow<Boolean> = _showLegalSheet.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun setMode(mode: AppMode) {
        _openedFromHistory.value = false
        _currentMode.value = mode
    }

    fun setTargetInput(value: String) {
        _targetInput.value = value
    }

    fun setTargetType(type: TargetType) {
        _selectedTargetType.value = type
    }

    fun setDashboardTab(tab: DashboardTab) {
        _selectedDashboardTab.value = tab
    }

    fun toggleLegalSheet(show: Boolean) {
        _showLegalSheet.value = show
    }

    fun acceptLegalTerms() {
        viewModelScope.launch {
            prefs.setLegalAccepted(true)
            _showLegalSheet.value = false
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun returnFromHistoryDetail() {
        _openedFromHistory.value = false
        _currentMode.value = AppMode.HISTORY
    }

    fun launchScan(
        overrideInput: String? = null,
        overrideType: TargetType? = null
    ) {
        val raw = (overrideInput ?: _targetInput.value).trim()
        val type = overrideType ?: _selectedTargetType.value
        if (raw.isBlank()) {
            _snackbarMessage.value = "Saisissez un domaine, une entreprise, un pseudo ou une URL."
            return
        }
        _targetInput.value = raw
        _selectedTargetType.value = type
        _openedFromHistory.value = false
        _currentMode.value = AppMode.MISSION
        _copilotMessages.value = emptyList()
        _aiState.value = AiStreamState.Idle

        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning("Initialisation du module OSINT…", 0.08f)
            try {
                val baseScan = scannerEngine.scanTarget(raw, type) { step ->
                    _scanState.value = ScanUiState.Scanning(step.stepTitle, step.progress)
                }

                // Persist base scan immediately to Cloud Firestore
                repository.saveScan(currentUserId, baseScan)
                    .onFailure { err ->
                        _snackbarMessage.value = "Sauvegarde cloud échouée : ${err.localizedMessage ?: "erreur"}"
                    }

                // Evaluate watched target diffing & generate alerts
                repository.evaluateSurveillanceChanges(currentUserId, baseScan)
                    .onSuccess { newAlerts ->
                        if (newAlerts.isNotEmpty()) {
                            _snackbarMessage.value = "${newAlerts.size} nouvelle(s) alerte(s) de changement détectée(s) !"
                        }
                    }

                _scanState.value = ScanUiState.Result(baseScan)

                // Launch Gemini AI structured streaming analysis asynchronously
                runGeminiAnalysis(baseScan)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scanState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Échec de l'analyse OSINT passive."
                )
            }
        }
    }

    fun retryGeminiAnalysis() {
        val currentScan = (_scanState.value as? ScanUiState.Result)?.scan ?: return
        viewModelScope.launch {
            runGeminiAnalysis(currentScan)
        }
    }

    private suspend fun runGeminiAnalysis(scan: OsintScanResult) {
        aiAnalyst.analyzeScanStream(scan).collect { state ->
            _aiState.value = state
            if (state is AiStreamState.Success) {
                val updated = scan.copy(aiAnalysis = state.analysis)
                val current = (_scanState.value as? ScanUiState.Result)?.scan
                if (current?.scanId == scan.scanId) {
                    _scanState.value = ScanUiState.Result(updated)
                }
                repository.updateScanAiAnalysis(currentUserId, scan.scanId, state.analysis)
            }
        }
    }

    fun sendCopilotQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank() || _copilotStreaming.value) return
        val currentScan = (_scanState.value as? ScanUiState.Result)?.scan ?: return

        val priorHistory = _copilotMessages.value
        val userMsg = CopilotMessage(UUID.randomUUID().toString(), isUser = true, text = trimmed)
        val botMsgId = UUID.randomUUID().toString()
        _copilotMessages.value = priorHistory + userMsg + CopilotMessage(botMsgId, isUser = false, text = "…")
        _copilotStreaming.value = true

        viewModelScope.launch {
            try {
                aiAnalyst.askCopilotStream(currentScan, priorHistory, trimmed).collect { partial ->
                    _copilotMessages.value = _copilotMessages.value.map { msg ->
                        if (msg.id == botMsgId) msg.copy(text = partial) else msg
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Copilot stream failed", e)
                _copilotMessages.value = _copilotMessages.value.map { msg ->
                    if (msg.id == botMsgId) {
                        msg.copy(text = "Erreur Gemini : ${e.localizedMessage ?: "indisponible"}")
                    } else msg
                }
            } finally {
                _copilotStreaming.value = false
            }
        }
    }

    fun openScanFromHistory(scan: OsintScanResult) {
        _targetInput.value = scan.rawInput
        _selectedTargetType.value = scan.targetType
        _scanState.value = ScanUiState.Result(scan)
        _aiState.value = scan.aiAnalysis?.let { AiStreamState.Success(it) } ?: AiStreamState.Idle
        _copilotMessages.value = emptyList()
        _openedFromHistory.value = true
        _currentMode.value = AppMode.MISSION
    }

    fun deleteHistoryScan(scanId: String) {
        viewModelScope.launch {
            repository.deleteScan(currentUserId, scanId)
                .onSuccess { _snackbarMessage.value = "Scan supprimé du cloud." }
                .onFailure { _snackbarMessage.value = "Erreur suppression : ${it.localizedMessage}" }
        }
    }

    fun toggleWatchCurrentScan() {
        val current = (_scanState.value as? ScanUiState.Result)?.scan ?: return
        viewModelScope.launch {
            repository.toggleWatchTarget(currentUserId, current)
                .onSuccess { nowWatched ->
                    _snackbarMessage.value = if (nowWatched) {
                        "Surveillance cloud activée pour ${current.normalizedTarget}."
                    } else {
                        "Surveillance désactivée pour ${current.normalizedTarget}."
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = "Erreur surveillance : ${err.localizedMessage}"
                }
        }
    }

    fun recheckWatchedTarget(watched: WatchedTarget) {
        launchScan(overrideInput = watched.displayTarget, overrideType = watched.resolvedTargetType())
    }

    fun removeWatchedTarget(targetId: String) {
        viewModelScope.launch {
            repository.removeWatchedTarget(currentUserId, targetId)
                .onSuccess { _snackbarMessage.value = "Cible retirée de la surveillance." }
                .onFailure { _snackbarMessage.value = "Erreur : ${it.localizedMessage}" }
        }
    }

    fun markAlertRead(alertId: String) {
        viewModelScope.launch { repository.markAlertRead(currentUserId, alertId) }
    }

    fun markAllAlertsRead() {
        val ids = (alertsState.value as? FirestoreListState.Success)?.data
            ?.filter { !it.readStatus }
            ?.map { it.id }
            .orEmpty()
        if (ids.isEmpty()) return
        viewModelScope.launch { repository.markAllAlertsRead(currentUserId, ids) }
    }

    fun clearAlerts() {
        val ids = (alertsState.value as? FirestoreListState.Success)?.data?.map { it.id }.orEmpty()
        if (ids.isEmpty()) return
        viewModelScope.launch { repository.clearAlerts(currentUserId, ids) }
    }

    fun exportCurrentPdf() {
        val current = (_scanState.value as? ScanUiState.Result)?.scan
        if (current == null) {
            _snackbarMessage.value = "Lancez une analyse avant d'exporter en PDF."
            return
        }
        val res = pdfGenerator.generateAndSharePdf(current)
        res.onSuccess {
            _snackbarMessage.value = "Rapport PDF généré et prêt au partage."
        }.onFailure { err ->
            _snackbarMessage.value = "Erreur export PDF : ${err.localizedMessage ?: "inconnue"}"
        }
    }
}
