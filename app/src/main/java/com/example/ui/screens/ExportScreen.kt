package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.signOut
import com.example.data.BillRecord
import com.example.data.BillStatus
import com.example.data.ContractAuditPrefs
import com.example.data.formatMmk
import com.example.data.groupBillsByContract
import com.example.files.ContractExportRow
import com.example.files.PdfStorageAndExport
import com.example.ui.components.BillStatusPill
import com.example.ui.theme.JetBrainsMono
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class ExportDataset(val label: String) {
    BILL_REGISTER("Bill Register"),
    CONTRACT_SUMMARIES("Contract Summaries")
}

@Composable
fun ExportScreen(
    currentUserId: String,
    bills: List<BillRecord>,
    onDeleteAllBills: () -> Unit,
    onMessage: (String) -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser = Firebase.auth.currentUser
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    var selectedDatasetName by rememberSaveable { mutableStateOf(ExportDataset.BILL_REGISTER.name) }
    var selectedStatusName by rememberSaveable { mutableStateOf<String?>(null) }
    var pdfOnly by rememberSaveable { mutableStateOf(false) }

    val selectedDataset = remember(selectedDatasetName) {
        ExportDataset.entries.firstOrNull { it.name == selectedDatasetName } ?: ExportDataset.BILL_REGISTER
    }

    val selectedStatus = remember(selectedStatusName) {
        selectedStatusName?.let { name -> BillStatus.entries.firstOrNull { it.name == name } }
    }

    val exportBills = remember(bills, selectedStatus, pdfOnly) {
        bills.filter { bill ->
            val matchesStatus = selectedStatus == null || bill.parsedStatus() == selectedStatus
            val matchesPdf = !pdfOnly || bill.hasAttachedPdf()
            matchesStatus && matchesPdf
        }
    }

    val contractRows = remember(exportBills, currentUserId) {
        groupBillsByContract(exportBills).map { group ->
            val expectedTerms = ContractAuditPrefs.getSavedTotalTermsOrNull(context, currentUserId, group.key)
                ?.let { maxOf(it, group.highestClaimedTerm).coerceAtLeast(1) }
                ?: group.defaultTotalTerms
            ContractExportRow(group = group, expectedTotalTerms = expectedTerms)
        }
    }

    val totalClaim = remember(exportBills) { exportBills.sumOf { it.claimAmount } }
    val totalContractRemaining = remember(contractRows) { contractRows.sumOf { it.group.remainingAmount } }
    val duplicateContractCount = remember(contractRows) { contractRows.count { it.group.hasDuplicates } }
    val pdfCount = remember(exportBills) { exportBills.count { it.hasAttachedPdf() } }
    val allPdfCount = remember(bills) { bills.count { it.hasAttachedPdf() } }
    val grandTotalClaim = remember(bills) { bills.sumOf { it.claimAmount } }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val isContractSheet = selectedDataset == ExportDataset.CONTRACT_SUMMARIES
                    val csv = if (isContractSheet) {
                        PdfStorageAndExport.buildContractCsvContent(contractRows)
                    } else {
                        PdfStorageAndExport.buildCsvContent(exportBills)
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(csv.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Could not open destination file.")
                    }
                    if (isContractSheet) {
                        onMessage("Exported ${contractRows.size} contract summaries to CSV.")
                    } else {
                        onMessage("Exported ${exportBills.size} bills to CSV.")
                    }
                } catch (e: Exception) {
                    onMessage(e.localizedMessage ?: "CSV export failed.")
                }
            }
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.ms-excel")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val excelXml = PdfStorageAndExport.buildExcelXmlContent(
                        bills = exportBills,
                        contractRows = contractRows
                    )
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(excelXml.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Could not open destination file.")
                    }
                    onMessage("Exported ${exportBills.size} bills & ${contractRows.size} contract summaries to Excel (.xls).")
                } catch (e: Exception) {
                    onMessage(e.localizedMessage ?: "Excel export failed.")
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Export & Sheets",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Excel (.xls) / Google Sheets CSV / TSV သို့ စာရင်းထုတ်ယူပါ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Export Scope & Filters
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Export Scope",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${exportBills.size} bills • ${contractRows.size} contracts • $pdfCount PDFs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = formatMmk(totalClaim),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportDataset.entries.forEach { dataset ->
                            val count = when (dataset) {
                                ExportDataset.BILL_REGISTER -> exportBills.size
                                ExportDataset.CONTRACT_SUMMARIES -> contractRows.size
                            }
                            FilterChip(
                                selected = selectedDataset == dataset,
                                onClick = { selectedDatasetName = dataset.name },
                                label = { Text("${dataset.label} ($count)") },
                                modifier = Modifier.testTag("export_dataset_${dataset.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedStatus == null,
                            onClick = { selectedStatusName = null },
                            label = { Text("All (${bills.size})") },
                            modifier = Modifier.testTag("export_filter_all")
                        )
                        BillStatus.entries.forEach { status ->
                            val count = bills.count { it.parsedStatus() == status }
                            FilterChip(
                                selected = selectedStatus == status,
                                onClick = {
                                    selectedStatusName = if (selectedStatus == status) null else status.name
                                },
                                label = { Text("${status.label} ($count)") },
                                modifier = Modifier.testTag("export_filter_${status.name.lowercase()}")
                            )
                        }
                        FilterChip(
                            selected = pdfOnly,
                            onClick = { pdfOnly = !pdfOnly },
                            label = { Text("PDF Attached") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AttachFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                                )
                            },
                            modifier = Modifier.testTag("export_filter_pdf_only")
                        )
                    }
                }
            }

            // Export Actions Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.TableChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Excel & Google Sheets Export",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Excel includes 2 sheets: Bill Register + Contract Summaries",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (selectedDataset == ExportDataset.CONTRACT_SUMMARIES) {
                            "Contract Summaries CSV/TSV exports 14 columns: Contract No, Work Scope, Contract Date, Bills Filed, Claimed Term No(s), Remaining Term No(s), Expected Terms, Claimed %, Claimed/Total/Remaining MMK, Duplicate Alert, Project & Contractor."
                        } else {
                            "Bill Register CSV/TSV exports 17 columns leading with Register Date, Bill No, Contract Description, Payment Term No(s), Claim %, and MMK amounts. Excel (.xls) always bundles both sheets with live =SUM() rows and Myanmar UTF-8."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            if (exportBills.isEmpty()) {
                                onMessage("No bills match the current export filter.")
                            } else {
                                saveExcelLauncher.launch(PdfStorageAndExport.exportExcelFileName())
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_excel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Save Excel Workbook (.xls • 2 Sheets)")
                    }

                    FilledTonalButton(
                        onClick = {
                            if (exportBills.isEmpty()) {
                                onMessage("No bills match the current export filter.")
                            } else {
                                val fileName = if (selectedDataset == ExportDataset.CONTRACT_SUMMARIES) {
                                    PdfStorageAndExport.exportContractCsvFileName()
                                } else {
                                    PdfStorageAndExport.exportCsvFileName()
                                }
                                saveCsvLauncher.launch(fileName)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_csv_drive_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selectedDataset == ExportDataset.CONTRACT_SUMMARIES) {
                                "Save Contract Summaries CSV"
                            } else {
                                "Save Bill Register CSV"
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (exportBills.isEmpty()) {
                                    onMessage("No bills match the current export filter.")
                                } else {
                                    scope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                PdfStorageAndExport.writeExcelExportFile(
                                                    context = context,
                                                    bills = exportBills,
                                                    contractRows = contractRows
                                                )
                                            }
                                            val shareIntent = PdfStorageAndExport.createShareExcelIntent(context, file)
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Share Excel (.xls)")
                                            )
                                        } catch (e: Exception) {
                                            onMessage(e.localizedMessage ?: "Excel share failed.")
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_excel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share Excel", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                if (exportBills.isEmpty()) {
                                    onMessage("No bills match the current export filter.")
                                } else {
                                    scope.launch {
                                        try {
                                            val isContractSheet = selectedDataset == ExportDataset.CONTRACT_SUMMARIES
                                            val file = withContext(Dispatchers.IO) {
                                                if (isContractSheet) {
                                                    PdfStorageAndExport.writeContractCsvExportFile(context, contractRows)
                                                } else {
                                                    PdfStorageAndExport.writeCsvExportFile(context, exportBills)
                                                }
                                            }
                                            val shareIntent = PdfStorageAndExport.createShareCsvIntent(context, file)
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Share CSV to Google Sheets")
                                            )
                                        } catch (e: Exception) {
                                            onMessage(e.localizedMessage ?: "CSV share failed.")
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share CSV", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (exportBills.isEmpty()) {
                                onMessage("No bills match the current export filter.")
                            } else {
                                val isContractSheet = selectedDataset == ExportDataset.CONTRACT_SUMMARIES
                                val tsv = if (isContractSheet) {
                                    PdfStorageAndExport.buildContractTsvContent(contractRows)
                                } else {
                                    PdfStorageAndExport.buildTsvContent(exportBills)
                                }
                                val label = if (isContractSheet) "Contract Summaries TSV" else "Bill Register TSV"
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText(label, tsv))
                                val rowCount = if (isContractSheet) contractRows.size else exportBills.size
                                onMessage("Copied $rowCount rows. Paste directly into Google Sheets or Excel.")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("copy_tsv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selectedDataset == ExportDataset.CONTRACT_SUMMARIES) {
                                "Copy Contract Summaries (TSV)"
                            } else {
                                "Copy Bill Register (TSV)"
                            }
                        )
                    }
                }
            }

            // Live Spreadsheet Preview Table
            if (selectedDataset == ExportDataset.CONTRACT_SUMMARIES) {
                ContractSummariesPreviewCard(
                    rows = contractRows,
                    totalClaimed = totalClaim,
                    totalRemaining = totalContractRemaining,
                    duplicateCount = duplicateContractCount
                )
            } else {
                SpreadsheetPreviewCard(
                    bills = exportBills,
                    totalClaim = totalClaim
                )
            }

            // Summary by Status
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Summary by Status (All Bills)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    BillStatus.entries.forEach { status ->
                        val matching = bills.filter { it.parsedStatus() == status }
                        val sum = matching.sumOf { it.claimAmount }
                        val isHighlighted = selectedStatus == status
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = if (isHighlighted) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BillStatusPill(status = status)
                                Text(
                                    text = "${matching.size} bills",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatMmk(sum),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Grand Total Claimed",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = formatMmk(grandTotalClaim),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Account & Sign Out
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = "Google account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.ifBlank { "Google Account" } ?: "Signed in",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = currentUser?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            signOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = onSignedOut
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out")
                    }
                }
            }

            // Data Management (Delete All Data)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Manage Saved Data",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "ထည့်ထားသော bill စာရင်းအားလုံး (${bills.size} bills, $allPdfCount PDFs) ကို အပြီးအပိုင် ဖျက်နိုင်ပါသည်။",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { showDeleteAllConfirm = true },
                        enabled = bills.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (bills.isNotEmpty()) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_all_data_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Delete All Bills (${bills.size})")
                    }
                }
            }

            Spacer(Modifier.height(72.dp))
        }
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text("Delete all ${bills.size} bills?") },
            text = {
                Text("This permanently deletes every bill record from your register and removes all locally archived PDF files. Export a CSV or Excel backup first if you still need them.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllConfirm = false
                        onDeleteAllBills()
                    },
                    modifier = Modifier.testTag("confirm_delete_all_data_button")
                ) {
                    Text("Delete All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SpreadsheetPreviewCard(
    bills: List<BillRecord>,
    totalClaim: Long
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Spreadsheet Preview",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Swipe horizontally →",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (bills.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(vertical = 24.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No bills in the selected export scope.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        // Header row
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PreviewHeaderCell("Date", 94.dp)
                            PreviewHeaderCell("Bill No", 96.dp)
                            PreviewHeaderCell("Contract Description", 220.dp)
                            PreviewHeaderCell("Term No", 96.dp)
                            PreviewHeaderCell("Claim %", 72.dp, TextAlign.End)
                            PreviewHeaderCell("Claim (MMK)", 126.dp, TextAlign.End)
                            PreviewHeaderCell("Status", 94.dp)
                            PreviewHeaderCell("Contractor", 148.dp)
                        }

                        bills.forEachIndexed { index, bill ->
                            val rowBg = if (index % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                            val description = bill.shortDescription
                                .ifBlank { bill.projectName }
                                .ifBlank { bill.contractNo }
                                .ifBlank { "—" }

                            Row(
                                modifier = Modifier
                                    .background(rowBg)
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PreviewDataCell(bill.billRegisterDate.ifBlank { "—" }, 94.dp, mono = true)
                                PreviewDataCell(bill.billNo.ifBlank { "—" }, 96.dp, mono = true, bold = true)
                                PreviewDataCell(description, 220.dp, bold = true, maxLines = 2)
                                PreviewDataCell(bill.requestedTermNos.ifBlank { "—" }, 96.dp)
                                PreviewDataCell(
                                    bill.claimPercentage.ifBlank { "—" },
                                    72.dp,
                                    align = TextAlign.End,
                                    mono = true
                                )
                                PreviewDataCell(
                                    formatMmk(bill.claimAmount),
                                    126.dp,
                                    align = TextAlign.End,
                                    mono = true,
                                    bold = true
                                )
                                PreviewDataCell(bill.parsedStatus().label, 94.dp)
                                PreviewDataCell(
                                    bill.supplierName.ifBlank { "—" },
                                    148.dp,
                                    muted = true
                                )
                            }
                            if (index < bills.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        // Total footer row
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PreviewTotalCell("", 94.dp)
                            PreviewTotalCell("", 96.dp)
                            PreviewTotalCell("TOTAL (${bills.size} Bills)", 220.dp, TextAlign.End)
                            PreviewTotalCell("", 96.dp)
                            PreviewTotalCell("", 72.dp)
                            PreviewTotalCell(formatMmk(totalClaim), 126.dp, TextAlign.End, mono = true)
                            PreviewTotalCell("", 94.dp)
                            PreviewTotalCell("", 148.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContractSummariesPreviewCard(
    rows: List<ContractExportRow>,
    totalClaimed: Long,
    totalRemaining: Long,
    duplicateCount: Int
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_contract_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Contract Summaries Preview",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (duplicateCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "$duplicateCount Dup",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Swipe horizontally →",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(vertical = 24.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No contracts in the selected export scope.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PreviewHeaderCell("Contract No", 128.dp)
                            PreviewHeaderCell("Work Scope", 220.dp)
                            PreviewHeaderCell("Bills", 58.dp, TextAlign.End)
                            PreviewHeaderCell("Claimed No.", 120.dp)
                            PreviewHeaderCell("Remaining No.", 140.dp)
                            PreviewHeaderCell("Claimed %", 76.dp, TextAlign.End)
                            PreviewHeaderCell("Claimed MMK", 126.dp, TextAlign.End)
                            PreviewHeaderCell("Remaining MMK", 126.dp, TextAlign.End)
                            PreviewHeaderCell("Duplicate", 112.dp)
                            PreviewHeaderCell("Contractor", 148.dp)
                        }

                        rows.forEachIndexed { index, row ->
                            val g = row.group
                            val expectedTerms = maxOf(row.expectedTotalTerms, g.highestClaimedTerm).coerceAtLeast(1)
                            val rowBg = if (index % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                            val dupText = if (g.hasDuplicates) {
                                g.duplicateTerms.joinToString(", ") { "No. $it" }
                            } else "—"

                            Row(
                                modifier = Modifier
                                    .background(rowBg)
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PreviewDataCell(g.contractNo.ifBlank { "—" }, 128.dp, mono = true, bold = true)
                                PreviewDataCell(g.displayTitle.ifBlank { "—" }, 220.dp, bold = true, maxLines = 2)
                                PreviewDataCell(g.billCount.toString(), 58.dp, align = TextAlign.End, mono = true)
                                PreviewDataCell(g.formatClaimedSummary().ifBlank { "—" }, 120.dp, maxLines = 2)
                                PreviewDataCell(g.formatRemainingSummary(expectedTerms).ifBlank { "—" }, 140.dp, maxLines = 2)
                                PreviewDataCell("${g.claimedPercent.roundToInt()}%", 76.dp, align = TextAlign.End, mono = true)
                                PreviewDataCell(formatMmk(g.totalClaimedAmount), 126.dp, align = TextAlign.End, mono = true, bold = true)
                                PreviewDataCell(formatMmk(g.remainingAmount), 126.dp, align = TextAlign.End, mono = true)
                                PreviewDataCell(dupText, 112.dp, bold = g.hasDuplicates, alert = g.hasDuplicates)
                                PreviewDataCell(g.supplierName.ifBlank { "—" }, 148.dp, muted = true)
                            }
                            if (index < rows.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        val totalBillsCount = rows.sumOf { it.group.billCount }
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PreviewTotalCell("", 128.dp)
                            PreviewTotalCell("TOTAL (${rows.size} Contracts)", 220.dp, TextAlign.End)
                            PreviewTotalCell(totalBillsCount.toString(), 58.dp, TextAlign.End, mono = true)
                            PreviewTotalCell("", 120.dp)
                            PreviewTotalCell("", 140.dp)
                            PreviewTotalCell("", 76.dp)
                            PreviewTotalCell(formatMmk(totalClaimed), 126.dp, TextAlign.End, mono = true)
                            PreviewTotalCell(formatMmk(totalRemaining), 126.dp, TextAlign.End, mono = true)
                            PreviewTotalCell("", 112.dp)
                            PreviewTotalCell("", 148.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewHeaderCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimary,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 10.dp)
    )
}

@Composable
private fun PreviewDataCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Start,
    mono: Boolean = false,
    bold: Boolean = false,
    muted: Boolean = false,
    alert: Boolean = false,
    maxLines: Int = 1
) {
    val cellColor = when {
        alert -> MaterialTheme.colorScheme.error
        muted -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = if (mono) JetBrainsMono else MaterialTheme.typography.bodySmall.fontFamily,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        ),
        color = cellColor,
        textAlign = align,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 10.dp)
    )
}

@Composable
private fun PreviewTotalCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Start,
    mono: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontFamily = if (mono) JetBrainsMono else MaterialTheme.typography.labelMedium.fontFamily,
            fontWeight = FontWeight.Bold
        ),
        color = MaterialTheme.colorScheme.primary,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 10.dp)
    )
}
