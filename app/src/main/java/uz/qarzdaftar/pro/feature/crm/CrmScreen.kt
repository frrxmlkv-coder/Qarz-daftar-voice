package uz.qarzdaftar.pro.feature.crm

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.navigation.NavHostController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.data.CommerceRepository
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.StatCard
import uz.qarzdaftar.pro.design.Text
import uz.qarzdaftar.pro.domain.Crm
import uz.qarzdaftar.pro.domain.CustomerStats
import uz.qarzdaftar.pro.domain.SaleFact
import uz.qarzdaftar.pro.navigation.Routes
import javax.inject.Inject

enum class CrmView(val label: String) { TOP("Ko'p xarid (30 kun)"), LAPSED("Uzoq kelmagan"), DEBTORS("Qarzdorlar") }

data class CrmState(
    val list: List<CustomerStats> = emptyList(),
    val activeCustomers: Int = 0,
    val repeatCustomers: Int = 0,
    val avgCheck: Long = 0,
    val anonymousShare: Int = 0,
)

@HiltViewModel
class CrmViewModel @Inject constructor(commerce: CommerceRepository, debts: DebtRepository) : ViewModel() {
    val view = MutableStateFlow(CrmView.TOP)
    val state: StateFlow<CrmState> = combine(commerce.saleSummaries, debts.ledger, view) { sales, ledger, v ->
        val now = Dates.now()
        val from = Dates.startOfDay(Dates.today().minusDays(29))
        val facts = sales.map { SaleFact(it.sale.customerId, it.sale.createdAt, it.netTotal) }
        val customers = ledger.customers.filter { !it.customer.archived && it.customer.deletedAt == null }
            .map { Triple(it.customer.id, it.customer.name, it.receivable) }
        val stats = Crm.stats(facts, customers, from)
        val month = facts.filter { it.at >= from }
        val active = stats.filter { it.checks > 0 }
        CrmState(
            list = when (v) {
                CrmView.TOP -> Crm.top(stats)
                CrmView.LAPSED -> Crm.lapsed(stats, now, 30)
                CrmView.DEBTORS -> stats.filter { it.receivable > 0 }.sortedByDescending { it.receivable }
            },
            activeCustomers = active.size,
            repeatCustomers = active.count { it.checks >= 2 },
            avgCheck = if (month.isEmpty()) 0 else month.sumOf { it.net } / month.size,
            anonymousShare = if (month.isEmpty()) 0 else month.count { it.customerId == null } * 100 / month.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CrmState())
}

@Composable
fun CrmScreen(nav: NavHostController) {
    val vm: CrmViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val fin = AppColors.finance
    ScreenScaffold("Mijozlar reytingi", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Xaridorlar (30 kun)", s.activeCustomers.toString(), Icons.Default.Groups, fin.info, Modifier.weight(1f),
                            "${s.repeatCustomers} tasi qayta kelgan")
                        StatCard("O'rtacha chek", Money.short(s.avgCheck), Icons.Default.Star, fin.positive, Modifier.weight(1f),
                            "${s.anonymousShare}% cheklar mijozsiz")
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CrmView.entries.forEach { v -> FilterChip(view == v, { vm.view.value = v }, label = { Text(v.label) }) }
                    }
                }
                if (view == CrmView.LAPSED) item {
                    Text("Oldin xarid qilgan, lekin 30 kundan beri kelmagan mijozlar. Ularga qo'ng'iroq yoki SMS qilish mumkin.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (s.list.isEmpty()) item {
                    EmptyState(Icons.Default.Groups, "Ro'yxat bo'sh",
                        "Savdoda mijozni tanlasangiz, uning xaridlari shu yerda hisoblanadi.")
                }
                items(s.list, key = { it.customerId }) { c ->
                    Card(
                        Modifier.fillMaxWidth().clickable { nav.navigate(Routes.customer(c.customerId)) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    (c.lastPurchase?.let { "Oxirgi xarid: ${Dates.formatDay(it)}" } ?: "Xarid yo'q") +
                                        (if (c.checks > 0) " · ${c.checks} chek" else ""),
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (view != CrmView.DEBTORS && c.purchases > 0) Text(Money.short(c.purchases), fontWeight = FontWeight.Bold)
                                if (c.receivable > 0) Text("qarz ${Money.short(c.receivable)}", color = fin.negative, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
