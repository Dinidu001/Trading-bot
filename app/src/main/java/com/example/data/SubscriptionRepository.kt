package com.example.data

import android.content.Context
import com.example.R
import com.example.model.SlipRequestRecord
import com.example.model.SlipReviewStatus
import com.example.model.SubscriptionPackage
import com.example.model.SubscriptionStatus
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

class SubscriptionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")
    }

    suspend fun ensureUserProfileExists(user: FirebaseUser): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val ref = db.collection("users").document(user.uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val displayName = user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")
                    ?: "Trader"
                val payload = mapOf(
                    "userId" to user.uid,
                    "email" to (user.email ?: "").take(160),
                    "displayName" to displayName.take(100),
                    "approvedPackage" to SubscriptionPackage.FREE.name,
                    "subscriptionStatus" to SubscriptionStatus.NONE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserSlips(userId: String): Flow<List<SlipRequestRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "slip_requests"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { querySnap ->
                    querySnap.toObjects(SlipRequestRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllSlipsForAdmin(): Flow<List<SlipRequestRecord>> = flow {
        val uid = requireUserId()
        val path = "slip_requests"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { querySnap ->
                    querySnap.toObjects(SlipRequestRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { querySnap ->
                    querySnap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun submitSlipRequest(
        requestedPackage: SubscriptionPackage,
        slipBase64: String,
        bankReference: String
    ): Result<String> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google before uploading payment slip."))
        require(requestedPackage == SubscriptionPackage.LITE_BTC || requestedPackage == SubscriptionPackage.PREMIUM_ALL) {
            "Invalid paid package selected."
        }
        val uid = user.uid
        val reqId = "SLIP_${System.currentTimeMillis()}"
        val slipPath = "slip_requests/$reqId"
        return try {
            ensureUserProfileExists(user)

            val amountUsd = if (requestedPackage == SubscriptionPackage.LITE_BTC) 10L else 30L
            val userName = (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "Trader").take(100)
            val userEmail = (user.email ?: "").take(160)

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "userEmail" to userEmail,
                "userName" to userName,
                "requestedPackage" to requestedPackage.name,
                "amountUsd" to amountUsd,
                "slipBase64" to slipBase64.take(290_000),
                "status" to SlipReviewStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (bankReference.isNotBlank()) {
                payload["bankReference"] = bankReference.trim().take(120)
            }

            db.collection("slip_requests").document(reqId).set(payload).await()

            // Mark user subscription as PENDING
            db.collection("users").document(uid).update(
                mapOf(
                    "subscriptionStatus" to SubscriptionStatus.PENDING.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(reqId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, slipPath)
            Result.failure(e)
        }
    }

    suspend fun reviewSlipRequest(
        slip: SlipRequestRecord,
        approve: Boolean,
        reviewerLabel: String
    ): Result<Unit> {
        val slipPath = "slip_requests/${slip.id}"
        return try {
            requireUserId()
            require(slip.id.isNotBlank()) { "Missing slip ID" }
            require(slip.userId.isNotBlank()) { "Missing slip user ID" }
            val newSlipStatus = if (approve) SlipReviewStatus.APPROVED.name else SlipReviewStatus.REJECTED.name

            val batch = db.batch()
            val slipRef = db.collection("slip_requests").document(slip.id)
            batch.update(
                slipRef,
                mapOf(
                    "status" to newSlipStatus,
                    "reviewedBy" to reviewerLabel.take(160),
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val userRef = db.collection("users").document(slip.userId)
            val userUpdates = if (approve) {
                mapOf(
                    "approvedPackage" to slip.requestedPackage,
                    "subscriptionStatus" to SubscriptionStatus.APPROVED.name,
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "subscriptionStatus" to SubscriptionStatus.REJECTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            batch.update(userRef, userUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, slipPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserPackageAsAdmin(
        targetUserId: String,
        pkg: SubscriptionPackage
    ): Result<Unit> {
        val userPath = "users/$targetUserId"
        return try {
            requireUserId()
            require(targetUserId.isNotBlank()) { "Missing user ID" }
            val newStatus = if (pkg == SubscriptionPackage.FREE) {
                SubscriptionStatus.NONE.name
            } else {
                SubscriptionStatus.APPROVED.name
            }
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "approvedPackage" to pkg.name,
                    "subscriptionStatus" to newStatus,
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userPath)
            Result.failure(e)
        }
    }
}
