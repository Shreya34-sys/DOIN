package com.doin.app.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.doin.app.ui.theme.DoinTheme

@Composable
internal fun DeletionDialog(
    account: Account, state: DeletionState, cancel: () -> Unit,
    submit: (Provider, String, Boolean) -> Unit
) {
    val colors = DoinTheme.colors
    val sending = state.step == DeletionStep.Submitting
    var provider by remember(account.uid) { mutableStateOf(state.providers.firstOrNull()) }
    var password by remember(account.uid) { mutableStateOf("") }
    var confirmed by remember(account.uid) { mutableStateOf(false) }
    Dialog(
        onDismissRequest = { if (!sending) cancel() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn,
            dismissOnBackPress = !sending, dismissOnClickOutside = false, usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.safeDrawingPadding().imePadding().padding(16.dp).widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp), color = colors.surfaceStandard, contentColor = colors.textPrimary
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Delete Account", style = MaterialTheme.typography.titleLarge, color = colors.coral)
                Text(account.email ?: account.name ?: account.uid, style = MaterialTheme.typography.titleMedium)
                when (state.step) {
                    DeletionStep.Confirm -> {
                        Text("Once the server accepts your request, you can’t undo it. Sync stops and this account’s local data, including unsynced edits, is erased. Other signed-in devices clear their copies when they receive the request.")
                        Text("DOIN will permanently erase your sign-in, profile, tasks, focus history, templates, settings and integration selections. Deletion is final after cloud data and sign-in removal are verified. A minimal account ID record blocks stale uploads.")
                        Text("Continue offline data, other DOIN accounts, your Google account, original calendar events and phone usage records stay intact.")
                        if (provider == null) Text("No supported sign-in method is available.")
                        if (state.providers.size > 1) state.providers.forEach { option ->
                            Row(Modifier.fillMaxWidth().selectable(provider == option, role = Role.RadioButton,
                                onClick = { provider = option; password = ""; confirmed = false }),
                                verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(provider == option, onClick = null)
                                Text(if (option == Provider.Password) "Password" else "Google", Modifier.padding(12.dp))
                            }
                        }
                        if (provider == Provider.Password) {
                            OutlinedTextField(
                                value = password, onValueChange = { password = it },
                                label = { Text("Current password") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                            )
                        }
                        if (provider == Provider.Google) Text("Verify with the same Google account to submit this request.")
                        Row(Modifier.fillMaxWidth().toggleable(confirmed, role = Role.Checkbox,
                            onValueChange = { confirmed = it }), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(confirmed, onCheckedChange = null)
                            Text("I understand and want to permanently delete this DOIN account.", Modifier.padding(10.dp))
                        }
                        Button(
                            enabled = confirmed && provider != null && (provider != Provider.Password || password.isNotEmpty()),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.coral, contentColor = colors.canvas),
                            onClick = {
                                provider?.let { submit(it, password, confirmed) }
                                password = ""
                                confirmed = false
                            }
                        ) {
                            Text(if (provider == Provider.Google) "Verify with Google and request deletion" else "Request permanent deletion")
                        }
                    }
                    DeletionStep.Verifying -> Text("Verifying your account…")
                    DeletionStep.Submitting -> Text("Waiting for server confirmation…")
                    DeletionStep.Failed -> Text(state.message.orEmpty())
                    else -> Unit
                }
                if (!sending) TextButton(onClick = cancel, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.step == DeletionStep.Failed) "Close" else "Cancel", color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
internal fun DeletionStatus(step: DeletionStep, refresh: () -> Unit, leave: () -> Unit) {
    val colors = DoinTheme.colors
    Surface(Modifier.fillMaxSize(), color = colors.canvas, contentColor = colors.textPrimary) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val done = step == DeletionStep.Completed
            Text(if (done) "Account deleted" else "Deletion pending", style = MaterialTheme.typography.headlineSmall)
            Text(if (done) "DOIN verified removal of this account and its cloud data."
                else "Your request was accepted. This device’s account workspace was removed. Cloud deletion has not been confirmed. Signing out won’t cancel the request.")
            if (!done) OutlinedButton(onClick = refresh) { Text("Check status") }
            Button(onClick = leave) { Text(if (done) "Continue" else "Sign out") }
        }
    }
}
