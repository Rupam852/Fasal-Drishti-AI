package com.fasaldrishti.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.fasaldrishti.app.R
import com.fasaldrishti.app.domain.model.ScanRecord
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfReportStrings(
    val appSubtitle: String,
    val appSubDesc: String,
    val reportIdPrefix: String,
    val targetCropLabel: String,
    val diagnosedConditionLabel: String,
    val severityPrefix: String,
    val aiMatchPrefix: String,
    val verifiedText: String,
    val verifiedNote: String,
    val unverifiedText: String,
    val symptomsTitle: String,
    val chemicalTitle: String,
    val chemicalSubtitle: String,
    val organicTitle: String,
    val organicSubtitle: String,
    val advisoryTitle: String,
    val advisory1: String,
    val advisory2: String,
    val advisory3: String,
    val signatureLabel: String,
    val signatureSubLabel: String,
    val footerText: String,
    val pageText: String,
    val specimenCaption: String = "SPECIMEN",
    val noPhotoLabel: String = "NO PHOTO",
    val digitalStampNote: String = "Digitally generated report — valid for field reference"
)

object PdfPrescriptionGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 34f
    private const val RIGHT = 561f
    private const val CONTENT_WIDTH = RIGHT - LEFT // 527f

    fun generatePrescriptionPdf(
        context: Context,
        scan: ScanRecord,
        customDiseaseName: String? = null,
        customSymptoms: String? = null,
        customTreatment: String? = null,
        customPrevention: String? = null,
        languageCode: String = "en"
    ): File? {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val paint = Paint().apply { isAntiAlias = true }
        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(scan.timestamp))
        val labels = getLocalizedLabels(languageCode)
        val shortId = scan.id.take(8).uppercase()

        // Pure white ink-friendly page base
        canvas.drawColor(Color.WHITE)

        // ==========================================
        // 1. MINIMAL WHITE LETTERHEAD HEADER
        // ==========================================
        // Slim emerald top accent bar
        paint.color = Color.parseColor("#059669")
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 4f, paint)

        // Dynamic transparent app logo
        var titleX = LEFT
        try {
            val logoBmp = BitmapFactory.decodeResource(context.resources, R.drawable.logo_transparent)
            if (logoBmp != null) {
                val logoSize = 36f
                val logoRect = RectF(LEFT, 22f, LEFT + logoSize, 22f + logoSize)
                canvas.drawBitmap(logoBmp, null, logoRect, paint)
                titleX = LEFT + logoSize + 10f
            }
        } catch (_: Exception) {
            titleX = LEFT
        }

        // Brand title (clean, no app version pill)
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 17.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("Fasal Drishti", titleX, 38f, paint)

        // Subtitle
        paint.color = Color.parseColor("#64748B")
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(labels.appSubtitle, titleX, 51f, paint)

        // Right-aligned Report ID & Date (clean, no duplicate subtitle)
        val reportIdText = "${labels.reportIdPrefix}: #FD-$shortId"
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.color = Color.parseColor("#0F172A")
        canvas.drawText(reportIdText, RIGHT - paint.measureText(reportIdText), 37f, paint)

        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.color = Color.parseColor("#64748B")
        canvas.drawText(dateStr, RIGHT - paint.measureText(dateStr), 50f, paint)

        // Crisp hairline divider
        paint.color = Color.parseColor("#E2E8F0")
        paint.strokeWidth = 0.8f
        canvas.drawLine(LEFT, 70f, RIGHT, 70f, paint)

        // ==========================================
        // 2. DIAGNOSIS SUMMARY CARD + ROUNDED SPECIMEN
        // ==========================================
        var curY = 84f
        val diagHeight = 118f
        val diagRect = RectF(LEFT, curY, RIGHT, curY + diagHeight)

        paint.color = Color.parseColor("#F8FAFC")
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(diagRect, 10f, 10f, paint)

        paint.color = Color.parseColor("#E2E8F0")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.7f
        canvas.drawRoundRect(diagRect, 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        // Rounded specimen photo on right side
        val photoSize = 88f
        val photoX = RIGHT - photoSize - 14f
        val photoY = curY + 12f
        val photoRect = RectF(photoX, photoY, photoX + photoSize, photoY + photoSize)
        var photoDrawn = false

        if (scan.imageUrl.isNotBlank()) {
            try {
                val rawBmp = loadSpecimenBitmap(context, scan.imageUrl)
                if (rawBmp != null) {
                    val clipPath = Path().apply {
                        addRoundRect(photoRect, 8f, 8f, Path.Direction.CW)
                    }
                    canvas.save()
                    canvas.clipPath(clipPath)
                    canvas.drawBitmap(rawBmp, null, photoRect, paint)
                    canvas.restore()
                    rawBmp.recycle()

                    // Thin subtle frame around rounded photo
                    paint.color = Color.parseColor("#CBD5E1")
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.7f
                    canvas.drawRoundRect(photoRect, 8f, 8f, paint)
                    paint.style = Paint.Style.FILL

                    photoDrawn = true
                }
            } catch (_: Exception) {
                photoDrawn = false
            }
        }

        if (!photoDrawn) {
            paint.color = Color.parseColor("#E2E8F0")
            canvas.drawRoundRect(photoRect, 8f, 8f, paint)
            paint.color = Color.parseColor("#94A3B8")
            paint.textSize = 7.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val noImg = labels.noPhotoLabel
            canvas.drawText(noImg, photoX + (photoSize - paint.measureText(noImg)) / 2f, photoY + photoSize / 2f + 2f, paint)
        }

        // Caption under specimen
        paint.color = Color.parseColor("#64748B")
        paint.textSize = 6.8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val cap = labels.specimenCaption
        canvas.drawText(cap, photoX + (photoSize - paint.measureText(cap)) / 2f, photoY + photoSize + 10f, paint)

        // Left metadata column
        val infoX = LEFT + 16f
        val textMaxW = photoX - LEFT - 30f

        // Crop label + Severity pill
        val cropName = scan.cropName.ifBlank { "Crop Leaf" }.uppercase()
        paint.color = Color.parseColor("#059669")
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("${labels.targetCropLabel} $cropName", infoX, curY + 22f, paint)
        val cropEnd = infoX + paint.measureText("${labels.targetCropLabel} $cropName") + 10f

        val severityStr = scan.severity.ifBlank { "MODERATE" }.uppercase()
        val localizedSeverity = when (languageCode.lowercase()) {
            "hi" -> when (severityStr) {
                "SEVERE" -> "गंभीर"; "HIGH" -> "उच्च"; "LOW" -> "कम"; "NONE" -> "स्वस्थ"; else -> "मध्यम"
            }
            "bn" -> when (severityStr) {
                "SEVERE" -> "তীব্র"; "HIGH" -> "উচ্চ"; "LOW" -> "কম"; "NONE" -> "সুস্থ"; else -> "মাঝারি"
            }
            "mr" -> when (severityStr) {
                "SEVERE" -> "गंभीर"; "HIGH" -> "उच्च"; "LOW" -> "कमी"; "NONE" -> "निरोगी"; else -> "मध्यम"
            }
            else -> severityStr
        }
        val (sevBg, sevDot, sevText) = when (severityStr) {
            "HIGH", "SEVERE" -> Triple("#FEE2E2", "#DC2626", "#991B1B")
            "MEDIUM", "MODERATE" -> Triple("#FEF3C7", "#D97706", "#92400E")
            else -> Triple("#DCFCE7", "#16A34A", "#166534")
        }
        val sevLabel = "${labels.severityPrefix}: $localizedSeverity"
        paint.textSize = 7.2f
        val sevPillW = paint.measureText(sevLabel) + 18f
        val sevPillRect = RectF(cropEnd, curY + 12f, cropEnd + sevPillW, curY + 25f)
        if (sevPillRect.right <= photoX - 10f) {
            paint.color = Color.parseColor(sevBg)
            canvas.drawRoundRect(sevPillRect, 6f, 6f, paint)
            paint.color = Color.parseColor(sevDot)
            canvas.drawCircle(sevPillRect.left + 7f, sevPillRect.centerY(), 2.2f, paint)
            paint.color = Color.parseColor(sevText)
            canvas.drawText(sevLabel, sevPillRect.left + 12.5f, sevPillRect.centerY() + 2.5f, paint)
        }

        // Disease label & bold name
        paint.color = Color.parseColor("#64748B")
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(labels.diagnosedConditionLabel, infoX, curY + 40f, paint)

        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val diseaseName = (customDiseaseName ?: scan.diseaseName).ifBlank { scan.predictedClass }
        val diseaseLines = wrapSimple(diseaseName, textMaxW, paint)
        var dY = curY + 57f
        for (line in diseaseLines.take(2)) {
            canvas.drawText(line, infoX, dY, paint)
            dY += 16f
        }

        // Confidence progress bar + percentage
        val confPct = (scan.confidence * 100).toInt().coerceIn(0, 100)
        val barY = curY + 86f
        val barW = 110f
        paint.color = Color.parseColor("#E2E8F0")
        canvas.drawRoundRect(RectF(infoX, barY, infoX + barW, barY + 5f), 2.5f, 2.5f, paint)
        paint.color = Color.parseColor("#059669")
        canvas.drawRoundRect(RectF(infoX, barY, infoX + barW * (confPct / 100f), barY + 5f), 2.5f, 2.5f, paint)

        paint.color = Color.parseColor("#334155")
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("${labels.aiMatchPrefix}: $confPct%", infoX + barW + 8f, barY + 5.2f, paint)

        // Verification Pill (with 4-Engine note when verified online)
        val badgeY = curY + 99f
        val verText = if (scan.isVerified) labels.verifiedText else labels.unverifiedText
        val (verBg, verColor) = if (scan.isVerified) Pair("#DCFCE7", "#15803D") else Pair("#F1F5F9", "#475569")
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val verW = paint.measureText(verText) + 14f
        val verRect = RectF(infoX, badgeY, infoX + verW, badgeY + 14f)
        paint.color = Color.parseColor(verBg)
        canvas.drawRoundRect(verRect, 7f, 7f, paint)
        paint.color = Color.parseColor(verColor)
        canvas.drawText(verText, verRect.left + 7f, verRect.centerY() + 2.6f, paint)

        curY += diagHeight + 18f

        // ==========================================
        // 3. SECTION 01 — OBSERVED SYMPTOMS
        // ==========================================
        curY = drawSectionHeader(
            canvas = canvas,
            paint = paint,
            startX = LEFT,
            endX = RIGHT,
            y = curY,
            accentHex = "#64748B",
            index = "01",
            title = labels.symptomsTitle,
            subtitle = null
        )

        val rawSymptoms = (customSymptoms ?: scan.symptoms).ifBlank {
            "Concentric dark spots, chlorotic foliar lesions, and tissue necrosis observed on leaf surface."
        }
        val symptomPoints = splitIntoBullets(rawSymptoms)
        for (item in symptomPoints.take(4)) {
            if (curY > 340f) break
            curY = drawCleanBullet(
                canvas = canvas,
                text = item,
                startX = LEFT + 8f,
                startY = curY,
                maxWidth = CONTENT_WIDTH - 14f,
                paint = paint,
                dotColor = Color.parseColor("#64748B"),
                textColor = Color.parseColor("#334155"),
                lineHeight = 13f
            ) + 3f
        }

        curY += 12f

        // ==========================================
        // 4. SECTION 02 — CHEMICAL TREATMENT (RX)
        // ==========================================
        curY = drawSectionHeader(
            canvas = canvas,
            paint = paint,
            startX = LEFT,
            endX = RIGHT,
            y = curY,
            accentHex = "#059669",
            index = "02",
            title = labels.chemicalTitle,
            subtitle = labels.chemicalSubtitle
        )

        val chemicalPart = if (!customTreatment.isNullOrBlank()) {
            if (customTreatment.contains("[ORGANIC]")) customTreatment.substringBefore("[ORGANIC]").trim() else customTreatment.trim()
        } else {
            val raw = scan.treatment.ifBlank {
                "Recommended Chemical: Mancozeb 75% WP @ 2.5g/L or Azoxystrobin 18.2% + Difenoconazole 11.4% SC @ 1ml/L.\n15-Liter Knapsack Tank Dose: 35-40g per 15-liter pump.\nSpray Timing: Early morning or late evening."
            }
            raw.substringBefore("[ORGANIC]").trim()
        }
        val chemicalItems = splitIntoBullets(chemicalPart)
        for (item in chemicalItems) {
            if (curY > 525f) break
            val isTank = isTankDoseKeyword(item)
            if (isTank) {
                // Soft highlight row for exact 15L tank dosage
                paint.textSize = 8.4f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val wrapped = wrapSimple(item, CONTENT_WIDTH - 34f, paint)
                val rowH = (wrapped.size * 12.5f) + 12f
                val rowRect = RectF(LEFT + 4f, curY - 9f, RIGHT - 4f, curY - 9f + rowH)
                paint.color = Color.parseColor("#ECFDF5")
                canvas.drawRoundRect(rowRect, 5f, 5f, paint)
                paint.color = Color.parseColor("#10B981")
                canvas.drawRect(rowRect.left, rowRect.top, rowRect.left + 3f, rowRect.bottom, paint)

                var lineY = curY + 2f
                paint.color = Color.parseColor("#065F46")
                for (wLine in wrapped) {
                    canvas.drawText(wLine, LEFT + 16f, lineY, paint)
                    lineY += 12.5f
                }
                curY = rowRect.bottom + 12f
            } else {
                curY = drawCleanBullet(
                    canvas = canvas,
                    text = item,
                    startX = LEFT + 8f,
                    startY = curY,
                    maxWidth = CONTENT_WIDTH - 14f,
                    paint = paint,
                    dotColor = Color.parseColor("#059669"),
                    textColor = Color.parseColor("#1E293B"),
                    lineHeight = 13f
                ) + 4f
            }
        }

        curY += 12f

        // ==========================================
        // 5. SECTION 03 — ORGANIC & FIELD SANITATION
        // ==========================================
        curY = drawSectionHeader(
            canvas = canvas,
            paint = paint,
            startX = LEFT,
            endX = RIGHT,
            y = curY,
            accentHex = "#0D9488",
            index = "03",
            title = labels.organicTitle,
            subtitle = labels.organicSubtitle
        )

        val organicPart = if (!customPrevention.isNullOrBlank()) {
            customPrevention.removePrefix("[ORGANIC]").trim()
        } else {
            scan.treatment.substringAfter("[ORGANIC]", "").trim()
        }
        val organicItems = if (organicPart.isNotBlank()) {
            splitIntoBullets(organicPart)
        } else {
            listOf(
                "Organic Bio-Fungicide: Spray cold-pressed 10,000 PPM Neem Oil @ 3-5ml/L or Trichoderma viride @ 5g/L as preventative foliage wash.",
                "Crop Sanitation: Promptly rogue and destroy heavily infected lower foliage; do not compost blighted leaves.",
                "Field Hygiene: Maintain optimal plant spacing, proper drainage channels, and avoid overhead sprinkler splash."
            )
        }
        for (item in organicItems) {
            if (curY > 652f) break
            curY = drawCleanBullet(
                canvas = canvas,
                text = item,
                startX = LEFT + 8f,
                startY = curY,
                maxWidth = CONTENT_WIDTH - 14f,
                paint = paint,
                dotColor = Color.parseColor("#0D9488"),
                textColor = Color.parseColor("#334155"),
                lineHeight = 12.8f
            ) + 3.5f
        }

        // ==========================================
        // 6. WRAPPED SAFETY ADVISORY STRIP
        // ==========================================
        val advY = maxOf(curY + 8f, 668f).coerceAtMost(690f)
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val advLines = listOf(labels.advisory1, labels.advisory2, labels.advisory3)
            .flatMap { wrapSimple(it, CONTENT_WIDTH - 24f, paint) }
            .take(5)
        val advH = 22f + (advLines.size * 10.5f)
        val advRect = RectF(LEFT, advY, RIGHT, advY + advH)

        paint.color = Color.parseColor("#FFFBEB")
        canvas.drawRoundRect(advRect, 5f, 5f, paint)
        paint.color = Color.parseColor("#D97706")
        canvas.drawRect(LEFT, advY, LEFT + 3f, advY + advH, paint)

        paint.color = Color.parseColor("#92400E")
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(labels.advisoryTitle, LEFT + 12f, advY + 13f, paint)

        paint.color = Color.parseColor("#78350F")
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        var advLineY = advY + 24f
        for (line in advLines) {
            canvas.drawText(line, LEFT + 12f, advLineY, paint)
            advLineY += 10.5f
        }

        // ==========================================
        // 7. SIGNATURE / KVK VERIFICATION & VERSION STAMP
        // ==========================================
        val sigLineY = 786f

        // Bottom-left digital report note (clean, no app version stamp)
        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 7.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(labels.digitalStampNote, LEFT, sigLineY + 9f, paint)

        // Bottom-right KVK / Agri Officer Signature line
        val sigStartX = RIGHT - 175f
        paint.color = Color.parseColor("#94A3B8")
        paint.strokeWidth = 0.8f
        canvas.drawLine(sigStartX, sigLineY, RIGHT, sigLineY, paint)

        paint.color = Color.parseColor("#334155")
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(labels.signatureLabel, RIGHT - paint.measureText(labels.signatureLabel), sigLineY + 10f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 6.8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(labels.signatureSubLabel, RIGHT - paint.measureText(labels.signatureSubLabel), sigLineY + 19f, paint)

        // ==========================================
        // 8. MINIMAL FOOTER
        // ==========================================
        val footerY = 824f
        paint.color = Color.parseColor("#E2E8F0")
        paint.strokeWidth = 0.6f
        canvas.drawLine(LEFT, footerY - 10f, RIGHT, footerY - 10f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 7.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(labels.footerText, LEFT, footerY, paint)

        canvas.drawText(labels.pageText, RIGHT - paint.measureText(labels.pageText), footerY, paint)

        document.finishPage(page)

        return try {
            val dir = File(context.cacheDir, "prescriptions")
            if (!dir.exists()) dir.mkdirs()
            val pdfFile = File(dir, "Fasal_Drishti_Prescription_${scan.id.take(8)}.pdf")
            FileOutputStream(pdfFile).use { outputStream ->
                document.writeTo(outputStream)
                outputStream.flush()
            }
            document.close()
            pdfFile
        } catch (_: Exception) {
            document.close()
            null
        }
    }

    private fun drawSectionHeader(
        canvas: Canvas,
        paint: Paint,
        startX: Float,
        endX: Float,
        y: Float,
        accentHex: String,
        index: String,
        title: String,
        subtitle: String?
    ): Float {
        // Left vertical accent stripe
        paint.color = Color.parseColor(accentHex)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(startX, y - 9f, startX + 3f, y + (if (subtitle != null) 14f else 4f)), 1.5f, 1.5f, paint)

        // Section number pill text
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        canvas.drawText("$index  ·", startX + 10f, y, paint)
        val idxW = paint.measureText("$index  · ")

        // Title
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 9.8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(title, startX + 10f + idxW, y, paint)

        var nextY = y + 8f
        if (!subtitle.isNullOrBlank()) {
            paint.color = Color.parseColor("#64748B")
            paint.textSize = 7.4f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            canvas.drawText(subtitle, startX + 10f, y + 11.5f, paint)
            nextY = y + 18f
        }

        // Subtle underline
        paint.color = Color.parseColor("#E2E8F0")
        paint.strokeWidth = 0.6f
        canvas.drawLine(startX, nextY, endX, nextY, paint)
        return nextY + 13f
    }

    private fun drawCleanBullet(
        canvas: Canvas,
        text: String,
        startX: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        dotColor: Int,
        textColor: Int,
        lineHeight: Float
    ): Float {
        // Crisp vector dot (never renders broken emoji boxes in PDF viewers)
        paint.color = dotColor
        paint.style = Paint.Style.FILL
        canvas.drawCircle(startX + 2.5f, startY - 2.6f, 2f, paint)

        val indentX = startX + 11f
        val availWidth = maxWidth - 13f

        paint.color = textColor
        paint.textSize = 8.4f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val lines = wrapSimple(text, availWidth, paint)
        var y = startY
        for (line in lines) {
            if (line.contains(":") && line.indexOf(":") in 2..36) {
                val colonIdx = line.indexOf(":")
                val label = line.substring(0, colonIdx + 1)
                val rest = line.substring(colonIdx + 1)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(label, indentX, y, paint)
                val labelW = paint.measureText(label)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                canvas.drawText(rest, indentX + labelW, y, paint)
            } else {
                canvas.drawText(line, indentX, y, paint)
            }
            y += lineHeight
        }
        return y
    }

    private fun isTankDoseKeyword(item: String): Boolean {
        return item.contains("15L", ignoreCase = true) ||
                item.contains("15-Liter", ignoreCase = true) ||
                item.contains("Tank Dose", ignoreCase = true) ||
                item.contains("टंकी", ignoreCase = true) ||
                item.contains("पंप", ignoreCase = true) ||
                item.contains("পাম্প", ignoreCase = true) ||
                item.contains("ট্যাঙ্ক", ignoreCase = true) ||
                item.contains("ডোজ", ignoreCase = true) ||
                item.contains("लीटर", ignoreCase = true) ||
                item.contains("লিটার", ignoreCase = true)
    }

    private fun getLocalizedLabels(langCode: String): PdfReportStrings {
        return when (langCode.lowercase()) {
            "hi" -> PdfReportStrings(
                appSubtitle = "सटीक कृषि विज्ञान एवं फसल रोग परीक्षण रिपोर्ट",
                appSubDesc = "डिजिटल प्रिस्क्रिप्शन (Rx)",
                reportIdPrefix = "रिपोर्ट",
                targetCropLabel = "फसल:",
                diagnosedConditionLabel = "पहचाना गया रोग / स्थिति",
                severityPrefix = "गंभीरता",
                aiMatchPrefix = "एआई मैच",
                verifiedText = "सत्यापित · क्लाउड AI",
                verifiedNote = "स्मार्ट ऑटो-फेलओवर (Gemini / Groq / Cloudflare / NVIDIA)",
                unverifiedText = "ऑन-डिवाइस त्वरित स्कैन",
                symptomsTitle = "देखे गए लक्षण और विकृति",
                chemicalTitle = "रासायनिक स्प्रे प्रिस्क्रिप्शन (Rx)",
                chemicalSubtitle = "यह फॉर्मूलेशन अपने नजदीकी कृषि सेवा केंद्र या खाद-बीज दुकान पर दिखाएं",
                organicTitle = "जैविक उपचार और खेत स्वच्छता",
                organicSubtitle = "जैविक फफूंदनाशक, प्राकृतिक उपाय और फसल प्रबंधन",
                advisoryTitle = "सुरक्षा एवं छिड़काव सलाह",
                advisory1 = "• समय: शांत मौसम में सुबह 6:30–9:30 या शाम 4:30–6:30 बजे। तेज धूप में छिड़काव न करें।",
                advisory2 = "• सुरक्षा: दस्ताने और मास्क पहनें। तुड़ाई से पहले अनुशंसित प्रतीक्षा अवधि (PHI) का पालन करें।",
                advisory3 = "• किसान हेल्पलाइन: मुफ्त सलाह हेतु टोल-फ्री 1800-180-1551 (KVK / ICAR) पर कॉल करें।",
                signatureLabel = "कृषि अधिकारी / KVK सत्यापन",
                signatureSubLabel = "हस्ताक्षर एवं मुहर",
                footerText = "फसल दृष्टि द्वारा निर्मित • रसायन उपयोग से पहले KVK से परामर्श लें",
                pageText = "पृष्ठ 1 / 1",
                specimenCaption = "नमूना फोटो",
                noPhotoLabel = "फोटो नहीं",
                digitalStampNote = "डिजिटल रूप से निर्मित रिपोर्ट — खेत संदर्भ हेतु मान्य"
            )
            "bn" -> PdfReportStrings(
                appSubtitle = "নির্ভুল কৃষিবিজ্ঞান ও ফসল রোগ নির্ণয় রিপোর্ট",
                appSubDesc = "ডিজিটাল প্রেসক্রিপশন (Rx)",
                reportIdPrefix = "রিপোর্ট",
                targetCropLabel = "ফসল:",
                diagnosedConditionLabel = "শনাক্তকৃত রোগ / অবস্থা",
                severityPrefix = "তীব্রতা",
                aiMatchPrefix = "ম্যাচ",
                verifiedText = "যাচাইকৃত · ক্লাউড AI",
                verifiedNote = "স্মার্ট অটো-ফেলওভার (Gemini / Groq / Cloudflare / NVIDIA)",
                unverifiedText = "অন-ডিভাইস দ্রুত স্ক্রিনিং",
                symptomsTitle = "পরিলক্ষিত লক্ষণ ও রোগতত্ত্ব",
                chemicalTitle = "রাসায়নিক স্প্রে প্রেসক্রিপশন (Rx)",
                chemicalSubtitle = "এই সঠিক মাত্রা স্থানীয় কৃষি সেবা কেন্দ্র বা কীটনাশক দোকানে দেখান",
                organicTitle = "জৈব প্রতিকার ও মাঠের পরিচ্ছন্নতা",
                organicSubtitle = "জৈব ছত্রাকনাশক, প্রাকৃতিক প্রতিরোধ ও সাংস্কৃতিক ব্যবস্থাপনা",
                advisoryTitle = "নিরাপত্তা ও স্প্রে নির্দেশিকা",
                advisory1 = "• সময়: শান্ত আবহাওয়ায় সকাল ৬:৩০–৯:৩০ বা বিকেল ৪:৩০–৬:৩০। প্রখর রোদে স্প্রে করবেন না।",
                advisory2 = "• নিরাপত্তা: গ্লাভস ও মাস্ক ব্যবহার করুন। ফসল তোলার আগে নির্ধারিত অপেক্ষার সময় (PHI) মানুন।",
                advisory3 = "• কিষাণ হেল্পলাইন: বিনামূল্যে পরামর্শের জন্য টোল-ফ্রি ১৮০০-১৮০-১৫৫১ নম্বরে কল করুন।",
                signatureLabel = "কৃষি আধিকারিক / KVK যাচাইকরণ",
                signatureSubLabel = "স্বাক্ষর ও সিলমোহর",
                footerText = "ফসল দৃষ্টি দ্বারা প্রস্তুত • প্রয়োগের আগে KVK-র পরামর্শ নিন",
                pageText = "পৃষ্ঠা ১ / ১",
                specimenCaption = "নমুনা ছবি",
                noPhotoLabel = "ছবি নেই",
                digitalStampNote = "ডিজিটালভাবে প্রস্তুত রিপোর্ট — মাঠের রেফারেন্সের জন্য প্রযোজ্য"
            )
            "mr" -> PdfReportStrings(
                appSubtitle = "अचूक कृषी विज्ञान आणि पीक रोग निदान अहवाल",
                appSubDesc = "डिजिटल प्रिस्क्रिप्शन (Rx)",
                reportIdPrefix = "अहवाल",
                targetCropLabel = "पीक:",
                diagnosedConditionLabel = "निदान झालेला रोग / स्थिती",
                severityPrefix = "तीव्रता",
                aiMatchPrefix = "अचूकता",
                verifiedText = "सत्यापित · क्लाउड AI",
                verifiedNote = "स्मार्ट ऑटो-फेलओव्हर (Gemini / Groq / Cloudflare / NVIDIA)",
                unverifiedText = "ऑन-डिव्हाइस जलद स्कॅन",
                symptomsTitle = "आढळलेली लक्षणे आणि पॅथॉलॉजी",
                chemicalTitle = "रासायनिक फवारणी प्रिस्क्रिप्शन (Rx)",
                chemicalSubtitle = "हे अचूक प्रमाण आपल्या कृषी केंद्रात किंवा औषध दुकानात दाखवा",
                organicTitle = "सेंद्रिय उपाय आणि शेताची स्वच्छता",
                organicSubtitle = "जैविक बुरशीनाशके, नैसर्गिक उपाय आणि व्यवस्थापन",
                advisoryTitle = "सुरक्षा आणि फवारणी सल्ला",
                advisory1 = "• वेळ: शांत हवामानात सकाळी ६:३०–९:३० किंवा संध्याकाळी ४:३०–६:३०. कडक उन्हात फवारणी टाळा.",
                advisory2 = "• सुरक्षा: हातमोजे आणि मास्क वापरा. काढणीपूर्वी प्रतीक्षा कालावधी (PHI) पाळा.",
                advisory3 = "• किसान हेल्पलाइन: मोफत सल्ल्यासाठी टोल-फ्री १८००-१८०-१५५१ (KVK) वर कॉल करा.",
                signatureLabel = "कृषी अधिकारी / KVK पडताळणी",
                signatureSubLabel = "स्वाक्षरी आणि शिक्का",
                footerText = "फसल दृष्टी द्वारे निर्मित • वापरण्यापूर्वी KVK चा सल्ला घ्या",
                pageText = "पान १ / १",
                specimenCaption = "नमुना फोटो",
                noPhotoLabel = "फोटो नाही",
                digitalStampNote = "डिजिटल पद्धतीने तयार केलेला अहवाल — शेती संदर्भासाठी वैध"
            )
            "pa" -> PdfReportStrings(
                appSubtitle = "ਸਟੀਕ ਖੇਤੀ ਵਿਗਿਆਨ ਅਤੇ ਫਸਲ ਰੋਗ ਰਿਪੋਰਟ",
                appSubDesc = "ਡਿਜੀਟਲ ਪ੍ਰਿਸਕ੍ਰਿਪਸ਼ਨ (Rx)",
                reportIdPrefix = "ਰਿਪੋਰਟ",
                targetCropLabel = "ਫਸਲ:",
                diagnosedConditionLabel = "ਪਛਾਣਿਆ ਗਿਆ ਰੋਗ / ਸਥਿਤੀ",
                severityPrefix = "ਗੰਭੀਰਤਾ",
                aiMatchPrefix = "AI ਮੈਚ",
                verifiedText = "ਪ੍ਰਮਾਣਿਤ · ਕਲਾਊਡ AI",
                verifiedNote = "ਸਮਾਰਟ ਆਟੋ-ਫੇਲਓਵਰ",
                unverifiedText = "ਔਨ-ਡਿਵਾਈਸ ਤੇਜ਼ ਸਕੈਨ",
                symptomsTitle = "ਦੇਖੇ ਗਏ ਲੱਛਣ",
                chemicalTitle = "ਰਸਾਇਣਕ ਸਪਰੇਅ ਪ੍ਰਿਸਕ੍ਰਿਪਸ਼ਨ (Rx)",
                chemicalSubtitle = "ਇਹ ਫਾਰਮੂਲਾ ਆਪਣੇ ਨੇੜਲੇ ਖੇਤੀ ਕੇਂਦਰ ਜਾਂ ਦਵਾਈ ਦੁਕਾਨ 'ਤੇ ਦਿਖਾਓ",
                organicTitle = "ਜੈਵਿਕ ਉਪਾਅ ਅਤੇ ਖੇਤ ਸਫਾਈ",
                organicSubtitle = "ਜੈਵਿਕ ਫੰਗੀਸਾਈਡ, ਕੁਦਰਤੀ ਉਪਾਅ ਅਤੇ ਪ੍ਰਬੰਧਨ",
                advisoryTitle = "ਸੁਰੱਖਿਆ ਅਤੇ ਛਿੜਕਾਅ ਸਲਾਹ",
                advisory1 = "• ਸਮਾਂ: ਸ਼ਾਂਤ ਮੌਸਮ ਵਿੱਚ ਸਵੇਰੇ 6:30–9:30 ਜਾਂ ਸ਼ਾਮ 4:30–6:30। ਤੇਜ਼ ਧੁੱਪ ਵਿੱਚ ਸਪਰੇਅ ਨਾ ਕਰੋ।",
                advisory2 = "• ਸੁਰੱਖਿਆ: ਦਸਤਾਨੇ ਅਤੇ ਮਾਸਕ ਪਹਿਨੋ। ਵਾਢੀ ਤੋਂ ਪਹਿਲਾਂ ਉਡੀਕ ਸਮਾਂ (PHI) ਪਾਲੋ।",
                advisory3 = "• ਕਿਸਾਨ ਹੈਲਪਲਾਈਨ: ਮੁਫ਼ਤ ਸਲਾਹ ਲਈ 1800-180-1551 (KVK) 'ਤੇ ਕਾਲ ਕਰੋ।",
                signatureLabel = "ਖੇਤੀ ਅਧਿਕਾਰੀ / KVK ਤਸਦੀਕ",
                signatureSubLabel = "ਦਸਤਖਤ ਅਤੇ ਮੋਹਰ",
                footerText = "ਫਸਲ ਦ੍ਰਿਸ਼ਟੀ ਦੁਆਰਾ ਤਿਆਰ • ਵਰਤੋਂ ਤੋਂ ਪਹਿਲਾਂ KVK ਦੀ ਸਲਾਹ ਲਓ",
                pageText = "ਪੰਨਾ 1 / 1",
                specimenCaption = "ਨਮੂਨਾ ਫੋਟੋ",
                noPhotoLabel = "ਫੋਟੋ ਨਹੀਂ",
                digitalStampNote = "ਡਿਜੀਟਲ ਰਿਪੋਰਟ — ਖੇਤ ਦੇ ਹਵਾਲੇ ਲਈ ਯੋਗ"
            )
            "te" -> PdfReportStrings(
                appSubtitle = "ఖచ్చితమైన వ్యవసాయ & పంట వ్యాధి నివేదిక",
                appSubDesc = "డిజిటల్ ప్రిస్క్రిప్షన్ (Rx)",
                reportIdPrefix = "నివేదిక",
                targetCropLabel = "పంట:",
                diagnosedConditionLabel = "గుర్తించిన వ్యాధి / స్థితి",
                severityPrefix = "తీవ్రత",
                aiMatchPrefix = "AI మ్యాచ్",
                verifiedText = "ధృవీకరించబడింది · క్లౌడ్ AI",
                verifiedNote = "స్మార్ట్ ఆటో-ఫెయిల్ఓవర్",
                unverifiedText = "ఆన్-డివైస్ స్కాన్",
                symptomsTitle = "గమనించిన లక్షణాలు",
                chemicalTitle = "రసాయన స్ప్రే ప్రిస్క్రిప్షన్ (Rx)",
                chemicalSubtitle = "ఈ ఫార్ములాను సమీప అగ్రి షాప్ లేదా కృషి కేంద్రంలో చూపించండి",
                organicTitle = "సేంద్రియ నివారణ & పొలం శుభ్రత",
                organicSubtitle = "బయో-ఫంగిసైడ్స్ మరియు సహజ సంరక్షణ పద్ధతులు",
                advisoryTitle = "భద్రత & స్ప్రే సూచనలు",
                advisory1 = "• సమయం: ప్రశాంత వాతావరణంలో ఉదయం 6:30–9:30 లేదా సాయంత్రం 4:30–6:30. మధ్యాహ్నం స్ప్రే చేయవద్దు.",
                advisory2 = "• భద్రత: గ్లోవ్స్ & మాస్క్ ధరించండి. కోతకు ముందు PHI సమయాన్ని పాటించండి.",
                advisory3 = "• కిసాన్ హెల్ప్‌లైన్: ఉచిత సలహా కోసం 1800-180-1551 (KVK) కి కాల్ చేయండి.",
                signatureLabel = "వ్యవసాయ అధికారి / KVK ధృవీకరణ",
                signatureSubLabel = "సంతకం & స్టాంప్",
                footerText = "ఫసల్ దృష్టి ద్వారా రూపొందించబడింది • KVK సలహా తీసుకోండి",
                pageText = "పేజీ 1 / 1",
                specimenCaption = "నమూనా ఫోటో",
                noPhotoLabel = "ఫోటో లేదు",
                digitalStampNote = "డిజిటల్ నివేదిక — పొలం సూచన కోసం"
            )
            "ta" -> PdfReportStrings(
                appSubtitle = "துல்லிய வேளாண் & பயிர் நோய் அறிக்கை",
                appSubDesc = "டிஜிட்டல் பரிந்துரை (Rx)",
                reportIdPrefix = "அறிக்கை",
                targetCropLabel = "பயிர்:",
                diagnosedConditionLabel = "கண்டறியப்பட்ட நோய் / நிலை",
                severityPrefix = "தீவிரம்",
                aiMatchPrefix = "AI பொருத்தம்",
                verifiedText = "சரிபார்க்கப்பட்டது · கிளவுட் AI",
                verifiedNote = "ஸ்மார்ட் ஆட்டோ-ஃபெயில்ஓவர்",
                unverifiedText = "ஆன்-டிவைஸ் ஸ்கேன்",
                symptomsTitle = "கண்ட அறிகுறிகள்",
                chemicalTitle = "ரசாயன தெளிப்பு பரிந்துரை (Rx)",
                chemicalSubtitle = "இதை உங்கள் அருகிலுள்ள வேளாண் கடையில் காண்பிக்கவும்",
                organicTitle = "இயற்கை தீர்வு & வயல் சுகாதாரம்",
                organicSubtitle = "உயிரி பூஞ்சாணக் கொல்லிகள் & இயற்கை பராமரிப்பு",
                advisoryTitle = "பாதுகாப்பு & தெளிப்பு அறிவுரை",
                advisory1 = "• நேரம்: காலை 6:30–9:30 அல்லது மாலை 4:30–6:30. கடும் வெயிலில் தெளிக்க வேண்டாம்.",
                advisory2 = "• பாதுகாப்பு: கையுறை & முகக்கவசம் அணியவும். அறுவடைக்கு முன் PHI காலம் காக்கவும்.",
                advisory3 = "• கிசான் உதவி: இலவச ஆலோசனைக்கு 1800-180-1551 (KVK) அழைக்கவும்.",
                signatureLabel = "வேளாண் அதிகாரி / KVK சரிபார்ப்பு",
                signatureSubLabel = "கையொப்பம் & முத்திரை",
                footerText = "ஃபசல் திருஷ்டி உருவாக்கியது • KVK ஆலோசனை பெறவும்",
                pageText = "பக்கம் 1 / 1",
                specimenCaption = "மாதிரி படம்",
                noPhotoLabel = "படம் இல்லை",
                digitalStampNote = "டிஜிட்டல் அறிக்கை — வயல் குறிப்புக்கு"
            )
            "gu" -> PdfReportStrings(
                appSubtitle = "સચોટ કૃષિ અને પાક રોગ અહેવાલ",
                appSubDesc = "ડિજિટલ પ્રિસ્ક્રિપ્શન (Rx)",
                reportIdPrefix = "રિપોર્ટ",
                targetCropLabel = "પાક:",
                diagnosedConditionLabel = "ઓળખાયેલ રોગ / સ્થિતિ",
                severityPrefix = "તીવ્રતા",
                aiMatchPrefix = "AI મેચ",
                verifiedText = "ચકાસાયેલ · ક્લાઉડ AI",
                verifiedNote = "સ્માર્ટ ઓટો-ફેઇલઓવર",
                unverifiedText = "ઓન-ડિવાઇસ સ્કેન",
                symptomsTitle = "જોવા મળેલા લક્ષણો",
                chemicalTitle = "રાસાયણિક સ્પ્રે પ્રિસ્ક્રિપ્શન (Rx)",
                chemicalSubtitle = "આ ફોર્મ્યુલા તમારી નજીકની કૃષિ દુકાનમાં બતાવો",
                organicTitle = "જૈવિક ઉપાય અને ખેતર સ્વચ્છતા",
                organicSubtitle = "બાયો-ફંગિસાઇડ અને કુદરતી સંભાળ",
                advisoryTitle = "સુરક્ષા અને છંટકાવ સલાહ",
                advisory1 = "• સમય: સવારે 6:30–9:30 અથવા સાંજે 4:30–6:30. તડકામાં છંટકાવ ન કરો.",
                advisory2 = "• સુરક્ષા: મોજા અને માસ્ક પહેરો. લણણી પહેલાં PHI સમય જાળવો.",
                advisory3 = "• કિસાન હેલ્પલાઇન: મફત સલાહ માટે 1800-180-1551 (KVK) પર કોલ કરો.",
                signatureLabel = "કૃષિ અધિકારી / KVK ચકાસણી",
                signatureSubLabel = "સહી અને સિક્કો",
                footerText = "ફસલ દૃષ્ટિ દ્વારા નિર્મિત • ઉપયોગ પહેલાં KVK ની સલાહ લો",
                pageText = "પાન 1 / 1",
                specimenCaption = "નમૂના ફોટો",
                noPhotoLabel = "ફોટો નથી",
                digitalStampNote = "ડિજિટલ રિપોર્ટ — ખેતર સંદર્ભ માટે માન્ય"
            )
            "kn" -> PdfReportStrings(
                appSubtitle = "ನಿಖರ ಕೃಷಿ ಮತ್ತು ಬೆಳೆ ರೋಗ ವರದಿ",
                appSubDesc = "ಡಿಜಿಟಲ್ ಪ್ರಿಸ್ಕ್ರಿಪ್ಷನ್ (Rx)",
                reportIdPrefix = "ವರದಿ",
                targetCropLabel = "ಬೆಳೆ:",
                diagnosedConditionLabel = "ಗುರುತಿಸಲಾದ ರೋಗ / ಸ್ಥಿತಿ",
                severityPrefix = "ತೀವ್ರತೆ",
                aiMatchPrefix = "AI ಹೊಂದಾಣಿಕೆ",
                verifiedText = "ಪರಿಶೀಲಿಸಲಾಗಿದೆ · ಕ್ಲೌಡ್ AI",
                verifiedNote = "ಸ್ಮಾರ್ಟ್ ಆಟೋ-ಫೇಲ್‌ಓವರ್",
                unverifiedText = "ಆನ್-ಡಿವೈಸ್ ಸ್ಕ್ಯಾನ್",
                symptomsTitle = "ಕಂಡುಬಂದ ಲಕ್ಷಣಗಳು",
                chemicalTitle = "ರಾಸಾಯನಿಕ ಸಿಂಪಡಣೆ ಪ್ರಿಸ್ಕ್ರಿಪ್ಷನ್ (Rx)",
                chemicalSubtitle = "ಇದನ್ನು ನಿಮ್ಮ ಹತ್ತಿರದ ಕೃಷಿ ಕೇಂದ್ರದಲ್ಲಿ ತೋರಿಸಿ",
                organicTitle = "ಸಾವಯವ ಪರಿಹಾರ ಮತ್ತು ಹೊಲದ ಸ್ವಚ್ಛತೆ",
                organicSubtitle = "ಜೈವಿಕ ಶಿಲೀಂಧ್ರನಾಶಕಗಳು ಮತ್ತು ನೈಸರ್ಗಿಕ ಆರೈಕೆ",
                advisoryTitle = "ಸುರಕ್ಷತೆ ಮತ್ತು ಸಿಂಪಡಣೆ ಸಲಹೆ",
                advisory1 = "• ಸಮಯ: ಬೆಳಿಗ್ಗೆ 6:30–9:30 ಅಥವಾ ಸಂಜೆ 4:30–6:30. ಬಿರು ಬಿಸಿಲಿನಲ್ಲಿ ಸಿಂಪಡಿಸಬೇಡಿ.",
                advisory2 = "• ಸುರಕ್ಷತೆ: ಕೈಗವಸು ಮತ್ತು ಮಾಸ್ಕ್ ಧರಿಸಿ. ಕೊಯ್ಲಿಗೆ ಮುನ್ನ PHI ಅವಧಿ ಪಾಲಿಸಿ.",
                advisory3 = "• ಕಿಸಾನ್ ಸಹಾಯವಾಣಿ: ಉಚಿತ ಸಲಹೆಗಾಗಿ 1800-180-1551 (KVK) ಕರೆ ಮಾಡಿ.",
                signatureLabel = "ಕೃಷಿ ಅಧಿಕಾರಿ / KVK ಪರಿಶೀಲನೆ",
                signatureSubLabel = "ಸಹಿ ಮತ್ತು ಮುದ್ರೆ",
                footerText = "ಫಸಲ್ ದೃಷ್ಟಿ ರಚಿಸಿದ ವರದಿ • ಬಳಕೆಗೂ ಮುನ್ನ KVK ಸಲಹೆ ಪಡೆಯಿರಿ",
                pageText = "ಪುಟ 1 / 1",
                specimenCaption = "ಮಾದರಿ ಫೋಟೋ",
                noPhotoLabel = "ಫೋಟೋ ಇಲ್ಲ",
                digitalStampNote = "ಡಿಜಿಟಲ್ ವರದಿ — ಹೊಲದ ಉಲ್ಲೇಖಕ್ಕೆ ಮಾನ್ಯ"
            )
            "or" -> PdfReportStrings(
                appSubtitle = "ସଠିକ୍ କୃଷି ଓ ଫସଲ ରୋଗ ରିପୋର୍ଟ",
                appSubDesc = "ଡିଜିଟାଲ୍ ପ୍ରେସକ୍ରିପ୍ସନ୍ (Rx)",
                reportIdPrefix = "ରିପୋର୍ଟ",
                targetCropLabel = "ଫସଲ:",
                diagnosedConditionLabel = "ଚିହ୍ନଟ ହୋଇଥିବା ରୋଗ / ସ୍ଥିତି",
                severityPrefix = "ତୀବ୍ରତା",
                aiMatchPrefix = "AI ମେଳ",
                verifiedText = "ଯାଞ୍ଚକୃତ · କ୍ଲାଉଡ୍ AI",
                verifiedNote = "ସ୍ମାର୍ଟ ଅଟୋ-ଫେଲଓଭର",
                unverifiedText = "ଅନ୍-ଡିଭାଇସ୍ ସ୍କାନ୍",
                symptomsTitle = "ଦେଖାଯାଇଥିବା ଲକ୍ଷଣ",
                chemicalTitle = "ରାସାୟନିକ ସ୍ପ୍ରେ ପ୍ରେସକ୍ରିପ୍ସନ୍ (Rx)",
                chemicalSubtitle = "ଏହି ଫର୍ମୁଲା ଆପଣଙ୍କ ନିକଟତମ କୃଷି ଦୋକାନରେ ଦେଖାନ୍ତୁ",
                organicTitle = "ଜୈବିକ ପ୍ରତିକାର ଓ କ୍ଷେତ ପରିଷ୍କାର",
                organicSubtitle = "ଜୈବିକ କବକନାଶକ ଓ ପ୍ରାକୃତିକ ଯତ୍ନ",
                advisoryTitle = "ସୁରକ୍ଷା ଓ ସ୍ପ୍ରେ ପରାମର୍ଶ",
                advisory1 = "• ସମୟ: ସକାଳ 6:30–9:30 ବା ସନ୍ଧ୍ୟା 4:30–6:30। ପ୍ରଖର ଖରାରେ ସ୍ପ୍ରେ କରନ୍ତୁ ନାହିଁ।",
                advisory2 = "• ସୁରକ୍ଷା: ଗ୍ଲୋଭସ୍ ଓ ମାସ୍କ ପିନ୍ଧନ୍ତୁ। ଅମଳ ପୂର୍ବରୁ PHI ସମୟ ପାଳନ କରନ୍ତୁ।",
                advisory3 = "• କିଷାନ ହେଲ୍ପଲାଇନ୍: ମାଗଣା ପରାମର୍ଶ ପାଇଁ 1800-180-1551 (KVK) କଲ୍ କରନ୍ତୁ।",
                signatureLabel = "କୃଷି ଅଧିକାରୀ / KVK ଯାଞ୍ଚ",
                signatureSubLabel = "ସ୍ୱାକ୍ଷର ଓ ମୋହର",
                footerText = "ଫସଲ ଦୃଷ୍ଟି ଦ୍ୱାରା ନିର୍ମିତ • ବ୍ୟବହାର ପୂର୍ବରୁ KVK ପରାମର୍ଶ ନିଅନ୍ତୁ",
                pageText = "ପୃଷ୍ଠା 1 / 1",
                specimenCaption = "ନମୁନା ଫଟୋ",
                noPhotoLabel = "ଫଟୋ ନାହିଁ",
                digitalStampNote = "ଡିଜିଟାଲ୍ ରିପୋର୍ଟ — କ୍ଷେତ ସନ୍ଦର୍ଭ ପାଇଁ ବୈଧ"
            )
            else -> PdfReportStrings(
                appSubtitle = "Precision Agronomy & Crop Pathology Report",
                appSubDesc = "Digital Prescription (Rx)",
                reportIdPrefix = "REPORT",
                targetCropLabel = "CROP:",
                diagnosedConditionLabel = "DIAGNOSED CONDITION",
                severityPrefix = "SEV",
                aiMatchPrefix = "AI Match",
                verifiedText = "Verified · Cloud AI",
                verifiedNote = "Smart auto-failover across Gemini, Groq, Cloudflare & NVIDIA",
                unverifiedText = "On-Device Quick Scan",
                symptomsTitle = "OBSERVED SYMPTOMS",
                chemicalTitle = "CHEMICAL TREATMENT (Rx)",
                chemicalSubtitle = "Show this formulation & active salt to your certified Krishi Kendra / Agri Shop",
                organicTitle = "ORGANIC REMEDIES & FIELD SANITATION",
                organicSubtitle = "Bio-fungicides, natural resistance boosters & cultural farm practices",
                advisoryTitle = "SAFETY & APPLICATION ADVISORY",
                advisory1 = "• Ideal Spray Window: 6:30–9:30 AM or 4:30–6:30 PM in calm wind (<10 km/h). Avoid midday sun.",
                advisory2 = "• Operator Safety: Wear gloves & mask. Follow recommended Pre-Harvest Interval (PHI) before harvest.",
                advisory3 = "• Kisan Helpline: Dial toll-free 1800-180-1551 (KVK / ICAR) for free agronomist guidance.",
                signatureLabel = "Agri Officer / KVK Verification",
                signatureSubLabel = "Signature & Official Stamp",
                footerText = "Generated by Fasal Drishti • Consult KVK before chemical application",
                pageText = "Page 1 of 1"
            )
        }
    }

    fun sharePrescription(context: Context, pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Fasal Drishti Crop Diagnosis & Spray Prescription")
            putExtra(Intent.EXTRA_TEXT, "Fasal Drishti Crop Prescription Report. Attached is the dosage, organic care, and application schedule.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Prescription via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun splitIntoBullets(rawText: String): List<String> {
        val lines = rawText.split("\n")
        val items = mutableListOf<String>()

        for (line in lines) {
            val cleanLine = line.trim()
            if (cleanLine.isBlank()) continue
            val parts = cleanLine.split(Regex("(?<=\\S)\\s*[•✓*\\-]\\s+"))
            for (part in parts) {
                var s = part.trim()
                while (s.isNotEmpty() && (s.startsWith("•") || s.startsWith("✓") || s.startsWith("-") || s.startsWith("*"))) {
                    s = s.substring(1).trim()
                }
                if (s.isNotBlank() && !s.equals("[ORGANIC]", ignoreCase = true)) {
                    items.add(s)
                }
            }
        }
        return items
    }

    private fun loadSpecimenBitmap(context: Context, imageUrl: String): Bitmap? {
        return when {
            imageUrl.startsWith("http://", ignoreCase = true) ||
                imageUrl.startsWith("https://", ignoreCase = true) -> {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 8000
                        doInput = true
                        instanceFollowRedirects = true
                    }
                    val bytes = conn.inputStream.use { it.readBytes() }
                    decodeSampledByteArray(bytes, 300)
                } finally {
                    conn?.disconnect()
                }
            }
            imageUrl.startsWith("content://", ignoreCase = true) -> {
                val uri = Uri.parse(imageUrl)
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return null
                decodeSampledByteArray(bytes, 300)
            }
            else -> {
                val cleanPath = imageUrl.removePrefix("file://")
                val imgFile = File(cleanPath)
                if (!imgFile.exists()) return null
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(imgFile.absolutePath, boundsOpts)
                var sampleSize = 1
                while (boundsOpts.outWidth / (sampleSize * 2) >= 240) {
                    sampleSize *= 2
                }
                BitmapFactory.decodeFile(
                    imgFile.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize }
                )
            }
        }
    }

    private fun decodeSampledByteArray(bytes: ByteArray, minWidth: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        var sampleSize = 1
        while (boundsOpts.outWidth / (sampleSize * 2) >= minWidth) {
            sampleSize *= 2
        }
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        )
    }

    private fun wrapSimple(text: String, maxWidth: Float, paint: Paint): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = ""

        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(testLine) <= maxWidth) {
                currentLine = testLine
            } else {
                if (currentLine.isNotEmpty()) lines.add(currentLine)
                currentLine = word
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)
        return lines
    }
}
