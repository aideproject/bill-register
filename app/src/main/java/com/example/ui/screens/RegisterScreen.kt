package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BillRecord
import com.example.data.BillStatus
import com.example.ui.BillSortOption
import com.example.ui.BillsUiState
import com.example.ui.components.BillLedgerCard
import com.example.ui.components.DashboardHeroCard
import com.example.ui.components.SearchAndFilterControls
import com.example.ui.components.matchesSearchQuery

@Composable
fun RegisterScreen(
    billsState: BillsUiState,
    searchQuery: String,
    selectedStatus: BillStatus?,
    selectedSupplier: String?,
    selectedContractNo: String?,
    pdfOnly: Boolean,
    sortOption: BillSortOption,
    isSaving: Boolean,
    onSearchChange: (String) -> Unit,
    onSelectStatus: (BillStatus?) -> Unit,
    onSelectSupplier: (String?) -> Unit,
    onSelectContractNo: (String?) -> Unit,
    onTogglePdfOnly: () -> Unit,
    onSelectSort: (BillSortOption) -> Unit,
    onClearAllFilters: () -> Unit,
    onBillClick: (BillRecord) -> Unit,
    onOpenPdfClick: (BillRecord) -> Unit,
    onDeleteBillClick: (BillRecord) -> Unit,
    onScanClick: () -> Unit,
    onExportClick: () -> Unit,
    onLoadSampleClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteBill by remember { mutableStateOf<BillRecord?>(null) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val useTwoColumns = maxWidth >= 820.dp

        when (billsState) {
            is BillsUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Loading bill register...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is BillsUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.widthIn(max = 460.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Could not load bills",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = billsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            is BillsUiState.Success -> {
                val allBills = billsState.bills

                val suppliers = remember(allBills) {
                    allBills.map { it.supplierName.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .sorted()
                }

                val contractNumbers = remember(allBills) {
                    allBills.map { it.contractNo.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .sorted()
                }

                val statusCounts = remember(allBills) {
                    BillStatus.entries.associateWith { status ->
                        allBills.count { it.parsedStatus() == status }
                    }
                }

                val filteredBills by remember(
                    allBills,
                    searchQuery,
                    selectedStatus,
                    selectedSupplier,
                    selectedContractNo,
                    pdfOnly,
                    sortOption
                ) {
                    derivedStateOf {
                        val filtered = allBills.filter { bill ->
                            val matchesStatus = selectedStatus == null || bill.parsedStatus() == selectedStatus
                            val matchesSupplier = selectedSupplier == null ||
                                bill.supplierName.trim().equals(selectedSupplier, ignoreCase = true)
                            val matchesContractNo = selectedContractNo == null ||
                                bill.contractNo.trim().equals(selectedContractNo, ignoreCase = true)
                            val matchesPdf = !pdfOnly || bill.hasAttachedPdf()
                            val matchesQuery = matchesSearchQuery(
                                searchQuery,
                                bill.supplierName,
                                bill.contractNo,
                                bill.billNo,
                                bill.projectName,
                                bill.requestedTermNos,
                                bill.shortDescription,
                                bill.letterRefNo,
                                bill.remark,
                                bill.billRegisterDate
                            )
                            matchesStatus && matchesSupplier && matchesContractNo && matchesPdf && matchesQuery
                        }

                        when (sortOption) {
                            BillSortOption.NEWEST -> filtered
                            BillSortOption.OLDEST -> filtered.reversed()
                            BillSortOption.HIGHEST_AMOUNT -> filtered.sortedByDescending { it.claimAmount }
                            BillSortOption.BILL_NO -> filtered.sortedBy { it.billNo.lowercase() }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (useTwoColumns) 1040.dp else 760.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        DashboardHeader(
                            onScanClick = onScanClick,
                            onExportClick = onExportClick
                        )
                    }

                    item {
                        DashboardHeroCard(
                            allBills = allBills,
                            onQuickFilterStatus = onSelectStatus,
                            onTogglePdfOnly = onTogglePdfOnly
                        )
                    }

                    item {
                        SearchAndFilterControls(
                            searchQuery = searchQuery,
                            selectedStatus = selectedStatus,
                            selectedSupplier = selectedSupplier,
                            selectedContractNo = selectedContractNo,
                            pdfOnly = pdfOnly,
                            sortOption = sortOption,
                            suppliers = suppliers,
                            contractNumbers = contractNumbers,
                            statusCounts = statusCounts,
                            totalBillCount = allBills.size,
                            filteredCount = filteredBills.size,
                            onSearchChange = onSearchChange,
                            onSelectStatus = onSelectStatus,
                            onSelectSupplier = onSelectSupplier,
                            onSelectContractNo = onSelectContractNo,
                            onTogglePdfOnly = onTogglePdfOnly,
                            onSelectSort = onSelectSort,
                            onClearAllFilters = onClearAllFilters
                        )
                    }

                    if (allBills.isEmpty()) {
                        item {
                            EmptyRegisterCard(
                                isSaving = isSaving,
                                onScanClick = onScanClick,
                                onLoadSampleClick = onLoadSampleClick
                            )
                        }
                    } else if (filteredBills.isEmpty()) {
                        item {
                            NoMatchCard(onClearAllFilters = onClearAllFilters)
                        }
                    } else if (useTwoColumns) {
                        val rows = filteredBills.chunked(2)
                        items(rows, key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                BillLedgerCard(
                                    bill = pair[0],
                                    onClick = { onBillClick(pair[0]) },
                                    onOpenPdf = { onOpenPdfClick(pair[0]) },
                                    onDeleteClick = { pendingDeleteBill = pair[0] },
                                    modifier = Modifier.weight(1f)
                                )
                                if (pair.size > 1) {
                                    BillLedgerCard(
                                        bill = pair[1],
                                        onClick = { onBillClick(pair[1]) },
                                        onOpenPdf = { onOpenPdfClick(pair[1]) },
                                        onDeleteClick = { pendingDeleteBill = pair[1] },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(filteredBills, key = { it.id }) { bill ->
                            BillLedgerCard(
                                bill = bill,
                                onClick = { onBillClick(bill) },
                                onOpenPdf = { onOpenPdfClick(bill) },
                                onDeleteClick = { pendingDeleteBill = bill }
                            )
                        }
                    }

                    item {
                        Spacer(Modifier.height(80.dp))
                    }
                }
            }
        }
    }

    val billToDelete = pendingDeleteBill
    if (billToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteBill = null },
            title = { Text("Delete ${billToDelete.billNo}?") },
            text = {
                Text("This permanently removes this bill record from your register and deletes its locally saved PDF (if attached).")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteBill = null
                        onDeleteBillClick(billToDelete)
                    },
                    modifier = Modifier.testTag("register_confirm_delete_button")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteBill = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DashboardHeader(
    onScanClick: () -> Unit,
    onExportClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Bill Register",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "ဆောက်လုပ်ရေး ဘေလ်စာရင်းနှင့် အချုပ်",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp)
            ) {
                IconButton(
                    onClick = onExportClick,
                    modifier = Modifier.testTag("header_export_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileDownload,
                        contentDescription = "Export to Excel or Google Sheets",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                IconButton(
                    onClick = onScanClick,
                    modifier = Modifier.testTag("header_scan_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DocumentScanner,
                        contentDescription = stringResource(R.string.action_scan_pdf),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun NoMatchCard(onClearAllFilters: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "No matching bills found",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Try adjusting your vendor name, contract number, or status filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onClearAllFilters,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("no_match_reset_button")
            ) {
                Text("Clear Filters")
            }
        }
    }
}

@Composable
private fun EmptyRegisterCard(
    isSaving: Boolean,
    onScanClick: () -> Unit,
    onLoadSampleClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.empty_register_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_register_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onScanClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_scan_pdf_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DocumentScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_scan_pdf))
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onLoadSampleClick,
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("load_sample_bill_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(stringResource(R.string.action_load_sample))
                }
            }
        }
    }
}
