package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiStreamState
import com.example.data.model.CopilotMessage
import com.example.data.model.DashboardTab
import com.example.data.model.OsintScanResult
import com.example.data.model.TargetType
import com.example.ui.ScanUiState
import com.example.ui.components.AttackSurfaceMapCanvas
import com.example.ui.components.ExposureGaugeCard
import com.example.ui.components.RiskLevelBadge
import com.example.ui.components.SentinelPanel
import com.example.ui.theme.LocalSentinelColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MissionDashboardScreen(
    targetInput: String,
    selectedType: TargetType,
    selectedTab: DashboardTab,
    scanState: ScanUiState,
    aiState: AiStreamState,
    copilotMessages: List<CopilotMessage>,
    copilotStreaming: Boolean,
    isWatched: Boolean,
    openedFromHistory: Boolean,
    onTargetInputChange: (String) -> Unit,
    onTargetTypeSelect: (TargetType) -> Unit,
    onTabSelect: (DashboardTab) -> Unit,
    onLaunchScan: () -> Unit,
    onQuickScan: (String, TargetType) -> Unit,
    onToggleWatch: () -> Unit,
    onExportPdf: () -> Unit,
    onRetryGemini: () -> Unit,
    onSendCopilot: (String) -> Unit,
    onBackFromHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val ext = LocalSentinelColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (openedFromHistory) {
            item {
                OutlinedButton(
                    onClick = onBackFromHistory,
                    modifier = Modifier.testTag("back_to_history_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour à l'historique")
                    Spacer(Modifier.width(8.dp))
                    Text("Retour à l'historique")
                }
            }
        }

        // Command Center Input Hero Banner
        item {
            SentinelPanel(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_sentinel_radar_bg),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.22f)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Radar,
                                    contentDescription = "Radar OSINT",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "CONSOLE D'ACQUISITION OSINT",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                color = ext.aiVioletContainer,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, ext.aiViolet.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "GEMINI + CLOUD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.aiViolet,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TargetType.entries) { type ->
                                FilterChip(
                                    selected = selectedType == type,
                                    onClick = { onTargetTypeSelect(type) },
                                    label = { Text(type.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.testTag("target_type_${type.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = targetInput,
                            onValueChange = onTargetInputChange,
                            placeholder = { Text(selectedType.hint, color = ext.textMuted) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = "Cible",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboard?.hide()
                                    onLaunchScan()
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = ext.panelBorder,
                                focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.8f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.8f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("target_input_field")
                        )

                        Button(
                            onClick = {
                                keyboard?.hide()
                                onLaunchScan()
                            },
                            enabled = scanState !is ScanUiState.Scanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("launch_scan_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.scan_button_label), fontWeight = FontWeight.Bold)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickTargetChip("example.com", TargetType.DOMAIN, onQuickScan)
                            QuickTargetChip("cloudflare.com", TargetType.DOMAIN, onQuickScan)
                            QuickTargetChip("torvalds", TargetType.HANDLE, onQuickScan)
                            QuickTargetChip("Mistral", TargetType.COMPANY, onQuickScan)
                        }
                    }
                }
            }
        }

        if (scanState is ScanUiState.Scanning) {
            item {
                SentinelPanel(borderColor = MaterialTheme.colorScheme.primary) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "TÉLÉMÉTRIE OSINT EN COURS",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${(scanState.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = ext.emeraldSafe
                            )
                        }
                        LinearProgressIndicator(
                            progress = { scanState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = ext.gridLine
                        )
                        Text(
                            text = scanState.stepTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (scanState is ScanUiState.Error) {
            item {
                SentinelPanel(borderColor = ext.crimsonCritical) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = "Erreur",
                            tint = ext.crimsonCritical
                        )
                        Column {
                            Text("Analyse interrompue", style = MaterialTheme.typography.titleMedium, color = ext.crimsonCritical)
                            Text(scanState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        if (scanState is ScanUiState.Idle) {
            item {
                SentinelPanel {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Bouclier Sentinel",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Prêt pour la reconnaissance passive",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Entrez un domaine, une entreprise, un pseudo public ou une URL. Les résultats sont corrélés par Gemini 4 et synchronisés dans votre coffre Cloud Firestore.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (scanState is ScanUiState.Result) {
            val scan = scanState.scan

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleWatch,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_watch_button"),
                        border = BorderStroke(
                            1.dp,
                            if (isWatched) ext.emeraldSafe else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = if (isWatched) Icons.Filled.RemoveRedEye else Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            tint = if (isWatched) ext.emeraldSafe else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isWatched) stringResource(R.string.unwatch_target_button) else stringResource(R.string.watch_target_button),
                            color = if (isWatched) ext.emeraldSafe else MaterialTheme.colorScheme.primary
                        )
                    }

                    Button(
                        onClick = onExportPdf,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_pdf_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.export_pdf_button))
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiChip("Sous-dom.", "${scan.subdomains.size}", Modifier.weight(1f))
                    KpiChip("Tech", "${scan.technologies.size}", Modifier.weight(1f))
                    KpiChip("Risques", "${scan.risks.size}", Modifier.weight(1f))
                    KpiChip("Dépôts", "${scan.publicReposCount}", Modifier.weight(1f))
                }
            }

            item {
                ScrollableTabRow(
                    selectedTabIndex = DashboardTab.entries.indexOf(selectedTab),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    edgePadding = 4.dp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    DashboardTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { onTabSelect(tab) },
                            text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.testTag("dashboard_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            when (selectedTab) {
                DashboardTab.MAP -> {
                    item {
                        ExposureGaugeCard(
                            score = scan.exposureScore,
                            label = scan.exposureLabel,
                            breakdown = scan.breakdown
                        )
                    }
                    item {
                        AttackSurfaceMapCanvas(
                            nodes = scan.graphNodes,
                            edges = scan.graphEdges
                        )
                    }
                    item { TimelineSection(scan) }
                    item { SourceStatusSection(scan) }
                }

                DashboardTab.SUBDOMAINS -> item { SubdomainsAndDnsSection(scan) }
                DashboardTab.TECH -> item { TechAndTlsSection(scan) }
                DashboardTab.SECRETS -> item { SecretIndicatorsSection(scan) }
                DashboardTab.AI_RISKS -> {
                    item {
                        RisksAndAiSection(
                            scan = scan,
                            aiState = aiState,
                            copilotMessages = copilotMessages,
                            copilotStreaming = copilotStreaming,
                            onRetryGemini = onRetryGemini,
                            onSendCopilot = onSendCopilot
                        )
                    }
                }
                DashboardTab.REPORT -> item { FullReportSection(scan, onExportPdf) }
            }
        }
    }
}

@Composable
private fun QuickTargetChip(
    value: String,
    type: TargetType,
    onClick: (String, TargetType) -> Unit
) {
    Surface(
        onClick = { onClick(value, type) },
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, LocalSentinelColors.current.panelBorder),
        modifier = Modifier.testTag("quick_target_${value.replace(".", "_")}")
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun KpiChip(title: String, value: String, modifier: Modifier = Modifier) {
    SentinelPanel(modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TimelineSection(scan: OsintScanResult) {
    SentinelPanel {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("CHRONOLOGIE D'EXÉCUTION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            scan.timeline.forEach { ev ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = ev.timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalSentinelColors.current.textMuted
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ev.phase, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(ev.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    RiskLevelBadge(ev.severity)
                }
            }
        }
    }
}

@Composable
private fun SourceStatusSection(scan: OsintScanResult) {
    val ext = LocalSentinelColors.current
    SentinelPanel {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SOURCES PUBLIQUES INTERROGÉES", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            scan.sourceStatuses.forEach { st ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (st.ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (st.ok) ext.emeraldSafe else ext.amberWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(st.sourceName, style = MaterialTheme.typography.titleSmall)
                            Text(st.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text("${st.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                }
            }
        }
    }
}

@Composable
private fun SubdomainsAndDnsSection(scan: OsintScanResult) {
    var filter by remember { mutableStateOf("") }
    val filteredSubs = remember(scan.subdomains, filter) {
        if (filter.isBlank()) scan.subdomains else scan.subdomains.filter {
            it.host.contains(filter, ignoreCase = true) || it.environmentTag.contains(filter, ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SentinelPanel {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("SOUS-DOMAINES (${filteredSubs.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filtrer un sous-domaine ou tag (dev, api…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filteredSubs.isEmpty()) {
                    Text("Aucun sous-domaine public indexé pour cette cible.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    filteredSubs.forEach { sub ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sub.host, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("${sub.environmentTag} • Source : ${sub.source}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            RiskLevelBadge(sub.riskLevel)
                        }
                    }
                }
            }
        }

        SentinelPanel {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("ENREGISTREMENTS DNS PUBLICS (${scan.dnsRecords.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (scan.dnsRecords.isEmpty()) {
                    Text("Aucun enregistrement DNS résolu.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    scan.dnsRecords.take(20).forEach { rec ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("[${rec.type}] ${rec.name}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    rec.providerHint?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = LocalSentinelColors.current.emeraldSafe)
                                    }
                                }
                                Text(rec.value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TechAndTlsSection(scan: OsintScanResult) {
    val ext = LocalSentinelColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SentinelPanel {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("TECHNOLOGIES DÉTECTÉES (${scan.technologies.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (scan.technologies.isEmpty()) {
                    Text("Aucune signature technologique passive détectée.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    scan.technologies.forEach { tech ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(tech.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(tech.category, style = MaterialTheme.typography.labelSmall, color = ext.aiViolet)
                                }
                                Text(tech.evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        SentinelPanel {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Http, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("SÉCURITÉ HTTP & TLS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = "TLS : ${scan.tlsSummary ?: "Non disponible (cible sans HTTPS direct)"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (scan.securityHeadersPresent.isNotEmpty()) {
                    Text("En-têtes présents :", style = MaterialTheme.typography.labelMedium, color = ext.emeraldSafe)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        scan.securityHeadersPresent.forEach { hdr ->
                            Surface(color = ext.emeraldContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(hdr, style = MaterialTheme.typography.labelSmall, color = ext.emeraldSafe, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
                if (scan.securityHeadersMissing.isNotEmpty()) {
                    Text("En-têtes manquants :", style = MaterialTheme.typography.labelMedium, color = ext.amberWarning)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        scan.securityHeadersMissing.forEach { hdr ->
                            Surface(color = ext.amberContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(hdr, style = MaterialTheme.typography.labelSmall, color = ext.amberWarning, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecretIndicatorsSection(scan: OsintScanResult) {
    val ext = LocalSentinelColors.current
    SentinelPanel {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("EXPOSITIONS DÉPÔTS PUBLICS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = "Audit passif de l'arborescence publique (${scan.publicReposCount} dépôt(s) inspecté(s)). Aucun contenu confidentiel n'est téléchargé ni affiché.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (scan.secretIndicators.isEmpty()) {
                Surface(color = ext.emeraldContainer, shape = RoundedCornerShape(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ext.emeraldSafe)
                        Text(
                            "Aucun fichier de configuration sensible détecté à la racine des dépôts publics inspectés.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                scan.secretIndicators.forEach { ind ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ext.crimsonCritical.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${ind.repository} / ${ind.filePath}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                RiskLevelBadge(ind.riskLevel)
                            }
                            Text(ind.indicatorType, style = MaterialTheme.typography.titleSmall, color = ext.amberWarning)
                            Text(ind.maskedSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Correctif : ${ind.recommendation}", style = MaterialTheme.typography.bodySmall, color = ext.emeraldSafe)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RisksAndAiSection(
    scan: OsintScanResult,
    aiState: AiStreamState,
    copilotMessages: List<CopilotMessage>,
    copilotStreaming: Boolean,
    onRetryGemini: () -> Unit,
    onSendCopilot: (String) -> Unit
) {
    val ext = LocalSentinelColors.current
    var questionInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Gemini 4 Deep Intelligence Card
        SentinelPanel(borderColor = ext.aiViolet.copy(alpha = 0.65f)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ext.aiViolet)
                        Text("ANALYSTE GEMINI AI LOGIC", style = MaterialTheme.typography.labelLarge, color = ext.aiViolet)
                    }
                    Surface(color = ext.aiVioletContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "GEMINI 4",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.aiViolet,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                when {
                    aiState is AiStreamState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = ext.aiViolet,
                                strokeWidth = 2.dp
                            )
                            Text(
                                "Corrélation sémantique Gemini en streaming…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    aiState is AiStreamState.Error -> {
                        Surface(color = ext.crimsonContainer, shape = RoundedCornerShape(10.dp)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                OutlinedButton(onClick = onRetryGemini) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Relancer l'analyse Gemini")
                                }
                            }
                        }
                    }

                    scan.aiAnalysis != null -> {
                        val ai = scan.aiAnalysis
                        Text("Synthèse exécutive", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(ai.executiveSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        if (ai.anomalies.isNotEmpty()) {
                            Text("Anomalies détectées", style = MaterialTheme.typography.titleSmall, color = ext.amberWarning)
                            ai.anomalies.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
                        }

                        if (ai.hypotheses.isNotEmpty()) {
                            Text("Hypothèses défensives", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            ai.hypotheses.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
                        }

                        if (ai.prioritizedRisks.isNotEmpty()) {
                            Text("Priorisation des risques", style = MaterialTheme.typography.titleSmall, color = ext.crimsonCritical)
                            ai.prioritizedRisks.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
                        }

                        if (ai.remediations.isNotEmpty()) {
                            Text("Correctifs recommandés", style = MaterialTheme.typography.titleSmall, color = ext.emeraldSafe)
                            ai.remediations.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                }
            }
        }

        // Interactive Gemini Security Copilot Chat
        SentinelPanel(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("COPILOT SÉCURITÉ GEMINI (INTERACTIF)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CopilotSuggestionChip("Priorité #1 à corriger ?", enabled = !copilotStreaming, onClick = onSendCopilot)
                    CopilotSuggestionChip("Génère une CSP stricte", enabled = !copilotStreaming, onClick = onSendCopilot)
                    CopilotSuggestionChip("Plan d'action 48h", enabled = !copilotStreaming, onClick = onSendCopilot)
                }

                copilotMessages.forEach { msg ->
                    Surface(
                        color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (msg.isUser) "VOUS" else "SENTINEL GEMINI",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.isUser) MaterialTheme.colorScheme.primary else ext.aiViolet
                            )
                            Text(msg.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        placeholder = { Text("Poser une question à Gemini sur ce scan…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copilot_input_field")
                    )
                    IconButton(
                        onClick = {
                            val q = questionInput
                            questionInput = ""
                            onSendCopilot(q)
                        },
                        enabled = questionInput.isNotBlank() && !copilotStreaming,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("copilot_send_button")
                    ) {
                        if (copilotStreaming) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Envoyer à Gemini", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // Risk Matrix
        SentinelPanel {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.GppBad, contentDescription = null, tint = ext.crimsonCritical)
                    Text("MATRICE DES RISQUES (${scan.risks.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (scan.risks.isEmpty()) {
                    Text("Aucun risque significatif remonté.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    scan.risks.forEach { risk ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ext.panelBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(risk.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(8.dp))
                                    RiskLevelBadge(risk.level)
                                }
                                Text(risk.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Impact : ${risk.impact}", style = MaterialTheme.typography.bodySmall, color = ext.amberWarning)
                                Text("Correctif : ${risk.remediation}", style = MaterialTheme.typography.bodySmall, color = ext.emeraldSafe)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CopilotSuggestionChip(label: String, enabled: Boolean, onClick: (String) -> Unit) {
    Surface(
        onClick = { if (enabled) onClick(label) },
        shape = RoundedCornerShape(8.dp),
        color = LocalSentinelColors.current.aiVioletContainer,
        border = BorderStroke(1.dp, LocalSentinelColors.current.aiViolet.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalSentinelColors.current.aiViolet,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FullReportSection(scan: OsintScanResult, onExportPdf: () -> Unit) {
    val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date(scan.scannedAtEpochMs))
    SentinelPanel {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("RAPPORT COMPLET DE SÉCURITÉ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Cible : ${scan.normalizedTarget} • $dateStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val reportText = scan.aiAnalysis?.readableReport?.takeIf { it.isNotBlank() }
                ?: "Rapport exécutif en cours de génération par Gemini ou prêt pour l'export PDF complet (${scan.subdomains.size} sous-domaines, ${scan.risks.size} risques)."

            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, LocalSentinelColors.current.panelBorder)
            ) {
                Text(
                    text = reportText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Button(
                onClick = onExportPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("report_export_pdf_button")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Générer & Partager le PDF")
            }
        }
    }
}
