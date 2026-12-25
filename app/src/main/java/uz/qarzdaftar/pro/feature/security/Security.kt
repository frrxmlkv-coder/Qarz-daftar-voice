package uz.qarzdaftar.pro.feature.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import uz.qarzdaftar.pro.design.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.data.AppSettings
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import javax.inject.Inject

@HiltViewModel
class SecurityViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val audit: AuditLogger,
    private val findStaff: uz.qarzdaftar.pro.domain.usecase.FindStaffByPinUseCase,
    private val staffDao: uz.qarzdaftar.pro.database.StaffDao,
) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    /** Faol xodimlar soni: bor bo'lsa barmoq izi o'chiriladi (telefonda xodim barmog'i ham bo'lishi mumkin). */
    val staffCount = staffDao.observeActiveCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 2)
    val events = _events

    suspend fun staffByPin(pin: String) = findStaff(pin)
    suspend fun hasStaff() = staffDao.active().isNotEmpty()

    suspend fun verify(pin: String) = repo.verifyPin(pin)
    suspend fun lockedUntil() = repo.lockedUntil()
    fun setPin(pin: String) = viewModelScope.launch {
        if (findStaff(pin) != null) { _events.emit("Bu PIN xodimda bor — boshqasini tanlang"); return@launch }
        repo.setPin(pin); audit.log(AuditLogger.SETTINGS, 0, "pin", "PIN-kod o'rnatildi/o'zgartirildi")
    }
    fun removePin() = viewModelScope.launch {
        if (staffCount.value > 0) { _events.emit("Xodimlar bor — avval ularni faolsizlantiring. Aks holda istalgan kishi egasi bo'lib kiradi"); return@launch }
        repo.removePin(); audit.log(AuditLogger.SETTINGS, 0, "pin", "PIN-kod o'chirildi")
    }
    fun setBiometric(v: Boolean) = viewModelScope.launch { repo.setBiometric(v) }
    fun setAutoLock(m: Int) = viewModelScope.launch { repo.setAutoLock(m) }
    fun setSecureScreen(v: Boolean) = viewModelScope.launch { repo.setSecureScreen(v) }
}

fun biometricAvailable(context: android.content.Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

fun showBiometric(activity: FragmentActivity, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Qarz Daftar Pro")
        .setSubtitle("Barmoq izi bilan kirish")
        .setNegativeButtonText("PIN-kod")
        .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
        .build()
    prompt.authenticate(info)
}

@Composable
fun LockScreen(biometricEnabled: Boolean, onUnlocked: () -> Unit) {
    val vm: SecurityViewModel = hiltViewModel()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var errorSignal by remember { mutableIntStateOf(0) }
    var success by remember { mutableStateOf(false) }
    var lockedSeconds by remember { mutableIntStateOf(0) }
    var forgot by remember { mutableStateOf(false) }
    val staffCount by vm.staffCount.collectAsStateWithLifecycle()
    val canBio = biometricEnabled && biometricAvailable(context) && staffCount == 0

    fun unlockAnimated(actor: uz.qarzdaftar.pro.domain.Actor = uz.qarzdaftar.pro.domain.Session.OWNER) = scope.launch {
        uz.qarzdaftar.pro.domain.Session.set(actor); success = true; delay(220); onUnlocked()
    }

    LaunchedEffect(Unit) {
        val until = vm.lockedUntil()
        val now = System.currentTimeMillis()
        lockedSeconds = if (until > now) ((until - now) / 1000 + 1).toInt() else 0
        if (canBio && !vm.hasStaff() && lockedSeconds == 0) (context as? FragmentActivity)?.let { showBiometric(it) { unlockAnimated() } }
    }
    LaunchedEffect(lockedSeconds) {
        if (lockedSeconds > 0) { delay(1000); lockedSeconds -= 1 }
    }

    val name = settings.ownerName.trim()
    PinScreen(
        title = if (name.isNotEmpty()) "${greeting()}, $name" else greeting(),
        subtitle = (settings.shopName.ifBlank { "Qarz Daftar Pro" }) + if (staffCount > 0) " · O'z PIN-kodingizni kiriting" else " · PIN-kodni kiriting",
        errorText = error,
        errorSignal = errorSignal,
        successSignal = success,
        lockedSeconds = lockedSeconds,
        showBiometric = canBio,
        onBiometric = { (context as? FragmentActivity)?.let { showBiometric(it) { unlockAnimated() } } },
        footer = { PinTextButton("PIN-kodni unutdingizmi?") { forgot = true } },
        onComplete = { pin ->
            scope.launch {
                val until = vm.lockedUntil()
                if (until > System.currentTimeMillis()) {
                    lockedSeconds = ((until - System.currentTimeMillis()) / 1000 + 1).toInt()
                    errorSignal++
                    return@launch
                }
                val staff = vm.staffByPin(pin)
                if (staff != null) unlockAnimated(staff)
                else if (vm.verify(pin)) unlockAnimated()
                else {
                    val u2 = vm.lockedUntil()
                    if (u2 > System.currentTimeMillis()) lockedSeconds = ((u2 - System.currentTimeMillis()) / 1000 + 1).toInt()
                    error = "PIN-kod noto'g'ri"
                    errorSignal++
                }
            }
        },
    )
    if (forgot) {
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text("PIN-kodni tiklash") },
            text = {
                Text(
                    "Xavfsizlik uchun PIN-kodni ilova ichida tiklab bo'lmaydi — aks holda begona odam ham kira olardi.\n\n" +
                        (if (canBio) "• Barmoq izi orqali kiring va Xavfsizlik bo'limida yangi PIN o'rnating.\n" else "") +
                        "• Agar zaxira nusxangiz bo'lsa: ilovani o'chirib qayta o'rnating va «Zaxira nusxasi → Tiklash» orqali ma'lumotlarni qaytaring.\n" +
                        "• 5 marta xato kiritilganda ilova vaqtincha bloklanadi."
                )
            },
            confirmButton = { TextButton(onClick = { forgot = false }) { Text("Tushunarli") } },
        )
    }
}

/** PIN o'rnatish: to'liq ekranda, ikki marta kiritiladi. */
@Composable
fun SetPinDialog(onSet: (String) -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorSignal by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) }
    var success by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // key(step) – ikkinchi bosqichda nuqtalar tozalanadi
        androidx.compose.runtime.key(step) {
            PinScreen(
                title = if (first == null) "Yangi PIN-kod" else "PIN-kodni tasdiqlang",
                subtitle = if (first == null) "$PIN_LENGTH xonali kod o'ylab toping. Tug'ilgan yil yoki 1234 kabi oson kodlardan saqlaning."
                else "Xuddi shu kodni yana bir marta kiriting",
                errorText = error, errorSignal = errorSignal, successSignal = success,
                footer = { PinTextButton("Bekor qilish", onDismiss) },
                onComplete = { p ->
                    val f = first
                    when {
                        f == null && isWeakPin(p) -> { error = "Bu kod juda oson. Boshqasini tanlang"; errorSignal++ }
                        f == null -> { first = p; error = null; step++ }
                        f == p -> scope.launch { success = true; delay(250); onSet(p) }
                        else -> { first = null; error = "Kodlar mos kelmadi. Qaytadan boshlang"; step++; errorSignal++ }
                    }
                },
            )
        }
    }
}

/** 0000, 1111, 1234, 4321 kabi oson kodlar. */
fun isWeakPin(p: String): Boolean {
    if (p.toSet().size == 1) return true
    val d = p.map { it - '0' }
    val asc = d.zipWithNext().all { (a, b) -> b - a == 1 }
    val desc = d.zipWithNext().all { (a, b) -> a - b == 1 }
    return asc || desc
}

@Composable
fun SecurityScreen(onBack: () -> Unit) {
    val vm: SecurityViewModel = hiltViewModel()
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var setting by remember { mutableStateOf(false) }
    val staffCount by vm.staffCount.collectAsStateWithLifecycle()
    val bioAvailable = biometricAvailable(context) && staffCount == 0
    val snackbar = uz.qarzdaftar.pro.navigation.LocalSnackbar.current
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    ScreenScaffold("Xavfsizlik", onBack = onBack) { padding ->
        ScreenBox {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp)) {
                        ToggleRow("PIN-kod bilan himoya", if (s.pinEnabled) "Yoqilgan" else "O'chiq", s.pinEnabled) { on ->
                            if (on) setting = true else vm.removePin()
                        }
                        if (s.pinEnabled) {
                            TextButton(onClick = { setting = true }) { Text("PIN-kodni o'zgartirish") }
                            HorizontalDivider()
                            ToggleRow(
                                "Barmoq izi / yuz bilan kirish",
                                when {
                                    staffCount > 0 -> "Xodimlar bor — faqat PIN bilan kiriladi"
                                    bioAvailable -> "Telefon biometrikasi"
                                    else -> "Bu telefonda biometrika sozlanmagan"
                                },
                                s.biometricEnabled && bioAvailable, enabled = bioAvailable,
                            ) { vm.setBiometric(it) }
                        }
                    }
                }
                if (s.pinEnabled) {
                    SectionTitle("Avtomatik qulflash")
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(8.dp)) {
                            listOf(0 to "Darhol", 1 to "1 daqiqadan keyin", 5 to "5 daqiqadan keyin", 15 to "15 daqiqadan keyin").forEach { (m, label) ->
                                Row(Modifier.fillMaxWidth().clickable { vm.setAutoLock(m) }, verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(s.autoLockMinutes == m, { vm.setAutoLock(m) })
                                    Text(label)
                                }
                            }
                        }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        ToggleRow(
                            "Ekran tasvirini himoyalash",
                            "Skrinshot olishni taqiqlash va so'nggi ilovalar ro'yxatida ma'lumotlarni yashirish",
                            s.secureScreen,
                        ) { vm.setSecureScreen(it) }
                    }
                }
                SectionTitle("Ma'lumotlar himoyasi")
                Text(
                    "• Ma'lumotlar bazasi SQLCipher (AES-256) bilan shifrlangan, kalit Android Keystore'da saqlanadi.\n" +
                        "• PIN-kod ochiq holda saqlanmaydi (PBKDF2 xesh).\n" +
                        "• 5 marta noto'g'ri PIN – vaqtincha bloklash.\n" +
                        "• Qarz va to'lovlar o'chirilmaydi, bekor qilinadi – audit jurnalida saqlanadi.\n" +
                        "• Zaxira fayli parol bilan shifrlanadi.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (setting) SetPinDialog(onSet = { vm.setPin(it); setting = false }, onDismiss = { setting = false })
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked, onChange, enabled = enabled)
    }
}
