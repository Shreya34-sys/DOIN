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

    @Test fun largeTextRequiresExactConfirmationAndAllowsCancel() {
        var cancelled = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) {
                DOINTheme(darkTheme = false) {
                    DeletionDialog(account,state,{cancelled = true},
                        { error("Unexpected submission") }, { _,_ -> error("Unexpected verification") })
                }
            }
        }
        compose.onNodeWithText(account.email!!).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Current password").assertDoesNotExist()
        val button = compose.onNodeWithText("Delete Account")
        button.performScrollTo().assertIsNotEnabled()
        val field = compose.onNode(hasSetTextAction())
        for (value in listOf("delete","DELET","DELETE "," DELETE")) {
            field.performScrollTo().performTextReplacement(value)
            button.performScrollTo().assertIsNotEnabled()
        }
        field.performScrollTo().performTextReplacement("DELETE")
        button.performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(cancelled) }
    }

    @Test fun darkConfirmationPromptsOnlyIfVerificationRequired() {
        var invoked = false
        val step = mutableStateOf(DeletionStep.Confirm)
        compose.setContent {
            DOINTheme(darkTheme = true) {
                DeletionDialog(account,state.copy(step = step.value),{}, {
                    assertEquals("DELETE", it)
                    step.value = DeletionStep.Credentials
                }, { provider, proof ->
                    invoked = provider == Provider.Google && proof.isEmpty()
                })
            }
        }
        compose.onNodeWithText("Google").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("DELETE")
        compose.onNodeWithText("Delete Account").performScrollTo().performClick()
        compose.onNodeWithText("Verify and delete").performScrollTo().assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("synthetic")
        compose.onNodeWithText("Verify and delete").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Google").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Verify with Google and delete").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(invoked) }
    }

    @Test fun waitingForReceiptHasNoSuccessOrStatusActionsAndExplainsDelays() {
        compose.setContent {
            DOINTheme {
                DeletionDialog(account,state.copy(step = DeletionStep.Pending),{},{},{_,_ -> })
            }
        }
        compose.onNodeWithText("Deleting account…").assertIsDisplayed()
        for (text in listOf("Deletion pending","Check status","Sign out","Account deleted","Delete Account")) {
            compose.onNodeWithText(text).assertDoesNotExist()
        }
        compose.mainClock.advanceTimeBy(13_000)
        compose.onNodeWithText("Your account is locked", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Account deleted").assertDoesNotExist()
    }
}
