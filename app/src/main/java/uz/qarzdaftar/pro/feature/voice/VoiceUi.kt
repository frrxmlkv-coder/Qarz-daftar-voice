package uz.qarzdaftar.pro.feature.voice

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import uz.qarzdaftar.pro.design.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.voice.VoiceIntent

/** Ovozli buyruq oynasi – ilovaning istalgan joyidan ochiladi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheetHost(vm: VoiceViewModel, nav: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val startReq by vm.startRequest.collectAsStateWithLifecycle()

    val systemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val list = res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS).orEmpty()
        if (res.resultCode == Activity.RESULT_OK) vm.onSystemResults(list) else vm.stop()
    }
    val systemReq by vm.systemRequest.collectAsStateWithLifecycle()
    LaunchedEffect(systemReq) {
        if (systemReq == 0) return@LaunchedEffect
        try { systemLauncher.launch(vm.systemIntent()) } catch (e: android.content.ActivityNotFoundException) { vm.systemUnavailable() }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.beginListening() else vm.permissionDenied()
    }

    LaunchedEffect(startReq) {
        if (startReq == 0) return@LaunchedEffect
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.beginListening()
        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    if (ui is VoiceUi.Hidden) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { vm.stop() }, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)
                .navigationBarsPadding().imePadding(),
        ) {
            when (val s = ui) {
                is VoiceUi.Listening -> ListeningView(s, onStop = { vm.stop() })
                is VoiceUi.Failed -> FailedView(
                    s,
                    onRetry = { vm.startListening() },
                    onSystem = {
                        scope.launch {
                            try { systemLauncher.launch(vm.systemIntent()) } catch (e: android.content.ActivityNotFoundException) { vm.systemUnavailable() }
                        }
                    },
                    onText = { vm.submitText(it) },
                )
                is VoiceUi.Confirm -> ConfirmView(s, vm)
                is VoiceUi.ConfirmSale -> ConfirmSaleView(s, vm)
                is VoiceUi.ConfirmExpense -> ConfirmExpenseView(s, vm)
                is VoiceUi.Answer -> AnswerView(s, onOpen = { r -> vm.dismiss(); nav.navigate(r) }, onClose = { vm.dismiss() }, onAgain = { vm.startListening() })
                is VoiceUi.Done -> DoneView(s, onOpen = { r -> vm.dismiss(); nav.navigate(r) }, onClose = { vm.dismiss() }, onAgain = { vm.startListening() })
                VoiceUi.Hidden -> Unit
            }
        }
    }
}

@Composable
private fun ListeningView(s: VoiceUi.Listening, onStop: () -> Unit) {
    val scale by animateFloatAsState(1f + (s.level.coerceIn(0f, 10f) / 25f), label = "mic")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Gapiring…", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier.size(96.dp).scale(scale).background(MaterialTheme.colorScheme.primary, CircleShape).clickable(onClick = onStop),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Mic, "To'xtatish", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp)) }
        Spacer(Modifier.height(18.dp))
        Text(
            s.partial.ifEmpty { "Masalan: «Alisherga 50 ming qarz yoz», «Akmal 100 ming to'ladi», «2 ta kola sotildi», «kola qancha qoldi?»" },
            textAlign = TextAlign.Center,
            color = if (s.partial.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            fontSize = if (s.partial.isEmpty()) 14.sp else 18.sp,
        )
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onStop) { Text("Bekor qilish") }
    }
}

@Composable
private fun FailedView(s: VoiceUi.Failed, onRetry: () -> Unit, onSystem: () -> Unit, onText: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.ErrorOutline, null, tint = AppColors.finance.warning, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(10.dp))
        Text(s.message, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onRetry) { Icon(Icons.Default.Mic, null); Spacer(Modifier.size(6.dp)); Text("Qayta gapirish") }
            if (s.offerSystem) OutlinedButton(onClick = onSystem) { Text("Google oynasi") }
        }
        Spacer(Modifier.height(16.dp))
        Text("yoki buyruqni yozing:", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            text, { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Alisherga 50 ming qarz") },
            trailingIcon = { IconButton(onClick = { onText(text) }) { Icon(Icons.AutoMirrored.Filled.Send, "Yuborish") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmView(s: VoiceUi.Confirm, vm: VoiceViewModel) {
    val d = s.draft
    val fin = AppColors.finance
    Text("Tasdiqlang", style = MaterialTheme.typography.titleLarge)
    Text("«${d.command.rawText}»", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(VoiceIntent.DEBT_GIVEN, VoiceIntent.PAYMENT_RECEIVED, VoiceIntent.DEBT_TAKEN, VoiceIntent.PAYMENT_MADE).forEach { i ->
            FilterChip(selected = d.intent == i, onClick = { vm.updateDraft { it.copy(intent = i) } }, label = {
                Text(
                    when (i) {
                        VoiceIntent.DEBT_GIVEN -> "Qarz berdim"
                        VoiceIntent.PAYMENT_RECEIVED -> "To'lov oldim"
                        VoiceIntent.DEBT_TAKEN -> "Qarz oldim"
                        else -> "Qarzimni qaytardim"
                    }
                )
            })
        }
    }
    Spacer(Modifier.height(8.dp))

    if (d.candidates.size > 1) {
        Text("Qaysi mijoz?", fontWeight = FontWeight.SemiBold)
        d.candidates.forEach { c ->
            Row(
                Modifier.fillMaxWidth().clickable { vm.selectCustomer(c.customer.id, c.customer.name) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.RadioButton(selected = d.selectedCustomerId == c.customer.id, onClick = { vm.selectCustomer(c.customer.id, c.customer.name) })
                Column(Modifier.weight(1f)) {
                    Text(c.customer.name, fontWeight = FontWeight.SemiBold)
                    Text(listOf(c.customer.phone, if (c.receivable > 0) "qarzi ${Money.format(c.receivable)}" else "").filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider()
    } else {
        OutlinedTextField(
            value = d.nameText,
            onValueChange = { v -> vm.updateDraft { it.copy(nameText = v, selectedCustomerId = null, candidates = emptyList()) } },
            label = { Text("Mijoz") },
            singleLine = true,
            supportingText = {
                Text(
                    when {
                        d.selectedCustomerId != null -> "Mavjud mijoz"
                        d.isPayment -> "To'lov uchun mavjud mijoz kerak"
                        d.nameText.isNotBlank() -> "Yangi mijoz qo'shiladi"
                        else -> ""
                    }
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(Modifier.height(4.dp))
    AmountField(d.amountText, { v -> vm.updateDraft { it.copy(amountText = v) } })
    Spacer(Modifier.height(8.dp))
    DateField("Sana", d.date, { v -> if (v != null) vm.updateDraft { it.copy(date = v) } })
    if (!d.isPayment) {
        Spacer(Modifier.height(8.dp))
        DateField("Qaytarish muddati", d.dueDate, { v -> vm.updateDraft { it.copy(dueDate = v) } }, allowClear = true)
    }

    if (d.duplicateWarning) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = fin.warning)
            Spacer(Modifier.size(6.dp))
            Text("Xuddi shu buyruq hozirgina bajarilgan. Takror yozilmayotganiga ishonch hosil qiling.", color = fin.warning, fontSize = 13.sp)
        }
    }
    s.error?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, color = fin.negative, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { vm.dismiss() }, modifier = Modifier.weight(1f)) { Text("Bekor") }
        OutlinedButton(onClick = { vm.startListening() }, modifier = Modifier.weight(1f)) { Text("Qayta aytish") }
        Button(onClick = { vm.confirm() }, enabled = !s.saving, modifier = Modifier.weight(1f)) {
            if (s.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Saqlash")
        }
    }
}

@Composable
private fun AnswerView(s: VoiceUi.Answer, onOpen: (String) -> Unit, onClose: () -> Unit, onAgain: () -> Unit) {
    Text(s.title, style = MaterialTheme.typography.titleLarge)
    Text("«${s.heard}»", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    s.lines.forEach { line ->
        Row(
            Modifier.fillMaxWidth().then(if (line.route != null) Modifier.clickable { onOpen(line.route) } else Modifier).padding(vertical = 10.dp),
        ) {
            Text(line.title, modifier = Modifier.weight(1f))
            Text(line.value, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider()
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Yopish") }
        OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Mic, null) }
        if (s.route != null) Button(onClick = { onOpen(s.route) }, modifier = Modifier.weight(1.4f)) { Text(s.routeLabel ?: "Ochish") }
    }
}

@Composable
private fun DoneView(s: VoiceUi.Done, onOpen: (String) -> Unit, onClose: () -> Unit, onAgain: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.CheckCircle, null, tint = AppColors.finance.positive, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(10.dp))
        Text("Saqlandi", style = MaterialTheme.typography.titleLarge)
        Text(s.message, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Yopish") }
            OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Mic, null) }
            if (s.route != null) Button(onClick = { onOpen(s.route) }, modifier = Modifier.weight(1.2f)) { Text("Ko'rish") }
        }
    }
}



@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmSaleView(s: VoiceUi.ConfirmSale, vm: VoiceViewModel) {
    val d = s.draft
    val fin = AppColors.finance
    Text("Savdoni tasdiqlang", style = MaterialTheme.typography.titleLarge)
    Text("«${d.command.rawText}»", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    d.lines.forEachIndexed { idx, l -> DraftLineView(idx, l, d.lines.size, vm) }
    Text("Jami: ${d.total?.let { Money.format(it) } ?: "—"}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(uz.qarzdaftar.pro.voice.VoicePay.CASH to "Naqd", uz.qarzdaftar.pro.voice.VoicePay.CARD to "Karta", uz.qarzdaftar.pro.voice.VoicePay.DEBT to "Nasiya").forEach { (m, label) ->
            FilterChip(selected = d.mode == m, onClick = { vm.updateSale { it.copy(mode = m) } }, label = { Text(label) })
        }
    }
    if (d.mode == uz.qarzdaftar.pro.voice.VoicePay.DEBT) {
        if (d.customerCandidates.size > 1) {
            Text("Qaysi mijoz?", fontWeight = FontWeight.SemiBold)
            d.customerCandidates.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { vm.updateSale { it.copy(customerId = c.customer.id, customerText = c.customer.name) } }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.RadioButton(selected = d.customerId == c.customer.id,
                        onClick = { vm.updateSale { it.copy(customerId = c.customer.id, customerText = c.customer.name) } })
                    Text(c.customer.name)
                }
            }
        } else {
            OutlinedTextField(d.customerText, { v -> vm.updateSale { it.copy(customerText = v, customerId = null, customerCandidates = emptyList()) } },
                label = { Text("Mijoz") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text(if (d.customerId != null) "Mavjud mijoz" else if (d.customerText.isNotBlank()) "Yangi mijoz qo'shiladi" else "") })
        }
    }
    s.error?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = fin.negative, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { vm.dismiss() }, modifier = Modifier.weight(1f)) { Text("Bekor") }
        OutlinedButton(onClick = { vm.startListening() }, modifier = Modifier.weight(1f)) { Text("Qayta aytish") }
        Button(onClick = { vm.confirmSale() }, enabled = !s.saving, modifier = Modifier.weight(1f)) {
            if (s.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Sotish")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmExpenseView(s: VoiceUi.ConfirmExpense, vm: VoiceViewModel) {
    val d = s.draft
    Text("Xarajatni tasdiqlang", style = MaterialTheme.typography.titleLarge)
    Text("«${d.command.rawText}»", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        uz.qarzdaftar.pro.domain.model.CashCategory.entries.filter { it.manualOut }.forEach { c ->
            FilterChip(selected = d.category == c, onClick = { vm.updateExpense { it.copy(category = c) } }, label = { Text(c.label) })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        uz.qarzdaftar.pro.domain.model.CashAccount.entries.forEach { a ->
            FilterChip(selected = d.account == a, onClick = { vm.updateExpense { it.copy(account = a) } }, label = { Text(a.label) })
        }
    }
    AmountField(d.amountText, { v -> vm.updateExpense { it.copy(amountText = v) } })
    Spacer(Modifier.height(6.dp))
    DateField("Sana", d.date, { v -> if (v != null) vm.updateExpense { it.copy(date = v) } })
    s.error?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = AppColors.finance.negative, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { vm.dismiss() }, modifier = Modifier.weight(1f)) { Text("Bekor") }
        OutlinedButton(onClick = { vm.startListening() }, modifier = Modifier.weight(1f)) { Text("Qayta aytish") }
        Button(onClick = { vm.confirmExpense() }, enabled = !s.saving, modifier = Modifier.weight(1f)) {
            if (s.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Saqlash")
        }
    }
}

@Composable
private fun DraftLineView(idx: Int, l: DraftLine, count: Int, vm: VoiceViewModel) {
    val fin = AppColors.finance
    val sm = uz.qarzdaftar.pro.domain.SaleMath
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (count > 1) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${idx + 1}. ${l.product?.name ?: l.spoken ?: "Tovar"}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.removeLine(idx) }) { Text("Olib tashlash") }
        }
        if (l.needsChoice || (l.candidates.size > 1 && l.product != null)) {
            Text(if (l.product == null) "Qaysi mahsulot?" else "Mahsulot:", fontWeight = FontWeight.SemiBold)
            l.candidates.take(6).forEach { p ->
                val pick = { vm.updateLine(idx) { it.copy(product = p, priceText = if (it.spokenPrice) it.priceText else Money.format(p.salePrice, false)) } }
                Row(Modifier.fillMaxWidth().clickable { pick() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.RadioButton(selected = l.product?.id == p.id, onClick = { pick() })
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        Text("${Money.format(p.salePrice)} · omborda ${sm.formatQty(p.stockMilli, p.unit)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (l.product != null) {
            if (count == 1) Text(l.product.name, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Text("Omborda: ${sm.formatQty(l.product.stockMilli, l.product.unit)}", fontSize = 12.sp,
                color = if ((l.qtyMilli ?: 0) > l.product.stockMilli) fin.negative else MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            OutlinedTextField(l.freeName, { v -> vm.updateLine(idx) { it.copy(freeName = v) } }, label = { Text("Tovar (ro'yxatda yo'q)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(l.qtyText, { v -> vm.updateLine(idx) { it.copy(qtyText = v) } }, label = { Text("Miqdor (${l.unit.label})") },
                singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            AmountField(l.priceText, { v -> vm.updateLine(idx) { it.copy(priceText = v) } }, label = "Narx", modifier = Modifier.weight(1f))
        }
        if (count > 1) Text("= ${l.total?.let { Money.format(it) } ?: "—"}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (count > 1 && idx < count - 1) HorizontalDivider(Modifier.padding(top = 6.dp))
    }
}
