package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiScanMeta
import com.example.ai.BillAiScanner
import com.example.ai.ScanMode
import com.example.data.BillDraft
import com.example.data.BillRecord
import com.example.data.BillRepository
import com.example.data.BillStatus
import com.example.data.sampleGrandAvenueDraft
import com.example.files.PdfStorageAndExport
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BillsUiState {
    data object Loading : BillsUiState
    data class Success(val bills: List<BillRecord>) : BillsUiState
    data class Error(val message: String) : BillsUiState
}

enum class BillSortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    HIGHEST_AMOUNT("Highest MMK"),
    BILL_NO("Bill No")
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(
        val statusMessage: String,
        val fileName: String,
        val stepIndex: Int = 0,
        val totalSteps: Int = 4,
        val pagesCount: Int = 0,
        val scanMode: ScanMode = ScanMode.KEY_PAGES
    ) : ScanUiState
    data class ReadyToReview(
        val draft: BillDraft,
        val usedAi: Boolean,
        val scanMeta: AiScanMeta? = null,
        val editingBillId: String? = null
    ) : ScanUiState
    data class Error(
        val message: String,
        val partialDraft: BillDraft? = null
    ) : ScanUiState
}

class BillRegisterViewModel(
    private val userId: String,
    private val repository: BillRepository,
    private val scanner: BillAiScanner = BillAiScanner()
) : ViewModel() {

    val billsState: StateFlow<BillsUiState> = repository.observeBills(userId)
        .map<List<BillRecord>, BillsUiState> { BillsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(BillsUiState.Error(rootError.localizedMessage ?: "Failed to load bill register."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = BillsUiState.Loading
        )

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _scanMode = MutableStateFlow(ScanMode.KEY_PAGES)
    val scanMode: StateFlow<ScanMode> = _scanMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedStatusFilter = MutableStateFlow<BillStatus?>(null)
    val selectedStatusFilter: StateFlow<BillStatus?> = _selectedStatusFilter.asStateFlow()

    private val _selectedSupplierFilter = MutableStateFlow<String?>(null)
    val selectedSupplierFilter: StateFlow<String?> = _selectedSupplierFilter.asStateFlow()

    private val _selectedContractNoFilter = MutableStateFlow<String?>(null)
    val selectedContractNoFilter: StateFlow<String?> = _selectedContractNoFilter.asStateFlow()

    private val _pdfOnlyFilter = MutableStateFlow(false)
    val pdfOnlyFilter: StateFlow<Boolean> = _pdfOnlyFilter.asStateFlow()

    private val _sortOption = MutableStateFlow(BillSortOption.NEWEST)
    val sortOption: StateFlow<BillSortOption> = _sortOption.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectStatusFilter(status: BillStatus?) {
        _selectedStatusFilter.value = if (_selectedStatusFilter.value == status) null else status
    }

    fun selectSupplierFilter(supplier: String?) {
        _selectedSupplierFilter.value = if (_selectedSupplierFilter.value == supplier) null else supplier
    }

    fun selectContractNoFilter(contractNo: String?) {
        _selectedContractNoFilter.value = if (_selectedContractNoFilter.value == contractNo) null else contractNo
    }

    fun togglePdfOnlyFilter() {
        _pdfOnlyFilter.value = !_pdfOnlyFilter.value
    }

    fun updateSortOption(option: BillSortOption) {
        _sortOption.value = option
    }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _selectedStatusFilter.value = null
        _selectedSupplierFilter.value = null
        _selectedContractNoFilter.value = null
        _pdfOnlyFilter.value = false
    }

    fun selectScanMode(mode: ScanMode) {
        _scanMode.value = mode
    }

    fun startManualEntry() {
        _scanState.value = ScanUiState.ReadyToReview(
            draft = BillDraft(),
            usedAi = false
        )
    }

    fun resetScan() {
        _scanState.value = ScanUiState.Idle
    }

    fun scanPdfUri(context: Context, uri: Uri, mode: ScanMode = _scanMode.value) {
        val appContext = context.applicationContext
        _scanMode.value = mode
        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning(
                statusMessage = "Saving PDF locally...",
                fileName = "Selected PDF",
                stepIndex = 0,
                scanMode = mode
            )
            val savedInfo = try {
                withContext(Dispatchers.IO) {
                    PdfStorageAndExport.copyPdfFromUri(appContext, uri)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scanState.value = ScanUiState.Error(
                    message = e.localizedMessage ?: "Unable to copy the selected PDF file."
                )
                return@launch
            }

            runAiExtraction(
                pdfFile = savedInfo.file,
                originalFileName = savedInfo.originalDisplayName,
                localFileName = savedInfo.localFileName,
                pageCount = savedInfo.pageCount,
                sizeBytes = savedInfo.sizeBytes,
                mode = mode,
                editingBillId = null
            )
        }
    }

    fun retryScan(
        context: Context,
        draft: BillDraft,
        mode: ScanMode = _scanMode.value,
        editingBillId: String? = null
    ) {
        val appContext = context.applicationContext
        _scanMode.value = mode
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                PdfStorageAndExport.resolvePdfFile(appContext, draft.pdfLocalPath)
            }
            if (file == null) {
                _scanState.value = ScanUiState.Error(
                    message = "Local PDF file could not be found. Please pick the PDF again.",
                    partialDraft = draft
                )
                return@launch
            }
            runAiExtraction(
                pdfFile = file,
                originalFileName = draft.pdfFileName.ifBlank { file.name },
                localFileName = file.name,
                pageCount = draft.pdfPageCount.toInt(),
                sizeBytes = if (draft.pdfSizeBytes > 0L) draft.pdfSizeBytes else file.length(),
                mode = mode,
                editingBillId = editingBillId
            )
        }
    }

    fun rescanExistingBill(
        context: Context,
        bill: BillRecord,
        mode: ScanMode = ScanMode.KEY_PAGES,
        onNavigateToScan: () -> Unit
    ) {
        val draft = BillDraft(
            billRegisterDate = bill.billRegisterDate,
            billNo = bill.billNo,
            supplierName = bill.supplierName,
            contractNo = bill.contractNo,
            contractDate = bill.contractDate,
            projectName = bill.projectName,
            letterRefNo = bill.letterRefNo,
            letterDate = bill.letterDate,
            requestedTermNos = bill.requestedTermNos,
            shortDescription = bill.shortDescription,
            claimPercentage = bill.claimPercentage,
            claimAmount = bill.claimAmount,
            totalContractAmount = bill.totalContractAmount,
            remark = bill.remark,
            status = bill.parsedStatus(),
            pdfFileName = bill.pdfFileName,
            pdfLocalPath = bill.pdfLocalPath,
            pdfPageCount = bill.pdfPageCount,
            pdfSizeBytes = bill.pdfSizeBytes
        )
        onNavigateToScan()
        retryScan(context, draft, mode = mode, editingBillId = bill.id)
    }

    private suspend fun runAiExtraction(
        pdfFile: java.io.File,
        originalFileName: String,
        localFileName: String,
        pageCount: Int,
        sizeBytes: Long,
        mode: ScanMode,
        editingBillId: String?
    ) {
        _scanState.value = ScanUiState.Scanning(
            statusMessage = "Preparing PDF pages...",
            fileName = originalFileName,
            stepIndex = 1,
            pagesCount = pageCount,
            scanMode = mode
        )

        val aiResult = scanner.scanBillPdf(
            pdfFile = pdfFile,
            originalFileName = originalFileName,
            totalPages = pageCount,
            fileSizeBytes = sizeBytes,
            scanMode = mode,
            onProgress = { progress ->
                _scanState.value = ScanUiState.Scanning(
                    statusMessage = progress.message,
                    fileName = originalFileName,
                    stepIndex = progress.stepIndex,
                    pagesCount = progress.pagesCount,
                    scanMode = mode
                )
            }
        )

        aiResult.onSuccess { scanResult ->
            _scanState.value = ScanUiState.ReadyToReview(
                draft = scanResult.draft,
                usedAi = true,
                scanMeta = scanResult.meta,
                editingBillId = editingBillId
            )
        }.onFailure { error ->
            val partial = BillDraft(
                pdfFileName = originalFileName,
                pdfLocalPath = localFileName,
                pdfPageCount = pageCount.toLong(),
                pdfSizeBytes = sizeBytes
            )
            _scanState.value = ScanUiState.Error(
                message = error.localizedMessage ?: "AI extraction failed. You can retry or fill fields manually.",
                partialDraft = partial
            )
        }
    }

    fun continueWithDraft(draft: BillDraft) {
        _scanState.value = ScanUiState.ReadyToReview(draft = draft, usedAi = false)
    }

    fun saveNewBill(draft: BillDraft, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addBill(draft)
            _isSaving.value = false
            result.onSuccess { id ->
                _scanState.value = ScanUiState.Idle
                _messages.tryEmit("Saved bill ${draft.billNo}")
                onSaved(id)
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Could not save bill.")
            }
        }
    }

    fun saveScanDraft(
        draft: BillDraft,
        editingBillId: String?,
        onSaved: () -> Unit = {}
    ) {
        if (editingBillId.isNullOrBlank()) {
            saveNewBill(draft) { onSaved() }
        } else {
            viewModelScope.launch {
                _isSaving.value = true
                val result = repository.updateBill(editingBillId, draft)
                _isSaving.value = false
                result.onSuccess {
                    _scanState.value = ScanUiState.Idle
                    _messages.tryEmit("Updated bill ${draft.billNo} from AI scan")
                    onSaved()
                }.onFailure { error ->
                    _messages.tryEmit(error.localizedMessage ?: "Could not update bill.")
                }
            }
        }
    }

    fun loadSampleGrandAvenueBill() {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addBill(sampleGrandAvenueDraft())
            _isSaving.value = false
            result.onSuccess {
                _messages.tryEmit("Loaded Grand Avenue Road example (W-1613/26)")
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Could not load sample bill.")
            }
        }
    }

    fun updateBill(billId: String, draft: BillDraft, onUpdated: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateBill(billId, draft)
            _isSaving.value = false
            result.onSuccess {
                _messages.tryEmit("Bill updated")
                onUpdated()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Failed to update bill.")
            }
        }
    }

    fun updateBillStatus(billId: String, status: BillStatus) {
        viewModelScope.launch {
            val result = repository.updateStatus(billId, status)
            result.onSuccess {
                _messages.tryEmit("Status set to ${status.label}")
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Failed to update status.")
            }
        }
    }

    fun attachPdfToExistingBill(context: Context, bill: BillRecord, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val savedInfo = withContext(Dispatchers.IO) {
                    PdfStorageAndExport.copyPdfFromUri(appContext, uri)
                }
                val result = repository.attachPdfMetadata(
                    billId = bill.id,
                    pdfFileName = savedInfo.originalDisplayName,
                    pdfLocalPath = savedInfo.localFileName,
                    pdfPageCount = savedInfo.pageCount.toLong(),
                    pdfSizeBytes = savedInfo.sizeBytes
                )
                result.onSuccess {
                    if (bill.pdfLocalPath.isNotBlank() && bill.pdfLocalPath != savedInfo.localFileName) {
                        withContext(Dispatchers.IO) {
                            PdfStorageAndExport.deletePdfIfExists(appContext, bill.pdfLocalPath)
                        }
                    }
                    _messages.tryEmit("PDF attached (${savedInfo.pageCount} pages)")
                }.onFailure { error ->
                    withContext(Dispatchers.IO) {
                        PdfStorageAndExport.deletePdfIfExists(appContext, savedInfo.localFileName)
                    }
                    _messages.tryEmit(error.localizedMessage ?: "Failed to attach PDF metadata.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.tryEmit(e.localizedMessage ?: "Could not read PDF file.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun deleteBill(context: Context, bill: BillRecord, onDeleted: () -> Unit = {}) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteBill(bill.id)
            _isSaving.value = false
            result.onSuccess {
                if (bill.pdfLocalPath.isNotBlank()) {
                    withContext(Dispatchers.IO) {
                        PdfStorageAndExport.deletePdfIfExists(appContext, bill.pdfLocalPath)
                    }
                }
                _messages.tryEmit("Deleted ${bill.billNo}")
                onDeleted()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Failed to delete bill.")
            }
        }
    }

    fun deleteBills(
        context: Context,
        bills: List<BillRecord>,
        label: String? = null,
        onDeleted: () -> Unit = {}
    ) {
        if (bills.isEmpty()) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteBills(bills.map { it.id })
            _isSaving.value = false
            result.onSuccess { count ->
                withContext(Dispatchers.IO) {
                    bills.forEach { bill ->
                        if (bill.pdfLocalPath.isNotBlank()) {
                            PdfStorageAndExport.deletePdfIfExists(appContext, bill.pdfLocalPath)
                        }
                    }
                }
                val message = label ?: "Deleted $count ${if (count == 1) "bill" else "bills"}"
                _messages.tryEmit(message)
                onDeleted()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Failed to delete bills.")
            }
        }
    }

    fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }
}
