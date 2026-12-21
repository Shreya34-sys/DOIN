package com.doin.app.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import kotlinx.coroutines.delay

@Composable
internal fun DeletionDialog(
    account: Account, state: DeletionState, cancel: () -> Unit,
    confirm: (String) -> Unit, verify: (Provider, String) -> Unit,
    retryCleanup: () -> Unit = {}, reconnect: () -> Unit = {}, close: () -> Unit = {}
) {
    val colors = DoinTheme.colors
    val sending = state.step == DeletionStep.Submitting || state.locked
    if (state.locked) Surface(Modifier.fillMaxSize(), color = colors.canvas) {}
    Dialog(
        onDismissRequest = { if (!sending) cancel() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn,
            dismissOnBackPress = !sending, dismissOnClickOutside = false, usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.safeDrawingPadding().imePadding().padding(16.dp).widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp), color = colors.surfaceStandard, contentColor = colors.textPrimary
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    state.cleanupFailed -> {
                        Text("Free up space on this phone to finish local cleanup. Your account is locked.")
                        OutlinedButton(onClick = retryCleanup) { Text("Retry device cleanup") }
                    }
                    sending -> DeletionProgress(state.locked, reconnect, close)
                    state.step == DeletionStep.Failed -> Text(state.message.orEmpty())
                    state.step == DeletionStep.Verifying -> {
                        CircularProgressIndicator(color = colors.coral)
                        Text("Verifying your account…")
                    }
                    state.step == DeletionStep.Confirm -> {
                        var typed by remember(account.uid) { mutableStateOf("") }
                        Text("Delete this account?", style = MaterialTheme.typography.titleLarge)
                        Text(account.email ?: account.name ?: account.uid, style = MaterialTheme.typography.titleMedium)
                        Text("This permanently deletes your DOIN account and its data, including unsynced changes. You can’t undo it.")
                        Text("Other DOIN accounts, Continue offline, your Google account, calendar events and phone usage records stay intact.",
                            style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = typed, onValueChange = { typed = it },
                            label = { Text("Type DELETE") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = typed == "DELETE", modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.coral, contentColor = colors.canvas),
                            onClick = { confirm(typed) }
                        ) { Text("Delete Account") }
                    }
                    state.step == DeletionStep.Credentials -> {
                        Text("Verify your account", style = MaterialTheme.typography.titleLarge)
                        Text(account.email ?: account.name ?: account.uid)
                        Credentials(state.providers, verify)
                    }
                }
                if (!sending) TextButton(onClick = cancel, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.step == DeletionStep.Failed) "Close" else "Cancel", color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun Credentials(providers: List<Provider>, verify: (Provider, String) -> Unit) {
    val colors = DoinTheme.colors
    var provider by remember { mutableStateOf(providers.first()) }
    var password by remember { mutableStateOf("") }
    if (providers.size > 1) providers.forEach { option ->
        Row(Modifier.fillMaxWidth().selectable(provider == option, role = Role.RadioButton,
            onClick = { provider = option; password = "" }), verticalAlignment = Alignment.CenterVertically) {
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
    Button(
        enabled = provider == Provider.Google || password.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = colors.coral, contentColor = colors.canvas),
        onClick = { verify(provider, password); password = "" }
    ) { Text(if (provider == Provider.Google) "Verify with Google and delete" else "Verify and delete") }
}

@Composable
private fun DeletionProgress(accepted: Boolean, reconnect: () -> Unit, close: () -> Unit) {
    var delayed by remember(accepted) { mutableStateOf(false) }
    LaunchedEffect(accepted) {
        delay(12_000)
        delayed = true
        while (accepted) {
            reconnect() // Only restores a lost listener. Never resubmit.
            delay(30_000)
        }
    }
    if (delayed) {
        Text(if (accepted) "Deletion is taking longer. Your account is locked. Reopen DOIN when online to finish."
            else "We’re still waiting for confirmation. Reopen DOIN when online before trying again.")
        TextButton(onClick = close) { Text("Close app") }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp, color = DoinTheme.colors.coral)
            Text("Deleting account…")
        }
    }
}
