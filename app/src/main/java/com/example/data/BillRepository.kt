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

class BillRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing bill records.")

    private fun billsCollection(uid: String) =
        db.collection("users").document(uid).collection("bills")

    fun observeBills(uid: String): Flow<List<BillRecord>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$uid/bills"
        emitAll(
            billsCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BillRecord::class.java,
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

    suspend fun addBill(draft: BillDraft): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills"
        return try {
            val uid = requireUserId()
            val cleaned = sanitizeDraft(draft)
            validateDraft(cleaned)

            val docRef = billsCollection(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "billRegisterDate" to cleaned.billRegisterDate,
                "billNo" to cleaned.billNo,
                "supplierName" to cleaned.supplierName,
                "contractNo" to cleaned.contractNo,
                "contractDate" to cleaned.contractDate,
                "projectName" to cleaned.projectName,
                "letterRefNo" to cleaned.letterRefNo,
                "letterDate" to cleaned.letterDate,
                "requestedTermNos" to cleaned.requestedTermNos,
                "shortDescription" to cleaned.shortDescription,
                "claimPercentage" to cleaned.claimPercentage,
                "claimAmount" to cleaned.claimAmount,
                "totalContractAmount" to cleaned.totalContractAmount,
                "remark" to cleaned.remark,
                "status" to cleaned.status.name,
                "pdfFileName" to cleaned.pdfFileName,
                "pdfLocalPath" to cleaned.pdfLocalPath,
                "pdfPageCount" to cleaned.pdfPageCount,
                "pdfSizeBytes" to cleaned.pdfSizeBytes,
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

    suspend fun updateBill(billId: String, draft: BillDraft): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills/$billId"
        return try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Bill ID must not be blank." }
            val cleaned = sanitizeDraft(draft)
            validateDraft(cleaned)

            val docRef = billsCollection(uid).document(billId)
            docPath = docRef.path
            val updates = mapOf(
                "billRegisterDate" to cleaned.billRegisterDate,
                "billNo" to cleaned.billNo,
                "supplierName" to cleaned.supplierName,
                "contractNo" to cleaned.contractNo,
                "contractDate" to cleaned.contractDate,
                "projectName" to cleaned.projectName,
                "letterRefNo" to cleaned.letterRefNo,
                "letterDate" to cleaned.letterDate,
                "requestedTermNos" to cleaned.requestedTermNos,
                "shortDescription" to cleaned.shortDescription,
                "claimPercentage" to cleaned.claimPercentage,
                "claimAmount" to cleaned.claimAmount,
                "totalContractAmount" to cleaned.totalContractAmount,
                "remark" to cleaned.remark,
                "status" to cleaned.status.name,
                "pdfFileName" to cleaned.pdfFileName,
                "pdfLocalPath" to cleaned.pdfLocalPath,
                "pdfPageCount" to cleaned.pdfPageCount,
                "pdfSizeBytes" to cleaned.pdfSizeBytes,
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

    suspend fun updateStatus(billId: String, status: BillStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills/$billId"
        return try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Bill ID must not be blank." }
            val docRef = billsCollection(uid).document(billId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to status.name,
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

    suspend fun attachPdfMetadata(
        billId: String,
        pdfFileName: String,
        pdfLocalPath: String,
        pdfPageCount: Long,
        pdfSizeBytes: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills/$billId"
        return try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Bill ID must not be blank." }
            val docRef = billsCollection(uid).document(billId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pdfFileName" to pdfFileName.trim().take(200),
                    "pdfLocalPath" to pdfLocalPath.trim().take(300),
                    "pdfPageCount" to pdfPageCount.coerceIn(0L, 5000L),
                    "pdfSizeBytes" to pdfSizeBytes.coerceIn(0L, 500_000_000L),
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

    suspend fun deleteBill(billId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills/$billId"
        return try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Bill ID must not be blank." }
            val docRef = billsCollection(uid).document(billId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBills(billIds: List<String>): Result<Int> {
        val uniqueIds = billIds.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return Result.success(0)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bills"
        return try {
            val uid = requireUserId()
            val col = billsCollection(uid)
            docPath = col.path
            uniqueIds.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(col.document(id)) }
                batch.commit().await()
            }
            Result.success(uniqueIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizeDraft(draft: BillDraft): BillDraft = draft.copy(
        billRegisterDate = draft.billRegisterDate.trim().take(40),
        billNo = draft.billNo.trim().take(80),
        supplierName = draft.supplierName.trim().take(160),
        contractNo = draft.contractNo.trim().take(100),
        contractDate = draft.contractDate.trim().take(60),
        projectName = draft.projectName.trim().take(300),
        letterRefNo = draft.letterRefNo.trim().take(160),
        letterDate = draft.letterDate.trim().take(60),
        requestedTermNos = draft.requestedTermNos.trim().take(120),
        shortDescription = draft.shortDescription.trim().take(1000),
        claimPercentage = draft.claimPercentage.trim().take(40),
        claimAmount = draft.claimAmount.coerceIn(0L, 1_000_000_000_000L),
        totalContractAmount = draft.totalContractAmount.coerceIn(0L, 1_000_000_000_000L),
        remark = draft.remark.trim().take(500),
        pdfFileName = draft.pdfFileName.trim().take(200),
        pdfLocalPath = draft.pdfLocalPath.trim().take(300),
        pdfPageCount = draft.pdfPageCount.coerceIn(0L, 5000L),
        pdfSizeBytes = draft.pdfSizeBytes.coerceIn(0L, 500_000_000L)
    )

    private fun validateDraft(draft: BillDraft) {
        require(draft.billRegisterDate.isNotBlank()) { "Bill register date is required." }
        require(draft.billNo.isNotBlank()) { "Bill No / Adv No is required." }
        require(draft.supplierName.isNotBlank()) { "Supplier / Contractor name is required." }
    }
}
