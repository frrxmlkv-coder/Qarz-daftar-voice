package uz.qarzdaftar.pro.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.domain.model.DebtStatus
import java.time.Instant
import java.time.ZoneOffset

/** Planshetda kontent juda kengayib ketmasligi uchun. */
fun Modifier.contentWidth(max: Dp = 960.dp) = this.fillMaxWidth().widthIn(max = max)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Orqaga") }
        },
        actions = { actions() },
    )
}

@Composable
fun MoneyText(amount: Long, color: Color = MaterialTheme.colorScheme.onSurface, size: Int = 16, weight: FontWeight = FontWeight.Bold) {
    Text(Money.format(amount), color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1)
}

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp)) }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(14.dp)); action() }
    }
}

@Composable
fun statusColor(s: DebtStatus): Color {
    val f = AppColors.finance
    return when (s) {
        DebtStatus.NEW -> f.info
        DebtStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        DebtStatus.PARTIAL -> f.info
        DebtStatus.DUE_SOON -> f.warning
        DebtStatus.OVERDUE -> f.negative
        DebtStatus.CLOSED -> f.positive
        DebtStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun StatusChip(status: DebtStatus) {
    val c = statusColor(status)
    Surface(shape = RoundedCornerShape(50), color = c.copy(alpha = 0.13f)) {
        Text(status.label, color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

@Composable
fun Avatar(name: String, size: Dp = 44.dp, color: Color = MaterialTheme.colorScheme.primaryContainer) {
    val initials = name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(initials.ifEmpty { "?" }, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = (size.value / 2.6).sp)
    }
}

@Composable
fun SearchField(value: String, onValue: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onValue, modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) }, singleLine = true, shape = MaterialTheme.shapes.medium,
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onValue("") }) { Icon(Icons.Default.Clear, "Tozalash") } },
    )
}

/** Summa maydoni: avtomatik "1 250 000" ko'rinishida. */
@Composable
fun AmountField(value: String, onValue: (String) -> Unit, label: String = "Summa (so'm)", modifier: Modifier = Modifier, isError: Boolean = false) {
    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (tfv.text != value) tfv = TextFieldValue(value, TextRange(value.length))
    OutlinedTextField(
        value = tfv,
        onValueChange = { new ->
            val formatted = Money.parse(new.text)?.let { Money.format(it, withCurrency = false) }.orEmpty()
            tfv = TextFieldValue(formatted, TextRange(formatted.length))
            onValue(formatted)
        },
        label = { Text(label) }, singleLine = true, isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        suffix = { Text("so'm") },
        modifier = modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, millis: Long?, onPick: (Long?) -> Unit, modifier: Modifier = Modifier, allowClear: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = millis?.let { Dates.formatDay(it) } ?: "",
            onValueChange = {}, readOnly = true, label = { Text(label) },
            placeholder = { Text("Tanlanmagan") },
            trailingIcon = {
                Row {
                    if (allowClear && millis != null) IconButton(onClick = { onPick(null) }) { Icon(Icons.Default.Clear, "Tozalash") }
                    IconButton(onClick = { open = true }) { Icon(Icons.Default.CalendarMonth, "Sana tanlash") }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        // Butun maydon bosilganda ham ochilsin
        Box(Modifier.matchParentSizeClickable { open = true })
    }
    if (open) {
        // DatePicker UTC yarim tunni qaytaradi – mahalliy kunga aylantiramiz
        val initialUtc = millis?.let { Dates.toLocalDate(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { utc ->
                        val d = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                        onPick(Dates.startOfDay(d) + 12 * 3600_000L) // kun o'rtasi – vaqt zonasi xatolariga chidamli
                    }
                    open = false
                }) { Text("Tanlash") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Bekor") } },
        ) { DatePicker(state = state) }
    }
}

private fun Modifier.matchParentSizeClickable(onClick: () -> Unit): Modifier =
    this.fillMaxWidth().height(56.dp).padding(end = 96.dp).clickable(onClick = onClick)

data class BarPoint(val label: String, val value: Long)

/** Oddiy ustunli diagramma (real ma'lumotlar uchun). */
@Composable
fun BarChart(points: List<BarPoint>, color: Color, modifier: Modifier = Modifier, height: Dp = 150.dp) {
    val max = (points.maxOfOrNull { it.value } ?: 0L).coerceAtLeast(1L)
    val progress by animateFloatAsState(1f, animationSpec = tween(600), label = "bars")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = points.size.coerceAtLeast(1)
            val slot = size.width / n
            val barW = slot * 0.56f
            points.forEachIndexed { i, p ->
                val x = i * slot + (slot - barW) / 2
                drawRoundRect(track, Offset(x, 0f), Size(barW, size.height), CornerRadius(8f, 8f))
                val h = size.height * (p.value.toFloat() / max) * progress
                if (h > 0) drawRoundRect(color, Offset(x, size.height - h), Size(barW, h), CornerRadius(8f, 8f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            points.forEach {
                Text(it.label, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) AppColors.finance.negative else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

/** Sabab so'raladigan oyna (bekor qilish, qaytarish – audit uchun). */
@Composable
fun ReasonDialog(title: String, text: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text)
                OutlinedTextField(reason, { reason = it }, label = { Text("Sabab") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = reason.isNotBlank(), onClick = { onConfirm(reason) }) { Text(confirm, color = AppColors.finance.negative) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
fun ScreenBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.contentWidth()) { content() }
    }
}

@Composable
fun SpacerW(w: Int) = Spacer(Modifier.width(w.dp))

@Composable
fun SpacerH(h: Int) = Spacer(Modifier.height(h.dp))

/** Har bir ekran uchun: tepa panel + kontent. Pastki tizim chekkalari tashqi qobiqda hisoblanadi. */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    androidx.compose.material3.Scaffold(
        topBar = { AppTopBar(title, onBack, actions) },
        floatingActionButton = floatingActionButton,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding -> content(padding) }
}
