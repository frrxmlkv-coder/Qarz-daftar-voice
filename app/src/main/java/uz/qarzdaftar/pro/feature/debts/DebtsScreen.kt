package uz.qarzdaftar.pro.feature.debts

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.Avatar
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SearchField
import uz.qarzdaftar.pro.design.StatusChip
import uz.qarzdaftar.pro.design.statusColor
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun DebtsScreen(nav: NavHostController) {
    val vm: DebtsViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val dir by vm.direction.collectAsStateWithLifecycle()
    val st by vm.status.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()

    ScreenScaffold(
        "Qarzlar",
        onBack = if (nav.previousBackStackEntry != null) ({ nav.popBackStack() }) else null,
        actions = { IconButton(onClick = { nav.navigate(Routes.newDebt(direction = dir.name)) }) { Icon(Icons.Default.Add, "Yangi qarz") } },
    ) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        DebtDirection.entries.forEachIndexed { i, d ->
                            SegmentedButton(
                                selected = dir == d, onClick = { vm.direction.value = d },
                                shape = SegmentedButtonDefaults.itemShape(i, DebtDirection.entries.size),
                            ) { Text(if (d == DebtDirection.GIVEN) "Men berganlarim" else "Men olganlarim") }
                        }
                    }
                }
                item { SearchField(q, { vm.query.value = it }, "Mijoz bo'yicha qidirish…") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusFilter.entries.forEach { f -> FilterChip(st == f, { vm.status.value = f }, label = { Text(f.label) }) }
                    }
                }
                if (s.items.isNotEmpty()) item {
                    Text("${s.items.size} ta qarz · qoldiq ${Money.format(s.totalRemaining)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
                if (!s.loading && s.items.isEmpty()) item {
                    EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "Qarz topilmadi", "Bu bo'limda hozircha yozuv yo'q.")
                }
                items(s.items, key = { it.debt.id }) { d -> DebtRow(d) { nav.navigate(Routes.debt(d.debt.id)) } }
            }
        }
    }
}

@Composable
fun DebtRow(d: DebtState, showName: Boolean = true, onClick: () -> Unit) {
    val fin = AppColors.finance
    val total = d.debt.principal + d.interestAccrued
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showName) { Avatar(d.customerName, 38.dp); Spacer(Modifier.width(10.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (showName) d.customerName else (if (d.debt.direction == DebtDirection.GIVEN) "Berilgan qarz" else "Olingan qarz"),
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        Dates.formatDay(d.debt.date) + (d.debt.dueDate?.let { " → ${Dates.formatDay(it)}" } ?: ""),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        Money.format(if (d.status == DebtStatus.CANCELLED) d.debt.principal else d.remaining),
                        fontWeight = FontWeight.Bold,
                        color = when (d.status) {
                            DebtStatus.CLOSED -> fin.positive
                            DebtStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> if (d.debt.direction == DebtDirection.GIVEN) fin.negative else fin.warning
                        },
                    )
                    StatusChip(d.status)
                }
            }
            if (d.isOpen && d.paidTotal > 0 && total > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (d.paidTotal.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(), color = statusColor(d.status),
                )
                Text("To'langan ${Money.format(d.paidTotal)} / ${Money.format(total)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
