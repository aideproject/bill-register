package com.example.files

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.BillRecord
import com.example.data.ContractGroup
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

data class SavedPdfInfo(
    val file: File,
    val localFileName: String,
    val originalDisplayName: String,
    val pageCount: Int,
    val sizeBytes: Long
)

data class ContractExportRow(
    val group: ContractGroup,
    val expectedTotalTerms: Int
)

object PdfStorageAndExport {

    private const val PDF_DIR_NAME = "bills"
    private const val EXPORT_DIR_NAME = "exports"

    private val EXPORT_HEADERS = listOf(
        "Register Date",
        "Bill No / Adv No",
        "Contract Description / Summary",
        "Payment Term No(s)",
        "Claim %",
        "Claim Amount (MMK)",
        "Contract Total (MMK)",
        "Contract No",
        "Contract Date",
        "Project Name",
        "Supplier / Contractor",
        "Letter Ref No",
        "Letter Date",
        "Status",
        "Remark",
        "PDF File Name",
        "PDF Pages"
    )

    private val CONTRACT_EXPORT_HEADERS = listOf(
        "Contract No",
        "Contract Description / Work Scope",
        "Contract Date",
        "Bills Filed",
        "Claimed Term No(s)",
        "Remaining Term No(s)",
        "Expected Terms",
        "Claimed %",
        "Claimed Total (MMK)",
        "Contract Total (MMK)",
        "Remaining Balance (MMK)",
        "Duplicate Term Alert",
        "Project Name",
        "Supplier / Contractor"
    )

    fun billsDir(context: Context): File =
        File(context.filesDir, PDF_DIR_NAME).apply { mkdirs() }

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, EXPORT_DIR_NAME).apply { mkdirs() }

    fun resolvePdfFile(context: Context, localFileName: String): File? {
        if (localFileName.isBlank()) return null
        val safeName = File(localFileName).name
        val file = File(billsDir(context), safeName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun copyPdfFromUri(context: Context, uri: Uri): SavedPdfInfo {
        val displayName = queryDisplayName(context, uri) ?: "bill_document.pdf"
        val safeFileName = "bill_${UUID.randomUUID()}.pdf"
        val destFile = File(billsDir(context), safeFileName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to read the selected PDF file.")

        val pageCount = readPageCount(destFile)
        val sizeBytes = destFile.length()

        return SavedPdfInfo(
            file = destFile,
            localFileName = safeFileName,
            originalDisplayName = displayName.take(200),
            pageCount = pageCount,
            sizeBytes = sizeBytes
        )
    }

    fun deletePdfIfExists(context: Context, localFileName: String) {
        if (localFileName.isBlank()) return
        val safeName = File(localFileName).name
        val file = File(billsDir(context), safeName)
        if (file.exists()) {
            file.delete()
        }
    }

    private fun readPageCount(file: File): Int = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.pageCount
            }
        }
    } catch (_: Exception) {
        0
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    } catch (_: Exception) {
        null
    }

    private fun rowValues(bill: BillRecord): List<String> = listOf(
        bill.billRegisterDate,
        bill.billNo,
        bill.shortDescription.ifBlank { bill.projectName },
        bill.requestedTermNos,
        bill.claimPercentage,
        bill.claimAmount.toString(),
        bill.totalContractAmount.toString(),
        bill.contractNo,
        bill.contractDate,
        bill.projectName,
        bill.supplierName,
        bill.letterRefNo,
        bill.letterDate,
        bill.parsedStatus().label,
        bill.remark,
        bill.pdfFileName,
        if (bill.pdfPageCount > 0L) bill.pdfPageCount.toString() else ""
    )

    private fun contractRowValues(row: ContractExportRow): List<String> {
        val g = row.group
        val expectedTerms = maxOf(row.expectedTotalTerms, g.highestClaimedTerm).coerceAtLeast(1)
        val duplicateText = if (g.hasDuplicates) {
            g.duplicateTerms.joinToString(", ") { "No. $it" }
        } else ""
        return listOf(
            g.contractNo,
            g.displayTitle,
            g.contractDate,
            g.billCount.toString(),
            g.formatClaimedSummary(),
            g.formatRemainingSummary(expectedTerms),
            expectedTerms.toString(),
            "${g.claimedPercent.roundToInt()}%",
            g.totalClaimedAmount.toString(),
            g.totalContractAmount.toString(),
            g.remainingAmount.toString(),
            duplicateText,
            g.projectName,
            g.supplierName
        )
    }

    /**
     * Generates a UTF-8 BOM CSV file compatible with Microsoft Excel and Google Sheets
     * so Myanmar Unicode renders cleanly without mojibake.
     */
    fun buildCsvContent(bills: List<BillRecord>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine(EXPORT_HEADERS.joinToString(",") { escapeCsv(it) })
        for (bill in bills) {
            sb.appendLine(rowValues(bill).joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a UTF-8 BOM CSV file containing Contract Summaries (claimed vs remaining terms & balances).
     */
    fun buildContractCsvContent(rows: List<ContractExportRow>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine(CONTRACT_EXPORT_HEADERS.joinToString(",") { escapeCsv(it) })
        for (row in rows) {
            sb.appendLine(contractRowValues(row).joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    /**
     * Generates tab-separated values (TSV) for instant clipboard paste into Google Sheets or Excel.
     */
    fun buildTsvContent(bills: List<BillRecord>): String {
        val sb = StringBuilder()
        sb.appendLine(EXPORT_HEADERS.joinToString("\t") { cleanFlatText(it) })
        for (bill in bills) {
            sb.appendLine(rowValues(bill).joinToString("\t") { cleanFlatText(it) })
        }
        return sb.toString()
    }

    /**
     * Generates tab-separated values (TSV) for Contract Summaries clipboard paste.
     */
    fun buildContractTsvContent(rows: List<ContractExportRow>): String {
        val sb = StringBuilder()
        sb.appendLine(CONTRACT_EXPORT_HEADERS.joinToString("\t") { cleanFlatText(it) })
        for (row in rows) {
            sb.appendLine(contractRowValues(row).joinToString("\t") { cleanFlatText(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a formatted Excel 2003 SpreadsheetML (.xls) XML workbook with styled headers,
     * numeric cell types, column widths, text wrapping, frozen header row, and live SUM total rows.
     * Includes a "Contract Summaries" worksheet when [contractRows] is provided.
     */
    fun buildExcelXmlContent(
        bills: List<BillRecord>,
        contractRows: List<ContractExportRow> = emptyList()
    ): String {
        val sb = StringBuilder()
        appendWorkbookHeader(sb)
        if (bills.isNotEmpty() || contractRows.isEmpty()) {
            appendBillsWorksheet(sb, bills)
        }
        if (contractRows.isNotEmpty()) {
            appendContractsWorksheet(sb, contractRows)
        }
        sb.appendLine("""</Workbook>""")
        return sb.toString()
    }

    fun buildContractExcelXmlContent(contractRows: List<ContractExportRow>): String {
        val sb = StringBuilder()
        appendWorkbookHeader(sb)
        appendContractsWorksheet(sb, contractRows)
        sb.appendLine("""</Workbook>""")
        return sb.toString()
    }

    private fun appendWorkbookHeader(sb: StringBuilder) {
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine(
            """<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:x="urn:schemas-microsoft-com:office:excel" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">"""
        )
        sb.appendLine(
            """
            <Styles>
              <Style ss:ID="Header">
                <Font ss:Bold="1" ss:Color="#FFFFFF" ss:Size="10"/>
                <Interior ss:Color="#0F3D5E" ss:Pattern="Solid"/>
                <Alignment ss:Horizontal="Center" ss:Vertical="Center" ss:WrapText="1"/>
                <Borders>
                  <Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#0A2A42"/>
                  <Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#1D4968"/>
                </Borders>
              </Style>
              <Style ss:ID="TextCell">
                <Alignment ss:Vertical="Center" ss:WrapText="1"/>
                <Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E4E9"/></Borders>
              </Style>
              <Style ss:ID="TextAlt">
                <Interior ss:Color="#F7F6F2" ss:Pattern="Solid"/>
                <Alignment ss:Vertical="Center" ss:WrapText="1"/>
                <Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E4E9"/></Borders>
              </Style>
              <Style ss:ID="MoneyCell">
                <NumberFormat ss:Format="#,##0"/>
                <Alignment ss:Horizontal="Right" ss:Vertical="Center"/>
                <Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E4E9"/></Borders>
              </Style>
              <Style ss:ID="MoneyAlt">
                <Interior ss:Color="#F7F6F2" ss:Pattern="Solid"/>
                <NumberFormat ss:Format="#,##0"/>
                <Alignment ss:Horizontal="Right" ss:Vertical="Center"/>
                <Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E4E9"/></Borders>
              </Style>
              <Style ss:ID="TotalLabel">
                <Font ss:Bold="1" ss:Color="#0F3D5E" ss:Size="10"/>
                <Interior ss:Color="#D6E8F5" ss:Pattern="Solid"/>
                <Alignment ss:Horizontal="Right" ss:Vertical="Center"/>
              </Style>
              <Style ss:ID="TotalMoney">
                <Font ss:Bold="1" ss:Color="#0F3D5E" ss:Size="10"/>
                <Interior ss:Color="#D6E8F5" ss:Pattern="Solid"/>
                <NumberFormat ss:Format="#,##0"/>
                <Alignment ss:Horizontal="Right" ss:Vertical="Center"/>
              </Style>
              <Style ss:ID="AlertCell">
                <Font ss:Bold="1" ss:Color="#991B1B" ss:Size="10"/>
                <Interior ss:Color="#FEE2E2" ss:Pattern="Solid"/>
                <Alignment ss:Vertical="Center" ss:WrapText="1"/>
                <Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E4E9"/></Borders>
              </Style>
            </Styles>
            """.trimIndent()
        )
    }

    private fun appendBillsWorksheet(sb: StringBuilder, bills: List<BillRecord>) {
        val colWidths = listOf(
            85, 90, 260, 105, 65, 115, 115, 130, 85, 200, 150, 145, 85, 85, 140, 160, 65
        )
        sb.appendLine("""<Worksheet ss:Name="Bill Register">""")
        sb.appendLine("""<Table>""")
        colWidths.forEach { width ->
            sb.appendLine("""<Column ss:Width="$width"/>""")
        }

        // Header Row
        sb.appendLine("""<Row ss:Height="28">""")
        EXPORT_HEADERS.forEach { header ->
            sb.appendLine("""<Cell ss:StyleID="Header"><Data ss:Type="String">${escapeXml(header)}</Data></Cell>""")
        }
        sb.appendLine("""</Row>""")

        // Data Rows
        bills.forEachIndexed { idx, bill ->
            val alt = idx % 2 == 1
            val textStyle = if (alt) "TextAlt" else "TextCell"
            val moneyStyle = if (alt) "MoneyAlt" else "MoneyCell"
            val values = rowValues(bill)
            sb.appendLine("""<Row>""")
            values.forEachIndexed { colIdx, raw ->
                when (colIdx) {
                    5, 6 -> {
                        val num = raw.toLongOrNull() ?: 0L
                        sb.appendLine("""<Cell ss:StyleID="$moneyStyle"><Data ss:Type="Number">$num</Data></Cell>""")
                    }
                    16 -> {
                        val pages = raw.toLongOrNull()
                        if (pages != null) {
                            sb.appendLine("""<Cell ss:StyleID="$textStyle"><Data ss:Type="Number">$pages</Data></Cell>""")
                        } else {
                            sb.appendLine("""<Cell ss:StyleID="$textStyle"><Data ss:Type="String"></Data></Cell>""")
                        }
                    }
                    else -> {
                        sb.appendLine("""<Cell ss:StyleID="$textStyle"><Data ss:Type="String">${escapeXml(raw)}</Data></Cell>""")
                    }
                }
            }
            sb.appendLine("""</Row>""")
        }

        // Total Row with Excel SUM formula
        if (bills.isNotEmpty()) {
            val rowCount = bills.size
            sb.appendLine("""<Row ss:Height="24">""")
            sb.appendLine("""<Cell ss:Index="3" ss:StyleID="TotalLabel"><Data ss:Type="String">TOTAL (${bills.size} Bills)</Data></Cell>""")
            sb.appendLine("""<Cell ss:Index="6" ss:StyleID="TotalMoney" ss:Formula="=SUM(R[-$rowCount]C:R[-1]C)"><Data ss:Type="Number">${bills.sumOf { it.claimAmount }}</Data></Cell>""")
            sb.appendLine("""<Cell ss:Index="7" ss:StyleID="TotalMoney" ss:Formula="=SUM(R[-$rowCount]C:R[-1]C)"><Data ss:Type="Number">${bills.sumOf { it.totalContractAmount }}</Data></Cell>""")
            sb.appendLine("""</Row>""")
        }

        sb.appendLine("""</Table>""")
        sb.appendLine(
            """<WorksheetOptions xmlns="urn:schemas-microsoft-com:office:excel"><FreezePanes/><FrozenNoSplit/><SplitHorizontal>1</SplitHorizontal><TopRowBottomPane>1</TopRowBottomPane><ActivePane>2</ActivePane></WorksheetOptions>"""
        )
        sb.appendLine("""</Worksheet>""")
    }

    private fun appendContractsWorksheet(sb: StringBuilder, rows: List<ContractExportRow>) {
        val colWidths = listOf(
            130, 260, 88, 68, 125, 160, 80, 72, 120, 120, 125, 120, 200, 150
        )
        sb.appendLine("""<Worksheet ss:Name="Contract Summaries">""")
        sb.appendLine("""<Table>""")
        colWidths.forEach { width ->
            sb.appendLine("""<Column ss:Width="$width"/>""")
        }

        // Header Row
        sb.appendLine("""<Row ss:Height="28">""")
        CONTRACT_EXPORT_HEADERS.forEach { header ->
            sb.appendLine("""<Cell ss:StyleID="Header"><Data ss:Type="String">${escapeXml(header)}</Data></Cell>""")
        }
        sb.appendLine("""</Row>""")

        // Data Rows
        rows.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            val textStyle = if (alt) "TextAlt" else "TextCell"
            val moneyStyle = if (alt) "MoneyAlt" else "MoneyCell"
            val values = contractRowValues(row)
            sb.appendLine("""<Row>""")
            values.forEachIndexed { colIdx, raw ->
                when (colIdx) {
                    3, 6 -> {
                        val num = raw.toLongOrNull() ?: 0L
                        sb.appendLine("""<Cell ss:StyleID="$textStyle"><Data ss:Type="Number">$num</Data></Cell>""")
                    }
                    8, 9, 10 -> {
                        val num = raw.toLongOrNull() ?: 0L
                        sb.appendLine("""<Cell ss:StyleID="$moneyStyle"><Data ss:Type="Number">$num</Data></Cell>""")
                    }
                    11 -> {
                        val style = if (raw.isNotBlank()) "AlertCell" else textStyle
                        sb.appendLine("""<Cell ss:StyleID="$style"><Data ss:Type="String">${escapeXml(raw)}</Data></Cell>""")
                    }
                    else -> {
                        sb.appendLine("""<Cell ss:StyleID="$textStyle"><Data ss:Type="String">${escapeXml(raw)}</Data></Cell>""")
                    }
                }
            }
            sb.appendLine("""</Row>""")
        }

        // Total Row with Excel SUM formulas
        if (rows.isNotEmpty()) {
            val rowCount = rows.size
            val totalBills = rows.sumOf { it.group.billCount }
            val totalClaimed = rows.sumOf { it.group.totalClaimedAmount }
            val totalContract = rows.sumOf { it.group.totalContractAmount }
            val totalRemaining = rows.sumOf { it.group.remainingAmount }
            sb.appendLine("""<Row ss:Height="24">""")
            sb.appendLine("""<Cell ss:Index="2" ss:StyleID="TotalLabel"><Data ss:Type="String">TOTAL (${rows.size} Contracts)</Data></Cell>""")
            sb.appendLine("""<Cell ss:Index="4" ss:StyleID="TotalMoney" ss:Formula="=SUM(R[-$rowCount]C:R[-1]C)"><Data ss:Type="Number">$totalBills</Data></Cell>""")
            sb.appendLine("""<Cell ss:Index="9" ss:StyleID="TotalMoney" ss:Formula="=SUM(R[-$rowCount]C:R[-1]C)"><Data ss:Type="Number">$totalClaimed</Data></Cell>""")
            sb.appendLine("""<Cell ss:Index="10" ss:StyleID="TotalMoney" ss:Formula="=SUM(R[-$rowCount]C:R[-1]C)"><Data ss:Type="Number">$totalContract</Data></Cell>""")
            sb.appendLine("""<Cell ss:Index="11" ss:StyleID="TotalMoney" ss:Formula="=SUM(R[-$rowCount]C:R[-1]C)"><Data ss:Type="Number">$totalRemaining</Data></Cell>""")
            sb.appendLine("""</Row>""")
        }

        sb.appendLine("""</Table>""")
        sb.appendLine(
            """<WorksheetOptions xmlns="urn:schemas-microsoft-com:office:excel"><FreezePanes/><FrozenNoSplit/><SplitHorizontal>1</SplitHorizontal><TopRowBottomPane>1</TopRowBottomPane><ActivePane>2</ActivePane></WorksheetOptions>"""
        )
        sb.appendLine("""</Worksheet>""")
    }

    private fun cleanFlatText(value: String): String =
        value.replace("\r\n", " ").replace("\n", " ").replace("\r", " ").replace("\t", " ")

    private fun escapeCsv(value: String): String {
        val normalized = cleanFlatText(value)
        return if (normalized.contains(',') || normalized.contains('"') || normalized.contains(';')) {
            "\"${normalized.replace("\"", "\"\"")}\""
        } else {
            normalized
        }
    }

    private fun escapeXml(value: String): String =
        cleanFlatText(value)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun fileStamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())

    fun exportCsvFileName(): String = "Bill_Register_${fileStamp()}.csv"

    fun exportContractCsvFileName(): String = "Contract_Summaries_${fileStamp()}.csv"

    fun exportExcelFileName(): String = "Bill_Register_And_Contracts_${fileStamp()}.xls"

    fun exportContractExcelFileName(prefix: String = "Contract_Summaries"): String {
        val safe = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "Contract_Summaries" }
        return "${safe}_${fileStamp()}.xls"
    }

    fun writeCsvExportFile(context: Context, bills: List<BillRecord>): File {
        val file = File(exportsDir(context), exportCsvFileName())
        file.writeText(buildCsvContent(bills), Charsets.UTF_8)
        return file
    }

    fun writeContractCsvExportFile(context: Context, rows: List<ContractExportRow>): File {
        val file = File(exportsDir(context), exportContractCsvFileName())
        file.writeText(buildContractCsvContent(rows), Charsets.UTF_8)
        return file
    }

    fun writeExcelExportFile(
        context: Context,
        bills: List<BillRecord>,
        contractRows: List<ContractExportRow> = emptyList()
    ): File {
        val file = File(exportsDir(context), exportExcelFileName())
        file.writeText(buildExcelXmlContent(bills, contractRows), Charsets.UTF_8)
        return file
    }

    fun writeContractExcelExportFile(
        context: Context,
        rows: List<ContractExportRow>,
        bills: List<BillRecord> = emptyList(),
        prefix: String = "Contract_Summaries"
    ): File {
        val file = File(exportsDir(context), exportContractExcelFileName(prefix))
        file.writeText(buildExcelXmlContent(bills, rows), Charsets.UTF_8)
        return file
    }

    fun createShareCsvIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createShareExcelIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.ms-excel"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createSharePdfIntent(context: Context, file: File, displayName: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, displayName.ifBlank { file.name })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
