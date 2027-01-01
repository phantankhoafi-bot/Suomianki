package com.example.data.cloud

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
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

interface CloudStorageGateway {
    suspend fun getUserProfile(uid: String): Result<CloudUserProfile?>
    suspend fun upsertUserProfile(uid: String, profile: CloudUserProfile, existsAlready: Boolean): Result<Unit>

    suspend fun getDecks(uid: String): Result<List<CloudDeck>>
    suspend fun upsertDeck(uid: String, deck: CloudDeck, existsAlready: Boolean): Result<Unit>
    suspend fun deleteDeck(uid: String, deckDocId: String): Result<Unit>

    suspend fun getCards(uid: String): Result<List<CloudCard>>
    suspend fun upsertCard(uid: String, card: CloudCard, existsAlready: Boolean): Result<Unit>
    suspend fun deleteCard(uid: String, cardDocId: String): Result<Unit>

    suspend fun getReviewLogs(uid: String): Result<List<CloudReviewLog>>
    suspend fun createReviewLog(uid: String, log: CloudReviewLog): Result<Unit>

    fun observeDecks(uid: String): Flow<List<CloudDeck>>
    fun observeCards(uid: String): Flow<List<CloudCard>>
}

class CloudFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : CloudStorageGateway {

    // CRITICAL: Always resolve the provisioned named database ID from firebase_applet_config.xml
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAuthenticatedUserId(expectedUid: String): String {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank()) {
            throw IllegalStateException("Người dùng chưa đăng nhập Google.")
        }
        check(currentUid == expectedUid) {
            "Tài khoản đăng nhập đã thay đổi; hủy thao tác ghi chéo người dùng."
        }
        return currentUid
    }

    override suspend fun getUserProfile(uid: String): Result<CloudUserProfile?> {
        val path = "users/$uid"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val snap = db.collection("users").document(verifiedUid).get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    snap.toObject(
                        CloudUserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertUserProfile(
        uid: String,
        profile: CloudUserProfile,
        existsAlready: Boolean
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val docRef = db.collection("users").document(verifiedUid)
            if (existsAlready) {
                docRef.update(profile.toUpdateMap()).await()
            } else {
                docRef.set(profile.copy(userId = verifiedUid).toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existsAlready) OperationType.UPDATE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    override suspend fun getDecks(uid: String): Result<List<CloudDeck>> {
        val path = "users/$uid/decks"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val snap = db.collection("users").document(verifiedUid).collection("decks").get().await()
            val list = snap.toObjects(
                CloudDeck::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertDeck(
        uid: String,
        deck: CloudDeck,
        existsAlready: Boolean
    ): Result<Unit> {
        val docId = deck.id.ifBlank { CloudIdGenerator.deckDocId(deck.name) }
        val path = "users/$uid/decks/$docId"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val docRef = db.collection("users").document(verifiedUid).collection("decks").document(docId)
            if (existsAlready) {
                docRef.update(deck.toUpdateMap()).await()
            } else {
                docRef.set(deck.copy(userId = verifiedUid).toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existsAlready) OperationType.UPDATE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    override suspend fun deleteDeck(uid: String, deckDocId: String): Result<Unit> {
        val path = "users/$uid/decks/$deckDocId"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            require(deckDocId.isNotBlank()) { "deckDocId must not be blank" }
            db.collection("users").document(verifiedUid)
                .collection("decks").document(deckDocId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun getCards(uid: String): Result<List<CloudCard>> {
        val path = "users/$uid/cards"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val snap = db.collection("users").document(verifiedUid).collection("cards").get().await()
            val list = snap.toObjects(
                CloudCard::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertCard(
        uid: String,
        card: CloudCard,
        existsAlready: Boolean
    ): Result<Unit> {
        val docId = card.id.ifBlank { CloudIdGenerator.cardDocId(card.deckName, card.lemma) }
        val path = "users/$uid/cards/$docId"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val docRef = db.collection("users").document(verifiedUid).collection("cards").document(docId)
            if (existsAlready) {
                docRef.update(card.toUpdateMap()).await()
            } else {
                docRef.set(card.copy(userId = verifiedUid).toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existsAlready) OperationType.UPDATE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    override suspend fun deleteCard(uid: String, cardDocId: String): Result<Unit> {
        val path = "users/$uid/cards/$cardDocId"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            require(cardDocId.isNotBlank()) { "cardDocId must not be blank" }
            db.collection("users").document(verifiedUid)
                .collection("cards").document(cardDocId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun getReviewLogs(uid: String): Result<List<CloudReviewLog>> {
        val path = "users/$uid/reviewLogs"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val snap = db.collection("users").document(verifiedUid).collection("reviewLogs").get().await()
            val list = snap.toObjects(
                CloudReviewLog::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun createReviewLog(uid: String, log: CloudReviewLog): Result<Unit> {
        val docId = log.id.ifBlank {
            CloudIdGenerator.reviewLogDocId(log.deckName, log.cardLemma, log.reviewedAt)
        }
        val path = "users/$uid/reviewLogs/$docId"
        return try {
            val verifiedUid = requireAuthenticatedUserId(uid)
            val docRef = db.collection("users").document(verifiedUid).collection("reviewLogs").document(docId)
            docRef.set(log.copy(userId = verifiedUid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override fun observeDecks(uid: String): Flow<List<CloudDeck>> = flow {
        val verifiedUid = requireAuthenticatedUserId(uid)
        val path = "users/$verifiedUid/decks"
        emitAll(
            db.collection("users").document(verifiedUid).collection("decks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudDeck::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == verifiedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeCards(uid: String): Flow<List<CloudCard>> = flow {
        val verifiedUid = requireAuthenticatedUserId(uid)
        val path = "users/$verifiedUid/cards"
        emitAll(
            db.collection("users").document(verifiedUid).collection("cards")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudCard::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == verifiedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }
}
