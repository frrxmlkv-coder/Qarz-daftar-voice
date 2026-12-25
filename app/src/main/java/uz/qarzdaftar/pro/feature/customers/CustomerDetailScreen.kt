package uz.qarzdaftar.pro.feature.customers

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import uz.qarzdaftar.pro.design.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import uz.qarzdaftar.pro.design.ConfirmDialog
import uz.qarzdaftar.pro.design.InfoRow
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.SmsType
import uz.qarzdaftar.pro.feature.debts.DebtRow
import uz.qarzdaftar.pro.feature.debts.PaymentDialog
import uz.qarzdaftar.pro.feature.sms.SmsDraftDialog
import uz.qarzdaftar.pro.feature.sms.dial
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun CustomerDetailScreen(nav: NavHostController) {
    val vm: CustomerDetailViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val smsDraft by vm.smsDraft.collectAsStateWithLifecycle()
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val fin = AppColors.finance

    var menu by remember { mutableStateOf(false) }
    var smsMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var payDirection by remember { mutableStateOf<DebtDirection?>(null) }
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(deleted) { if (deleted) nav.popBackStack() }

    val sum = s.summary
    ScreenScaffold(
        title = sum?.customer?.name ?: "Mijoz",
        onBack = { nav.popBackStack() },
        actions = {
            if (sum != null) {
                if (sum.customer.phone.isNotBlank()) {
                    IconButton(onClick = { dial(context, sum.customer.phone) }) { Icon(Icons.Default.Call, "Qo'ng'iroq") }
                    Box {
                        IconButton(onClick = { smsMenu = true }) { Icon(Icons.Default.Sms, "SMS") }
                        DropdownMenu(smsMenu, { smsMenu = false }) {
                            listOf(SmsType.DEBT_CREATED, SmsType.DUE_SOON, SmsType.OVERDUE, SmsType.DEBT_CLOSED).forEach { t ->
                                DropdownMenuItem(text = { Text(t.label) }, onClick = { smsMenu = false; vm.prepareSms(t) })
                            }
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menyu") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Akt-sverka (PDF)") }, leadingIcon = { Icon(Icons.Default.PictureAsPdf, null) },
                            onClick = { menu = false; vm.exportStatement(uz.qarzdaftar.pro.feature.reports.ExportFormat.PDF) })
                        DropdownMenuItem(text = { Text("Akt-sverka (Excel)") }, leadingIcon = { Icon(Icons.Default.TableChart, null) },
                            onClick = { menu = false; vm.exportStatement(uz.qarzdaftar.pro.feature.reports.ExportFormat.XLSX) })
                        DropdownMenuItem(text = { Text("Tahrirlash") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { menu = false; nav.navigate(Routes.customerEdit(vm.id)) })
                        if (sum.customer.archived) DropdownMenuItem(text = { Text("Arxivdan chiqarish") }, leadingIcon = { Icon(Icons.Default.Unarchive, null) },
                            onClick = { menu = false; vm.setArchived(false) })
                        else DropdownMenuItem(text = { Text("Arxivlash") }, leadingIcon = { Icon(Icons.Default.Archive, null) },
                            onClick = { menu = false; vm.setArchived(true) })
                        DropdownMenuItem(text = { Text("O'chirish") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                            onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        },
    ) { padding ->
        if (sum == null) return@ScreenScaffold
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(sum.customer.name, 56.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(sum.customer.name, style = MaterialTheme.typography.titleLarge)
                                    listOfNotNull(
                                        sum.customer.phone.ifBlank { null }, sum.customer.phone2.ifBlank { null },
                                        s.groupName?.let { "Guruh: $it" }, if (sum.customer.archived) "Arxivda" else null,
                                    ).forEach { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                            if (sum.customer.address.isNotBlank()) Text("📍 ${sum.customer.address}", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            if (sum.customer.note.isNotBlank()) Text(sum.customer.note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(6.dp))
                            InfoRow("Jami berilgan qarz", Money.format(sum.totalGiven))
                            InfoRow("To'langan", Money.format(sum.totalPaid), fin.positive)
                            InfoRow("Qolgan qarz (sizga)", Money.format(sum.receivable), if (sum.receivable > 0) fin.negative else fin.positive)
                            if (sum.payable > 0) InfoRow("Siz unga qarzdorsiz", Money.format(sum.payable), fin.warning)
                            sum.nextDue?.let { InfoRow("Eng yaqin muddat", Dates.formatDay(it), if (sum.overdue) fin.negative else MaterialTheme.colorScheme.onSurface) }
                            sum.lastActivity?.let { InfoRow("Oxirgi operatsiya", Dates.formatDayTime(it)) }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { nav.navigate(Routes.newDebt(vm.id, "GIVEN")) }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = fin.negative),
                        ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Qarz berish") }
                        Button(
                            onClick = { payDirection = DebtDirection.GIVEN }, modifier = Modifier.weight(1f), enabled = sum.receivable > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = fin.positive),
                        ) { Icon(Icons.Default.Payments, null); Spacer(Modifier.width(4.dp)); Text("To'lov olish") }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { nav.navigate(Routes.newDebt(vm.id, "TAKEN")) }, modifier = Modifier.weight(1f)) { Text("Undan qarz oldim") }
                        FilledTonalButton(onClick = { payDirection = DebtDirection.TAKEN }, modifier = Modifier.weight(1f), enabled = sum.payable > 0) { Text("Qarzimni qaytardim") }
                    }
                }
                item { uz.qarzdaftar.pro.feature.attachments.AttachmentsSection(uz.qarzdaftar.pro.feature.attachments.Attachments.CUSTOMER, vm.id) }
                item {
                    TabRow(selectedTabIndex = tab) {
                        Tab(tab == 0, { tab = 0 }, text = { Text("Ochiq (${s.debts.count { it.isOpen }})") })
                        Tab(tab == 1, { tab = 1 }, text = { Text("Yopilgan") })
                        Tab(tab == 2, { tab = 2 }, text = { Text("Tarix") })
                        Tab(tab == 3, { tab = 3 }, text = { Text("Xaridlar") })
                    }
                }
                when (tab) {
                    0, 1 -> {
                        val list = s.debts.filter { if (tab == 0) it.isOpen else !it.isOpen }
                        if (list.isEmpty()) item { Text(if (tab == 0) "Ochiq qarz yo'q" else "Yopilgan qarz yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
                        items(list, key = { it.debt.id }) { d -> DebtRow(d, showName = false) { nav.navigate(Routes.debt(d.debt.id)) } }
                    }
                    3 -> {
                        if (purchases.isEmpty()) item {
                            Text("Bu mijoz nomiga savdo yo'q. Savdo oynasida mijozni tanlang.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                        } else item {
                            val month = Dates.startOfDay(Dates.today().minusDays(29))
                            val total = purchases.sumOf { it.netTotal }
                            Column(Modifier.padding(vertical = 6.dp)) {
                                InfoRow("Jami xarid", Money.format(total))
                                InfoRow("30 kunda", Money.format(purchases.filter { it.sale.createdAt >= month }.sumOf { it.netTotal }))
                                InfoRow("Cheklar", purchases.size.toString())
                                InfoRow("O'rtacha chek", Money.format(total / purchases.size))
                                InfoRow("Oxirgi xarid", Dates.formatDayTime(purchases.maxOf { it.sale.createdAt }))
                            }
                        }
                        items(purchases.take(50), key = { "p" + it.sale.id }) { p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { nav.navigate(Routes.sale(p.sale.id)) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Chek №${p.sale.receiptNo}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${Dates.formatDayTime(p.sale.createdAt)} · ${p.itemsCount} ta mahsulot" +
                                            (if (p.sale.debtAmount > 0) " · nasiya ${Money.format(p.sale.debtAmount, false)}" else ""),
                                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(Money.format(p.netTotal, false), fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider()
                        }
                    }
                    else -> {
                        if (history.isEmpty()) item { Text("Yozuv yo'q", modifier = Modifier.padding(8.dp)) }
                        items(history, key = { it.id }) { h ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(h.details, fontSize = 14.sp)
                                Text("${Dates.formatDayTime(h.createdAt)} · ${h.action}" + (if (h.actor.isNotBlank()) " · ${h.actor}" else ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    payDirection?.let { dir ->
        val remaining: Long = if (dir == DebtDirection.GIVEN) sum?.receivable ?: 0L else sum?.payable ?: 0L
        PaymentDialog(
            title = if (dir == DebtDirection.GIVEN) "To'lov qabul qilish" else "Qarzimni qaytarish",
            remaining = remaining,
            onConfirm = { amount, date, note, req, acc ->
                vm.receivePayment(dir, amount, date, note, req, acc) {}
                payDirection = null
            },
            onDismiss = { payDirection = null },
        )
    }
    smsDraft?.let { d -> SmsDraftDialog(d, onSent = { vm.smsSent(it) }, onDismiss = { vm.dismissSms() }, onSendDirect = { vm.smsSendDirect(it) }) }
    if (confirmDelete) {
        ConfirmDialog(
            "Mijozni o'chirasizmi?",
            "Faqat ochiq qarzi bo'lmagan mijozni o'chirish mumkin. Yozuvlar saqlanadi, «Arxiv» bo'limidan tiklash mumkin.",
            "O'chirish", onConfirm = { confirmDelete = false; vm.deleteCustomer() }, onDismiss = { confirmDelete = false },
        )
    }
}
