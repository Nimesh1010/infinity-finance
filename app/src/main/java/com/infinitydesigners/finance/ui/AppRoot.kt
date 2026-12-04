package com.infinitydesigners.finance.ui

import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.unit.dp
import com.infinitydesigners.finance.ui.theme.Brand
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.infinitydesigners.finance.MainActivity
import com.infinitydesigners.finance.data.AppSettings
import com.infinitydesigners.finance.ui.components.LocalHideMoney
import com.infinitydesigners.finance.ui.screens.*

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Filled.Home),
    Tab("transactions", "Transactions", Icons.Filled.Receipt),
    Tab("budget", "Budget", Icons.Filled.AccountBalanceWallet),
    Tab("investments", "Investments", Icons.Filled.Savings),
    Tab("reports", "Reports", Icons.Filled.BarChart),
)

private val titles = mapOf(
    "home" to "Infinity Finance", "transactions" to "Transactions", "budget" to "Budget",
    "investments" to "Investments", "reports" to "Reports", "settings" to "Settings", "add" to "Record",
    "accounts" to "Accounts", "categories" to "Categories", "alerts" to "Alert history", "rates" to "Exchange rates",
    "commitment" to "Commitment", "investment" to "Investment", "editInvestment" to "Investment details",
    "calculator" to "Compare investments", "runway" to "Financial runway", "wealth" to "Wealth & goals",
    "discipline" to "Financial Discipline", "afford" to "Can I afford it?", "import" to "Import statement", "lending" to "Money lent", "installments" to "Installment plans",
    "emergency" to "Emergency expenses", "security" to "Privacy & security", "backup" to "Backup & export",
    "notifications" to "Notifications", "budgetSettings" to "Budget rules", "income" to "Income",
)

fun NavHostController.go(route: String) = navigate(route) { launchSingleTop = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: MainViewModel, activity: MainActivity) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore("?")?.substringBefore("/") ?: "home"
    val isTab = tabs.any { it.route == route }
    val hide = LocalHideMoney.current
    val context = LocalContext.current

    LaunchedEffect(Unit) { vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(activity.quickAdd) {
        if (activity.quickAdd) { activity.quickAdd = false; nav.go("add?type=EXPENSE") }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(titles[route] ?: "", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    if (!isTab) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { vm.setSetting(AppSettings.K.HIDE_VALUES, (!hide).toString()) }) {
                        Icon(if (hide) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Hide amounts")
                    }
                    if (isTab) {
                        IconButton(onClick = { nav.go("alerts") }) { Icon(Icons.Filled.Notifications, "Alerts") }
                        IconButton(onClick = { nav.go("settings") }) { Icon(Icons.Filled.Settings, "Settings") }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (isTab) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = {
                            nav.navigate(t.route) {
                                popUpTo("home") { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Brand.Emerald, selectedTextColor = Brand.Emerald,
                            unselectedIconColor = Brand.Muted, unselectedTextColor = Brand.Muted,
                            indicatorColor = Brand.Emerald.copy(alpha = 0.14f),
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            if (route == "home" || route == "transactions") FloatingActionButton(
                onClick = { nav.go("add?type=EXPENSE") },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Filled.Add, "Add expense") }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm, nav) }
            composable("transactions") { TransactionsScreen(vm, nav) }
            composable("budget") { BudgetScreen(vm, nav) }
            composable("investments") { InvestmentsScreen(vm, nav) }
            composable("reports") { ReportsScreen(vm, nav) }
            composable(
                "add?type={type}&id={id}&amount={amount}&desc={desc}",
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType; defaultValue = "EXPENSE" },
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("amount") { type = NavType.StringType; defaultValue = "" },
                    navArgument("desc") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { e ->
                AddTransactionScreen(
                    vm, nav, e.arguments?.getString("type") ?: "EXPENSE", e.arguments?.getLong("id") ?: 0L,
                    e.arguments?.getString("amount") ?: "", e.arguments?.getString("desc") ?: "",
                )
            }
            composable("settings") { SettingsScreen(vm, nav) }
            composable("budgetSettings") { BudgetSettingsScreen(vm) }
            composable("notifications") { NotificationSettingsScreen(vm) }
            composable("security") { SecurityScreen(vm, activity) }
            composable("backup") { BackupScreen(vm) }
            composable("accounts") { AccountsScreen(vm) }
            composable("categories") { CategoriesScreen(vm) }
            composable("alerts") { AlertsScreen(vm) }
            composable("rates") { RatesScreen(vm) }
            composable("emergency") { EmergencyScreen(vm, nav) }
            composable("income") { IncomeScreen(vm, nav) }
            composable("commitment?id={id}", arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) {
                CommitmentEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("investment/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                InvestmentDetailScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("editInvestment?id={id}", arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) {
                EditInvestmentScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("calculator") { CalculatorScreen(vm) }
            composable("runway") { RunwayScreen(vm) }
            composable("wealth") { WealthScreen(vm, nav) }
            composable("discipline") { DisciplineScreen(vm) }
            composable("afford") { AffordabilityScreen(vm, nav) }
            composable("import") { ImportScreen(vm, nav) }
            composable("lending") { LendingScreen(vm) }
            composable("installments") { InstallmentsScreen(vm, nav) }
        }
    }
}
