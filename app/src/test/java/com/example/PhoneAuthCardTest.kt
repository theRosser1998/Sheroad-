package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.ui.auth.PhoneAuthCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneAuthCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun phoneAuthCard_validatesShortNumber_andHandlesClose() {
        var lastError: String? = null
        var closed = false

        composeTestRule.setContent {
            MaterialTheme {
                PhoneAuthCard(
                    onAuthSuccess = {},
                    onClose = { closed = true },
                    onError = { lastError = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("phone_auth_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_otp_button").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("phone_number_input").performTextInput("1234")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("send_otp_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("send_otp_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(
            "Expected validation error for short phone number, got: $lastError",
            lastError?.contains("válido") == true
        )

        composeTestRule.onNodeWithTag("phone_auth_close_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, closed)
    }
}
