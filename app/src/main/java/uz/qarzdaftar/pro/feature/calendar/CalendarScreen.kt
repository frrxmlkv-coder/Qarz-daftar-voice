package uz.qarzdaftar.pro.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import uz.qarzdaftar.pro.feature.debts.DebtRow
import uz.qarzdaftar.pro.navigation.Routes
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Kalendar yozuvi: qarz va shu kunga to'lanishi kerak summa (bo'lak yoki butun qoldiq). */
data class CalEntry(val state: DebtState, val due: Long, val amount: Long, val label: String?)

@HiltViewModel
class CalendarViewModel @Inject constructor(debts: DebtRepository) : ViewModel() {
    /** Ochiq va muddatli qarzlar, kun bo'yicha. */
    val byDay = debts.ledger.map { l ->
        val entries = l.debts.filter { it.isOpen }.flatMap { d ->
            if (d.installments.isNotEmpty()) {
                d.installments.filter { it.status != uz.qarzdaftar.pro.domain.model.InstallmentStatus.PAID }
                    .map { CalEntry(d, it.dueDate, it.left, "${it.seq}-bo'lak / ${d.installments.size}") }
            } else listOfNotNull(d.nextDue?.let { CalEntry(d, it, d.remaining, null) })
        }
        entries.groupBy { Dates.toLocalDate(it.due) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val overdue = debts.ledger.map { l -> l.debts.filter { it.status == DebtStatus.OVERDUE }.sortedBy { it.nextDue } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

private val monthNames = listOf("Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun", "Iyul", "Avgust", "Sentabr", "Oktabr", "Noyabr", "Dekabr")

@Composable
fun CalendarScreen(nav: NavHostController) {
    val vm: CalendarViewModel = hiltViewModel()
    val byDay by vm.byDay.collectAsStateWithLifecycle()
    val overdue by vm.overdue.collectAsStateWithLifecycle()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(Dates.today()) }
    val fin = AppColors.finance
    val dayList: List<CalEntry> = byDay[selected].orEmpty()

    ScreenScaffold("To'lov muddatlari", onBack = if (nav.previousBackStackEntry != null) ({ nav.popBackStack() }) else null) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Oldingi oy") }
                                Text("${monthNames[month.monthValue - 1]} ${month.year}", style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Keyingi oy") }
                            }
                            Row(Modifier.fillMaxWidth()) {
                                listOf("Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya").forEach {
                                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            val first = month.atDay(1)
                            val offset = first.dayOfWeek.value - 1
                            val days = month.lengthOfMonth()
                            val cells = ((offset + days + 6) / 7) * 7
                            (0 until cells).chunked(7).forEach { week ->
                                Row(Modifier.fillMaxWidth()) {
                                    week.forEach { cell ->
                                        val dayNum = cell - offset + 1
                                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                                            if (dayNum in 1..days) {
                                                val date = month.atDay(dayNum)
                                                DayCell(date, date == selected, date == Dates.today(), byDay[date].orEmpty().map { it.state }, fin.negative, fin.warning) { selected = date }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    SectionTitle("${Dates.formatDay(Dates.startOfDay(selected))} — ${Dates.human(Dates.startOfDay(selected))}" +
                        if (dayList.isNotEmpty()) " · ${Money.format(dayList.sumOf { it.amount })}" else "")
                }
                if (dayList.isEmpty()) item { Text("Bu kunga to'lov belgilanmagan", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(dayList, key = { "d${it.state.debt.id}-${it.due}" }) { e ->
                    Column {
                        if (e.label != null) Text("${e.label}: ${Money.format(e.amount)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
                        DebtRow(e.state) { nav.navigate(Routes.debt(e.state.debt.id)) }
                    }
                }
                if (overdue.isNotEmpty()) {
                    item { SectionTitle("Muddati o'tganlar (${overdue.size}) · ${Money.format(overdue.filter { it.debt.direction == DebtDirection.GIVEN }.sumOf { it.remaining })}") }
                    items(overdue, key = { "o${it.debt.id}" }) { d -> DebtRow(d) { nav.navigate(Routes.debt(d.debt.id)) } }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, selected: Boolean, today: Boolean, debts: List<DebtState>, overdueColor: Color, dueColor: Color, onClick: () -> Unit) {
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        today -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    Column(
        Modifier.fillMaxSize().padding(2.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${date.dayOfMonth}", fontSize = 14.sp,
            fontWeight = if (today || debts.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
        if (debts.isNotEmpty()) {
            val c = if (debts.any { it.status == DebtStatus.OVERDUE }) overdueColor else dueColor
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.onPrimary else c))
        }
    }
}
