package com.ipomanager.app.ui

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ipomanager.app.IpoManagerApp
import com.ipomanager.app.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Essential Compose UI smoke tests: bottom navigation, the IPO form save path,
 * loading the sample ledger through Settings, dashboard metrics, reconciliation
 * health and the reports entry point. Runs on an emulator in CI.
 */
@RunWith(AndroidJUnit4::class)
class CoreFlowUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val app: IpoManagerApp
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun resetLedger() {
        runBlocking { app.container.repository.wipeAllData() }
        composeRule.waitForIdle()
    }

    private fun waitForText(text: String, substring: Boolean = false, timeoutMillis: Long = 20_000) {
        composeRule.waitUntil(timeoutMillis) {
            composeRule.onAllNodesWithText(text, substring = substring)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun scrollListTo(text: String) {
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun bottomNavigationOpensCoreScreens() {
        waitForText("IPO Manager")

        composeRule.onNodeWithContentDescription("IPOs").performClick()
        waitForText("Add IPO")

        composeRule.onNodeWithContentDescription("Applications").performClick()
        waitForText("Add Application")

        composeRule.onNodeWithContentDescription("Funds").performClick()
        waitForText("Record transfer")

        composeRule.onNodeWithContentDescription("More").performClick()
        waitForText("Health check")
    }

    @Test
    fun createIpoThroughForm() {
        waitForText("IPO Manager")
        composeRule.onNodeWithContentDescription("IPOs").performClick()
        waitForText("Add IPO")
        composeRule.onNodeWithText("Add IPO").performClick()
        waitForText("Issue details")

        composeRule.onNodeWithTag("IPO name *").performScrollTo().performTextInput("UI Smoke IPO")
        composeRule.onNodeWithTag("Price max *").performScrollTo().performTextInput("150")
        composeRule.onNodeWithTag("Lot size *").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Save").performClick()

        waitForText("UI Smoke IPO")
        waitForText("IPO0001", substring = true)
    }

    @Test
    fun sampleDataDashboardAndReconciliationAreHealthy() {
        waitForText("IPO Manager")

        // Load the sample ledger from Settings.
        composeRule.onNodeWithContentDescription("More").performClick()
        waitForText("Health check")
        scrollListTo("Settings")
        composeRule.onNodeWithText("Settings").performClick()
        waitForText("Load sample data")
        scrollListTo("Load sample data")
        composeRule.onNodeWithText("Load sample data").performClick()
        waitForText("Load sample data?")
        composeRule.onNode(hasText("Load sample data") and hasAnyAncestor(isDialog())).performClick()
        waitForText("Sample data")
        composeRule.onNodeWithText("OK").performClick()

        // Back to the dashboard and verify the sample ledger metrics.
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("Home").performClick()
        waitForText("IPO Manager")
        waitForText("52,320.00")
        waitForText("+2,075.00")
        waitForText("25,000.00")

        // Reconciliation must be balanced with zero unexplained difference.
        composeRule.onNodeWithContentDescription("More").performClick()
        waitForText("All checks reconciled")
        scrollListTo("Reconciliation")
        composeRule.onNodeWithText("Reconciliation").performClick()
        waitForText("Friend fund pool reconciliation")
        waitForText("Reconciled")
        waitForText("₹0.00")

        // Reports screen opens from More.
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForText("Health check")
        scrollListTo("Reports")
        composeRule.onNodeWithText("Reports").performClick()
        waitForText("Overview")
    }
}
