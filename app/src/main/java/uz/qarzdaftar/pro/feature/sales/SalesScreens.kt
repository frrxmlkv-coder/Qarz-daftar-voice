package uz.qarzdaftar.pro.feature.sales

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.ReceiptPdf
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.database.SaleItemEntity
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.InfoRow
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.StatCard
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun SalesHistoryScreen(nav: NavHostController) {
    val vm: SalesHistoryViewModel = hiltViewModel()
    val sales by vm.sales.collectAsStateWithLifecycle()
    val st by vm.stats.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val fin = AppColors.finance
    ScreenScaffold("Savdo tarixi", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Period.entries.forEach { p -> FilterChip(period == p, { vm.period.value = p }, label = { Text(p.label) }) }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Sof savdo", Money.short(st.net), Icons.AutoMirrored.Filled.ReceiptLong, fin.info, Modifier.weight(1f), "${st.count} ta chek")
                        StatCard(
                            "Foyda", Money.short(st.profit), Icons.AutoMirrored.Filled.ReceiptLong, fin.positive, Modifier.weight(1f),
                            if (st.profitKnown) "tannarx bo'yicha" else "ba'zi tannarxlar noma'lum",
                        )
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            InfoRow("Naqd", Money.format(st.cash))
                            InfoRow("Karta", Money.format(st.card))
                            InfoRow("Nasiya", Money.format(st.debt), fin.warning)
                            if (st.returns > 0) InfoRow("Qaytarilgan", "−" + Money.format(st.returns), fin.negative)
                        }
                    }
                }
                val bySeller = sales.groupBy { it.sale.staffName }
                if (bySeller.keys.any { it.isNotBlank() }) item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text("Sotuvchilar bo'yicha", fontWeight = FontWeight.SemiBold)
                            bySeller.entries.sortedByDescending { e -> e.value.sumOf { it.netTotal } }.forEach { (name, list) ->
                                InfoRow("${name.ifBlank { "Egasi" }} (${list.size})", Money.format(list.sumOf { it.netTotal }))
                            }
                        }
                    }
                }
                if (sales.isEmpty()) item { EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "Savdo yo'q", "Bu davrda savdo qilinmagan.") }
                items(sales, key = { it.sale.id }) { s ->
                    Card(
                        Modifier.fillMaxWidth().clickable { nav.navigate(Routes.sale(s.sale.id)) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Chek №${s.sale.receiptNo}" + (s.customerName?.let { " · $it" } ?: ""), fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${Dates.formatDayTime(s.sale.createdAt)} · ${s.itemsCount} ta mahsulot" +
                                        (if (s.sale.staffName.isNotBlank()) " · ${s.sale.staffName}" else "") +
                                        (if (s.sale.debtAmount > 0) " · nasiya ${Money.format(s.sale.debtAmount, false)}" else ""),
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Money.format(s.netTotal), fontWeight = FontWeight.Bold)
                                if (s.returnedAmount > 0) Text("qaytarish −${Money.format(s.returnedAmount, false)}", fontSize = 11.sp, color = fin.negative)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SaleDetailScreen(nav: NavHostController) {
    val vm: SaleDetailViewModel = hiltViewModel()
    val s by vm.summary.collectAsStateWithLifecycle()
    val shop by vm.shopName.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val fin = AppColors.finance
    var returning by remember { mutableStateOf<SaleItemEntity?>(null) }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    val smsDraft by vm.smsDraft.collectAsStateWithLifecycle()
    // Yangi nasiya savdodan keyin SMS darhol taklif qilinadi
    LaunchedEffect(s?.sale?.id) { if (vm.justCreated && s != null) vm.prepareSms(auto = true) }
    val canReturn = uz.qarzdaftar.pro.domain.Session.can(uz.qarzdaftar.pro.domain.model.Perm.RETURN)

    val sum = s
    ScreenScaffold(
        sum?.let { "Chek №${it.sale.receiptNo}" } ?: "Chek",
        onBack = { nav.popBackStack() },
        actions = {
            if (sum?.sale?.customerId != null) IconButton(onClick = { vm.prepareSms() }) { Icon(Icons.Default.Sms, "SMS") }
            if (sum != null) IconButton(onClick = {
                runCatching { ReceiptPdf.share(context, ReceiptPdf.create(context, sum, shop)) }
            }) { Icon(Icons.Default.PictureAsPdf, "PDF ulashish") }
        },
    ) { padding ->
        if (sum == null) return@ScreenScaffold
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    // Chek ko'rinishi
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(18.dp)) {
                            Text(shop.ifBlank { "Qarz Daftar Pro" }, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                            Text("Chek №${sum.sale.receiptNo} · ${Dates.formatDayTime(sum.sale.createdAt)}", Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp)); HorizontalDivider(); Spacer(Modifier.height(6.dp))
                            sum.items.forEach { i ->
                                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(i.name, fontWeight = FontWeight.SemiBold)
                                        Text("${SaleMath.formatQty(i.qtyMilli, i.unit)} × ${Money.format(i.price, false)}" +
                                            (if (i.returnedMilli > 0) " · qaytarilgan ${SaleMath.formatQty(i.returnedMilli)}" else ""),
                                            fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(Money.format(i.lineTotal, false), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                                    if (canReturn && i.returnedMilli < i.qtyMilli) IconButton(onClick = { returning = i }) { Icon(Icons.Default.Undo, "Qaytarish") }
                                }
                            }
                            HorizontalDivider(); Spacer(Modifier.height(6.dp))
                            if (sum.sale.discount > 0) {
                                InfoRow("Jami", Money.format(sum.sale.subtotal))
                                InfoRow("Chegirma", "−" + Money.format(sum.sale.discount), fin.negative)
                            }
                            Row { Text("TO'LOV", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(Money.format(sum.sale.total), fontWeight = FontWeight.Bold, fontSize = 20.sp) }
                            if (sum.sale.paidCash > 0) InfoRow("Naqd", Money.format(sum.sale.paidCash))
                            if (sum.sale.paidCard > 0) InfoRow("Karta", Money.format(sum.sale.paidCard))
                            if (sum.sale.debtAmount > 0) InfoRow("Nasiya", Money.format(sum.sale.debtAmount), fin.warning)
                            sum.customerName?.let { InfoRow("Mijoz", it) }
                            if (sum.returns.isNotEmpty()) {
                                HorizontalDivider()
                                sum.returns.forEach { r ->
                                    InfoRow("Qaytarildi ${SaleMath.formatQty(r.qtyMilli)} (${r.refundMode.label.lowercase()})", "−" + Money.format(r.amount), fin.negative)
                                }
                                InfoRow("Sof summa", Money.format(sum.netTotal))
                            }
                            if (sum.sale.costKnown) InfoRow("Foyda", Money.format(sum.profit), fin.positive)
                            if (sum.sale.note.isNotBlank()) Text(sum.sale.note, fontSize = 13.sp)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { runCatching { ReceiptPdf.share(context, ReceiptPdf.create(context, sum, shop)) } }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PictureAsPdf, null); Text("  Chek PDF")
                        }
                        sum.sale.customerId?.let { cid -> OutlinedButton(onClick = { nav.navigate(Routes.customer(cid)) }, modifier = Modifier.weight(1f)) { Text("Mijoz") } }
                        sum.sale.debtId?.let { did -> OutlinedButton(onClick = { nav.navigate(Routes.debt(did)) }, modifier = Modifier.weight(1f)) { Text("Nasiya") } }
                    }
                }
                item { Text("Mahsulotni qaytarish uchun qator yonidagi ↶ tugmasini bosing.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }

    val item = returning
    if (item != null && sum != null) {
        val requestId = remember(item.id) { newRequestId() }
        var qty by remember(item.id) { mutableStateOf(SaleMath.formatQty(item.qtyMilli - item.returnedMilli)) }
        var mode by remember(item.id) { mutableStateOf(if (sum.sale.debtId != null) RefundMode.DEBT else RefundMode.CASH) }
        val q = SaleMath.parseQty(qty, item.unit)
        val amount = q?.let { SaleMath.refundAmount(item.lineTotal, item.qtyMilli, it, sum.sale.subtotal, sum.sale.discount) }
        AlertDialog(
            onDismissRequest = { returning = null },
            title = { Text("Qaytarish: ${item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qty, { qty = it }, label = { Text("Miqdor (ko'pi bilan ${SaleMath.formatQty(item.qtyMilli - item.returnedMilli)})") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    if (amount != null) Text("Qaytariladigan summa: ${Money.format(amount)}", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(mode == RefundMode.CASH, { mode = RefundMode.CASH }, label = { Text("Naqd qaytarish") })
                        if (sum.sale.debtId != null) FilterChip(mode == RefundMode.DEBT, { mode = RefundMode.DEBT }, label = { Text("Nasiyadan ayirish") })
                    }
                    Text("Tovar omborga qaytadi.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(enabled = q != null && q <= item.qtyMilli - item.returnedMilli, onClick = {
                    vm.doReturn(item.id, q!!, mode, "", requestId); returning = null
                }) { Text("Qaytarish", color = fin.negative) }
            },
            dismissButton = { TextButton(onClick = { returning = null }) { Text("Bekor") } },
        )
    }
    smsDraft?.let { d -> uz.qarzdaftar.pro.feature.sms.SmsDraftDialog(d, onSent = { vm.smsSent(it) }, onDismiss = { vm.dismissSms() }, onSendDirect = { vm.smsSendDirect(it) }) }
}
