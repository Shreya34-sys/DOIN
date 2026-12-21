package com.doin.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doin.app.auth.*
import com.doin.app.model.UserProfile
import com.doin.app.model.DoinPersistentState
import com.doin.app.ui.screens.ProfileScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// An empty ComponentActivity hosts only these composables. No auth client, request
// transport, account store or real profile is connected to this test.
@RunWith(AndroidJUnit4::class)
class DeleteAccountCancelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun syntheticProfileStopsAtCancel() {
        val account = Account("Test", "synthetic@example.invalid", "synthetic")
        val profile = UserProfile(displayName = "Test", subtitle = account.email!!, isSignedIn = true)
        val state = DoinUiState(data = DoinPersistentState(profile = profile))
        compose.setContent {
            DOINTheme {
                var open by remember { mutableStateOf(false) }
                ProfileScreen(state, true, 0, onAccountAction = { error("unexpected sign out") },
                    onDeleteAccount = { open = true }, onEditIdentity = {}, onEditGoalsSchedule = {},
                    onTogglePersonalGoal = {}, onOpenManageCategories = {}, onOpenRoutineTemplates = {},
                    onToggleNotifications = {}, onToggleDarkMode = {})
                if (open) DeletionDialog(account,
                    DeletionState(account.uid, DeletionStep.Confirm, listOf(Provider.Password)),
                    { open = false }, { error("unexpected submission") }, { _,_ -> error("unexpected verification") })
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Delete Account"))
        compose.onNodeWithText("Delete Account").performClick()
        compose.onNode(hasText("Delete Account") and hasAnyAncestor(isDialog())).assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText("Delete Account").assertIsDisplayed()
    }
}
