package com.doin.app

import com.doin.app.auth.*
import org.junit.Assert.*
import org.junit.Test

class AuthTests {
    private class Fake : AuthService {
        override var current: Account? = null
        override var offline = false
        var calls = 0
        var addressUsed = ""
        var sentPasswordUnchanged = false
        var complete: (Failure?) -> Unit = {}
        override fun email(form: Form, address: String, password: String, done: (Failure?) -> Unit) {
            calls++
            addressUsed = address
            sentPasswordUnchanged = password == "  abc "
            complete = done
        }
        override fun google(idToken: String, done: (Failure?) -> Unit) {
            calls++
            complete = done
        }
        override fun logout(done: () -> Unit) {
            calls++
            current = null
            done()
        }
    }

    private val fake = Fake()
    private val controller = AuthController(fake)
    private val state get() = controller.state.value
    private val email = "you@example.com"
    private val account = Account(null, email)

    @Test fun verifiedCleanupReturnsOnlyTheMatchingUserToLoginOnce() {
        fake.current = account.copy(uid = "a")
        controller.sessionChanged()
        val done = DeletionState("a", DeletionStep.Completed)
        controller.finishDeletion(done.copy(step = DeletionStep.Pending))
        controller.finishDeletion(done.copy(cleanupFailed = true))
        controller.finishDeletion(done.copy(uid = "b"))
        fake.current = account.copy(uid = "b")
        controller.finishDeletion(done)
        assertEquals(0, fake.calls)
        assertFalse(state.showForm)
        fake.current = account.copy(uid = "a")
        repeat(2) { controller.finishDeletion(done) }
        assertEquals(1, fake.calls)
        assertTrue(state.showForm)
        assertNull(state.account)
    }

    @Test fun offlineRestoresAndProfileCanCancel() {
        assertTrue(state.showForm)
        controller.offline()
        val restored = AuthController(fake)
        assertFalse(restored.state.value.showForm)
        restored.profileAction()
        assertTrue(restored.state.value.showForm)
        restored.offline()
        assertFalse(restored.state.value.showForm)
        assertEquals(0, fake.calls)
    }

    @Test fun restoredSessionWinsAndLogoutClearsIdentityAndRoute() {
        fake.current = account
        fake.offline = true
        val restored = AuthController(fake)
        assertFalse(restored.state.value.showForm)
        assertEquals(account, restored.state.value.account)
        restored.profileAction()
        assertEquals(AuthState(null, false), restored.state.value)
        assertTrue(AuthController(fake).state.value.showForm)
        assertEquals(1, fake.calls)
    }

    @Test fun cancelledPickerIsQuietAndAllowsRetry() {
        assertTrue(controller.startGoogle())
        assertFalse(controller.startGoogle())
        controller.googleResult(null, Failure.Cancelled)
        assertEquals(AuthState(null, false), state)
        assertTrue(controller.startGoogle())
        controller.googleResult("")
        assertNotNull(state.message)
        assertEquals(0, fake.calls)
    }

    @Test fun registrationChecksEmailMinimumAndMatchingPasswords() {
        controller.open(Form.Register)
        controller.submit("bad", "123456", "123456")
        controller.submit(email, "short", "short")
        controller.submit(email, "123456", "654321")
        assertEquals(0, fake.calls)
        controller.submit(email, "123456", "123456")
        fake.complete(Failure.Weak)
        assertFalse(state.busy)
        assertNotNull(state.message)
    }

    @Test fun loginTrimsOnlyEmailAndBlocksDuplicates() {
        controller.submit(" $email ", "  abc ", "")
        controller.submit(email, "ignored", "")
        assertEquals(email, fake.addressUsed)
        assertTrue(fake.sentPasswordUnchanged)
        assertEquals(1, fake.calls)
        fake.complete(Failure.Invalid)
        assertFalse(state.message!!.contains(email))
        controller.submit(email, "retry", "")
        fake.current = account
        controller.sessionChanged()
        fake.complete(null)
        assertEquals(AuthState(account, false), state)
    }

    @Test fun resetRequiresExplicitTapHandlesRetryAndHidesExistence() {
        controller.open(Form.Reset)
        assertEquals(0, fake.calls)
        for (failure in listOf(Failure.Network, Failure.Limited)) {
            controller.submit(email, "", "")
            fake.complete(failure)
            assertFalse(state.busy)
            assertFalse(state.resetSent)
            assertNotNull(state.message)
        }
        controller.submit(email, "", "")
        fake.complete(null)
        val success = state
        assertTrue(success.resetSent)
        controller.open(Form.Reset)
        controller.submit(email, "", "")
        fake.complete(Failure.Invalid)
        assertEquals(success, state)
        controller.open(Form.Login)
        assertNull(state.message)
    }
}
