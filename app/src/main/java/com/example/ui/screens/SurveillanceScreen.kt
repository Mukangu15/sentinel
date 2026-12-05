package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.WatchedTarget
import com.example.ui.FirestoreListState
import com.example.ui.components.SentinelPanel
import com.example.ui.theme.LocalSentinelColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SurveillanceScreen(
    watchedState: FirestoreListState<List<WatchedTarget>>,
    onRecheck: (WatchedTarget) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSentinelColors.current
    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SentinelPanel(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("MODE SURVEILLANCE CLOUD (FIRESTORE)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Compare les nouveaux scans passifs à votre référence cloud (nouveaux sous-domaines, dérive d'en-têtes HTTP, variation du score d'exposition) et déclenche des alertes automatiques.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        when (watchedState) {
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
                            Text("Synchronisation Firestore…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            is FirestoreListState.Error -> {
                item {
                    SentinelPanel(borderColor = ext.crimsonCritical) {
                        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ext.crimsonCritical)
                            Text(watchedState.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            is FirestoreListState.Success -> {
                val watchedTargets = watchedState.data
                if (watchedTargets.isEmpty()) {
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
                                    imageVector = Icons.Filled.RemoveRedEye,
                                    contentDescription = "Aucune cible surveillée",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text("Aucune cible en surveillance", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Lancez une analyse dans Mission puis appuyez sur « Surveiller » pour suivre ses changements dans le cloud.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(watchedTargets, key = { it.id }) { target ->
                        SentinelPanel {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(target.displayTarget, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            "${target.resolvedTargetType().label} • Vérifié le ${fmt.format(Date(target.lastCheckedEpochMs))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemove(target.id) },
                                        modifier = Modifier.testTag("remove_watch_${target.id}")
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Retirer de la surveillance", tint = ext.crimsonCritical)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("Score réf. : ${target.lastExposureScore}/100", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("Sous-dom. : ${target.lastSubdomainCount}", style = MaterialTheme.typography.labelMedium, color = ext.emeraldSafe)
                                    Text("En-têtes abs. : ${target.lastMissingHeadersCount}", style = MaterialTheme.typography.labelMedium, color = ext.amberWarning)
                                }

                                Button(
                                    onClick = { onRecheck(target) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("recheck_watch_${target.id}")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Vérifier les changements")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
