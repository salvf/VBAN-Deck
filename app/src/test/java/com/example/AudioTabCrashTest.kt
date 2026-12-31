package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioTabCrashTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun clickingAllTabsIncludingAudioDoesNotCrash() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rx_toggle_btn").assertExists()

        composeRule.onNodeWithTag("nav_connection").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_spanish").performClick()
        composeRule.waitForIdle()

        // Re-enter Audio tab after switching language to Spanish
        composeRule.onNodeWithTag("nav_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rx_toggle_btn").assertExists()

        composeRule.onNodeWithTag("nav_guide").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_mixer").performClick()
        composeRule.waitForIdle()
    }
}
