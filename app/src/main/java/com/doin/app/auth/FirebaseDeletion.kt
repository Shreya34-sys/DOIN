package com.doin.app.auth

import com.doin.app.data.doinFirestore
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.resultOnline(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener {
        if (it.isSuccessful) continuation.resume(it.result)
        else continuation.resumeWithException(it.exception ?: IllegalStateException())
    }
}

// This only determines whether to prompt. Rules enforce the five-minute
// auth_time window against server time, independently of the device clock.
internal fun recentSignIn(authSeconds: Long?, nowMs: Long): Boolean =
    authSeconds != null && authSeconds > 0 && nowMs - authSeconds * 1000 in 0L until 300_000L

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

    override suspend fun recentlyAuthenticated(uid: String): Boolean {
        val token = user(uid).getIdToken(false).resultOnline()
        check(currentUid == uid)
        return recentSignIn((token.claims["auth_time"] as? Number)?.toLong(), System.currentTimeMillis())
    }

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

    override fun submissionFailure(error: Exception): String =
        when ((error as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "We couldn’t confirm deletion. Sign in again or contact support."
            else -> super.submissionFailure(error)
        }

    // Only the trusted processor can write the final server timestamp.
    private fun DocumentSnapshot.requestStatus(uid: String): String? {
        if (id != uid || metadata.hasPendingWrites() || metadata.isFromCache) return null
        val status = get("status") as? String
        return when (status) {
            "pending", "processing" -> status.takeIf { get("uid") == uid && get("requestedAt") is Timestamp }
            "completed" -> status.takeIf { get("completedAt") is Timestamp }
            else -> null
        }
    }

    override suspend fun submit(uid: String): String {
        val ref = request(uid)
        try {
            // Transactions need a server round trip. Never use an offline-queued set().
            // Keep the SDK retry policy so concurrent devices converge on the first request.
            return db.runTransaction { tx ->
                user(uid)
                val existing = tx.get(ref)
                user(uid)
                if (existing.exists()) {
                    requireNotNull(existing.requestStatus(uid))
                } else {
                    tx.set(ref, mapOf("uid" to uid, "status" to "pending",
                        "requestedAt" to FieldValue.serverTimestamp()))
                    "pending"
                }
            }.resultOnline()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (currentUid != uid) throw failure
            try {
                // A commit can reach Firestore even when its response is lost. Resolve
                // that outcome from the server before asking the user to retry.
                val existing = ref.get(Source.SERVER).resultOnline()
                check(currentUid == uid)
                if (existing.exists()) {
                    return requireNotNull(existing.requestStatus(uid))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (reconcileFailure: Exception) {
                failure.addSuppressed(reconcileFailure)
            }
            throw failure
        }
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
            } else {
                snapshot?.requestStatus(uid)?.let(onStatus)
            }
        }
    }
}
