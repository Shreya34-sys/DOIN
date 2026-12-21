package com.doin.app

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-mdpi")
class ProfilePrivacyPolicyTests {
    @get:Rule val compose = createComposeRule()
    private val policyUrl = "https://shreya34-sys.github.io/DOIN/privacy-policy.html"
    private val requests = mutableListOf<String>()
    private var failure: RuntimeException? = null

    private fun showProfile(signedIn: Boolean) {
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                requests.add(uri)
                failure?.let { throw it }
            }
        }
        val state = DoinUiState(data = DoinPersistentState(profile = UserProfile(isSignedIn = signedIn)))
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                DOINTheme(darkTheme = !signedIn) {
                    ProfileScreen(
                        state = state, use24Hour = true, notificationRefresh = 0,
                        onAccountAction = { error("Unexpected account action") },
                        onDeleteAccount = { error("Unexpected deletion") },
                        onEditIdentity = {}, onEditGoalsSchedule = {}, onTogglePersonalGoal = {},
                        onOpenManageCategories = {}, onOpenRoutineTemplates = {},
                        onToggleNotifications = {}, onToggleDarkMode = {}
                    )
                }
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Privacy Policy"))
        compose.runOnIdle { assertEquals(emptyList<String>(), requests) }
    }

    private fun openPolicy() {
        compose.onNodeWithText("Privacy Policy").performScrollTo()
            .assertIsDisplayed().assertHasClickAction().performClick()
    }

    @Test fun offlineProfileOpensPublicPolicyOnlyOnTap() {
        showProfile(signedIn = false)
        openPolicy()
        compose.runOnIdle { assertEquals(listOf(policyUrl), requests) }
    }

    @Test fun signedInProfileOpensTheSameUrlWithoutAccountData() {
        showProfile(signedIn = true)
        openPolicy()
        compose.runOnIdle { assertEquals(listOf(policyUrl), requests) }
    }

    @Test fun missingBrowserShowsLinkAndSuccessfulRetryClearsIt() {
        failure = IllegalArgumentException("No browser")
        showProfile(signedIn = false)
        openPolicy()
        compose.onNodeWithText(policyUrl).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { failure = null }
        openPolicy()
        compose.onNodeWithText(policyUrl).assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(policyUrl, policyUrl), requests) }
    }

    @Test fun restrictedBrowserShowsLinkWithoutLaunchingAgain() {
        failure = SecurityException("Browser restricted")
        showProfile(signedIn = true)
        openPolicy()
        compose.onNodeWithText(policyUrl).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(policyUrl), requests) }
    }
}
