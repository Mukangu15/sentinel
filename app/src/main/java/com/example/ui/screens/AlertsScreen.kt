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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ChangeAlert
import com.example.ui.FirestoreListState
import com.example.ui.components.RiskLevelBadge
import com.example.ui.components.SentinelPanel
import com.example.ui.theme.LocalSentinelColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlertsScreen(
    alertsState: FirestoreListState<List<ChangeAlert>>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSentinelColors.current
    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (alertsState) {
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
                            Text("Chargement des alertes cloud…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            is FirestoreListState.Error -> {
                item {
                    SentinelPanel(borderColor = ext.crimsonCritical) {
                        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ext.crimsonCritical)
                            Text(alertsState.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            is FirestoreListState.Success -> {
                val alerts = alertsState.data
                if (alerts.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onMarkAllRead,
                                modifier = Modifier.testTag("mark_all_alerts_read_button")
                            ) {
                                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Tout marquer lu", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = onClearAll,
                                modifier = Modifier.testTag("clear_alerts_button")
                            ) {
                                Text("Effacer tout", color = ext.crimsonCritical)
                            }
                        }
                    }
                }

                if (alerts.isEmpty()) {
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
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = "Aucune alerte",
                                    tint = ext.emeraldSafe,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text("Aucune alerte de changement", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Les alertes apparaissent automatiquement lorsqu'une cible surveillée présente de nouveaux sous-domaines, une régression HTTP ou une hausse du score d'exposition.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(alerts, key = { it.id }) { alert ->
                        val borderColor = if (!alert.readStatus) MaterialTheme.colorScheme.primary else ext.panelBorder
                        SentinelPanel(
                            borderColor = borderColor,
                            modifier = Modifier
                                .clickable { onMarkRead(alert.id) }
                                .testTag("alert_item_${alert.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = alert.targetDisplay,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    RiskLevelBadge(alert.resolvedSeverity())
                                }
                                Text(alert.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(alert.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${fmt.format(Date(alert.createdAtEpochMs))} • ${if (alert.readStatus) "Lu" else "Nouveau"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (alert.readStatus) ext.textMuted else ext.emeraldSafe
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
