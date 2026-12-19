package com.example.finora.data.export

import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtPaymentEntity
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.SavingsContributionEntity
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.local.WalletType
import com.example.finora.data.repository.FinanceCalculator
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure Kotlin OOXML (.xlsx) multi-sheet exporter.
 * Produces valid Office Open XML spreadsheets with ZERO network calls and ZERO heavy dependencies.
 *
 * Generates all 10 required sheets:
 * 1. Ringkasan, 2. Dompet, 3. Pemasukan, 4. Pengeluaran, 5. Transfer,
 * 6. Utang, 7. Piutang, 8. Anggaran, 9. Aset, 10. Tabungan.
 */
object ExcelXlsxExporter {

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private data class SheetData(val name: String, val rows: List<List<CellValue>>)
    private sealed class CellValue {
        data class Text(val value: String) : CellValue()
        data class Number(val value: Long) : CellValue()
    }

    fun exportToBytes(
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        debts: List<DebtEntity>,
        debtPayments: List<DebtPaymentEntity>,
        budgets: List<BudgetEntity>,
        assets: List<AssetEntity>,
        savingsGoals: List<SavingsGoalEntity>,
        savingsContributions: List<SavingsContributionEntity>
    ): ByteArray {
        val walletNames = wallets.associate { it.id to it.name }
        val categoryNames = categories.associate { it.id to it.name }
        val balances = FinanceCalculator.calculateAllWalletBalances(wallets, transactions)
        val periodSummary = FinanceCalculator.calculatePeriodSummary(transactions)
        val netWorth = FinanceCalculator.calculateNetWorth(
            balances, assets, savingsGoals, savingsContributions, debts, debtPayments
        )

        val sheets = listOf(
            SheetData(
                "Ringkasan",
                listOf(
                    listOf(t("FINORA - Laporan Keuangan Pribadi & Usaha")),
                    listOf(t("Dibuat pada"), t(formatDate(System.currentTimeMillis()))),
                    listOf(t("Mata Uang"), t("IDR (Rupiah)")),
                    emptyList(),
                    listOf(t("Indikator"), t("Nominal (Rp)")),
                    listOf(t("Total Pemasukan Operasional"), n(periodSummary.totalIncome)),
                    listOf(t("Total Pengeluaran Operasional"), n(periodSummary.totalExpense)),
                    listOf(t("Arus Kas Bersih (Selisih)"), n(periodSummary.netCashFlow)),
                    listOf(t("Total Transfer Antar-Dompet"), n(periodSummary.totalTransfer)),
                    listOf(t("Total Kas & Dompet"), n(netWorth.totalWalletCash)),
                    listOf(t("Total Dana Tabungan"), n(netWorth.totalSavings)),
                    listOf(t("Total Nilai Aset"), n(netWorth.totalAssets)),
                    listOf(t("Total Sisa Piutang"), n(netWorth.totalReceivables)),
                    listOf(t("Total Sisa Utang"), n(netWorth.totalDebts)),
                    listOf(t("Kekayaan Bersih"), n(netWorth.netWorth))
                )
            ),
            SheetData(
                "Dompet",
                buildList {
                    add(listOf(t("ID"), t("Nama Dompet"), t("Jenis"), t("Saldo Awal (Rp)"), t("Saldo Saat Ini (Rp)"), t("Status"), t("Catatan")))
                    wallets.forEach { w ->
                        add(
                            listOf(
                                n(w.id), t(w.name), t(WalletType.label(w.type)),
                                n(w.initialBalance), n(balances[w.id] ?: w.initialBalance),
                                t(if (w.isArchived) "Diarsipkan" else "Aktif"), t(w.note)
                            )
                        )
                    }
                }
            ),
            SheetData(
                "Pemasukan",
                buildTxSheet(
                    transactions.filter { FinanceCalculator.isOperationalIncome(it) },
                    walletNames, categoryNames
                )
            ),
            SheetData(
                "Pengeluaran",
                buildTxSheet(
                    transactions.filter { FinanceCalculator.isOperationalExpense(it) },
                    walletNames, categoryNames
                )
            ),
            SheetData(
                "Transfer",
                buildList {
                    add(listOf(t("Tanggal"), t("Judul"), t("Dompet Asal"), t("Dompet Tujuan"), t("Nominal (Rp)"), t("Lingkup"), t("Catatan")))
                    transactions.filter { it.type == TransactionType.TRANSFER }.forEach { tx ->
                        add(
                            listOf(
                                t(formatDate(tx.occurredAt)), t(tx.title),
                                t(walletNames[tx.walletId] ?: "-"),
                                t(tx.destinationWalletId?.let { walletNames[it] } ?: "-"),
                                n(tx.amount), t(FinanceScope.label(tx.scope)), t(tx.note)
                            )
                        )
                    }
                }
            ),
            SheetData("Utang", buildDebtSheet(debts.filter { it.kind == DebtKind.DEBT }, debtPayments)),
            SheetData("Piutang", buildDebtSheet(debts.filter { it.kind == DebtKind.RECEIVABLE }, debtPayments)),
            SheetData(
                "Anggaran",
                buildList {
                    add(listOf(t("Bulan"), t("Lingkup"), t("Kategori"), t("Batas (Rp)"), t("Terpakai (Rp)"), t("Sisa (Rp)"), t("Persentase (%)")))
                    budgets.forEach { b ->
                        val p = FinanceCalculator.calculateBudgetProgress(b, transactions)
                        add(
                            listOf(
                                t(b.yearMonth), t(FinanceScope.label(b.scope)),
                                t(b.categoryId?.let { categoryNames[it] } ?: "Semua Kategori"),
                                n(b.limitAmount), n(p.spentAmount), n(p.remainingAmount), n(p.usagePercent.toLong())
                            )
                        )
                    }
                }
            ),
            SheetData(
                "Aset",
                buildList {
                    add(listOf(t("Nama Aset"), t("Kategori"), t("Lingkup"), t("Harga Beli (Rp)"), t("Nilai Sekarang (Rp)"), t("Tanggal Beli"), t("Lokasi"), t("Status"), t("Catatan")))
                    assets.forEach { a ->
                        add(
                            listOf(
                                t(a.name), t(a.category), t(FinanceScope.label(a.scope)),
                                n(a.purchasePrice), n(a.currentValue), t(formatDate(a.purchaseDate)),
                                t(a.location), t(if (a.isArchived) "Diarsipkan" else "Aktif"), t(a.note)
                            )
                        )
                    }
                }
            ),
            SheetData(
                "Tabungan",
                buildList {
                    add(listOf(t("Target Tabungan"), t("Lingkup"), t("Target (Rp)"), t("Terkumpul (Rp)"), t("Sisa (Rp)"), t("Progres (%)"), t("Status")))
                    savingsGoals.forEach { g ->
                        val p = FinanceCalculator.calculateSavingsProgress(g, savingsContributions)
                        add(
                            listOf(
                                t(g.name), t(FinanceScope.label(g.scope)),
                                n(g.targetAmount), n(p.currentAmount), n(p.remainingAmount),
                                n(p.progressPercent.toLong()), t(if (p.isReached) "Tercapai" else "Berjalan")
                            )
                        )
                    }
                }
            )
        )

        return buildXlsxZip(sheets)
    }

    private fun buildTxSheet(
        list: List<TransactionEntity>,
        walletNames: Map<Long, String>,
        categoryNames: Map<Long, String>
    ): List<List<CellValue>> = buildList {
        add(listOf(t("Tanggal"), t("Jenis"), t("Judul"), t("Kategori"), t("Dompet"), t("Lingkup"), t("Nominal (Rp)"), t("Tag"), t("Catatan")))
        list.forEach { tx ->
            add(
                listOf(
                    t(formatDate(tx.occurredAt)), t(TransactionType.label(tx.type)),
                    t(tx.title), t(tx.categoryId?.let { categoryNames[it] } ?: "-"),
                    t(walletNames[tx.walletId] ?: "-"), t(FinanceScope.label(tx.scope)),
                    n(tx.amount), t(tx.tags), t(tx.note)
                )
            )
        }
    }

    private fun buildDebtSheet(
        list: List<DebtEntity>,
        payments: List<DebtPaymentEntity>
    ): List<List<CellValue>> = buildList {
        add(listOf(t("Pihak"), t("Lingkup"), t("Pokok Awal (Rp)"), t("Pokok Terbayar (Rp)"), t("Sisa (Rp)"), t("Bunga/Biaya (Rp)"), t("Jatuh Tempo"), t("Status"), t("Catatan")))
        list.forEach { d ->
            val p = FinanceCalculator.calculateDebtProgress(d, payments)
            add(
                listOf(
                    t(d.counterpartyName), t(FinanceScope.label(d.scope)),
                    n(d.principalAmount), n(p.principalPaid), n(p.remainingPrincipal),
                    n(p.interestPaid), t(formatDate(d.dueDate)), t(DebtStatus.label(p.status)), t(d.note)
                )
            )
        }
    }

    private fun buildXlsxZip(sheets: List<SheetData>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addEntry("[Content_Types].xml", contentTypesXml(sheets.size))
            addEntry("_rels/.rels", rootRelsXml())
            addEntry("xl/workbook.xml", workbookXml(sheets))
            addEntry("xl/_rels/workbook.xml.rels", workbookRelsXml(sheets.size))
            addEntry("xl/styles.xml", stylesXml())
            sheets.forEachIndexed { idx, sheet ->
                addEntry("xl/worksheets/sheet${idx + 1}.xml", sheetXml(sheet))
            }
        }
        return baos.toByteArray()
    }

    private fun contentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(sheets: List<SheetData>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("""<sheets>""")
        sheets.forEachIndexed { idx, s ->
            append("""<sheet name="${escapeXml(s.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("""</sheets></workbook>""")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""</Relationships>""")
    }

    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <numFmts count="1">
            <numFmt numFmtId="164" formatCode="#,##0"/>
          </numFmts>
          <fonts count="2">
            <font><sz val="11"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
          </fonts>
          <fills count="3">
            <fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF064E3B"/></patternFill></fill>
          </fills>
          <borders count="1"><border/></borders>
          <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
          <cellXfs count="3">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
            <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
          </cellXfs>
        </styleSheet>
    """.trimIndent()

    private fun sheetXml(sheet: SheetData): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        sheet.rows.forEachIndexed { rowIdx, row ->
            val rNum = rowIdx + 1
            append("""<row r="$rNum">""")
            row.forEachIndexed { colIdx, cell ->
                val ref = "${colLetter(colIdx)}$rNum"
                val isHeader = (rowIdx == 0 && sheet.name != "Ringkasan") || (sheet.name == "Ringkasan" && rowIdx == 4)
                when (cell) {
                    is CellValue.Text -> {
                        val sAttr = if (isHeader) """ s="1"""" else ""
                        append("""<c r="$ref" t="inlineStr"$sAttr><is><t>${escapeXml(cell.value)}</t></is></c>""")
                    }
                    is CellValue.Number -> {
                        append("""<c r="$ref" s="2"><v>${cell.value}</v></c>""")
                    }
                }
            }
            append("""</row>""")
        }
        append("""</sheetData></worksheet>""")
    }

    private fun colLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.append(('A' + (i % 26)))
            i = (i / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun formatDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormatter)

    private fun t(value: String) = CellValue.Text(value)
    private fun n(value: Long) = CellValue.Number(value)
}
