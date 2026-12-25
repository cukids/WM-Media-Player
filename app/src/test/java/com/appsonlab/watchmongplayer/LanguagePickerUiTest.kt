package com.appsonlab.watchmongplayer

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "ko-w411dp-h891dp")
class LanguagePickerUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun switchFromGeneralAndReturnToKorean() {
        ui.waitUntil(20_000) { ui.onAllNodesWithText("건너뛰기").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("건너뛰기").performClick()
        ui.onAllNodesWithText("설정").onLast().performClick()
        ui.onNodeWithText("일반").performClick()
        ui.onNodeWithText("English").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("General").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("App language").assertIsDisplayed()
        ui.onNodeWithText("English").assertIsSelected()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("App language").assertIsDisplayed()
        ui.onNodeWithText("한국어").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("일반").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("앱 언어").assertIsDisplayed()
        ui.onNodeWithText("한국어").assertIsSelected()
    }
}
