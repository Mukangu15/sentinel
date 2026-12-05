package com.example.data.ai

import android.util.Log
import com.example.data.model.AiAnalysisResult
import com.example.data.model.CopilotMessage
import com.example.data.model.OsintScanResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SentinelAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FirebaseAiAnalystRepository : AiAnalystRepository {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "executiveSummary" to Schema.string(
                description = "Résumé exécutif clair en français (2-4 phrases) de la posture d'exposition OSINT."
            ),
            "anomalies" to Schema.array(
                items = Schema.string(),
                description = "Anomalies concrètes détectées dans les données OSINT fournies."
            ),
            "hypotheses" to Schema.array(
                items = Schema.string(),
                description = "Hypothèses défensives réalistes basées sur les signaux passifs."
            ),
            "prioritizedRisks" to Schema.array(
                items = Schema.string(),
                description = "Risques priorisés P1, P2, P3 avec justification."
            ),
            "remediations" to Schema.array(
                items = Schema.string(),
                description = "Correctifs techniques concrets et actionnables."
            ),
            "readableReport" to Schema.string(
                description = "Rapport de sécurité complet structuré et lisible en français."
            )
        )
    )

    private val defensiveSystemInstruction = content {
        text(
            """
            Tu es Sentinel IA, un analyste senior en cyber-renseignement défensif et OSINT légal.
            Règles strictes :
            - Tu analyses uniquement des données publiques passives déjà collectées.
            - Ne fournis jamais de payloads d'exploitation, de contournement d'authentification ou de méthodes offensives illégales.
            - Réponds toujours en français professionnel, précis, concis et orienté remédiation défensive.
            """.trimIndent()
        )
    }

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStructuredModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW),
            systemInstruction = defensiveSystemInstruction
        )
    }

    private val fallbackStructuredModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL),
            systemInstruction = defensiveSystemInstruction
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = defensiveSystemInstruction
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = defensiveSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override fun analyzeScanStream(scan: OsintScanResult): Flow<AiStreamState> = flow {
        emit(AiStreamState.Loading)
        val prompt = buildScanContextPrompt(scan)
        try {
            val jsonString = runWithFallback(
                primary = primaryStructuredModel,
                fallback = fallbackStructuredModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                emit(AiStreamState.Error("Gemini a renvoyé une réponse vide."))
                return@flow
            }

            val parsed = parseStructuredAnalysis(jsonString)
            emit(AiStreamState.Success(parsed))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini structured analysis timed out after fallback", e)
            emit(AiStreamState.Error("Délai dépassé lors de l'analyse Gemini. Réessayez."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini structured analysis failed", e)
            emit(AiStreamState.Error(e.localizedMessage ?: "Échec de l'analyse Gemini."))
        }
    }

    override fun askCopilotStream(
        scan: OsintScanResult,
        history: List<CopilotMessage>,
        question: String
    ): Flow<String> = flow {
        val seedContext = buildScanContextPrompt(scan)
        val chatHistory = buildList {
            add(content("user") { text("Voici le contexte OSINT du scan actif :\n$seedContext") })
            add(content("model") { text("Contexte OSINT enregistré. Posez-moi vos questions d'analyse défensive ou de remédiation.") })
            history.takeLast(8).forEach { msg ->
                add(content(if (msg.isUser) "user" else "model") { text(msg.text) })
            }
        }

        val accumulated = StringBuilder()
        runWithFallback(
            primary = primaryChatModel,
            fallback = fallbackChatModel
        ) { model ->
            accumulated.clear()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
    }

    private fun parseStructuredAnalysis(rawJson: String): AiAnalysisResult {
        val json = JSONObject(rawJson)
        fun readList(key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).takeIf { it.isNotBlank() }
            }
        }

        return AiAnalysisResult(
            isPlaceholder = false,
            notice = "Propulsé par Gemini (Firebase AI Logic)",
            executiveSummary = json.optString("executiveSummary", ""),
            anomalies = readList("anomalies"),
            hypotheses = readList("hypotheses"),
            prioritizedRisks = readList("prioritizedRisks"),
            remediations = readList("remediations"),
            readableReport = json.optString("readableReport", "")
        )
    }

    private fun buildScanContextPrompt(scan: OsintScanResult): String {
        val subs = scan.subdomains.take(18).joinToString(", ") { "${it.host} (${it.environmentTag}/${it.riskLevel.label})" }
        val dns = scan.dnsRecords.take(15).joinToString("; ") { "[${it.type}] ${it.value.take(60)}" }
        val tech = scan.technologies.take(15).joinToString(", ") { "${it.name} [${it.category}]" }
        val missingHeaders = scan.securityHeadersMissing.joinToString(", ")
        val secrets = scan.secretIndicators.take(8).joinToString("; ") { "${it.repository}:${it.filePath} (${it.riskLevel.label})" }
        val risks = scan.risks.take(12).joinToString("\n") { "- [${it.level.label}] ${it.title}: ${it.description}" }

        return """
            Analyse ce rapport OSINT passif légal et produis l'évaluation structurée :
            Cible : ${scan.normalizedTarget} (Type : ${scan.targetType.label}, Domaine résolu : ${scan.resolvedDomain ?: "aucun"})
            Score d'exposition : ${scan.exposureScore}/100 (${scan.exposureLabel})
            TLS : ${scan.tlsSummary ?: "Inconnu"}
            Sous-domaines (${scan.subdomains.size}) : ${subs.ifBlank { "Aucun" }}
            DNS (${scan.dnsRecords.size}) : ${dns.ifBlank { "Aucun" }}
            Technologies (${scan.technologies.size}) : ${tech.ifBlank { "Aucune" }}
            En-têtes HTTP présents : ${scan.securityHeadersPresent.joinToString(", ").ifBlank { "Aucun" }}
            En-têtes HTTP absents : ${missingHeaders.ifBlank { "Aucun" }}
            Indicateurs dépôts publics (${scan.secretIndicators.size}) : ${secrets.ifBlank { "Aucun" }}
            Risques pré-corrélés :
            ${risks.ifBlank { "Aucun risque majeur identifié." }}
        """.trimIndent()
    }
}
