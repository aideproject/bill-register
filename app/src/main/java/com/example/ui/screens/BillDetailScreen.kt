package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BillDraft
import com.example.data.BillRecord
import com.example.data.BillStatus
import com.example.data.formatFileSize
import com.example.data.formatMmk
import com.example.files.PdfStorageAndExport
import com.example.ui.components.BillDraftFormFields
import com.example.ui.components.BillStatusPill
import com.example.ui.components.MonoBadge
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BillDetailScreen(
    bill: BillRecord,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenPdf: () -> Unit,
    onAttachPdf: (Uri) -> Unit,
    onRescanPdf: () -> Unit,
    onUpdateStatus: (BillStatus) -> Unit,
    onSaveEdit: (BillDraft) -> Unit,
    onDelete: () -> Unit,
    onMessage: (String) -> Unit,
    siblingBillCount: Int = 1,
    onViewContractGroup: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var isEditing by remember(bill.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var editDraft by remember(bill) {
        mutableStateOf(
            BillDraft(
                billRegisterDate = bill.billRegisterDate,
                billNo = bill.billNo,
                supplierName = bill.supplierName,
                contractNo = bill.contractNo,
                contractDate = bill.contractDate,
                projectName = bill.projectName,
                letterRefNo = bill.letterRefNo,
                letterDate = bill.letterDate,
                requestedTermNos = bill.requestedTermNos,
                shortDescription = bill.shortDescription,
                claimPercentage = bill.claimPercentage,
                claimAmount = bill.claimAmount,
                totalContractAmount = bill.totalContractAmount,
                remark = bill.remark,
                status = bill.parsedStatus(),
                pdfFileName = bill.pdfFileName,
                pdfLocalPath = bill.pdfLocalPath,
                pdfPageCount = bill.pdfPageCount,
                pdfSizeBytes = bill.pdfSizeBytes
            )
        )
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachPdf(uri)
        }
    }

    BackHandler {
        if (isEditing) isEditing = false else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = bill.billNo,
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (isEditing) isEditing = false else onBack() },
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (!isEditing) {
                        IconButton(
                            onClick = { isEditing = true },
                            modifier = Modifier.testTag("detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit bill"
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete bill",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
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
                if (isEditing) {
                    BillDraftFormFields(
                        draft = editDraft,
                        onDraftChange = { editDraft = it }
                    )
                    val canSave = editDraft.billRegisterDate.isNotBlank() &&
                        editDraft.billNo.isNotBlank() &&
                        editDraft.supplierName.isNotBlank()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { isEditing = false },
                            enabled = !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onSaveEdit(editDraft)
                                isEditing = false
                            },
                            enabled = canSave && !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_edit_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text("Save Changes")
                            }
                        }
                    }
                } else {
                    // Header Summary Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MonoBadge(text = "Date: ${bill.billRegisterDate}")
                                BillStatusPill(status = bill.parsedStatus())
                            }
                            val detailHeadline = bill.shortDescription
                                .ifBlank { bill.projectName }
                                .ifBlank { bill.contractNo }
                                .ifBlank { bill.supplierName }
                            Text(
                                text = detailHeadline,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (bill.contractNo.isNotBlank() || bill.requestedTermNos.isNotBlank()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (bill.contractNo.isNotBlank()) {
                                        Text(
                                            text = bill.contractNo,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    if (bill.requestedTermNos.isNotBlank()) {
                                        MonoBadge(
                                            text = bill.requestedTermNos,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            if (bill.projectName.isNotBlank() && bill.projectName != detailHeadline) {
                                Text(
                                    text = bill.projectName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Claimed (${bill.claimPercentage.ifBlank { "-" }})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatMmk(bill.claimAmount),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Contract Total",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatMmk(bill.totalContractAmount),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMono
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (onViewContractGroup != null) {
                                OutlinedButton(
                                    onClick = onViewContractGroup,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("detail_view_contract_group_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (siblingBillCount > 1) {
                                            "Audit Contract Terms ($siblingBillCount bills grouped)"
                                        } else {
                                            "Audit Claimed & Remaining Terms"
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // PDF Archive Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bill.pdfFileName.ifBlank { "No PDF Attached" },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    val meta = buildList {
                                        if (bill.pdfPageCount > 0L) add("${bill.pdfPageCount} pages")
                                        val size = formatFileSize(bill.pdfSizeBytes)
                                        if (size.isNotBlank()) add(size)
                                        if (!bill.hasAttachedPdf()) add("Attach from device or Drive")
                                    }.joinToString(" • ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (bill.hasAttachedPdf()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onOpenPdf,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("view_pdf_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PictureAsPdf,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_view_pdf))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val file = PdfStorageAndExport.resolvePdfFile(
                                                context,
                                                bill.pdfLocalPath
                                            )
                                            if (file != null) {
                                                val intent = PdfStorageAndExport.createSharePdfIntent(
                                                    context,
                                                    file,
                                                    bill.pdfFileName
                                                )
                                                context.startActivity(
                                                    Intent.createChooser(intent, "Save or Share PDF")
                                                )
                                            } else {
                                                onMessage("Local PDF file not found on this device.")
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("share_pdf_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_share_pdf))
                                    }
                                }
                                OutlinedButton(
                                    onClick = onRescanPdf,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("detail_rescan_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Re-scan PDF with AI")
                                }
                            } else {
                                Button(
                                    onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("attach_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AttachFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_attach_pdf))
                                }
                            }
                        }
                    }

                    // Detailed Fields Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Contract & Bill Details",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            DetailRow("Contract No", bill.contractNo)
                            DetailRow("Contract Date", bill.contractDate)
                            DetailRow("Payment Term No(s)", bill.requestedTermNos)
                            DetailRow("Supplier / Contractor", bill.supplierName)
                            DetailRow("Letter Ref No (စာအမှတ်)", bill.letterRefNo)
                            DetailRow("Letter Date", bill.letterDate)
                            DetailRow("Remark (မှတ်ချက်)", bill.remark)
                        }
                    }

                    // Quick Status Switcher
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Update Status",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BillStatus.entries.forEach { status ->
                                    FilterChip(
                                        selected = bill.parsedStatus() == status,
                                        onClick = { onUpdateStatus(status) },
                                        label = { Text(status.label) },
                                        modifier = Modifier.testTag("detail_status_${status.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${bill.billNo}?") },
            text = { Text("This removes the bill record from your register and deletes its locally archived PDF.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
