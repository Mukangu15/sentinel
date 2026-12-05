package com.example.data.remote

import com.example.data.model.DnsRecordFinding
import com.example.data.model.ExposureBreakdown
import com.example.data.model.GraphEdge
import com.example.data.model.GraphNode
import com.example.data.model.NodeCategory
import com.example.data.model.OsintScanResult
import com.example.data.model.RiskFinding
import com.example.data.model.RiskLevel
import com.example.data.model.ScanProgressStep
import com.example.data.model.SecretIndicatorFinding
import com.example.data.model.SourceStatus
import com.example.data.model.SubdomainFinding
import com.example.data.model.TargetType
import com.example.data.model.TechFinding
import com.example.data.model.TimelineEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class OsintScannerEngine {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent = "Sentinel-Legal-OSINT/1.0 (+passive-public-recon)"

    suspend fun scanTarget(
        rawInput: String,
        targetType: TargetType,
        onProgress: (ScanProgressStep) -> Unit = {}
    ): OsintScanResult = withContext(Dispatchers.IO) {
        val cleaned = rawInput.trim()
        require(cleaned.isNotBlank()) { "Veuillez saisir une cible valide." }

        val normalized = normalizeInput(cleaned, targetType)
        validatePublicScope(normalized)

        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)
        val timeline = mutableListOf<TimelineEvent>()
        timeline += TimelineEvent(
            timestampLabel = timeFmt.format(Date()),
            phase = "Initialisation",
            detail = "Cible normalisée : $normalized (${targetType.label}) — Mode 100% passif.",
            severity = RiskLevel.INFO
        )

        onProgress(ScanProgressStep("Résolution de la cible & découverte publique…", 0.15f))

        val statuses = mutableListOf<SourceStatus>()
        var resolvedDomain: String? = when (targetType) {
            TargetType.DOMAIN, TargetType.URL -> normalized
            TargetType.COMPANY, TargetType.HANDLE -> null
        }

        // Phase 1: If company or handle, query GitHub public org/user profile to also discover official public domain if listed
        val githubDiscovery = queryGitHubPublicDiscovery(normalized, targetType)
        statuses += githubDiscovery.status
        if (resolvedDomain == null && !githubDiscovery.discoveredDomain.isNullOrBlank()) {
            val candidate = normalizeDomainString(githubDiscovery.discoveredDomain)
            if (isValidDomain(candidate) && !isRestrictedHost(candidate)) {
                resolvedDomain = candidate
                timeline += TimelineEvent(
                    timestampLabel = timeFmt.format(Date()),
                    phase = "Découverte",
                    detail = "Domaine public officiel associé détecté : $candidate",
                    severity = RiskLevel.INFO
                )
            }
        }

        // For HANDLE targets, also check public developer platform presence passively
        val handlePresenceTech = if (targetType == TargetType.HANDLE) {
            onProgress(ScanProgressStep("Vérification de présence publique du pseudo…", 0.30f))
            checkHandlePublicPlatforms(normalized, statuses)
        } else {
            emptyList()
        }

        onProgress(ScanProgressStep("Collecte DNS, Certificats (crt.sh) & Empreinte HTTP…", 0.50f))

        // Phase 2: Run passive domain collectors in parallel if a public domain is available
        var subdomains = emptyList<SubdomainFinding>()
        var dnsRecords = emptyList<DnsRecordFinding>()
        var httpResult = HttpPassiveResult()

        if (resolvedDomain != null) {
            coroutineScope {
                val crtDeferred = async { fetchCrtShSubdomains(resolvedDomain) }
                val dnsDeferred = async { fetchGoogleDnsRecords(resolvedDomain) }
                val httpDeferred = async { inspectPassiveHttpAndTls(resolvedDomain) }

                val crtRes = crtDeferred.await()
                val dnsRes = dnsDeferred.await()
                httpResult = httpDeferred.await()

                subdomains = crtRes.first
                statuses += crtRes.second

                dnsRecords = dnsRes.first
                statuses += dnsRes.second
                statuses += httpResult.status
            }
        }

        onProgress(ScanProgressStep("Audit des expositions dans les dépôts publics…", 0.78f))

        // Merge technologies
        val allTech = (httpResult.technologies + handlePresenceTech)
            .distinctBy { "${it.category}:${it.name}" }

        // Build risks & compute transparent exposure score
        onProgress(ScanProgressStep("Corrélation des risques & score d'exposition…", 0.92f))

        val risks = buildRiskFindings(
            target = normalized,
            domain = resolvedDomain,
            subdomains = subdomains,
            dnsRecords = dnsRecords,
            httpResult = httpResult,
            secretIndicators = githubDiscovery.indicators
        )

        val breakdown = computeBreakdown(
            subdomains = subdomains,
            dnsRecords = dnsRecords,
            httpResult = httpResult,
            secretIndicators = githubDiscovery.indicators,
            targetType = targetType
        )

        val exposureScore = computeWeightedScore(breakdown, targetType, resolvedDomain != null)
        val exposureLabel = when {
            exposureScore >= 75 -> "CRITIQUE"
            exposureScore >= 50 -> "ÉLEVÉ"
            exposureScore >= 25 -> "MODÉRÉ"
            else -> "FAIBLE"
        }

        if (subdomains.isNotEmpty()) {
            timeline += TimelineEvent(
                timestampLabel = timeFmt.format(Date()),
                phase = "CT Logs (crt.sh)",
                detail = "${subdomains.size} sous-domaine(s) public(s) recensé(s).",
                severity = if (subdomains.any { it.riskLevel == RiskLevel.ELEVE }) RiskLevel.MOYEN else RiskLevel.INFO
            )
        }
        if (httpResult.missingHeaders.isNotEmpty()) {
            timeline += TimelineEvent(
                timestampLabel = timeFmt.format(Date()),
                phase = "En-têtes HTTP",
                detail = "${httpResult.missingHeaders.size} en-tête(s) de sécurité absent(s).",
                severity = if (httpResult.missingHeaders.size >= 4) RiskLevel.ELEVE else RiskLevel.MOYEN
            )
        }
        if (githubDiscovery.indicators.isNotEmpty()) {
            timeline += TimelineEvent(
                timestampLabel = timeFmt.format(Date()),
                phase = "Dépôts Publics",
                detail = "${githubDiscovery.indicators.size} indicateur(s) d'exposition détecté(s).",
                severity = RiskLevel.ELEVE
            )
        }
        timeline += TimelineEvent(
            timestampLabel = timeFmt.format(Date()),
            phase = "Synthèse",
            detail = "Score d'exposition calculé : $exposureScore/100 ($exposureLabel).",
            severity = if (exposureScore >= 50) RiskLevel.ELEVE else RiskLevel.INFO
        )

        val (nodes, edges) = buildAttackSurfaceGraph(
            target = normalized,
            domain = resolvedDomain,
            exposureLabel = exposureLabel,
            subdomains = subdomains,
            dnsRecords = dnsRecords,
            technologies = allTech,
            secretIndicators = githubDiscovery.indicators,
            risks = risks
        )

        OsintScanResult(
            scanId = UUID.randomUUID().toString(),
            rawInput = cleaned,
            normalizedTarget = normalized,
            resolvedDomain = resolvedDomain,
            targetType = targetType,
            scannedAtEpochMs = System.currentTimeMillis(),
            exposureScore = exposureScore,
            exposureLabel = exposureLabel,
            breakdown = breakdown,
            subdomains = subdomains,
            dnsRecords = dnsRecords,
            technologies = allTech,
            securityHeadersPresent = httpResult.presentHeaders,
            securityHeadersMissing = httpResult.missingHeaders,
            tlsSummary = httpResult.tlsSummary,
            secretIndicators = githubDiscovery.indicators,
            publicReposCount = githubDiscovery.reposCount,
            risks = risks.sortedByDescending { it.level.weight },
            timeline = timeline,
            graphNodes = nodes,
            graphEdges = edges,
            sourceStatuses = statuses
        )
    }

    private fun normalizeInput(input: String, type: TargetType): String {
        return when (type) {
            TargetType.URL, TargetType.DOMAIN -> normalizeDomainString(input)
            TargetType.HANDLE -> input.trim().removePrefix("@").lowercase(Locale.ROOT)
            TargetType.COMPANY -> input.trim()
        }
    }

    private fun normalizeDomainString(raw: String): String {
        val candidate = raw.trim().lowercase(Locale.ROOT)
        val withScheme = if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
            candidate
        } else {
            "https://$candidate"
        }
        val host = runCatching { URI(withScheme).host }.getOrNull()
        return (host ?: candidate.substringBefore("/").substringBefore(":"))
            .removePrefix("www.")
            .trimEnd('.')
    }

    private fun validatePublicScope(target: String) {
        if (isRestrictedHost(target)) {
            throw IllegalArgumentException(
                "Périmètre refusé : Sentinel analyse uniquement des cibles publiques légales (adresses locales/privées interdites)."
            )
        }
    }

    private fun isRestrictedHost(host: String): Boolean {
        val lower = host.lowercase(Locale.ROOT)
        return lower == "localhost" ||
            lower.endsWith(".local") ||
            lower.endsWith(".internal") ||
            lower.startsWith("127.") ||
            lower.startsWith("10.") ||
            lower.startsWith("192.168.") ||
            lower.startsWith("169.254.") ||
            Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\.").containsMatchIn(lower)
    }

    private fun isValidDomain(domain: String): Boolean {
        return domain.contains(".") && !domain.contains(" ") && domain.length in 4..253
    }

    private suspend fun fetchCrtShSubdomains(domain: String): Pair<List<SubdomainFinding>, SourceStatus> {
        val start = System.currentTimeMillis()
        val encoded = URLEncoder.encode("%.$domain", "UTF-8")
        val url = "https://crt.sh/?q=$encoded&output=json"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                if (!resp.isSuccessful) {
                    return emptyList<SubdomainFinding>() to SourceStatus(
                        sourceName = "crt.sh (CT Logs)",
                        ok = false,
                        summary = "HTTP ${resp.code} — source temporairement indisponible",
                        latencyMs = latency
                    )
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank() || !body.trimStart().startsWith("[")) {
                    return emptyList<SubdomainFinding>() to SourceStatus(
                        sourceName = "crt.sh (CT Logs)",
                        ok = true,
                        summary = "Aucun certificat public trouvé",
                        latencyMs = latency
                    )
                }
                val arr = JSONArray(body)
                val seen = LinkedHashSet<String>()
                for (i in 0 until minOf(arr.length(), 400)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val names = obj.optString("name_value", "")
                    names.split('\n').forEach { rawName ->
                        val clean = rawName.trim().lowercase(Locale.ROOT).removePrefix("*.")
                        if (clean == domain || clean.endsWith(".$domain")) {
                            if (!clean.contains(" ") && clean.length <= 253) {
                                seen.add(clean)
                            }
                        }
                    }
                    if (seen.size >= 45) break
                }
                val findings = seen.map { host ->
                    val prefix = host.removeSuffix(".$domain")
                    val (envTag, risk) = classifySubdomain(prefix, host == domain)
                    SubdomainFinding(
                        host = host,
                        source = "crt.sh CT",
                        environmentTag = envTag,
                        riskLevel = risk
                    )
                }.sortedByDescending { it.riskLevel.weight }

                findings to SourceStatus(
                    sourceName = "crt.sh (CT Logs)",
                    ok = true,
                    summary = "${findings.size} hôte(s) public(s) indexé(s)",
                    latencyMs = latency
                )
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            emptyList<SubdomainFinding>() to SourceStatus(
                sourceName = "crt.sh (CT Logs)",
                ok = false,
                summary = "Délai ou réseau : ${e.message?.take(60) ?: "erreur"}",
                latencyMs = latency
            )
        }
    }

    private fun classifySubdomain(prefix: String, isApex: Boolean): Pair<String, RiskLevel> {
        if (isApex) return "Apex" to RiskLevel.INFO
        val p = prefix.lowercase(Locale.ROOT)
        return when {
            listOf("admin", "internal", "intranet", "vpn", "bastion", "jenkins", "gitlab", "kibana").any { it in p } ->
                "Sensible" to RiskLevel.ELEVE
            listOf("dev", "staging", "stage", "test", "uat", "sandbox", "beta", "preprod").any { it in p } ->
                "Pré-prod" to RiskLevel.MOYEN
            listOf("api", "auth", "sso", "oauth", "graphql", "gateway").any { it in p } ->
                "API / Auth" to RiskLevel.FAIBLE
            listOf("mail", "smtp", "imap", "mx", "autodiscover").any { it in p } ->
                "Messagerie" to RiskLevel.INFO
            else -> "Public" to RiskLevel.INFO
        }
    }

    private suspend fun fetchGoogleDnsRecords(domain: String): Pair<List<DnsRecordFinding>, SourceStatus> {
        val start = System.currentTimeMillis()
        val types = listOf("A", "AAAA", "MX", "TXT", "NS", "CAA")
        val collected = mutableListOf<DnsRecordFinding>()
        var anyOk = false

        for (type in types) {
            val res = querySingleDns(domain, type)
            if (res != null) {
                anyOk = true
                collected += res
            }
        }
        val dmarc = querySingleDns("_dmarc.$domain", "TXT")
        if (dmarc != null) {
            anyOk = true
            collected += dmarc
        }

        val latency = System.currentTimeMillis() - start
        val status = SourceStatus(
            sourceName = "Google DoH (DNS)",
            ok = anyOk,
            summary = if (anyOk) "${collected.size} enregistrement(s) DNS public(s)" else "Résolution DNS indisponible",
            latencyMs = latency
        )
        return collected to status
    }

    private fun querySingleDns(name: String, type: String): List<DnsRecordFinding>? {
        val url = "https://dns.google/resolve?name=${URLEncoder.encode(name, "UTF-8")}&type=$type"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/dns-json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                (0 until answers.length()).mapNotNull { idx ->
                    val item = answers.optJSONObject(idx) ?: return@mapNotNull null
                    val data = item.optString("data", "").trim('"')
                    if (data.isBlank()) return@mapNotNull null
                    DnsRecordFinding(
                        type = type,
                        name = name,
                        value = data,
                        providerHint = detectDnsProviderHint(data)
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun detectDnsProviderHint(value: String): String? {
        val v = value.lowercase(Locale.ROOT)
        return when {
            "cloudflare" in v -> "Cloudflare"
            "google" in v || "aspmx.l.google" in v -> "Google Cloud / Workspace"
            "outlook" in v || "protection.outlook" in v -> "Microsoft 365"
            "awsdns" in v || "amazonaws" in v -> "AWS"
            "ovh" in v -> "OVHcloud"
            "v=spf1" in v -> "Politique SPF"
            "v=dmarc1" in v -> "Politique DMARC"
            "protonmail" in v -> "Proton Mail"
            "fastly" in v -> "Fastly"
            else -> null
        }
    }

    private data class HttpPassiveResult(
        val technologies: List<TechFinding> = emptyList(),
        val presentHeaders: List<String> = emptyList(),
        val missingHeaders: List<String> = emptyList(),
        val tlsSummary: String? = null,
        val tlsIssues: List<String> = emptyList(),
        val hasSecurityTxt: Boolean = false,
        val hasRobotsTxt: Boolean = false,
        val status: SourceStatus = SourceStatus("HTTP / TLS Passif", false, "Non exécuté", 0)
    )

    private fun inspectPassiveHttpAndTls(domain: String): HttpPassiveResult {
        val start = System.currentTimeMillis()
        val techs = mutableListOf<TechFinding>()
        val present = mutableListOf<String>()
        val missing = mutableListOf<String>()
        val tlsIssues = mutableListOf<String>()
        var tlsSummary: String? = null

        return try {
            val req = Request.Builder()
                .url("https://$domain")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - start

                // TLS Inspection from OkHttp Handshake
                val handshake = resp.handshake
                if (handshake != null) {
                    val tlsVer = handshake.tlsVersion.javaName
                    val cipher = handshake.cipherSuite.javaName
                    val cert = handshake.peerCertificates.firstOrNull() as? X509Certificate
                    val expiryDays = cert?.let {
                        ((it.notAfter.time - System.currentTimeMillis()) / (1000L * 60 * 60 * 24)).toInt()
                    }
                    val issuer = cert?.issuerX500Principal?.name
                        ?.split(",")
                        ?.firstOrNull { it.trim().startsWith("O=") }
                        ?.substringAfter("O=")
                        ?.trim()
                        ?: "Autorité publique"

                    tlsSummary = "$tlsVer • $issuer" + (expiryDays?.let { " • Expire dans ${it}j" } ?: "")
                    if (tlsVer == "TLSv1" || tlsVer == "TLSv1.1") {
                        tlsIssues += "Version TLS obsolète détectée ($tlsVer)"
                    }
                    if (expiryDays != null && expiryDays < 21) {
                        tlsIssues += "Certificat TLS proche de l'expiration (${expiryDays}j)"
                    }
                    techs += TechFinding(
                        name = "$tlsVer ($issuer)",
                        category = "TLS / Crypto",
                        evidence = "Cipher: $cipher",
                        confidence = "Certifiée"
                    )
                }

                // Security Headers Audit
                val requiredHeaders = listOf(
                    "Strict-Transport-Security",
                    "Content-Security-Policy",
                    "X-Frame-Options",
                    "X-Content-Type-Options",
                    "Referrer-Policy",
                    "Permissions-Policy"
                )
                requiredHeaders.forEach { header ->
                    if (resp.header(header) != null) present += header else missing += header
                }

                // Passive Technology Fingerprinting from Headers
                resp.header("Server")?.let { srv ->
                    techs += TechFinding(srv, "Serveur Web / Proxy", "Header Server: $srv")
                }
                resp.header("X-Powered-By")?.let { pow ->
                    techs += TechFinding(pow, "Runtime / Backend", "Header X-Powered-By: $pow")
                }
                if (resp.header("CF-Ray") != null) {
                    techs += TechFinding("Cloudflare CDN/WAF", "CDN / WAF", "Header CF-Ray présent")
                }
                if (resp.header("X-Vercel-Id") != null) {
                    techs += TechFinding("Vercel Edge", "Hébergement Cloud", "Header X-Vercel-Id présent")
                }
                if (resp.header("X-Amz-Cf-Id") != null) {
                    techs += TechFinding("AWS CloudFront", "CDN / WAF", "Header X-Amz-Cf-Id présent")
                }

                // Passive HTML Fingerprinting (capped to 120KB)
                val bodySnippet = resp.body?.source()?.let { src ->
                    src.request(120_000L)
                    src.buffer.clone().readUtf8()
                }.orEmpty()
                detectHtmlTechnologies(bodySnippet, techs)

                val hasSecTxt = checkUrlExists("https://$domain/.well-known/security.txt")
                val hasRobots = checkUrlExists("https://$domain/robots.txt")
                if (hasSecTxt) {
                    techs += TechFinding("security.txt (RFC 9116)", "Gouvernance Sécu", "/.well-known/security.txt actif")
                }

                HttpPassiveResult(
                    technologies = techs.distinctBy { "${it.category}:${it.name}" },
                    presentHeaders = present,
                    missingHeaders = missing,
                    tlsSummary = tlsSummary,
                    tlsIssues = tlsIssues,
                    hasSecurityTxt = hasSecTxt,
                    hasRobotsTxt = hasRobots,
                    status = SourceStatus(
                        sourceName = "HTTP / TLS Passif",
                        ok = true,
                        summary = "HTTP ${resp.code} • ${present.size}/${requiredHeaders.size} en-têtes sécu",
                        latencyMs = latency
                    )
                )
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            HttpPassiveResult(
                tlsIssues = listOf("Connexion HTTPS impossible ou expirée (${e.message?.take(45) ?: "erreur"})"),
                status = SourceStatus(
                    sourceName = "HTTP / TLS Passif",
                    ok = false,
                    summary = "Échec HTTPS : ${e.message?.take(60) ?: "inaccessible"}",
                    latencyMs = latency
                )
            )
        }
    }

    private fun checkUrlExists(url: String): Boolean {
        return try {
            val req = Request.Builder().url(url).head().header("User-Agent", userAgent).build()
            client.newCall(req).execute().use { it.code in 200..299 }
        } catch (_: Exception) {
            false
        }
    }

    private fun detectHtmlTechnologies(html: String, out: MutableList<TechFinding>) {
        val lower = html.lowercase(Locale.ROOT)
        val rules = listOf(
            Triple("wp-content", "WordPress", "CMS"),
            Triple("cdn.shopify.com", "Shopify", "E-Commerce"),
            Triple("_next/static", "Next.js", "Framework Frontend"),
            Triple("__nuxt", "Nuxt.js", "Framework Frontend"),
            Triple("ng-version", "Angular", "Framework Frontend"),
            Triple("data-reactroot", "React", "Framework Frontend"),
            Triple("tailwindcss", "Tailwind CSS", "UI / CSS"),
            Triple("bootstrap", "Bootstrap", "UI / CSS"),
            Triple("googletagmanager.com", "Google Tag Manager", "Télémétrie / Analytics")
        )
        rules.forEach { (needle, techName, category) ->
            if (needle in lower) {
                out += TechFinding(techName, category, "Signature HTML passive ($needle)")
            }
        }
        val metaGen = Regex("<meta[^>]*name=[\"']generator[\"'][^>]*content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
        if (!metaGen.isNullOrBlank()) {
            out += TechFinding(metaGen.take(40), "Générateur Web", "Balise <meta name=\"generator\">")
        }
    }

    private data class GitHubDiscoveryResult(
        val discoveredDomain: String? = null,
        val reposCount: Int = 0,
        val indicators: List<SecretIndicatorFinding> = emptyList(),
        val status: SourceStatus = SourceStatus("GitHub Public API", false, "Non exécuté", 0)
    )

    private fun queryGitHubPublicDiscovery(target: String, type: TargetType): GitHubDiscoveryResult {
        val start = System.currentTimeMillis()
        return try {
            var discoveredDomain: String? = null
            val repoNames = mutableListOf<String>()

            if (type == TargetType.HANDLE) {
                val userReq = Request.Builder()
                    .url("https://api.github.com/users/${URLEncoder.encode(target, "UTF-8")}")
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/vnd.github+json")
                    .build()
                client.newCall(userReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        discoveredDomain = json.optString("blog").takeIf { it.isNotBlank() }
                    }
                }
                val reposReq = Request.Builder()
                    .url("https://api.github.com/users/${URLEncoder.encode(target, "UTF-8")}/repos?per_page=5&sort=updated")
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/vnd.github+json")
                    .build()
                client.newCall(reposReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.optString("full_name")?.takeIf { it.isNotBlank() }?.let {
                                repoNames += it
                            }
                        }
                    }
                }
            } else {
                val query = URLEncoder.encode(target.substringBefore("."), "UTF-8")
                val searchReq = Request.Builder()
                    .url("https://api.github.com/search/repositories?q=$query&per_page=4&sort=stars")
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/vnd.github+json")
                    .build()
                client.newCall(searchReq).execute().use { resp ->
                    if (resp.code == 403 || resp.code == 429) {
                        return GitHubDiscoveryResult(
                            status = SourceStatus(
                                "GitHub Public API",
                                false,
                                "Limite de requêtes publique atteinte (CGU respectée)",
                                System.currentTimeMillis() - start
                            )
                        )
                    }
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val items = json.optJSONArray("items") ?: JSONArray()
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val fullName = item.optString("full_name")
                            if (fullName.isNotBlank()) repoNames += fullName
                            if (discoveredDomain == null) {
                                val homepage = item.optString("homepage")
                                if (homepage.isNotBlank() && "github.com" !in homepage) {
                                    discoveredDomain = homepage
                                }
                            }
                        }
                    }
                }
            }

            // Inspect only root filenames (zero secret download/exfiltration) on up to 3 public repos
            val indicators = mutableListOf<SecretIndicatorFinding>()
            val sensitiveNames = mapOf(
                ".env" to Pair("Fichier d'environnement (.env)", RiskLevel.CRITIQUE),
                ".env.prod" to Pair("Variables de production (.env.prod)", RiskLevel.CRITIQUE),
                ".env.local" to Pair("Variables locales (.env.local)", RiskLevel.ELEVE),
                "credentials.json" to Pair("Fichier d'identifiants potentiel", RiskLevel.CRITIQUE),
                "service-account.json" to Pair("Clé de compte de service potentielle", RiskLevel.CRITIQUE),
                "id_rsa" to Pair("Clé privée SSH potentielle", RiskLevel.CRITIQUE),
                "secrets.yml" to Pair("Fichier de secrets YAML", RiskLevel.ELEVE),
                "secrets.yaml" to Pair("Fichier de secrets YAML", RiskLevel.ELEVE),
                ".npmrc" to Pair("Configuration registre NPM", RiskLevel.MOYEN),
                "docker-compose.yml" to Pair("Configuration Docker exposée (vérifier variables)", RiskLevel.FAIBLE)
            )

            repoNames.take(3).forEach { fullName ->
                val contentsReq = Request.Builder()
                    .url("https://api.github.com/repos/$fullName/contents")
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/vnd.github+json")
                    .build()
                runCatching {
                    client.newCall(contentsReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val arr = JSONArray(resp.body?.string().orEmpty())
                            for (i in 0 until arr.length()) {
                                val fileObj = arr.optJSONObject(i) ?: continue
                                val fileName = fileObj.optString("name").lowercase(Locale.ROOT)
                                val match = sensitiveNames[fileName]
                                if (match != null) {
                                    indicators += SecretIndicatorFinding(
                                        repository = fullName,
                                        filePath = fileObj.optString("path", fileName),
                                        indicatorType = match.first,
                                        riskLevel = match.second,
                                        maskedSummary = "Présence de '${fileName}' dans l'arborescence publique (contenu non extrait par politique de confidentialité).",
                                        recommendation = "Vérifier l'historique Git, retirer le fichier via git-filter-repo et révoquer toute clé associée.",
                                        publicUrl = "https://github.com/$fullName"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val latency = System.currentTimeMillis() - start
            GitHubDiscoveryResult(
                discoveredDomain = discoveredDomain,
                reposCount = repoNames.size,
                indicators = indicators,
                status = SourceStatus(
                    sourceName = "GitHub Public API",
                    ok = true,
                    summary = "${repoNames.size} dépôt(s) public(s) analysé(s) • ${indicators.size} alerte(s) hygiène",
                    latencyMs = latency
                )
            )
        } catch (e: Exception) {
            GitHubDiscoveryResult(
                status = SourceStatus(
                    sourceName = "GitHub Public API",
                    ok = false,
                    summary = "Indisponible : ${e.message?.take(55) ?: "erreur"}",
                    latencyMs = System.currentTimeMillis() - start
                )
            )
        }
    }

    private suspend fun checkHandlePublicPlatforms(
        handle: String,
        statuses: MutableList<SourceStatus>
    ): List<TechFinding> = coroutineScope {
        val start = System.currentTimeMillis()
        val platforms = listOf(
            "GitHub" to "https://github.com/$handle",
            "GitLab" to "https://gitlab.com/$handle",
            "PyPI" to "https://pypi.org/user/$handle/",
            "Keybase" to "https://keybase.io/$handle"
        )
        val found = platforms.map { (name, url) ->
            async {
                if (checkUrlExists(url)) {
                    TechFinding(name, "Présence Publique", "Profil public détecté : $url")
                } else null
            }
        }.awaitAll().filterNotNull()

        statuses += SourceStatus(
            sourceName = "Empreinte Pseudo Public",
            ok = true,
            summary = "${found.size}/${platforms.size} plateforme(s) publique(s) détectée(s)",
            latencyMs = System.currentTimeMillis() - start
        )
        found
    }

    private fun buildRiskFindings(
        target: String,
        domain: String?,
        subdomains: List<SubdomainFinding>,
        dnsRecords: List<DnsRecordFinding>,
        httpResult: HttpPassiveResult,
        secretIndicators: List<SecretIndicatorFinding>
    ): List<RiskFinding> {
        val risks = mutableListOf<RiskFinding>()

        secretIndicators.forEachIndexed { idx, ind ->
            risks += RiskFinding(
                id = "sec_$idx",
                title = "${ind.indicatorType} dans ${ind.repository}",
                category = "Exposition Code Public",
                level = ind.riskLevel,
                description = ind.maskedSummary,
                impact = "Risque de fuite involontaire de configuration ou de jetons d'accès sur un dépôt public.",
                remediation = ind.recommendation
            )
        }

        if (httpResult.missingHeaders.isNotEmpty() && domain != null) {
            val criticalMissing = httpResult.missingHeaders.filter {
                it == "Strict-Transport-Security" || it == "Content-Security-Policy"
            }
            risks += RiskFinding(
                id = "http_headers",
                title = "En-têtes de sécurité HTTP manquants (${httpResult.missingHeaders.size}/6)",
                category = "Durcissement Web",
                level = if (criticalMissing.size == 2) RiskLevel.ELEVE else RiskLevel.MOYEN,
                description = "Absents sur $domain : ${httpResult.missingHeaders.joinToString(", ")}.",
                impact = "Exposition accrue au clickjacking, détournement de session ou injection XSS.",
                remediation = "Déployer HSTS (max-age=31536000), CSP stricte, X-Frame-Options et X-Content-Type-Options sur le reverse proxy."
            )
        }

        val sensitiveSubs = subdomains.filter { it.riskLevel == RiskLevel.ELEVE || it.riskLevel == RiskLevel.MOYEN }
        if (sensitiveSubs.isNotEmpty()) {
            risks += RiskFinding(
                id = "subdomains_exposed",
                title = "${sensitiveSubs.size} sous-domaine(s) sensible(s) ou de pré-prod public(s)",
                category = "Surface d'Attaque",
                level = if (sensitiveSubs.any { it.riskLevel == RiskLevel.ELEVE }) RiskLevel.ELEVE else RiskLevel.MOYEN,
                description = "Hôtes détectés via CT logs : ${sensitiveSubs.take(5).joinToString { it.host }}.",
                impact = "Les environnements dev/staging ou portails admin indexés publiquement attirent les scans automatisés.",
                remediation = "Restreindre l'accès par VPN / Zero-Trust (mTLS ou SSO) et retirer les entrées DNS inutilisées."
            )
        }

        if (domain != null && dnsRecords.isNotEmpty()) {
            val hasSpf = dnsRecords.any { it.type == "TXT" && "v=spf1" in it.value.lowercase(Locale.ROOT) }
            val hasDmarc = dnsRecords.any { it.type == "TXT" && "v=dmarc1" in it.value.lowercase(Locale.ROOT) }
            val hasCaa = dnsRecords.any { it.type == "CAA" }
            if (!hasSpf || !hasDmarc) {
                risks += RiskFinding(
                    id = "dns_email_auth",
                    title = "Protection anti-usurpation email incomplète (SPF/DMARC)",
                    category = "Hygiène DNS",
                    level = RiskLevel.MOYEN,
                    description = "SPF présent: $hasSpf • DMARC présent: $hasDmarc sur $domain.",
                    impact = "Facilite l'usurpation de nom de domaine (phishing) auprès des tiers.",
                    remediation = "Publier un enregistrement SPF strict (-all) et une politique DMARC (p=quarantine ou p=reject)."
                )
            }
            if (!hasCaa) {
                risks += RiskFinding(
                    id = "dns_caa",
                    title = "Absence d'enregistrement DNS CAA",
                    category = "Hygiène DNS",
                    level = RiskLevel.FAIBLE,
                    description = "Aucun enregistrement CAA détecté pour $domain.",
                    impact = "N'importe quelle autorité de certification peut théoriquement émettre un certificat pour le domaine.",
                    remediation = "Ajouter un enregistrement CAA autorisant uniquement votre autorité (ex: letsencrypt.org)."
                )
            }
        }

        httpResult.tlsIssues.forEachIndexed { idx, issue ->
            risks += RiskFinding(
                id = "tls_$idx",
                title = issue,
                category = "Cryptographie TLS",
                level = RiskLevel.ELEVE,
                description = "Anomalie détectée lors du handshake TLS passif sur $target.",
                impact = "Dégradation de la confidentialité en transit ou alerte navigateur imminente.",
                remediation = "Renouveler le certificat et n'autoriser que TLS 1.2 / TLS 1.3."
            )
        }

        if (domain != null && !httpResult.hasSecurityTxt && httpResult.status.ok) {
            risks += RiskFinding(
                id = "sec_txt",
                title = "Fichier security.txt absent (RFC 9116)",
                category = "Gouvernance",
                level = RiskLevel.INFO,
                description = "/.well-known/security.txt non trouvé sur $domain.",
                impact = "Les chercheurs en sécurité éthiques n'ont pas de canal standard de divulgation responsable.",
                remediation = "Publier /.well-known/security.txt avec un contact PGP et une politique de divulgation."
            )
        }

        return risks
    }

    private fun computeBreakdown(
        subdomains: List<SubdomainFinding>,
        dnsRecords: List<DnsRecordFinding>,
        httpResult: HttpPassiveResult,
        secretIndicators: List<SecretIndicatorFinding>,
        targetType: TargetType
    ): ExposureBreakdown {
        val surface = (subdomains.size * 2 + subdomains.count { it.riskLevel == RiskLevel.ELEVE } * 14).coerceIn(0, 100)
        val headers = if (httpResult.status.ok) {
            ((httpResult.missingHeaders.size / 6f) * 85f).toInt().coerceIn(0, 100)
        } else if (targetType == TargetType.HANDLE) 15 else 45

        val tls = when {
            httpResult.tlsIssues.isNotEmpty() -> 78
            httpResult.tlsSummary != null -> 12
            targetType == TargetType.HANDLE -> 10
            else -> 40
        }

        val hasSpf = dnsRecords.any { it.type == "TXT" && "v=spf1" in it.value.lowercase(Locale.ROOT) }
        val hasDmarc = dnsRecords.any { it.type == "TXT" && "v=dmarc1" in it.value.lowercase(Locale.ROOT) }
        val hasCaa = dnsRecords.any { it.type == "CAA" }
        val dnsScore = if (dnsRecords.isEmpty()) 20 else {
            var s = 10
            if (!hasSpf) s += 30
            if (!hasDmarc) s += 35
            if (!hasCaa) s += 15
            s.coerceIn(0, 100)
        }

        val repoScore = secretIndicators.sumOf {
            when (it.riskLevel) {
                RiskLevel.CRITIQUE -> 45
                RiskLevel.ELEVE -> 30
                RiskLevel.MOYEN -> 18
                else -> 8
            }
        }.coerceIn(0, 100)

        return ExposureBreakdown(
            attackSurfaceScore = surface,
            headerSecurityScore = headers,
            tlsCryptoScore = tls,
            dnsHygieneScore = dnsScore,
            repoExposureScore = repoScore
        )
    }

    private fun computeWeightedScore(
        b: ExposureBreakdown,
        type: TargetType,
        hasDomain: Boolean
    ): Int {
        return if (!hasDomain && type == TargetType.HANDLE) {
            (b.repoExposureScore * 0.65f + b.attackSurfaceScore * 0.2f + 12f).toInt().coerceIn(5, 100)
        } else {
            (b.attackSurfaceScore * 0.22f +
                b.headerSecurityScore * 0.24f +
                b.tlsCryptoScore * 0.16f +
                b.dnsHygieneScore * 0.16f +
                b.repoExposureScore * 0.22f).toInt().coerceIn(4, 100)
        }
    }

    private fun buildAttackSurfaceGraph(
        target: String,
        domain: String?,
        exposureLabel: String,
        subdomains: List<SubdomainFinding>,
        dnsRecords: List<DnsRecordFinding>,
        technologies: List<TechFinding>,
        secretIndicators: List<SecretIndicatorFinding>,
        risks: List<RiskFinding>
    ): Pair<List<GraphNode>, List<GraphEdge>> {
        val nodes = mutableListOf<GraphNode>()
        val edges = mutableListOf<GraphEdge>()

        val rootId = "root"
        nodes += GraphNode(
            id = rootId,
            label = target,
            subtitle = "Exposition $exposureLabel",
            category = NodeCategory.ROOT_TARGET,
            riskLevel = risks.maxByOrNull { it.level.weight }?.level ?: RiskLevel.INFO
        )

        subdomains.filter { it.host != domain }.take(5).forEachIndexed { idx, sub ->
            val id = "sub_$idx"
            nodes += GraphNode(id, sub.host, sub.environmentTag, NodeCategory.SUBDOMAIN, sub.riskLevel)
            edges += GraphEdge(rootId, id, "Sous-domaine")
        }

        dnsRecords.mapNotNull { it.providerHint }.distinct().take(3).forEachIndexed { idx, hint ->
            val id = "dns_$idx"
            nodes += GraphNode(id, hint, "Infra DNS", NodeCategory.DNS_INFRA, RiskLevel.INFO)
            edges += GraphEdge(rootId, id, "DNS")
        }

        technologies.take(4).forEachIndexed { idx, tech ->
            val id = "tech_$idx"
            nodes += GraphNode(id, tech.name.take(22), tech.category, NodeCategory.TECHNOLOGY, RiskLevel.INFO)
            edges += GraphEdge(rootId, id, "Stack")
        }

        secretIndicators.take(3).forEachIndexed { idx, sec ->
            val id = "sec_$idx"
            nodes += GraphNode(id, sec.filePath, sec.repository, NodeCategory.PUBLIC_REPO, sec.riskLevel)
            edges += GraphEdge(rootId, id, "Dépôt Public")
        }

        risks.filter { it.level.weight >= RiskLevel.MOYEN.weight }.take(3).forEachIndexed { idx, risk ->
            val id = "risk_$idx"
            nodes += GraphNode(id, risk.category, risk.level.label, NodeCategory.RISK_EXPOSURE, risk.level)
            edges += GraphEdge(rootId, id, "Risque")
        }

        return nodes to edges
    }
}
