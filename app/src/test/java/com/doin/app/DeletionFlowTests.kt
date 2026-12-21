package com.doin.app

import com.doin.app.auth.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class DeletionFlowTests {
    private class Fake : DeletionService {
        override var currentUid: String? = "a"
        var recent = false
        var response = "pending"
        override suspend fun recentlyAuthenticated(uid: String) = recent
        var linked = listOf(Provider.Password, Provider.Google)
        override fun providers() = linked
        var authGate: suspend () -> Unit = {}
        var submitGate: suspend () -> Unit = {}
        val verified = mutableListOf<Provider>()
        var writes = 0
        override suspend fun reauthenticate(uid: String, provider: Provider, proof: String) {
            check(uid == currentUid && proof == "synthetic")
            verified.add(provider)
            authGate()
        }
        override suspend fun submit(uid: String): String {
            check(uid == currentUid)
            submitGate()
            writes++
            return response
        }
    }
    private val service = Fake()
    private val cleanup = mutableListOf<Pair<String,String>>()
    private val flow = DeletionFlow(service) { uid, status -> cleanup.add(uid to status) }.apply { bind("a") }
    private val step get() = flow.state.value.step
    private suspend fun send() {
        flow.confirm("DELETE")
        flow.verify(Provider.Password, "synthetic") { error("wrong provider") }
    }

    @Test fun freshSessionNeedsExactConfirmationAndSkipsCredentialPrompt() = runBlocking {
        flow.open("a")
        service.recent = true
        for (input in listOf("", "delete", "Delete", "DELETE ", " DELETE", "DELETE\n")) {
            flow.confirm(input)
            assertEquals(DeletionStep.Confirm, step)
        }
        flow.verify(Provider.Password, "synthetic") { null }
        assertEquals(0, service.writes)
        flow.confirm("DELETE")
        flow.confirm("DELETE")
        assertEquals(1, service.writes)
        assertTrue(service.verified.isEmpty())
        assertEquals(DeletionStep.Pending, step)
    }

    @Test fun authTimeMustBeRecentAndCannotBeInFuture() {
        assertTrue(recentSignIn(1000L, 1_299_999L))
        assertFalse(recentSignIn(1000L, 1_300_000L))
        assertFalse(recentSignIn(1000L, 999_999L))
        assertFalse(recentSignIn(null, 1_000_000L))
    }

    @Test fun staleSessionCanCancelBeforeProvidingCredentials() = runBlocking {
        flow.open("a")
        flow.confirm("DELETE")
        assertEquals(DeletionStep.Credentials, step)
        flow.cancel()
        flow.verify(Provider.Password, "synthetic") { null }
        assertEquals(0, service.writes)
        assertTrue(service.verified.isEmpty())
    }

    @Test fun onlyAcknowledgementLocksAndCompletionNeedsVerifiedStatus() = runBlocking {
        flow.open("a")
        val gate = CompletableDeferred<Unit>()
        service.submitGate = { gate.await() }
        val first = launch(start = CoroutineStart.UNDISPATCHED) { send() }
        assertEquals(DeletionStep.Submitting, step)
        send()
        assertTrue(cleanup.isEmpty())
        gate.complete(Unit)
        first.join()
        assertEquals(1, service.writes)
        assertEquals(DeletionStep.Pending, step)
        flow.acknowledged("a", "processing")
        flow.acknowledged("b", "completed")
        flow.open("a")
        send()
        assertEquals(1, service.writes)
        assertEquals(listOf("a" to "pending"), cleanup)
        flow.acknowledged("a", "completed")
        flow.acknowledged("a", "pending")
        assertEquals(DeletionStep.Completed, step)
        assertEquals("a" to "completed", cleanup.last())
        flow.bind(null)
        assertEquals(DeletionStep.Idle, step)
    }

    @Test fun googleCancelMismatchAndSuccess() = runBlocking {
        flow.open("a")
        flow.confirm("DELETE")
        flow.verify(Provider.Google, "") { null }
        assertEquals(DeletionStep.Idle, step)
        flow.open("a")
        flow.confirm("DELETE")
        flow.verify(Provider.Google, "") { "different" }
        assertEquals(DeletionStep.Failed, step)
        assertEquals(0, service.writes)
        flow.cancel()
        flow.open("a")
        flow.confirm("DELETE")
        flow.verify(Provider.Google, "") { "synthetic" }
        assertEquals(listOf(Provider.Google), service.verified)
        assertEquals(DeletionStep.Pending, step)
    }

    @Test fun guestUnlinkedAndUnconfirmedNeverVerify() = runBlocking {
        service.currentUid = null
        flow.bind(null)
        flow.open("a")
        send()
        assertEquals(DeletionStep.Idle, step)
        service.currentUid = "a"
        service.linked = listOf(Provider.Password)
        flow.bind("a")
        flow.open("a")
        flow.confirm("DELETE")
        flow.verify(Provider.Google, "") { error("unlinked") }
        flow.verify(Provider.Password, "") { null }
        assertTrue(service.verified.isEmpty())
        assertEquals(0, service.writes)
    }

    @Test fun incorrectPasswordAndOfflineNeverRetry() = runBlocking {
        flow.open("a")
        flow.confirm("DELETE")
        flow.verify(Provider.Password, "wrong") { null }
        assertEquals(DeletionStep.Failed, step)
        send()
        assertTrue(service.verified.isEmpty())
        flow.cancel()
        flow.open("a")
        service.authGate = { throw IOException() }
        send()
        assertEquals(DeletionStep.Failed, step)
        flow.cancel()
        flow.open("a")
        service.authGate = {}
        service.submitGate = { throw IOException() }
        send()
        assertEquals(DeletionStep.Failed, step)
        assertEquals(0, service.writes)
        assertTrue(cleanup.isEmpty())
    }

    @Test fun switchOrCancelDuringReauthenticationDropsStaleResults() = runBlocking {
        for (change in listOf(false, true)) {
            flow.open("a")
            service.authGate = {
                if (change) {
                    service.currentUid = "b"
                    flow.bind("b")
                } else flow.cancel()
            }
            send()
            assertEquals(DeletionStep.Idle, step)
        }
        flow.acknowledged("a","pending")
        assertEquals(0, service.writes)
        assertTrue(cleanup.isEmpty())
    }

    @Test fun unexpectedResponseOrLostSessionDoesNotClearData() = runBlocking {
        service.recent = true
        service.response = "unknown"
        flow.open("a")
        flow.confirm("DELETE")
        assertEquals(DeletionStep.Failed, step)
        service.currentUid = null
        flow.acknowledged("a", "completed")
        assertTrue(cleanup.isEmpty())
    }

    @Test fun fastWorkerCompletionWinsOverLateAcknowledgement() = runBlocking {
        service.recent = true
        service.submitGate = { flow.acknowledged("a", "completed") }
        flow.open("a")
        flow.confirm("DELETE")
        assertEquals(DeletionStep.Completed, step)
        assertEquals(listOf("a" to "completed"), cleanup)
    }

    @Test fun anotherPhoneCanLockWithoutLocalSubmission() {
        flow.acknowledged("a","processing")
        assertEquals(DeletionStep.Pending, step)
        assertEquals(0, service.writes)
        assertEquals(listOf("a" to "pending"), cleanup)
    }

    @Test fun failedLocalLockKeepsWorkspaceClosedAndRetriesOnlyCleanup() = runBlocking {
        var attempts = 0
        val request = DeletionFlow(service) { _, _ -> ++attempts > 1 }
        request.bind("a")
        request.open("a")
        request.confirm("DELETE")
        request.verify(Provider.Password, "synthetic") { null }
        assertTrue(request.state.value.locked)
        assertTrue(request.state.value.cleanupFailed)
        request.retryLocalCleanup("b")
        assertEquals(1, attempts)
        request.retryLocalCleanup("a")
        assertFalse(request.state.value.cleanupFailed)
        assertEquals(DeletionStep.Pending, request.state.value.step)
        assertEquals(1, service.writes)
    }
}
