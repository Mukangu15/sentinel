package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.OsintScanResult
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PdfReportGenerator(private val context: Context) {

    fun generateAndSharePdf(scan: OsintScanResult): Result<File> {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = scan.normalizedTarget.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(reportsDir, "sentinel_rapport_${safeName}.pdf")

            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 40f

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas
            var y = 0f

            val bgHeaderPaint = Paint().apply { color = Color.rgb(7, 11, 18) }
            val accentPaint = Paint().apply { color = Color.rgb(0, 229, 255) }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subHeaderPaint = Paint().apply {
                color = Color.rgb(139, 163, 199)
                textSize = 10f
            }
            val sectionPaint = Paint().apply {
                color = Color.rgb(13, 20, 32)
                textSize = 13f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(35, 45, 62)
                textSize = 10f
            }
            val monoPaint = Paint().apply {
                color = Color.rgb(15, 30, 50)
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
            }

            fun drawHeader(c: Canvas) {
                c.drawRect(0f, 0f, pageWidth.toFloat(), 86f, bgHeaderPaint)
                c.drawRect(0f, 83f, pageWidth.toFloat(), 86f, accentPaint)
                c.drawText("SENTINEL // RAPPORT DE CYBER-RENSEIGNEMENT OSINT", margin, 36f, titlePaint)
                val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE)
                    .format(Date(scan.scannedAtEpochMs))
                c.drawText("Cible : ${scan.normalizedTarget} (${scan.targetType.label})   |   Date : $dateStr", margin, 58f, subHeaderPaint)
                c.drawText("AVERTISSEMENT LÉGAL : Données publiques passives uniquement — Aucun contournement ni accès non autorisé.", margin, 74f, subHeaderPaint)
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > pageHeight - 40f) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    drawHeader(canvas)
                    y = 110f
                }
            }

            fun drawWrappedText(text: String, paint: Paint, lineHeight: Float = 14f) {
                val maxWidth = pageWidth - margin * 2
                val words = text.split(" ")
                val line = StringBuilder()
                for (word in words) {
                    val candidate = if (line.isEmpty()) word else "$line $word"
                    if (paint.measureText(candidate) > maxWidth) {
                        ensureSpace(lineHeight)
                        canvas.drawText(line.toString(), margin, y, paint)
                        y += lineHeight
                        line.clear()
                        line.append(word)
                    } else {
                        line.clear()
                        line.append(candidate)
                    }
                }
                if (line.isNotEmpty()) {
                    ensureSpace(lineHeight)
                    canvas.drawText(line.toString(), margin, y, paint)
                    y += lineHeight
                }
            }

            drawHeader(canvas)
            y = 112f

            // 1. Score & Summary
            canvas.drawText("1. SCORE D'EXPOSITION & SYNTHÈSE", margin, y, sectionPaint)
            y += 18f
            drawWrappedText(
                "Score global : ${scan.exposureScore}/100 (${scan.exposureLabel}) | " +
                    "Sous-domaines : ${scan.subdomains.size} | Technologies : ${scan.technologies.size} | " +
                    "Risques : ${scan.risks.size} | Indicateurs dépôts : ${scan.secretIndicators.size}",
                monoPaint
            )
            y += 6f
            scan.tlsSummary?.let {
                drawWrappedText("TLS / Certificat : $it", bodyPaint)
            }
            y += 10f

            // 2. Subdomains
            ensureSpace(40f)
            canvas.drawText("2. SOUS-DOMAINES PUBLICS (${scan.subdomains.size})", margin, y, sectionPaint)
            y += 16f
            if (scan.subdomains.isEmpty()) {
                drawWrappedText("Aucun sous-domaine supplémentaire détecté.", bodyPaint)
            } else {
                scan.subdomains.take(20).forEach { sub ->
                    drawWrappedText("• ${sub.host} [${sub.environmentTag} | ${sub.riskLevel.label}] (${sub.source})", monoPaint)
                }
            }
            y += 10f

            // 3. Technologies & Headers
            ensureSpace(40f)
            canvas.drawText("3. TECHNOLOGIES & EN-TÊTES HTTP", margin, y, sectionPaint)
            y += 16f
            if (scan.technologies.isEmpty()) {
                drawWrappedText("Aucune signature technologique passive détectée.", bodyPaint)
            } else {
                scan.technologies.take(15).forEach { tech ->
                    drawWrappedText("• ${tech.name} (${tech.category}) — ${tech.evidence}", bodyPaint)
                }
            }
            if (scan.securityHeadersMissing.isNotEmpty()) {
                drawWrappedText("En-têtes manquants : ${scan.securityHeadersMissing.joinToString(", ")}", bodyPaint)
            }
            y += 10f

            // 4. Risk Analysis
            ensureSpace(40f)
            canvas.drawText("4. ANALYSE DES RISQUES & EXPOSITIONS", margin, y, sectionPaint)
            y += 16f
            if (scan.risks.isEmpty()) {
                drawWrappedText("Aucun risque significatif identifié sur le périmètre public.", bodyPaint)
            } else {
                scan.risks.forEach { risk ->
                    drawWrappedText("[${risk.level.label}] ${risk.title}", sectionPaint.apply { textSize = 10.5f })
                    drawWrappedText("Impact : ${risk.impact}", bodyPaint)
                    drawWrappedText("Correctif : ${risk.remediation}", bodyPaint)
                    y += 4f
                }
                sectionPaint.textSize = 13f
            }
            y += 10f

            // 5. AI Section
            scan.aiAnalysis?.let { ai ->
                ensureSpace(50f)
                canvas.drawText("5. SYNTHÈSE ANALYSTE IA", margin, y, sectionPaint)
                y += 16f
                drawWrappedText(ai.notice, subHeaderPaint.apply { color = Color.GRAY })
                subHeaderPaint.color = Color.rgb(139, 163, 199)
                drawWrappedText(ai.executiveSummary, bodyPaint)
                ai.prioritizedRisks.forEach { item ->
                    drawWrappedText("• $item", bodyPaint)
                }
            }

            document.finishPage(page)
            FileOutputStream(file).use { out -> document.writeTo(out) }
            document.close()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Rapport OSINT Sentinel — ${scan.normalizedTarget}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Exporter le rapport PDF Sentinel").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)

            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
