package com.doin.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*

// The per-UID journal is the offline store. A shared SDK disk cache cannot be
// erased for one account without also removing other accounts' cached data.
internal val doinFirestore by lazy {
    FirebaseFirestore.getInstance().apply {
        firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
            .build()
    }
}

// The UID journal owns offline writes. Transactions recheck the winning revision on
// the server so reconnects cannot overwrite a concurrent delete or repeat an import.
internal class FirestoreSync(private val uid: String, private val store: AccountStore) {
    private val listeners = mutableListOf<ListenerRegistration>()
    private val confirmed = mutableSetOf<String>()
    private val cached = mutableSetOf<String>()
    private val busy = mutableSetOf<String>()
    private val awaiting = mutableMapOf<String, String>()
    private val blocked = mutableSetOf<String>()
    private var message: String? = null
    private lateinit var user: DocumentReference
    @Volatile private var closed = false

    private fun current() = !closed && FirebaseAuth.getInstance().currentUser?.uid == uid

    fun close() {
        closed = true
        listeners.forEach { it.remove() }
        listeners.clear()
    }

    private fun report(label: String) {
        store.status.value = store.status.value.copy(label = label)
    }

    private fun fail() {
        close()
        report("Retry · Check your connection, Firebase setup and access rules")
    }

    fun start() {
        runCatching {
            require(uid.isNotBlank() && '/' !in uid && current())
            user = doinFirestore.collection("users").document(uid)
            settings.forEach { path ->
                listeners += user.collection("settings").document(path.substringAfter('/'))
                    .addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
                    snapshot(path, doc?.metadata, listOfNotNull(doc), error)
                }
            }
            collections.keys.forEach { name ->
                listeners += user.collection(name).addSnapshotListener(MetadataChanges.INCLUDE) { result, error ->
                    snapshot(name, result?.metadata, result?.documents.orEmpty(), error)
                }
            }
        }.onFailure { fail() }
    }

    private fun DocumentSnapshot.record(): Record {
        val deleted = getBoolean("deleted") == true
        return Record(requireNotNull(getString("revision")), if (deleted) null else requireNotNull(getString("payload")))
    }

    private fun snapshot(source: String, metadata: SnapshotMetadata?, docs: List<DocumentSnapshot>, error: Exception?) {
        if (!current()) return
        if (error != null || metadata == null) return fail()
        if (metadata.isFromCache) cached.add(source) else cached.remove(source)
        if (metadata.isFromCache || metadata.hasPendingWrites()) {
            confirmed.remove(source)
        } else {
            runCatching {
                store.receive(docs.filter { it.exists() }.associate {
                    "${it.reference.parent.id}/${it.id}" to it.record()
                })
            }.onFailure { return fail() }
            confirmed.add(source)
        }
        flush()
    }

    fun flush() {
        if (!current()) return
        if (confirmed.size < collections.size + settings.size) {
            report(when {
                store.hasPending() -> "Pending"
                cached.isNotEmpty() -> "Offline"
                else -> "Syncing"
            })
            return
        }
        val pending = store.pending()
        awaiting.keys.retainAll(pending.keys)
        if (busy.size < 4) {
            for ((path, change) in pending) {
                if (busy.size >= 4) break
                if (path in busy || awaiting[path] == change.revision || change.revision in blocked) continue
                if ((change.payload?.toByteArray()?.size ?: 0) > 1_040_000) {
                    blocked.add(change.revision)
                    continue
                }
                busy.add(path)
                runCatching { send(path, change) }.onFailure { return fail() }
            }
        }
        report(when {
            pending.values.any { it.revision in blocked } -> "Retry · Shorten oversized text"
            message != null -> message!!
            busy.isNotEmpty() || pending.isNotEmpty() -> "Pending"
            else -> "Synced"
        })
    }

    private fun send(path: String, change: Record) {
        require(path.count { it == '/' } == 1)
        val ref = user.collection(path.substringBefore('/')).document(path.substringAfter('/'))
        user.firestore.runTransaction { tx ->
            check(current())
            val doc = tx.get(ref)
            if (!doc.exists() || change.beats(doc.record())) {
                check(current())
                tx.set(ref, mapOf(
                    "revision" to change.revision,
                    "payload" to change.payload,
                    "deleted" to (change.payload == null),
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            true
        }.addOnCompleteListener { task ->
            if (!current()) return@addOnCompleteListener
            if (!task.isSuccessful) {
                val code = (task.exception as? FirebaseFirestoreException)?.code
                if (code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED) {
                    message = "Pending · Waiting for connection"
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        if (current()) {
                            message = null
                            busy.remove(path)
                            flush()
                        }
                    }, 5000)
                    flush()
                } else fail()
            } else {
                busy.remove(path)
                // Wait for the listener to acknowledge this revision before resubmitting.
                awaiting[path] = change.revision
                flush()
            }
        }
    }
}
