package uz.qarzdaftar.voice.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.voice.data.Customer
import uz.qarzdaftar.voice.data.Transaction
import uz.qarzdaftar.voice.data.TxType
import uz.qarzdaftar.voice.ui.theme.DebtRed
import uz.qarzdaftar.voice.ui.theme.GreenDark
import uz.qarzdaftar.voice.ui.theme.PaidGreen
import uz.qarzdaftar.voice.util.formatDate
import uz.qarzdaftar.voice.util.formatSum

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerTopBar(
    customer: Customer?,
    onBack: () -> Unit,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(customer?.name.orEmpty(), fontWeight = FontWeight.Bold, maxLines = 1) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Orqaga") }
        },
        actions = {
            if (!customer?.phone.isNullOrBlank()) {
                IconButton(onClick = onCall) { Icon(Icons.Default.Call, "Qo'ng'iroq") }
                IconButton(onClick = onSms) { Icon(Icons.Default.Sms, "SMS eslatma") }
            }
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menyu") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Hisobotni ulashish") }, leadingIcon = { Icon(Icons.Default.Share, null) },
                    onClick = { menu = false; onShare() })
                DropdownMenuItem(text = { Text("Tahrirlash") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                    onClick = { menu = false; onEdit() })
                DropdownMenuItem(text = { Text("Mijozni o'chirish") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                    onClick = { menu = false; onDelete() })
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = GreenDark, titleContentColor = Color.White,
            navigationIconContentColor = Color.White, actionIconContentColor = Color.White,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomerScreen(
    customer: Customer?,
    balance: Long,
    transactions: List<Transaction>,
    onAdd: (TxType) -> Unit,
    onDeleteTx: (Transaction) -> Unit,
    contentPadding: PaddingValues,
) {
    if (customer == null) return
    var toDelete by remember { mutableStateOf<Transaction?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 120.dp,
            start = 16.dp, end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(customer.name, size = 64)
                    Spacer(Modifier.height(10.dp))
                    Text(if (balance >= 0) "Qoldiq qarz" else "Ortiqcha to'lov", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BalanceText(balance, big = true)
                    if (customer.phone.isNotBlank()) {
                        Text(customer.phone, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onAdd(TxType.DEBT) },
                            colors = ButtonDefaults.buttonColors(containerColor = DebtRed),
                            modifier = Modifier.weight(1f),
                        ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Qarz") }
                        Button(
                            onClick = { onAdd(TxType.PAYMENT) },
                            colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                            modifier = Modifier.weight(1f),
                        ) { Icon(Icons.Default.Remove, null); Spacer(Modifier.width(4.dp)); Text("To'lov") }
                    }
                }
            }
        }
        item {
            Text("Tarix", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        }
        if (transactions.isEmpty()) {
            item {
                Text("Hali yozuv yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            }
        }
        items(transactions, key = { it.id }) { tx ->
            Card(
                modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { toDelete = tx }),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (tx.type == TxType.DEBT) "Qarz" else "To'lov",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(formatDate(tx.createdAt), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (tx.note.isNotBlank()) {
                            Text("«${tx.note}»", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                    Text(
                        (if (tx.type == TxType.DEBT) "+" else "−") + formatSum(tx.amount),
                        color = if (tx.type == TxType.DEBT) DebtRed else PaidGreen,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        item {
            Text(
                "Yozuvni o'chirish uchun ustiga bosib turing",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(4.dp),
            )
        }
    }

    toDelete?.let { tx ->
        ConfirmDialog(
            title = "Yozuvni o'chirasizmi?",
            text = "${if (tx.type == TxType.DEBT) "Qarz" else "To'lov"}: ${formatSum(tx.amount)}\n${formatDate(tx.createdAt)}",
            confirm = "O'chirish",
            onConfirm = { onDeleteTx(tx); toDelete = null },
            onDismiss = { toDelete = null },
        )
    }
}
