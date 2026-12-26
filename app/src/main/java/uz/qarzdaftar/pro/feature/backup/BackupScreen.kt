package uz.qarzdaftar.pro.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.AppSettings
import uz.qarzdaftar.pro.data.BackupRepository
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.design.ConfirmDialog
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backup: BackupRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val busy = MutableStateFlow(false)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun export(uri: Uri, password: String) = viewModelScope.launch {
        busy.value = true
        backup.export(uri, password).onSuccess {
            settings.setLastBackup(System.currentTimeMillis())
            _events.emit("Zaxira saqlandi: ${it.customers} mijoz, ${it.debts} qarz, ${it.payments} to'lov")
        }.onFailure { _events.emit(it.message ?: "Xatolik") }
        busy.value = false
    }

    fun restore(uri: Uri, password: String, pin: String) = viewModelScope.launch {
        // Tiklash joriy ma'lumotni almashtiradi – egasining PIN-i qayta so'raladi (ochiq qolgan telefondan himoya)
        if (state.value.pinEnabled && !settings.verifyPin(pin)) { _events.emit("PIN-kod noto'g'ri"); return@launch }
        busy.value = true
        backup.restore(uri, password).onSuccess {
            _events.emit("Tiklandi: ${it.customers} mijoz, ${it.debts} qarz, ${it.payments} to'lov")
        }.onFailure { _events.emit(it.message ?: "Xatolik") }
        busy.value = false
    }
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val vm: BackupViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    var mode by remember { mutableStateOf<String?>(null) } // "export" | "restore"
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { pendingUri = uri; mode = "export" }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pendingUri = uri; confirmRestore = true }
    }

    ScreenScaffold("Zaxira nusxasi", onBack = onBack) { padding ->
        ScreenBox {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Oxirgi zaxira: " + if (s.lastBackupAt > 0) Dates.formatDayTime(s.lastBackupAt) else "hali olinmagan")
                        Text(
                            "Zaxira fayli siz kiritgan parol bilan AES-256 orqali shifrlanadi. Faylni Telegram, Google Drive yoki fleshkaga saqlab qo'ying. " +
                                "Parolni unutmang — usiz faylni ochib bo'lmaydi.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(enabled = !busy, onClick = { createDoc.launch("qarz-daftar-${LocalDate.now()}.qdbackup") }, modifier = Modifier.fillMaxWidth()) {
                            Text("Zaxira nusxasini yaratish")
                        }
                    }
                }
                SectionTitle("Ma'lumotlarni tiklash")
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Diqqat: tiklashda hozirgi barcha ma'lumotlar zaxiradagi ma'lumotlar bilan almashtiriladi.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(enabled = !busy, onClick = { openDoc.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Zaxira faylidan tiklash")
                        }
                    }
                }
                if (busy) CircularProgressIndicator()
            }
        }
    }

    if (confirmRestore) {
        ConfirmDialog(
            "Ma'lumotlarni tiklaysizmi?",
            "Hozirgi barcha mijozlar, qarzlar va to'lovlar o'chirilib, zaxiradagilar yoziladi. Avval joriy holatning zaxirasini olishni tavsiya qilamiz.",
            "Tiklash", onConfirm = { confirmRestore = false; mode = "restore" }, onDismiss = { confirmRestore = false; pendingUri = null },
        )
    }
    val uri = pendingUri
    if (mode != null && uri != null) {
        var password by remember { mutableStateOf("") }
        var password2 by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        val needPin = !(mode == "export") && s.pinEnabled
        val export = mode == "export"
        AlertDialog(
            onDismissRequest = { mode = null; pendingUri = null },
            title = { Text(if (export) "Zaxira paroli" else "Zaxira parolini kiriting") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(password, { password = it }, label = { Text("Parol") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    if (export) OutlinedTextField(password2, { password2 = it }, label = { Text("Parolni takrorlang") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = password2.isNotEmpty() && password2 != password)
                    if (needPin) OutlinedTextField(pin, { if (it.length <= 4 && it.all(Char::isDigit)) pin = it }, label = { Text("Sizning PIN-kodingiz") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = password.length >= 4 && (!export || password == password2) && (!needPin || pin.length == 4),
                    onClick = {
                        if (export) vm.export(uri, password) else vm.restore(uri, password, pin)
                        mode = null; pendingUri = null
                    },
                ) { Text(if (export) "Saqlash" else "Tiklash") }
            },
            dismissButton = { TextButton(onClick = { mode = null; pendingUri = null }) { Text("Bekor") } },
        )
    }
}
