package com.doin.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.platform.LocalView
import java.io.File
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.doin.app.auth.*
import com.doin.app.ui.theme.DOINTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AuthLayoutTests {
    @get:Rule val compose = createComposeRule()

    @Test @Config(qualifiers = "w360dp-h740dp-mdpi")
    fun compact() = checkForm(360, 1f)

    @Test @Config(qualifiers = "w390dp-h884dp-mdpi")
    fun referenceSize() = checkForm(390, 1f)

    @Test @Config(qualifiers = "w360dp-h480dp-mdpi")
    fun largeTextShortWindow() = checkForm(360, 1.5f)

    @Test @Config(qualifiers = "w360dp-h480dp-mdpi")
    fun consentCanBeDeferredWithLargeText() {
        var dismissed = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                DOINTheme(darkTheme = true, dynamicColor = false) {
                    com.doin.app.ui.screens.SyncConsent(
                        "synthetic@example.com", "2 tasks", com.doin.app.data.SyncStatus(),
                        { dismissed = true }, { _, _ -> error("Unexpected opt-in") }
                    )
                }
            }
        }
        for (text in listOf("synthetic@example.com", "2 tasks", "Sync and copy", "Sync account only", "Later")) {
            compose.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("Later").performClick()
        compose.runOnIdle { check(dismissed) }
    }

    private fun checkForm(width: Int, scale: Float) {
        val controller = AuthController(object : AuthService {
            override val current: Account? = null
            override var offline = false
            override fun email(form: Form, address: String, password: String, done: (Failure?) -> Unit) =
                error("Unexpected request")
            override fun google(idToken: String, done: (Failure?) -> Unit) = error("Unexpected request")
            override fun logout(done: () -> Unit) = error("Unexpected request")
        })
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            val state by controller.state.collectAsState()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                DOINTheme(darkTheme = true, dynamicColor = false) {
                    AuthScreen(state, controller) { error("Unexpected picker") }
                }
            }
        }
        compose.onRoot().assertWidthIsEqualTo(width.dp)
        val capture = compose.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }
        File("build/reports/auth-$width-$scale.png").apply {
            parentFile?.mkdirs()
            outputStream().use { capture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.onNodeWithText("Let's get things done.").assertIsDisplayed()
        for (text in listOf("Continue with Google", "Log In", "Continue offline")) {
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).assertWidthIsEqualTo((width - 40).dp)
        }
        compose.onNodeWithContentDescription("Email").performScrollTo().performTextInput("you@example.com")
        compose.onNodeWithText("Forgot password?").performScrollTo().performClick()
        compose.onNodeWithText("you@example.com").assertExists()
        compose.onNodeWithText("Back to Log In").performScrollTo().performClick()
        compose.onNodeWithText("Create account", substring = true).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Confirm password").performScrollTo().assertIsDisplayed()
    }
}
