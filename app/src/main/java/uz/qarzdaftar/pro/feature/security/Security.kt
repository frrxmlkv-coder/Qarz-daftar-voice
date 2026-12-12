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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    suspend fun verify(pin: String) = repo.verifyPin(pin)
    suspend fun lockedUntil() = repo.lockedUntil()
    fun setPin(pin: String) = viewModelScope.launch { repo.setPin(pin); audit.log(AuditLogger.SETTINGS, 0, "pin", "PIN-kod o'rnatildi/o'zgartirildi") }
    fun removePin() = viewModelScope.launch { repo.removePin(); audit.log(AuditLogger.SETTINGS, 0, "pin", "PIN-kod o'chirildi") }
    fun setBiometric(v: Boolean) = viewModelScope.launch { repo.setBiometric(v) }
    fun setAutoLock(m: Int) = viewModelScope.launch { repo.setAutoLock(m) }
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

/** 4 xonali PIN klaviaturasi. */
@Composable
fun PinPad(title: String, subtitle: String?, error: String?, onComplete: (String) -> Unit, extra: (@Composable () -> Unit)? = null) {
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(error) { if (error != null) pin = "" }
    Column(
        Modifier.fillMaxWidth().widthIn(max = 360.dp).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                Box(Modifier.size(16.dp).clip(CircleShape).background(
                    if (i < pin.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(error ?: " ", color = AppColors.finance.negative, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                row.forEach { k ->
                    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                        when (k) {
                            "" -> extra?.invoke()
                            "<" -> IconButton(onClick = { pin = pin.dropLast(1) }, modifier = Modifier.size(72.dp)) {
                                Icon(Icons.AutoMirrored.Filled.Backspace, "O'chirish")
                            }
                            else -> Surface(
                                shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(72.dp).clip(CircleShape).clickable {
                                    if (pin.length < 4) {
                                        pin += k
                                        if (pin.length == 4) { val p = pin; onComplete(p) }
                                    }
                                },
                            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(k, fontSize = 26.sp, fontWeight = FontWeight.SemiBold) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LockScreen(biometricEnabled: Boolean, onUnlocked: () -> Unit) {
    val vm: SecurityViewModel = hiltViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val canBio = biometricEnabled && biometricAvailable(context)
    LaunchedEffect(Unit) { if (canBio) (context as? FragmentActivity)?.let { showBiometric(it, onUnlocked) } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        PinPad(
            title = "PIN-kodni kiriting", subtitle = null, error = error,
            onComplete = { pin ->
                scope.launch {
                    val until = vm.lockedUntil()
                    if (until > System.currentTimeMillis()) {
                        error = "Ko'p xato urinish. ${(until - System.currentTimeMillis()) / 1000 + 1} soniyadan keyin urinib ko'ring"
                        return@launch
                    }
                    if (vm.verify(pin)) onUnlocked() else { error = "PIN-kod noto'g'ri"; delay(50) }
                }
            },
            extra = {
                if (canBio) IconButton(onClick = { (context as? FragmentActivity)?.let { showBiometric(it, onUnlocked) } }, modifier = Modifier.size(72.dp)) {
                    Icon(Icons.Default.Fingerprint, "Barmoq izi", modifier = Modifier.size(36.dp))
                }
            },
        )
    }
}

/** PIN o'rnatish: ikki marta kiritiladi. */
@Composable
fun SetPinDialog(onSet: (String) -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
        text = {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                PinPad(
                    title = if (first == null) "Yangi PIN-kod" else "PIN-kodni takrorlang",
                    subtitle = "4 ta raqam", error = error,
                    onComplete = { p ->
                        val f = first
                        when {
                            f == null -> { first = p; error = null }
                            f == p -> onSet(p)
                            else -> { first = null; error = "Mos kelmadi. Qaytadan kiriting" }
                        }
                    },
                )
            }
        },
    )
}

@Composable
fun SecurityScreen(onBack: () -> Unit) {
    val vm: SecurityViewModel = hiltViewModel()
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var setting by remember { mutableStateOf(false) }
    val bioAvailable = biometricAvailable(context)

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
                                if (bioAvailable) "Telefon biometrikasi" else "Bu telefonda biometrika sozlanmagan",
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
