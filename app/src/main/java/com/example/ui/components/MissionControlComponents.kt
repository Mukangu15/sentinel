package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ExposureBreakdown
import com.example.data.model.GraphEdge
import com.example.data.model.GraphNode
import com.example.data.model.NodeCategory
import com.example.data.model.RiskLevel
import com.example.ui.theme.LocalSentinelColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun SentinelPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = LocalSentinelColors.current.panelBorder,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        content()
    }
}

@Composable
fun RiskLevelBadge(level: RiskLevel, modifier: Modifier = Modifier) {
    val ext = LocalSentinelColors.current
    val (fg, bg) = when (level) {
        RiskLevel.CRITIQUE -> ext.crimsonCritical to ext.crimsonContainer
        RiskLevel.ELEVE -> ext.crimsonCritical to ext.crimsonContainer
        RiskLevel.MOYEN -> ext.amberWarning to ext.amberContainer
        RiskLevel.FAIBLE -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
        RiskLevel.INFO -> ext.emeraldSafe to ext.emeraldContainer
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f))
    ) {
        Text(
            text = level.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ExposureGaugeCard(
    score: Int,
    label: String,
    breakdown: ExposureBreakdown,
    modifier: Modifier = Modifier
) {
    val ext = LocalSentinelColors.current
    val primary = MaterialTheme.colorScheme.primary
    val animatedScore by animateFloatAsState(
        targetValue = score.toFloat(),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "exposure_score_anim"
    )

    val scoreColor = when {
        score >= 75 -> ext.crimsonCritical
        score >= 50 -> ext.amberWarning
        score >= 25 -> primary
        else -> ext.emeraldSafe
    }

    SentinelPanel(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 11.dp.toPx()
                        val pad = strokeW / 2f
                        val arcSize = Size(size.width - strokeW, size.height - strokeW)
                        drawArc(
                            color = ext.gridLine,
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = scoreColor,
                            startAngle = 135f,
                            sweepAngle = (animatedScore / 100f) * 270f,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$score",
                            style = MaterialTheme.typography.displaySmall,
                            color = scoreColor
                        )
                        Text(
                            text = "/100",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "SCORE D'EXPOSITION",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.headlineSmall,
                        color = scoreColor
                    )
                    BreakdownBar("Surface CT/DNS", breakdown.attackSurfaceScore, primary)
                    BreakdownBar("En-têtes HTTP", breakdown.headerSecurityScore, ext.amberWarning)
                    BreakdownBar("Hygiène Dépôts", breakdown.repoExposureScore, ext.crimsonCritical)
                    BreakdownBar("DNS & TLS", (breakdown.dnsHygieneScore + breakdown.tlsCryptoScore) / 2, ext.emeraldSafe)
                }
            }
        }
    }
}

@Composable
private fun BreakdownBar(label: String, value: Int, barColor: Color) {
    val ext = LocalSentinelColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$value%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ext.gridLine)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((value.coerceIn(0, 100) / 100f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun AttackSurfaceMapCanvas(
    nodes: List<GraphNode>,
    edges: List<GraphEdge>,
    modifier: Modifier = Modifier
) {
    val ext = LocalSentinelColors.current
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    var selectedNode by remember(nodes) { mutableStateOf(nodes.firstOrNull()) }
    var nodePositions by remember { mutableStateOf<Map<String, Offset>>(emptyMap()) }

    SentinelPanel(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CARTE DE SURFACE D'ATTAQUE",
                    style = MaterialTheme.typography.labelMedium,
                    color = primary
                )
                Text(
                    text = "${nodes.size} nœuds • Touchez un nœud",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, ext.gridLine, RoundedCornerShape(12.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(nodes) {
                            detectTapGestures { tapOffset ->
                                val hit = nodePositions.entries.minByOrNull { (_, pos) ->
                                    hypot(tapOffset.x - pos.x, tapOffset.y - pos.y)
                                }
                                if (hit != null && hypot(tapOffset.x - hit.value.x, tapOffset.y - hit.value.y) < 42.dp.toPx()) {
                                    selectedNode = nodes.firstOrNull { it.id == hit.key }
                                }
                            }
                        }
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radiusOuter = minOf(size.width, size.height) * 0.37f

                    // Subtle tactical radar rings
                    listOf(0.45f, 0.78f, 1.05f).forEach { mult ->
                        drawCircle(
                            color = ext.gridLine,
                            radius = radiusOuter * mult,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    val computed = mutableMapOf<String, Offset>()
                    val root = nodes.firstOrNull { it.category == NodeCategory.ROOT_TARGET }
                    if (root != null) computed[root.id] = center

                    val satellites = nodes.filter { it.category != NodeCategory.ROOT_TARGET }
                    satellites.forEachIndexed { index, node ->
                        val angle = (2.0 * PI * index / maxOf(1, satellites.size)) - PI / 2.0
                        val ringDist = if (index % 2 == 0) radiusOuter else radiusOuter * 0.72f
                        val x = center.x + (ringDist * cos(angle)).toFloat()
                        val y = center.y + (ringDist * sin(angle)).toFloat()
                        computed[node.id] = Offset(x, y)
                    }
                    nodePositions = computed

                    // Draw edges
                    edges.forEach { edge ->
                        val p1 = computed[edge.fromId]
                        val p2 = computed[edge.toId]
                        if (p1 != null && p2 != null) {
                            drawLine(
                                color = primary.copy(alpha = 0.28f),
                                start = p1,
                                end = p2,
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
                    }

                    // Draw nodes
                    nodes.forEach { node ->
                        val pos = computed[node.id] ?: return@forEach
                        val color = when {
                            node.category == NodeCategory.ROOT_TARGET -> primary
                            node.riskLevel == RiskLevel.CRITIQUE || node.riskLevel == RiskLevel.ELEVE -> ext.crimsonCritical
                            node.riskLevel == RiskLevel.MOYEN -> ext.amberWarning
                            node.category == NodeCategory.TECHNOLOGY -> ext.aiViolet
                            else -> ext.emeraldSafe
                        }
                        val isSelected = selectedNode?.id == node.id
                        val r = if (node.category == NodeCategory.ROOT_TARGET) 16.dp.toPx() else 9.dp.toPx()

                        if (isSelected) {
                            drawCircle(
                                color = color.copy(alpha = 0.28f),
                                radius = r + 8.dp.toPx(),
                                center = pos
                            )
                        }
                        drawCircle(color = color.copy(alpha = 0.9f), radius = r, center = pos)
                        drawCircle(
                            color = onSurface.copy(alpha = 0.85f),
                            radius = r,
                            center = pos,
                            style = Stroke(width = if (isSelected) 2.dp.toPx() else 1.dp.toPx())
                        )
                    }
                }
            }

            selectedNode?.let { node ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ext.panelBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = node.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RiskLevelBadge(level = node.riskLevel)
                    }
                }
            }
        }
    }
}

@Composable
fun ScoreHistorySparkline(
    scoresAscending: List<Int>,
    modifier: Modifier = Modifier
) {
    val ext = LocalSentinelColors.current
    val primary = MaterialTheme.colorScheme.primary
    if (scoresAscending.size < 2) return

    SentinelPanel(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "ÉVOLUTION DU SCORE D'EXPOSITION",
                style = MaterialTheme.typography.labelMedium,
                color = primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
            ) {
                val stepX = size.width / (scoresAscending.size - 1).coerceAtLeast(1)
                val path = Path()
                val fillPath = Path()
                scoresAscending.forEachIndexed { idx, score ->
                    val x = idx * stepX
                    val y = size.height - (score.coerceIn(0, 100) / 100f) * (size.height - 16f) - 8f
                    if (idx == 0) {
                        path.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        path.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(primary.copy(alpha = 0.25f), Color.Transparent)
                    )
                )
                drawPath(
                    path = path,
                    color = primary,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
                scoresAscending.forEachIndexed { idx, score ->
                    val x = idx * stepX
                    val y = size.height - (score.coerceIn(0, 100) / 100f) * (size.height - 16f) - 8f
                    drawCircle(color = ext.emeraldSafe, radius = 4.dp.toPx(), center = Offset(x, y))
                }
            }
        }
    }
}

@Composable
fun AiPlaceholderNoticeCard(notice: String, modifier: Modifier = Modifier) {
    val ext = LocalSentinelColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ext.aiVioletContainer,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ext.aiViolet.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = "Notice IA",
                tint = ext.aiViolet,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = notice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun LegalCharterDialog(
    requireAcceptance: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalSentinelColors.current
    Dialog(
        onDismissRequest = { if (!requireAcceptance) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !requireAcceptance,
            dismissOnClickOutside = !requireAcceptance
        )
    ) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Gavel,
                            contentDescription = "Charte légale",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.legal_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "CADRE STRICTEMENT DÉFENSIF & PASSIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldSafe
                        )
                    }
                }

                LegalRuleItem("1. Sources 100% publiques", "Sentinel interroge exclusivement des journaux publics (crt.sh), DNS publics (dns.google), en-têtes HTTP standards et métadonnées API publiques.")
                LegalRuleItem("2. Aucun accès non autorisé", "Aucune tentative d'intrusion, de force brute, d'énumération agressive ou de contournement d'authentification n'est permise ou implémentée.")
                LegalRuleItem("3. Vie privée & CGU", "Respect strict du RGPD et des limites de requêtes des API tierces. Aucun secret brut n'est extrait ni conservé.")
                LegalRuleItem("4. Responsabilité", "N'analysez que vos propres actifs ou des cibles autorisées dans un cadre légal d'audit défensif.")

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("accept_legal_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (requireAcceptance) stringResource(R.string.legal_accept_button) else "Fermer",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalRuleItem(title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = null,
            tint = LocalSentinelColors.current.emeraldSafe,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
