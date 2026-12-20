package com.doin.app

import com.doin.app.auth.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class DeletionFlowTests {
    private class Fake : DeletionService {
        override var currentUid: String? = "a"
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
            return "pending"
        }
    }
    private val service = Fake()
    private val cleanup = mutableListOf<Pair<String,String>>()
    private val flow = DeletionFlow(service) { uid, status -> cleanup.add(uid to status) }.apply { bind("a") }
    private val step get() = flow.state.value.step
    private suspend fun send() = flow.confirm(Provider.Password, "synthetic", true) { error("wrong provider") }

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
        flow.confirm(Provider.Google, "", true) { null }
        assertEquals(DeletionStep.Idle, step)
        flow.open("a")
        flow.confirm(Provider.Google, "", true) { "different" }
        assertEquals(DeletionStep.Failed, step)
        assertEquals(0, service.writes)
        flow.cancel()
        flow.open("a")
        flow.confirm(Provider.Google, "", true) { "synthetic" }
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
        flow.confirm(Provider.Google, "", true) { error("unlinked") }
        flow.confirm(Provider.Password, "synthetic", false) { null }
        assertTrue(service.verified.isEmpty())
        assertEquals(0, service.writes)
    }

    @Test fun incorrectPasswordAndOfflineNeverRetry() = runBlocking {
        flow.open("a")
        flow.confirm(Provider.Password, "wrong", true) { null }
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

    @Test fun anotherPhoneCanLockWithoutLocalSubmission() {
        flow.acknowledged("a","processing")
        assertEquals(DeletionStep.Pending, step)
        assertEquals(0, service.writes)
        assertEquals(listOf("a" to "pending"), cleanup)
    }
}
