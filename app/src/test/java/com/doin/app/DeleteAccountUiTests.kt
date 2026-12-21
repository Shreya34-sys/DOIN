package com.doin.app

import android.app.Application
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.UserProfile
import com.doin.app.ui.screens.ProfileScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w320dp-h640dp-mdpi")
class DeleteAccountUiTests {
    @get:Rule val compose = createComposeRule()

    private fun profile(signedIn: Boolean, darkTheme: Boolean, onDelete: () -> Unit = {}) {
        compose.setContent {
            DOINTheme(darkTheme = darkTheme) {
                ProfileScreen(
                    state = DoinUiState(data = DoinPersistentState(profile = UserProfile(
                        displayName = "Synthetic User",
                        subtitle = "synthetic@example.test",
                        isSignedIn = signedIn
                    ))),
                    use24Hour = true,
                    notificationRefresh = 0,
                    onAccountAction = {},
                    onDeleteAccount = onDelete,
                    onEditIdentity = {},
                    onEditGoalsSchedule = {},
                    onTogglePersonalGoal = {},
                    onOpenManageCategories = {},
                    onOpenRoutineTemplates = {},
                    onToggleNotifications = {},
                    onToggleDarkMode = {}
                )
            }
        }
    }

    @Test fun guestDoesNotSeeDeleteAccountAction() {
        profile(signedIn = false, darkTheme = false)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Sign in"))
        compose.onNodeWithText("Delete Account").assertDoesNotExist()
        compose.onNodeWithText("Sign in").assertExists()
    }

    @Test fun signedInUserCanReachDeleteActionOnCompactDarkProfile() {
        var clicked = false
        profile(signedIn = true, darkTheme = true) { clicked = true }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Delete Account"))
        compose.onNodeWithText("Sign out").performScrollTo()
        compose.onNodeWithText("Delete Account").performScrollTo().assertExists().performClick()
        compose.runOnIdle { assertEquals(true, clicked) }
    }

    @Test fun signedInUserCanReachDeleteActionOnCompactLightProfile() {
        var clicked = false
        profile(signedIn = true, darkTheme = false) { clicked = true }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Delete Account"))
        compose.onNodeWithText("Sign out").performScrollTo()
        compose.onNodeWithText("Delete Account").performScrollTo().assertExists().performClick()
        compose.runOnIdle { assertEquals(true, clicked) }
    }
}
