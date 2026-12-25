package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.BillRepository
import com.example.data.ContractLedgerEntry
import com.example.data.ContractRepository
import com.example.data.contractKeyForBill
import com.example.data.groupBillsByContract
import com.example.firebase.configureAppCheck
import com.example.ui.BillRegisterViewModel
import com.example.ui.BillsUiState
import com.example.ui.ContractsUiState
import com.example.ui.ContractsViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BillDetailScreen
import com.example.ui.screens.ContractDetailScreen
import com.example.ui.screens.ContractLedgerDetailScreen
import com.example.ui.screens.ContractsScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.RegisterScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.theme.BillRegisterTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    REGISTER("Register", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_register"),
    CONTRACTS("Contracts", Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy, "nav_contracts"),
    SCAN("Scan PDF", Icons.Filled.DocumentScanner, Icons.Outlined.DocumentScanner, "nav_scan"),
    EXPORT("Export", Icons.Filled.FileDownload, Icons.Outlined.FileDownload, "nav_export")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent BEFORE Compose UI or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display
        enableEdgeToEdge()

        setContent {
            BillRegisterTheme {
                BillRegisterRoot()
            }
        }
    }
}

@Composable
private fun BillRegisterRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null || user.uid.isBlank()) {
        AuthScreen(onAuthSuccess = { signedInUser -> currentUser = signedInUser })
    } else {
        key(user.uid) {
            AuthenticatedAppShell(
                currentUserId = user.uid,
                onSignedOut = { currentUser = Firebase.auth.currentUser }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { BillRepository(context.applicationContext) }
    val contractRepository = remember(context) { ContractRepository(context.applicationContext) }
    val viewModel: BillRegisterViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                BillRegisterViewModel(userId = currentUserId, repository = repository)
            }
        }
    )
    val contractsViewModel: ContractsViewModel = viewModel(
        key = "contracts_$currentUserId",
        factory = viewModelFactory {
            initializer {
                ContractsViewModel(
                    userId = currentUserId,
                    repository = contractRepository,
                    onMessage = { msg -> viewModel.emitMessage(msg) }
                )
            }
        }
    )

    val billsState by viewModel.billsState.collectAsStateWithLifecycle()
    val contractsState by contractsViewModel.contractsState.collectAsStateWithLifecycle()
    val isContractSaving by contractsViewModel.isSaving.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val scanMode by viewModel.scanMode.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedStatus by viewModel.selectedStatusFilter.collectAsStateWithLifecycle()
    val selectedSupplier by viewModel.selectedSupplierFilter.collectAsStateWithLifecycle()
    val selectedContractNo by viewModel.selectedContractNoFilter.collectAsStateWithLifecycle()
    val pdfOnly by viewModel.pdfOnlyFilter.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.REGISTER) }
    var selectedBillId by remember { mutableStateOf<String?>(null) }
    var selectedContractKey by remember { mutableStateOf<String?>(null) }
    var selectedContractId by remember { mutableStateOf<String?>(null) }
    var viewingPdfForBillId by remember { mutableStateOf<String?>(null) }
    var viewingDraftPdf by remember { mutableStateOf<Pair<String, String>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val bills = (billsState as? BillsUiState.Success)?.bills.orEmpty()
    val trackedContracts = (contractsState as? ContractsUiState.Success)?.contracts.orEmpty()
    val contractGroups = remember(bills) { groupBillsByContract(bills) }
    val selectedBill = selectedBillId?.let { id -> bills.firstOrNull { it.id == id } }
    val selectedContract = selectedContractKey?.let { key -> contractGroups.firstOrNull { it.key == key } }
    val selectedTrackedContract = selectedContractId?.let { id -> trackedContracts.firstOrNull { it.id == id } }
    val pdfBill = viewingPdfForBillId?.let { id -> bills.firstOrNull { it.id == id } }

    // Full-screen PDF Viewer overlay (from Bill Detail, Contract Audit, or Scan Review)
    val draftPdf = viewingDraftPdf
    if (draftPdf != null) {
        val (localPath, displayName) = draftPdf
        PdfViewerScreen(
            localFileName = localPath,
            displayFileName = displayName,
            onBack = { viewingDraftPdf = null },
            onMessage = { viewModel.emitMessage(it) }
        )
        return
    }
    if (pdfBill != null) {
        PdfViewerScreen(
            localFileName = pdfBill.pdfLocalPath,
            displayFileName = pdfBill.pdfFileName,
            onBack = { viewingPdfForBillId = null },
            onMessage = { viewModel.emitMessage(it) }
        )
        return
    }

    // Full-screen Bill Detail overlay
    if (selectedBill != null) {
        val billContractKey = remember(selectedBill) { contractKeyForBill(selectedBill) }
        val siblingGroup = remember(contractGroups, billContractKey) {
            contractGroups.firstOrNull { it.key == billContractKey }
        }
        BillDetailScreen(
            bill = selectedBill,
            isSaving = isSaving,
            onBack = { selectedBillId = null },
            onOpenPdf = { viewingPdfForBillId = selectedBill.id },
            onAttachPdf = { uri -> viewModel.attachPdfToExistingBill(context, selectedBill, uri) },
            onRescanPdf = {
                viewModel.rescanExistingBill(
                    context = context,
                    bill = selectedBill,
                    mode = scanMode,
                    onNavigateToScan = {
                        selectedBillId = null
                        selectedContractKey = null
                        currentTab = MainTab.SCAN
                    }
                )
            },
            onUpdateStatus = { status -> viewModel.updateBillStatus(selectedBill.id, status) },
            onSaveEdit = { draft -> viewModel.updateBill(selectedBill.id, draft) },
            onDelete = {
                viewModel.deleteBill(context, selectedBill) {
                    selectedBillId = null
                }
            },
            onMessage = { viewModel.emitMessage(it) },
            siblingBillCount = siblingGroup?.billCount ?: 1,
            onViewContractGroup = if (siblingGroup != null) {
                {
                    selectedBillId = null
                    selectedContractKey = siblingGroup.key
                }
            } else null
        )
        return
    }

    // Full-screen Contract Ledger Detail overlay (persisted ContractRecord + Change Orders)
    if (selectedTrackedContract != null) {
        val linkedGroup = remember(contractGroups, selectedTrackedContract) {
            contractGroups.firstOrNull { it.key == selectedTrackedContract.contractGroupKey() }
        }
        val changeOrdersFlow = remember(selectedTrackedContract.id, contractsViewModel) {
            contractsViewModel.observeChangeOrders(selectedTrackedContract.id)
        }
        val changeOrders by changeOrdersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        ContractLedgerDetailScreen(
            entry = ContractLedgerEntry(selectedTrackedContract, linkedGroup),
            changeOrders = changeOrders,
            isSaving = isContractSaving,
            onBack = { selectedContractId = null },
            onUpdateContract = { draft, onDone ->
                contractsViewModel.updateContract(selectedTrackedContract.id, draft, onDone)
            },
            onDeleteContract = {
                contractsViewModel.deleteContract(selectedTrackedContract) {
                    selectedContractId = null
                }
            },
            onAddChangeOrder = { draft, onDone ->
                contractsViewModel.addChangeOrder(selectedTrackedContract.id, draft, onDone)
            },
            onUpdateChangeOrder = { coId, draft, onDone ->
                contractsViewModel.updateChangeOrder(selectedTrackedContract.id, coId, draft, onDone)
            },
            onDeleteChangeOrder = { co ->
                contractsViewModel.deleteChangeOrder(selectedTrackedContract.id, co)
            },
            onOpenBill = { bill -> selectedBillId = bill.id },
            onOpenPdf = { bill -> viewingPdfForBillId = bill.id },
            onOpenAuditTerms = linkedGroup?.let { grp ->
                {
                    selectedContractId = null
                    selectedContractKey = grp.key
                }
            },
            onMessage = { viewModel.emitMessage(it) }
        )
        return
    }

    // Full-screen Contract Audit Detail overlay
    if (selectedContract != null) {
        ContractDetailScreen(
            userId = currentUserId,
            group = selectedContract,
            onBack = { selectedContractKey = null },
            onOpenBill = { bill -> selectedBillId = bill.id },
            onOpenPdf = { bill -> viewingPdfForBillId = bill.id },
            onDeleteBill = { bill ->
                viewModel.deleteBill(context, bill) {
                    if (selectedContract.billCount <= 1) {
                        selectedContractKey = null
                    }
                }
            },
            onDeleteAllContractBills = {
                val contractLabel = selectedContract.contractNo.ifBlank { selectedContract.displayTitle }
                viewModel.deleteBills(
                    context = context,
                    bills = selectedContract.bills,
                    label = "Deleted ${selectedContract.billCount} bills from $contractLabel"
                ) {
                    selectedContractKey = null
                }
            },
            onMessage = { viewModel.emitMessage(it) }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MainTabContent(
                            currentUserId = currentUserId,
                            currentTab = currentTab,
                            billsState = billsState,
                            contractsState = contractsState,
                            isContractSaving = isContractSaving,
                            bills = bills,
                            scanState = scanState,
                            scanMode = scanMode,
                            searchQuery = searchQuery,
                            selectedStatus = selectedStatus,
                            selectedSupplier = selectedSupplier,
                            selectedContractNo = selectedContractNo,
                            pdfOnly = pdfOnly,
                            sortOption = sortOption,
                            isSaving = isSaving,
                            viewModel = viewModel,
                            contractsViewModel = contractsViewModel,
                            context = context,
                            onNavigateToTab = { currentTab = it },
                            onOpenBill = { selectedBillId = it.id },
                            onOpenTrackedContract = { selectedContractId = it.id },
                            onOpenContract = { selectedContractKey = it.key },
                            onOpenPdf = { viewingPdfForBillId = it.id },
                            onOpenDraftPdf = { localPath, displayName ->
                                viewingDraftPdf = localPath to displayName
                            },
                            onSignedOut = onSignedOut
                        )
                    }
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                floatingActionButton = {
                    if (currentTab == MainTab.REGISTER) {
                        FloatingActionButton(
                            onClick = { currentTab = MainTab.SCAN },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_scan_pdf")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DocumentScanner,
                                contentDescription = "Scan Bill PDF"
                            )
                        }
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    MainTabContent(
                        currentUserId = currentUserId,
                        currentTab = currentTab,
                        billsState = billsState,
                        contractsState = contractsState,
                        isContractSaving = isContractSaving,
                        bills = bills,
                        scanState = scanState,
                        scanMode = scanMode,
                        searchQuery = searchQuery,
                        selectedStatus = selectedStatus,
                        selectedSupplier = selectedSupplier,
                        selectedContractNo = selectedContractNo,
                        pdfOnly = pdfOnly,
                        sortOption = sortOption,
                        isSaving = isSaving,
                        viewModel = viewModel,
                        contractsViewModel = contractsViewModel,
                        context = context,
                        onNavigateToTab = { currentTab = it },
                        onOpenBill = { selectedBillId = it.id },
                        onOpenTrackedContract = { selectedContractId = it.id },
                        onOpenContract = { selectedContractKey = it.key },
                        onOpenPdf = { viewingPdfForBillId = it.id },
                        onOpenDraftPdf = { localPath, displayName ->
                            viewingDraftPdf = localPath to displayName
                        },
                        onSignedOut = onSignedOut
                    )
                }
            }
        }
    }
}

@Composable
private fun MainTabContent(
    currentUserId: String,
    currentTab: MainTab,
    billsState: BillsUiState,
    contractsState: ContractsUiState,
    isContractSaving: Boolean,
    bills: List<com.example.data.BillRecord>,
    scanState: com.example.ui.ScanUiState,
    scanMode: com.example.ai.ScanMode,
    searchQuery: String,
    selectedStatus: com.example.data.BillStatus?,
    selectedSupplier: String?,
    selectedContractNo: String?,
    pdfOnly: Boolean,
    sortOption: com.example.ui.BillSortOption,
    isSaving: Boolean,
    viewModel: BillRegisterViewModel,
    contractsViewModel: ContractsViewModel,
    context: android.content.Context,
    onNavigateToTab: (MainTab) -> Unit,
    onOpenBill: (com.example.data.BillRecord) -> Unit,
    onOpenTrackedContract: (com.example.data.ContractRecord) -> Unit,
    onOpenContract: (com.example.data.ContractGroup) -> Unit,
    onOpenPdf: (com.example.data.BillRecord) -> Unit,
    onOpenDraftPdf: (localFileName: String, displayName: String) -> Unit,
    onSignedOut: () -> Unit
) {
    when (currentTab) {
        MainTab.REGISTER -> RegisterScreen(
            billsState = billsState,
            searchQuery = searchQuery,
            selectedStatus = selectedStatus,
            selectedSupplier = selectedSupplier,
            selectedContractNo = selectedContractNo,
            pdfOnly = pdfOnly,
            sortOption = sortOption,
            isSaving = isSaving,
            onSearchChange = viewModel::updateSearchQuery,
            onSelectStatus = viewModel::selectStatusFilter,
            onSelectSupplier = viewModel::selectSupplierFilter,
            onSelectContractNo = viewModel::selectContractNoFilter,
            onTogglePdfOnly = viewModel::togglePdfOnlyFilter,
            onSelectSort = viewModel::updateSortOption,
            onClearAllFilters = viewModel::clearAllFilters,
            onBillClick = onOpenBill,
            onOpenPdfClick = onOpenPdf,
            onDeleteBillClick = { bill -> viewModel.deleteBill(context, bill) },
            onScanClick = { onNavigateToTab(MainTab.SCAN) },
            onExportClick = { onNavigateToTab(MainTab.EXPORT) },
            onLoadSampleClick = viewModel::loadSampleGrandAvenueBill
        )

        MainTab.CONTRACTS -> ContractsScreen(
            billsState = billsState,
            contractsState = contractsState,
            isSaving = isContractSaving,
            onAddContract = { draft, onDone ->
                contractsViewModel.addContract(draft) { _ -> onDone("") }
            },
            onOpenTrackedContract = onOpenTrackedContract,
            onOpenBillGroup = onOpenContract
        )

        MainTab.SCAN -> ScanScreen(
            scanState = scanState,
            scanMode = scanMode,
            isSaving = isSaving,
            onSelectScanMode = viewModel::selectScanMode,
            onPdfSelected = { uri -> viewModel.scanPdfUri(context, uri) },
            onRetryScan = { draft, mode, editingBillId ->
                viewModel.retryScan(context, draft, mode = mode, editingBillId = editingBillId)
            },
            onOpenDraftPdf = onOpenDraftPdf,
            onStartManual = viewModel::startManualEntry,
            onContinueDraft = viewModel::continueWithDraft,
            onSaveBill = { draft, editingBillId ->
                viewModel.saveScanDraft(draft, editingBillId) {
                    onNavigateToTab(MainTab.REGISTER)
                }
            },
            onReset = viewModel::resetScan
        )

        MainTab.EXPORT -> ExportScreen(
            currentUserId = currentUserId,
            bills = bills,
            onDeleteAllBills = {
                viewModel.deleteBills(
                    context = context,
                    bills = bills,
                    label = "Cleared all ${bills.size} bills from register"
                )
            },
            onMessage = viewModel::emitMessage,
            onSignedOut = onSignedOut
        )
    }
}
