package com.ipomanager.app.ui.navigation

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.MainViewModel
import com.ipomanager.app.ui.account.AccountDetailScreen
import com.ipomanager.app.ui.account.AccountFormScreen
import com.ipomanager.app.ui.account.AccountListScreen
import com.ipomanager.app.ui.allotment.AllotmentFormScreen
import com.ipomanager.app.ui.allotment.AllotmentListScreen
import com.ipomanager.app.ui.allotment.CreditFormScreen
import com.ipomanager.app.ui.allotment.CreditListScreen
import com.ipomanager.app.ui.allotment.SaleFormScreen
import com.ipomanager.app.ui.allotment.SaleListScreen
import com.ipomanager.app.ui.app.ApplicationDetailScreen
import com.ipomanager.app.ui.app.ApplicationFormScreen
import com.ipomanager.app.ui.app.ApplicationListScreen
import com.ipomanager.app.ui.audit.AuditScreen
import com.ipomanager.app.ui.backup.BackupScreen
import com.ipomanager.app.ui.funds.AllocationFormScreen
import com.ipomanager.app.ui.funds.FundsScreen
import com.ipomanager.app.ui.funds.RefundFormScreen
import com.ipomanager.app.ui.funds.ReturnFormScreen
import com.ipomanager.app.ui.funds.TransferFormScreen
import com.ipomanager.app.ui.help.HelpScreen
import com.ipomanager.app.ui.home.HomeScreen
import com.ipomanager.app.ui.ipo.IpoDetailScreen
import com.ipomanager.app.ui.ipo.IpoFormScreen
import com.ipomanager.app.ui.ipo.IpoListScreen
import com.ipomanager.app.ui.more.MoreScreen
import com.ipomanager.app.ui.reconciliation.ReconciliationScreen
import com.ipomanager.app.ui.reports.ReportsScreen
import com.ipomanager.app.ui.settings.SettingsScreen

private data class BottomItem(val route: String, val label: String, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem("home", "Home", Icons.Default.Home),
    BottomItem("ipos", "IPOs", Icons.Default.ShowChart),
    BottomItem("applications", "Applications", Icons.AutoMirrored.Filled.List),
    BottomItem("funds/0", "Funds", Icons.Default.AccountBalanceWallet),
    BottomItem("more", "More", Icons.Default.MoreHoriz),
)

@Composable
fun AppBottomBar(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    NavigationBar {
        bottomItems.forEach { item ->
            val selected = when {
                item.route == "home" -> currentRoute == "home"
                item.route == "ipos" -> currentRoute == "ipos"
                item.route == "applications" -> currentRoute == "applications"
                item.route == "funds/0" -> currentRoute.startsWith("funds/")
                else -> currentRoute == item.route
            }
            NavigationBarItem(
                selected = selected,
                modifier = Modifier.testTag("nav-${item.label}"),
                onClick = {
                    navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label) },
            )
        }
    }
}

@Composable
fun AppNavHost(
    state: AppUiState,
    viewModel: MainViewModel,
) {
    val nav = rememberNavController()
    val repo = viewModel.repo
    val appBottomBar: @Composable () -> Unit = { AppBottomBar(nav) }
    // Form callbacks can run after async Room work; navigation lifecycle
    // transitions must always be applied on the main thread.
    fun popBackOnMain() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            nav.popBackStack()
        } else {
            Handler(Looper.getMainLooper()).post { nav.popBackStack() }
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                state = state,
                onOpenIpo = { nav.navigate("ipo/$it") },
                onOpenApplication = { nav.navigate("application/$it") },
                onOpenSale = { nav.navigate("saleForm/$it?appId=-1") },
                onNavigate = { route -> nav.navigate(route) },
                bottomBar = appBottomBar,
            )
        }

        // ---------------- IPOs ----------------
        composable("ipos") {
            IpoListScreen(
                state = state,
                onAdd = { nav.navigate("ipoForm/-1") },
                onOpen = { nav.navigate("ipo/$it") },
                bottomBar = appBottomBar,
            )
        }
        composable(
            "ipo/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: -1L
            IpoDetailScreen(
                state = state,
                ipoId = id,
                repo = repo,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("ipoForm/$it") },
                onOpenApplication = { nav.navigate("application/$it") },
            )
        }
        composable(
            "ipoForm/{ipoId}",
            arguments = listOf(navArgument("ipoId") { type = NavType.LongType }),
        ) { entry ->
            val rawId = entry.arguments?.getLong("ipoId") ?: -1L
            IpoFormScreen(
                state = state,
                ipoId = rawId.takeIf { it > 0 },
                repo = repo,
                onBack = { nav.popBackStack() },
                onSaved = { popBackOnMain() },
            )
        }

        // ---------------- Applications ----------------
        composable("applications") {
            ApplicationListScreen(
                state = state,
                onAdd = { nav.navigate("applicationForm/-1?ipoId=-1") },
                onOpen = { nav.navigate("application/$it") },
                bottomBar = appBottomBar,
            )
        }
        composable(
            "application/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: -1L
            ApplicationDetailScreen(
                state = state,
                appId = id,
                repo = repo,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("applicationForm/$it?ipoId=-1") },
                onAllocate = { nav.navigate("allocationForm/-1?appId=$it") },
                onRefund = { nav.navigate("refundForm/-1?appId=$it") },
                onAllotment = { nav.navigate("allotmentForm/-1?appId=$it") },
                onSale = { nav.navigate("saleForm/-1?appId=$it") },
                onCredit = { appId, saleId -> nav.navigate("creditForm/-1?saleId=$saleId") },
                onOpenIpo = { nav.navigate("ipo/$it") },
                onOpenAllotment = { nav.navigate("allotmentForm/$it?appId=-1") },
                onOpenSale = { nav.navigate("saleForm/$it?appId=-1") },
            )
        }
        composable(
            "applicationForm/{appId}?ipoId={ipoId}",
            arguments = listOf(
                navArgument("appId") { type = NavType.LongType },
                navArgument("ipoId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val rawId = entry.arguments?.getLong("appId") ?: -1L
            val presetIpo = entry.arguments?.getLong("ipoId")?.takeIf { it > 0 }
            ApplicationFormScreen(
                state = state,
                appId = rawId.takeIf { it > 0 },
                presetIpoId = presetIpo,
                repo = repo,
                onBack = { nav.popBackStack() },
                onSaved = { popBackOnMain() },
            )
        }

        // ---------------- Funds ----------------
        composable(
            "funds/{tab}",
            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 }),
        ) { entry ->
            val tab = entry.arguments?.getInt("tab") ?: 0
            FundsScreen(
                state = state,
                repo = repo,
                initialTab = tab,
                onAdd = { which ->
                    when (which) {
                        0 -> nav.navigate("transferForm/-1")
                        1 -> nav.navigate("allocationForm/-1?appId=-1")
                        2 -> nav.navigate("refundForm/-1?appId=-1")
                        else -> nav.navigate("returnForm/-1")
                    }
                },
                onEditTransfer = { nav.navigate("transferForm/$it") },
                onEditAllocation = { nav.navigate("allocationForm/$it?appId=-1") },
                onEditRefund = { nav.navigate("refundForm/$it?appId=-1") },
                onEditReturn = { nav.navigate("returnForm/$it") },
                bottomBar = appBottomBar,
            )
        }
        composable(
            "transferForm/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            TransferFormScreen(
                state = state, transferId = raw.takeIf { it > 0 }, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable(
            "allocationForm/{id}?appId={appId}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("appId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            val presetApp = entry.arguments?.getLong("appId")?.takeIf { it > 0 }
            AllocationFormScreen(
                state = state, allocationId = raw.takeIf { it > 0 }, presetAppId = presetApp, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable(
            "refundForm/{id}?appId={appId}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("appId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            val presetApp = entry.arguments?.getLong("appId")?.takeIf { it > 0 }
            RefundFormScreen(
                state = state, refundId = raw.takeIf { it > 0 }, presetAppId = presetApp, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable(
            "returnForm/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            ReturnFormScreen(
                state = state, returnId = raw.takeIf { it > 0 }, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }

        // ---------------- More & secondary ----------------
        composable("more") {
            MoreScreen(state = state, onNavigate = { nav.navigate(it) }, bottomBar = appBottomBar)
        }
        composable("accounts") {
            AccountListScreen(
                state = state,
                onAdd = { nav.navigate("accountForm/-1") },
                onOpen = { nav.navigate("account/$it") },
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            "account/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: -1L
            AccountDetailScreen(
                state = state, accountId = id, repo = repo,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("accountForm/$it") },
                onOpenApplication = { nav.navigate("application/$it") },
                onOpenIpo = { nav.navigate("ipo/$it") },
            )
        }
        composable(
            "accountForm/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            AccountFormScreen(
                state = state, accountId = raw.takeIf { it > 0 }, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable("allotments") {
            AllotmentListScreen(
                state = state, repo = repo,
                onAdd = { nav.navigate("allotmentForm/-1?appId=-1") },
                onEdit = { nav.navigate("allotmentForm/$it?appId=-1") },
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            "allotmentForm/{id}?appId={appId}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("appId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            val presetApp = entry.arguments?.getLong("appId")?.takeIf { it > 0 }
            AllotmentFormScreen(
                state = state, allotmentId = raw.takeIf { it > 0 }, presetAppId = presetApp, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable("sales") {
            SaleListScreen(
                state = state,
                onAdd = { nav.navigate("saleForm/-1?appId=-1") },
                onEdit = { nav.navigate("saleForm/$it?appId=-1") },
                repo = repo,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            "saleForm/{id}?appId={appId}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("appId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            val presetApp = entry.arguments?.getLong("appId")?.takeIf { it > 0 }
            SaleFormScreen(
                state = state, saleId = raw.takeIf { it > 0 }, presetAppId = presetApp, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable("credits") {
            CreditListScreen(
                state = state,
                onAdd = { nav.navigate("creditForm/-1?saleId=-1") },
                onEdit = { nav.navigate("creditForm/$it?saleId=-1") },
                repo = repo,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            "creditForm/{id}?saleId={saleId}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("saleId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val raw = entry.arguments?.getLong("id") ?: -1L
            val presetSale = entry.arguments?.getLong("saleId")?.takeIf { it > 0 }
            CreditFormScreen(
                state = state, creditId = raw.takeIf { it > 0 }, presetSaleId = presetSale, repo = repo,
                onBack = { nav.popBackStack() }, onSaved = { popBackOnMain() },
            )
        }
        composable("reports") { ReportsScreen(state = state, onBack = { nav.popBackStack() }) }
        composable("reconciliation") { ReconciliationScreen(state = state, onBack = { nav.popBackStack() }) }
        composable("audit") { AuditScreen(state = state, onBack = { nav.popBackStack() }) }
        composable("backup") { BackupScreen(state = state, viewModel = viewModel, onBack = { nav.popBackStack() }) }
        composable("settings") { SettingsScreen(state = state, viewModel = viewModel, onBack = { nav.popBackStack() }) }
        composable("help") { HelpScreen(onBack = { nav.popBackStack() }) }
    }
}
