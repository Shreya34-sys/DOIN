package com.doin.app.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.R
import com.doin.app.ui.icons.DoinLogoMark

private val Lime = Color(0xFFC7F431)
private val Muted = Color(0xFFA8A8A8)
private val Field = Color(0xFF1C1C1C)
private val Line = Color(0xFF2B2B2B)

@Composable
fun AuthScreen(state: AuthState, controller: AuthController, google: () -> Unit) {
    val login = state.form == Form.Login
    val register = state.form == Form.Register
    val reset = state.form == Form.Reset
    var email by remember { mutableStateOf("") }
    var password by remember(state.form) { mutableStateOf("") }
    var confirmation by remember(state.form) { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val passwordFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val submit = {
        focus.clearFocus()
        controller.submit(email, password, confirmation)
    }
    fun back() {
        focus.clearFocus()
        if (login) controller.offline() else controller.open(Form.Login)
    }
    BackHandler(enabled = !login || state.fromProfile || state.busy) {
        if (!state.busy) back()
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0xFF0A0A0A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val height = maxHeight
        val compact = maxWidth < 380.dp
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = height).padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DoinLogoMark(Lime, size = 32.dp)
                Text("DOIN", Modifier.padding(start = 8.dp), color = Color.White, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                Text("Less planning. More doing.", Modifier.weight(1f).padding(start = 12.dp),
                    color = Muted, fontSize = 12.sp, textAlign = TextAlign.End)
            }
            Spacer(Modifier.height(24.dp))
            Text(
                when (state.form) {
                    Form.Login -> "Let's get things done."
                    Form.Register -> "Create account"
                    Form.Reset -> "Reset password"
                },
                Modifier.fillMaxWidth().semantics { heading() }, color = Color.White,
                fontSize = if (compact) 29.sp else 32.sp, fontWeight = FontWeight.ExtraBold,
                lineHeight = 38.sp, letterSpacing = (-0.7).sp
            )
            Text(
                if (reset) "Enter your email to request a password reset link."
                else "Plan your day, track your focus, and see your progress.",
                Modifier.fillMaxWidth().padding(top = 6.dp), color = Muted, fontSize = 14.sp, lineHeight = 20.sp
            )
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(24.dp))
            if (login) {
                Pill("Continue with Google", !state.busy, {
                    focus.clearFocus()
                    google()
                }, icon = {
                    Image(painterResource(R.drawable.google_sign_in), null, Modifier.size(36.dp))
                })
                Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f), color = Line)
                    Text("or continue with email", Modifier.padding(horizontal = 12.dp), color = Muted, fontSize = 12.sp)
                    HorizontalDivider(Modifier.weight(1f), color = Line)
                }
            }
            if (!state.resetSent) {
                Text("Email", Modifier.fillMaxWidth().padding(bottom = 4.dp), color = Muted, fontSize = 12.sp)
                Entry("Email", "you@example.com", email, { email = it }, !state.busy,
                    next = passwordFocus, last = reset, submit = submit)
                if (!reset) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Password", Modifier.weight(1f), color = Muted, fontSize = 12.sp)
                        if (login) Link("Forgot password?", !state.busy) {
                            focus.clearFocus()
                            controller.open(Form.Reset)
                        } else Spacer(Modifier.height(36.dp))
                    }
                    key(state.form) {
                        Entry("Password", "Enter your password", password, { password = it },
                            !state.busy, requester = passwordFocus, next = confirmFocus, secret = true, last = login, submit = submit)
                        if (register) {
                            Text("Confirm password", Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                                color = Muted, fontSize = 12.sp)
                            Entry("Confirm password", "Repeat your password", confirmation,
                                { confirmation = it }, !state.busy, requester = confirmFocus, secret = true, last = true, submit = submit)
                        }
                    }
                }
            }
            state.message?.let {
                Text(it, Modifier.fillMaxWidth().padding(top = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (state.resetSent) Lime else Color(0xFFFFADAD), fontSize = 14.sp)
            }
            if (!state.resetSent) {
                Spacer(Modifier.height(16.dp))
                Pill(when (state.form) {
                    Form.Login -> "Log In"
                    Form.Register -> "Create account"
                    Form.Reset -> "Send reset email"
                }, !state.busy, submit, background = Lime, foreground = Color.Black)
            }
            if (state.busy) CircularProgressIndicator(
                Modifier.padding(top = 12.dp).size(24.dp).semantics { contentDescription = "Please wait" },
                color = Lime, strokeWidth = 2.dp
            )
            if (login) {
                Spacer(Modifier.height(16.dp))
                Pill("Continue offline", !state.busy, controller::offline, Color(0xFF141414), Muted) {
                    Icon(Icons.Outlined.CloudOff, null, Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(16.dp))
            if (login) {
                Link("New to DOIN? ", !state.busy, "Create account") {
                    focus.clearFocus()
                    controller.open(Form.Register)
                }
            } else Link("Back to Log In", !state.busy) { back() }
            if (!reset) Text("Signing in doesn’t sync local tasks.", color = Muted,
                fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Link(text: String, enabled: Boolean, action: String? = null, click: () -> Unit) {
    TextButton(onClick = click, enabled = enabled, contentPadding = PaddingValues(0.dp)) {
        Text(androidx.compose.ui.text.buildAnnotatedString {
            append(text)
            if (action != null) {
                addStyle(androidx.compose.ui.text.SpanStyle(color = Muted), 0, length)
                append(action)
            }
        }, color = Lime, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Pill(
    label: String, enabled: Boolean, click: () -> Unit,
    background: Color = Field, foreground: Color = Color.White,
    icon: (@Composable () -> Unit)? = null
) {
    Button(
        onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = CircleShape, border = if (background == Lime) null else BorderStroke(1.dp, Line),
        colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = foreground),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = if (foreground == Muted) 13.sp else 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Entry(
    label: String, hint: String, value: String, change: (String) -> Unit, enabled: Boolean,
    requester: FocusRequester? = null, next: FocusRequester? = null,
    secret: Boolean = false, last: Boolean, submit: () -> Unit
) {
    var reveal by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value, change, enabled = enabled, singleLine = true,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (requester == null) Modifier else Modifier.focusRequester(requester))
            .onFocusChanged { focused = it.isFocused }
            .background(Field, CircleShape)
            .border(1.dp, if (focused) Lime else Line, CircleShape)
            .semantics { contentDescription = label },
        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
        cursorBrush = SolidColor(Lime),
        visualTransformation = if (secret && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (secret) KeyboardType.Password else KeyboardType.Email,
            imeAction = if (last) ImeAction.Done else ImeAction.Next
        ),
        keyboardActions = KeyboardActions(
            onNext = { next?.requestFocus() },
            onDone = { submit() }
        ),
        decorationBox = { inner ->
            Row(Modifier.padding(start = 17.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    if (value.isEmpty()) Text(hint, color = Muted, fontSize = 14.sp)
                    inner()
                }
                if (secret) IconButton(onClick = { reveal = !reveal }, enabled = enabled) {
                    Icon(if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        if (reveal) "Hide password" else "Show password", Modifier.size(20.dp), tint = Muted)
                }
            }
        }
    )
}
