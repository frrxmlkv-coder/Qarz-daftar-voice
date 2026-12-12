package uz.qarzdaftar.voice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.voice.data.Customer
import uz.qarzdaftar.voice.data.TxType
import uz.qarzdaftar.voice.ui.theme.DebtRed
import uz.qarzdaftar.voice.ui.theme.PaidGreen
import uz.qarzdaftar.voice.util.formatSum
import uz.qarzdaftar.voice.util.parseAmountInput

/** Summani kiritish: avtomatik "1 250 000" ko'rinishida formatlanadi. */
@Composable
fun AmountField(value: String, onValue: (String) -> Unit, label: String = "Summa (so'm)") {
    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (tfv.text != value) tfv = TextFieldValue(value, TextRange(value.length))
    OutlinedTextField(
        value = tfv,
        onValueChange = { new ->
            val n = parseAmountInput(new.text)
            val formatted = n?.let { formatSum(it, withCurrency = false) }.orEmpty()
            tfv = TextFieldValue(formatted, TextRange(formatted.length))
            onValue(formatted)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun QuickAmounts(onPick: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(10_000L, 50_000L, 100_000L, 500_000L).forEach { v ->
            AssistChip(onClick = { onPick(v) }, label = {
                Text(if (v >= 1000) "${v / 1000}k" else "$v", fontSize = 12.sp)
            })
        }
    }
}

@Composable
private fun TypeSelector(type: TxType, onType: (TxType) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = type == TxType.DEBT, onClick = { onType(TxType.DEBT) }, label = { Text("Qarz berildi") })
        FilterChip(selected = type == TxType.PAYMENT, onClick = { onType(TxType.PAYMENT) }, label = { Text("To'lov olindi") })
    }
}

@Composable
fun VoiceConfirmDialog(
    draft: VoiceDraft,
    onChange: (VoiceDraft) -> Unit,
    onConfirm: (Long) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val amount = parseAmountInput(draft.amountText)
    val valid = draft.name.isNotBlank() && amount != null && amount > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tekshiring") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("«${draft.rawText}»", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TypeSelector(draft.type) { onChange(draft.copy(type = it)) }
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onChange(draft.copy(name = it)) },
                    label = { Text("Mijoz") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    supportingText = {
                        if (draft.name.isNotBlank()) {
                            Text(if (draft.existingCustomerId != null) "Mavjud mijoz" else "Yangi mijoz qo'shiladi")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                AmountField(draft.amountText, { onChange(draft.copy(amountText = it)) })
                QuickAmounts { onChange(draft.copy(amountText = formatSum(it, withCurrency = false))) }
                if (valid) {
                    Text(
                        (if (draft.type == TxType.DEBT) "Qarz: +" else "To'lov: −") + formatSum(amount!!),
                        fontWeight = FontWeight.Bold,
                        color = if (draft.type == TxType.DEBT) DebtRed else PaidGreen,
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onConfirm(amount!!) }) { Text("Saqlash") } },
        dismissButton = {
            Row {
                TextButton(onClick = onRetry) { Text("Qayta aytish") }
                TextButton(onClick = onDismiss) { Text("Bekor") }
            }
        },
    )
}

@Composable
fun AddTransactionDialog(
    initialType: TxType,
    onConfirm: (TxType, Long, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var type by remember { mutableStateOf(initialType) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amount = parseAmountInput(amountText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (type == TxType.DEBT) "Qarz qo'shish" else "To'lov qabul qilish") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TypeSelector(type) { type = it }
                AmountField(amountText, { amountText = it })
                QuickAmounts { amountText = formatSum(it, withCurrency = false) }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Izoh (ixtiyoriy)") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = amount != null && amount > 0, onClick = { onConfirm(type, amount!!, note) }) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
fun CustomerDialog(
    initial: Customer?,
    onConfirm: (name: String, phone: String, initialDebt: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var debt by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Yangi mijoz" else "Mijozni tahrirlash") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Ism") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } },
                    label = { Text("Telefon (ixtiyoriy)") }, placeholder = { Text("+998 90 123 45 67") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (initial == null) AmountField(debt, { debt = it }, label = "Boshlang'ich qarz (ixtiyoriy)")
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name, phone, parseAmountInput(debt)) }) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, modifier = Modifier.padding(top = 4.dp)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = DebtRed) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}
