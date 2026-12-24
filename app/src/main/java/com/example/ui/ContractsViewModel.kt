package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChangeOrderDraft
import com.example.data.ChangeOrderRecord
import com.example.data.ContractDraft
import com.example.data.ContractRecord
import com.example.data.ContractRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ContractsUiState {
    data object Loading : ContractsUiState
    data class Success(val contracts: List<ContractRecord>) : ContractsUiState
    data class Error(val message: String) : ContractsUiState
}

class ContractsViewModel(
    private val userId: String,
    private val repository: ContractRepository,
    private val onMessage: (String) -> Unit
) : ViewModel() {

    val contractsState: StateFlow<ContractsUiState> = repository.observeContracts(userId)
        .map<List<ContractRecord>, ContractsUiState> { ContractsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(ContractsUiState.Error(root.localizedMessage ?: "Failed to load contracts."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ContractsUiState.Loading
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    fun observeChangeOrders(contractId: String): Flow<List<ChangeOrderRecord>> =
        repository.observeChangeOrders(userId, contractId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                onMessage((firestoreError ?: error).localizedMessage ?: "Could not load change orders.")
                emit(emptyList())
            }

    fun addContract(draft: ContractDraft, onSuccess: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addContract(draft)
            _isSaving.value = false
            result.onSuccess { id ->
                onMessage("Contract ${draft.contractNo.trim()} saved.")
                onSuccess(id)
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to save contract.")
            }
        }
    }

    fun updateContract(contractId: String, draft: ContractDraft, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateContract(contractId, draft)
            _isSaving.value = false
            result.onSuccess {
                onMessage("Contract updated.")
                onSuccess()
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to update contract.")
            }
        }
    }

    fun updateExpectedTerms(contractId: String, totalTerms: Int) {
        viewModelScope.launch {
            repository.updateExpectedTerms(contractId, totalTerms).onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to update expected terms.")
            }
        }
    }

    fun deleteContract(contract: ContractRecord, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteContract(contract.id)
            _isSaving.value = false
            result.onSuccess {
                onMessage("Deleted contract ${contract.contractNo}.")
                onSuccess()
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to delete contract.")
            }
        }
    }

    fun addChangeOrder(contractId: String, draft: ChangeOrderDraft, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addChangeOrder(contractId, draft)
            _isSaving.value = false
            result.onSuccess {
                onMessage("Change order ${draft.changeOrderNo.trim()} added.")
                onSuccess()
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to add change order.")
            }
        }
    }

    fun updateChangeOrder(
        contractId: String,
        changeOrderId: String,
        draft: ChangeOrderDraft,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateChangeOrder(contractId, changeOrderId, draft)
            _isSaving.value = false
            result.onSuccess {
                onMessage("Change order updated.")
                onSuccess()
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to update change order.")
            }
        }
    }

    fun deleteChangeOrder(contractId: String, changeOrder: ChangeOrderRecord) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteChangeOrder(contractId, changeOrder.id)
            _isSaving.value = false
            result.onSuccess {
                onMessage("Deleted change order ${changeOrder.changeOrderNo}.")
            }.onFailure { err ->
                onMessage(err.localizedMessage ?: "Failed to delete change order.")
            }
        }
    }
}
