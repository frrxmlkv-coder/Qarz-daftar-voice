package uz.qarzdaftar.pro.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Calc
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.RatesRepository
import uz.qarzdaftar.pro.data.RatesState
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.Navy
import uz.qarzdaftar.pro.design.NavyLight
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

@HiltViewModel
class RatesViewModel @Inject constructor(private val repo: RatesRepository) : ViewModel() {
    val state = repo.state.stateIn(viewModelScope, SharingStarted.Eagerly, RatesState())
    val loading = MutableStateFlow(false)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    init {
        // Kurs 3 soatdan eski bo'lsa avtomatik yangilanadi
        viewModelScope.launch {
            val s = repo.state.first()
            if (System.currentTimeMillis() - s.fetchedAt > 3 * 3600_000L) refresh(silent = s.rates.isNotEmpty())
        }
    }

    fun refresh(silent: Boolean = false) = viewModelScope.launch {
        loading.value = true
        repo.refresh()
            .onSuccess { if (!silent) _events.emit("Kurs yangilandi") }
            .onFailure { if (!silent) _events.emit("Internet yo'q yoki sayt javob bermadi — oxirgi saqlangan kurs ko'rsatilmoqda") }
        loading.value = false
    }

    fun setCustom(rate: BigDecimal?) = viewModelScope.launch { repo.setCustomUsd(rate) }
}

@Composable
fun RatesScreen() {
    val vm: RatesViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val fin = AppColors.finance
    var editCustom by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    ScreenScaffold(
        "Valyuta kursi",
        actions = {
            if (loading) CircularProgressIndicator(Modifier.size(22.dp).padding(end = 4.dp), strokeWidth = 2.dp)
            else IconButton(onClick = { vm.refresh() }) { Icon(Icons.Default.Refresh, "Yangilash") }
        },
    ) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { UsdHeader(s) { editCustom = true } }
                item { Converter(s.usd) }
                item { SectionTitle("Markaziy bank kurslari" + if (s.date.isNotBlank()) " · ${s.date}" else "") }
                if (s.rates.isEmpty()) item {
                    Text(
                        if (loading) "Yuklanmoqda…" else "Kurs hali yuklanmagan. Internetni yoqib, ↻ tugmasini bosing.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (s.rates.isNotEmpty()) item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column {
                            s.rates.forEachIndexed { i, r ->
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(r.code, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                                    Spacer(Modifier.size(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(r.name, fontWeight = FontWeight.SemiBold)
                                        Text("1 ${r.code}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("${Calc.format(r.rate)} so'm", fontWeight = FontWeight.Bold)
                                        if (r.diff.signum() != 0) Text(
                                            (if (r.diff.signum() > 0) "▲ +" else "▼ ") + Calc.format(r.diff),
                                            fontSize = 12.sp, color = if (r.diff.signum() > 0) fin.positive else fin.negative,
                                        )
                                    }
                                }
                                if (i < s.rates.lastIndex) HorizontalDivider()
                            }
                        }
                    }
                }
                if (s.fetchedAt > 0) item {
                    Text("Yangilangan: ${Dates.formatDayTime(s.fetchedAt)} · Manba: O'zbekiston Respublikasi Markaziy banki (cbu.uz)",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (editCustom) {
        var text by remember { mutableStateOf(s.customUsd?.let { Calc.format(it).replace(" ", "") } ?: "") }
        AlertDialog(
            onDismissRequest = { editCustom = false },
            title = { Text("O'z kursingiz (1 \$)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bozor yoki do'koningiz kursini kiriting. Konvertor shu kursni ishlatadi. Bo'sh qoldirsangiz – Markaziy bank kursi.", fontSize = 13.sp)
                    OutlinedTextField(text, { text = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, singleLine = true,
                        label = { Text("so'm") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.setCustom(text.replace(',', '.').toBigDecimalOrNull()); editCustom = false }) { Text("Saqlash") }
            },
            dismissButton = {
                TextButton(onClick = { vm.setCustom(null); editCustom = false }) { Text("Rasmiy kurs") }
            },
        )
    }
}

@Composable
private fun UsdHeader(s: RatesState, onEdit: () -> Unit) {
    val official = s.rates.firstOrNull { it.code == "USD" }
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(Navy, NavyLight, Color(0xFF2E7D32))))
            .padding(20.dp)
    ) {
        Column {
            Text("1 AQSh dollari", color = Color.White.copy(alpha = 0.75f))
            Text(s.usd?.let { "${Calc.format(it)} so'm" } ?: "—", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    s.customUsd != null -> "O'z kursingiz · rasmiy: ${official?.let { Calc.format(it.rate) } ?: "—"}"
                    official != null -> "Markaziy bank kursi · ${s.date}"
                    else -> "Kurs yuklanmagan"
                },
                color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp,
            )
            TextButton(onClick = onEdit, modifier = Modifier.padding(top = 4.dp)) {
                Text("O'z kursimni kiritish", color = Color.White)
            }
        }
    }
}

@Composable
private fun Converter(usd: BigDecimal?) {
    var somToUsd by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("100") }
    val value = input.replace(" ", "").replace(',', '.').toBigDecimalOrNull()
    val result = if (usd == null || value == null) null
    else if (somToUsd) value.divide(usd, 2, RoundingMode.HALF_UP) else value.multiply(usd).setScale(0, RoundingMode.HALF_UP)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Konvertor", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                input, { input = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, singleLine = true,
                label = { Text(if (somToUsd) "So'm" else "Dollar") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    result?.let { if (somToUsd) "\$ ${Calc.format(it)}" else "${Calc.format(it)} so'm" } ?: "Kurs kerak",
                    fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    somToUsd = !somToUsd
                    input = result?.let { if (somToUsd) it.setScale(0, RoundingMode.HALF_UP).toPlainString() else it.toPlainString() } ?: input
                }) { Icon(Icons.Default.SwapVert, "Almashtirish") }
            }
        }
    }
}
