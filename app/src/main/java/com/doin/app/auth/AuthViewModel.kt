package com.doin.app.auth

import com.doin.app.data.DeviceRecords
import com.doin.app.data.LocalDeletion
import com.google.firebase.firestore.ListenerRegistration
import com.doin.app.reminders.TaskReminders
import kotlinx.coroutines.Job
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import com.doin.app.data.AccountStore
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.viewmodel.DoinViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.app.Activity
import android.app.Application
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.doin.app.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AuthViewModel(app: Application) : AndroidViewModel(app), AuthService {
    private val auth = FirebaseAuth.getInstance()
    private val prefs = app.getSharedPreferences("doin_auth_route", 0)
    private val credentials = CredentialManager.create(app)

    override val current get() = auth.currentUser?.let { Account(it.displayName, it.email, it.uid) }
    override var offline: Boolean
        get() = prefs.getBoolean("offline", false)
        set(value) { prefs.edit().putBoolean("offline", value).apply() }

    val controller = AuthController(this)
    private val listener = FirebaseAuth.AuthStateListener { controller.sessionChanged() }

    internal data class Workspace(val uid: String?, val model: DoinViewModel, val reminders: TaskReminders)
    private var reminderUpdates: Job? = null
    private val models = ViewModelStore()
    internal val workspace = MutableStateFlow<Workspace?>(null)
    private val local = LocalDeletion(app)
    private val service = FirebaseDeletion(auth)
    private var watch: ListenerRegistration? = null
    internal val deletion = DeletionFlow(service, ::erase)

    private fun erase(uid: String, status: String): Boolean {
        if (workspace.value?.uid == uid) {
            reminderUpdates?.cancel()
            models.clear() // closes the UID journal, sync listeners and timer ticker
            workspace.value = null
        }
        return local.erase(uid, status)
    }

    internal fun confirmDeletion(typed: String) {
        viewModelScope.launch { deletion.confirm(typed) }
    }

    internal fun verifyDeletion(activity: Activity, provider: Provider, password: String) {
        viewModelScope.launch {
            deletion.verify(provider, password) {
                try {
                    googleToken(activity)
                } catch (_: GetCredentialCancellationException) {
                    null
                }
            }
        }
    }

    internal fun monitor(uid: String) {
        if (service.currentUid != uid || controller.state.value.account?.uid != uid) return
        watch?.remove()
        watch = service.watch(uid, { deletion.acknowledged(uid, it) }, { watch = null }) {
            // A returning phone may have missed completion while offline. A
            // definitive missing identity invalidates its workspace, never
            // turn a generic sign-out or a network error into deletion.
            if (local.status(uid) != "completed") erase(uid, "unavailable")
            if (auth.currentUser?.uid == uid) auth.signOut()
        }
    }

    internal fun resumeMonitoring() {
        if (watch == null) controller.state.value.account?.uid?.let(::monitor)
    }

    init {
        DeviceRecords.removeLegacyMarkers(app)
        auth.addAuthStateListener(listener)
        viewModelScope.launch {
            deletion.state.collect { controller.finishDeletion(it) }
        }
        viewModelScope.launch {
            controller.state.map { it.showForm to it.account?.uid }.distinctUntilChanged().collect { (form, uid) ->
                watch?.remove()
                watch = null
                deletion.bind(uid)
                reminderUpdates?.cancel()
                if (form || workspace.value != null) TaskReminders.deactivate(app)
                workspace.value?.model?.pauseForAccountChange()
                models.clear()
                workspace.value = null
                if (!form) {
                    if (uid != null) {
                        if (service.currentUid != uid) return@collect
                        val lock = local.status(uid)
                        if (lock == "unavailable") {
                            auth.signOut()
                            return@collect
                        }
                        monitor(uid)
                        if (lock != null) {
                            deletion.acknowledged(uid, lock)
                            return@collect
                        }
                    }
                    val store = if (uid == null) SharedPreferencesDoinStore(app) else AccountStore(app, uid)
                    val provider = ViewModelProvider(models, DoinViewModel.Factory(store, alarm = com.doin.app.focus.FocusAlarm(app, uid)))
                    val model = provider[DoinViewModel::class.java]
                    val reminders = TaskReminders(app, uid)
                    reminders.activate(model.uiState.value.data)
                    workspace.value = Workspace(uid, model, reminders)
                    reminderUpdates = viewModelScope.launch {
                        var previous = model.uiState.value.data
                        model.uiState.collect { state ->
                            val data = state.data
                            if (data.tasks != previous.tasks ||
                                data.preferences.notificationsEnabled != previous.preferences.notificationsEnabled) {
                                reminders.reconcile(data)
                            }
                            previous = data
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        watch?.remove()
        models.clear()
        auth.removeAuthStateListener(listener)
    }

    override fun email(form: Form, address: String, password: String, done: (Failure?) -> Unit) {
        val task = when (form) {
            Form.Login -> auth.signInWithEmailAndPassword(address, password)
            Form.Register -> auth.createUserWithEmailAndPassword(address, password)
            Form.Reset -> auth.sendPasswordResetEmail(address)
        }
        task.addOnCompleteListener { done(it.exception?.failure()) }
    }

    private suspend fun googleToken(activity: Activity): String? {
        val option = GetSignInWithGoogleOption.Builder(
            activity.getString(R.string.default_web_client_id)
        ).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = credentials.getCredential(activity, request).credential
        return if (result is CustomCredential &&
            result.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) GoogleIdTokenCredential.createFrom(result.data).idToken else null
    }

    suspend fun pickGoogle(activity: Activity) {
        if (!controller.startGoogle()) return
        try {
            controller.googleResult(googleToken(activity))
        } catch (_: GetCredentialCancellationException) {
            controller.googleResult(null, Failure.Cancelled)
        } catch (e: CancellationException) {
            controller.googleResult(null, Failure.Cancelled)
            throw e
        } catch (_: GetCredentialException) {
            controller.googleResult(null, Failure.Other)
        } catch (_: GoogleIdTokenParsingException) {
            controller.googleResult(null, Failure.Other)
        } catch (_: IllegalArgumentException) {
            controller.googleResult(null, Failure.Other)
        }
    }

    override fun google(idToken: String, done: (Failure?) -> Unit) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .addOnCompleteListener { done(it.exception?.failure()) }
    }

    override fun logout(done: () -> Unit) {
        auth.signOut()
        viewModelScope.launch {
            try {
                credentials.clearCredentialState(ClearCredentialStateRequest())
            } catch (_: ClearCredentialException) {
                // Firebase is already signed out even if the provider is unavailable.
            } finally {
                done()
            }
        }
    }
}

private fun Exception.failure() = when (this) {
    is FirebaseNetworkException -> Failure.Network
    is FirebaseTooManyRequestsException -> Failure.Limited
    is FirebaseAuthWeakPasswordException -> Failure.Weak
    is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException,
    is FirebaseAuthUserCollisionException -> Failure.Invalid
    else -> Failure.Other
}
