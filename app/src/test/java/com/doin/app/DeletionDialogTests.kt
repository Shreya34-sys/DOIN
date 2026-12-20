package com.doin.app

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import com.doin.app.auth.*
import com.doin.app.ui.theme.DOINTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w320dp-h520dp-mdpi")
class DeletionDialogTests {
    @get:Rule val compose = createComposeRule()
    private val account = Account("Test", "test@example.invalid", "test")
    private val state = DeletionState("test", DeletionStep.Confirm, listOf(Provider.Password,Provider.Google))

    @Test fun largeTextRequiresConsentAndPasswordAndAllowsCancel() {
        var cancelled = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) {
                DOINTheme(darkTheme = false) {
                    DeletionDialog(account,state,{cancelled = true}) { _,_,_ -> error("Unexpected submission") }
                }
            }
        }
        compose.onNodeWithText(account.email!!).performScrollTo().assertIsDisplayed()
        val button = compose.onNodeWithText("Request permanent deletion")
        button.performScrollTo().assertIsNotEnabled()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        button.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("synthetic")
        button.performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(cancelled) }
    }

    @Test fun googleRequiresSeparateConfirmation() {
        var invoked = false
        compose.setContent {
            DOINTheme {
                DeletionDialog(account,state,{}) { provider, proof, confirmed ->
                    invoked = provider == Provider.Google && proof.isEmpty() && confirmed
                }
            }
        }
        compose.onNodeWithText("Google").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        val button = compose.onNodeWithText("Verify with Google and request deletion")
        button.performScrollTo().assertIsNotEnabled()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        button.performScrollTo().performClick()
        compose.runOnIdle { assertTrue(invoked) }
    }

    @Test fun pendingIsDistinctFromVerifiedCompletion() {
        val step = mutableStateOf(DeletionStep.Pending)
        compose.setContent { DOINTheme { DeletionStatus(step.value, {}, {}) } }
        compose.onNodeWithText("Deletion pending").assertIsDisplayed()
        compose.onNodeWithText("Account deleted").assertDoesNotExist()
        compose.runOnIdle { step.value = DeletionStep.Completed }
        compose.onNodeWithText("Account deleted").assertIsDisplayed()
    }
}
