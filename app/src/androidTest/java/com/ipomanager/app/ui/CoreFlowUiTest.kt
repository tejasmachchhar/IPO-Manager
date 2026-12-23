package com.ipomanager.app.ui

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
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
        try {
            composeRule.waitUntil(timeoutMillis) {
                composeRule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            val roots = runCatching {
                composeRule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
            }.getOrElse { emptyList() }
            val tree = roots.indices.joinToString("\n") { i ->
                runCatching { composeRule.onAllNodes(isRoot(), useUnmergedTree = true)[i].printToString() }
                    .getOrElse { "<root $i unavailable: $it>" }
            }
            throw AssertionError("Timed out waiting for text '$text'. Semantics tree:\n$tree", e)
        }
    }

    private fun clickNav(label: String) {
        composeRule.onNodeWithTag("nav-$label").performClick()
    }

    private fun scrollListTo(text: String) {
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
    }

    private fun clickByContentDescription(description: String) {
        composeRule.onNodeWithContentDescription(description, useUnmergedTree = true).performClick()
    }

    @Test
    fun bottomNavigationOpensCoreScreens() {
        waitForText("IPO Manager")

        clickNav("IPOs")
        waitForText("Add IPO")

        clickNav("Applications")
        waitForText("Add Application")

        clickNav("Funds")
        waitForText("Record transfer")

        clickNav("More")
        waitForText("Health check")
    }

    @Test
    fun createIpoThroughForm() {
        waitForText("IPO Manager")
        clickNav("IPOs")
        waitForText("Add IPO")
        composeRule.onNodeWithText("Add IPO", useUnmergedTree = true).performClick()
        waitForText("Issue details")

        composeRule.onNodeWithTag("IPO name *").performScrollTo().performTextInput("UI Smoke IPO")
        composeRule.onNodeWithTag("Price max *").performScrollTo().performTextInput("150")
        composeRule.onNodeWithTag("Lot size *").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Save").performClick()

        waitForText("IPO0001", substring = true)
        waitForText("UI Smoke IPO")
    }

    @Test
    fun sampleDataDashboardAndReconciliationAreHealthy() {
        waitForText("IPO Manager")

        // Load the sample ledger from Settings.
        clickNav("More")
        waitForText("Health check")
        scrollListTo("Settings")
        composeRule.onNodeWithText("Settings").performClick()
        waitForText("Appearance")
        scrollListTo("Load sample data")
        composeRule.onNodeWithText("Load sample data").performClick()
        waitForText("Load sample data?")
        composeRule.onNode(hasText("Load sample data") and hasAnyAncestor(isDialog())).performClick()
        waitForText("Sample ledger loaded", substring = true)
        composeRule.onNodeWithText("OK").performClick()

        // Back to the dashboard and verify the sample ledger metrics.
        clickByContentDescription("Back")
        clickNav("Home")
        waitForText("IPO Manager")
        waitForText("52,320.00")
        waitForText("+2,075.00")
        waitForText("25,000.00")

        // Reconciliation must be balanced with zero unexplained difference.
        clickNav("More")
        waitForText("All checks reconciled")
        scrollListTo("Reconciliation")
        composeRule.onNodeWithText("Reconciliation").performClick()
        waitForText("Friend fund pool reconciliation")
        waitForText("Reconciled")
        waitForText("₹0.00")

        // Reports screen opens from More.
        clickByContentDescription("Back")
        waitForText("Health check")
        scrollListTo("Reports")
        composeRule.onNodeWithText("Reports").performClick()
        waitForText("Overview")
    }
}
