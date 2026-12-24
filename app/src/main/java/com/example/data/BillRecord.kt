package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

@Keep
enum class BillStatus(val label: String, val labelMm: String) {
    PENDING("Pending", "စစ်ဆေးဆဲ"),
    VERIFIED("Verified", "စစ်ဆေးပြီး"),
    CPO_READY("CPO Ready", "CPO ထုတ်ရန်"),
    PAID("Paid", "ငွေချေပြီး");

    companion object {
        fun fromRaw(raw: String): BillStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class BillRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val billRegisterDate: String = "",
    val billNo: String = "",
    val supplierName: String = "",
    val contractNo: String = "",
    val contractDate: String = "",
    val projectName: String = "",
    val letterRefNo: String = "",
    val letterDate: String = "",
    val requestedTermNos: String = "",
    val shortDescription: String = "",
    val claimPercentage: String = "",
    val claimAmount: Long = 0L,
    val totalContractAmount: Long = 0L,
    val remark: String = "",
    val status: String = BillStatus.PENDING.name,
    val pdfFileName: String = "",
    val pdfLocalPath: String = "",
    val pdfPageCount: Long = 0L,
    val pdfSizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): BillStatus = BillStatus.fromRaw(status)

    fun hasAttachedPdf(): Boolean = pdfLocalPath.isNotBlank()
}

data class BillDraft(
    val billRegisterDate: String = "",
    val billNo: String = "",
    val supplierName: String = "",
    val contractNo: String = "",
    val contractDate: String = "",
    val projectName: String = "",
    val letterRefNo: String = "",
    val letterDate: String = "",
    val requestedTermNos: String = "",
    val shortDescription: String = "",
    val claimPercentage: String = "",
    val claimAmount: Long = 0L,
    val totalContractAmount: Long = 0L,
    val remark: String = "",
    val status: BillStatus = BillStatus.PENDING,
    val pdfFileName: String = "",
    val pdfLocalPath: String = "",
    val pdfPageCount: Long = 0L,
    val pdfSizeBytes: Long = 0L
)

fun formatMmk(amount: Long): String {
    if (amount <= 0L) return "-"
    val formatter = NumberFormat.getNumberInstance(Locale.US)
    return "${formatter.format(amount)} MMK"
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

/**
 * Exact data extracted from the Grand Avenue Road (GR-P01 to 10) Right Side PDF
 * so users can load and test the register layout immediately before scanning their own files.
 */
fun sampleGrandAvenueDraft(): BillDraft = BillDraft(
    billRegisterDate = "17.12.26",
    billNo = "W-1613/26",
    supplierName = "Aung Myin Pyae Sone",
    contractNo = "MBCCD/WC-371/2026",
    contractDate = "22 Oct 2026",
    projectName = "AUD Project, WCR to Myo Pat Lann, Grand Avenue Road (GR-P01 to 10) Right Side",
    letterRefNo = "AMPS/စီမံ/ဒီဇင်ဘာလ/၂၀၂၆ (၁၆၃)",
    letterDate = "16 Dec 2026",
    requestedTermNos = "No. 3, 11, 12",
    shortDescription = "Hardcore & Crushed Rock Laying Work (80%) 6% + Panel-07 & 08 (5464 Sft) Concrete Casting, Joint Cutting & Joint Sealant 12%",
    claimPercentage = "18%",
    claimAmount = 22_770_000L,
    totalContractAmount = 126_500_000L,
    remark = "Bill - CPO ထုတ်ရန်",
    status = BillStatus.CPO_READY,
    pdfFileName = "Grand_AvenueRoad_Rock80_P07to08.pdf",
    pdfLocalPath = "",
    pdfPageCount = 28L,
    pdfSizeBytes = 0L
)
