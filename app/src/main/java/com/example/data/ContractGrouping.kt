package com.example.data

import android.content.Context
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Represents a group of construction bills that belong to the same contract,
 * enabling quick auditing of which Payment Term No(s) are already claimed,
 * which remain unclaimed, and whether any duplicate term numbers exist.
 */
data class ContractGroup(
    val key: String,
    val contractNo: String,
    val contractDate: String,
    val displayTitle: String,
    val projectName: String,
    val supplierName: String,
    val bills: List<BillRecord>,
    val totalContractAmount: Long,
    val totalClaimedAmount: Long,
    val remainingAmount: Long,
    val claimedPercent: Double,
    val remainingPercent: Double,
    val claimedTermMap: Map<Int, List<BillRecord>>,
    val duplicateTerms: List<Int>,
    val unparsedTermTexts: List<String>,
    val hasPdfCount: Int
) {
    val billCount: Int get() = bills.size
    val claimedTermNumbers: List<Int> get() = claimedTermMap.keys.sorted()
    val highestClaimedTerm: Int get() = claimedTermNumbers.maxOrNull() ?: 0
    val defaultTotalTerms: Int get() = maxOf(12, highestClaimedTerm)
    val isFullyClaimed: Boolean
        get() = totalContractAmount > 0L && totalClaimedAmount >= totalContractAmount
    val hasRemainingBalance: Boolean
        get() = totalContractAmount > 0L && remainingAmount > 0L
    val hasDuplicates: Boolean get() = duplicateTerms.isNotEmpty()
    val isOverClaimed: Boolean
        get() = totalContractAmount > 0L && totalClaimedAmount > totalContractAmount

    fun remainingTermNumbers(totalTerms: Int): List<Int> {
        val safeTotal = maxOf(totalTerms, highestClaimedTerm).coerceAtLeast(1)
        val claimed = claimedTermMap.keys
        return (1..safeTotal).filter { it !in claimed }
    }

    fun formatClaimedSummary(): String =
        if (claimedTermNumbers.isEmpty()) "None yet" else formatNumberRanges(claimedTermNumbers)

    fun formatRemainingSummary(totalTerms: Int): String {
        val remaining = remainingTermNumbers(totalTerms)
        return if (remaining.isEmpty()) "All terms (1–$totalTerms) claimed" else formatNumberRanges(remaining)
    }

    fun buildAuditSummaryText(totalTerms: Int): String {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val sb = StringBuilder()
        sb.appendLine("Contract Audit Summary")
        sb.appendLine("Work: $displayTitle")
        if (contractNo.isNotBlank()) sb.appendLine("Contract No: $contractNo")
        if (contractDate.isNotBlank()) sb.appendLine("Contract Date: $contractDate")
        if (projectName.isNotBlank()) sb.appendLine("Project: $projectName")
        if (supplierName.isNotBlank()) sb.appendLine("Contractor: $supplierName")
        sb.appendLine("Bills Filed: $billCount")
        if (totalContractAmount > 0L) {
            sb.appendLine("Contract Total: ${fmt.format(totalContractAmount)} MMK")
            sb.appendLine("Claimed Total: ${fmt.format(totalClaimedAmount)} MMK (${claimedPercent.roundToInt()}%)")
            sb.appendLine("Remaining: ${fmt.format(remainingAmount.coerceAtLeast(0L))} MMK (${remainingPercent.roundToInt()}%)")
        } else if (totalClaimedAmount > 0L) {
            sb.appendLine("Claimed Total: ${fmt.format(totalClaimedAmount)} MMK")
        }
        sb.appendLine("Claimed Term No(s): ${formatClaimedSummary()}")
        sb.appendLine("Remaining Term No(s) (of $totalTerms): ${formatRemainingSummary(totalTerms)}")
        if (hasDuplicates) {
            sb.appendLine("WARNING - Duplicate Term No(s): ${duplicateTerms.joinToString(", ") { "No. $it" }}")
        }
        if (unparsedTermTexts.isNotEmpty()) {
            sb.appendLine("Other Term Notes: ${unparsedTermTexts.joinToString(" | ")}")
        }
        sb.appendLine()
        sb.appendLine("Bills:")
        bills.forEach { bill ->
            val amt = if (bill.claimAmount > 0L) "${fmt.format(bill.claimAmount)} MMK" else "-"
            val pct = bill.claimPercentage.ifBlank { "-" }
            val term = bill.requestedTermNos.ifBlank { "-" }
            sb.appendLine("• ${bill.billNo} (${bill.billRegisterDate}) | $term | $pct | $amt | ${bill.parsedStatus().label}")
        }
        return sb.toString().trimEnd()
    }
}

/**
 * Normalizes Myanmar Unicode digits (၀-၉) to ASCII digits (0-9).
 */
fun normalizeDigitsToAscii(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
        if (ch in '\u1040'..'\u1049') {
            sb.append(('0'.code + (ch.code - '\u1040'.code)).toChar())
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

private val RANGE_REGEX = Regex("""(\d{1,3})\s*(?:-|–|—|\bto\b)\s*(\d{1,3})""", RegexOption.IGNORE_CASE)
private val SINGLE_NUM_REGEX = Regex("""\d{1,3}""")

/**
 * Extracts integer payment term numbers from free-text entries like:
 * - "No. 3, 11, 12" -> {3, 11, 12}
 * - "Term 1-3 & 5" -> {1, 2, 3, 5}
 * - "No. 7 to 9" -> {7, 8, 9}
 * - "အမှတ် ၁၊ ၂၊ ၃" -> {1, 2, 3}
 */
fun parseTermNumbers(raw: String): Set<Int> {
    if (raw.isBlank()) return emptySet()
    val normalized = normalizeDigitsToAscii(raw)
        .replace("၊", ",")
        .replace("။", ",")
        .replace(";", ",")
        .replace("&", ",")
        .replace("/", ",")
    val result = linkedSetOf<Int>()
    var remainder = normalized

    RANGE_REGEX.findAll(normalized).forEach { match ->
        val start = match.groupValues[1].toIntOrNull()
        val end = match.groupValues[2].toIntOrNull()
        if (start != null && end != null && start in 1..200 && end in 1..200) {
            val lo = minOf(start, end)
            val hi = maxOf(start, end)
            if (hi - lo <= 50) {
                for (n in lo..hi) result.add(n)
            }
        }
    }
    remainder = RANGE_REGEX.replace(remainder, " ")

    SINGLE_NUM_REGEX.findAll(remainder).forEach { match ->
        val num = match.value.toIntOrNull()
        if (num != null && num in 1..200) {
            result.add(num)
        }
    }
    return result
}

/**
 * Formats a sorted list of integers into compact ranges, e.g. [1,2,3,5,7,8] -> "No. 1–3, 5, 7–8".
 */
fun formatNumberRanges(numbers: List<Int>): String {
    if (numbers.isEmpty()) return "-"
    val sorted = numbers.distinct().sorted()
    val parts = mutableListOf<String>()
    var start = sorted[0]
    var prev = sorted[0]
    for (i in 1 until sorted.size) {
        val current = sorted[i]
        if (current == prev + 1) {
            prev = current
        } else {
            parts.add(if (start == prev) "$start" else "$start–$prev")
            start = current
            prev = current
        }
    }
    parts.add(if (start == prev) "$start" else "$start–$prev")
    return "No. ${parts.joinToString(", ")}"
}

/**
 * Computes a stable grouping key for a bill's contract.
 * Prefers normalized contractNo; falls back to normalized projectName, then shortDescription.
 */
fun contractKeyForBill(bill: BillRecord): String {
    val cleanContract = normalizeDigitsToAscii(bill.contractNo)
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), "")
    if (cleanContract.isNotBlank()) return "c:$cleanContract"

    val cleanProject = bill.projectName
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), " ")
    if (cleanProject.isNotBlank()) return "p:$cleanProject"

    val cleanDesc = bill.shortDescription
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("\\s+"), " ")
        .take(60)
    if (cleanDesc.isNotBlank()) return "d:$cleanDesc"

    return "b:${bill.id}"
}

/**
 * Groups bills by contract and calculates claimed amounts, remaining balance,
 * claimed Payment Term No(s), and duplicate term alerts.
 */
fun groupBillsByContract(bills: List<BillRecord>): List<ContractGroup> {
    if (bills.isEmpty()) return emptyList()

    val grouped = bills.groupBy { contractKeyForBill(it) }
    return grouped.map { (key, contractBills) ->
        val contractNo = contractBills.firstOrNull { it.contractNo.isNotBlank() }?.contractNo.orEmpty()
        val contractDate = contractBills.firstOrNull { it.contractDate.isNotBlank() }?.contractDate.orEmpty()
        val projectName = contractBills.firstOrNull { it.projectName.isNotBlank() }?.projectName.orEmpty()
        val supplierName = contractBills.firstOrNull { it.supplierName.isNotBlank() }?.supplierName.orEmpty()

        // Lead with the contract's actual work scope / project name, never contractor name
        val displayTitle = projectName
            .ifBlank {
                contractBills.firstOrNull { it.shortDescription.isNotBlank() }?.shortDescription.orEmpty()
            }
            .ifBlank { contractNo }
            .ifBlank { supplierName.ifBlank { "Untitled Contract" } }

        val totalContract = contractBills.maxOfOrNull { it.totalContractAmount } ?: 0L
        val totalClaimed = contractBills.sumOf { it.claimAmount }
        val remaining = if (totalContract > 0L) (totalContract - totalClaimed).coerceAtLeast(0L) else 0L

        val claimedPct = when {
            totalContract > 0L -> ((totalClaimed.toDouble() / totalContract.toDouble()) * 100.0).coerceAtLeast(0.0)
            else -> {
                contractBills.sumOf { parsePercentageValue(it.claimPercentage) }
            }
        }
        val remainingPct = (100.0 - claimedPct).coerceAtLeast(0.0)

        val termMap = linkedMapOf<Int, MutableList<BillRecord>>()
        val unparsed = mutableListOf<String>()

        contractBills.forEach { bill ->
            val rawTerm = bill.requestedTermNos.trim()
            if (rawTerm.isNotEmpty()) {
                val parsed = parseTermNumbers(rawTerm)
                if (parsed.isEmpty()) {
                    unparsed.add("${bill.billNo}: $rawTerm")
                } else {
                    parsed.forEach { termNum ->
                        termMap.getOrPut(termNum) { mutableListOf() }.add(bill)
                    }
                }
            }
        }

        val sortedTermMap = termMap.toSortedMap()
        val duplicateTerms = sortedTermMap.filter { it.value.size > 1 }.keys.toList()

        ContractGroup(
            key = key,
            contractNo = contractNo,
            contractDate = contractDate,
            displayTitle = displayTitle,
            projectName = projectName,
            supplierName = supplierName,
            bills = contractBills,
            totalContractAmount = totalContract,
            totalClaimedAmount = totalClaimed,
            remainingAmount = remaining,
            claimedPercent = claimedPct,
            remainingPercent = remainingPct,
            claimedTermMap = sortedTermMap,
            duplicateTerms = duplicateTerms,
            unparsedTermTexts = unparsed,
            hasPdfCount = contractBills.count { it.hasAttachedPdf() }
        )
    }.sortedWith(
        compareByDescending<ContractGroup> { it.hasDuplicates }
            .thenByDescending { it.billCount }
            .thenByDescending { it.totalClaimedAmount }
            .thenBy { it.displayTitle.lowercase(Locale.US) }
    )
}

private fun parsePercentageValue(raw: String): Double {
    if (raw.isBlank()) return 0.0
    val normalized = normalizeDigitsToAscii(raw)
    val match = Regex("""\d+(?:\.\d+)?""").find(normalized)
    return match?.value?.toDoubleOrNull() ?: 0.0
}

/**
 * Lightweight local preference store for user-adjusted expected Payment Term counts
 * per contract, so auditing preferences survive app restarts without modifying Firestore rules.
 */
object ContractAuditPrefs {
    private const val PREFS_NAME = "contract_audit_prefs"
    private const val KEY_PREFIX = "total_terms_"

    fun getTotalTerms(context: Context, userId: String, contractKey: String, defaultValue: Int): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getInt("${KEY_PREFIX}${userId}_$contractKey", -1)
        return if (stored in 1..100) maxOf(stored, defaultValue.coerceAtLeast(1)) else defaultValue
    }

    fun getSavedTotalTermsOrNull(context: Context, userId: String, contractKey: String): Int? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getInt("${KEY_PREFIX}${userId}_$contractKey", -1)
        return if (stored in 1..100) stored else null
    }

    fun setTotalTerms(context: Context, userId: String, contractKey: String, count: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt("${KEY_PREFIX}${userId}_$contractKey", count.coerceIn(1, 100)).apply()
    }
}
