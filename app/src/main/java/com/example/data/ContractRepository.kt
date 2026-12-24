package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ContractRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing contracts.")

    private fun contractsCollection(uid: String) =
        db.collection("users").document(uid).collection("contracts")

    private fun changeOrdersCollection(uid: String, contractId: String) =
        contractsCollection(uid).document(contractId).collection("changeOrders")

    fun observeContracts(uid: String): Flow<List<ContractRecord>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$uid/contracts"
        emitAll(
            contractsCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ContractRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChangeOrders(uid: String, contractId: String): Flow<List<ChangeOrderRecord>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        require(contractId.isNotBlank()) { "Contract ID must not be blank." }
        val path = "users/$uid/contracts/$contractId/changeOrders"
        emitAll(
            changeOrdersCollection(uid, contractId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChangeOrderRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addContract(draft: ContractDraft): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts"
        return try {
            val uid = requireUserId()
            val cleaned = sanitizeContractDraft(draft)
            validateContractDraft(cleaned)

            val docRef = contractsCollection(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "contractNo" to cleaned.contractNo,
                "title" to cleaned.title,
                "vendorName" to cleaned.vendorName,
                "projectName" to cleaned.projectName,
                "contractDate" to cleaned.contractDate,
                "originalValue" to cleaned.originalValue,
                "approvedChangeOrderTotal" to 0L,
                "expectedTotalTerms" to cleaned.expectedTotalTerms.toLong(),
                "status" to cleaned.status.name,
                "notes" to cleaned.notes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateContract(contractId: String, draft: ContractDraft): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts/$contractId"
        return try {
            val uid = requireUserId()
            require(contractId.isNotBlank()) { "Contract ID must not be blank." }
            val cleaned = sanitizeContractDraft(draft)
            validateContractDraft(cleaned)

            val docRef = contractsCollection(uid).document(contractId)
            docPath = docRef.path
            val updates = mapOf(
                "contractNo" to cleaned.contractNo,
                "title" to cleaned.title,
                "vendorName" to cleaned.vendorName,
                "projectName" to cleaned.projectName,
                "contractDate" to cleaned.contractDate,
                "originalValue" to cleaned.originalValue,
                "expectedTotalTerms" to cleaned.expectedTotalTerms.toLong(),
                "status" to cleaned.status.name,
                "notes" to cleaned.notes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateExpectedTerms(contractId: String, expectedTotalTerms: Int): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts/$contractId"
        return try {
            val uid = requireUserId()
            require(contractId.isNotBlank()) { "Contract ID must not be blank." }
            val docRef = contractsCollection(uid).document(contractId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "expectedTotalTerms" to expectedTotalTerms.coerceIn(1, 200).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteContract(contractId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts/$contractId"
        return try {
            val uid = requireUserId()
            require(contractId.isNotBlank()) { "Contract ID must not be blank." }
            val contractRef = contractsCollection(uid).document(contractId)
            docPath = contractRef.path

            val coDocs = changeOrdersCollection(uid, contractId).get().await().documents
            coDocs.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            contractRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addChangeOrder(contractId: String, draft: ChangeOrderDraft): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts/$contractId/changeOrders"
        return try {
            val uid = requireUserId()
            require(contractId.isNotBlank()) { "Contract ID must not be blank." }
            val cleaned = sanitizeChangeOrderDraft(draft)
            validateChangeOrderDraft(cleaned)

            val coCol = changeOrdersCollection(uid, contractId)
            val existingApprovedSum = sumApprovedChangeOrders(uid, contractId, excludeId = null)
            val newApprovedSum = (
                existingApprovedSum + if (cleaned.status == ChangeOrderStatus.APPROVED) cleaned.amount else 0L
                ).coerceIn(-1_000_000_000_000L, 1_000_000_000_000L)

            val coRef = coCol.document()
            docPath = coRef.path
            val contractRef = contractsCollection(uid).document(contractId)

            val batch = db.batch()
            batch.set(
                coRef,
                mapOf(
                    "userId" to uid,
                    "contractId" to contractId,
                    "changeOrderNo" to cleaned.changeOrderNo,
                    "description" to cleaned.description,
                    "amount" to cleaned.amount,
                    "effectiveDate" to cleaned.effectiveDate,
                    "status" to cleaned.status.name,
                    "remark" to cleaned.remark,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                contractRef,
                mapOf(
                    "approvedChangeOrderTotal" to newApprovedSum,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(coRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateChangeOrder(
        contractId: String,
        changeOrderId: String,
        draft: ChangeOrderDraft
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts/$contractId/changeOrders/$changeOrderId"
        return try {
            val uid = requireUserId()
            require(contractId.isNotBlank()) { "Contract ID must not be blank." }
            require(changeOrderId.isNotBlank()) { "Change order ID must not be blank." }
            val cleaned = sanitizeChangeOrderDraft(draft)
            validateChangeOrderDraft(cleaned)

            val existingApprovedSum = sumApprovedChangeOrders(uid, contractId, excludeId = changeOrderId)
            val newApprovedSum = (
                existingApprovedSum + if (cleaned.status == ChangeOrderStatus.APPROVED) cleaned.amount else 0L
                ).coerceIn(-1_000_000_000_000L, 1_000_000_000_000L)

            val coRef = changeOrdersCollection(uid, contractId).document(changeOrderId)
            docPath = coRef.path
            val contractRef = contractsCollection(uid).document(contractId)

            val batch = db.batch()
            batch.update(
                coRef,
                mapOf(
                    "changeOrderNo" to cleaned.changeOrderNo,
                    "description" to cleaned.description,
                    "amount" to cleaned.amount,
                    "effectiveDate" to cleaned.effectiveDate,
                    "status" to cleaned.status.name,
                    "remark" to cleaned.remark,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                contractRef,
                mapOf(
                    "approvedChangeOrderTotal" to newApprovedSum,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteChangeOrder(contractId: String, changeOrderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contracts/$contractId/changeOrders/$changeOrderId"
        return try {
            val uid = requireUserId()
            require(contractId.isNotBlank()) { "Contract ID must not be blank." }
            require(changeOrderId.isNotBlank()) { "Change order ID must not be blank." }

            val newApprovedSum = sumApprovedChangeOrders(uid, contractId, excludeId = changeOrderId)
                .coerceIn(-1_000_000_000_000L, 1_000_000_000_000L)

            val coRef = changeOrdersCollection(uid, contractId).document(changeOrderId)
            docPath = coRef.path
            val contractRef = contractsCollection(uid).document(contractId)

            val batch = db.batch()
            batch.delete(coRef)
            batch.update(
                contractRef,
                mapOf(
                    "approvedChangeOrderTotal" to newApprovedSum,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun sumApprovedChangeOrders(
        uid: String,
        contractId: String,
        excludeId: String?
    ): Long {
        val snapshot = changeOrdersCollection(uid, contractId).get().await()
        return snapshot.documents
            .filter { it.id != excludeId }
            .sumOf { doc ->
                val status = doc.getString("status").orEmpty()
                if (status == ChangeOrderStatus.APPROVED.name) {
                    (doc.get("amount") as? Number)?.toLong() ?: 0L
                } else {
                    0L
                }
            }
    }

    private fun sanitizeContractDraft(draft: ContractDraft): ContractDraft = draft.copy(
        contractNo = draft.contractNo.trim().take(100),
        title = draft.title.trim().take(300),
        vendorName = draft.vendorName.trim().take(160),
        projectName = draft.projectName.trim().take(300),
        contractDate = draft.contractDate.trim().take(60),
        originalValue = draft.originalValue.coerceIn(0L, 1_000_000_000_000L),
        expectedTotalTerms = draft.expectedTotalTerms.coerceIn(1, 200),
        notes = draft.notes.trim().take(1000)
    )

    private fun validateContractDraft(draft: ContractDraft) {
        require(draft.contractNo.isNotBlank()) { "Contract No is required." }
        require(draft.title.isNotBlank()) { "Contract work scope / title is required." }
    }

    private fun sanitizeChangeOrderDraft(draft: ChangeOrderDraft): ChangeOrderDraft = draft.copy(
        changeOrderNo = draft.changeOrderNo.trim().take(80),
        description = draft.description.trim().take(500),
        amount = draft.amount.coerceIn(-1_000_000_000_000L, 1_000_000_000_000L),
        effectiveDate = draft.effectiveDate.trim().take(60),
        remark = draft.remark.trim().take(500)
    )

    private fun validateChangeOrderDraft(draft: ChangeOrderDraft) {
        require(draft.changeOrderNo.isNotBlank()) { "Change order No is required." }
        require(draft.description.isNotBlank()) { "Change order description is required." }
    }
}
