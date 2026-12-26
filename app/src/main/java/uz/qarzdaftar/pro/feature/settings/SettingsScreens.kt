package uz.qarzdaftar.pro.feature.settings

import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import uz.qarzdaftar.pro.domain.model.Perm
import uz.qarzdaftar.pro.design.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.BuildConfig
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.AppSettings
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.data.ThemeMode
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.feature.security.ToggleRow
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    audit: AuditLogger,
    private val speaker: uz.qarzdaftar.pro.voice.Speaker,
    private val eskiz: uz.qarzdaftar.pro.data.EskizClient,
    private val sender: uz.qarzdaftar.pro.data.SmsSender,
    private val smsRepo: uz.qarzdaftar.pro.data.SmsRepository,
) : ViewModel() {
    fun setUiLanguage(russian: Boolean) {
        if (russian == uz.qarzdaftar.pro.design.Lang.ru) return
        uz.qarzdaftar.pro.design.Lang.set(russian)
        viewModelScope.launch { runCatching { smsRepo.applyLanguage(russian) } }
    }
    val eskizEmail = kotlinx.coroutines.flow.MutableStateFlow(eskiz.email())
    val eskizConfigured = kotlinx.coroutines.flow.MutableStateFlow(eskiz.isConfigured())
    val eskizMessage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    fun setSmsProvider(v: String) = viewModelScope.launch { repo.setSmsProvider(v) }
    fun saveEskiz(email: String, password: String, from: String) = viewModelScope.launch {
        eskiz.saveCredentials(email, password)
        repo.setEskizFrom(from)
        eskizEmail.value = eskiz.email(); eskizConfigured.value = eskiz.isConfigured()
        eskizMessage.value = "Tekshirilmoqda…"
        eskizMessage.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { eskiz.balance() }
            .fold({ "✓ Ulandi. Balans: $it" }, { "✗ ${it.message}" })
    }
    fun removeEskiz() { eskiz.clear(); eskizConfigured.value = false; eskizEmail.value = ""; eskizMessage.value = null; setSmsProvider("SIM") }
    fun testSms(phone: String) = viewModelScope.launch {
        eskizMessage.value = "Yuborilmoqda…"
        eskizMessage.value = sender.send(phone, "Qarz Daftar Pro: sinov SMS").fold({ "✓ Sinov SMS yuborildi" }, { "✗ ${it.message}" })
    }
    val voices = speaker.voices
    val speakerStatus = speaker.status
    fun recheckVoice() = speaker.reinit()
    fun setTts(voice: String, rate: Int, pitch: Int) = viewModelScope.launch { repo.setTts(voice, rate, pitch) }
    fun testVoice(voice: String, rate: Int, pitch: Int) =
        speaker.say("Assalomu alaykum! Alisherga ellik ming so'm qarz yozildi. Jami qarzi ikki yuz ming so'm.", voice, rate, pitch)

    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val auditLog = audit.all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun setTheme(t: ThemeMode) = viewModelScope.launch { repo.setTheme(t) }
    fun setVoiceReply(v: Boolean) = viewModelScope.launch { repo.setVoiceReply(v) }
    fun setVoiceLanguage(v: String) = viewModelScope.launch { repo.setVoiceLanguage(v) }
    fun setVoiceSystemDialog(v: Boolean) = viewModelScope.launch { repo.setVoiceSystemDialog(v) }
    fun setReminders(v: Boolean) = viewModelScope.launch { repo.setReminders(v) }
    fun setSmsAuto(v: Boolean) = viewModelScope.launch { repo.setSmsAuto(v) }
    fun setSmsDaily(v: Boolean) = viewModelScope.launch { repo.setSmsDaily(v) }
    fun setProfile(shop: String, owner: String) = viewModelScope.launch { repo.setProfile(shop, owner) }
}

@Composable
fun MoreScreen(nav: NavHostController) {
    val actor by uz.qarzdaftar.pro.domain.Session.current.collectAsStateWithLifecycle()
    val staffVm: uz.qarzdaftar.pro.feature.staff.StaffViewModel = hiltViewModel()
    val staffCount by staffVm.activeCount.collectAsStateWithLifecycle()
    val all = listOf(
        Triple(Icons.Default.PointOfSale, "Savdo (kassa)", Routes.POS) to Perm.SELL,
        Triple(Icons.Default.History, "Savdo tarixi va qaytarish", Routes.SALES) to Perm.REPORTS,
        Triple(Icons.Default.AccountBalanceWallet, "Kassa va moliya (xarajat, foyda)", Routes.FINANCE) to Perm.FINANCE,
        Triple(Icons.Default.Inventory2, "Mahsulotlar", Routes.PRODUCTS) to Perm.PRODUCTS,
        Triple(Icons.Default.Warehouse, "Ombor (qoldiq, kirim-chiqim)", Routes.INVENTORY) to Perm.PRODUCTS,
        Triple(Icons.Default.Star, "Mijozlar reytingi (CRM)", Routes.CRM) to Perm.REPORTS,
        Triple(Icons.Default.Badge, "Xodimlar va huquqlar", Routes.STAFF) to Perm.STAFF,
        Triple(Icons.Default.DocumentScanner, "Daftardan import (rasm orqali)", Routes.SCAN) to Perm.NEW_DEBT,
        Triple(Icons.AutoMirrored.Filled.ReceiptLong, "Barcha qarzlar", Routes.DEBTS) to null,
        Triple(Icons.Default.CalendarMonth, "To'lov muddatlari (kalendar)", Routes.CALENDAR) to null,
        Triple(Icons.Default.Assessment, "Hisobotlar (PDF, Excel)", Routes.REPORTS) to Perm.REPORTS,
        Triple(Icons.Default.Mic, "Ovozli yordamchi", Routes.VOICE) to null,
        Triple(Icons.Default.Sms, "SMS shablonlari", Routes.SMS_TEMPLATES) to Perm.SETTINGS,
        Triple(Icons.AutoMirrored.Filled.ListAlt, "SMS tarixi", Routes.SMS_LOGS) to Perm.SMS,
        Triple(Icons.Default.Archive, "Arxiv va o'chirilgan mijozlar", Routes.ARCHIVE) to Perm.DEBT_EDIT,
        Triple(Icons.Default.Backup, "Zaxira nusxasi va tiklash", Routes.BACKUP) to Perm.BACKUP,
        Triple(Icons.Default.Security, "Xavfsizlik (PIN, barmoq izi)", Routes.SECURITY) to Perm.SECURITY,
        Triple(Icons.Default.History, "Audit jurnali", Routes.AUDIT) to Perm.AUDIT,
        Triple(Icons.Default.FactCheck, "Ma'lumotlarni tekshirish", Routes.SYSTEM_CHECK) to Perm.AUDIT,
        Triple(Icons.Default.Settings, "Sozlamalar (dizayn, til, ovoz)", Routes.SETTINGS) to Perm.SETTINGS,
        Triple(Icons.Default.Info, "Ilova haqida", Routes.ABOUT) to null,
    )
    val items = all.filter { (_, perm) -> perm == null || actor.can(perm) }.map { it.first }
    ScreenScaffold("Ko'proq") { padding ->
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp)) {
                if (!actor.isOwner) item {
                    Card(Modifier.padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Badge, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(actor.name, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                Text(actor.role.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { uz.qarzdaftar.pro.domain.Session.requestLock() }) { Text("Chiqish") }
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        items.forEachIndexed { i, (icon, label, route) ->
                            MenuRow(icon, label) { nav.navigate(route) }
                            if (i < items.lastIndex) HorizontalDivider()
                        }
                    }
                }
                if (actor.isOwner && staffCount > 0) item {
                    TextButton(onClick = { uz.qarzdaftar.pro.domain.Session.requestLock() }, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Qulflash (xodimga berish)")
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm: SettingsViewModel = hiltViewModel()
    val s by vm.settings.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    var shop by remember(s.shopName) { mutableStateOf(s.shopName) }
    var owner by remember(s.ownerName) { mutableStateOf(s.ownerName) }
    var savedTick by remember { mutableStateOf(0) }
    LaunchedEffect(savedTick) { if (savedTick > 0) snackbar.showSnackbar("Saqlandi") }

    ScreenScaffold("Sozlamalar", onBack = onBack) { padding ->
        ScreenBox {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Profil")
                OutlinedTextField(shop, { shop = it }, label = { Text("Do'kon nomi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(owner, { owner = it }, label = { Text("Ism") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.setProfile(shop, owner); savedTick++ }) { Text("Saqlash") }

                SectionTitle("Interfeys tili")
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(8.dp)) {
                        listOf(false to "O'zbekcha", true to "Русский").forEach { (ru, label) ->
                            Row(Modifier.fillMaxWidth().clickable { vm.setUiLanguage(ru) }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(uz.qarzdaftar.pro.design.Lang.ru == ru, { vm.setUiLanguage(ru) }); Text(label)
                            }
                        }
                    }
                }

                SectionTitle("Dizayn")
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(8.dp)) {
                        ThemeMode.entries.forEach { t ->
                            Row(Modifier.fillMaxWidth().clickable { vm.setTheme(t) }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(s.theme == t, { vm.setTheme(t) }); Text(t.label)
                            }
                        }
                    }
                }

                SectionTitle("Ovoz")
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Nutqni tanish tili", style = MaterialTheme.typography.titleMedium)
                        listOf("uz-UZ" to "O'zbek tili", "ru-RU" to "Русский язык").forEach { (code, label) ->
                            Row(Modifier.fillMaxWidth().clickable { vm.setVoiceLanguage(code) }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(s.voiceLanguage == code, { vm.setVoiceLanguage(code) }); Text(label)
                            }
                        }
                        HorizontalDivider()
                        ToggleRow(
                            "Google ovoz oynasidan foydalanish",
                            "Ilova ichidagi tanish ishlamasa yoqing (ba'zi Samsung va boshqa telefonlarda kerak)",
                            s.voiceSystemDialog,
                        ) { vm.setVoiceSystemDialog(it) }
                        VoicePicker(vm, s)
                        ToggleRow("Ovozli javob", "Natijani ovoz bilan aytish (telefonda o'zbek yoki rus ovozi bo'lsa)", s.voiceReply) { vm.setVoiceReply(it) }
                        Text(
                            "Internetsiz ishlash uchun: Telefon sozlamalari → Google → Ovoz → Oflayn nutqni tanish → kerakli tilni yuklab oling. " +
                                "Agar o'zbek tili uchun oflayn paket bo'lmasa, ovozni tanish uchun internet kerak bo'ladi. Qolgan barcha funksiyalar internetsiz ishlaydi.",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }

                SectionTitle("SMS")
                SmsSettings(vm, s)

                SectionTitle("Eslatmalar")
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        ToggleRow("Kunlik eslatma (09:00)", "Muddati yaqin va o'tgan qarzlar haqida bildirishnoma", s.remindersEnabled) { vm.setReminders(it) }
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
fun AuditScreen(onBack: () -> Unit) {
    val vm: SettingsViewModel = hiltViewModel()
    val log by vm.auditLog.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var type by remember { mutableStateOf<String?>(null) }
    var actor by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val types = remember(log) { log.map { it.entityType }.distinct() }
    val actors = remember(log) { log.map { it.actor.ifBlank { "Egasi" } }.distinct() }
    val shown = log.filter { a ->
        (type == null || a.entityType == type) && (actor == null || a.actor.ifBlank { "Egasi" } == actor) &&
            (query.isBlank() || a.details.contains(query.trim(), ignoreCase = true))
    }
    fun export(format: uz.qarzdaftar.pro.feature.reports.ExportFormat) = scope.launch {
        val f = listOfNotNull(type?.let { entityLabel(it) }, actor, query.trim().ifBlank { null }).joinToString(", ")
        runCatching {
            uz.qarzdaftar.pro.feature.reports.ReportExporter.export(
                context, uz.qarzdaftar.pro.domain.BusinessReports.audit(shown, ::entityLabel, vm.settings.value.shopName, f), format,
            )
        }.onFailure { snackbar.showSnackbar("Hisobot yaratilmadi: ${it.message}") }
    }
    ScreenScaffold("Audit jurnali", onBack = onBack, actions = {
        androidx.compose.material3.IconButton(onClick = { export(uz.qarzdaftar.pro.feature.reports.ExportFormat.XLSX) }) {
            Icon(Icons.Default.TableChart, "Excel")
        }
        androidx.compose.material3.IconButton(onClick = { export(uz.qarzdaftar.pro.feature.reports.ExportFormat.PDF) }) {
            Icon(Icons.Default.PictureAsPdf, "PDF")
        }
    }) { padding ->
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp)) {
                item {
                    Text("Barcha yaratish, o'zgartirish, bekor qilish va tiklash amallari. Jurnal tahrirlanmaydi.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                }
                item {
                    OutlinedTextField(query, { query = it }, label = { Text("Qidirish") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilterChip(type == null, { type = null }, label = { Text("Hammasi") })
                        types.forEach { t -> androidx.compose.material3.FilterChip(type == t, { type = if (type == t) null else t }, label = { Text(entityLabel(t)) }) }
                    }
                }
                if (actors.size > 1) item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilterChip(actor == null, { actor = null }, label = { Text("Hamma xodim") })
                        actors.forEach { a -> androidx.compose.material3.FilterChip(actor == a, { actor = if (actor == a) null else a }, label = { Text(a) }) }
                    }
                }
                item { Text("${shown.size} ta yozuv", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp)) }
                if (shown.isEmpty()) item { Text("Hozircha yozuv yo'q") }
                items(shown.take(500), key = { it.id }) { a ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(a.details)
                        Text("${Dates.formatDayTime(a.createdAt)} · ${entityLabel(a.entityType)} #${a.entityId} · ${a.action}" +
                            (if (a.actor.isNotBlank()) " · ${a.actor}" else ""),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
                if (shown.size > 500) item { Text("Ekranda 500 tasi ko'rsatildi — hammasi Excel/PDF'da", fontSize = 12.sp) }
            }
        }
    }
}

internal fun entityLabel(t: String) = when (t) {
    AuditLogger.CUSTOMER -> "Mijoz"
    AuditLogger.DEBT -> "Qarz"
    AuditLogger.PAYMENT -> "To'lov"
    AuditLogger.SMS -> "SMS"
    AuditLogger.CASH -> "Kassa"
    AuditLogger.STAFF -> "Xodim"
    "product" -> "Mahsulot"
    "sale" -> "Savdo"
    else -> "Sozlama"
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    ScreenScaffold("Ilova haqida", onBack = onBack) { padding ->
        ScreenBox {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ovozli Qarz Daftar Pro", style = MaterialTheme.typography.headlineSmall)
                Text("Versiya ${BuildConfig.VERSION_NAME}")
                SectionTitle("Tayyor bo'limlar")
                Text(
                    "• Mijozlar bazasi: guruhlar, arxiv, o'chirish/tiklash, qidiruv (ism va telefon)\n" +
                        "• Qarzlar: men berdim / men oldim, muddat, qisman to'lov, foizli (kunlik/oylik oddiy foiz), 7 ta holat\n" +
                        "• Ovozli boshqaruv: o'zbekcha (lotin/kirill) va ruscha, tasdiqlash oynasi, bir xil ismlilarni tanlash, takrorlanishdan himoya\n" +
                        "• SMS eslatmalar: 5 ta tahrirlanadigan shablon, tarix, 24 soatlik takror ogohlantirish\n" +
                        "• Kalendar va kunlik bildirishnomalar\n" +
                        "• Shifrlangan baza, PIN, barmoq izi, avtomatik qulflash, audit jurnali\n" +
                        "• Parolli shifrlangan zaxira va tiklash\n" +
                        "• Telefon va planshet uchun moslashuvchan dizayn, yorug'/qorong'i rejim\n" +
                        "• Professional PIN ekrani, ovoz tanlash, avtomatik SMS eslatmalar"
                )
                SectionTitle("Keyingi bosqichlar")
                Text("• Bulutli zaxira va bir nechta telefonda ishlash\n• Kassalar va o'tkazmalar\n• Xodimlar, rollar, bir nechta do'kon")
            }
        }
    }
}


@Composable
private fun VoicePicker(vm: SettingsViewModel, s: AppSettings) {
    val voices by vm.voices.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var rate by remember(s.ttsRate) { mutableStateOf(s.ttsRate.toFloat()) }
    var pitch by remember(s.ttsPitch) { mutableStateOf(s.ttsPitch.toFloat()) }
    val current = voices.firstOrNull { it.name == s.ttsVoice }
    val status by vm.speakerStatus.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            when {
                status.uzbek -> "✓ Javob o'zbek tilida aytiladi" + if (status.engine.contains("rhvoice")) " (RHVoice)" else ""
                status.rhvoiceInstalled -> "RHVoice o'rnatilgan, lekin o'zbek ovozi yuklanmagan. RHVoice'ni ochib, «O'zbek» tilidagi ovozni yuklab oling."
                else -> "Telefoningizda o'zbek ovozi yo'q — javob ruscha talaffuzda aytiladi. Bepul RHVoice o'rnating."
            },
            color = if (status.uzbek) AppColorsBridge.positive() else MaterialTheme.colorScheme.error, fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            if (!status.uzbek) androidx.compose.material3.Button(onClick = {
                val id = uz.qarzdaftar.pro.voice.Speaker.RHVOICE
                val intent = if (status.rhvoiceInstalled) context.packageManager.getLaunchIntentForPackage(id)
                else android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$id"))
                runCatching { context.startActivity(intent!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://f-droid.org/packages/$id/")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }) { Text(if (status.rhvoiceInstalled) "RHVoice'ni ochish" else "O'zbek ovozini o'rnatish") }
            androidx.compose.material3.OutlinedButton(onClick = { vm.recheckVoice() }) { Text("Qayta tekshirish") }
        }
        Text("Javob ovozi", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.layout.Box {
            androidx.compose.material3.OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(current?.label ?: if (voices.isEmpty()) "Telefonda o'zbek/rus ovozi topilmadi" else "Standart ovoz")
            }
            androidx.compose.material3.DropdownMenu(open, { open = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Standart ovoz") }, onClick = { open = false; vm.setTts("", rate.toInt(), pitch.toInt()) })
                voices.forEach { v ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(v.label) },
                        onClick = { open = false; vm.setTts(v.name, rate.toInt(), pitch.toInt()); vm.testVoice(v.name, rate.toInt(), pitch.toInt()) },
                    )
                }
            }
        }
        Text("Tezlik: ${rate.toInt()}%", fontSize = 13.sp)
        androidx.compose.material3.Slider(rate, { rate = it }, valueRange = 60f..160f, steps = 9,
            onValueChangeFinished = { vm.setTts(s.ttsVoice, rate.toInt(), pitch.toInt()) })
        Text("Ohang: ${pitch.toInt()}%", fontSize = 13.sp)
        androidx.compose.material3.Slider(pitch, { pitch = it }, valueRange = 60f..160f, steps = 9,
            onValueChangeFinished = { vm.setTts(s.ttsVoice, rate.toInt(), pitch.toInt()) })
        androidx.compose.material3.FilledTonalButton(onClick = { vm.testVoice(s.ttsVoice, rate.toInt(), pitch.toInt()) }) { Text("▶  Sinab eshitish") }
        Text(
            "Ko'proq ovoz kerak bo'lsa: telefon Sozlamalari → Tizim → Til va kiritish → Matnni nutqqa aylantirish → Google → ovoz ma'lumotlarini o'rnatish. " +
                "Yumshoq ayol ovozi uchun ohangni 110–120% ga qo'ying.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}


@Composable
private fun SmsSettings(vm: SettingsViewModel, s: AppSettings) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val hasTelephony = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEPHONY)
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.setSmsAuto(true)
        else scope.launch { snackbar.showSnackbar("Ruxsat berilmadi — SMS ilovasi orqali yuborish rejimi qoladi") }
    }
    val eskizConfigured by vm.eskizConfigured.collectAsStateWithLifecycle()
    val eskizEmail by vm.eskizEmail.collectAsStateWithLifecycle()
    val eskizMsg by vm.eskizMessage.collectAsStateWithLifecycle()
    var email by remember(eskizEmail) { mutableStateOf(eskizEmail) }
    var password by remember { mutableStateOf("") }
    var from by remember(s.eskizFrom) { mutableStateOf(s.eskizFrom) }
    var testPhone by remember { mutableStateOf("") }
    val eskizMode = s.smsProvider == "ESKIZ"
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("Yuborish usuli", style = MaterialTheme.typography.titleMedium)
            listOf("SIM" to "Telefon SIM-kartasidan", "ESKIZ" to "Eskiz.uz SMS xizmati (internet orqali)").forEach { (code, label) ->
                Row(Modifier.fillMaxWidth().clickable { vm.setSmsProvider(code) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(s.smsProvider == code, { vm.setSmsProvider(code) }); Text(label)
                }
            }
            if (eskizMode) {
                Text(
                    "eskiz.uz saytida ro'yxatdan o'ting va balansni to'ldiring. Login – email, parol – kabinetdagi API kalit (secret key). " +
                        "Eskiz har bir SMS shablonini moderatsiyadan o'tkazadi: «SMS shablonlari»dagi matnlarni Eskiz kabinetida tasdiqlating.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(email, { email = it }, label = { Text("Eskiz email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text(if (eskizConfigured) "Parol (o'zgartirish uchun)" else "Parol / API kalit") },
                    singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(from, { from = it }, label = { Text("Jo'natuvchi nomi (nickname)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    androidx.compose.material3.Button(
                        enabled = email.isNotBlank() && (password.isNotBlank() || eskizConfigured),
                        onClick = { vm.saveEskiz(email, password, from); password = "" },
                    ) { Text("Saqlash va tekshirish") }
                    if (eskizConfigured) androidx.compose.material3.TextButton(onClick = { vm.removeEskiz() }) { Text("Uzish") }
                }
                if (eskizConfigured) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(testPhone, { testPhone = it }, label = { Text("Sinov uchun raqam") }, singleLine = true, modifier = Modifier.weight(1f))
                        androidx.compose.material3.TextButton(enabled = testPhone.length >= 9, onClick = { vm.testSms(testPhone) }) { Text("Sinash") }
                    }
                }
                eskizMsg?.let { Text(it, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
            }
            HorizontalDivider()
            ToggleRow(
                "Avtomatik yuborish",
                when {
                    eskizMode -> if (eskizConfigured) "SMS ilovasini ochmasdan, Eskiz orqali bir tugma bilan yuboriladi" else "Avval Eskiz login va parolini kiriting"
                    !uz.qarzdaftar.pro.BuildConfig.SIM_SMS -> "Google Play versiyasida SIM-kartadan avtomatik yuborish yo'q. Eskiz.uz'ni tanlang yoki SMS ilovasi orqali yuboring."
                    !hasTelephony -> "Bu qurilmada SIM-karta/telefon moduli yo'q"
                    else -> "SMS ilovasini ochmasdan, bir tugma bilan yuboriladi (SIM-kartangizdan, operator narxida)"
                },
                s.smsAutoSend, enabled = if (eskizMode) eskizConfigured else hasTelephony && uz.qarzdaftar.pro.BuildConfig.SIM_SMS,
            ) { on ->
                if (!on) vm.setSmsAuto(false)
                else if (eskizMode) vm.setSmsAuto(true)
                else if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED) vm.setSmsAuto(true)
                else launcher.launch(android.Manifest.permission.SEND_SMS)
            }
            if (s.smsAutoSend) {
                HorizontalDivider()
                ToggleRow(
                    "Har kuni avtomatik eslatma (09:00)",
                    "Muddati o'tgan qarzdorlarga – 3 kunda bir marta; ertaga to'lashi kerak bo'lganlarga – bir marta. Kuniga ko'pi bilan 25 ta SMS.",
                    s.smsDailyReminders,
                ) { vm.setSmsDaily(it) }
            }
            Text(
                "Faqat «SMS eslatmalar» yoqilgan va telefoni kiritilgan mijozlarga yuboriladi. Har bir SMS «SMS tarixi»da saqlanadi.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}


private object AppColorsBridge {
    @Composable fun positive() = uz.qarzdaftar.pro.design.AppColors.finance.positive
}
