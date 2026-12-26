package uz.qarzdaftar.pro.feature.dashboard

import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Backup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import uz.qarzdaftar.pro.design.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.Avatar
import uz.qarzdaftar.pro.design.BarChart
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.Navy
import uz.qarzdaftar.pro.design.NavyLight
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.design.StatCard
import uz.qarzdaftar.pro.design.StatusChip
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun DashboardScreen(nav: NavHostController) {
    val vm: DashboardViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    var configure by remember { mutableStateOf(false) }
    val columns = if (LocalConfiguration.current.screenWidthDp >= 840) 4 else 2
    val fin = AppColors.finance
    NotificationPermissionRequest()

    ScreenScaffold(
        title = s.shopName.ifBlank { "Qarz Daftar Pro" },
        actions = {
            // Tezkor savdo: mahsulot qo'shilgan bo'lsa bir bosishda kassa oynasi
            if (s.productCount > 0) IconButton(onClick = { nav.navigate(Routes.POS) }) { Icon(Icons.Default.PointOfSale, "Savdo") }
            IconButton(onClick = { configure = true }) { Icon(Icons.Default.Tune, "Kartochkalarni sozlash") }
        },
    ) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { HeaderCard(s) }
                // Zaxira eslatmasi: ma'lumot bor, lekin 7 kundan beri (yoki hech qachon) zaxira olinmagan
                val backupAge = s.backupAgeDays
                val needBackup = !s.loading && (!s.isEmpty || s.productCount > 0) && (backupAge == null || backupAge >= 7)
                if (needBackup && uz.qarzdaftar.pro.domain.Session.can(uz.qarzdaftar.pro.domain.model.Perm.BACKUP)) item {
                    androidx.compose.material3.Card(
                        Modifier.fillMaxWidth().clickable { nav.navigate(Routes.BACKUP) },
                        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = AppColors.finance.warning.copy(alpha = 0.12f)),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Backup, null, tint = AppColors.finance.warning)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (backupAge == null) "Zaxira nusxa hali olinmagan. Telefon yo'qolsa, ma'lumot ham yo'qoladi — hozir saqlang."
                                else "Oxirgi zaxira nusxa $backupAge kun oldin olingan. Yangisini saqlang.",
                                fontSize = 13.sp, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (!s.loading && s.isEmpty) {
                    item {
                        EmptyState(
                            Icons.Default.MenuBook, "Daftar hali bo'sh",
                            "Mikrofonni bosib «Alisherga 50 ming qarz yoz» deng yoki qo'lda qarz qo'shing.",
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(onClick = { nav.navigate(Routes.newDebt()) }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Qarz qo'shish") }
                                TextButton(onClick = { nav.navigate(Routes.SCAN) }) { Text("Eski daftarni rasmdan ko'chirish") }
                            }
                        }
                    }
                }

                val cards = buildList<@Composable (Modifier) -> Unit> {
                    if (DashCard.RECEIVABLE.name !in s.hidden) add { m ->
                        StatCard("Mijozlardan olinadigan", Money.short(s.receivable), Icons.AutoMirrored.Filled.CallReceived, fin.positive, m,
                            "${s.receivableCount} ta mijoz", onClick = { nav.navigate(Routes.debts("GIVEN")) })
                    }
                    if (DashCard.PAYABLE.name !in s.hidden) add { m ->
                        StatCard("Men to'lashim kerak", Money.short(s.payable), Icons.AutoMirrored.Filled.CallMade, fin.negative, m,
                            "${s.payableCount} ta kishiga", onClick = { nav.navigate(Routes.debts("TAKEN")) })
                    }
                    if (DashCard.OVERDUE.name !in s.hidden) add { m ->
                        StatCard("Muddati o'tgan", Money.short(s.overdueSum), Icons.Default.EventBusy, fin.negative, m,
                            "${s.overdueCount} ta qarz", onClick = { nav.navigate(Routes.debts("OVERDUE")) })
                    }
                    if (DashCard.TODAY.name !in s.hidden) add { m ->
                        StatCard("Bugun qaytarildi", Money.short(s.todayCollected), Icons.Default.Payments, fin.info, m,
                            "berildi: ${Money.short(s.todayGiven)} · to'landi: ${Money.short(s.todayPaidOut)}")
                    }
                    if (DashCard.SALES.name !in s.hidden && uz.qarzdaftar.pro.domain.Session.can(uz.qarzdaftar.pro.domain.model.Perm.REPORTS) && (s.productCount > 0 || s.todayChecks > 0)) add { m ->
                        StatCard("Bugungi savdo", Money.short(s.todaySales), Icons.Default.PointOfSale, fin.info, m,
                            "${s.todayChecks} chek · foyda ${Money.short(s.todayProfit)}", onClick = { nav.navigate(Routes.SALES) })
                    }
                    if (DashCard.CASH.name !in s.hidden && uz.qarzdaftar.pro.domain.Session.can(uz.qarzdaftar.pro.domain.model.Perm.FINANCE) && s.hasCash) add { m ->
                        StatCard("Kassada", Money.short(s.cashBalance + s.cardBalance), Icons.Default.AccountBalanceWallet,
                            if (s.cashBalance + s.cardBalance < 0) fin.negative else fin.positive, m,
                            "naqd ${Money.short(s.cashBalance)} · karta ${Money.short(s.cardBalance)}", onClick = { nav.navigate(Routes.FINANCE) })
                    }
                    // Ombor kartasi faqat mahsulot qo'shilgandan keyin ko'rinadi (faqat qarz daftari ishlatuvchilarga xalaqit bermaydi)
                    if (DashCard.STOCK.name !in s.hidden && uz.qarzdaftar.pro.domain.Session.can(uz.qarzdaftar.pro.domain.model.Perm.PRODUCTS) && s.productCount > 0) add { m ->
                        StatCard("Ombor qiymati", Money.short(s.stockValue), Icons.Default.Warehouse, fin.warning, m,
                            if (s.lowStock > 0) "${s.lowStock} ta kam/tugagan" else "tannarxda", onClick = { nav.navigate(Routes.INVENTORY) })
                    }
                }
                cards.chunked(columns).forEach { row ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { card -> card(Modifier.weight(1f)) }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }

                if (DashCard.DUE_SOON.name !in s.hidden && s.dueSoon.isNotEmpty()) {
                    item { SectionTitle("Yaqinlashayotgan to'lovlar", action = { TextButton(onClick = { nav.navigate(Routes.CALENDAR) }) { Text("Hammasi") } }) }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column {
                                s.dueSoon.forEachIndexed { i, d ->
                                    Row(
                                        Modifier.fillMaxWidth().clickable { nav.navigate(Routes.debt(d.debt.id)) }.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Avatar(d.customerName, 38.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text((if (d.debt.direction == DebtDirection.TAKEN) "↩ " else "") + d.customerName, fontWeight = FontWeight.SemiBold)
                                            Text(d.nextDue?.let { Dates.human(it) } ?: "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(Money.format(d.remaining), fontWeight = FontWeight.Bold)
                                            StatusChip(d.status)
                                        }
                                    }
                                    if (i < s.dueSoon.lastIndex) HorizontalDivider()
                                }
                            }
                        }
                    }
                }

                if (DashCard.WEEK_CHART.name !in s.hidden && !s.isEmpty) {
                    item { SectionTitle("Qaytarilgan qarzlar — oxirgi 7 kun") }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Jami: ${Money.format(s.week.sumOf { it.value })}", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(10.dp))
                                BarChart(s.week, fin.positive)
                            }
                        }
                    }
                }
                if (DashCard.MONTH_CHART.name !in s.hidden && !s.isEmpty) {
                    item { SectionTitle("Qarzlar dinamikasi — 6 oy") }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Berilgan qarz", color = fin.negative, fontWeight = FontWeight.SemiBold)
                                BarChart(s.monthGiven, fin.negative, height = 110.dp)
                                Spacer(Modifier.height(14.dp))
                                Text("Qaytarilgan", color = fin.positive, fontWeight = FontWeight.SemiBold)
                                BarChart(s.monthCollected, fin.positive, height = 110.dp)
                            }
                        }
                    }
                }
                if (DashCard.TOP.name !in s.hidden && s.top.isNotEmpty()) {
                    item { SectionTitle("Eng katta qarzdorlar") }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column {
                                val max = s.top.maxOf { it.receivable }.coerceAtLeast(1)
                                s.top.forEach { c ->
                                    Column(Modifier.fillMaxWidth().clickable { nav.navigate(Routes.customer(c.customer.id)) }.padding(14.dp)) {
                                        Row {
                                            Text(c.customer.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                            Text(Money.format(c.receivable), fontWeight = FontWeight.Bold, color = if (c.overdue) fin.negative else MaterialTheme.colorScheme.onSurface)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                            Box(Modifier.fillMaxWidth(c.receivable.toFloat() / max).height(6.dp).clip(RoundedCornerShape(3.dp))
                                                .background(if (c.overdue) fin.negative else MaterialTheme.colorScheme.primary))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (configure) {
        var hidden by remember { mutableStateOf(s.hidden) }
        AlertDialog(
            onDismissRequest = { configure = false },
            title = { Text("Bosh sahifa kartochkalari") },
            text = {
                Column {
                    DashCard.entries.forEach { c ->
                        Row(Modifier.fillMaxWidth().clickable {
                            hidden = if (c.name in hidden) hidden - c.name else hidden + c.name
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = c.name !in hidden, onCheckedChange = { on -> hidden = if (on) hidden - c.name else hidden + c.name })
                            Text(c.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.setHidden(hidden); configure = false }) { Text("Saqlash") } },
            dismissButton = { TextButton(onClick = { configure = false }) { Text("Bekor") } },
        )
    }
}

@Composable
private fun HeaderCard(s: DashboardState) {
    val net = s.receivable - s.payable
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(Navy, NavyLight, Color(0xFF0277BD))))
            .padding(20.dp)
    ) {
        Column {
            Text("Sof qarz holati", color = Color.White.copy(alpha = 0.75f))
            Text(Money.format(net), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Sizga qarzdor", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Text(Money.format(s.receivable), color = Color(0xFFA5D6A7), fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Siz qarzdorsiz", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Text(Money.format(s.payable), color = Color(0xFFFFAB91), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Android 13+ da eslatmalar uchun bildirishnoma ruxsatini bir marta so'raydi. */
@Composable
private fun NotificationPermissionRequest() {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val prefs = context.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE)
        if (!granted && !prefs.getBoolean("asked_notif", false)) {
            prefs.edit().putBoolean("asked_notif", true).apply()
            launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
