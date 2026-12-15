package com.autoarchery.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w390dp-h844dp")
@LooperMode(LooperMode.Mode.PAUSED)
class LiveUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun label(id: Int) = rule.activity.getString(id)
    private fun node(id: Int): SemanticsNodeInteraction {
        val text = label(id)
        rule.waitUntil(15000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        return rule.onAllNodesWithText(text).onFirst()
    }

    @Test fun manualReviewWithNoCameraPermission() {
        node(R.string.create_session).performScrollTo().assertIsEnabled().performClick()
        rule.waitUntil(15000) {
            rule.onAllNodes(hasText(label(R.string.manual_add)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        node(R.string.manual_add).performScrollTo().assertIsEnabled().performClick()
        node(R.string.save).assertIsNotEnabled()
        rule.onNodeWithTag("draft_map").performTouchInput { click(center) }
        node(R.string.save).assertIsEnabled().performClick()
        rule.waitUntil(12000) { rule.onAllNodesWithTag("draft_map").fetchSemanticsNodes().isEmpty() }
        node(R.string.confirm_selected_shot).performScrollTo().assertIsDisplayed().performClick()
        try { rule.waitUntil(8000) {
            rule.onAllNodes(hasText(label(R.string.confirm_end)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        } } catch (e:Throwable) { println(rule.onRoot().printToString()); throw e }
        node(R.string.confirm_end).performScrollTo().assertIsDisplayed().performClick()
        node(R.string.early_close).assertExists()
    }
}
