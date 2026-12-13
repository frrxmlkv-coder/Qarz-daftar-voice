package uz.qarzdaftar.pro.feature.debts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.navigation.Routes
import uz.qarzdaftar.pro.voice.VoiceParser

@Composable
fun NewDebtScreen(nav: NavHostController) {
    val vm: NewDebtViewModel = hiltViewModel()
    val f by vm.form.collectAsStateWithLifecycle()
    val customers by vm.customerList.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()

    val suggestions = if (f.customerId == null && f.customerName.isNotBlank()) {
        val k = VoiceParser.looseKey(f.customerName)
        customers.filter { VoiceParser.looseKey(it.customer.name).contains(k) || it.customer.phone.contains(f.customerName.filter { c -> c.isDigit() }.ifEmpty { "#" }) }.take(6)
    } else emptyList()

    ScreenScaffold("Yangi qarz", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    DebtDirection.entries.forEachIndexed { i, d ->
                        SegmentedButton(
                            selected = f.direction == d, onClick = { vm.update { it.copy(direction = d) } },
                            shape = SegmentedButtonDefaults.itemShape(i, DebtDirection.entries.size),
                        ) { Text(if (d == DebtDirection.GIVEN) "Men qarz berdim" else "Men qarz oldim") }
                    }
                }

                OutlinedTextField(
                    value = f.customerName,
                    onValueChange = { v -> vm.update { it.copy(customerName = v, customerId = null) } },
                    label = { Text(if (f.direction == DebtDirection.GIVEN) "Kimga? (mijoz)" else "Kimdan?") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    trailingIcon = {
                        if (f.customerId != null) Icon(Icons.Default.CheckCircle, "Tanlandi", tint = AppColors.finance.positive)
                        else if (f.customerName.isNotBlank()) Icon(Icons.Default.PersonAdd, "Yangi mijoz")
                    },
                    supportingText = {
                        if (f.customerId == null && f.customerName.isNotBlank() && suggestions.none { VoiceParser.looseKey(it.customer.name) == VoiceParser.looseKey(f.customerName) })
                            Text("Ro'yxatdan tanlang yoki yangi mijoz qo'shiladi")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (suggestions.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        suggestions.forEachIndexed { i, c ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.update { it.copy(customerId = c.customer.id, customerName = c.customer.name) } }.padding(12.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.customer.name, fontWeight = FontWeight.SemiBold)
                                    if (c.customer.phone.isNotBlank()) Text(c.customer.phone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (c.receivable > 0) Text(Money.format(c.receivable), color = AppColors.finance.negative, fontSize = 13.sp)
                            }
                            if (i < suggestions.lastIndex) HorizontalDivider()
                        }
                    }
                }

                AmountField(f.amountText, { v -> vm.update { it.copy(amountText = v) } })
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L).forEach { v ->
                        AssistChip(onClick = { vm.update { it.copy(amountText = Money.format(v, false)) } }, label = { Text(Money.short(v)) })
                    }
                }
                DateField("Sana", f.date, { v -> if (v != null) vm.update { it.copy(date = v) } })
                if (!f.split) DateField("Qaytarish muddati", f.dueDate, { v -> vm.update { it.copy(dueDate = v) } }, allowClear = true)
                if (!f.split) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1 hafta" to 7L, "2 hafta" to 14L, "1 oy" to 30L, "3 oy" to 90L).forEach { (label, days) ->
                        AssistChip(onClick = {
                            vm.update { it.copy(dueDate = Dates.startOfDay(Dates.toLocalDate(it.date).plusDays(days)) + 12 * 3600_000L) }
                        }, label = { Text(label) })
                    }
                }

                uz.qarzdaftar.pro.feature.security.ToggleRow(
                    "Bo'lib to'lash", "Qarzni oylik bo'laklarga bo'lish (jadval bilan)", f.split,
                ) { v -> vm.update { it.copy(split = v) } }
                if (f.split) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            f.splitCount, { v -> vm.update { it.copy(splitCount = v.filter { c -> c.isDigit() }.take(2)) } },
                            label = { Text("Necha oyga") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                        )
                        DateField("Birinchi to'lov", f.firstDue ?: (Dates.startOfDay(Dates.toLocalDate(f.date).plusMonths(1)) + 12 * 3600_000L),
                            { v -> vm.update { it.copy(firstDue = v) } }, modifier = Modifier.weight(1.4f))
                    }
                    val plan = f.plan()
                    if (plan != null) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(12.dp)) {
                                plan.forEachIndexed { i, (due, amt) ->
                                    Row {
                                        Text("${i + 1}. ${Dates.formatDay(due)}", modifier = Modifier.weight(1f), fontSize = 13.sp)
                                        Text(Money.format(amt), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else Text("Summani va bo'laklar sonini kiriting (2–60)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Text("Foiz", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InterestType.entries.forEach { t ->
                        FilterChip(f.interestType == t, { vm.update { it.copy(interestType = t) } }, label = { Text(t.label) })
                    }
                }
                if (f.interestType != InterestType.NONE) {
                    OutlinedTextField(
                        f.rateText, { v -> vm.update { it.copy(rateText = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } },
                        label = { Text(if (f.interestType == InterestType.DAILY) "Kunlik stavka, %" else "Oylik stavka, %") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val amount = Money.parse(f.amountText)
                    val bp = DebtCalculator.parseRateBp(f.rateText)
                    if (amount != null && bp != null && bp > 0) {
                        val perMonth = if (f.interestType == InterestType.MONTHLY) amount * bp / 10_000 else amount * bp * 30 / 10_000
                        Text("Oddiy foiz: oyiga taxminan ${Money.format(perMonth)}. To'lov avval foizni, keyin asosiy qarzni yopadi.",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedTextField(f.note, { v -> vm.update { it.copy(note = v) } }, label = { Text("Izoh (mahsulot, sabab…)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = AppColors.finance.negative) }
                Button(
                    onClick = { vm.save { id -> nav.popBackStack(); nav.navigate(Routes.debtCreated(id)) } },
                    enabled = !saving, modifier = Modifier.fillMaxWidth(),
                ) { Text("Saqlash") }
                Spacer(Modifier.width(1.dp))
            }
        }
    }
}
