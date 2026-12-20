package com.doin.app.auth

import com.doin.app.data.doinFirestore

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.resultOnline(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener {
        if (it.isSuccessful) continuation.resume(it.result)
        else continuation.resumeWithException(it.exception ?: IllegalStateException())
    }
}

internal class FirebaseDeletion(private val auth: FirebaseAuth) : DeletionService {
    override val currentUid get() = auth.currentUser?.uid
    private val db get() = doinFirestore
    private fun user(uid: String) = requireNotNull(auth.currentUser?.takeIf { it.uid == uid })
    private fun request(uid: String): DocumentReference {
        require(uid.isNotBlank() && '/' !in uid)
        return db.collection("deletionRequests").document(uid)
    }

    override fun providers() = auth.currentUser?.providerData.orEmpty().mapNotNull {
        when (it.providerId) {
            EmailAuthProvider.PROVIDER_ID -> Provider.Password
            GoogleAuthProvider.PROVIDER_ID -> Provider.Google
            else -> null
        }
    }.distinct()

    override suspend fun reauthenticate(uid: String, provider: Provider, proof: String) {
        val account = user(uid)
        require(provider in providers())
        val credential = when (provider) {
            Provider.Password -> EmailAuthProvider.getCredential(requireNotNull(account.email), proof)
            Provider.Google -> GoogleAuthProvider.getCredential(proof, null)
        }
        account.reauthenticate(credential).resultOnline()
        user(uid).getIdToken(true).resultOnline()
        check(currentUid == uid)
    }

    override suspend fun submit(uid: String): String {
        val ref = request(uid)
        // Transactions need a server round trip. Never use an offline-queued set().
        return db.runTransaction(TransactionOptions.Builder().setMaxAttempts(1).build()) { tx ->
            user(uid)
            val existing = tx.get(ref)
            user(uid)
            if (existing.exists()) {
                requireNotNull(existing.getString("status")).also {
                    require(it in listOf("pending", "processing", "completed"))
                }
            } else {
                tx.set(ref, mapOf("uid" to uid, "status" to "pending",
                    "requestedAt" to FieldValue.serverTimestamp()))
                "pending"
            }
        }.resultOnline()
    }

    fun watch(uid: String, onStatus: (String) -> Unit, failed: () -> Unit, missing: () -> Unit): ListenerRegistration {
        val account = user(uid)
        // Check the captured user even if an expired token forces sign-out before
        // the snapshot listener can read the completed request.
        fun checkIdentity() = account.reload().addOnFailureListener {
            if ((it as? FirebaseAuthInvalidUserException)?.errorCode == "ERROR_USER_NOT_FOUND") missing()
        }
        checkIdentity()
        return request(uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (uid != currentUid) return@addSnapshotListener
            if (error != null) {
                failed()
                if (error.code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                    checkIdentity()
                }
            } else if (snapshot != null && !snapshot.metadata.hasPendingWrites() && !snapshot.metadata.isFromCache) {
                snapshot.getString("status")?.let(onStatus)
            }
        }
    }
}
