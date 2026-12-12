package uz.qarzdaftar.pro.feature.sms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.CustomerRepository
import uz.qarzdaftar.pro.data.SmsRepository
import uz.qarzdaftar.pro.database.SmsTemplateEntity
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import javax.inject.Inject

@HiltViewModel
class SmsViewModel @Inject constructor(private val sms: SmsRepository, customers: CustomerRepository) : ViewModel() {
    val templates = sms.templates().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val logs = combine(sms.logs(), customers.observeAll()) { logs, cs ->
        val names = cs.associate { it.id to it.name }
        logs.map { it to (names[it.customerId] ?: "—") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(t: SmsTemplateEntity, body: String) = viewModelScope.launch { sms.saveTemplate(t, body) }
    fun reset(t: SmsTemplateEntity) = viewModelScope.launch { sms.resetTemplate(t) }
}

@Composable
fun SmsTemplatesScreen(onBack: () -> Unit) {
    val vm: SmsViewModel = hiltViewModel()
    val templates by vm.templates.collectAsStateWithLifecycle()
    ScreenScaffold("SMS shablonlari", onBack = onBack) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "O'rinbosarlar: [ism], [summa], [qoldiq], [sana], [dokon]. SMS telefoningizdagi SMS ilovasi orqali, " +
                            "siz tasdiqlaganingizdan keyin yuboriladi; narx operator tarifiga bog'liq.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(templates, key = { it.id }) { t ->
                    var body by remember(t.body) { mutableStateOf(t.body) }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(t.type.label, fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(body, { body = it }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                            Row {
                                TextButton(onClick = { vm.reset(t) }) { Text("Asl holiga") }
                                TextButton(enabled = body != t.body && body.isNotBlank(), onClick = {
                                    vm.save(t, body)
                                }) { Text("Saqlash") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmsLogsScreen(onBack: () -> Unit) {
    val vm: SmsViewModel = hiltViewModel()
    val logs by vm.logs.collectAsStateWithLifecycle()
    ScreenScaffold("SMS tarixi", onBack = onBack) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (logs.isEmpty()) item { Text("Hali SMS yuborilmagan", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(logs, key = { it.first.id }) { (l, name) ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("$name · ${l.phone}", fontWeight = FontWeight.SemiBold)
                            Text(l.type.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            Text(l.body, fontSize = 13.sp)
                            Text(Dates.formatDayTime(l.createdAt), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
