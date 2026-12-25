package uz.qarzdaftar.pro.feature.debts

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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.design.InfoRow
import uz.qarzdaftar.pro.design.ReasonDialog
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.design.StatusChip
import uz.qarzdaftar.pro.design.statusColor
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.domain.model.SmsType
import uz.qarzdaftar.pro.feature.sms.SmsDraftDialog
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun DebtDetailScreen(nav: NavHostController) {
    val vm: DebtDetailViewModel = hiltViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val smsDraft by vm.smsDraft.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val fin = AppColors.finance

    var menu by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var reversing by remember { mutableStateOf<DebtPaymentEntity?>(null) }
    var askedSms by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    // Yangi qarz yaratilgandan keyin SMS taklifi (mijozda telefon bo'lsa va SMS yoqilgan bo'lsa)
    LaunchedEffect(st != null) {
        val s = st
        if (vm.justCreated && !askedSms && s != null && s.debt.direction == DebtDirection.GIVEN) {
            askedSms = true
            vm.prepareSms(SmsType.DEBT_CREATED, auto = true)
        }
    }

    val s = st
    ScreenScaffold(
        title = s?.let { (if (it.debt.direction == DebtDirection.GIVEN) "Qarz: " else "Olingan: ") + it.customerName } ?: "Qarz",
        onBack = { nav.popBackStack() },
        actions = {
            if (s != null) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menyu") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Mijoz profili") }, leadingIcon = { Icon(Icons.Default.Person, null) },
                        onClick = { menu = false; nav.navigate(Routes.customer(s.debt.customerId)) })
                    if (s.isOpen) {
                        DropdownMenuItem(text = { Text("Muddat va izohni o'zgartirish") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { menu = false; editing = true })
                        if (s.debt.direction == DebtDirection.GIVEN) DropdownMenuItem(text = { Text("SMS eslatma") }, leadingIcon = { Icon(Icons.Default.Sms, null) },
                            onClick = { menu = false; vm.prepareSms(if (s.status == uz.qarzdaftar.pro.domain.model.DebtStatus.OVERDUE) SmsType.OVERDUE else SmsType.DUE_SOON) })
                        DropdownMenuItem(text = { Text("Qarzni bekor qilish") }, leadingIcon = { Icon(Icons.Default.Block, null) },
                            onClick = { menu = false; cancelling = true })
                    }
                }
            }
        },
    ) { padding ->
        if (s == null) return@ScreenScaffold
        val total = s.debt.principal + s.interestAccrued
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (s.debt.direction == DebtDirection.GIVEN) "Qolgan qarz" else "Men to'lashim kerak",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                StatusChip(s.status)
                            }
                            Text(
                                Money.format(s.remaining), fontSize = 32.sp, fontWeight = FontWeight.Bold,
                                color = if (s.isOpen) (if (s.debt.direction == DebtDirection.GIVEN) fin.negative else fin.warning) else fin.positive,
                            )
                            Spacer(Modifier.height(8.dp))
                            if (total > 0) LinearProgressIndicator(
                                progress = { (s.paidTotal.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(), color = statusColor(s.status),
                            )
                            Spacer(Modifier.height(8.dp))
                            InfoRow("Asosiy qarz", Money.format(s.debt.principal))
                            if (s.debt.interestType != InterestType.NONE) {
                                InfoRow("${s.debt.interestType.label} (${DebtCalculator.formatRate(s.debt.interestRateBp)})", "+${Money.format(s.interestAccrued)}")
                                InfoRow("Foizdan to'langan", Money.format(s.interestPaid))
                                InfoRow("Asosiy qarzdan to'langan", Money.format(s.principalPaid))
                                InfoRow("Qolgan: asosiy / foiz", "${Money.format(s.principalRemaining, false)} / ${Money.format(s.interestRemaining, false)}")
                            }
                            InfoRow("Jami to'langan", Money.format(s.paidTotal), fin.positive)
                            InfoRow("Sana", Dates.formatDay(s.debt.date))
                            if (s.installments.isNotEmpty() && s.nextDue != null) InfoRow("Keyingi to'lov", "${Dates.formatDay(s.nextDue)} · ${Money.format(s.installments.firstOrNull { it.status != uz.qarzdaftar.pro.domain.model.InstallmentStatus.PAID }?.left ?: s.remaining)}",
                                if (s.status == uz.qarzdaftar.pro.domain.model.DebtStatus.OVERDUE) fin.negative else MaterialTheme.colorScheme.onSurface)
                            InfoRow(if (s.installments.isNotEmpty()) "Oxirgi muddat" else "Qaytarish muddati", s.debt.dueDate?.let { "${Dates.formatDay(it)} (${Dates.human(it)})" } ?: "belgilanmagan",
                                if (s.status == uz.qarzdaftar.pro.domain.model.DebtStatus.OVERDUE) fin.negative else MaterialTheme.colorScheme.onSurface)
                            InfoRow("Manba", if (s.debt.source == "voice") "Ovozli buyruq" else "Qo'lda")
                            if (s.debt.note.isNotBlank()) Text(s.debt.note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                            if (s.debt.cancelled) Text("Bekor qilingan: ${s.debt.cancelReason}", color = fin.negative, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                if (s.isOpen) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { paying = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Payments, null); Spacer(Modifier.width(6.dp))
                            Text(if (s.debt.direction == DebtDirection.GIVEN) "To'lov qabul qilish" else "To'lov qilish")
                        }
                        if (s.debt.direction == DebtDirection.GIVEN) OutlinedButton(onClick = {
                            vm.prepareSms(if (s.status == uz.qarzdaftar.pro.domain.model.DebtStatus.OVERDUE) SmsType.OVERDUE else SmsType.DUE_SOON)
                        }) { Icon(Icons.Default.Sms, "SMS") }
                    }
                }
                if (s.installments.isNotEmpty()) {
                    item {
                        SectionTitle("Bo'lib to'lash jadvali (${s.installments.count { it.status == uz.qarzdaftar.pro.domain.model.InstallmentStatus.PAID }}/${s.installments.size})")
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(vertical = 4.dp)) {
                                s.installments.forEach { i ->
                                    val c = when (i.status) {
                                        uz.qarzdaftar.pro.domain.model.InstallmentStatus.PAID -> fin.positive
                                        uz.qarzdaftar.pro.domain.model.InstallmentStatus.OVERDUE -> fin.negative
                                        uz.qarzdaftar.pro.domain.model.InstallmentStatus.PARTIAL -> fin.warning
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${i.seq}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(Dates.formatDay(i.dueDate) + " (${Dates.human(i.dueDate)})", fontSize = 13.sp)
                                            Text(i.status.label + if (i.status == uz.qarzdaftar.pro.domain.model.InstallmentStatus.PARTIAL) " · to'langan ${Money.format(i.paid, false)}" else "",
                                                fontSize = 12.sp, color = c, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text(Money.format(i.amount), fontWeight = FontWeight.SemiBold,
                                            textDecoration = if (i.status == uz.qarzdaftar.pro.domain.model.InstallmentStatus.PAID) TextDecoration.LineThrough else null)
                                    }
                                }
                                if (s.overdueAmount > 0) Text("Kechikkan bo'laklar: ${Money.format(s.overdueAmount)}", color = fin.negative,
                                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }
                }
                item { uz.qarzdaftar.pro.feature.attachments.AttachmentsSection(uz.qarzdaftar.pro.feature.attachments.Attachments.DEBT, s.debt.id) }
                item { SectionTitle("To'lovlar (${s.payments.count { !it.reversed }})") }
                if (s.payments.isEmpty()) item { Text("Hali to'lov yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(s.payments, key = { it.id }) { p ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    Money.format(p.amount), fontWeight = FontWeight.Bold,
                                    color = if (p.reversed) MaterialTheme.colorScheme.onSurfaceVariant else fin.positive,
                                    textDecoration = if (p.reversed) TextDecoration.LineThrough else null,
                                )
                                Text(Dates.formatDay(p.date) + if (p.source == "voice") " · ovozli" else "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (p.note.isNotBlank()) Text(p.note, fontSize = 12.sp, maxLines = 2)
                                if (p.reversed) Text("Bekor qilingan: ${p.reverseReason}", fontSize = 12.sp, color = fin.negative)
                            }
                            if (!p.reversed && !s.debt.cancelled) IconButton(onClick = { reversing = p }) { Icon(Icons.Default.Undo, "To'lovni bekor qilish") }
                        }
                    }
                }
                if (history.isNotEmpty()) {
                    item { SectionTitle("O'zgarishlar tarixi (audit)") }
                    items(history, key = { "h${it.id}" }) { h ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(h.details, fontSize = 13.sp)
                            Text(Dates.formatDayTime(h.createdAt) + (if (h.actor.isNotBlank()) " · ${h.actor}" else ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (paying && s != null) {
        PaymentDialog(
            title = if (s.debt.direction == DebtDirection.GIVEN) "To'lov qabul qilish" else "To'lov qilish",
            remaining = s.remaining,
            onConfirm = { amount, date, note, req, acc -> vm.pay(amount, date, note, req, acc); paying = false },
            onDismiss = { paying = false },
        )
    }
    if (cancelling) {
        ReasonDialog(
            "Qarzni bekor qilasizmi?",
            "Qarz o'chirilmaydi — «bekor qilingan» deb belgilanadi va hisob-kitobdan chiqariladi. Audit jurnalida saqlanadi.",
            "Bekor qilish", onConfirm = { vm.cancelDebt(it); cancelling = false }, onDismiss = { cancelling = false },
        )
    }
    reversing?.let { p ->
        ReasonDialog(
            "To'lovni bekor qilasizmi?",
            "${Money.format(p.amount)} to'lov bekor qilinadi va qoldiq qayta hisoblanadi.",
            "Bekor qilish", onConfirm = { vm.reversePayment(p.id, it); reversing = null }, onDismiss = { reversing = null },
        )
    }
    if (editing && s != null) {
        var due by remember { mutableStateOf(s.debt.dueDate) }
        var note by remember { mutableStateOf(s.debt.note) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Muddat va izoh") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.installments.isEmpty()) DateField("Qaytarish muddati", due, { due = it }, allowClear = true)
                    else Text("Bo'lib to'lash jadvali bor — muddatlar jadval bo'yicha.", fontSize = 12.sp)
                    OutlinedTextField(note, { note = it }, label = { Text("Izoh") }, modifier = Modifier.fillMaxWidth())
                    Text("Summani o'zgartirib bo'lmaydi: noto'g'ri qarzni bekor qilib, yangisini yozing.", fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { vm.editTerms(due, note); editing = false }) { Text("Saqlash") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Bekor") } },
        )
    }
    smsDraft?.let { d -> SmsDraftDialog(d, onSent = { vm.smsSent(it) }, onDismiss = { vm.dismissSms() }, onSendDirect = { vm.smsSendDirect(it) }) }
}
