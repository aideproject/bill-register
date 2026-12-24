package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BillRecord
import com.example.data.BillStatus
import com.example.data.formatMmk
import com.example.ui.BillSortOption
import com.example.ui.theme.AmberPending
import com.example.ui.theme.BlueprintNavy
import com.example.ui.theme.BlueprintNavyDark
import com.example.ui.theme.BlueprintTeal
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SkyVerified
import com.example.ui.theme.SlatePaid
import java.util.Locale

private fun statusAccentColor(status: BillStatus): Color = when (status) {
    BillStatus.PENDING -> AmberPending
    BillStatus.VERIFIED -> SkyVerified
    BillStatus.CPO_READY -> EmeraldReady
    BillStatus.PAID -> SlatePaid
}

@Composable
fun DashboardHeroCard(
    allBills: List<BillRecord>,
    onQuickFilterStatus: (BillStatus?) -> Unit,
    onTogglePdfOnly: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalClaim = remember(allBills) { allBills.sumOf { it.claimAmount } }
    val totalContract = remember(allBills) { allBills.sumOf { it.totalContractAmount } }
    val pdfCount = remember(allBills) { allBills.count { it.hasAttachedPdf() } }
    val activeCount = remember(allBills) {
        allBills.count { it.parsedStatus() == BillStatus.PENDING || it.parsedStatus() == BillStatus.CPO_READY }
    }
    val claimRatio = remember(totalClaim, totalContract) {
        if (totalContract > 0L) (totalClaim.toFloat() / totalContract.toFloat()).coerceIn(0f, 1f) else 0f
    }

    val statusCounts = remember(allBills) {
        BillStatus.entries.associateWith { status ->
            allBills.count { it.parsedStatus() == status }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(BlueprintNavyDark, BlueprintNavy, BlueprintTeal)
                )
            )
            .drawBehind {
                // Subtle architectural blueprint grid overlay
                val step = 28.dp.toPx()
                val lineColor = Color.White.copy(alpha = 0.06f)
                var x = step
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOTAL CLAIMED AMOUNT",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (totalClaim > 0L) formatMmk(totalClaim) else "0 MMK",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (totalContract > 0L) {
                        Spacer(Modifier.height(2.dp))
                        val pctText = String.format(Locale.US, "%.1f%%", claimRatio * 100f)
                        Text(
                            text = "$pctText of ${formatCompactMmk(totalContract)} contract value",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "${allBills.size} ${if (allBills.size == 1) "Bill" else "Bills"}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Stacked workflow status bar
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    val total = allBills.size.coerceAtLeast(1)
                    if (allBills.isNotEmpty()) {
                        BillStatus.entries.forEach { status ->
                            val count = statusCounts[status] ?: 0
                            if (count > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(count.toFloat() / total.toFloat())
                                        .fillMaxHeight()
                                        .background(statusAccentColor(status))
                                )
                            }
                        }
                    }
                }

                // Compact status legend row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(BillStatus.entries) { status ->
                        val count = statusCounts[status] ?: 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onQuickFilterStatus(status) }
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusAccentColor(status))
                            )
                            Text(
                                text = "${status.label} $count",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            // 3 Interactive Mini-KPI Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatTile(
                    label = "Total Bills",
                    value = allBills.size.toString(),
                    onClick = { onQuickFilterStatus(null) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_kpi_total")
                )
                HeroStatTile(
                    label = "Action Needed",
                    value = activeCount.toString(),
                    onClick = { onQuickFilterStatus(BillStatus.PENDING) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_kpi_active")
                )
                HeroStatTile(
                    label = "PDFs Saved",
                    value = pdfCount.toString(),
                    onClick = onTogglePdfOnly,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_kpi_pdfs")
                )
            }
        }
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun matchesSearchQuery(query: String, vararg fields: String): Boolean {
    val trimmed = query.trim().lowercase()
    if (trimmed.isEmpty()) return true
    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val normalizedFields = fields.map { it.lowercase() }
    return tokens.all { token ->
        normalizedFields.any { field -> field.contains(token) }
    }
}

@Composable
fun VendorContractSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search vendor name or contract no...",
    searchContentDescription: String = "Search by vendor name or contract number",
    testTag: String = "search_input",
    clearTestTag: String = "clear_search_button",
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = searchContentDescription
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag(clearTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = "Clear search"
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
fun SearchAndFilterControls(
    searchQuery: String,
    selectedStatus: BillStatus?,
    selectedSupplier: String?,
    selectedContractNo: String?,
    pdfOnly: Boolean,
    sortOption: BillSortOption,
    suppliers: List<String>,
    contractNumbers: List<String>,
    statusCounts: Map<BillStatus, Int>,
    totalBillCount: Int,
    filteredCount: Int,
    onSearchChange: (String) -> Unit,
    onSelectStatus: (BillStatus?) -> Unit,
    onSelectSupplier: (String?) -> Unit,
    onSelectContractNo: (String?) -> Unit,
    onTogglePdfOnly: () -> Unit,
    onSelectSort: (BillSortOption) -> Unit,
    onClearAllFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showSupplierMenu by remember { mutableStateOf(false) }
    var showContractMenu by remember { mutableStateOf(false) }
    val hasActiveFilters = searchQuery.isNotBlank() ||
        selectedStatus != null ||
        selectedSupplier != null ||
        selectedContractNo != null ||
        pdfOnly

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        VendorContractSearchBar(
            query = searchQuery,
            onQueryChange = onSearchChange,
            placeholder = "Search vendor name or contract no...",
            searchContentDescription = "Search bills by vendor name or contract number",
            testTag = "search_bills_input",
            clearTestTag = "clear_search_button"
        )

        // Status filter row
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedStatus == null,
                    onClick = { onSelectStatus(null) },
                    label = { Text("All ($totalBillCount)") },
                    modifier = Modifier.testTag("filter_chip_all")
                )
            }
            items(BillStatus.entries) { status ->
                val count = statusCounts[status] ?: 0
                FilterChip(
                    selected = selectedStatus == status,
                    onClick = { onSelectStatus(status) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusAccentColor(status))
                        )
                    },
                    label = { Text("${status.label} ($count)") },
                    modifier = Modifier.testTag("filter_chip_${status.name.lowercase()}")
                )
            }
        }

        // Secondary filter & sort row (Sort, Supplier dropdown, PDF-only)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Box {
                    FilterChip(
                        selected = sortOption != BillSortOption.NEWEST,
                        onClick = { showSortMenu = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        },
                        label = { Text("Sort: ${sortOption.label}") },
                        modifier = Modifier.testTag("sort_dropdown_chip")
                    )
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        BillSortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (option == sortOption) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSelectSort(option)
                                    showSortMenu = false
                                },
                                modifier = Modifier.testTag("sort_option_${option.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (suppliers.isNotEmpty()) {
                item {
                    Box {
                        FilterChip(
                            selected = selectedSupplier != null,
                            onClick = { showSupplierMenu = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Business,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                                )
                            },
                            label = {
                                Text(
                                    text = selectedSupplier ?: "Vendor",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("supplier_filter_chip")
                        )
                        DropdownMenu(
                            expanded = showSupplierMenu,
                            onDismissRequest = { showSupplierMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Vendors") },
                                onClick = {
                                    onSelectSupplier(null)
                                    showSupplierMenu = false
                                }
                            )
                            suppliers.forEach { supplier ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = supplier,
                                            fontWeight = if (supplier == selectedSupplier) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        onSelectSupplier(supplier)
                                        showSupplierMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (contractNumbers.isNotEmpty()) {
                item {
                    Box {
                        FilterChip(
                            selected = selectedContractNo != null,
                            onClick = { showContractMenu = true },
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
                            modifier = Modifier.testTag("contract_no_filter_chip")
                        )
                        DropdownMenu(
                            expanded = showContractMenu,
                            onDismissRequest = { showContractMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Contracts") },
                                onClick = {
                                    onSelectContractNo(null)
                                    showContractMenu = false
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
                                        onSelectContractNo(contractNo)
                                        showContractMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                FilterChip(
                    selected = pdfOnly,
                    onClick = onTogglePdfOnly,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    },
                    label = { Text("PDF Attached") },
                    modifier = Modifier.testTag("filter_chip_pdf_only")
                )
            }
        }

        // Result count & clear action bar
        if (totalBillCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hasActiveFilters) {
                        "Showing $filteredCount of $totalBillCount bills"
                    } else {
                        "All Registered Bills ($totalBillCount)"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasActiveFilters) {
                    TextButton(
                        onClick = onClearAllFilters,
                        modifier = Modifier.testTag("clear_all_filters_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FilterAltOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                }
            }
        }
    }
}

@Composable
fun BillLedgerCard(
    bill: BillRecord,
    onClick: () -> Unit,
    onOpenPdf: () -> Unit,
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val status = bill.parsedStatus()
    val accent = statusAccentColor(status)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("bill_card_${bill.billNo}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Crisp left workflow accent stripe
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        MonoBadge(text = bill.billNo)
                        Text(
                            text = bill.billRegisterDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BillStatusPill(status = status)
                        if (onDeleteClick != null) {
                            IconButton(
                                onClick = onDeleteClick,
                                modifier = Modifier.testTag("card_delete_${bill.billNo}")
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

                Spacer(Modifier.height(10.dp))

                // Primary headline: Contract work summary / short description
                val contractHeadline = bill.shortDescription
                    .ifBlank { bill.projectName }
                    .ifBlank { bill.contractNo }
                    .ifBlank { bill.supplierName }
                Text(
                    text = contractHeadline,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = MaterialTheme.typography.titleMedium.lineHeight
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (bill.contractNo.isNotBlank() || bill.requestedTermNos.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (bill.contractNo.isNotBlank()) {
                            Text(
                                text = bill.contractNo,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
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

                // Secondary subtle metadata: Supplier / Contractor name (not primary headline)
                if (bill.supplierName.isNotBlank() && contractHeadline != bill.supplierName) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Business,
                            contentDescription = "Contractor",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = bill.supplierName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bill.hasAttachedPdf()) {
                        Surface(
                            onClick = onOpenPdf,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("card_open_pdf_${bill.billNo}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = "Open attached PDF",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "PDF • ${bill.pdfPageCount}p",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = "No local PDF",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (bill.pdfFileName.isNotBlank()) "No local PDF" else "Manual entry",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val amountLabel = buildString {
                        if (bill.claimPercentage.isNotBlank()) {
                            append(bill.claimPercentage)
                            append(" • ")
                        }
                        append(formatMmk(bill.claimAmount))
                    }
                    Text(
                        text = amountLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

fun formatCompactMmk(amount: Long): String {
    return if (amount >= 1_000_000_000L) {
        String.format(Locale.US, "%.2fB MMK", amount / 1_000_000_000.0)
    } else if (amount >= 1_000_000L) {
        String.format(Locale.US, "%.1fM MMK", amount / 1_000_000.0)
    } else if (amount >= 1_000L) {
        String.format(Locale.US, "%.0fK MMK", amount / 1_000.0)
    } else {
        "$amount MMK"
    }
}
