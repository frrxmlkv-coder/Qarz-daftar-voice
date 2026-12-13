package uz.qarzdaftar.pro.feature.onboarding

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import uz.qarzdaftar.pro.design.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.design.Navy
import uz.qarzdaftar.pro.design.NavyLight
import uz.qarzdaftar.pro.feature.security.SetPinDialog
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val sms: uz.qarzdaftar.pro.data.SmsRepository,
) : ViewModel() {
    fun finish(shop: String, owner: String, voiceLang: String, pin: String?, onDone: () -> Unit) = viewModelScope.launch {
        runCatching { sms.applyLanguage(uz.qarzdaftar.pro.design.Lang.ru) }
        settings.setVoiceLanguage(voiceLang)
        if (pin != null) settings.setPin(pin)
        settings.completeOnboarding(shop, owner)
        onDone()
    }
}

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val vm: OnboardingViewModel = hiltViewModel()
    var step by remember { mutableIntStateOf(0) }
    var shop by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf("") }
    var lang by remember { mutableStateOf("uz-UZ") }
    var pin by remember { mutableStateOf<String?>(null) }
    var pinDialog by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Navy, NavyLight))).safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(20.dp).clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Qadam ${step + 1} / 3", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            when (step) {
                0 -> {
                    Text("Ovozli Qarz Daftar Pro", style = MaterialTheme.typography.headlineSmall)
                    Text("Do'kon va tadbirkorlar uchun qarzlarni boshqarish. Internetsiz ishlaydi.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "O'zbekcha", true to "Русский").forEach { (ru, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = uz.qarzdaftar.pro.design.Lang.ru == ru,
                                onClick = { uz.qarzdaftar.pro.design.Lang.set(ru); lang = if (ru) "ru-RU" else "uz-UZ" },
                                label = { Text(label) },
                            )
                        }
                    }
                    Feature(Icons.Default.Mic, "Ovoz bilan yozing", "«Alisherga 50 ming qarz yoz» — tasdiqlab saqlaysiz")
                    Feature(Icons.Default.CalendarMonth, "Muddatlarni nazorat qiling", "Muddati yaqin va o'tgan qarzlar haqida eslatma")
                    Feature(Icons.Default.Sms, "SMS eslatmalar", "Tayyor shablonlar, tarix va takrorlanishdan himoya")
                    Feature(Icons.Default.Lock, "Xavfsiz", "Shifrlangan baza, PIN-kod va barmoq izi")
                    Button(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Boshlash") }
                }
                1 -> {
                    Text("Do'kon ma'lumotlari", style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(shop, { shop = it }, label = { Text("Do'kon nomi (SMS oxirida chiqadi)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(owner, { owner = it }, label = { Text("Ismingiz") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth())
                    Text("Ovozli buyruqlar tili", fontWeight = FontWeight.SemiBold)
                    listOf("uz-UZ" to "O'zbek tili", "ru-RU" to "Русский язык").forEach { (code, label) ->
                        Row(Modifier.fillMaxWidth().clickable { lang = code }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(lang == code, { lang = code }); Text(label)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { step = 0 }, modifier = Modifier.weight(1f)) { Text("Orqaga") }
                        Button(onClick = { step = 2 }, modifier = Modifier.weight(1f)) { Text("Davom etish") }
                    }
                }
                else -> {
                    Text("Himoya", style = MaterialTheme.typography.headlineSmall)
                    Text("Ilovani PIN-kod bilan himoyalashni tavsiya qilamiz — moliyaviy ma'lumotlar begona qo'lga tushmasin.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (pin == null) OutlinedButton(onClick = { pinDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("PIN-kod o'rnatish") }
                    else Text("✓ PIN-kod o'rnatildi", color = Color(0xFF2E7D32), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { step = 1 }, modifier = Modifier.weight(1f)) { Text("Orqaga") }
                        Button(onClick = { vm.finish(shop, owner, lang, pin, onDone) }, modifier = Modifier.weight(1f)) {
                            Text(if (pin == null) "PIN'siz davom etish" else "Tayyor")
                        }
                    }
                }
            }
        }
    }
    if (pinDialog) SetPinDialog(onSet = { pin = it; pinDialog = false }, onDismiss = { pinDialog = false })
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
