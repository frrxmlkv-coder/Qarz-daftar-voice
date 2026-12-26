package uz.qarzdaftar.pro.navigation

import uz.qarzdaftar.pro.feature.sales.PosScreen
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.Perm
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.filled.Lock
import uz.qarzdaftar.pro.feature.finance.FinanceScreen
import uz.qarzdaftar.pro.feature.finance.ProfitLossScreen
import uz.qarzdaftar.pro.feature.sales.SaleDetailScreen
import uz.qarzdaftar.pro.feature.sales.SalesHistoryScreen
import uz.qarzdaftar.pro.feature.products.InventoryScreen
import uz.qarzdaftar.pro.feature.products.ProductDetailScreen
import uz.qarzdaftar.pro.feature.products.ProductEditScreen
import uz.qarzdaftar.pro.feature.products.ProductsScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import uz.qarzdaftar.pro.design.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import uz.qarzdaftar.pro.feature.backup.BackupScreen
import uz.qarzdaftar.pro.feature.calendar.CalendarScreen
import uz.qarzdaftar.pro.feature.customers.ArchiveScreen
import uz.qarzdaftar.pro.feature.customers.CustomerDetailScreen
import uz.qarzdaftar.pro.feature.customers.CustomerEditScreen
import uz.qarzdaftar.pro.feature.customers.CustomersScreen
import uz.qarzdaftar.pro.feature.dashboard.DashboardScreen
import uz.qarzdaftar.pro.feature.debts.DebtDetailScreen
import uz.qarzdaftar.pro.feature.debts.DebtsScreen
import uz.qarzdaftar.pro.feature.debts.NewDebtScreen
import uz.qarzdaftar.pro.feature.security.SecurityScreen
import uz.qarzdaftar.pro.feature.settings.AboutScreen
import uz.qarzdaftar.pro.feature.settings.AuditScreen
import uz.qarzdaftar.pro.feature.settings.MoreScreen
import uz.qarzdaftar.pro.feature.settings.SettingsScreen
import uz.qarzdaftar.pro.feature.sms.SmsLogsScreen
import uz.qarzdaftar.pro.feature.sms.SmsTemplatesScreen
import uz.qarzdaftar.pro.feature.voice.VoiceAssistantScreen
import uz.qarzdaftar.pro.feature.voice.VoiceSheetHost
import uz.qarzdaftar.pro.feature.voice.VoiceViewModel

object Routes {
    const val DASHBOARD = "dashboard"
    const val CUSTOMERS = "customers"
    const val DEBTS = "debts"
    const val CALENDAR = "calendar"
    const val MORE = "more"
    const val VOICE = "voice"
    const val SMS_TEMPLATES = "sms_templates"
    const val SMS_LOGS = "sms_logs"
    const val SECURITY = "security"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val AUDIT = "audit"
    const val ARCHIVE = "archive"

    fun customer(id: Long) = "customer/$id"
    fun customerEdit(id: Long = 0) = "customer_edit/$id"
    fun debt(id: Long) = "debt/$id"
    fun debtCreated(id: Long) = "debt/$id?new=true"
    fun newDebt(customerId: Long = 0, direction: String = "GIVEN", amount: Long = 0) =
        "debt_new?customerId=$customerId&direction=$direction&amount=$amount"
    const val CALCULATOR = "calculator"
    const val REPORTS = "reports"
    const val SCAN = "scan_import"
    const val SCANS = "scans"
    const val RATES = "rates"
    const val POS = "pos"
    const val FINANCE = "finance"
    const val PNL = "pnl"
    const val STAFF = "staff"
    const val CRM = "crm"
    const val SYSTEM_CHECK = "system_check"
    const val SALES = "sales"
    fun sale(id: Long) = "sale/$id"
    /** Yangi savdodan keyin: nasiya bo'lsa SMS taklif qilinadi. */
    fun saleCreated(id: Long) = "sale/$id?new=true"
    const val PRODUCTS = "products"
    const val INVENTORY = "inventory"
    fun product(id: Long) = "product/$id"
    fun productEdit(id: Long = 0, barcode: String = "") = "product_edit/$id?barcode=${android.net.Uri.encode(barcode)}"
    fun debts(filter: String) = "debts?filter=$filter"
}

/** Ekranlar orasida xabar ko'rsatish uchun umumiy snackbar. */
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("Snackbar yo'q") }

private data class TopItem(val route: String, val label: String, val icon: ImageVector)

private val topItems = listOf(
    TopItem(Routes.DASHBOARD, "Bosh sahifa", Icons.Default.Dashboard),
    TopItem(Routes.CUSTOMERS, "Qarzdorlar", Icons.Default.Groups),
    TopItem(Routes.CALCULATOR, "Kalkulyator", Icons.Default.Calculate),
    TopItem(Routes.RATES, "Kurs", Icons.Default.CurrencyExchange),
    TopItem(Routes.MORE, "Ko'proq", Icons.Default.MoreHoriz),
)

@Composable
fun AppShell(openRequest: String?, onOpenHandled: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val voiceVm: VoiceViewModel = hiltViewModel()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route.orEmpty()
    val currentTop = topItems.firstOrNull { route.startsWith(it.route) }?.route

    LaunchedEffect(openRequest) {
        if (openRequest == "calendar") { navigateTop(nav, Routes.CALENDAR); onOpenHandled() }
        if (openRequest == "inventory") { nav.navigate(Routes.INVENTORY); onOpenHandled() }
    }

    val showMic = route != Routes.VOICE && route != Routes.CALCULATOR && route != Routes.SCAN && !route.startsWith("customer_edit") && !route.startsWith("debt_new")

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail(
                    header = {
                        FloatingActionButton(onClick = { voiceVm.startListening() }, containerColor = MaterialTheme.colorScheme.primary) {
                            Icon(Icons.Default.Mic, "Ovozli buyruq")
                        }
                        Spacer(Modifier.height(12.dp))
                    },
                ) {
                    topItems.forEach { item ->
                        NavigationRailItem(
                            selected = currentTop == item.route,
                            onClick = { navigateTop(nav, item.route) },
                            icon = { Icon(item.icon, null) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbar) { data -> androidx.compose.material3.Snackbar(modifier = Modifier.padding(12.dp)) { Text(data.visuals.message) } } },
                bottomBar = {
                    if (!wide && currentTop != null) {
                        NavigationBar {
                            topItems.forEach { item ->
                                NavigationBarItem(
                                    selected = currentTop == item.route,
                                    onClick = { navigateTop(nav, item.route) },
                                    icon = { Icon(item.icon, null) },
                                    label = { Text(item.label, maxLines = 1) },
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (!wide && showMic) {
                        FloatingActionButton(
                            onClick = { voiceVm.startListening() },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Icon(Icons.Default.Mic, "Ovozli buyruq", modifier = Modifier.size(28.dp)) }
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()), contentAlignment = Alignment.TopCenter) {
                    AppNavHost(nav)
                }
            }
        }
        VoiceSheetHost(voiceVm, nav)
    }
}

fun navigateTop(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Ruxsat bo'lmasa ekran o'rniga tushuntirish ko'rsatiladi (amallarning o'zi ham tekshiriladi). */
@Composable
private fun Guard(nav: NavHostController, perm: Perm, content: @Composable () -> Unit) {
    val actor by Session.current.collectAsState()
    if (actor.can(perm)) content()
    else uz.qarzdaftar.pro.design.ScreenScaffold("Ruxsat yo'q", onBack = { nav.popBackStack() }) { padding ->
        uz.qarzdaftar.pro.design.EmptyState(
            Icons.Default.Lock, "Bu bo'lim yopiq",
            "${actor.role.label} uchun ruxsat berilmagan: ${perm.label}. Egasi yoki menejerdan so'rang.",
            Modifier.padding(padding),
        )
    }
}

@Composable
private fun AppNavHost(nav: NavHostController) {
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(nav, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) { DashboardScreen(nav) }
        composable(Routes.CUSTOMERS) { CustomersScreen(nav) }
        composable(
            "debts?filter={filter}",
            arguments = listOf(navArgument("filter") { type = NavType.StringType; defaultValue = "" }),
        ) { DebtsScreen(nav) }
        composable(Routes.CALENDAR) { CalendarScreen(nav) }
        composable(Routes.MORE) { MoreScreen(nav) }
        composable(Routes.VOICE) { VoiceAssistantScreen(nav) }
        composable(Routes.SMS_TEMPLATES) { Guard(nav, Perm.SETTINGS) { SmsTemplatesScreen(back) } }
        composable(Routes.SMS_LOGS) { Guard(nav, Perm.SMS) { SmsLogsScreen(back) } }
        composable(Routes.SECURITY) { Guard(nav, Perm.SECURITY) { SecurityScreen(back) } }
        composable(Routes.BACKUP) { Guard(nav, Perm.BACKUP) { BackupScreen(back) } }
        composable(Routes.SETTINGS) { Guard(nav, Perm.SETTINGS) { SettingsScreen(back) } }
        composable(Routes.ABOUT) { AboutScreen(back) }
        composable(Routes.AUDIT) { Guard(nav, Perm.AUDIT) { AuditScreen(back) } }
        composable(Routes.ARCHIVE) { Guard(nav, Perm.DEBT_EDIT) { ArchiveScreen(nav) } }
        composable(Routes.SCAN) { Guard(nav, Perm.NEW_DEBT) { uz.qarzdaftar.pro.feature.scan.ScanImportScreen(nav) } }
        composable(Routes.SCANS) { uz.qarzdaftar.pro.feature.scan.ScansScreen(back) }
        composable(Routes.REPORTS) { Guard(nav, Perm.REPORTS) { uz.qarzdaftar.pro.feature.reports.ReportsScreen(back) } }
        composable(Routes.CALCULATOR) { uz.qarzdaftar.pro.feature.tools.CalculatorScreen(nav) }
        composable(Routes.RATES) { uz.qarzdaftar.pro.feature.tools.RatesScreen() }
        composable(Routes.POS) { Guard(nav, Perm.SELL) { PosScreen(nav) } }
        composable(Routes.FINANCE) { Guard(nav, Perm.FINANCE) { FinanceScreen(nav) } }
        composable(Routes.STAFF) { Guard(nav, Perm.STAFF) { uz.qarzdaftar.pro.feature.staff.StaffScreen(nav) } }
        composable(Routes.SYSTEM_CHECK) { Guard(nav, Perm.AUDIT) { uz.qarzdaftar.pro.feature.security.SystemCheckScreen(back) } }
        composable(Routes.CRM) { Guard(nav, Perm.REPORTS) { uz.qarzdaftar.pro.feature.crm.CrmScreen(nav) } }
        composable(Routes.PNL) { Guard(nav, Perm.REPORTS) { ProfitLossScreen(nav) } }
        composable(Routes.SALES) { Guard(nav, Perm.REPORTS) { SalesHistoryScreen(nav) } }
        composable(
            "sale/{id}?new={new}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("new") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            // Yangi savdo chekini sotuvchi ham ko'radi (SMS yuborish uchun); tarixdan ochish – hisobot huquqi bilan
            if (entry.arguments?.getBoolean("new") == true) SaleDetailScreen(nav) else Guard(nav, Perm.REPORTS) { SaleDetailScreen(nav) }
        }
        composable(Routes.PRODUCTS) { Guard(nav, Perm.PRODUCTS) { ProductsScreen(nav) } }
        composable(Routes.INVENTORY) { Guard(nav, Perm.PRODUCTS) { InventoryScreen(nav) } }
        composable("product/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { Guard(nav, Perm.PRODUCTS) { ProductDetailScreen(nav) } }
        composable(
            "product_edit/{id}?barcode={barcode}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("barcode") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { Guard(nav, Perm.PRODUCTS) { ProductEditScreen(nav) } }
        composable("customer/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { CustomerDetailScreen(nav) }
        composable("customer_edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { CustomerEditScreen(nav) }
        composable(
            "debt/{id}?new={new}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("new") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { DebtDetailScreen(nav) }
        composable(
            "debt_new?customerId={customerId}&direction={direction}&amount={amount}",
            arguments = listOf(
                navArgument("customerId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("direction") { type = NavType.StringType; defaultValue = "GIVEN" },
                navArgument("amount") { type = NavType.LongType; defaultValue = 0L },
            ),
        ) { NewDebtScreen(nav) }
    }
}
