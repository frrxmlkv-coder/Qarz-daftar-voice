package uz.qarzdaftar.pro.feature.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import uz.qarzdaftar.pro.domain.model.CashAccount
import androidx.compose.material3.OutlinedTextField
import uz.qarzdaftar.pro.design.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField

/**
 * To'lov oynasi. requestId oyna ochilganda bir marta yaratiladi – "Saqlash" ikki marta bosilsa ham
 * to'lov bir marta yoziladi.
 */
@Composable
fun PaymentDialog(
    title: String,
    remaining: Long,
    onConfirm: (amount: Long, date: Long, note: String, requestId: String, account: CashAccount) -> Unit,
    onDismiss: () -> Unit,
) {
    val requestId = remember { newRequestId() }
    var amountText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Dates.now()) }
    var note by remember { mutableStateOf("") }
    var account by remember { mutableStateOf(CashAccount.CASH) }
    var sent by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText)
    val tooMuch = amount != null && amount > remaining
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Qoldiq: ${Money.format(remaining)}")
                AmountField(amountText, { amountText = it }, isError = tooMuch)
                if (tooMuch) Text("Qoldiqdan ko'p bo'lishi mumkin emas", color = AppColors.finance.negative, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { amountText = Money.format(remaining, false) }, label = { Text("To'liq") })
                    if (remaining >= 2) AssistChip(onClick = { amountText = Money.format(remaining / 2, false) }, label = { Text("Yarmi") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CashAccount.entries.forEach { a -> FilterChip(account == a, { account = a }, label = { Text(a.label) }) }
                }
                DateField("To'lov sanasi", date, { if (it != null) date = it })
                OutlinedTextField(note, { note = it }, label = { Text("Izoh (ixtiyoriy)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = !sent && amount != null && amount > 0 && !tooMuch,
                onClick = { sent = true; onConfirm(amount!!, date, note, requestId, account) },
            ) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}
