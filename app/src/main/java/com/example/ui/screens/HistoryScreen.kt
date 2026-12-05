package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.OsintScanResult
import com.example.ui.FirestoreListState
import com.example.ui.components.ScoreHistorySparkline
import com.example.ui.components.SentinelPanel
import com.example.ui.theme.LocalSentinelColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    historyState: FirestoreListState<List<OsintScanResult>>,
    onOpenScan: (OsintScanResult) -> Unit,
    onDeleteScan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE)
    val ext = LocalSentinelColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Rechercher dans l'historique cloud…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Rechercher") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_field")
            )
        }

        when (historyState) {
            is FirestoreListState.Loading -> {
                item {
                    SentinelPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Chargement des archives Firestore…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            is FirestoreListState.Error -> {
                item {
                    SentinelPanel(borderColor = ext.crimsonCritical) {
                        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ext.crimsonCritical)
                            Text(historyState.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            is FirestoreListState.Success -> {
                val scans = historyState.data
                val filtered = if (query.isBlank()) scans else scans.filter {
                    it.normalizedTarget.contains(query, ignoreCase = true) ||
                        it.exposureLabel.contains(query, ignoreCase = true)
                }

                if (scans.size >= 2) {
                    item {
                        ScoreHistorySparkline(
                            scoresAscending = scans.take(12).reversed().map { it.exposureScore }
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        SentinelPanel {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = "Historique vide",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text("Aucun scan archivé", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Chaque analyse OSINT exécutée est sauvegardée dans votre espace Firestore chiffré.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.scanId }) { scan ->
                        val scoreColor = when {
                            scan.exposureScore >= 75 -> ext.crimsonCritical
                            scan.exposureScore >= 50 -> ext.amberWarning
                            else -> ext.emeraldSafe
                        }
                        SentinelPanel(
                            modifier = Modifier
                                .clickable { onOpenScan(scan) }
                                .testTag("history_item_${scan.scanId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(scan.normalizedTarget, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        "${scan.targetType.label} • ${fmt.format(Date(scan.scannedAtEpochMs))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${scan.subdomains.size} sous-dom. • ${scan.risks.size} risques • ${scan.secretIndicators.size} expo. dépôts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${scan.exposureScore}/100",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = scoreColor,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                    IconButton(onClick = { onDeleteScan(scan.scanId) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Supprimer le scan", tint = ext.textMuted)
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
