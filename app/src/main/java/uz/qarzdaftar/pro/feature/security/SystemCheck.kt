package uz.qarzdaftar.pro.feature.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.Text
import uz.qarzdaftar.pro.domain.CheckResult
import uz.qarzdaftar.pro.domain.Integrity
import javax.inject.Inject

@HiltViewModel
class SystemCheckViewModel @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) : ViewModel() {
    val results = MutableStateFlow<List<CheckResult>?>(null)
    val running = MutableStateFlow(false)
    val checkedAt = MutableStateFlow(0L)

    fun run() = viewModelScope.launch {
        if (running.value) return@launch
        running.value = true
        val r = withContext(Dispatchers.IO) {
            val sqlite = runCatching {
                db.openHelper.writableDatabase.query("PRAGMA integrity_check").use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
            }.getOrElse { listOf("Tekshirib bo'lmadi: ${it.message}") }
            val fk = runCatching {
                db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { c ->
                    buildList { while (c.moveToNext()) add("${c.getString(0)}: bog'liq yozuv topilmadi (qator ${c.getLong(1)})") }
                }
            }.getOrElse { listOf("Tekshirib bo'lmadi: ${it.message}") }
            val products = db.catalog().allProducts()
            val sums = products.associate { it.id to db.catalog().movementSum(it.id) }
            val sales = db.sales().allSales()
            val debts = db.debts().allDebts()
            listOf(
                CheckResult("Baza fayli (SQLite)", 1, sqlite.filter { it != "ok" }),
                CheckResult("Bog'liqliklar", 1, fk.take(20)),
                Integrity.stock(products, sums),
                Integrity.saleTotals(sales, db.sales().allItems()),
                Integrity.saleDebts(sales, debts),
                Integrity.overpaid(debts, db.debts().allPayments()),
                Integrity.saleCash(sales, db.finance().all()),
            )
        }
        results.value = r
        checkedAt.value = Dates.now()
        audit.log(AuditLogger.SETTINGS, 0, "integrity", "Tizim tekshiruvi: " + if (r.all { it.ok }) "hammasi joyida" else "${r.count { !it.ok }} ta muammo")
        running.value = false
    }
}

@Composable
fun SystemCheckScreen(onBack: () -> Unit) {
    val vm: SystemCheckViewModel = hiltViewModel()
    val results by vm.results.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val at by vm.checkedAt.collectAsStateWithLifecycle()
    val fin = AppColors.finance
    LaunchedEffect(Unit) { vm.run() }
    ScreenScaffold("Ma'lumotlarni tekshirish", onBack = onBack) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        "Ilova baza, ombor, cheklar, nasiya, to'lovlar va kassa bir-biriga mos kelishini tekshiradi. Hech narsa o'zgartirilmaydi.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { vm.run() }, enabled = !running) { Text("Qayta tekshirish") }
                        Spacer(Modifier.width(12.dp))
                        if (running) CircularProgressIndicator()
                        else if (at > 0) Text(Dates.formatDayTime(at), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                results?.let { list ->
                    item {
                        val bad = list.count { !it.ok }
                        Text(
                            if (bad == 0) "Hammasi joyida ✅" else "$bad ta tekshiruvda muammo bor",
                            fontWeight = FontWeight.Bold, color = if (bad == 0) fin.positive else fin.negative,
                        )
                    }
                    items(list) { r ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (r.ok) Icons.Default.CheckCircle else Icons.Default.Warning, null, tint = if (r.ok) fin.positive else fin.negative)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(r.title, fontWeight = FontWeight.SemiBold)
                                        Text("Tekshirildi: ${r.checked}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                r.problems.forEach { Text("• $it", fontSize = 13.sp, color = fin.negative, modifier = Modifier.padding(top = 4.dp)) }
                            }
                        }
                    }
                    if (list.any { !it.ok }) item {
                        Text(
                            "Muammo bo'lsa: hech narsani o'chirmang, avval zaxira nusxa oling. Topilgan yozuvlarni ko'rsatilgan chek yoki mahsulot bo'yicha tekshiring.",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
