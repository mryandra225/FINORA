package com.example.finora.data.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.repository.NetWorthSummary
import com.example.finora.data.repository.PeriodSummary
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Generates multi-page A4 financial PDF reports locally using Android PdfDocument.
 * Includes FINORA header, report title, period, creation timestamp, summary cards,
 * transaction table, totals, and page numbers.
 */
object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    private val dateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")
    private val shortDateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun generateReportPdf(
        reportTitle: String,
        periodLabel: String,
        summary: PeriodSummary,
        netWorth: NetWorthSummary,
        transactions: List<TransactionEntity>,
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>
    ): ByteArray {
        val walletNames = wallets.associate { it.id to it.name }
        val categoryNames = categories.associate { it.id to it.name }

        val pdf = PdfDocument()
        val headerBgPaint = Paint().apply { color = Color.parseColor("#064E3B") }
        val lightBoxPaint = Paint().apply { color = Color.parseColor("#F1F5F4") }
        val zebraPaint = Paint().apply { color = Color.parseColor("#F8FAFA") }
        val linePaint = Paint().apply { color = Color.parseColor("#CBD5D1"); strokeWidth = 1f }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 18f; isFakeBoldText = true
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5"); textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1F1C"); textSize = 12f; isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B"); textSize = 8.5f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1F1C"); textSize = 8.5f; isFakeBoldText = true
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B"); textSize = 8f
        }
        val incomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#047857"); textSize = 8.5f; isFakeBoldText = true
        }
        val expensePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BE123C"); textSize = 8.5f; isFakeBoldText = true
        }

        val generatedAt = Instant.ofEpochMilli(System.currentTimeMillis())
            .atZone(ZoneId.systemDefault()).format(dateFmt)

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        // Top Banner
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 88f, headerBgPaint)
        canvas.drawText("FINORA", MARGIN, 36f, titlePaint)
        canvas.drawText("Personal & Business Finance — 100% Offline", MARGIN, 52f, subHeaderPaint)
        canvas.drawText(reportTitle, MARGIN, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 12f; isFakeBoldText = true
        })

        val rightMeta = "Periode: $periodLabel"
        val rightDate = "Dibuat: $generatedAt"
        canvas.drawText(rightMeta, PAGE_WIDTH - MARGIN - subHeaderPaint.measureText(rightMeta), 38f, subHeaderPaint)
        canvas.drawText(rightDate, PAGE_WIDTH - MARGIN - subHeaderPaint.measureText(rightDate), 54f, subHeaderPaint)

        var y = 108f

        // Summary Grid Box
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 76f, 8f, 8f, lightBoxPaint)
        canvas.drawText("RINGKASAN KEUANGAN", MARGIN + 12f, y + 18f, sectionPaint)

        val colW = (PAGE_WIDTH - MARGIN * 2 - 24f) / 3f
        drawMetric(canvas, MARGIN + 12f, y + 36f, "Total Pemasukan", formatRp(summary.totalIncome), mutedPaint, incomePaint)
        drawMetric(canvas, MARGIN + 12f + colW, y + 36f, "Total Pengeluaran", formatRp(summary.totalExpense), mutedPaint, expensePaint)
        drawMetric(canvas, MARGIN + 12f + colW * 2, y + 36f, "Selisih / Arus Kas", formatRp(summary.netCashFlow), mutedPaint, boldBodyPaint)

        drawMetric(canvas, MARGIN + 12f, y + 60f, "Total Kas Dompet", formatRp(netWorth.totalWalletCash), mutedPaint, bodyPaint)
        drawMetric(canvas, MARGIN + 12f + colW, y + 60f, "Aset + Tabungan", formatRp(netWorth.totalAssets + netWorth.totalSavings), mutedPaint, bodyPaint)
        drawMetric(canvas, MARGIN + 12f + colW * 2, y + 60f, "Kekayaan Bersih", formatRp(netWorth.netWorth), mutedPaint, incomePaint)

        y += 96f

        // Transaction Table Header
        canvas.drawText("RINCIAN TRANSAKSI (${transactions.size} item)", MARGIN, y, sectionPaint)
        y += 10f

        fun drawTableHeader() {
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, headerBgPaint)
            val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8f; isFakeBoldText = true }
            canvas.drawText("TANGGAL", MARGIN + 6f, y + 13f, hp)
            canvas.drawText("JUDUL", MARGIN + 68f, y + 13f, hp)
            canvas.drawText("JENIS / LINGKUP", MARGIN + 225f, y + 13f, hp)
            canvas.drawText("DOMPET", MARGIN + 335f, y + 13f, hp)
            canvas.drawText("NOMINAL", PAGE_WIDTH - MARGIN - 6f - hp.measureText("NOMINAL"), y + 13f, hp)
            y += 20f
        }

        drawTableHeader()

        if (transactions.isEmpty()) {
            canvas.drawText("Belum ada transaksi pada periode ini.", MARGIN + 8f, y + 18f, mutedPaint)
            y += 28f
        } else {
            transactions.forEachIndexed { idx, tx ->
                if (y > PAGE_HEIGHT - 64f) {
                    drawFooter(canvas, pageNum, mutedPaint, linePaint)
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = MARGIN
                    drawTableHeader()
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18f, zebraPaint)
                }
                val dateText = Instant.ofEpochMilli(tx.occurredAt).atZone(ZoneId.systemDefault()).format(shortDateFmt)
                val catText = tx.categoryId?.let { categoryNames[it] } ?: TransactionType.label(tx.type)
                val titleText = truncate(tx.title, 28)
                val metaText = truncate("${TransactionType.label(tx.type)} · ${FinanceScope.label(tx.scope)}", 22)
                val walletText = truncate(walletNames[tx.walletId] ?: "-", 16)
                val amountStr = formatRp(tx.amount)
                val amtPaint = when (tx.type) {
                    TransactionType.INCOME, TransactionType.RECEIVABLE_INTEREST_INCOME -> incomePaint
                    TransactionType.EXPENSE, TransactionType.DEBT_INTEREST_FEE -> expensePaint
                    else -> bodyPaint
                }

                canvas.drawText(dateText, MARGIN + 6f, y + 12f, bodyPaint)
                canvas.drawText(titleText, MARGIN + 68f, y + 12f, boldBodyPaint)
                canvas.drawText(metaText.ifBlank { catText }, MARGIN + 225f, y + 12f, mutedPaint)
                canvas.drawText(walletText, MARGIN + 335f, y + 12f, bodyPaint)
                canvas.drawText(amountStr, PAGE_WIDTH - MARGIN - 6f - amtPaint.measureText(amountStr), y + 12f, amtPaint)
                y += 18f
            }
        }

        // Totals Row
        canvas.drawLine(MARGIN, y + 2f, PAGE_WIDTH - MARGIN, y + 2f, linePaint)
        y += 18f
        if (y > PAGE_HEIGHT - 50f) {
            drawFooter(canvas, pageNum, mutedPaint, linePaint)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN + 16f
        }
        canvas.drawText("TOTAL PEMASUKAN: ${formatRp(summary.totalIncome)}", MARGIN + 6f, y, incomePaint)
        canvas.drawText("TOTAL PENGELUARAN: ${formatRp(summary.totalExpense)}", MARGIN + 190f, y, expensePaint)
        val netText = "SELISIH: ${formatRp(summary.netCashFlow)}"
        canvas.drawText(netText, PAGE_WIDTH - MARGIN - 6f - boldBodyPaint.measureText(netText), y, boldBodyPaint)

        drawFooter(canvas, pageNum, mutedPaint, linePaint)
        pdf.finishPage(page)

        val baos = ByteArrayOutputStream()
        pdf.writeTo(baos)
        pdf.close()
        return baos.toByteArray()
    }

    private fun drawMetric(
        canvas: android.graphics.Canvas,
        x: Float,
        y: Float,
        label: String,
        value: String,
        labelPaint: Paint,
        valPaint: Paint
    ) {
        canvas.drawText(label, x, y, labelPaint)
        canvas.drawText(value, x, y + 12f, valPaint)
    }

    private fun drawFooter(canvas: android.graphics.Canvas, pageNum: Int, muted: Paint, line: Paint) {
        val fy = PAGE_HEIGHT - 28f
        canvas.drawLine(MARGIN, fy - 10f, PAGE_WIDTH - MARGIN, fy - 10f, line)
        canvas.drawText("Dibuat secara lokal oleh FINORA (Tanpa Server / Offline)", MARGIN, fy, muted)
        val pText = "Halaman $pageNum"
        canvas.drawText(pText, PAGE_WIDTH - MARGIN - muted.measureText(pText), fy, muted)
    }

    private fun truncate(text: String, max: Int): String =
        if (text.length <= max) text else text.take(max - 1) + "…"

    private fun formatRp(amount: Long): String {
        val neg = amount < 0L
        val raw = kotlin.math.abs(amount).toString()
        val sb = StringBuilder()
        var count = 0
        for (i in raw.length - 1 downTo 0) {
            sb.append(raw[i])
            count++
            if (count % 3 == 0 && i != 0) sb.append('.')
        }
        return (if (neg) "-Rp" else "Rp") + sb.reverse().toString()
    }
}
