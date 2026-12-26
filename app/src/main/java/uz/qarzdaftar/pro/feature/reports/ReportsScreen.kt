package uz.qarzdaftar.pro.feature.reports

import android.content.Context
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import uz.qarzdaftar.pro.design.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.PdfReport
import uz.qarzdaftar.pro.core.ShareFile
import uz.qarzdaftar.pro.core.XlsxWriter
import uz.qarzdaftar.pro.core.XCell
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.Ledger
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.domain.DebtorFilter
import uz.qarzdaftar.pro.domain.Report
import uz.qarzdaftar.pro.domain.Reports
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

enum class ReportKind(val label: String, val business: Boolean = false) {
    DEBTORS("Qarzdorlar"), DEBTS("Qarzlar ro'yxati"), MONTHLY("Oylik hisobot"),
    SALES("Savdo", true), PRODUCTS("Tovarlar reytingi", true), PNL("Foyda-zarar", true), STOCK("Ombor", true), CASH("Kassa", true),
}
enum class ExportFormat { PDF, XLSX }

/** Hisobotni faylga yozadi va ulashish oynasini ochadi. */
object ReportExporter {
    /** Hisobot matnlarini interfeys tiliga o'giradi (raqamlar o'zgarmaydi). */
    private fun Report.localized(): Report {
        val tr: (String) -> String = { uz.qarzdaftar.pro.design.tr(it) }
        fun XCell.loc(): XCell = if (this is XCell.Text) XCell.Text(tr(v)) else this
        return copy(
            title = tr(title), subtitle = tr(subtitle), footer = footer?.let(tr),
            columns = columns.map { it.copy(title = tr(it.title)) },
            rows = rows.map { r -> r.map { it.loc() } }, totals = totals?.map { it.loc() },
        )
    }

    suspend fun export(context: Context, report: Report, format: ExportFormat) {
        val r = report.localized()
        val file = withContext(Dispatchers.IO) {
            val base = ShareFile.safeName("${r.title}_${LocalDate.now()}")
            val dir = ShareFile.reportsDir(context)
            when (format) {
                ExportFormat.PDF -> File(dir, "$base.pdf").also {
                    PdfReport.write(it, r.title, r.subtitle, r.columns, r.pdfRows(), r.pdfTotals(), r.footer, r.signatures)
                }
                ExportFormat.XLSX -> File(dir, "$base.xlsx").also {
                    val rows = r.rows + listOfNotNull(r.totals)
                    XlsxWriter.write(it, r.title, r.columns.map { c -> c.title }, rows, r.excelWidths)
                }
            }
        }
        ShareFile.share(context, file, if (format == ExportFormat.PDF) ShareFile.PDF else ShareFile.XLSX, r.title)
    }
}

@HiltViewModel
class ReportsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val debts: DebtRepository,
    private val settings: SettingsRepository,
    private val commerce: uz.qarzdaftar.pro.data.CommerceRepository,
    private val salesDao: uz.qarzdaftar.pro.database.SalesDao,
    private val financeDao: uz.qarzdaftar.pro.database.FinanceDao,
) : ViewModel() {
    val ledger = debts.ledger.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** Biznes hisobotlari uchun davr (kun). */
    val days = MutableStateFlow(30)
    val kind = MutableStateFlow(ReportKind.DEBTORS)
    val debtorFilter = MutableStateFlow(DebtorFilter.ALL)
    val months = MutableStateFlow(12)
    val period = MutableStateFlow(0) // 0 – hammasi, 30, 90, 365 kun
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    suspend fun build(l: Ledger): Report {
        val shop = settings.current().shopName
        return when (kind.value) {
            ReportKind.DEBTORS -> Reports.debtors(l, debtorFilter.value, shop)
            ReportKind.DEBTS -> Reports.allDebts(l, period.value.takeIf { it > 0 }?.let { Dates.today().minusDays(it.toLong()) }, shop)
            ReportKind.MONTHLY -> Reports.monthly(l, months.value, shop)
            else -> {
                val to = Dates.today()
                val from = to.minusDays((days.value - 1).toLong())
                when (kind.value) {
                    ReportKind.SALES -> uz.qarzdaftar.pro.domain.BusinessReports.sales(commerce.saleSummaries.first(), from, to, shop)
                    ReportKind.PRODUCTS -> uz.qarzdaftar.pro.domain.BusinessReports.products(commerce.saleSummaries.first(), from, to, shop)
                    ReportKind.PNL -> uz.qarzdaftar.pro.domain.BusinessReports.profitLoss(
                        salesDao.observeSales().first(), salesDao.observeReturns().first(), financeDao.observeEntries().first(), from, to, shop,
                    )
                    ReportKind.STOCK -> uz.qarzdaftar.pro.domain.BusinessReports.stock(commerce.products.first().map { it.product }, shop)
                    else -> uz.qarzdaftar.pro.domain.BusinessReports.cash(financeDao.observeEntries().first(), from, to, shop)
                }
            }
        }
    }

    fun export(format: ExportFormat) = viewModelScope.launch {
        runCatching { ReportExporter.export(context, build(ledger.value ?: debts.ledger.first()), format) }
            .onFailure { _events.emit("Hisobot yaratilmadi: ${it.message}") }
    }
}

@Composable
fun ReportsScreen(onBack: () -> Unit) {
    val vm: ReportsViewModel = hiltViewModel()
    val l by vm.ledger.collectAsStateWithLifecycle()
    val kind by vm.kind.collectAsStateWithLifecycle()
    val filter by vm.debtorFilter.collectAsStateWithLifecycle()
    val months by vm.months.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    var preview by remember { mutableStateOf<Report?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(l, kind, filter, months, period, days, tick) { l?.let { preview = vm.build(it) } }

    ScreenScaffold("Hisobotlar", onBack = onBack) { padding ->
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportKind.entries.forEach { k -> FilterChip(kind == k, { vm.kind.value = k }, label = { Text(k.label) }) }
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (kind) {
                            ReportKind.DEBTORS -> DebtorFilter.entries.forEach { f -> FilterChip(filter == f, { vm.debtorFilter.value = f }, label = { Text(f.label) }) }
                            ReportKind.DEBTS -> listOf(0 to "Butun davr", 30 to "30 kun", 90 to "3 oy", 365 to "1 yil").forEach { (d, label) ->
                                FilterChip(period == d, { vm.period.value = d }, label = { Text(label) })
                            }
                            ReportKind.MONTHLY -> listOf(3, 6, 12, 24).forEach { m -> FilterChip(months == m, { vm.months.value = m }, label = { Text("$m oy") }) }
                            ReportKind.STOCK -> Text("Hozirgi holat", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> listOf(1 to "Bugun", 7 to "7 kun", 30 to "30 kun", 90 to "3 oy", 365 to "1 yil").forEach { (d, label) ->
                                FilterChip(days == d, { vm.days.value = d }, label = { Text(label) })
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { vm.export(ExportFormat.PDF) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("PDF")
                        }
                        OutlinedButton(onClick = { vm.export(ExportFormat.XLSX) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.TableChart, null); Spacer(Modifier.width(6.dp)); Text("Excel")
                        }
                    }
                }
                preview?.let { r ->
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(r.title, style = MaterialTheme.typography.titleMedium)
                                Text(r.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                // Ko'rib chiqish: ko'pi bilan 4 ustun, 40 qator
                                val show = r.columns.indices.filter { r.columns[it].weight >= 1.5f }.take(4)
                                Row { show.forEach { i -> CellText(r.columns[i].title, r.columns[i].right, bold = true) } }
                                HorizontalDivider()
                                val rows = r.pdfRows()
                                rows.take(40).forEach { row -> Row(Modifier.padding(vertical = 3.dp)) { show.forEach { i -> CellText(row[i], r.columns[i].right) } } }
                                if (rows.size > 40) Text("… yana ${rows.size - 40} qator (to'liq – PDF/Excel'da)", fontSize = 12.sp)
                                if (rows.isEmpty()) Text("Ma'lumot yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                r.pdfTotals()?.let { t ->
                                    HorizontalDivider()
                                    Row(Modifier.padding(top = 4.dp)) { show.forEach { i -> CellText(t[i], r.columns[i].right, bold = true) } }
                                }
                                r.footer?.let { Text(it, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CellText(s: String, right: Boolean, bold: Boolean = false) {
    Text(s, Modifier.weight(1f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        textAlign = if (right) TextAlign.End else TextAlign.Start, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}

