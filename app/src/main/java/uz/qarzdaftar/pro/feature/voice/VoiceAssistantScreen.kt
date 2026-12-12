package uz.qarzdaftar.pro.feature.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

private val examples = listOf(
    "Aliyev Aliga 500 ming so'm qarz yoz",
    "Valiyevdan 200 ming so'm qarz oldim",
    "Akmal bugun 100 ming so'm to'ladi",
    "Sardorga 1 million qarz, 10 kunga",
    "Aliyevning qancha qarzi qoldi?",
    "Eng ko'p qarzdor beshta mijozni ko'rsat",
    "Ertaga to'lashi kerak bo'lganlarni ko'rsat",
    "Muddati o'tgan qarzlarni ko'rsat",
    "10 dona non sotildi, bittasi 5 ming so'm",
    "Bugun 2 million so'mlik savdo qildim",
    "Bugungi foydamni hisobla",
    "Алиеву 300 тысяч в долг",
)

@Composable
fun VoiceAssistantScreen(nav: NavHostController) {
    // Activity darajasidagi umumiy VoiceViewModel – ovoz oynasi bilan bir xil holat
    val activity = androidx.compose.ui.platform.LocalContext.current as androidx.activity.ComponentActivity
    val vm: VoiceViewModel = hiltViewModel(activity)
    val history by vm.history.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }

    ScreenScaffold("Ovozli yordamchi", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(112.dp).background(MaterialTheme.colorScheme.primary, CircleShape).clickable { vm.startListening() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.Mic, "Gapirish", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(52.dp)) }
                        Spacer(Modifier.height(10.dp))
                        Text("Bosib gapiring", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "O'zbekcha (lotin/kirill) va ruscha. Har bir pul operatsiyasi saqlashdan oldin tasdiqlanadi.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            text, { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("Yoki buyruqni yozing") },
                            trailingIcon = {
                                IconButton(onClick = { vm.submitText(text); text = "" }) { Icon(Icons.AutoMirrored.Filled.Send, "Yuborish") }
                            },
                        )
                    }
                }
                item { SectionTitle("Namunalar (bosing – sinab ko'ring)") }
                items(examples) { ex ->
                    Card(
                        Modifier.fillMaxWidth().clickable { vm.submitText(ex) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    ) { Text("«$ex»", Modifier.padding(14.dp)) }
                }
                if (history.isNotEmpty()) {
                    item { SectionTitle("Oxirgi buyruqlar") }
                    items(history, key = { it.id }) { h ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp)) {
                                Text("«${h.text}»", fontWeight = FontWeight.SemiBold)
                                Text(h.result, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(Dates.formatDayTime(h.createdAt), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
