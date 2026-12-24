package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

@Keep
enum class ContractStatus(val label: String) {
    ACTIVE("Active"),
    ON_HOLD("On Hold"),
    COMPLETED("Completed"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String): ContractStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

@Keep
enum class ChangeOrderStatus(val label: String) {
    PROPOSED("Proposed"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String): ChangeOrderStatus =
            entries.firstOrNull { it.name == raw } ?: PROPOSED
    }
}

@Keep
@IgnoreExtraProperties
data class ContractRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contractNo: String = "",
    val title: String = "",
    val vendorName: String = "",
    val projectName: String = "",
    val contractDate: String = "",
    val originalValue: Long = 0L,
    val approvedChangeOrderTotal: Long = 0L,
    val expectedTotalTerms: Long = 12L,
    val status: String = ContractStatus.ACTIVE.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): ContractStatus = ContractStatus.fromRaw(status)

    val revisedContractValue: Long
        get() = (originalValue + approvedChangeOrderTotal).coerceAtLeast(0L)

    fun contractGroupKey(): String = contractKeyFromNoAndTitle(
        contractNo = contractNo,
        projectName = projectName,
        title = title,
        fallbackId = id
    )
}

data class ContractDraft(
    val contractNo: String = "",
    val title: String = "",
    val vendorName: String = "",
    val projectName: String = "",
    val contractDate: String = "",
    val originalValue: Long = 0L,
    val expectedTotalTerms: Int = 12,
    val status: ContractStatus = ContractStatus.ACTIVE,
    val notes: String = ""
)

@Keep
@IgnoreExtraProperties
data class ChangeOrderRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contractId: String = "",
    val changeOrderNo: String = "",
    val description: String = "",
    val amount: Long = 0L,
    val effectiveDate: String = "",
    val status: String = ChangeOrderStatus.PROPOSED.name,
    val remark: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): ChangeOrderStatus = ChangeOrderStatus.fromRaw(status)
}

data class ChangeOrderDraft(
    val changeOrderNo: String = "",
    val description: String = "",
    val amount: Long = 0L,
    val effectiveDate: String = "",
    val status: ChangeOrderStatus = ChangeOrderStatus.PROPOSED,
    val remark: String = ""
)

/**
 * Combined ledger view uniting a persisted [ContractRecord] with any matching bills
 * from the Bill Register so balances always reflect original value + change orders - claims.
 */
data class ContractLedgerEntry(
    val contract: ContractRecord,
    val linkedGroup: ContractGroup?
) {
    val linkedBills: List<BillRecord> get() = linkedGroup?.bills.orEmpty()
    val billCount: Int get() = linkedBills.size
    val totalClaimedAmount: Long get() = linkedGroup?.totalClaimedAmount ?: 0L
    val revisedContractValue: Long get() = contract.revisedContractValue
    val remainingBalance: Long get() = revisedContractValue - totalClaimedAmount
    val hasRemainingBalance: Boolean get() = revisedContractValue > 0L && remainingBalance > 0L
    val isOverClaimed: Boolean get() = revisedContractValue > 0L && remainingBalance < 0L
    val isFullyClaimed: Boolean get() = revisedContractValue > 0L && remainingBalance <= 0L
    val claimedPercent: Double
        get() = if (revisedContractValue > 0L) {
            ((totalClaimedAmount.toDouble() / revisedContractValue.toDouble()) * 100.0).coerceAtLeast(0.0)
        } else {
            linkedGroup?.claimedPercent ?: 0.0
        }
    val hasDuplicates: Boolean get() = linkedGroup?.hasDuplicates == true
    val displayTitle: String
        get() = contract.title
            .ifBlank { contract.projectName }
            .ifBlank { contract.contractNo }
            .ifBlank { "Untitled Contract" }
}

fun contractKeyFromNoAndTitle(
    contractNo: String,
    projectName: String,
    title: String,
    fallbackId: String
): String {
    val cleanContract = normalizeDigitsToAscii(contractNo)
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), "")
    if (cleanContract.isNotBlank()) return "c:$cleanContract"

    val cleanProject = projectName
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), " ")
    if (cleanProject.isNotBlank()) return "p:$cleanProject"

    val cleanTitle = title
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), " ")
        .take(60)
    if (cleanTitle.isNotBlank()) return "d:$cleanTitle"

    return "k:$fallbackId"
}

fun formatSignedMmk(amount: Long): String {
    if (amount == 0L) return "0 MMK"
    val formatter = NumberFormat.getNumberInstance(Locale.US)
    val prefix = if (amount > 0L) "+" else "-"
    return "$prefix${formatter.format(abs(amount))} MMK"
}

fun formatBalanceMmk(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US)
    return if (amount < 0L) {
        "-${formatter.format(abs(amount))} MMK"
    } else {
        "${formatter.format(amount)} MMK"
    }
}
