package com.doin.app.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Form { Login, Register, Reset }
enum class Failure { Network, Limited, Weak, Invalid, Cancelled, Other }
data class Account(val name: String?, val email: String?, val uid: String = "")

data class AuthState(
    val account: Account?,
    val offline: Boolean,
    val fromProfile: Boolean = false,
    val form: Form = Form.Login,
    val busy: Boolean = false,
    val message: String? = null,
    val resetSent: Boolean = false
) {
    val showForm get() = account == null && (!offline || fromProfile)
}

interface AuthService {
    val current: Account?
    var offline: Boolean
    fun email(form: Form, address: String, password: String, done: (Failure?) -> Unit)
    fun google(idToken: String, done: (Failure?) -> Unit)
    fun logout(done: () -> Unit)
}

// Serialized on the main thread. Credentials are never retained in observable state.
class AuthController(private val service: AuthService) {
    private val mutable = MutableStateFlow(AuthState(service.current, service.offline))
    val state = mutable.asStateFlow()
    private var ui: AuthState
        get() = mutable.value
        set(value) { mutable.value = value }

    fun sessionChanged() {
        val current = service.current
        if (current != null) {
            service.offline = false
            ui = AuthState(current, false)
        } else if (ui.account != null) {
            ui = AuthState(null, false, busy = ui.busy)
        }
    }

    fun profileAction() {
        if (ui.busy) return
        if (ui.account == null) {
            ui = ui.copy(fromProfile = true)
        } else {
            signOut()
        }
    }

    internal fun workspaceUnavailable(uid: String) {
        if (ui.account?.uid != uid || service.current?.uid != uid) return
        signOut("This workspace is unavailable. Contact DOIN support or use another account.")
    }

    private fun signOut(reason: String? = null) {
        service.offline = false
        ui = AuthState(null, false, busy = true)
        service.logout {
            val account = service.current
            ui = AuthState(account, false, message = reason.takeIf { account == null })
        }
    }

    fun offline() {
        if (ui.busy || ui.account != null) return
        service.offline = true
        ui = AuthState(null, true)
    }

    fun open(form: Form) {
        if (!ui.busy) ui = ui.copy(form = form, message = null, resetSent = false)
    }

    fun submit(email: String, password: String, confirm: String) {
        if (ui.busy || ui.resetSent || !ui.showForm) return
        val address = email.trim()
        val problem = when {
            !Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""").matches(address) -> "Enter a valid email address."
            ui.form == Form.Reset -> null
            password.isEmpty() -> "Enter your password."
            ui.form == Form.Register && password.length !in 6..4096 -> "Use 6 to 4096 characters."
            ui.form == Form.Register && password != confirm -> "Passwords don’t match."
            else -> null
        }
        ui = ui.copy(message = problem, busy = problem == null)
        if (problem == null) service.email(ui.form, address, password, ::finish)
    }

    fun startGoogle(): Boolean {
        if (ui.busy || !ui.showForm || ui.form != Form.Login) return false
        ui = ui.copy(busy = true, message = null)
        return true
    }

    fun googleResult(token: String?, failure: Failure? = null) {
        if (!ui.busy || !ui.showForm) return
        if (token.isNullOrBlank()) finish(failure ?: Failure.Other)
        else service.google(token, ::finish)
    }

    private fun finish(error: Failure?) {
        if (service.current != null) return sessionChanged()
        if (ui.form == Form.Reset && (error == null || error == Failure.Invalid)) {
            ui = ui.copy(busy = false, resetSent = true,
                message = "If an account exists, check your inbox for a reset link.")
            return
        }
        val message = when (error) {
            Failure.Cancelled -> null
            Failure.Network -> "Check your internet connection and try again."
            Failure.Limited -> "Too many attempts. Please wait and try again."
            Failure.Weak -> "Choose a longer password with uppercase and lowercase letters, numbers and symbols."
            Failure.Invalid -> if (ui.form == Form.Register)
                "Couldn’t create this account. Check your details or try logging in."
                else "Couldn’t sign in. Check your credentials or try a different sign-in method."
            else -> "Couldn’t complete this request. Please try again."
        }
        ui = ui.copy(busy = false, message = message)
    }
}
