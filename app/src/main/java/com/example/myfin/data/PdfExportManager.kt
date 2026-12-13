package com.example.myfin.data

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

object PdfExportManager {

    private fun safeAmount(value: Double): Double = if (value.isFinite()) value else 0.0

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String =
        TextUtils.ellipsize(text, TextPaint(paint), maxWidth.coerceAtLeast(24f), TextUtils.TruncateAt.END).toString()

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        currencySymbol: String,
        timeRangeLabel: String,
        totalIncome: Double,
        totalExpenses: Double,
        netSurplus: Double,
        safeToSpend: Double,
        vaultMode: String = "3-VAULT"
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanIncome = safeAmount(totalIncome)
        val cleanExpenses = safeAmount(totalExpenses)
        val cleanSurplus = safeAmount(netSurplus)
        val cleanSafeToSpend = safeAmount(safeToSpend)

        val pdfDocument = PdfDocument()
        try {
            // Standard A4 dimensions: 595 x 842 points
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            // Royal Violet & Cool Slate Design Tokens
            val colorPrimary = Color.parseColor("#6631DB")      // Primary600
            val colorPrimaryDark = Color.parseColor("#491AB1")  // Primary700
            val colorPrimaryTint = Color.parseColor("#EDE4FE")  // Primary50
            val colorPrimaryBorder = Color.parseColor("#D0BCFC")// Primary100
            val colorTextDark = Color.parseColor("#0F172A")     // Neutral900
            val colorTextMuted = Color.parseColor("#64748B")    // Neutral500
            val colorBorder = Color.parseColor("#E2E8F0")       // Neutral200
            val colorRowDivider = Color.parseColor("#F1F5F9")   // Neutral100
            val colorCardBg = Color.parseColor("#F8FAFC")       // Neutral50
            val colorGreen = Color.parseColor("#1E9E5A")        // Success500
            val colorGreenDark = Color.parseColor("#146B3C")    // Success700
            val colorRed = Color.parseColor("#E03131")          // Error500
            val colorRedDark = Color.parseColor("#B71C1C")      // Error700

            // Common Paints
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f
                color = colorBorder
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }

            val marginStart = 42f
            val marginEnd = 553f
            val contentWidth = marginEnd - marginStart // 511 pt

            // ================================================================
            // 1. TOP BRAND ACCENT BAR
            // ================================================================
            fillPaint.color = colorPrimary
            canvas.drawRect(0f, 0f, 595f, 6f, fillPaint)

            // ================================================================
            // 2. HEADER: BRAND & DOCUMENT METADATA
            // ================================================================
            var y = 46f

            // Logo Badge ("MF")
            val logoRect = RectF(marginStart, y, marginStart + 36f, y + 36f)
            fillPaint.color = colorPrimary
            canvas.drawRoundRect(logoRect, 8f, 8f, fillPaint)

            textPaint.color = Color.WHITE
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 15f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("MF", logoRect.centerX(), logoRect.centerY() + 5.5f, textPaint)

            // Brand Titles
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = colorTextDark
            textPaint.textSize = 18f
            val brandX = marginStart + 46f
            canvas.drawText("MyFin", brandX, y + 16f, textPaint)
            val brandWidth = textPaint.measureText("MyFin")

            val isSimpleMode = vaultMode.equals("SIMPLE", ignoreCase = true)
            val badgeLabel = "VAULT"
            textPaint.textSize = 8.5f
            textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            val badgeTextWidth = textPaint.measureText(badgeLabel)
            val badgeLeft = brandX + brandWidth + 8f
            val vaultBadge = RectF(badgeLeft, y + 3f, badgeLeft + badgeTextWidth + 16f, y + 19f)
            fillPaint.color = colorPrimaryTint
            canvas.drawRoundRect(vaultBadge, 4f, 4f, fillPaint)
            strokePaint.color = colorPrimaryBorder
            canvas.drawRoundRect(vaultBadge, 4f, 4f, strokePaint)

            textPaint.color = colorPrimary
            canvas.drawText(badgeLabel, vaultBadge.left + 8f, vaultBadge.centerY() + 3f, textPaint)

            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 8.5f
            textPaint.color = colorTextMuted
            val subtitleText = if (isSimpleMode) "OFFLINE PERSONAL WEALTH LEDGER" else "OFFLINE 3-TIER WEALTH LEDGER"
            canvas.drawText(subtitleText, brandX, y + 30f, textPaint)

            // Right-aligned Document Label & Date
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 14f
            textPaint.color = colorPrimaryDark
            canvas.drawText("FINANCIAL STATEMENT", marginEnd, y + 14f, textPaint)

            val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textPaint.textSize = 8.5f
            textPaint.color = colorTextMuted
            val maxPeriodWidth = (marginEnd - (brandX + 185f)).coerceAtLeast(140f)
            val periodMeta = ellipsizeText("Period: $timeRangeLabel  •  Generated: $dateStr", textPaint, maxPeriodWidth)
            canvas.drawText(periodMeta, marginEnd, y + 28f, textPaint)

            // Divider Line
            y += 48f
            strokePaint.color = colorBorder
            canvas.drawLine(marginStart, y, marginEnd, y, strokePaint)

            // ================================================================
            // 3. EXECUTIVE KPI CARDS (2 x 2 GRID)
            // ================================================================
            y += 18f
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 11.5f
            textPaint.color = colorTextDark
            canvas.drawText("EXECUTIVE AUDIT SUMMARY", marginStart, y, textPaint)

            y += 12f
            val cardGap = 11f
            val cardWidth = (contentWidth - cardGap) / 2f
            val cardHeight = 64f

            val cards = listOf(
                Triple("TOTAL PERSONAL INFLOW", cleanIncome, colorGreen),
                Triple("LIFESTYLE EXPENSES", cleanExpenses, colorRed),
                Triple("NET CAPITAL RETAINED", cleanSurplus, if (cleanSurplus >= 0.0) colorPrimary else colorRed),
                Triple("SAFE-TO-SPEND RUNWAY", cleanSafeToSpend, colorPrimaryDark)
            )

            cards.forEachIndexed { index, (label, value, accentColor) ->
                val col = index % 2
                val row = index / 2
                val cX = marginStart + (col * (cardWidth + cardGap))
                val cY = y + (row * (cardHeight + cardGap))
                val cardRect = RectF(cX, cY, cX + cardWidth, cY + cardHeight)

                // Background & border
                fillPaint.color = colorCardBg
                canvas.drawRoundRect(cardRect, 10f, 10f, fillPaint)
                strokePaint.color = colorBorder
                canvas.drawRoundRect(cardRect, 10f, 10f, strokePaint)

                // Indicator pip
                fillPaint.color = accentColor
                canvas.drawCircle(cX + 14f, cY + 18f, 3.5f, fillPaint)

                // Card Title
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.textSize = 8.5f
                textPaint.color = colorTextMuted
                canvas.drawText(label, cX + 24f, cY + 21f, textPaint)

                // Card Value
                textPaint.textSize = 15f
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.color = if (value < 0.0) colorRedDark else colorTextDark
                val formattedVal = ellipsizeText(
                    CurrencyFormatter.format(value, currencySymbol, decimals = 2),
                    textPaint,
                    cardWidth - 28f
                )
                canvas.drawText(formattedVal, cX + 14f, cY + 46f, textPaint)
            }

            // ================================================================
            // 4. CASH FLOW HEALTH & SAVINGS RETENTION RATE
            // ================================================================
            y += (cardHeight * 2) + cardGap + 20f

            val savingsRate = if (cleanIncome > 0.0) {
                ((cleanSurplus / cleanIncome) * 100).toInt().coerceIn(-100, 100)
            } else if (cleanSurplus < 0.0) {
                -100
            } else {
                0
            }
            val isDeficit = cleanSurplus < 0.0

            val healthCardRect = RectF(marginStart, y, marginEnd, y + 48f)
            fillPaint.color = colorCardBg
            canvas.drawRoundRect(healthCardRect, 10f, 10f, fillPaint)
            strokePaint.color = colorBorder
            canvas.drawRoundRect(healthCardRect, 10f, 10f, strokePaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 9f
            textPaint.color = colorTextDark
            canvas.drawText("NET CAPITAL RETENTION RATE", marginStart + 16f, y + 19f, textPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.color = when {
                isDeficit -> colorRedDark
                savingsRate >= 20 -> colorGreenDark
                else -> colorPrimary
            }
            val retentionStatusText = when {
                isDeficit && cleanIncome > 0.0 -> "${abs(savingsRate)}% Net Deficit"
                isDeficit -> "Net Outflow Deficit"
                else -> "$savingsRate% of Inflow Retained"
            }
            canvas.drawText(retentionStatusText, marginEnd - 16f, y + 19f, textPaint)

            // Progress Bar Track
            val barY = y + 28f
            val barXStart = marginStart + 16f
            val barXEnd = marginEnd - 16f
            val barWidth = barXEnd - barXStart
            val barHeight = 6f

            fillPaint.color = colorBorder
            canvas.drawRoundRect(RectF(barXStart, barY, barXEnd, barY + barHeight), 3f, 3f, fillPaint)

            // Progress Bar Fill
            val fillWidth = if (!isDeficit && savingsRate > 0) {
                (barWidth * (savingsRate / 100f)).coerceIn(8f, barWidth)
            } else 0f
            if (fillWidth > 0f) {
                fillPaint.color = if (savingsRate >= 20) colorGreen else colorPrimary
                canvas.drawRoundRect(RectF(barXStart, barY, barXStart + fillWidth, barY + barHeight), 3f, 3f, fillPaint)
            }

            // ================================================================
            // 5. ITEMIZED BREAKDOWN TABLE
            // ================================================================
            y += 66f
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 11.5f
            textPaint.color = colorTextDark
            canvas.drawText("LEDGER BALANCE SUMMARY", marginStart, y, textPaint)

            y += 10f
            // Table Header Bar
            val tableHeaderRect = RectF(marginStart, y, marginEnd, y + 26f)
            fillPaint.color = colorPrimaryTint
            canvas.drawRoundRect(tableHeaderRect, 6f, 6f, fillPaint)
            strokePaint.color = colorPrimaryBorder
            canvas.drawRoundRect(tableHeaderRect, 6f, 6f, strokePaint)

            textPaint.textSize = 8.5f
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.color = colorPrimaryDark
            canvas.drawText("METRIC CLASSIFICATION", marginStart + 12f, y + 16f, textPaint)
            canvas.drawText("FLOW DIRECTION", marginStart + 220f, y + 16f, textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("RECORDED AMOUNT", marginEnd - 12f, y + 16f, textPaint)

            y += 26f

            data class TableRowItem(val title: String, val subtitle: String, val flow: String, val flowColor: Int, val amount: Double)
            val tableItems = listOf(
                TableRowItem("Personal Monthly Inflow", "Salary, professional & genuine income", "INFLOW (+)", colorGreenDark, cleanIncome),
                TableRowItem("Lifestyle Living Expenses", "Essential living, bills, EMI & discretionary spend", "OUTFLOW (-)", colorRedDark, cleanExpenses),
                TableRowItem("Net Capital Retained", "Net surplus available for investment & reserves", if (cleanSurplus >= 0.0) "SURPLUS (=)" else "DEFICIT (=)", if (cleanSurplus >= 0.0) colorPrimary else colorRedDark, cleanSurplus),
                TableRowItem("Safe-to-Spend Runway", "Ring-fenced liquid buffer above all bills & commitments", "RUNWAY", colorPrimaryDark, cleanSafeToSpend)
            )

            tableItems.forEachIndexed { idx, item ->
                val rowRect = RectF(marginStart, y, marginEnd, y + 36f)

                // Alternating row background
                if (idx % 2 == 1) {
                    fillPaint.color = colorCardBg
                    canvas.drawRect(rowRect, fillPaint)
                }

                // Divider line below row
                strokePaint.color = colorRowDivider
                canvas.drawLine(marginStart, y + 36f, marginEnd, y + 36f, strokePaint)

                // Title & Subtitle
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.textSize = 9.5f
                textPaint.color = colorTextDark
                canvas.drawText(ellipsizeText(item.title, textPaint, 200f), marginStart + 12f, y + 15f, textPaint)

                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textPaint.textSize = 8f
                textPaint.color = colorTextMuted
                canvas.drawText(ellipsizeText(item.subtitle, textPaint, 200f), marginStart + 12f, y + 27f, textPaint)

                // Flow Direction Pill
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.textSize = 8.5f
                textPaint.color = item.flowColor
                canvas.drawText(item.flow, marginStart + 220f, y + 20f, textPaint)

                // Amount (Right aligned)
                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.textSize = 10f
                textPaint.color = if (item.amount < 0.0) colorRedDark else colorTextDark
                val amtStr = ellipsizeText(
                    CurrencyFormatter.format(item.amount, currencySymbol, decimals = 2),
                    textPaint,
                    contentWidth - 315f
                )
                canvas.drawText(amtStr, marginEnd - 12f, y + 20f, textPaint)

                y += 36f
            }

            // ================================================================
            // 6. SECURITY & ARCHITECTURE ATTESTATION BOX
            // ================================================================
            y += 24f
            val sealRect = RectF(marginStart, y, marginEnd, y + 68f)
            fillPaint.color = colorPrimaryTint
            canvas.drawRoundRect(sealRect, 8f, 8f, fillPaint)
            strokePaint.color = colorPrimaryBorder
            canvas.drawRoundRect(sealRect, 8f, 8f, strokePaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 8.5f
            textPaint.color = colorPrimaryDark
            canvas.drawText("CRYPTOGRAPHIC AUDIT & PRIVACY ATTESTATION", marginStart + 14f, y + 18f, textPaint)

            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textPaint.textSize = 7.8f
            textPaint.color = colorTextDark
            val attestationWidth = contentWidth - 28f
            canvas.drawText(
                ellipsizeText("• Compiled offline from your device local database behind PIN/biometric vault lock.", textPaint, attestationWidth),
                marginStart + 14f,
                y + 32f,
                textPaint
            )
            canvas.drawText(
                ellipsizeText("• Zero telemetry, server transmission, or third-party sync. Figures reflect local ledger state at export.", textPaint, attestationWidth),
                marginStart + 14f,
                y + 44f,
                textPaint
            )
            val architectureSummary = if (isSimpleMode) {
                "• Verified by MyFin Offline Accounts Ledger engine (Unified Accounts & Runway Tracking)."
            } else {
                "• Verified by MyFin 3-Tier Wealth segregation engine (Operating • Commitments • Fortress)."
            }
            canvas.drawText(ellipsizeText(architectureSummary, textPaint, attestationWidth), marginStart + 14f, y + 56f, textPaint)

            // ================================================================
            // 7. FOOTER
            // ================================================================
            val footerY = 808f
            strokePaint.color = colorBorder
            canvas.drawLine(marginStart, footerY - 14f, marginEnd, footerY - 14f, strokePaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textPaint.textSize = 8f
            textPaint.color = colorTextMuted
            canvas.drawText("MyFin Vault • Confidential Personal Wealth Statement", marginStart, footerY, textPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("Page 1 of 1", marginEnd, footerY, textPaint)

            pdfDocument.finishPage(page)

            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                pdfDocument.writeTo(outputStream)
                outputStream.flush()
            } ?: return@withContext false

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            pdfDocument.close()
        }
    }

    /**
     * Generates a multi-page A4 Corporate Expense Reimbursement Packet (.pdf) containing the claim
     * summary cover, itemized expense table, and attached local receipt photo appendices.
     */
    suspend fun exportCorporateClaimPacket(
        context: Context,
        uri: Uri,
        claim: CorporateClaimEntity,
        items: List<TransactionEntity>,
        employeeName: String,
        employeeEmail: String,
        currencySymbol: String
    ): Boolean = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        try {
            val colorPrimary = Color.parseColor("#6631DB")
            val colorPrimaryDark = Color.parseColor("#491AB1")
            val colorPrimaryTint = Color.parseColor("#EDE4FE")
            val colorTextDark = Color.parseColor("#0F172A")
            val colorTextMuted = Color.parseColor("#64748B")
            val colorBorder = Color.parseColor("#E2E8F0")
            val colorCardBg = Color.parseColor("#F8FAFC")

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f
                color = colorBorder
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)

            val marginStart = 42f
            val marginEnd = 553f
            val contentWidth = marginEnd - marginStart
            val sortedItems = items.sortedBy { it.date }
            val totalAmount = sortedItems.sumOf { safeAmount(it.amount) }
            val receiptItems = sortedItems.filter { receiptExists(context, it.receiptUri) }

            var pageNumber = 1
            var currentPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            var canvas = currentPage.canvas

            fun drawHeader(isContinuation: Boolean) {
                fillPaint.color = colorPrimary
                canvas.drawRect(0f, 0f, 595f, 6f, fillPaint)
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.textSize = 15f
                textPaint.color = colorTextDark
                val heading = if (isContinuation) "${claim.title} (Continued)" else "CORPORATE REIMBURSEMENT CLAIM"
                canvas.drawText(ellipsizeText(heading, textPaint, contentWidth - 110f), marginStart, 42f, textPaint)

                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.textSize = 8.5f
                textPaint.color = colorPrimaryDark
                canvas.drawText("STATUS: ${claim.status}", marginEnd, 42f, textPaint)
                strokePaint.color = colorBorder
                canvas.drawLine(marginStart, 54f, marginEnd, 54f, strokePaint)
            }

            fun drawFooter() {
                strokePaint.color = colorBorder
                canvas.drawLine(marginStart, 796f, marginEnd, 796f, strokePaint)
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textPaint.textSize = 8f
                textPaint.color = colorTextMuted
                canvas.drawText("Generated Offline • MyFin Vault HR Claim Packet", marginStart, 812f, textPaint)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("Page $pageNumber", marginEnd, 812f, textPaint)
            }

            drawHeader(isContinuation = false)
            var y = 72f

            // Claim Summary Card
            val summaryBox = RectF(marginStart, y, marginEnd, y + 86f)
            fillPaint.color = colorPrimaryTint
            canvas.drawRoundRect(summaryBox, 8f, 8f, fillPaint)
            strokePaint.color = colorBorder
            canvas.drawRoundRect(summaryBox, 8f, 8f, strokePaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 13f
            textPaint.color = colorTextDark
            canvas.drawText(ellipsizeText(claim.title, textPaint, 320f), marginStart + 14f, y + 24f, textPaint)

            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textPaint.textSize = 8.8f
            textPaint.color = colorTextMuted
            val claimantMeta = buildString {
                append(employeeName.ifBlank { "Vault Owner" })
                if (employeeEmail.isNotBlank()) append(" • $employeeEmail")
                if (claim.tripCode.isNotBlank()) append(" • Ref: ${claim.tripCode}")
            }
            canvas.drawText(ellipsizeText(claimantMeta, textPaint, 320f), marginStart + 14f, y + 42f, textPaint)
            canvas.drawText("Items: ${sortedItems.size} • Receipts Attached: ${receiptItems.size}", marginStart + 14f, y + 58f, textPaint)
            if (claim.notes.isNotBlank()) {
                canvas.drawText(ellipsizeText("Note: ${claim.notes}", textPaint, 480f), marginStart + 14f, y + 74f, textPaint)
            }

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 16f
            textPaint.color = colorPrimaryDark
            canvas.drawText(CurrencyFormatter.format(totalAmount, currencySymbol, decimals = 2), marginEnd - 14f, y + 36f, textPaint)

            y += 104f

            fun drawTableHeader() {
                fillPaint.color = colorCardBg
                canvas.drawRect(marginStart, y, marginEnd, y + 24f, fillPaint)
                strokePaint.color = colorBorder
                canvas.drawLine(marginStart, y + 24f, marginEnd, y + 24f, strokePaint)
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.textSize = 8.2f
                textPaint.color = colorTextMuted
                textPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("DATE", marginStart + 8f, y + 16f, textPaint)
                canvas.drawText("EXPENSE & CATEGORY", marginStart + 86f, y + 16f, textPaint)
                canvas.drawText("RECEIPT", marginStart + 330f, y + 16f, textPaint)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("AMOUNT", marginEnd - 8f, y + 16f, textPaint)
                y += 24f
            }

            drawTableHeader()

            sortedItems.forEachIndexed { idx, tx ->
                if (y > 748f) {
                    drawFooter()
                    pdfDocument.finishPage(currentPage)
                    pageNumber++
                    currentPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                    canvas = currentPage.canvas
                    drawHeader(isContinuation = true)
                    y = 70f
                    drawTableHeader()
                }

                if (idx % 2 == 1) {
                    fillPaint.color = colorCardBg
                    canvas.drawRect(marginStart, y, marginEnd, y + 28f, fillPaint)
                }
                strokePaint.color = colorBorder
                canvas.drawLine(marginStart, y + 28f, marginEnd, y + 28f, strokePaint)

                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textPaint.textSize = 8.5f
                textPaint.color = colorTextDark
                canvas.drawText(dateFmt.format(Date(tx.date)), marginStart + 8f, y + 18f, textPaint)

                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val desc = tx.title.ifBlank { tx.subcategory } + " (${tx.subcategory})"
                canvas.drawText(ellipsizeText(desc, textPaint, 232f), marginStart + 86f, y + 18f, textPaint)

                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                val hasReceipt = receiptExists(context, tx.receiptUri)
                textPaint.color = if (hasReceipt) colorPrimaryDark else colorTextMuted
                canvas.drawText(if (hasReceipt) "Attached" else "—", marginStart + 330f, y + 18f, textPaint)

                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.color = colorTextDark
                canvas.drawText(
                    ellipsizeText(CurrencyFormatter.format(safeAmount(tx.amount), currencySymbol), textPaint, 110f),
                    marginEnd - 8f,
                    y + 18f,
                    textPaint
                )
                y += 28f
            }

            drawFooter()
            pdfDocument.finishPage(currentPage)

            // Appendix pages with downsampled offline receipt images
            receiptItems.forEachIndexed { idx, tx ->
                val bmp = decodeScaledBitmap(context, tx.receiptUri!!, 900, 1200)
                if (bmp != null) {
                    try {
                        pageNumber++
                        val rcPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                        val rcCanvas = rcPage.canvas
                        currentPage = rcPage
                        canvas = rcCanvas
                        drawHeader(isContinuation = true)

                        textPaint.textAlign = Paint.Align.LEFT
                        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textPaint.textSize = 10f
                        textPaint.color = colorTextDark
                        val caption = "Receipt #${idx + 1}: ${tx.title.ifBlank { tx.subcategory }} • ${dateFmt.format(Date(tx.date))} • ${CurrencyFormatter.format(safeAmount(tx.amount), currencySymbol)}"
                        rcCanvas.drawText(ellipsizeText(caption, textPaint, contentWidth), marginStart, 76f, textPaint)

                        val availW = contentWidth
                        val availH = 690f
                        val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat(), 1f)
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val left = marginStart + (availW - drawW) / 2f
                        val destRect = RectF(left, 92f, left + drawW, 92f + drawH)
                        rcCanvas.drawBitmap(bmp, null, destRect, null)

                        drawFooter()
                        pdfDocument.finishPage(rcPage)
                    } finally {
                        bmp.recycle()
                    }
                }
            }

            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                pdfDocument.writeTo(outputStream)
                outputStream.flush()
            } ?: return@withContext false

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            pdfDocument.close()
        }
    }

    private fun openReceiptStream(context: Context, rawUri: String): java.io.InputStream? {
        val clean = rawUri.trim()
        if (clean.isBlank()) return null
        return when {
            clean.startsWith("content://", ignoreCase = true) -> {
                runCatching { context.contentResolver.openInputStream(Uri.parse(clean)) }.getOrNull()
            }
            clean.startsWith("file://", ignoreCase = true) -> {
                val path = Uri.parse(clean).path ?: return null
                File(path).takeIf { it.exists() }?.inputStream()
            }
            else -> {
                File(clean).takeIf { it.exists() }?.inputStream()
                    ?: runCatching { context.contentResolver.openInputStream(Uri.parse(clean)) }.getOrNull()
            }
        }
    }

    private fun receiptExists(context: Context, rawUri: String?): Boolean {
        if (rawUri.isNullOrBlank()) return false
        return runCatching {
            openReceiptStream(context, rawUri)?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun decodeScaledBitmap(context: Context, rawUri: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openReceiptStream(context, rawUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

            var inSample = 1
            if (opts.outHeight > reqHeight || opts.outWidth > reqWidth) {
                val halfH = opts.outHeight / 2
                val halfW = opts.outWidth / 2
                while ((halfH / inSample) >= reqHeight && (halfW / inSample) >= reqWidth) {
                    inSample *= 2
                }
            }
            BitmapFactory.Options().apply { inSampleSize = inSample }.let { decodeOpts ->
                openReceiptStream(context, rawUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
