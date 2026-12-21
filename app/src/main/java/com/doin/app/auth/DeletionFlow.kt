package com.doin.app.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Provider { Password, Google }
internal enum class DeletionStep {
    Idle, Confirm, Credentials, Verifying, Submitting, Failed, Pending, Completed
}
internal data class DeletionState(
    val uid: String? = null,
    val step: DeletionStep = DeletionStep.Idle,
    val providers: List<Provider> = emptyList(),
    val message: String? = null,
    val cleanupFailed: Boolean = false
) {
    val locked get() = step == DeletionStep.Pending || step == DeletionStep.Completed
}

internal interface DeletionService {
    val currentUid: String?
    fun providers(): List<Provider>
    suspend fun recentlyAuthenticated(uid: String): Boolean
    suspend fun reauthenticate(uid: String, provider: Provider, proof: String)
    suspend fun submit(uid: String): String
    fun submissionFailure(error: Exception): String =
        "We couldn’t confirm deletion. Check your connection and reopen DOIN."
}

// Serialized on main. No credentials go into UI state or savedInstanceState.
internal class DeletionFlow(
    private val service: DeletionService,
    private val closeWorkspace: (String, String) -> Boolean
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
        if (mutable.value.step in listOf(DeletionStep.Confirm, DeletionStep.Credentials, DeletionStep.Verifying, DeletionStep.Failed)) {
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
        finishLocally(uid, next)
    }

    fun retryLocalCleanup(uid: String) {
        val current = mutable.value
        if (current.cleanupFailed && current.uid == uid && service.currentUid == uid) {
            finishLocally(uid, current.step)
        }
    }

    private fun finishLocally(uid: String, step: DeletionStep) {
        val persisted = closeWorkspace(uid, if (step == DeletionStep.Pending) "pending" else "completed")
        mutable.value = DeletionState(uid, step, cleanupFailed = !persisted)
    }

    suspend fun confirm(typed: String) {
        if (typed != "DELETE" || mutable.value.step != DeletionStep.Confirm) return
        proceed { uid, _ -> service.recentlyAuthenticated(uid) }
    }

    suspend fun verify(provider: Provider, password: String, google: suspend () -> String?) {
        val start = mutable.value
        if (start.step != DeletionStep.Credentials || provider !in start.providers ||
            (provider == Provider.Password && password.isEmpty())) return
        proceed { uid, valid ->
            val proof = if (provider == Provider.Google) google() else password
            if (!valid()) return@proceed false
            if (proof.isNullOrEmpty()) {
                cancel()
                return@proceed false
            }
            service.reauthenticate(uid, provider, proof)
            true
        }
    }

    private suspend fun proceed(verify: suspend (String, () -> Boolean) -> Boolean) {
        val start = mutable.value
        val uid = start.uid ?: return
        if (uid != service.currentUid) return
        val attempt = ++generation
        fun valid() = attempt == generation && service.currentUid == uid
        mutable.value = start.copy(step = DeletionStep.Verifying)
        try {
            val verified = verify(uid, ::valid)
            if (!valid()) return
            check(start.providers.isNotEmpty())
            if (!verified) {
                mutable.value = start.copy(step = DeletionStep.Credentials)
                return
            }
            mutable.value = start.copy(step = DeletionStep.Submitting)
            val status = service.submit(uid)
            check(status in listOf("pending", "processing", "completed"))
            if (valid()) acknowledged(uid, status)
        } catch (e: CancellationException) {
            if (valid()) cancel()
            throw e
        } catch (error: Exception) {
            if (!valid()) return
            val message = if (mutable.value.step == DeletionStep.Submitting)
                service.submissionFailure(error)
            else "Couldn’t verify this account. Check your connection and sign-in details."
            mutable.value = start.copy(step = DeletionStep.Failed, message = message)
        }
    }
}
