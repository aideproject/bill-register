package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ChangeOrderDraft
import com.example.data.ChangeOrderStatus
import com.example.data.ContractDraft
import com.example.data.ContractStatus
import com.example.data.normalizeDigitsToAscii
import kotlin.math.abs

@Composable
fun ContractStatusPill(status: ContractStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        ContractStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        ContractStatus.ON_HOLD -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ContractStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        ContractStatus.CLOSED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ChangeOrderStatusPill(status: ChangeOrderStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        ChangeOrderStatus.APPROVED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        ChangeOrderStatus.PROPOSED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ChangeOrderStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ContractFormDialog(
    title: String,
    initialDraft: ContractDraft,
    isSaving: Boolean,
    confirmLabel: String = "Save Contract",
    onDismiss: () -> Unit,
    onConfirm: (ContractDraft) -> Unit
) {
    var contractNo by remember(initialDraft) { mutableStateOf(initialDraft.contractNo) }
    var workTitle by remember(initialDraft) { mutableStateOf(initialDraft.title) }
    var vendorName by remember(initialDraft) { mutableStateOf(initialDraft.vendorName) }
    var projectName by remember(initialDraft) { mutableStateOf(initialDraft.projectName) }
    var contractDate by remember(initialDraft) { mutableStateOf(initialDraft.contractDate) }
    var originalValueText by remember(initialDraft) {
        mutableStateOf(if (initialDraft.originalValue > 0L) initialDraft.originalValue.toString() else "")
    }
    var expectedTermsText by remember(initialDraft) {
        mutableStateOf(initialDraft.expectedTotalTerms.coerceIn(1, 200).toString())
    }
    var status by remember(initialDraft) { mutableStateOf(initialDraft.status) }
    var notes by remember(initialDraft) { mutableStateOf(initialDraft.notes) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = contractNo,
                    onValueChange = { contractNo = it; errorMessage = null },
                    label = { Text("Contract No *") },
                    placeholder = { Text("e.g., MBCCD/WC-371/2026") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_form_no_input")
                )
                OutlinedTextField(
                    value = workTitle,
                    onValueChange = { workTitle = it; errorMessage = null },
                    label = { Text("Work Scope / Title *") },
                    placeholder = { Text("Concrete road & drainage works") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_form_title_input")
                )
                OutlinedTextField(
                    value = originalValueText,
                    onValueChange = { raw ->
                        originalValueText = normalizeDigitsToAscii(raw).filter { it.isDigit() }.take(13)
                    },
                    label = { Text("Original Value (MMK)") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_form_original_value_input")
                )
                OutlinedTextField(
                    value = vendorName,
                    onValueChange = { vendorName = it },
                    label = { Text("Vendor / Contractor") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_form_vendor_input")
                )
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project / Location") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_form_project_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = contractDate,
                        onValueChange = { contractDate = it },
                        label = { Text("Contract Date") },
                        placeholder = { Text("22 Oct 2026") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("contract_form_date_input")
                    )
                    OutlinedTextField(
                        value = expectedTermsText,
                        onValueChange = { raw ->
                            expectedTermsText = normalizeDigitsToAscii(raw).filter { it.isDigit() }.take(3)
                        },
                        label = { Text("Terms") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.7f)
                            .testTag("contract_form_terms_input")
                    )
                }

                Text(
                    text = "Status",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ContractStatus.entries.forEach { option ->
                        FilterChip(
                            selected = status == option,
                            onClick = { status = option },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("contract_form_status_${option.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Audit Remarks") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_form_notes_input")
                )

                val err = errorMessage
                if (err != null) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val no = contractNo.trim()
                    val t = workTitle.trim()
                    when {
                        no.isEmpty() -> errorMessage = "Contract No is required."
                        t.isEmpty() -> errorMessage = "Work scope / title is required."
                        else -> {
                            onConfirm(
                                ContractDraft(
                                    contractNo = no,
                                    title = t,
                                    vendorName = vendorName.trim(),
                                    projectName = projectName.trim(),
                                    contractDate = contractDate.trim(),
                                    originalValue = originalValueText.toLongOrNull() ?: 0L,
                                    expectedTotalTerms = (expectedTermsText.toIntOrNull() ?: 12).coerceIn(1, 200),
                                    status = status,
                                    notes = notes.trim()
                                )
                            )
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("contract_form_save_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ChangeOrderFormDialog(
    title: String,
    initialDraft: ChangeOrderDraft,
    isSaving: Boolean,
    confirmLabel: String = "Save CO",
    onDismiss: () -> Unit,
    onConfirm: (ChangeOrderDraft) -> Unit
) {
    var coNo by remember(initialDraft) { mutableStateOf(initialDraft.changeOrderNo) }
    var description by remember(initialDraft) { mutableStateOf(initialDraft.description) }
    var isDeduction by remember(initialDraft) { mutableStateOf(initialDraft.amount < 0L) }
    var amountText by remember(initialDraft) {
        val absVal = abs(initialDraft.amount)
        mutableStateOf(if (absVal > 0L) absVal.toString() else "")
    }
    var effectiveDate by remember(initialDraft) { mutableStateOf(initialDraft.effectiveDate) }
    var status by remember(initialDraft) { mutableStateOf(initialDraft.status) }
    var remark by remember(initialDraft) { mutableStateOf(initialDraft.remark) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = coNo,
                    onValueChange = { coNo = it; errorMessage = null },
                    label = { Text("Change Order No *") },
                    placeholder = { Text("e.g., CO-01") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("co_form_no_input")
                )

                Text(
                    text = "Adjustment Type",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isDeduction,
                        onClick = { isDeduction = false },
                        label = { Text("Addition (+)") },
                        modifier = Modifier.testTag("co_form_type_addition")
                    )
                    FilterChip(
                        selected = isDeduction,
                        onClick = { isDeduction = true },
                        label = { Text("Deduction (-)") },
                        modifier = Modifier.testTag("co_form_type_deduction")
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        amountText = normalizeDigitsToAscii(raw).filter { it.isDigit() }.take(13)
                        errorMessage = null
                    },
                    label = { Text("Amount (MMK) *") },
                    placeholder = { Text("e.g., 14500000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("co_form_amount_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorMessage = null },
                    label = { Text("Description / Scope *") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("co_form_description_input")
                )

                OutlinedTextField(
                    value = effectiveDate,
                    onValueChange = { effectiveDate = it },
                    label = { Text("Effective Date") },
                    placeholder = { Text("15 Dec 2026") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("co_form_date_input")
                )

                Text(
                    text = "Approval Status",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChangeOrderStatus.entries.forEach { option ->
                        FilterChip(
                            selected = status == option,
                            onClick = { status = option },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("co_form_status_${option.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    label = { Text("Approval / Letter Remark") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("co_form_remark_input")
                )

                val err = errorMessage
                if (err != null) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val number = coNo.trim()
                    val desc = description.trim()
                    val rawAmt = amountText.toLongOrNull() ?: 0L
                    when {
                        number.isEmpty() -> errorMessage = "Change order No is required."
                        desc.isEmpty() -> errorMessage = "Description is required."
                        rawAmt <= 0L -> errorMessage = "Enter an amount greater than 0."
                        else -> {
                            val signed = if (isDeduction) -rawAmt else rawAmt
                            onConfirm(
                                ChangeOrderDraft(
                                    changeOrderNo = number,
                                    description = desc,
                                    amount = signed,
                                    effectiveDate = effectiveDate.trim(),
                                    status = status,
                                    remark = remark.trim()
                                )
                            )
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("co_form_save_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("Cancel")
            }
        }
    )
}
