package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.AiAnalysisResult
import com.example.data.model.ChangeAlert
import com.example.data.model.DnsRecordFinding
import com.example.data.model.ExposureBreakdown
import com.example.data.model.GraphEdge
import com.example.data.model.GraphNode
import com.example.data.model.NodeCategory
import com.example.data.model.OsintScanResult
import com.example.data.model.RiskFinding
import com.example.data.model.RiskLevel
import com.example.data.model.SecretIndicatorFinding
import com.example.data.model.SourceStatus
import com.example.data.model.SubdomainFinding
import com.example.data.model.TargetType
import com.example.data.model.TechFinding
import com.example.data.model.TimelineEvent
import com.example.data.model.WatchedTarget
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class SentinelRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Authentification Google requise avant d'accéder à Firestore.")
        check(uid == expectedUserId) { "Changement de session détecté ; écriture inter-utilisateur refusée." }
        return uid
    }

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .trim('_')
            .ifBlank { "target" }
            .take(120)

    fun observeScans(userId: String): Flow<List<OsintScanResult>> =
        db.collection("users").document(userId).collection("scans")
            .orderBy("scannedAtEpochMs", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc -> decodeScanDocument(doc) }
            }

    fun observeWatchedTargets(userId: String): Flow<List<WatchedTarget>> =
        db.collection("users").document(userId).collection("watchedTargets")
            .orderBy("lastCheckedEpochMs", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WatchedTarget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeAlerts(userId: String): Flow<List<ChangeAlert>> =
        db.collection("users").document(userId).collection("alerts")
            .orderBy("createdAtEpochMs", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ChangeAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun saveScan(userId: String, scan: OsintScanResult): Result<Unit> {
        val docId = sanitizeDocId(scan.scanId)
        val path = "users/$userId/scans/$docId"
        return try {
            val uid = requireMatchingUser(userId)
            val payload = buildScanWriteMap(uid, scan)
            db.collection("users").document(uid).collection("scans").document(docId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateScanAiAnalysis(
        userId: String,
        scanId: String,
        ai: AiAnalysisResult
    ): Result<Unit> {
        val docId = sanitizeDocId(scanId)
        val path = "users/$userId/scans/$docId"
        return try {
            val uid = requireMatchingUser(userId)
            val aiMap = mapOf(
                "isPlaceholder" to ai.isPlaceholder,
                "notice" to ai.notice.take(300),
                "executiveSummary" to ai.executiveSummary.take(2000),
                "anomalies" to ai.anomalies.take(12),
                "hypotheses" to ai.hypotheses.take(12),
                "prioritizedRisks" to ai.prioritizedRisks.take(12),
                "remediations" to ai.remediations.take(15),
                "readableReport" to ai.readableReport.take(8000)
            )
            db.collection("users").document(uid).collection("scans").document(docId)
                .update(
                    mapOf(
                        "aiAnalysis" to aiMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScan(userId: String, scanId: String): Result<Unit> {
        val docId = sanitizeDocId(scanId)
        val path = "users/$userId/scans/$docId"
        return try {
            val uid = requireMatchingUser(userId)
            db.collection("users").document(uid).collection("scans").document(docId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleWatchTarget(userId: String, scan: OsintScanResult): Result<Boolean> {
        val targetId = sanitizeDocId(scan.normalizedTarget)
        val path = "users/$userId/watchedTargets/$targetId"
        return try {
            val uid = requireMatchingUser(userId)
            val docRef = db.collection("users").document(uid).collection("watchedTargets").document(targetId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "displayTarget" to scan.normalizedTarget.take(300),
                    "targetType" to scan.targetType.name,
                    "lastScanId" to sanitizeDocId(scan.scanId),
                    "lastExposureScore" to scan.exposureScore.coerceIn(0, 100),
                    "lastSubdomainCount" to scan.subdomains.size.coerceIn(0, 10000),
                    "lastMissingHeadersCount" to scan.securityHeadersMissing.size.coerceIn(0, 50),
                    "lastRepoCount" to scan.publicReposCount.coerceIn(0, 10000),
                    "lastCheckedEpochMs" to scan.scannedAtEpochMs.coerceAtLeast(0L),
                    "checkIntervalHours" to 24,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun evaluateSurveillanceChanges(
        userId: String,
        newScan: OsintScanResult
    ): Result<List<ChangeAlert>> {
        val targetId = sanitizeDocId(newScan.normalizedTarget)
        val watchPath = "users/$userId/watchedTargets/$targetId"
        return try {
            val uid = requireMatchingUser(userId)
            val watchRef = db.collection("users").document(uid).collection("watchedTargets").document(targetId)
            val snap = watchRef.get().await()
            val watched = snap.toObject(WatchedTarget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(emptyList())

            val alerts = mutableListOf<ChangeAlert>()
            val prevScore = watched.lastExposureScore.toInt()
            val scoreDelta = newScan.exposureScore - prevScore
            val subDelta = newScan.subdomains.size - watched.lastSubdomainCount.toInt()
            val headerDelta = newScan.securityHeadersMissing.size - watched.lastMissingHeadersCount.toInt()

            if (scoreDelta >= 5) {
                alerts += ChangeAlert(
                    id = UUID.randomUUID().toString(),
                    userId = uid,
                    targetDisplay = newScan.normalizedTarget,
                    title = "Hausse du score d'exposition (+$scoreDelta pts)",
                    details = "Le score de ${newScan.normalizedTarget} est passé de $prevScore à ${newScan.exposureScore}/100.",
                    severity = if (scoreDelta >= 15) RiskLevel.CRITIQUE.name else RiskLevel.ELEVE.name,
                    scoreDelta = scoreDelta.toLong(),
                    readStatus = false,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            } else if (scoreDelta <= -5) {
                alerts += ChangeAlert(
                    id = UUID.randomUUID().toString(),
                    userId = uid,
                    targetDisplay = newScan.normalizedTarget,
                    title = "Amélioration du score d'exposition ($scoreDelta pts)",
                    details = "Réduction de l'exposition détectée sur ${newScan.normalizedTarget} ($prevScore → ${newScan.exposureScore}/100).",
                    severity = RiskLevel.INFO.name,
                    scoreDelta = scoreDelta.toLong(),
                    readStatus = false,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            }

            if (subDelta > 0) {
                alerts += ChangeAlert(
                    id = UUID.randomUUID().toString(),
                    userId = uid,
                    targetDisplay = newScan.normalizedTarget,
                    title = "+$subDelta nouveau(x) sous-domaine(s) détecté(s)",
                    details = "Surface étendue sur ${newScan.normalizedTarget} (${watched.lastSubdomainCount} → ${newScan.subdomains.size} hôtes).",
                    severity = RiskLevel.MOYEN.name,
                    scoreDelta = scoreDelta.toLong(),
                    readStatus = false,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            }

            if (headerDelta > 0) {
                alerts += ChangeAlert(
                    id = UUID.randomUUID().toString(),
                    userId = uid,
                    targetDisplay = newScan.normalizedTarget,
                    title = "Régression des en-têtes HTTP (+$headerDelta manquant(s))",
                    details = "Des en-têtes de sécurité ne sont plus renvoyés par ${newScan.normalizedTarget}.",
                    severity = RiskLevel.ELEVE.name,
                    scoreDelta = scoreDelta.toLong(),
                    readStatus = false,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            }

            alerts.forEach { alert ->
                val alertId = sanitizeDocId(alert.id)
                db.collection("users").document(uid).collection("alerts").document(alertId)
                    .set(
                        mapOf(
                            "userId" to uid,
                            "targetDisplay" to alert.targetDisplay.take(300),
                            "title" to alert.title.take(200),
                            "details" to alert.details.take(1000),
                            "severity" to alert.severity,
                            "scoreDelta" to alert.scoreDelta.coerceIn(-100L, 100L),
                            "readStatus" to false,
                            "createdAtEpochMs" to alert.createdAtEpochMs,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }

            // Partial update preserving createdAt and userId
            watchRef.update(
                mapOf(
                    "lastScanId" to sanitizeDocId(newScan.scanId),
                    "lastExposureScore" to newScan.exposureScore.coerceIn(0, 100),
                    "lastSubdomainCount" to newScan.subdomains.size.coerceIn(0, 10000),
                    "lastMissingHeadersCount" to newScan.securityHeadersMissing.size.coerceIn(0, 50),
                    "lastRepoCount" to newScan.publicReposCount.coerceIn(0, 10000),
                    "lastCheckedEpochMs" to newScan.scannedAtEpochMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(alerts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, watchPath)
            Result.failure(e)
        }
    }

    suspend fun removeWatchedTarget(userId: String, targetId: String): Result<Unit> {
        val cleanId = sanitizeDocId(targetId)
        val path = "users/$userId/watchedTargets/$cleanId"
        return try {
            val uid = requireMatchingUser(userId)
            db.collection("users").document(uid).collection("watchedTargets").document(cleanId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markAlertRead(userId: String, alertId: String): Result<Unit> {
        val cleanId = sanitizeDocId(alertId)
        val path = "users/$userId/alerts/$cleanId"
        return try {
            val uid = requireMatchingUser(userId)
            db.collection("users").document(uid).collection("alerts").document(cleanId)
                .update(mapOf("readStatus" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllAlertsRead(userId: String, alertIds: List<String>): Result<Unit> {
        val path = "users/$userId/alerts"
        return try {
            val uid = requireMatchingUser(userId)
            val batch = db.batch()
            alertIds.forEach { rawId ->
                val ref = db.collection("users").document(uid).collection("alerts").document(sanitizeDocId(rawId))
                batch.update(ref, mapOf("readStatus" to true, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAlerts(userId: String, alertIds: List<String>): Result<Unit> {
        val path = "users/$userId/alerts"
        return try {
            val uid = requireMatchingUser(userId)
            val batch = db.batch()
            alertIds.forEach { rawId ->
                val ref = db.collection("users").document(uid).collection("alerts").document(sanitizeDocId(rawId))
                batch.delete(ref)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun buildScanWriteMap(uid: String, scan: OsintScanResult): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "rawInput" to scan.rawInput.take(300),
            "normalizedTarget" to scan.normalizedTarget.take(300),
            "resolvedDomain" to scan.resolvedDomain?.take(300),
            "targetType" to scan.targetType.name,
            "scannedAtEpochMs" to scan.scannedAtEpochMs.coerceAtLeast(0L),
            "exposureScore" to scan.exposureScore.coerceIn(0, 100),
            "exposureLabel" to scan.exposureLabel.take(40),
            "breakdown" to mapOf(
                "attackSurfaceScore" to scan.breakdown.attackSurfaceScore,
                "headerSecurityScore" to scan.breakdown.headerSecurityScore,
                "tlsCryptoScore" to scan.breakdown.tlsCryptoScore,
                "dnsHygieneScore" to scan.breakdown.dnsHygieneScore,
                "repoExposureScore" to scan.breakdown.repoExposureScore
            ),
            "subdomains" to scan.subdomains.take(50).map {
                mapOf(
                    "host" to it.host,
                    "source" to it.source,
                    "environmentTag" to it.environmentTag,
                    "riskLevel" to it.riskLevel.name
                )
            },
            "dnsRecords" to scan.dnsRecords.take(50).map {
                mapOf(
                    "type" to it.type,
                    "name" to it.name,
                    "value" to it.value,
                    "providerHint" to it.providerHint
                ).filterValues { v -> v != null }
            },
            "technologies" to scan.technologies.take(35).map {
                mapOf(
                    "name" to it.name,
                    "category" to it.category,
                    "evidence" to it.evidence,
                    "confidence" to it.confidence
                )
            },
            "securityHeadersPresent" to scan.securityHeadersPresent.take(12),
            "securityHeadersMissing" to scan.securityHeadersMissing.take(12),
            "tlsSummary" to scan.tlsSummary?.take(300),
            "secretIndicators" to scan.secretIndicators.take(25).map {
                mapOf(
                    "repository" to it.repository,
                    "filePath" to it.filePath,
                    "indicatorType" to it.indicatorType,
                    "riskLevel" to it.riskLevel.name,
                    "maskedSummary" to it.maskedSummary,
                    "recommendation" to it.recommendation,
                    "publicUrl" to it.publicUrl
                )
            },
            "publicReposCount" to scan.publicReposCount.coerceIn(0, 10000),
            "risks" to scan.risks.take(35).map {
                mapOf(
                    "id" to it.id,
                    "title" to it.title,
                    "category" to it.category,
                    "level" to it.level.name,
                    "description" to it.description,
                    "impact" to it.impact,
                    "remediation" to it.remediation
                )
            },
            "timeline" to scan.timeline.take(25).map {
                mapOf(
                    "timestampLabel" to it.timestampLabel,
                    "phase" to it.phase,
                    "detail" to it.detail,
                    "severity" to it.severity.name
                )
            },
            "graphNodes" to scan.graphNodes.take(35).map {
                mapOf(
                    "id" to it.id,
                    "label" to it.label,
                    "subtitle" to it.subtitle,
                    "category" to it.category.name,
                    "riskLevel" to it.riskLevel.name
                )
            },
            "graphEdges" to scan.graphEdges.take(45).map {
                mapOf(
                    "fromId" to it.fromId,
                    "toId" to it.toId,
                    "relation" to it.relation
                )
            },
            "sourceStatuses" to scan.sourceStatuses.take(12).map {
                mapOf(
                    "sourceName" to it.sourceName,
                    "ok" to it.ok,
                    "summary" to it.summary,
                    "latencyMs" to it.latencyMs
                )
            },
            "aiAnalysis" to scan.aiAnalysis?.let { ai ->
                mapOf(
                    "isPlaceholder" to ai.isPlaceholder,
                    "notice" to ai.notice,
                    "executiveSummary" to ai.executiveSummary,
                    "anomalies" to ai.anomalies,
                    "hypotheses" to ai.hypotheses,
                    "prioritizedRisks" to ai.prioritizedRisks,
                    "remediations" to ai.remediations,
                    "readableReport" to ai.readableReport
                )
            },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeScanDocument(doc: DocumentSnapshot): OsintScanResult? {
        val data = doc.data ?: return null
        fun risk(raw: String?): RiskLevel =
            enumValues<RiskLevel>().firstOrNull { it.name == raw } ?: RiskLevel.INFO

        val targetType = enumValues<TargetType>().firstOrNull {
            it.name == (data["targetType"] as? String)
        } ?: TargetType.DOMAIN

        val bMap = data["breakdown"] as? Map<String, Any?> ?: emptyMap()
        val breakdown = ExposureBreakdown(
            attackSurfaceScore = (bMap["attackSurfaceScore"] as? Number)?.toInt() ?: 0,
            headerSecurityScore = (bMap["headerSecurityScore"] as? Number)?.toInt() ?: 0,
            tlsCryptoScore = (bMap["tlsCryptoScore"] as? Number)?.toInt() ?: 0,
            dnsHygieneScore = (bMap["dnsHygieneScore"] as? Number)?.toInt() ?: 0,
            repoExposureScore = (bMap["repoExposureScore"] as? Number)?.toInt() ?: 0
        )

        val subs = (data["subdomains"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            SubdomainFinding(
                host = m["host"] as? String ?: return@mapNotNull null,
                source = m["source"] as? String ?: "",
                environmentTag = m["environmentTag"] as? String ?: "Public",
                riskLevel = risk(m["riskLevel"] as? String)
            )
        }.orEmpty()

        val dns = (data["dnsRecords"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            DnsRecordFinding(
                type = m["type"] as? String ?: return@mapNotNull null,
                name = m["name"] as? String ?: "",
                value = m["value"] as? String ?: "",
                providerHint = m["providerHint"] as? String
            )
        }.orEmpty()

        val techs = (data["technologies"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            TechFinding(
                name = m["name"] as? String ?: return@mapNotNull null,
                category = m["category"] as? String ?: "",
                evidence = m["evidence"] as? String ?: "",
                confidence = m["confidence"] as? String ?: "Élevée"
            )
        }.orEmpty()

        val secrets = (data["secretIndicators"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            SecretIndicatorFinding(
                repository = m["repository"] as? String ?: return@mapNotNull null,
                filePath = m["filePath"] as? String ?: "",
                indicatorType = m["indicatorType"] as? String ?: "",
                riskLevel = risk(m["riskLevel"] as? String),
                maskedSummary = m["maskedSummary"] as? String ?: "",
                recommendation = m["recommendation"] as? String ?: "",
                publicUrl = m["publicUrl"] as? String ?: ""
            )
        }.orEmpty()

        val risks = (data["risks"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            RiskFinding(
                id = m["id"] as? String ?: "",
                title = m["title"] as? String ?: return@mapNotNull null,
                category = m["category"] as? String ?: "",
                level = risk(m["level"] as? String),
                description = m["description"] as? String ?: "",
                impact = m["impact"] as? String ?: "",
                remediation = m["remediation"] as? String ?: ""
            )
        }.orEmpty()

        val timeline = (data["timeline"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            TimelineEvent(
                timestampLabel = m["timestampLabel"] as? String ?: "",
                phase = m["phase"] as? String ?: "",
                detail = m["detail"] as? String ?: "",
                severity = risk(m["severity"] as? String)
            )
        }.orEmpty()

        val nodes = (data["graphNodes"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val cat = enumValues<NodeCategory>().firstOrNull {
                it.name == (m["category"] as? String)
            } ?: NodeCategory.SUBDOMAIN
            GraphNode(
                id = m["id"] as? String ?: return@mapNotNull null,
                label = m["label"] as? String ?: "",
                subtitle = m["subtitle"] as? String ?: "",
                category = cat,
                riskLevel = risk(m["riskLevel"] as? String)
            )
        }.orEmpty()

        val edges = (data["graphEdges"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            GraphEdge(
                fromId = m["fromId"] as? String ?: return@mapNotNull null,
                toId = m["toId"] as? String ?: return@mapNotNull null,
                relation = m["relation"] as? String ?: ""
            )
        }.orEmpty()

        val statuses = (data["sourceStatuses"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            SourceStatus(
                sourceName = m["sourceName"] as? String ?: return@mapNotNull null,
                ok = m["ok"] as? Boolean ?: false,
                summary = m["summary"] as? String ?: "",
                latencyMs = (m["latencyMs"] as? Number)?.toLong() ?: 0L
            )
        }.orEmpty()

        val aiMap = data["aiAnalysis"] as? Map<String, Any?>
        val aiResult = aiMap?.let { m ->
            AiAnalysisResult(
                isPlaceholder = m["isPlaceholder"] as? Boolean ?: false,
                notice = m["notice"] as? String ?: "",
                executiveSummary = m["executiveSummary"] as? String ?: "",
                anomalies = (m["anomalies"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                hypotheses = (m["hypotheses"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                prioritizedRisks = (m["prioritizedRisks"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                remediations = (m["remediations"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                readableReport = m["readableReport"] as? String ?: ""
            )
        }

        return OsintScanResult(
            scanId = doc.id,
            rawInput = data["rawInput"] as? String ?: "",
            normalizedTarget = data["normalizedTarget"] as? String ?: "",
            resolvedDomain = data["resolvedDomain"] as? String,
            targetType = targetType,
            scannedAtEpochMs = (data["scannedAtEpochMs"] as? Number)?.toLong() ?: 0L,
            exposureScore = (data["exposureScore"] as? Number)?.toInt() ?: 0,
            exposureLabel = data["exposureLabel"] as? String ?: "FAIBLE",
            breakdown = breakdown,
            subdomains = subs,
            dnsRecords = dns,
            technologies = techs,
            securityHeadersPresent = (data["securityHeadersPresent"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            securityHeadersMissing = (data["securityHeadersMissing"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            tlsSummary = data["tlsSummary"] as? String,
            secretIndicators = secrets,
            publicReposCount = (data["publicReposCount"] as? Number)?.toInt() ?: 0,
            risks = risks,
            timeline = timeline,
            graphNodes = nodes,
            graphEdges = edges,
            sourceStatuses = statuses,
            aiAnalysis = aiResult
        )
    }
}
