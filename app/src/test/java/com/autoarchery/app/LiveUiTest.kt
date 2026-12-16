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
        try {
            rule.waitUntil(15000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch(e:Throwable) { println(rule.onRoot().printToString()); throw e }
        return rule.onAllNodesWithText(text).onFirst()
    }

    @Test fun manualReviewWithNoCameraPermission() {
        node(R.string.more_fields).assertIsDisplayed().performClick()
        node(R.string.conditions).performScrollTo().assertIsDisplayed()
        node(R.string.create_session).assertIsDisplayed().assertIsEnabled().performClick()
        rule.waitUntil(15000) {
            rule.onAllNodes(hasText(label(R.string.manual_add)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        node(R.string.manual_add).assertIsDisplayed().assertIsEnabled().performClick()
        node(R.string.save).assertIsNotEnabled()
        rule.onNodeWithTag("draft_map").performTouchInput { click(center) }
        node(R.string.save).assertIsEnabled().performClick()
        rule.waitUntil(12000) { rule.onAllNodesWithTag("draft_map").fetchSemanticsNodes().isEmpty() }
        node(R.string.confirm_selected_shot).assertIsDisplayed().performClick()
        try { rule.waitUntil(8000) {
            rule.onAllNodes(hasText(label(R.string.confirm_end)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        } } catch (e:Throwable) { println(rule.onRoot().printToString()); throw e }
        node(R.string.confirm_end).assertIsDisplayed().performClick()
        node(R.string.early_close).assertExists()
        node(R.string.cancel).performClick()
        node(R.string.end_session).performScrollTo().assertIsDisplayed().performClick()
        node(R.string.finish_message).assertExists()
        rule.onAllNodes(hasText(label(R.string.end_session)) and hasClickAction()).onLast().performClick()
        node(R.string.trend).performScrollTo().assertIsDisplayed()
        node(R.string.history_map).performScrollTo().performClick()
        node(R.string.summary_all).assertExists()
        node(R.string.score_distribution).performScrollTo().performClick()
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("CSV"))
        rule.onNodeWithText("CSV").assertIsEnabled()
        node(R.string.more_stats).performClick()
        node(R.string.comparison).performScrollTo().assertIsDisplayed()
        node(R.string.table_tab).performClick()
        node(R.string.arrow_table).assertIsDisplayed()
        node(R.string.notes_tab).performClick()
        node(R.string.new_note).assertIsDisplayed().performTextInput("Draft note")
        node(R.string.results_tab).performClick()
        node(R.string.score_distribution).assertIsSelected()
        node(R.string.notes_tab).performClick()
        rule.onNodeWithText("Draft note").assertExists()
        node(R.string.results_tab).performClick()
        node(R.string.back).performClick()
        node(R.string.review_finished).assertExists()
        node(R.string.profile).assertIsDisplayed().performClick()
        node(R.string.profile_history).assertIsDisplayed()
        node(R.string.profile_map).performClick()
        node(R.string.need_points).assertExists()
        node(R.string.profile_habits).performClick()
        node(R.string.weekly).assertExists()
        node(R.string.profile_rating).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.need_history, 5)).assertExists()
        node(R.string.sources).assertExists()
        rule.onAllNodesWithText(rule.activity.getString(R.string.points_avg, 10.0), substring = true)
            .onLast().performScrollTo().performClick()
        node(R.string.trend).assertExists()
        node(R.string.back).performClick()
        node(R.string.rating_title).assertExists()
        node(R.string.back).performClick()
        node(R.string.open_settings).performClick()
        node(R.string.add_athlete).assertExists()
        node(R.string.all_records).assertIsDisplayed().performClick()
        node(R.string.closed_only).performClick()
        node(R.string.open_metrics).assertIsDisplayed().performClick()
        node(R.string.trend).assertExists()
    }
}
