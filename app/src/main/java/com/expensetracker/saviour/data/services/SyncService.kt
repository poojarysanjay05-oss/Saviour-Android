package com.expensetracker.saviour.data.services

import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import java.math.BigDecimal
import java.util.Date

/**
 * Firestore wrapper — mirrors SyncService.swift.
 * Uses kotlinx-coroutines-play-services .await() to bridge Firebase's Task API.
 */
class SyncService {

    private val db: FirebaseFirestore = Firebase.firestore
    private val uid: String? get() = Firebase.auth.currentUser?.uid

    private val _syncFailed = MutableStateFlow(false)
    val syncFailed: StateFlow<Boolean> = _syncFailed

    /** Invoked when Firestore returns permission-denied / unauthenticated. */
    var onAuthError: (() -> Unit)? = null

    private var expenseListener: ListenerRegistration? = null

    private fun ref(uid: String) =
        db.collection("users").document(uid).collection("expenses")

    // ---------- Real-time listener ----------

    fun startExpenseListener(
        uid: String,
        customCategories: List<Category>,
        onUpdate: (List<Expense>) -> Unit,
    ) {
        expenseListener?.remove()
        _syncFailed.value = false
        expenseListener = ref(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    _syncFailed.value = true
                    if (isAuthError(err)) onAuthError?.invoke()
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                _syncFailed.value = false
                val expenses = snap.documents.mapNotNull { decode(it.data, customCategories) }
                onUpdate(expenses)
            }
    }

    fun stopExpenseListener() {
        expenseListener?.remove()
        expenseListener = null
        _syncFailed.value = false
    }

    private fun isAuthError(err: Throwable): Boolean {
        val code = (err as? FirebaseFirestoreException)?.code
        // Only treat UNAUTHENTICATED as a sign-out trigger.
        // PERMISSION_DENIED can be a transient rules issue or a race condition
        // during session handoff — signing the user out for that causes the
        // "immediately logged out after update" bug.
        return code == FirebaseFirestoreException.Code.UNAUTHENTICATED
    }

    // ---------- Single-doc operations ----------

    suspend fun upload(expense: Expense) {
        val u = uid ?: throw SyncError.NotSignedIn
        ref(u).document(expense.id).set(encode(expense)).await()
    }

    suspend fun delete(id: String) {
        val u = uid ?: throw SyncError.NotSignedIn
        ref(u).document(id).delete().await()
    }

    suspend fun uploadAll(expenses: List<Expense>) {
        if (expenses.isEmpty()) return
        val u = uid ?: throw SyncError.NotSignedIn
        val batch = db.batch()
        for (e in expenses) batch.set(ref(u).document(e.id), encode(e))
        batch.commit().await()
    }

    suspend fun fetchAll(customCategories: List<Category>): List<Expense> {
        val u = uid ?: return emptyList()
        return runCatching {
            val snap = ref(u).orderBy("createdAt", Query.Direction.DESCENDING)
                .get(Source.SERVER).await()
            _syncFailed.value = false
            snap.documents.mapNotNull { decode(it.data, customCategories) }
        }.onFailure {
            _syncFailed.value = true
            if (isAuthError(it)) onAuthError?.invoke()
        }.getOrDefault(emptyList())
    }

    suspend fun deleteAll() {
        val u = uid ?: throw SyncError.NotSignedIn
        val snap = ref(u).get().await()
        val batch = db.batch()
        snap.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
    }

    // ---------- Category budgets ----------

    suspend fun saveCategoryBudget(categoryId: String, amount: Double) {
        val u = uid ?: throw SyncError.NotSignedIn
        val doc = db.collection("users").document(u)
        runCatching {
            doc.update("categoryBudgets.$categoryId", amount).await()
        }.recoverCatching {
            doc.set(mapOf("categoryBudgets" to mapOf(categoryId to amount)),
                com.google.firebase.firestore.SetOptions.merge()).await()
        }.getOrThrow()
    }

    suspend fun removeCategoryBudget(categoryId: String) {
        val u = uid ?: throw SyncError.NotSignedIn
        db.collection("users").document(u)
            .update("categoryBudgets.$categoryId", FieldValue.delete()).await()
    }

    suspend fun fetchCategoryBudgets(): Map<String, Double> {
        val u = uid ?: return emptyMap()
        return runCatching {
            val doc = db.collection("users").document(u).get().await()
            @Suppress("UNCHECKED_CAST")
            (doc.data?.get("categoryBudgets") as? Map<String, Double>) ?: emptyMap()
        }.onFailure { if (isAuthError(it)) onAuthError?.invoke() }
            .getOrDefault(emptyMap())
    }

    // ---------- Encoding ----------

    private fun encode(e: Expense): Map<String, Any> = mapOf(
        "id"           to e.id,
        "title"        to e.title,
        "amountStr"    to e.amount.toPlainString(),
        "amount"       to e.amount.toDouble(),
        "categoryId"   to e.category.id,
        "categoryName" to e.category.name,
        "createdAt"    to com.google.firebase.Timestamp(Date(e.createdAtEpochMs)),
        "type"         to e.type.name,
    )

    private fun decode(data: Map<String, Any?>?, customCategories: List<Category>): Expense? {
        if (data == null) return null
        val id = data["id"] as? String ?: return null
        val title = data["title"] as? String ?: return null
        val catId = data["categoryId"] as? String ?: return null
        val ts = data["createdAt"] as? com.google.firebase.Timestamp ?: return null
        val typeStr = data["type"] as? String ?: return null

        val amount: BigDecimal = (data["amountStr"] as? String)?.let { BigDecimal(it) }
            ?: (data["amount"] as? Number)?.let { BigDecimal.valueOf(it.toDouble()) }
            ?: return null

        val all = Category.allBuiltIn + customCategories
        val catName = data["categoryName"] as? String ?: ""
        val category = all.firstOrNull { it.id == catId }
            ?: customCategories.firstOrNull { it.name.equals(catName, ignoreCase = true) }
            ?: Category.other

        return Expense(
            id = id,
            title = title,
            amount = amount,
            category = category,
            createdAtEpochMs = ts.toDate().time,
            type = runCatching { TransactionType.valueOf(typeStr) }.getOrDefault(TransactionType.expense),
        )
    }
}

sealed class SyncError(msg: String) : Exception(msg) {
    object NotSignedIn : SyncError("No signed-in user")
}
