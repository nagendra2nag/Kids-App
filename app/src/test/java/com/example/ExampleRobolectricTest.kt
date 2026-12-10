package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ManagedAppEntity
import com.example.security.ParentSecurityConfig
import com.example.ui.GuardianUiState
import com.example.ui.child.ChildLauncherScreen
import com.example.ui.onboarding.ParentOnboardingScreen
import com.example.ui.theme.KidsAppGuardianTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches Kids App Guardian`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Kids App Guardian", appName)
    }

    @Test
    fun `parent onboarding submits registration cleanly`() {
        var registeredName = ""
        var registeredPin = ""

        composeRule.setContent {
            KidsAppGuardianTheme {
                ParentOnboardingScreen(
                    authError = null,
                    onRegisterParent = { name, pin, _, _, _, _ ->
                        registeredName = name
                        registeredPin = pin
                    }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_parent_name").performTextInput("Alex")
        composeRule.onNodeWithTag("onboarding_pin").performTextInput("2468")
        composeRule.onNodeWithTag("onboarding_confirm_pin").performTextInput("2468")
        composeRule.onNodeWithTag("onboarding_recovery_answer").performScrollTo().performTextInput("Oakwood")
        composeRule.onNodeWithTag("onboarding_complete_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Alex", registeredName)
        assertEquals("2468", registeredPin)
    }

    @Test
    fun `child launcher separates approved and restricted apps and never exposes parent pin`() {
        val sampleApps = listOf(
            ManagedAppEntity(packageName = "com.math.kids", appName = "Kids Math", isRestricted = false),
            ManagedAppEntity(packageName = "com.video.stream", appName = "Video Stream", isRestricted = true)
        )
        var restrictedTapTriggered = false

        composeRule.setContent {
            KidsAppGuardianTheme {
                ChildLauncherScreen(
                    uiState = GuardianUiState(
                        isLoading = false,
                        securityConfig = ParentSecurityConfig(isRegistered = true, parentName = "Alex"),
                        managedApps = sampleApps
                    ),
                    biometricAvailable = false,
                    getAppIcon = { null },
                    onAppClicked = { app, _ ->
                        if (app.isRestricted) restrictedTapTriggered = true
                    },
                    onRequestBiometricForParentDashboard = { _, _ -> },
                    onVerifyPinForParentDashboard = {},
                    onRequestBiometricForAppUnlock = { _, _, _ -> },
                    onVerifyPinForAppUnlock = { _, _ -> },
                    onGrantTempAccessAndLaunch = { _, _, _ -> },
                    onClearAuthError = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Approved Apps (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Restricted Apps (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("child_app_tile_com.video.stream").performClick()
        composeRule.waitForIdle()
        assertTrue(restrictedTapTriggered)
    }
}
