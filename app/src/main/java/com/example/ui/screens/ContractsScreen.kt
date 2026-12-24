package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ContractDraft
import com.example.data.ContractGroup
import com.example.data.ContractLedgerEntry
import com.example.data.ContractRecord
import com.example.data.ContractStatus
import com.example.data.formatBalanceMmk
import com.example.data.formatMmk
import com.example.data.formatSignedMmk
import com.example.data.groupBillsByContract
import com.example.ui.BillsUiState
import com.example.ui.ContractsUiState
import com.example.ui.components.ContractFormDialog
import com.example.ui.components.ContractStatusPill
import com.example.ui.components.MonoBadge
import com.example.ui.components.VendorContractSearchBar
import com.example.ui.components.formatCompactMmk
import com.example.ui.components.matchesSearchQuery
import com.example.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

private enum class ContractLedgerFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    REMAINING("Has Balance"),
    HAS_COS("Has COs"),
    ON_HOLD("On Hold"),
    COMPLETED("Completed")
}

@Composable
fun ContractsScreen(
    billsState: BillsUiState,
    contractsState: ContractsUiState,
    isSaving: Boolean,
    onAddContract: (ContractDraft, (String) -> Unit) -> Unit,
    onOpenTrackedContract: (ContractRecord) -> Unit,
    onOpenBillGroup: (ContractGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedVendor by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedContractNo by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFilterName by rememberSaveable { mutableStateOf(ContractLedgerFilter.ALL.name) }
    var showVendorMenu by remember { mutableStateOf(false) }
    var showContractNoMenu by remember { mutableStateOf(false) }
    var pendingNewDraft by remember { mutableStateOf<ContractDraft?>(null) }

    val selectedFilter = remember(selectedFilterName) {
        ContractLedgerFilter.entries.firstOrNull { it.name == selectedFilterName } ?: ContractLedgerFilter.ALL
    }

    fun clearAllFilters() {
        searchQuery = ""
        selectedVendor = null
        selectedContractNo = null
        selectedFilterName = ContractLedgerFilter.ALL.name
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val useTwoColumns = maxWidth >= 820.dp

        when {
            contractsState is ContractsUiState.Loading && billsState is BillsUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            contractsState is ContractsUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = contractsState.message,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                val trackedContracts = (contractsState as? ContractsUiState.Success)?.contracts.orEmpty()
                val bills = (billsState as? BillsUiState.Success)?.bills.orEmpty()
                val allBillGroups = remember(bills) { groupBillsByContract(bills) }

                val groupsByKey = remember(allBillGroups) {
                    allBillGroups.associateBy { it.key }
                }

                val ledgerEntries = remember(trackedContracts, groupsByKey) {
                    trackedContracts.map { contract ->
                        ContractLedgerEntry(
                            contract = contract,
                            linkedGroup = groupsByKey[contract.contractGroupKey()]
                        )
                    }
                }

                val trackedKeys = remember(trackedContracts) {
                    trackedContracts.map { it.contractGroupKey() }.toSet()
                }

                val unlinkedGroups = remember(allBillGroups, trackedKeys) {
                    allBillGroups.filter { it.key !in trackedKeys }
                }

                val vendors = remember(ledgerEntries, unlinkedGroups) {
                    (ledgerEntries.map { it.contract.vendorName.trim() } +
                        unlinkedGroups.map { it.supplierName.trim() })
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .sorted()
                }

                val contractNumbers = remember(ledgerEntries, unlinkedGroups) {
                    (ledgerEntries.map { it.contract.contractNo.trim() } +
                        unlinkedGroups.map { it.contractNo.trim() })
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .sorted()
                }

                val hasActiveFilters = searchQuery.isNotBlank() ||
                    selectedVendor != null ||
                    selectedContractNo != null ||
                    selectedFilter != ContractLedgerFilter.ALL

                val filteredEntries = remember(
                    ledgerEntries,
                    searchQuery,
                    selectedVendor,
                    selectedContractNo,
                    selectedFilter
                ) {
                    ledgerEntries.filter { entry ->
                        val c = entry.contract
                        val matchesStatus = when (selectedFilter) {
                            ContractLedgerFilter.ALL -> true
                            ContractLedgerFilter.ACTIVE -> c.parsedStatus() == ContractStatus.ACTIVE
                            ContractLedgerFilter.REMAINING -> entry.hasRemainingBalance
                            ContractLedgerFilter.HAS_COS -> c.approvedChangeOrderTotal != 0L
                            ContractLedgerFilter.ON_HOLD -> c.parsedStatus() == ContractStatus.ON_HOLD
                            ContractLedgerFilter.COMPLETED -> c.parsedStatus() == ContractStatus.COMPLETED ||
                                c.parsedStatus() == ContractStatus.CLOSED
                        }
                        val matchesVendor = selectedVendor == null ||
                            c.vendorName.trim().equals(selectedVendor, ignoreCase = true)
                        val matchesNo = selectedContractNo == null ||
                            c.contractNo.trim().equals(selectedContractNo, ignoreCase = true)
                        val billFields = entry.linkedBills.flatMap { listOf(it.billNo, it.requestedTermNos) }
                        val matchesQuery = matchesSearchQuery(
                            searchQuery,
                            c.contractNo,
                            c.title,
                            c.vendorName,
                            c.projectName,
                            c.notes,
                            *billFields.toTypedArray()
                        )
                        matchesStatus && matchesVendor && matchesNo && matchesQuery
                    }
                }

                val filteredUnlinked = remember(
                    unlinkedGroups,
                    searchQuery,
                    selectedVendor,
                    selectedContractNo,
                    selectedFilter
                ) {
                    if (selectedFilter == ContractLedgerFilter.HAS_COS ||
                        selectedFilter == ContractLedgerFilter.ON_HOLD ||
                        selectedFilter == ContractLedgerFilter.COMPLETED
                    ) {
                        emptyList()
                    } else {
                        unlinkedGroups.filter { group ->
                            val matchesRem = selectedFilter != ContractLedgerFilter.REMAINING || group.hasRemainingBalance
                            val matchesVendor = selectedVendor == null ||
                                group.supplierName.trim().equals(selectedVendor, ignoreCase = true)
                            val matchesNo = selectedContractNo == null ||
                                group.contractNo.trim().equals(selectedContractNo, ignoreCase = true)
                            val billFields = group.bills.flatMap { listOf(it.billNo, it.requestedTermNos) }
                            val matchesQuery = matchesSearchQuery(
                                searchQuery,
                                group.contractNo,
                                group.displayTitle,
                                group.supplierName,
                                group.projectName,
                                *billFields.toTypedArray()
                            )
                            matchesRem && matchesVendor && matchesNo && matchesQuery
                        }
                    }
                }

                // Aggregate Ledger Totals (tracked contracts)
                val totalOriginal = remember(ledgerEntries) { ledgerEntries.sumOf { it.contract.originalValue } }
                val totalCoNet = remember(ledgerEntries) { ledgerEntries.sumOf { it.contract.approvedChangeOrderTotal } }
                val totalRevised = remember(ledgerEntries) { ledgerEntries.sumOf { it.revisedContractValue } }
                val totalClaimed = remember(ledgerEntries) { ledgerEntries.sumOf { it.totalClaimedAmount } }
                val totalRemaining = remember(ledgerEntries) { totalRevised - totalClaimed }

                val totalAnyItems = ledgerEntries.size + unlinkedGroups.size
                val filteredTotalItems = filteredEntries.size + filteredUnlinked.size

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (useTwoColumns) 1040.dp else 760.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Contracts",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Original values, change orders & balances",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { pendingNewDraft = ContractDraft() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("new_contract_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New")
                            }
                        }
                    }

                    if (ledgerEntries.isNotEmpty()) {
                        item {
                            ContractsLedgerHero(
                                contractCount = ledgerEntries.size,
                                totalOriginal = totalOriginal,
                                totalCoNet = totalCoNet,
                                totalRevised = totalRevised,
                                totalClaimed = totalClaimed,
                                totalRemaining = totalRemaining
                            )
                        }
                    }

                    if (totalAnyItems > 0) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                VendorContractSearchBar(
                                    query = searchQuery,
                                    onQueryChange = { searchQuery = it },
                                    placeholder = "Search vendor name or contract no...",
                                    searchContentDescription = "Search contracts by vendor name or contract number",
                                    testTag = "contracts_search_input",
                                    clearTestTag = "contracts_clear_search"
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ContractLedgerFilter.entries.forEach { filter ->
                                        val count = when (filter) {
                                            ContractLedgerFilter.ALL -> totalAnyItems
                                            ContractLedgerFilter.ACTIVE -> ledgerEntries.count { it.contract.parsedStatus() == ContractStatus.ACTIVE }
                                            ContractLedgerFilter.REMAINING -> ledgerEntries.count { it.hasRemainingBalance } +
                                                unlinkedGroups.count { it.hasRemainingBalance }
                                            ContractLedgerFilter.HAS_COS -> ledgerEntries.count { it.contract.approvedChangeOrderTotal != 0L }
                                            ContractLedgerFilter.ON_HOLD -> ledgerEntries.count { it.contract.parsedStatus() == ContractStatus.ON_HOLD }
                                            ContractLedgerFilter.COMPLETED -> ledgerEntries.count {
                                                it.contract.parsedStatus() == ContractStatus.COMPLETED ||
                                                    it.contract.parsedStatus() == ContractStatus.CLOSED
                                            }
                                        }
                                        FilterChip(
                                            selected = selectedFilter == filter,
                                            onClick = { selectedFilterName = filter.name },
                                            label = { Text("${filter.label} ($count)") },
                                            modifier = Modifier.testTag("contract_filter_${filter.name.lowercase()}")
                                        )
                                    }
                                }

                                if (vendors.isNotEmpty() || contractNumbers.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (vendors.isNotEmpty()) {
                                            Box {
                                                FilterChip(
                                                    selected = selectedVendor != null,
                                                    onClick = { showVendorMenu = true },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Business,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = selectedVendor ?: "Vendor",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("contracts_vendor_filter_chip")
                                                )
                                                DropdownMenu(
                                                    expanded = showVendorMenu,
                                                    onDismissRequest = { showVendorMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("All Vendors") },
                                                        onClick = {
                                                            selectedVendor = null
                                                            showVendorMenu = false
                                                        }
                                                    )
                                                    vendors.forEach { vendor ->
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    text = vendor,
                                                                    fontWeight = if (vendor == selectedVendor) FontWeight.Bold else FontWeight.Normal
                                                                )
                                                            },
                                                            onClick = {
                                                                selectedVendor = if (selectedVendor == vendor) null else vendor
                                                                showVendorMenu = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (contractNumbers.isNotEmpty()) {
                                            Box {
                                                FilterChip(
                                                    selected = selectedContractNo != null,
                                                    onClick = { showContractNoMenu = true },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Description,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = selectedContractNo ?: "Contract No",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("contracts_number_filter_chip")
                                                )
                                                DropdownMenu(
                                                    expanded = showContractNoMenu,
                                                    onDismissRequest = { showContractNoMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("All Contracts") },
                                                        onClick = {
                                                            selectedContractNo = null
                                                            showContractNoMenu = false
                                                        }
                                                    )
                                                    contractNumbers.forEach { contractNo ->
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    text = contractNo,
                                                                    fontWeight = if (contractNo == selectedContractNo) FontWeight.Bold else FontWeight.Normal
                                                                )
                                                            },
                                                            onClick = {
                                                                selectedContractNo = if (selectedContractNo == contractNo) null else contractNo
                                                                showContractNoMenu = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (hasActiveFilters) {
                                            "Showing $filteredTotalItems of $totalAnyItems contracts"
                                        } else {
                                            "Tracked (${ledgerEntries.size}) • From Bills (${unlinkedGroups.size})"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasActiveFilters) {
                                        TextButton(
                                            onClick = { clearAllFilters() },
                                            modifier = Modifier.testTag("contracts_clear_all_filters_button")
                                        ) {
                                            Icon(Icons.Outlined.FilterAltOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reset")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (totalAnyItems == 0) {
                        item {
                            EmptyContractsLedgerCard(
                                onAddContractClick = { pendingNewDraft = ContractDraft() }
                            )
                        }
                    } else if (filteredTotalItems == 0) {
                        item {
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
                                    Text(
                                        text = "No matching contracts found",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Try adjusting your vendor name, contract number, or filter chip.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    OutlinedButton(
                                        onClick = { clearAllFilters() },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("contracts_no_match_reset_button")
                                    ) {
                                        Text("Clear Filters")
                                    }
                                }
                            }
                        }
                    } else {
                        if (filteredEntries.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Tracked Contract Ledger (${filteredEntries.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (useTwoColumns) {
                                val rows = filteredEntries.chunked(2)
                                items(rows, key = { pair -> pair.joinToString("_") { it.contract.id } }) { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ContractLedgerCard(
                                            entry = pair[0],
                                            onClick = { onOpenTrackedContract(pair[0].contract) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (pair.size > 1) {
                                            ContractLedgerCard(
                                                entry = pair[1],
                                                onClick = { onOpenTrackedContract(pair[1].contract) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                items(filteredEntries, key = { it.contract.id }) { entry ->
                                    ContractLedgerCard(
                                        entry = entry,
                                        onClick = { onOpenTrackedContract(entry.contract) }
                                    )
                                }
                            }
                        }

                        if (filteredUnlinked.isNotEmpty()) {
                            item {
                                Column {
                                    Text(
                                        text = "From Bill Register — Not Yet Tracked (${filteredUnlinked.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Tap Track Contract to add original value & change orders",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(filteredUnlinked, key = { "unlinked_${it.key}" }) { group ->
                                UnlinkedBillGroupCard(
                                    group = group,
                                    onTrackClick = {
                                        pendingNewDraft = ContractDraft(
                                            contractNo = group.contractNo,
                                            title = group.displayTitle,
                                            vendorName = group.supplierName,
                                            projectName = group.projectName,
                                            contractDate = group.contractDate,
                                            originalValue = group.totalContractAmount,
                                            expectedTotalTerms = group.defaultTotalTerms,
                                            status = ContractStatus.ACTIVE
                                        )
                                    },
                                    onAuditBillsClick = { onOpenBillGroup(group) }
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    val draft = pendingNewDraft
    if (draft != null) {
        ContractFormDialog(
            title = if (draft.contractNo.isNotBlank()) "Track Contract" else "New Contract",
            initialDraft = draft,
            isSaving = isSaving,
            confirmLabel = "Save Contract",
            onDismiss = { pendingNewDraft = null },
            onConfirm = { updated ->
                onAddContract(updated) { pendingNewDraft = null }
            }
        )
    }
}

@Composable
private fun ContractsLedgerHero(
    contractCount: Int,
    totalOriginal: Long,
    totalCoNet: Long,
    totalRevised: Long,
    totalClaimed: Long,
    totalRemaining: Long
) {
    val pct = if (totalRevised > 0L) {
        (totalClaimed.toFloat() / totalRevised.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$contractCount Tracked ${if (contractCount == 1) "Contract" else "Contracts"}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "Remaining balance across revised contracts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                }
                MonoBadge(
                    text = "${(pct * 100f).roundToInt()}% Claimed",
                    containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }

            Text(
                text = formatBalanceMmk(totalRemaining),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onPrimary
            )

            LinearProgressIndicator(
                progress = { pct },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroLedgerStat("Original", formatCompactMmk(totalOriginal), Modifier.weight(1f))
                HeroLedgerStat("Change Orders", if (totalCoNet == 0L) "0" else formatSignedMmk(totalCoNet).removeSuffix(" MMK"), Modifier.weight(1f))
                HeroLedgerStat("Revised", formatCompactMmk(totalRevised), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroLedgerStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContractLedgerCard(
    entry: ContractLedgerEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = entry.contract
    val revised = entry.revisedContractValue
    val remaining = entry.remainingBalance
    val progress = if (revised > 0L) (entry.totalClaimedAmount.toFloat() / revised.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.isOverClaimed || entry.hasDuplicates) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("tracked_contract_card_${c.contractNo}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    MonoBadge(text = c.contractNo)
                    ContractStatusPill(status = c.parsedStatus())
                }
                if (c.approvedChangeOrderTotal != 0L) {
                    val isNeg = c.approvedChangeOrderTotal < 0L
                    MonoBadge(
                        text = "CO ${formatSignedMmk(c.approvedChangeOrderTotal).removeSuffix(" MMK")}",
                        containerColor = if (isNeg) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (isNeg) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            Text(
                text = entry.displayTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Original / Revised / Remaining Metric Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LedgerMiniMetric("Original", formatCompactMmk(c.originalValue), Modifier.weight(1f))
                LedgerMiniMetric(
                    "Revised",
                    formatCompactMmk(revised),
                    Modifier.weight(1f)
                )
                LedgerMiniMetric(
                    "Remaining",
                    if (remaining < 0L) "-${formatCompactMmk(-remaining)}" else formatCompactMmk(remaining),
                    Modifier.weight(1f),
                    highlightColor = if (remaining < 0L) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (remaining < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Claimed: ${formatMmk(entry.totalClaimedAmount)} (${entry.billCount} ${if (entry.billCount == 1) "bill" else "bills"})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.hasDuplicates) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = "Duplicate term warning",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (c.vendorName.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Outlined.Business,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = c.vendorName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "COs & Ledger →",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun LedgerMiniMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlightColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold
            ),
            color = highlightColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnlinkedBillGroupCard(
    group: ContractGroup,
    onTrackClick: () -> Unit,
    onAuditBillsClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAuditBillsClick)
            .testTag("unlinked_contract_card_${group.key.take(24)}")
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (group.contractNo.isNotBlank()) MonoBadge(text = group.contractNo)
                    MonoBadge(
                        text = "${group.billCount} ${if (group.billCount == 1) "Bill" else "Bills"}",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Text(
                    text = "Claimed: ${formatCompactMmk(group.totalClaimedAmount)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = group.displayTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (group.supplierName.isNotBlank()) {
                Text(
                    text = group.supplierName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAuditBillsClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Audit Terms", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onTrackClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("track_contract_${group.contractNo}")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Track Contract", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun EmptyContractsLedgerCard(onAddContractClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.FolderCopy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp)
            )
            Text(
                text = "Start tracking your contracts",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Add original contract values, log additive or deductive change orders, and watch remaining balances update automatically as you scan bills.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onAddContractClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_add_contract_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add First Contract")
            }
        }
    }
}
