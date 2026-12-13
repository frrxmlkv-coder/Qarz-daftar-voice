package uz.qarzdaftar.pro.feature.customers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import uz.qarzdaftar.pro.domain.model.CustomerSummary
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun CustomersScreen(nav: NavHostController) {
    val vm: CustomersViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    var sortMenu by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "Mijozlar (${s.total})",
        actions = {
            IconButton(onClick = { nav.navigate(Routes.SCAN) }) { Icon(Icons.Default.DocumentScanner, "Daftardan import") }
            IconButton(onClick = { nav.navigate(Routes.ARCHIVE) }) { Icon(Icons.Default.Archive, "Arxiv") }
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Saralash") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    CustomerSort.entries.forEach { o ->
                        DropdownMenuItem(text = { Text((if (o == sort) "✓ " else "") + o.label) }, onClick = { vm.sort.value = o; sortMenu = false })
                    }
                }
            }
            IconButton(onClick = { nav.navigate(Routes.customerEdit()) }) { Icon(Icons.Default.GroupAdd, "Yangi mijoz") }
        },
    ) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { SearchField(q, { vm.query.value = it }, "Ism yoki telefon raqam…") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomerFilter.entries.forEach { f ->
                            FilterChip(selected = filter == f, onClick = { vm.filter.value = f }, label = { Text(f.label) })
                        }
                    }
                }
                if (s.groups.isNotEmpty()) item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = group == null, onClick = { vm.group.value = null }, label = { Text("Barcha guruhlar") })
                        s.groups.forEach { g ->
                            FilterChip(selected = group == g.id, onClick = { vm.group.value = g.id }, label = { Text(g.name) })
                        }
                    }
                }
                if (!s.loading && s.items.isEmpty()) {
                    item {
                        if (s.total == 0) EmptyState(Icons.Default.Groups, "Mijozlar yo'q", "Yangi mijoz qo'shing yoki ovoz bilan qarz yozing — mijoz avtomatik qo'shiladi.")
                        else EmptyState(Icons.Default.Groups, "Hech narsa topilmadi", "Qidiruv yoki filtrni o'zgartiring.")
                    }
                }
                items(s.items, key = { it.customer.id }) { c -> CustomerRow(c) { nav.navigate(Routes.customer(c.customer.id)) } }
            }
        }
    }
}

@Composable
fun CustomerRow(c: CustomerSummary, onClick: () -> Unit) {
    val fin = AppColors.finance
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(c.customer.name)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.customer.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    c.customer.phone.ifBlank { null },
                    c.nextDue?.let { "muddat: ${Dates.human(it)}" },
                    if (c.nextDue == null) c.lastActivity?.let { Dates.human(it) } else null,
                ).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = if (c.overdue) fin.negative else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                when {
                    c.receivable > 0 -> Text(Money.format(c.receivable), color = fin.negative, fontWeight = FontWeight.Bold)
                    c.payable == 0L -> Text("Qarz yo'q", color = fin.positive, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    else -> Unit
                }
                if (c.payable > 0) Text("↩ ${Money.format(c.payable)}", color = fin.warning, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
