package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-night-mdpi")
class AppearanceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun startsLightOnADarkPhoneAndRemembersBothChoices() {
        val dark = compose.onNodeWithContentDescription("Switch to dark mode")
        val light = compose.onNodeWithContentDescription("Switch to light mode")
        dark.assertIsDisplayed().performClick()
        compose.activityRule.scenario.recreate()
        light.assertIsDisplayed().performClick()
        compose.activityRule.scenario.recreate()
        dark.assertIsDisplayed()
    }
}
