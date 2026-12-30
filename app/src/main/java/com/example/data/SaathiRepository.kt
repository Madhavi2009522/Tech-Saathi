package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val VALID_PHONE_REGEX = Regex("^[0-9+\\-() ]+$")

class SaathiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to sync your Tech Saathi data.")

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun savePreferences(
        userId: String,
        preferredLanguage: String,
        saveChatHistory: Boolean,
        largeTextEnabled: Boolean,
        speechSlowMode: Boolean,
        existsAlready: Boolean,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            val safeLang = if (preferredLanguage in setOf("en", "te", "hi")) preferredLanguage else "en"
            val docRef = db.collection("users").document(uid)
            if (existsAlready) {
                docRef.update(
                    mapOf(
                        "preferredLanguage" to safeLang,
                        "saveChatHistory" to saveChatHistory,
                        "largeTextEnabled" to largeTextEnabled,
                        "speechSlowMode" to speechSlowMode,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "preferredLanguage" to safeLang,
                        "saveChatHistory" to saveChatHistory,
                        "largeTextEnabled" to largeTextEnabled,
                        "speechSlowMode" to speechSlowMode,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsAlready) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensurePreferencesDocument(userId: String): Result<UserPreferences> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserPreferences::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserPreferences(userId = uid)
                Result.success(existing)
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "preferredLanguage" to "en",
                        "saveChatHistory" to false,
                        "largeTextEnabled" to false,
                        "speechSlowMode" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(
                    UserPreferences(
                        id = uid,
                        userId = uid,
                        preferredLanguage = "en",
                        saveChatHistory = false,
                        largeTextEnabled = false,
                        speechSlowMode = true,
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeContacts(userId: String): Flow<List<TrustedContact>> = flow {
        val path = "users/$userId/contacts"
        emitAll(
            db.collection("users").document(userId).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(TrustedContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addContact(
        userId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        category: ContactCategory,
    ): Result<Unit> {
        val path = "users/$userId/contacts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            val cleanName = name.trim().take(60)
            val cleanRel = relationship.trim().take(40)
            val cleanPhone = phoneNumber.trim().take(20)
            require(cleanName.isNotEmpty()) { "Please enter a contact name." }
            require(cleanRel.isNotEmpty()) { "Please enter a relationship (for example, Daughter or Doctor)." }
            require(cleanPhone.length in 3..20 && VALID_PHONE_REGEX.matches(cleanPhone)) {
                "Please enter a valid phone number."
            }
            val docRef = db.collection("users").document(uid).collection("contacts").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "relationship" to cleanRel,
                    "phoneNumber" to cleanPhone,
                    "category" to category.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateContact(
        userId: String,
        contactId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        category: ContactCategory,
    ): Result<Unit> {
        val path = "users/$userId/contacts/$contactId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            require(contactId.isNotBlank()) { "Missing contact ID." }
            val cleanName = name.trim().take(60)
            val cleanRel = relationship.trim().take(40)
            val cleanPhone = phoneNumber.trim().take(20)
            require(cleanName.isNotEmpty()) { "Please enter a contact name." }
            require(cleanRel.isNotEmpty()) { "Please enter a relationship." }
            require(cleanPhone.length in 3..20 && VALID_PHONE_REGEX.matches(cleanPhone)) {
                "Please enter a valid phone number."
            }
            db.collection("users").document(uid).collection("contacts").document(contactId)
                .update(
                    mapOf(
                        "name" to cleanName,
                        "relationship" to cleanRel,
                        "phoneNumber" to cleanPhone,
                        "category" to category.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(userId: String, contactId: String): Result<Unit> {
        val path = "users/$userId/contacts/$contactId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            db.collection("users").document(uid).collection("contacts").document(contactId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(userId: String): Flow<List<ChatMessageRecord>> = flow {
        val path = "users/$userId/messages"
        emitAll(
            db.collection("users").document(userId).collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveMessage(
        userId: String,
        role: String,
        text: String,
        language: String,
    ): Result<Unit> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            val safeRole = if (role == "model") "model" else "user"
            val safeText = text.trim().take(4000)
            if (safeText.isEmpty()) return Result.success(Unit)
            val safeLang = if (language in setOf("en", "te", "hi")) language else "en"
            db.collection("users").document(uid).collection("messages").document()
                .set(
                    mapOf(
                        "userId" to uid,
                        "role" to safeRole,
                        "text" to safeText,
                        "language" to safeLang,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMessages(userId: String): Result<Unit> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            val colRef = db.collection("users").document(uid).collection("messages")
            val docs = colRef.get().await().documents
            if (docs.isNotEmpty()) {
                val batch = db.batch()
                docs.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeScamChecks(userId: String): Flow<List<ScamCheckRecord>> = flow {
        val path = "users/$userId/scam_checks"
        emitAll(
            db.collection("users").document(userId).collection("scam_checks")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ScamCheckRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveScamCheck(
        userId: String,
        result: ScamAnalysisResult,
        language: String,
    ): Result<Unit> {
        val path = "users/$userId/scam_checks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            val safeLang = if (language in setOf("en", "te", "hi")) language else "en"
            db.collection("users").document(uid).collection("scam_checks").document()
                .set(
                    mapOf(
                        "userId" to uid,
                        "inputType" to result.inputType.name,
                        "summary" to result.summary.trim().take(300).ifEmpty { "Checked suspicious item" },
                        "riskLevel" to result.riskLevel.name,
                        "indicators" to result.indicators.map { it.trim() }.filter { it.isNotEmpty() }.take(10),
                        "explanation" to result.explanation.trim().take(1000).ifEmpty { "Review carefully." },
                        "safetySteps" to result.safetySteps.map { it.trim() }.filter { it.isNotEmpty() }.take(10),
                        "language" to safeLang,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScamCheck(userId: String, checkId: String): Result<Unit> {
        val path = "users/$userId/scam_checks/$checkId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account changed." }
            db.collection("users").document(uid).collection("scam_checks").document(checkId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
