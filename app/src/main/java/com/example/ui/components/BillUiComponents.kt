package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BillDraft
import com.example.data.BillStatus
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmberPendingBg
import com.example.ui.theme.AmberPendingDarkBg
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.EmeraldReadyBg
import com.example.ui.theme.EmeraldReadyDarkBg
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SkyVerified
import com.example.ui.theme.SkyVerifiedBg
import com.example.ui.theme.SkyVerifiedDarkBg
import com.example.ui.theme.SlatePaid
import com.example.ui.theme.SlatePaidBg
import com.example.ui.theme.SlatePaidDarkBg

@Composable
fun statusColors(status: BillStatus): Pair<Color, Color> {
    val isDark = isSystemInDarkTheme()
    return when (status) {
        BillStatus.PENDING -> if (isDark) {
            AmberPendingDarkBg to Color(0xFFFDE68A)
        } else {
            AmberPendingBg to AmberPending
        }
        BillStatus.VERIFIED -> if (isDark) {
            SkyVerifiedDarkBg to Color(0xFFBAE6FD)
        } else {
            SkyVerifiedBg to SkyVerified
        }
        BillStatus.CPO_READY -> if (isDark) {
            EmeraldReadyDarkBg to Color(0xFFA7F3D0)
        } else {
            EmeraldReadyBg to EmeraldReady
        }
        BillStatus.PAID -> if (isDark) {
            SlatePaidDarkBg to Color(0xFFCBD5E1)
        } else {
            SlatePaidBg to SlatePaid
        }
    }
}

@Composable
fun BillStatusPill(status: BillStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = statusColors(status)
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MonoBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillDraftFormFields(
    draft: BillDraft,
    onDraftChange: (BillDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (draft.pdfFileName.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = "Attached PDF",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = draft.pdfFileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (draft.pdfPageCount > 0L) {
                            Text(
                                text = "${draft.pdfPageCount} pages attached",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = draft.billRegisterDate,
                onValueChange = { onDraftChange(draft.copy(billRegisterDate = it)) },
                label = { Text("Register Date *") },
                placeholder = { Text("17.12.26") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_register_date")
            )
            OutlinedTextField(
                value = draft.billNo,
                onValueChange = { onDraftChange(draft.copy(billNo = it)) },
                label = { Text("Bill No / Adv No *") },
                placeholder = { Text("W-1613/26") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_bill_no")
            )
        }

        OutlinedTextField(
            value = draft.shortDescription,
            onValueChange = { onDraftChange(draft.copy(shortDescription = it)) },
            label = { Text("Contract Description / Summary (အကြောင်းအရာအတိုချုပ်)") },
            placeholder = { Text("Hardcore & Crushed Rock Laying (80%) + Panel-07 & 08 Concrete") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_short_description")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = draft.requestedTermNos,
                onValueChange = { onDraftChange(draft.copy(requestedTermNos = it)) },
                label = { Text("Payment Term No(s)") },
                placeholder = { Text("No. 3, 11, 12") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("input_term_nos")
            )
            OutlinedTextField(
                value = draft.claimPercentage,
                onValueChange = { onDraftChange(draft.copy(claimPercentage = it)) },
                label = { Text("Claim %") },
                placeholder = { Text("18%") },
                singleLine = true,
                modifier = Modifier
                    .weight(0.8f)
                    .testTag("input_claim_percent")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = if (draft.claimAmount > 0L) draft.claimAmount.toString() else "",
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    onDraftChange(draft.copy(claimAmount = digits.toLongOrNull() ?: 0L))
                },
                label = { Text("Claim Amount (MMK)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_claim_amount")
            )
            OutlinedTextField(
                value = if (draft.totalContractAmount > 0L) draft.totalContractAmount.toString() else "",
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    onDraftChange(draft.copy(totalContractAmount = digits.toLongOrNull() ?: 0L))
                },
                label = { Text("Contract Total (MMK)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_contract_total")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = draft.contractNo,
                onValueChange = { onDraftChange(draft.copy(contractNo = it)) },
                label = { Text("Contract No") },
                placeholder = { Text("MBCCD/WC-371/2026") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("input_contract_no")
            )
            OutlinedTextField(
                value = draft.contractDate,
                onValueChange = { onDraftChange(draft.copy(contractDate = it)) },
                label = { Text("Contract Date") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_contract_date")
            )
        }

        OutlinedTextField(
            value = draft.projectName,
            onValueChange = { onDraftChange(draft.copy(projectName = it)) },
            label = { Text("Project Name / Location") },
            minLines = 1,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_project_name")
        )

        OutlinedTextField(
            value = draft.supplierName,
            onValueChange = { onDraftChange(draft.copy(supplierName = it)) },
            label = { Text("Supplier / Contractor *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_supplier_name")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = draft.letterRefNo,
                onValueChange = { onDraftChange(draft.copy(letterRefNo = it)) },
                label = { Text("Letter Ref No (စာအမှတ်)") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("input_letter_ref")
            )
            OutlinedTextField(
                value = draft.letterDate,
                onValueChange = { onDraftChange(draft.copy(letterDate = it)) },
                label = { Text("Letter Date") },
                singleLine = true,
                modifier = Modifier
                    .weight(0.8f)
                    .testTag("input_letter_date")
            )
        }

        OutlinedTextField(
            value = draft.remark,
            onValueChange = { onDraftChange(draft.copy(remark = it)) },
            label = { Text("Remark (မှတ်ချက်)") },
            placeholder = { Text("Bill - CPO ထုတ်ရန်") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_remark")
        )

        Spacer(Modifier.height(2.dp))
        Text(
            text = "Status",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BillStatus.entries.forEach { status ->
                FilterChip(
                    selected = draft.status == status,
                    onClick = { onDraftChange(draft.copy(status = status)) },
                    label = { Text(status.label) },
                    modifier = Modifier.testTag("status_chip_${status.name.lowercase()}")
                )
            }
        }
    }
}
