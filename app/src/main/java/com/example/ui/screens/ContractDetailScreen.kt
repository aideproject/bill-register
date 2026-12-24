package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.ContractAuditPrefs
import com.example.data.ContractGroup
import com.example.data.formatMmk
import com.example.files.ContractExportRow
import com.example.files.PdfStorageAndExport
import com.example.ui.components.BillStatusPill
import com.example.ui.components.MonoBadge
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class TermGridFilter(val label: String) {
    ALL("All"),
    CLAIMED("Claimed"),
    REMAINING("Remaining"),
    DUPLICATE("Duplicate")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContractDetailScreen(
    userId: String,
    group: ContractGroup,
    onBack: () -> Unit,
    onOpenBill: (BillRecord) -> Unit,
    onOpenPdf: (BillRecord) -> Unit,
    onDeleteBill: (BillRecord) -> Unit,
    onDeleteAllContractBills: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDeleteBill by remember { mutableStateOf<BillRecord?>(null) }
    var showDeleteContractConfirm by remember { mutableStateOf(false) }
    var totalTerms by remember(group.key, group.highestClaimedTerm) {
        val saved = ContractAuditPrefs.getSavedTotalTermsOrNull(context, userId, group.key)
        val initial = if (saved != null) maxOf(saved, group.highestClaimedTerm).coerceAtLeast(1)
        else group.defaultTotalTerms
        mutableIntStateOf(initial)
    }
    var selectedTermFilter by remember { mutableStateOf(TermGridFilter.ALL) }
    var inspectedTerm by remember { mutableStateOf<Int?>(null) }

    fun updateTotalTerms(newCount: Int) {
        val safe = newCount.coerceIn(maxOf(1, group.highestClaimedTerm), 100)
        totalTerms = safe
        ContractAuditPrefs.setTotalTerms(context, userId, group.key, safe)
    }

    BackHandler { onBack() }

    val remainingTerms = remember(group, totalTerms) {
        group.remainingTermNumbers(totalTerms)
    }
    val progress = (group.claimedPercent / 100.0).toFloat().coerceIn(0f, 1f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = group.contractNo.ifBlank { "Contract Audit" },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = if (group.contractNo.isNotBlank()) JetBrainsMono else MaterialTheme.typography.titleLarge.fontFamily
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("contract_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val summary = group.buildAuditSummaryText(totalTerms)
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Contract Audit", summary))
                            onMessage("Copied contract audit summary.")
                        },
                        modifier = Modifier.testTag("contract_copy_summary_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy audit summary"
                        )
                    }
                    IconButton(
                        onClick = { showDeleteContractConfirm = true },
                        modifier = Modifier.testTag("contract_delete_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete all bills in this contract",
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
                // Overview Card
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
                            MonoBadge(text = "${group.billCount} ${if (group.billCount == 1) "Bill" else "Bills"}")
                            if (group.contractDate.isNotBlank()) {
                                MonoBadge(
                                    text = group.contractDate,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (group.hasPdfCount > 0) {
                                MonoBadge(
                                    text = "${group.hasPdfCount} PDF",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        Text(
                            text = group.displayTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (group.supplierName.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Business,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = group.supplierName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (group.isOverClaimed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Total Claimed (${group.claimedPercent.roundToInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatMmk(group.totalClaimedAmount),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (group.totalContractAmount > 0L) {
                                        "Remaining (${group.remainingPercent.roundToInt()}%)"
                                    } else {
                                        "Contract Total"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (group.totalContractAmount > 0L) {
                                        formatMmk(group.remainingAmount)
                                    } else {
                                        "-"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (group.isOverClaimed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (group.totalContractAmount > 0L) {
                            Text(
                                text = "Contract Total: ${formatMmk(group.totalContractAmount)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        try {
                                            val row = ContractExportRow(group = group, expectedTotalTerms = totalTerms)
                                            val file = withContext(Dispatchers.IO) {
                                                PdfStorageAndExport.writeContractExcelExportFile(
                                                    context = context,
                                                    rows = listOf(row),
                                                    bills = group.bills,
                                                    prefix = group.contractNo.ifBlank { "Contract" }
                                                )
                                            }
                                            val shareIntent = PdfStorageAndExport.createShareExcelIntent(context, file)
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Export Contract Excel (.xls)")
                                            )
                                        } catch (e: Exception) {
                                            onMessage(e.localizedMessage ?: "Excel export failed.")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("contract_export_excel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Export Excel", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        try {
                                            val row = ContractExportRow(group = group, expectedTotalTerms = totalTerms)
                                            val file = withContext(Dispatchers.IO) {
                                                PdfStorageAndExport.writeContractCsvExportFile(
                                                    context = context,
                                                    rows = listOf(row)
                                                )
                                            }
                                            val shareIntent = PdfStorageAndExport.createShareCsvIntent(context, file)
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Export Contract Summary CSV")
                                            )
                                        } catch (e: Exception) {
                                            onMessage(e.localizedMessage ?: "CSV export failed.")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("contract_export_csv_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Export CSV", maxLines = 1)
                            }
                        }
                    }
                }

                // Duplicate Warning Card
                if (group.hasDuplicates) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contract_duplicate_alert")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = "Duplicate claim warning",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Duplicate Payment Term Alert!",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            group.duplicateTerms.forEach { termNum ->
                                val claimingBills = group.claimedTermMap[termNum].orEmpty()
                                val billNos = claimingBills.joinToString(", ") { it.billNo }
                                Text(
                                    text = "• No. $termNum appears in ${claimingBills.size} bills: $billNos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // Payment Term Checklist Matrix Card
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
                                    text = "Payment Term No. Checklist",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "တောင်းပြီးသားနှင့် ထပ်တောင်းရန် ကျန်ရှိသော No. များ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { updateTotalTerms(totalTerms - 1) },
                                    enabled = totalTerms > maxOf(1, group.highestClaimedTerm),
                                    modifier = Modifier.testTag("decrease_total_terms_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Remove,
                                        contentDescription = "Decrease total terms"
                                    )
                                }
                                Text(
                                    text = "$totalTerms",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                IconButton(
                                    onClick = { updateTotalTerms(totalTerms + 1) },
                                    enabled = totalTerms < 100,
                                    modifier = Modifier.testTag("increase_total_terms_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "Increase total terms"
                                    )
                                }
                            }
                        }

                        // Quick Total Term Presets
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(10, 12, 15, 20, 25).forEach { preset ->
                                if (preset >= group.highestClaimedTerm) {
                                    FilterChip(
                                        selected = totalTerms == preset,
                                        onClick = { updateTotalTerms(preset) },
                                        label = { Text("$preset Terms") },
                                        modifier = Modifier.testTag("preset_terms_$preset")
                                    )
                                }
                            }
                        }

                        // Claimed vs Remaining Text Callouts
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "တောင်းပြီးသား (${group.claimedTermNumbers.size}): ${group.formatClaimedSummary()}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "ကျန်ရှိနေသေးသည် (${remainingTerms.size}): ${group.formatRemainingSummary(totalTerms)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Term Grid Filter Chips
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TermGridFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    TermGridFilter.ALL -> totalTerms
                                    TermGridFilter.CLAIMED -> group.claimedTermNumbers.size
                                    TermGridFilter.REMAINING -> remainingTerms.size
                                    TermGridFilter.DUPLICATE -> group.duplicateTerms.size
                                }
                                if (filter == TermGridFilter.DUPLICATE && count == 0 && selectedTermFilter != filter) {
                                    return@forEach
                                }
                                FilterChip(
                                    selected = selectedTermFilter == filter,
                                    onClick = { selectedTermFilter = filter },
                                    label = { Text("${filter.label} ($count)") },
                                    modifier = Modifier.testTag("term_filter_${filter.name.lowercase()}")
                                )
                            }
                        }

                        // Interactive Term Tiles
                        val visibleTerms = (1..totalTerms).filter { num ->
                            val isClaimed = num in group.claimedTermMap
                            val isDup = num in group.duplicateTerms
                            when (selectedTermFilter) {
                                TermGridFilter.ALL -> true
                                TermGridFilter.CLAIMED -> isClaimed
                                TermGridFilter.REMAINING -> !isClaimed
                                TermGridFilter.DUPLICATE -> isDup
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            visibleTerms.forEach { termNum ->
                                val claimingBills = group.claimedTermMap[termNum].orEmpty()
                                val isClaimed = claimingBills.isNotEmpty()
                                val isDup = claimingBills.size > 1
                                val isSelected = inspectedTerm == termNum

                                val bg = when {
                                    isDup -> MaterialTheme.colorScheme.errorContainer
                                    isClaimed -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                }
                                val fg = when {
                                    isDup -> MaterialTheme.colorScheme.onErrorContainer
                                    isClaimed -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val borderColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isDup -> MaterialTheme.colorScheme.error
                                    isClaimed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.outline
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = bg,
                                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                                    modifier = Modifier
                                        .clickable {
                                            inspectedTerm = if (isSelected) null else termNum
                                        }
                                        .testTag("term_tile_$termNum")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isDup) {
                                            Icon(
                                                imageVector = Icons.Outlined.WarningAmber,
                                                contentDescription = "Duplicate",
                                                tint = fg,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        } else if (isClaimed) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = "Claimed",
                                                tint = fg,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = "No. $termNum",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMono,
                                                fontWeight = if (isClaimed || isDup) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = fg
                                        )
                                    }
                                }
                            }
                        }

                        // Selected Term Inspector
                        val selectedNum = inspectedTerm
                        if (selectedNum != null) {
                            val billsForTerm = group.claimedTermMap[selectedNum].orEmpty()
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (billsForTerm.isEmpty()) {
                                        Text(
                                            text = "No. $selectedNum — ထပ်တောင်းရန် ကျန်ရှိနေသေးသည် (Not yet claimed)",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    } else {
                                        Text(
                                            text = "No. $selectedNum claimed in ${billsForTerm.size} ${if (billsForTerm.size == 1) "bill" else "bills"}:",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        billsForTerm.forEach { bill ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        MaterialTheme.colorScheme.surface,
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { onOpenBill(bill) }
                                                    .padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${bill.billNo} • ${bill.billRegisterDate}",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = JetBrainsMono,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    )
                                                    if (bill.shortDescription.isNotBlank()) {
                                                        Text(
                                                            text = bill.shortDescription,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                BillStatusPill(status = bill.parsedStatus())
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (group.unparsedTermTexts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Other non-numeric term labels:",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                group.unparsedTermTexts.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Bills List Under This Contract
                Text(
                    text = "Bills in This Contract (${group.billCount})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )

                group.bills.forEach { bill ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBill(bill) }
                            .testTag("contract_bill_row_${bill.billNo}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MonoBadge(text = bill.billNo)
                                    Text(
                                        text = bill.billRegisterDate,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BillStatusPill(status = bill.parsedStatus())
                            }
                            if (bill.shortDescription.isNotBlank()) {
                                Text(
                                    text = bill.shortDescription,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (bill.requestedTermNos.isNotBlank()) {
                                        MonoBadge(
                                            text = bill.requestedTermNos,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    if (bill.claimPercentage.isNotBlank()) {
                                        Text(
                                            text = bill.claimPercentage,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = formatMmk(bill.claimAmount),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (bill.hasAttachedPdf()) {
                                        IconButton(
                                            onClick = { onOpenPdf(bill) },
                                            modifier = Modifier.testTag("contract_bill_pdf_${bill.billNo}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PictureAsPdf,
                                                contentDescription = "Open PDF",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteBill = bill },
                                        modifier = Modifier.testTag("contract_bill_delete_${bill.billNo}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete ${bill.billNo}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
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

    val billToDelete = pendingDeleteBill
    if (billToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteBill = null },
            title = { Text("Delete ${billToDelete.billNo}?") },
            text = {
                Text("This permanently deletes this bill record and its locally archived PDF.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteBill = null
                        onDeleteBill(billToDelete)
                    },
                    modifier = Modifier.testTag("contract_confirm_delete_bill_button")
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

    if (showDeleteContractConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteContractConfirm = false },
            title = { Text("Delete all ${group.billCount} bills in this contract?") },
            text = {
                Text("This removes every bill record under \"${group.contractNo.ifBlank { group.displayTitle }}\" and deletes their locally saved PDFs.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteContractConfirm = false
                        onDeleteAllContractBills()
                    },
                    modifier = Modifier.testTag("contract_confirm_delete_all_button")
                ) {
                    Text("Delete All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteContractConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
