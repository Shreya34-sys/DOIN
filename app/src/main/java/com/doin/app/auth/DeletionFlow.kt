package com.doin.app.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Provider { Password, Google }
internal enum class DeletionStep {
    Idle, Confirm, Verifying, Submitting, Failed, Pending, Completed
}
internal data class DeletionState(
    val uid: String? = null,
    val step: DeletionStep = DeletionStep.Idle,
    val providers: List<Provider> = emptyList(),
    val message: String? = null
) {
    val locked get() = step == DeletionStep.Pending || step == DeletionStep.Completed
}

internal interface DeletionService {
    val currentUid: String?
    fun providers(): List<Provider>
    suspend fun reauthenticate(uid: String, provider: Provider, proof: String)
    suspend fun submit(uid: String): String
}

// Serialized on main. No credentials go into UI state or savedInstanceState.
internal class DeletionFlow(
    private val service: DeletionService,
    private val closeWorkspace: (String, String) -> Unit
) {
    private val mutable = MutableStateFlow(DeletionState())
    val state = mutable.asStateFlow()
    private var generation = 0

    fun bind(uid: String?) {
        generation++
        mutable.value = DeletionState(uid)
    }

    fun open(uid: String) {
        if (uid != service.currentUid || uid != mutable.value.uid || mutable.value.step != DeletionStep.Idle) return
        mutable.value = DeletionState(uid, DeletionStep.Confirm, service.providers())
    }

    fun cancel() {
        if (mutable.value.step in listOf(DeletionStep.Confirm, DeletionStep.Verifying, DeletionStep.Failed)) {
            bind(mutable.value.uid)
        }
    }

    fun acknowledged(uid: String, status: String) {
        if (uid != mutable.value.uid || uid != service.currentUid || mutable.value.step == DeletionStep.Completed) return
        val next = when (status) {
            "pending", "processing" -> DeletionStep.Pending
            "completed" -> DeletionStep.Completed
            else -> return
        }
        if (next == mutable.value.step) return
        generation++
        closeWorkspace(uid, if (next == DeletionStep.Pending) "pending" else "completed")
        mutable.value = DeletionState(uid, next)
    }

    suspend fun confirm(provider: Provider, password: String, confirmed: Boolean, google: suspend () -> String?) {
        val start = mutable.value
        val uid = start.uid ?: return
        if (!confirmed || start.step != DeletionStep.Confirm || provider !in start.providers ||
            uid != service.currentUid || (provider == Provider.Password && password.isEmpty())) return
        val attempt = ++generation
        fun valid() = attempt == generation && service.currentUid == uid
        mutable.value = start.copy(step = DeletionStep.Verifying)
        try {
            val proof = when (provider) {
                Provider.Password -> password
                Provider.Google -> google()
            }
            if (!valid()) return
            if (proof.isNullOrEmpty()) return cancel()
            service.reauthenticate(uid, provider, proof)
            if (!valid()) return
            mutable.value = start.copy(step = DeletionStep.Submitting)
            val status = service.submit(uid)
            if (valid()) acknowledged(uid, status)
        } catch (e: CancellationException) {
            if (valid()) cancel()
            throw e
        } catch (_: Exception) {
            if (!valid()) return
            val message = if (mutable.value.step == DeletionStep.Submitting)
                "No server confirmation. Check your connection and request status before trying again."
            else "Verification failed. Check your connection and use this account’s sign-in details. No request was sent."
            mutable.value = start.copy(step = DeletionStep.Failed, message = message)
        }
    }
}
