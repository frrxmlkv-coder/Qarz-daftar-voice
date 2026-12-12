package uz.qarzdaftar.voice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.qarzdaftar.voice.data.Customer
import uz.qarzdaftar.voice.data.TxType
import uz.qarzdaftar.voice.ui.AddTransactionDialog
import uz.qarzdaftar.voice.ui.ConfirmDialog
import uz.qarzdaftar.voice.ui.CustomerDialog
import uz.qarzdaftar.voice.ui.CustomerScreen
import uz.qarzdaftar.voice.ui.CustomerTopBar
import uz.qarzdaftar.voice.ui.HomeScreen
import uz.qarzdaftar.voice.ui.HomeTopBar
import uz.qarzdaftar.voice.ui.MainViewModel
import uz.qarzdaftar.voice.ui.VoiceConfirmDialog
import uz.qarzdaftar.voice.ui.theme.QarzTheme
import uz.qarzdaftar.voice.util.formatDate
import uz.qarzdaftar.voice.util.formatSum
import uz.qarzdaftar.voice.voice.SpeechIntents

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QarzTheme { App(vm) } }
    }
}

@Composable
private fun App(vm: MainViewModel) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    val summary by vm.summary.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    val customer by vm.selectedCustomer.collectAsStateWithLifecycle()
    val txs by vm.selectedTransactions.collectAsStateWithLifecycle()
    val balance by vm.selectedBalance.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()

    var showAddCustomer by remember { mutableStateOf(false) }
    var editCustomer by remember { mutableStateOf<Customer?>(null) }
    var deleteCustomer by remember { mutableStateOf<Customer?>(null) }
    var addTxType by remember { mutableStateOf<TxType?>(null) }

    LaunchedEffect(Unit) {
        vm.messages.collect { m ->
            val r = snackbar.showSnackbar(
                m.text,
                actionLabel = if (m.undo != null) "Qaytarish" else null,
                duration = SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) m.undo?.invoke()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) vm.onVoiceResults(SpeechIntents.results(res.data))
    }
    val startVoice: () -> Unit = {
        try {
            speechLauncher.launch(SpeechIntents.recognize())
        } catch (e: ActivityNotFoundException) {
            vm.onVoiceUnavailable()
        }
    }

    BackHandler(enabled = selectedId != null) { vm.open(null) }

    Scaffold(
        topBar = {
            if (selectedId == null) HomeTopBar()
            else CustomerTopBar(
                customer = customer,
                onBack = { vm.open(null) },
                onCall = { customer?.let { openSafe(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:${it.phone}"))) } },
                onSms = {
                    customer?.let {
                        val text = "Assalomu alaykum, ${it.name}! Do'konimizdan ${formatSum(balance)} qarzingiz bor. " +
                            "Imkon bo'lganda to'lab qo'ysangiz. Rahmat!"
                        openSafe(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${it.phone}")).putExtra("sms_body", text))
                    }
                },
                onShare = {
                    customer?.let { c ->
                        val lines = buildString {
                            appendLine("Qarz Daftar — ${c.name}")
                            appendLine("Qoldiq: ${formatSum(balance)}")
                            appendLine()
                            txs.forEach { t ->
                                appendLine("${formatDate(t.createdAt)}  ${if (t.type == TxType.DEBT) "+" else "−"}${formatSum(t.amount)}")
                            }
                        }
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines)
                        openSafe(context, Intent.createChooser(send, "Ulashish"))
                    }
                },
                onEdit = { editCustomer = customer },
                onDelete = { deleteCustomer = customer },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (selectedId == null) {
                    SmallFloatingActionButton(onClick = { showAddCustomer = true }) {
                        Icon(Icons.Default.PersonAdd, "Mijoz qo'shish")
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = startVoice,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Default.Mic, null, modifier = Modifier.size(28.dp)) },
                    text = { Text("Gapiring", fontWeight = FontWeight.Bold) },
                )
            }
        },
    ) { padding ->
        if (selectedId == null) {
            HomeScreen(
                summary = summary,
                customers = customers,
                query = query,
                onQuery = { vm.query.value = it },
                onOpen = { vm.open(it) },
                contentPadding = padding,
            )
        } else {
            CustomerScreen(
                customer = customer,
                balance = balance,
                transactions = txs,
                onAdd = { addTxType = it },
                onDeleteTx = { vm.deleteTransaction(it) },
                contentPadding = padding,
            )
        }
    }

    draft?.let { d ->
        VoiceConfirmDialog(
            draft = d,
            onChange = vm::updateDraft,
            onConfirm = vm::confirmDraft,
            onRetry = { vm.dismissDraft(); startVoice() },
            onDismiss = vm::dismissDraft,
        )
    }
    if (showAddCustomer) {
        CustomerDialog(
            initial = null,
            onConfirm = { n, p, d -> vm.addCustomer(n, p, d); showAddCustomer = false },
            onDismiss = { showAddCustomer = false },
        )
    }
    editCustomer?.let { c ->
        CustomerDialog(
            initial = c,
            onConfirm = { n, p, _ -> vm.updateCustomer(c.copy(name = n.trim(), phone = p.trim())); editCustomer = null },
            onDismiss = { editCustomer = null },
        )
    }
    deleteCustomer?.let { c ->
        ConfirmDialog(
            title = "${c.name}ni o'chirasizmi?",
            text = "Mijoz va uning barcha yozuvlari butunlay o'chiriladi.",
            confirm = "O'chirish",
            onConfirm = { vm.deleteCustomer(c); deleteCustomer = null },
            onDismiss = { deleteCustomer = null },
        )
    }
    addTxType?.let { t ->
        val id = selectedId
        if (id != null) {
            AddTransactionDialog(
                initialType = t,
                onConfirm = { type, amount, note -> vm.addTransaction(id, type, amount, note); addTxType = null },
                onDismiss = { addTxType = null },
            )
        }
    }
}

private fun openSafe(context: android.content.Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}
