package com.example.data.model

import com.squareup.moshi.JsonClass

enum class TargetType(val label: String, val hint: String) {
    DOMAIN("Domaine", "ex: cloudflare.com"),
    COMPANY("Entreprise", "ex: Mistral AI"),
    HANDLE("Pseudo public", "ex: torvalds"),
    URL("URL publique", "ex: https://example.com")
}

enum class RiskLevel(val label: String, val weight: Int) {
    CRITIQUE("CRITIQUE", 4),
    ELEVE("ÉLEVÉ", 3),
    MOYEN("MOYEN", 2),
    FAIBLE("FAIBLE", 1),
    INFO("INFO", 0)
}

enum class DashboardTab(val label: String) {
    MAP("Surface"),
    SUBDOMAINS("Sous-domaines"),
    TECH("Tech & TLS"),
    SECRETS("Expositions"),
    AI_RISKS("Risques & IA"),
    REPORT("Rapport PDF")
}

@JsonClass(generateAdapter = true)
data class SubdomainFinding(
    val host: String,
    val source: String,
    val environmentTag: String,
    val riskLevel: RiskLevel,
    val resolvedIp: String? = null
)

@JsonClass(generateAdapter = true)
data class DnsRecordFinding(
    val type: String,
    val name: String,
    val value: String,
    val providerHint: String? = null
)

@JsonClass(generateAdapter = true)
data class TechFinding(
    val name: String,
    val category: String,
    val evidence: String,
    val confidence: String = "Élevée"
)

@JsonClass(generateAdapter = true)
data class SecretIndicatorFinding(
    val repository: String,
    val filePath: String,
    val indicatorType: String,
    val riskLevel: RiskLevel,
    val maskedSummary: String,
    val recommendation: String,
    val publicUrl: String
)

@JsonClass(generateAdapter = true)
data class RiskFinding(
    val id: String,
    val title: String,
    val category: String,
    val level: RiskLevel,
    val description: String,
    val impact: String,
    val remediation: String
)

@JsonClass(generateAdapter = true)
data class TimelineEvent(
    val timestampLabel: String,
    val phase: String,
    val detail: String,
    val severity: RiskLevel
)

enum class NodeCategory {
    ROOT_TARGET,
    SUBDOMAIN,
    DNS_INFRA,
    TECHNOLOGY,
    PUBLIC_REPO,
    RISK_EXPOSURE
}

@JsonClass(generateAdapter = true)
data class GraphNode(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: NodeCategory,
    val riskLevel: RiskLevel
)

@JsonClass(generateAdapter = true)
data class GraphEdge(
    val fromId: String,
    val toId: String,
    val relation: String
)

@JsonClass(generateAdapter = true)
data class SourceStatus(
    val sourceName: String,
    val ok: Boolean,
    val summary: String,
    val latencyMs: Long
)

@JsonClass(generateAdapter = true)
data class ExposureBreakdown(
    val attackSurfaceScore: Int,
    val headerSecurityScore: Int,
    val tlsCryptoScore: Int,
    val dnsHygieneScore: Int,
    val repoExposureScore: Int
)

@JsonClass(generateAdapter = true)
data class AiAnalysisResult(
    val isPlaceholder: Boolean = true,
    val notice: String = "",
    val executiveSummary: String = "",
    val anomalies: List<String> = emptyList(),
    val hypotheses: List<String> = emptyList(),
    val prioritizedRisks: List<String> = emptyList(),
    val remediations: List<String> = emptyList(),
    val readableReport: String = ""
)

@JsonClass(generateAdapter = true)
data class OsintScanResult(
    val scanId: String,
    val rawInput: String,
    val normalizedTarget: String,
    val resolvedDomain: String?,
    val targetType: TargetType,
    val scannedAtEpochMs: Long,
    val exposureScore: Int,
    val exposureLabel: String,
    val breakdown: ExposureBreakdown,
    val subdomains: List<SubdomainFinding>,
    val dnsRecords: List<DnsRecordFinding>,
    val technologies: List<TechFinding>,
    val securityHeadersPresent: List<String>,
    val securityHeadersMissing: List<String>,
    val tlsSummary: String?,
    val secretIndicators: List<SecretIndicatorFinding>,
    val publicReposCount: Int,
    val risks: List<RiskFinding>,
    val timeline: List<TimelineEvent>,
    val graphNodes: List<GraphNode>,
    val graphEdges: List<GraphEdge>,
    val sourceStatuses: List<SourceStatus>,
    val aiAnalysis: AiAnalysisResult? = null
)

data class ScanProgressStep(
    val stepTitle: String,
    val progress: Float
)
