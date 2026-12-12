package uz.qarzdaftar.pro.feature.customers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun ArchiveScreen(nav: NavHostController) {
    val vm: ArchiveViewModel = hiltViewModel()
    val archived by vm.archived.collectAsStateWithLifecycle()
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    ScreenScaffold("Arxiv va o'chirilganlar", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { SectionTitle("Arxivlangan mijozlar (${archived.size})") }
                if (archived.isEmpty()) item { Text("Yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(archived, key = { "a${it.customer.id}" }) { c ->
                    CustomerRow(c) { nav.navigate(Routes.customer(c.customer.id)) }
                }
                item { SectionTitle("O'chirilgan mijozlar (${deleted.size})") }
                if (deleted.isEmpty()) item { Text("Yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(deleted, key = { "d${it.id}" }) { c ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.SemiBold)
                                Text("O'chirilgan: ${c.deletedAt?.let { Dates.formatDayTime(it) }}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.restoreDeleted(c.id) }) { Text("Tiklash") }
                        }
                    }
                }
            }
        }
    }
}
