package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BillRecord
import com.example.data.ChangeOrderDraft
import com.example.data.ChangeOrderRecord
import com.example.data.ChangeOrderStatus
import com.example.data.ContractDraft
import com.example.data.ContractLedgerEntry
import com.example.data.formatBalanceMmk
import com.example.data.formatMmk
import com.example.data.formatSignedMmk
import com.example.files.ContractExportRow
import com.example.files.PdfStorageAndExport
import com.example.ui.components.BillStatusPill
import com.example.ui.components.ChangeOrderFormDialog
import com.example.ui.components.ChangeOrderStatusPill
import com.example.ui.components.ContractFormDialog
import com.example.ui.components.ContractStatusPill
import com.example.ui.components.MonoBadge
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContractLedgerDetailScreen(
    entry: ContractLedgerEntry,
    changeOrders: List<ChangeOrderRecord>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onUpdateContract: (ContractDraft, () -> Unit) -> Unit,
    onDeleteContract: () -> Unit,
    onAddChangeOrder: (ChangeOrderDraft, () -> Unit) -> Unit,
    onUpdateChangeOrder: (String, ChangeOrderDraft, () -> Unit) -> Unit,
    onDeleteChangeOrder: (ChangeOrderRecord) -> Unit,
    onOpenBill: (BillRecord) -> Unit,
    onOpenPdf: (BillRecord) -> Unit,
    onOpenAuditTerms: (() -> Unit)?,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contract = entry.contract
    val group = entry.linkedGroup

    var showEditContract by remember { mutableStateOf(false) }
    var showDeleteContractConfirm by remember { mutableStateOf(false) }
    var showAddChangeOrder by remember { mutableStateOf(false) }
    var editingChangeOrder by remember { mutableStateOf<ChangeOrderRecord?>(null) }
    var deletingChangeOrder by remember { mutableStateOf<ChangeOrderRecord?>(null) }

    val liveApprovedCoNet = remember(changeOrders, contract.approvedChangeOrderTotal) {
        if (changeOrders.isEmpty()) contract.approvedChangeOrderTotal
        else changeOrders
            .filter { it.parsedStatus() == ChangeOrderStatus.APPROVED }
            .sumOf { it.amount }
    }
    val proposedCoCount = remember(changeOrders) {
        changeOrders.count { it.parsedStatus() == ChangeOrderStatus.PROPOSED }
    }
    val revisedValue = (contract.originalValue + liveApprovedCoNet).coerceAtLeast(0L)
    val claimedAmount = entry.totalClaimedAmount
    val remainingBalance = revisedValue - claimedAmount
    val progress = if (revisedValue > 0L) {
        (claimedAmount.toFloat() / revisedValue.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val claimedPct = if (revisedValue > 0L) {
        (claimedAmount.toDouble() / revisedValue.toDouble() * 100.0).roundToInt()
    } else 0

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = contract.contractNo.ifBlank { "Contract Details" },
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("ledger_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showEditContract = true },
                        modifier = Modifier.testTag("ledger_detail_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit contract"
                        )
                    }
                    IconButton(
                        onClick = {
                            val fmt = NumberFormat.getNumberInstance(Locale.US)
                            val summary = buildString {
                                appendLine("Contract Ledger Summary")
                                appendLine("Contract No: ${contract.contractNo}")
                                appendLine("Work Scope: ${entry.displayTitle}")
                                if (contract.vendorName.isNotBlank()) appendLine("Vendor: ${contract.vendorName}")
                                appendLine("Status: ${contract.parsedStatus().label}")
                                appendLine("Original Value: ${fmt.format(contract.originalValue)} MMK")
                                appendLine("Approved Change Orders: ${formatSignedMmk(liveApprovedCoNet)}")
                                appendLine("Revised Value: ${fmt.format(revisedValue)} MMK")
                                appendLine("Total Claimed (${entry.billCount} bills): ${fmt.format(claimedAmount)} MMK ($claimedPct%)")
                                appendLine("Remaining Balance: ${formatBalanceMmk(remainingBalance)}")
                                if (changeOrders.isNotEmpty()) {
                                    appendLine()
                                    appendLine("Change Orders:")
                                    changeOrders.forEach { co ->
                                        appendLine("• ${co.changeOrderNo} [${co.parsedStatus().label}] ${formatSignedMmk(co.amount)} — ${co.description}")
                                    }
                                }
                            }.trimEnd()
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Contract Summary", summary))
                            onMessage("Copied contract summary.")
                        },
                        modifier = Modifier.testTag("ledger_detail_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy contract summary"
                        )
                    }
                    IconButton(
                        onClick = { showDeleteContractConfirm = true },
                        modifier = Modifier.testTag("ledger_detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete contract",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ContractStatusPill(status = contract.parsedStatus())
                            MonoBadge(
                                text = "${entry.billCount} ${if (entry.billCount == 1) "Bill" else "Bills"}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (contract.contractDate.isNotBlank()) {
                                MonoBadge(
                                    text = contract.contractDate,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = entry.displayTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (contract.projectName.isNotBlank() && contract.projectName != entry.displayTitle) {
                            Text(
                                text = contract.projectName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (contract.vendorName.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Business,
                                    contentDescription = "Vendor",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = contract.vendorName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        ValueBreakdownRow(
                            label = "Original Contract Value",
                            value = if (contract.originalValue > 0L) formatMmk(contract.originalValue) else "0 MMK"
                        )
                        ValueBreakdownRow(
                            label = if (proposedCoCount > 0) {
                                "Approved Change Orders ($proposedCoCount pending)"
                            } else {
                                "Approved Change Orders (Net)"
                            },
                            value = formatSignedMmk(liveApprovedCoNet),
                            valueColor = when {
                                liveApprovedCoNet > 0L -> MaterialTheme.colorScheme.primary
                                liveApprovedCoNet < 0L -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        ValueBreakdownRow(
                            label = "Revised Contract Value",
                            value = if (revisedValue > 0L) formatMmk(revisedValue) else "0 MMK",
                            bold = true
                        )
                        ValueBreakdownRow(
                            label = "Claimed from Bills ($claimedPct%)",
                            value = if (claimedAmount > 0L) formatMmk(claimedAmount) else "0 MMK",
                            valueColor = MaterialTheme.colorScheme.primary
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Remaining Balance",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = formatBalanceMmk(remainingBalance),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (remainingBalance < 0L) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary
                            )
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (remainingBalance < 0L) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        if (contract.notes.isNotBlank()) {
                            Text(
                                text = "Notes: ${contract.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (group != null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                val row = ContractExportRow(
                                                    group = group.copy(totalContractAmount = revisedValue),
                                                    expectedTotalTerms = contract.expectedTotalTerms.toInt()
                                                )
                                                val file = withContext(Dispatchers.IO) {
                                                    PdfStorageAndExport.writeContractExcelExportFile(
                                                        context = context,
                                                        rows = listOf(row),
                                                        bills = group.bills,
                                                        prefix = contract.contractNo.ifBlank { "Contract" }
                                                    )
                                                }
                                                val shareIntent = PdfStorageAndExport.createShareExcelIntent(context, file)
                                                context.startActivity(Intent.createChooser(shareIntent, "Export Contract Excel"))
                                            } catch (e: Exception) {
                                                onMessage(e.localizedMessage ?: "Excel export failed.")
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("ledger_export_excel_button")
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Excel", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                val row = ContractExportRow(
                                                    group = group.copy(totalContractAmount = revisedValue),
                                                    expectedTotalTerms = contract.expectedTotalTerms.toInt()
                                                )
                                                val file = withContext(Dispatchers.IO) {
                                                    PdfStorageAndExport.writeContractCsvExportFile(context, listOf(row))
                                                }
                                                val shareIntent = PdfStorageAndExport.createShareCsvIntent(context, file)
                                                context.startActivity(Intent.createChooser(shareIntent, "Export Contract CSV"))
                                            } catch (e: Exception) {
                                                onMessage(e.localizedMessage ?: "CSV export failed.")
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("ledger_export_csv_button")
                                ) {
                                    Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("CSV", maxLines = 1)
                                }
                            }
                        }
                    }
                }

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
                                    text = "Change Orders (${changeOrders.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Additions (+) and deductions (-) adjust revised value when approved",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { showAddChangeOrder = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_change_order_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add CO")
                            }
                        }

                        if (changeOrders.isEmpty()) {
                            Text(
                                text = "No change orders recorded yet. Tap Add CO to log an approved or proposed variation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            changeOrders.forEach { co ->
                                ChangeOrderCard(
                                    co = co,
                                    onEdit = { editingChangeOrder = co },
                                    onDelete = { deletingChangeOrder = co }
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Linked Bills (${entry.billCount})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Matched automatically by Contract No (${contract.contractNo})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (group != null && onOpenAuditTerms != null) {
                                TextButton(
                                    onClick = onOpenAuditTerms,
                                    modifier = Modifier.testTag("ledger_audit_terms_button")
                                ) {
                                    Text("Audit Terms →")
                                }
                            }
                        }

                        if (entry.hasDuplicates) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = "Duplicate term alert",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Duplicate Payment Term No. detected in linked bills.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        if (entry.linkedBills.isEmpty()) {
                            Text(
                                text = "No bills match \"${contract.contractNo}\" yet. Scan or add a bill with this exact Contract No to link claims automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            entry.linkedBills.forEach { bill ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenBill(bill) }
                                        .testTag("ledger_bill_row_${bill.billNo}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = bill.billNo,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFamily = JetBrainsMono,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                )
                                                BillStatusPill(status = bill.parsedStatus())
                                            }
                                            if (bill.shortDescription.isNotBlank()) {
                                                Text(
                                                    text = bill.shortDescription,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = listOfNotNull(
                                                    bill.billRegisterDate.takeIf { it.isNotBlank() },
                                                    bill.requestedTermNos.takeIf { it.isNotBlank() }
                                                ).joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = formatMmk(bill.claimAmount),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = JetBrainsMono,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (bill.hasAttachedPdf()) {
                                                IconButton(onClick = { onOpenPdf(bill) }) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.PictureAsPdf,
                                                        contentDescription = "Open PDF",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (showEditContract) {
        ContractFormDialog(
            title = "Edit Contract",
            initialDraft = ContractDraft(
                contractNo = contract.contractNo,
                title = contract.title,
                vendorName = contract.vendorName,
                projectName = contract.projectName,
                contractDate = contract.contractDate,
                originalValue = contract.originalValue,
                expectedTotalTerms = contract.expectedTotalTerms.toInt().coerceIn(1, 200),
                status = contract.parsedStatus(),
                notes = contract.notes
            ),
            isSaving = isSaving,
            confirmLabel = "Update",
            onDismiss = { showEditContract = false },
            onConfirm = { draft ->
                onUpdateContract(draft) { showEditContract = false }
            }
        )
    }

    if (showAddChangeOrder) {
        val nextIndex = (changeOrders.size + 1).toString().padStart(2, '0')
        ChangeOrderFormDialog(
            title = "Add Change Order",
            initialDraft = ChangeOrderDraft(changeOrderNo = "CO-$nextIndex"),
            isSaving = isSaving,
            confirmLabel = "Add CO",
            onDismiss = { showAddChangeOrder = false },
            onConfirm = { draft ->
                onAddChangeOrder(draft) { showAddChangeOrder = false }
            }
        )
    }

    val coToEdit = editingChangeOrder
    if (coToEdit != null) {
        ChangeOrderFormDialog(
            title = "Edit ${coToEdit.changeOrderNo}",
            initialDraft = ChangeOrderDraft(
                changeOrderNo = coToEdit.changeOrderNo,
                description = coToEdit.description,
                amount = coToEdit.amount,
                effectiveDate = coToEdit.effectiveDate,
                status = coToEdit.parsedStatus(),
                remark = coToEdit.remark
            ),
            isSaving = isSaving,
            confirmLabel = "Update",
            onDismiss = { editingChangeOrder = null },
            onConfirm = { draft ->
                onUpdateChangeOrder(coToEdit.id, draft) { editingChangeOrder = null }
            }
        )
    }

    val coToDelete = deletingChangeOrder
    if (coToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingChangeOrder = null },
            title = { Text("Delete ${coToDelete.changeOrderNo}?") },
            text = { Text("This removes the change order and recalculates the contract's revised value.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingChangeOrder = null
                        onDeleteChangeOrder(coToDelete)
                    },
                    modifier = Modifier.testTag("confirm_delete_co_button")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingChangeOrder = null }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteContractConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteContractConfirm = false },
            title = { Text("Delete contract ${contract.contractNo}?") },
            text = {
                Text("This permanently deletes this contract record and its ${changeOrders.size} change orders. Your bills in the Bill Register will NOT be deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteContractConfirm = false
                        onDeleteContract()
                    },
                    modifier = Modifier.testTag("confirm_delete_contract_button")
                ) {
                    Text("Delete Contract")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteContractConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ValueBreakdownRow(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
            ),
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMono,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = valueColor
        )
    }
}

@Composable
private fun ChangeOrderCard(
    co: ChangeOrderRecord,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val amountColor = when {
        co.parsedStatus() == ChangeOrderStatus.REJECTED -> MaterialTheme.colorScheme.onSurfaceVariant
        co.amount < 0L -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("co_card_${co.changeOrderNo}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonoBadge(text = co.changeOrderNo)
                    ChangeOrderStatusPill(status = co.parsedStatus())
                }
                Text(
                    text = formatSignedMmk(co.amount),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold
                    ),
                    color = amountColor
                )
            }
            Text(
                text = co.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (co.effectiveDate.isNotBlank() || co.remark.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        co.effectiveDate.takeIf { it.isNotBlank() },
                        co.remark.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("co_edit_${co.changeOrderNo}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit ${co.changeOrderNo}",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("co_delete_${co.changeOrderNo}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete ${co.changeOrderNo}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
