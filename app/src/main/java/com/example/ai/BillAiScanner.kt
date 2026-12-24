package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.BillDraft
import com.example.data.BillStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "BillAiScanner"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class ScanMode(
    val label: String,
    val description: String,
    val maxPages: Int
) {
    KEY_PAGES(
        label = "Key Pages (Fast)",
        description = "First 4 + last 4 pages (tracking sheet, cover letter, contract & terms)",
        maxPages = 8
    ),
    DEEP_SCAN(
        label = "Deep Scan (Up to 12p)",
        description = "First 5 + middle samples + last 5 pages for large multi-section PDFs",
        maxPages = 12
    )
}

data class AiScanMeta(
    val pagesAnalyzed: Int,
    val totalPages: Int,
    val analyzedPageNumbers: List<Int>,
    val modelUsed: String,
    val usedFallback: Boolean,
    val durationMs: Long,
    val aiNotes: String = "",
    val amountWarning: String? = null
)

data class BillScanResult(
    val draft: BillDraft,
    val meta: AiScanMeta
)

data class ScanProgress(
    val stepIndex: Int,
    val message: String,
    val pagesCount: Int = 0
)

private data class ModelAttemptResult(
    val text: String,
    val modelName: String,
    val usedFallback: Boolean
)

class BillAiScanner {

    private val extractionSystemInstruction = content {
        text(
            """
            You are an expert Myanmar construction bill register assistant.
            You extract structured accounting and contract register records from scanned construction bill PDFs containing English and Myanmar (Burmese) text, handwritten entries, rubber stamps, and rotated tracking tables.

            Rules:
            1. Page 1 may be rotated 90 degrees clockwise or counter-clockwise. Read Bill No / Adv No (e.g., W-1613/26), Supplier / Contractor Name, handwritten Register Date (Actual Start Date), and Remark carefully.
            2. Examine the cover letter (စာအမှတ်, ရက်စွဲ, work summary, claimed percentage, and claimed MMK amount) and the contract pages (Contract No, Contract Date, Total Contract Cost, and highlighted/checked Payment Term rows representing what is currently claimed in this bill).
            3. For shortDescription, write a clear, concise headline summarizing the contract's actual work scope and claimed items (e.g., "Hardcore & Crushed Rock Laying (80%) 6% + Panel-07 & 08 Concrete Casting & Joint Sealant 12%"). Do NOT lead with the contractor company name.
            4. Convert Myanmar digits (၀-၉) in money amounts and integer fields to plain ASCII integers without commas or currency symbols.
            5. Preserve Burmese reference numbers, remarks, and technical descriptions accurately in Unicode.
            6. If a field is genuinely absent or unreadable, return "" for strings and 0 for integer amounts. Never guess or fabricate amounts.
            7. In aiNotes, briefly flag any rotated pages, unclear handwritten values, or discrepancies between the cover letter and contract table. Leave aiNotes empty if everything is clear.
            """.trimIndent()
        )
    }

    private val billExtractionSchema = Schema.obj(
        properties = mapOf(
            "billRegisterDate" to Schema.string(
                description = "Bill register or tracking sheet actual date (e.g., 17.12.26). If handwritten, read carefully."
            ),
            "billNo" to Schema.string(
                description = "Bill No or Advance No (e.g., W-1613/26)."
            ),
            "supplierName" to Schema.string(
                description = "Contractor or supplier name (e.g., Aung Myin Pyae Sone)."
            ),
            "contractNo" to Schema.string(
                description = "Contract agreement reference number (e.g., MBCCD/WC-371/2026)."
            ),
            "contractDate" to Schema.string(
                description = "Date the contract agreement was signed."
            ),
            "projectName" to Schema.string(
                description = "Project name, road name, and panel range."
            ),
            "letterRefNo" to Schema.string(
                description = "Contractor claim letter reference number (စာအမှတ်)."
            ),
            "letterDate" to Schema.string(
                description = "Contractor claim letter date (ရက်စွဲ)."
            ),
            "requestedTermNos" to Schema.string(
                description = "Payment Term item numbers claimed in this bill (e.g., No. 3, 11, 12). Look for highlighted rows in the payment term table and match against the cover letter."
            ),
            "shortDescription" to Schema.string(
                description = "Concise headline summarizing the contract work scope, claimed items, percentage breakdown, and panels. Do NOT lead with the contractor company name."
            ),
            "claimPercentage" to Schema.string(
                description = "Total percentage claimed in this bill (e.g., 18%)."
            ),
            "claimAmount" to Schema.integer(
                description = "Claimed bill amount in MMK as a plain integer without commas (e.g., 22770000). Use 0 if absent."
            ),
            "totalContractAmount" to Schema.integer(
                description = "Total contract value in MMK as a plain integer without commas (e.g., 126500000). Use 0 if absent."
            ),
            "remark" to Schema.string(
                description = "Remark from the bill tracking sheet (e.g., Bill - CPO ထုတ်ရန်) or notable handwritten note."
            ),
            "aiNotes" to Schema.string(
                description = "Brief note flagging unclear handwriting, rotated tracking sheets, or mismatches. Empty string if clear."
            )
        ),
        optionalProperties = listOf(
            "contractNo",
            "contractDate",
            "projectName",
            "letterRefNo",
            "letterDate",
            "requestedTermNos",
            "shortDescription",
            "claimPercentage",
            "claimAmount",
            "totalContractAmount",
            "remark",
            "aiNotes"
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        temperature = 0.1f
        responseMimeType = "application/json"
        responseSchema = billExtractionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            systemInstruction = extractionSystemInstruction,
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            systemInstruction = extractionSystemInstruction,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun runWithFallback(
        onFallback: () -> Unit = {},
        block: suspend (GenerativeModel) -> String
    ): ModelAttemptResult {
        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
            return ModelAttemptResult(text = text, modelName = PRIMARY_MODEL_NAME, usedFallback = false)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        onFallback()
        val text = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        return ModelAttemptResult(text = text, modelName = FALLBACK_MODEL_NAME, usedFallback = true)
    }

    /**
     * Renders key pages of a construction bill PDF and extracts structured bill details,
     * amounts, and contract summaries via Firebase AI Logic with split-timeout failover.
     */
    suspend fun scanBillPdf(
        pdfFile: File,
        originalFileName: String,
        totalPages: Int,
        fileSizeBytes: Long,
        scanMode: ScanMode = ScanMode.KEY_PAGES,
        onProgress: (ScanProgress) -> Unit
    ): Result<BillScanResult> {
        val renderedPages = mutableListOf<Bitmap>()
        val startedAt = System.currentTimeMillis()
        return try {
            onProgress(
                ScanProgress(
                    stepIndex = 1,
                    message = "Rendering ${scanMode.label.lowercase()} from PDF...",
                    pagesCount = totalPages
                )
            )
            val pageImages = withContext(Dispatchers.IO) {
                renderKeyPages(pdfFile, scanMode)
            }
            renderedPages.addAll(pageImages.map { it.second })

            if (pageImages.isEmpty()) {
                return Result.failure(
                    IOException("Could not render pages from this PDF. It may be corrupted or password-protected.")
                )
            }

            val analyzedPageNumbers = pageImages.map { it.first }
            val effectiveTotalPages = if (totalPages > 0) totalPages else pageImages.size

            onProgress(
                ScanProgress(
                    stepIndex = 2,
                    message = "Analyzing ${pageImages.size} of $effectiveTotalPages pages with AI...",
                    pagesCount = pageImages.size
                )
            )

            val promptContent = content {
                text(
                    "Extract the construction bill register fields, amounts, and contract summary from these ${pageImages.size} pages (total PDF pages: $effectiveTotalPages). File name: \"$originalFileName\"."
                )
                for ((pageNum, bitmap) in pageImages) {
                    text("--- PDF Page $pageNum of $effectiveTotalPages ---")
                    image(bitmap)
                }
            }

            val attempt = runWithFallback(
                onFallback = {
                    onProgress(
                        ScanProgress(
                            stepIndex = 2,
                            message = "Primary model busy — switching to fast backup model...",
                            pagesCount = pageImages.size
                        )
                    )
                }
            ) { model ->
                val buffer = StringBuilder()
                var lastReportLen = 0
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        if (buffer.length - lastReportLen >= 180) {
                            lastReportLen = buffer.length
                            onProgress(
                                ScanProgress(
                                    stepIndex = 3,
                                    message = "Extracting bill fields & contract summary...",
                                    pagesCount = pageImages.size
                                )
                            )
                        }
                    }
                }
                buffer.toString()
            }

            if (attempt.text.isBlank()) {
                return Result.failure(
                    IllegalStateException("AI returned an empty response. Please retry.")
                )
            }

            onProgress(
                ScanProgress(
                    stepIndex = 3,
                    message = "Validating amounts and contract summary...",
                    pagesCount = pageImages.size
                )
            )

            val json = JSONObject(attempt.text)
            val claimAmount = parseSafeLong(json, "claimAmount")
            val totalContractAmount = parseSafeLong(json, "totalContractAmount")
            val claimPercentage = json.optString("claimPercentage", "").trim()
            val remark = json.optString("remark", "").trim()
            val aiNotes = json.optString("aiNotes", "").trim()
            val amountWarning = computeAmountWarning(claimAmount, totalContractAmount, claimPercentage)

            val draft = BillDraft(
                billRegisterDate = json.optString("billRegisterDate", "").trim(),
                billNo = json.optString("billNo", "").trim(),
                supplierName = json.optString("supplierName", "").trim(),
                contractNo = json.optString("contractNo", "").trim(),
                contractDate = json.optString("contractDate", "").trim(),
                projectName = json.optString("projectName", "").trim(),
                letterRefNo = json.optString("letterRefNo", "").trim(),
                letterDate = json.optString("letterDate", "").trim(),
                requestedTermNos = json.optString("requestedTermNos", "").trim(),
                shortDescription = json.optString("shortDescription", "").trim(),
                claimPercentage = claimPercentage,
                claimAmount = claimAmount,
                totalContractAmount = totalContractAmount,
                remark = remark,
                status = inferInitialStatus(remark),
                pdfFileName = originalFileName,
                pdfLocalPath = pdfFile.name,
                pdfPageCount = effectiveTotalPages.toLong(),
                pdfSizeBytes = fileSizeBytes
            )

            val durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            Result.success(
                BillScanResult(
                    draft = draft,
                    meta = AiScanMeta(
                        pagesAnalyzed = pageImages.size,
                        totalPages = effectiveTotalPages,
                        analyzedPageNumbers = analyzedPageNumbers,
                        modelUsed = attempt.modelName,
                        usedFallback = attempt.usedFallback,
                        durationMs = durationMs,
                        aiNotes = aiNotes,
                        amountWarning = amountWarning
                    )
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Bill AI scan timed out after fallback attempt", e)
            Result.failure(
                Exception("AI scanning timed out. Try Key Pages mode or check your internet connection.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Bill AI scan failed", e)
            Result.failure(Exception(toUserFriendlyMessage(e), e))
        } finally {
            renderedPages.forEach { bitmap ->
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun parseSafeLong(json: JSONObject, key: String): Long {
        if (!json.has(key) || json.isNull(key)) return 0L
        val rawNum = runCatching { json.getLong(key) }.getOrNull()
        if (rawNum != null) return rawNum.coerceAtLeast(0L)
        val rawStr = normalizeMyanmarDigits(json.optString(key, ""))
            .filter { it.isDigit() }
        return rawStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    }

    private fun normalizeMyanmarDigits(input: String): String {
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

    private fun computeAmountWarning(
        claimAmount: Long,
        totalContractAmount: Long,
        claimPercentage: String
    ): String? {
        if (claimAmount > 0L && totalContractAmount > 0L) {
            if (claimAmount > totalContractAmount) {
                return "Claim amount exceeds total contract amount. Please verify both numbers."
            }
            val pctStr = normalizeMyanmarDigits(claimPercentage)
                .replace("%", "")
                .trim()
                .toDoubleOrNull()
            if (pctStr != null && pctStr > 0.0) {
                val computedPct = (claimAmount.toDouble() / totalContractAmount.toDouble()) * 100.0
                if (abs(computedPct - pctStr) >= 2.0) {
                    val rounded = (computedPct * 10.0).roundToInt() / 10.0
                    return "Claim amount is ~${rounded}% of total contract, while extracted percentage is $claimPercentage."
                }
            }
        }
        return null
    }

    private fun toUserFriendlyMessage(e: Exception): String {
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        return when {
            e is UnknownHostException || "unable to resolve host" in lower || "no internet" in lower ->
                "No internet connection. Your PDF is saved locally — reconnect and tap Retry AI Scan."
            e is ResponseStoppedException ->
                "AI response was cut off before finishing. Try Key Pages mode or retry scanning."
            "app check" in lower || "403" in lower ->
                "App Check verification failed (HTTP 403). Please ensure Firebase AI Logic is active for this build."
            "password" in lower || "security" in lower ->
                "This PDF appears to be password-protected. Please unlock it first and retry."
            e is QuotaExceededException || "429" in lower || "quota" in lower ->
                "AI scan quota reached temporarily. Please wait a moment and retry."
            msg.isNotBlank() -> msg
            else -> "AI extraction failed. You can retry or fill the fields manually."
        }
    }

    private fun inferInitialStatus(remark: String): BillStatus {
        val lower = remark.lowercase()
        return if ("cpo" in lower) BillStatus.CPO_READY else BillStatus.PENDING
    }

    private fun renderKeyPages(
        pdfFile: File,
        scanMode: ScanMode
    ): List<Pair<Int, Bitmap>> {
        val results = mutableListOf<Pair<Int, Bitmap>>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                val pageIndices = selectKeyPageIndices(count, scanMode)
                // Keep total inline image payload crisp for Burmese text yet well under 20 MB
                val maxDimPx = when {
                    pageIndices.size <= 6 -> 1440
                    pageIndices.size <= 8 -> 1240
                    else -> 1040
                }
                for (index in pageIndices) {
                    renderer.openPage(index).use { page ->
                        val scale = minOf(
                            maxDimPx.toFloat() / maxOf(page.width, page.height).toFloat(),
                            1.6f
                        ).coerceAtLeast(0.5f)
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        results.add((index + 1) to bitmap)
                    }
                }
            }
        }
        return results
    }

    fun selectKeyPageIndices(totalPages: Int, scanMode: ScanMode): List<Int> {
        if (totalPages <= 0) return emptyList()
        if (totalPages <= scanMode.maxPages) {
            return (0 until totalPages).toList()
        }
        return when (scanMode) {
            ScanMode.KEY_PAGES -> {
                val firstBatch = listOf(0, 1, 2, 3)
                val lastBatch = ((totalPages - 4) until totalPages).toList()
                (firstBatch + lastBatch).distinct().sorted()
            }
            ScanMode.DEEP_SCAN -> {
                val firstBatch = listOf(0, 1, 2, 3, 4)
                val lastBatch = ((totalPages - 5) until totalPages).toList()
                val middleStart = 5
                val middleEnd = totalPages - 6
                val middleSamples = if (middleEnd >= middleStart) {
                    val mid1 = middleStart + ((middleEnd - middleStart) / 3)
                    val mid2 = middleStart + (((middleEnd - middleStart) * 2) / 3)
                    listOf(mid1, mid2)
                } else {
                    emptyList()
                }
                (firstBatch + middleSamples + lastBatch).distinct().sorted()
            }
        }
    }

    companion object {
        /**
         * Renders small thumbnails of selected 1-based page numbers for visual verification on the review screen.
         */
        fun renderThumbnails(
            pdfFile: File,
            pageNumbers: List<Int>,
            maxDimPx: Int = 340
        ): List<Pair<Int, Bitmap>> {
            if (!pdfFile.exists() || pageNumbers.isEmpty()) return emptyList()
            val results = mutableListOf<Pair<Int, Bitmap>>()
            try {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        for (pageNum in pageNumbers) {
                            val index = pageNum - 1
                            if (index !in 0 until count) continue
                            renderer.openPage(index).use { page ->
                                val scale = minOf(
                                    maxDimPx.toFloat() / maxOf(page.width, page.height).toFloat(),
                                    1.0f
                                ).coerceAtLeast(0.15f)
                                val width = (page.width * scale).toInt().coerceAtLeast(1)
                                val height = (page.height * scale).toInt().coerceAtLeast(1)
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                val canvas = Canvas(bitmap)
                                canvas.drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                results.add(pageNum to bitmap)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to render preview thumbnails", e)
            }
            return results
        }
    }
}
