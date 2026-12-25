package uz.qarzdaftar.pro.feature.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.InfoRow
import uz.qarzdaftar.pro.design.ReasonDialog
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.design.StatCard
import uz.qarzdaftar.pro.design.Text
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.usecase.CashLedger
import uz.qarzdaftar.pro.feature.sales.Period
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes

private enum class Dialog { INCOME, EXPENSE, TRANSFER, COUNT }

@Composable
fun FinanceScreen(nav: NavHostController) {
    val vm: FinanceViewModel = hiltViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    val fin = AppColors.finance
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var cancelling by remember { mutableStateOf<CashEntryEntity?>(null) }

    ScreenScaffold(
        "Kassa va moliya", onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate(Routes.PNL) }) { Icon(Icons.Default.Assessment, "Foyda-zarar") } },
    ) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val cash = st.balances[CashAccount.CASH] ?: 0
                        val card = st.balances[CashAccount.CARD] ?: 0
                        StatCard("Naqd", Money.short(cash), Icons.Default.Payments, if (cash < 0) fin.negative else fin.positive, Modifier.weight(1f))
                        StatCard("Karta", Money.short(card), Icons.Default.CreditCard, if (card < 0) fin.negative else fin.info, Modifier.weight(1f))
                    }
                }
                item { InfoRow("Jami pul", Money.format(st.total), if (st.total < 0) fin.negative else MaterialTheme.colorScheme.onSurface) }
                if (st.balances.values.any { it < 0 }) item {
                    Text(
                        "Qoldiq manfiy. Kassadagi haqiqiy pulni «Sanoq» orqali kiriting — farq avtomatik to'g'rilanadi.",
                        color = fin.warning, fontSize = 12.sp,
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { dialog = Dialog.INCOME }, Modifier.weight(1f)) {
                            Icon(Icons.Default.Add, null); Text(" Kirim")
                        }
                        Button(
                            onClick = { dialog = Dialog.EXPENSE }, Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = fin.negative),
                        ) { Icon(Icons.Default.Remove, null); Text(" Xarajat") }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { dialog = Dialog.TRANSFER }, Modifier.weight(1f)) { Icon(Icons.Default.SwapHoriz, null); Text(" O'tkazma") }
                        OutlinedButton(onClick = { dialog = Dialog.COUNT }, Modifier.weight(1f)) { Icon(Icons.Default.Calculate, null); Text(" Sanoq") }
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Period.entries.forEach { p -> FilterChip(period == p, { vm.period.value = p }, label = { Text(p.label) }) }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(account == null, { vm.account.value = null }, label = { Text("Hammasi") })
                        CashAccount.entries.forEach { a -> FilterChip(account == a, { vm.account.value = a }, label = { Text(a.label) }) }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            InfoRow("Kirim", "+" + Money.format(st.flow.totalIn), fin.positive)
                            st.flow.inflow.entries.sortedByDescending { it.value }.forEach { (c, v) -> InfoRow("   " + c.label, Money.format(v)) }
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            InfoRow("Chiqim", "−" + Money.format(st.flow.totalOut), fin.negative)
                            st.flow.outflow.entries.sortedByDescending { it.value }.forEach { (c, v) -> InfoRow("   " + c.label, Money.format(v)) }
                        }
                    }
                }
                if (!st.hasAny) item {
                    EmptyState(
                        Icons.Default.AccountBalanceWallet, "Kassa hali bo'sh",
                        "Savdo va qarz to'lovlari endi kassaga avtomatik yoziladi. Hozir qo'lingizdagi pulni «Sanoq» orqali kiriting — shundan boshlab hisob yuritiladi.",
                    )
                } else if (st.entries.isEmpty()) item {
                    Text("Bu davrda harakat yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                }
                items(st.entries, key = { it.id }) { e -> EntryRow(e) { if (!e.cancelled) cancelling = e } }
            }
        }
    }

    when (dialog) {
        Dialog.INCOME -> EntryDialog(CashDirection.IN, { dialog = null }) { a, c, amt, d, n, r -> vm.add(a, CashDirection.IN, c, amt, d, n, r); dialog = null }
        Dialog.EXPENSE -> EntryDialog(CashDirection.OUT, { dialog = null }) { a, c, amt, d, n, r -> vm.add(a, CashDirection.OUT, c, amt, d, n, r); dialog = null }
        Dialog.TRANSFER -> TransferDialog({ dialog = null }) { f, t, amt, d, n, r -> vm.transfer(f, t, amt, d, n, r); dialog = null }
        Dialog.COUNT -> CountDialog(st.balances, { dialog = null }) { a, amt, n, r -> vm.count(a, amt, n, r); dialog = null }
        null -> {}
    }
    cancelling?.let { e ->
        if (e.refType in CashLedger.MANUAL_REFS) {
            ReasonDialog(
                "Yozuvni bekor qilish", "${e.category.label}: ${Money.format(e.amount)}. Yozuv o'chirilmaydi, hisobdan chiqariladi.", "Bekor qilish",
                onConfirm = { vm.cancel(e.id, it); cancelling = null }, onDismiss = { cancelling = null },
            )
        } else {
            AlertDialog(
                onDismissRequest = { cancelling = null },
                title = { Text(e.category.label) },
                text = {
                    Text(
                        if (e.refType == CashLedger.REF_PAYMENT) "Bu yozuv qarz to'lovidan avtomatik yozilgan. Bekor qilish uchun qarz sahifasida to'lovni bekor qiling."
                        else "Bu yozuv savdodan avtomatik yozilgan. Pulni qaytarish uchun «Savdo tarixi»dan tovar qaytarishni bajaring."
                    )
                },
                confirmButton = { TextButton(onClick = { cancelling = null }) { Text("Tushunarli") } },
            )
        }
    }
}

@Composable
private fun EntryRow(e: CashEntryEntity, onClick: () -> Unit) {
    val fin = AppColors.finance
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.category.label + if (e.note.isNotBlank()) " · ${e.note}" else "", fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text(
                    "${Dates.formatDayTime(e.date)} · ${e.account.label}" + if (e.cancelled) " · bekor qilingan" else "",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                (if (e.direction == CashDirection.IN) "+" else "−") + Money.format(e.amount, false),
                color = when {
                    e.cancelled -> MaterialTheme.colorScheme.onSurfaceVariant
                    e.direction == CashDirection.IN -> fin.positive
                    else -> fin.negative
                },
                fontWeight = FontWeight.Bold,
                textDecoration = if (e.cancelled) TextDecoration.LineThrough else null,
            )
        }
    }
}

@Composable
private fun AccountChips(value: CashAccount, onChange: (CashAccount) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CashAccount.entries.forEach { a -> FilterChip(value == a, { onChange(a) }, label = { Text(a.label) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryDialog(
    direction: CashDirection,
    onDismiss: () -> Unit,
    onSave: (CashAccount, CashCategory, Long, Long, String, String) -> Unit,
) {
    val requestId = remember { newRequestId() }
    val cats = CashCategory.entries.filter { if (direction == CashDirection.IN) it.manualIn else it.manualOut }
    var account by remember { mutableStateOf(CashAccount.CASH) }
    var cat by remember { mutableStateOf(cats.first()) }
    var amountText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Dates.now()) }
    var note by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (direction == CashDirection.IN) "Kirim" else "Xarajat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountChips(account) { account = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cats.forEach { c -> FilterChip(cat == c, { cat = c }, label = { Text(c.label) }) }
                }
                if (cat == CashCategory.GOODS) Text("Tovar xaridi foyda-zararga kirmaydi: u sotilganda tannarx sifatida hisoblanadi.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (cat == CashCategory.OWNER_DRAW) Text("Egasi olgan pul xarajat emas — foydani kamaytirmaydi, faqat kassadan chiqadi.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AmountField(amountText, { amountText = it })
                DateField("Sana", date, { if (it != null) date = it })
                OutlinedTextField(note, { note = it }, label = { Text("Izoh (ixtiyoriy)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !sent && amount != null && amount > 0, onClick = { sent = true; onSave(account, cat, amount!!, date, note, requestId) }) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
private fun TransferDialog(onDismiss: () -> Unit, onSave: (CashAccount, CashAccount, Long, Long, String, String) -> Unit) {
    val requestId = remember { newRequestId() }
    var from by remember { mutableStateOf(CashAccount.CASH) }
    var amountText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Dates.now()) }
    var note by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    val to = CashAccount.entries.first { it != from }
    val amount = Money.parse(amountText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("O'tkazma") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Qayerdan:")
                AccountChips(from) { from = it }
                Text("Qayerga: ${to.label}", fontWeight = FontWeight.SemiBold)
                AmountField(amountText, { amountText = it })
                DateField("Sana", date, { if (it != null) date = it })
                OutlinedTextField(note, { note = it }, label = { Text("Izoh (ixtiyoriy)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !sent && amount != null && amount > 0, onClick = { sent = true; onSave(from, to, amount!!, date, note, requestId) }) { Text("O'tkazish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
private fun CountDialog(balances: Map<CashAccount, Long>, onDismiss: () -> Unit, onSave: (CashAccount, Long, String, String) -> Unit) {
    val requestId = remember { newRequestId() }
    var account by remember { mutableStateOf(CashAccount.CASH) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    val counted = Money.parse(amountText)
    val balance = balances[account] ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kassa sanog'i") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountChips(account) { account = it }
                Text("Hisobda: ${Money.format(balance)}")
                AmountField(amountText, { amountText = it }, label = "Sanalgan pul (so'm)")
                if (counted != null) {
                    val d = counted - balance
                    Text(
                        when {
                            d == 0L -> "Farq yo'q"
                            d > 0 -> "Ortiqcha: ${Money.format(d)}"
                            else -> "Kamomad: ${Money.format(-d)}"
                        },
                        color = if (d < 0) AppColors.finance.negative else AppColors.finance.positive, fontWeight = FontWeight.SemiBold,
                    )
                }
                OutlinedTextField(note, { note = it }, label = { Text("Izoh (ixtiyoriy)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !sent && counted != null, onClick = { sent = true; onSave(account, counted!!, note, requestId) }) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
fun ProfitLossScreen(nav: NavHostController) {
    val vm: ProfitLossViewModel = hiltViewModel()
    val pl by vm.state.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val fin = AppColors.finance
    ScreenScaffold("Foyda va zarar", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Period.entries.forEach { p -> FilterChip(period == p, { vm.period.value = p }, label = { Text(p.label) }) }
                }
                StatCard(
                    "Sof foyda", Money.format(pl.netProfit), Icons.Default.Assessment, if (pl.netProfit < 0) fin.negative else fin.positive,
                    Modifier.fillMaxWidth(), if (pl.costKnown) "${pl.checks} ta chek" else "ba'zi tovarlar tannarxi noma'lum",
                )
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        InfoRow("Savdo", Money.format(pl.sales))
                        if (pl.returns > 0) InfoRow("Qaytarilgan", "−" + Money.format(pl.returns), fin.negative)
                        InfoRow("Tovar tannarxi", "−" + Money.format(pl.cogs), fin.negative)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        InfoRow("Yalpi foyda", Money.format(pl.grossProfit), if (pl.grossProfit < 0) fin.negative else fin.positive)
                        if (pl.otherIncome != 0L) InfoRow("Boshqa daromad", "+" + Money.format(pl.otherIncome), fin.positive)
                        if (pl.cashDifference != 0L) InfoRow(
                            "Kassa farqi", (if (pl.cashDifference > 0) "+" else "−") + Money.format(kotlin.math.abs(pl.cashDifference)),
                            if (pl.cashDifference < 0) fin.negative else fin.positive,
                        )
                        pl.expenses.entries.sortedByDescending { it.value }.forEach { (c, v) -> InfoRow(c.label, "−" + Money.format(v), fin.negative) }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        InfoRow("Sof foyda", Money.format(pl.netProfit), if (pl.netProfit < 0) fin.negative else fin.positive)
                    }
                }
                SectionTitle("Qanday hisoblanadi")
                Text(
                    "Savdo — nasiya qismi bilan birga (sotilgan payt). Tovar tannarxi — sotilgan tovarning kirim narxi. " +
                        "Xarajatlar — kassadan qo'lda yozilgan ijara, maosh va boshqalar. Tovar xaridi, o'tkazma va egasi olgan pul foydaga ta'sir qilmaydi.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
