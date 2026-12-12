package uz.qarzdaftar.voice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.voice.data.CustomerWithBalance
import uz.qarzdaftar.voice.ui.theme.DebtRed
import uz.qarzdaftar.voice.ui.theme.Green
import uz.qarzdaftar.voice.ui.theme.GreenDark
import uz.qarzdaftar.voice.ui.theme.PaidGreen
import uz.qarzdaftar.voice.util.formatDate
import uz.qarzdaftar.voice.util.formatSum

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeTopBar() {
    TopAppBar(
        title = { Text("Qarz Daftar", fontWeight = FontWeight.Bold) },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = GreenDark, titleContentColor = Color.White,
        ),
    )
}

@Composable
fun HomeScreen(
    summary: Summary,
    customers: List<CustomerWithBalance>,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (Long) -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 120.dp,
            start = 16.dp, end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SummaryCard(summary) }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Mijozni qidirish…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Clear, "Tozalash") }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }
        if (customers.isEmpty() && query.isBlank()) {
            item { VoiceHelpCard() }
        } else if (customers.isEmpty()) {
            item {
                Text(
                    "«$query» bo'yicha mijoz topilmadi",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(customers, key = { it.id }) { c -> CustomerRow(c) { onOpen(c.id) } }
    }
}

@Composable
private fun SummaryCard(s: Summary) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(GreenDark, Green)))
            .padding(20.dp)
    ) {
        Column {
            Text("Jami qarz", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            Spacer(Modifier.height(4.dp))
            Text(formatSum(s.totalDebt), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "${s.debtors} ta qarzdor · ${s.customers} ta mijoz",
                color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
            )
        }
    }
}

@Composable
private fun VoiceHelpCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Mic, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Mikrofonni bosib gapiring", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            listOf(
                "«Alisherga 50 ming qarz yoz»",
                "«Dilnoza opa bir yarim million oldi»",
                "«Alisher 20 ming to'ladi»",
                "«Sardordan 100 ming oldim»",
                "«Alisherning qarzi qancha?»",
            ).forEach { Text("•  $it", modifier = Modifier.padding(vertical = 2.dp)) }
            Spacer(Modifier.height(8.dp))
            Text(
                "Har bir yozuvni saqlashdan oldin tekshirib, tuzatishingiz mumkin.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CustomerRow(c: CustomerWithBalance, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(c.name)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(c.phone.ifBlank { null }, c.lastActivity?.let { formatDate(it) }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BalanceText(c.balance)
        }
    }
}

@Composable
fun BalanceText(balance: Long, big: Boolean = false) {
    val (text, color) = when {
        balance > 0 -> formatSum(balance) to DebtRed
        balance < 0 -> "+${formatSum(-balance)}" to PaidGreen
        else -> "Qarz yo'q" to PaidGreen
    }
    Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = if (big) 28.sp else 15.sp)
}

@Composable
fun Avatar(name: String, size: Int = 44) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase(),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold, fontSize = (size / 2.4).sp,
        )
    }
}
