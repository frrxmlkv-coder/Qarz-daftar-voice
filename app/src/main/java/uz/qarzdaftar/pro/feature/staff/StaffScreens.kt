package uz.qarzdaftar.pro.feature.staff

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.design.Text
import uz.qarzdaftar.pro.domain.model.Role
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun StaffScreen(nav: NavHostController) {
    val vm: StaffViewModel = hiltViewModel()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val pinEnabled by vm.pinEnabled.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StaffRow?>(null) }

    ScreenScaffold("Xodimlar va huquqlar", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!pinEnabled) item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Avval o'zingizga PIN-kod o'rnating", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Xodimlar o'z PIN-kodi bilan kiradi. Egasining PIN-kodi bo'lmasa, istalgan kishi egasi bo'lib kira oladi.",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { nav.navigate(Routes.SECURITY) }) { Text("Xavfsizlik bo'limiga o'tish") }
                        }
                    }
                }
                item {
                    Button(onClick = { adding = true }, enabled = pinEnabled, modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.Icon(Icons.Default.PersonAdd, null); Text(" Xodim qo'shish")
                    }
                }
                if (rows.isEmpty()) item {
                    EmptyState(
                        Icons.Default.Badge, "Xodim yo'q",
                        "Sotuvchi qo'shsangiz, u o'z PIN-kodi bilan kiradi va faqat ruxsat berilgan ishlarni qiladi. Kim nima qilgani tarixda yoziladi.",
                    )
                }
                items(rows, key = { it.staff.id }) { r ->
                    Card(
                        Modifier.fillMaxWidth().clickable { editing = r },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.staff.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(
                                    if (r.staff.active) r.staff.role.label else "Faol emas",
                                    color = if (r.staff.active) MaterialTheme.colorScheme.primary else AppColors.finance.negative, fontSize = 13.sp,
                                )
                            }
                            Text(
                                "Bugun: ${Money.short(r.todaySales)} (${r.todayChecks} chek) · 30 kun: ${Money.short(r.monthSales)}",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item { SectionTitle("Rollar") }
                Role.entries.forEach { role ->
                    item {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(role.label, fontWeight = FontWeight.SemiBold)
                            Text(role.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (adding) StaffDialog(null, onDismiss = { adding = false }) { name, role, _, pin ->
        vm.add(name, role, pin!!) { adding = false }
    }
    editing?.let { r ->
        StaffDialog(r, onDismiss = { editing = null }) { name, role, active, pin ->
            vm.update(r.staff.id, name, role, active, pin) { editing = null }
        }
    }
}

@Composable
private fun StaffDialog(row: StaffRow?, onDismiss: () -> Unit, onSave: (String, Role, Boolean, String?) -> Unit) {
    val isNew = row == null
    var name by remember { mutableStateOf(row?.staff?.name.orEmpty()) }
    var role by remember { mutableStateOf(row?.staff?.role ?: Role.CASHIER) }
    var active by remember { mutableStateOf(row?.staff?.active ?: true) }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val pinOk = pin.length == 4 && pin == pin2
    val canSave = name.isNotBlank() && (if (isNew) pinOk else (pin.isEmpty() || pinOk))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Yangi xodim" else "Xodim") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Ism") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Role.entries.filter { it != Role.OWNER }.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickable { role = r }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(role == r, { role = r })
                        Column {
                            Text(r.label)
                            Text(r.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!isNew) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Faol", modifier = Modifier.weight(1f)); Switch(active, { active = it })
                }
                val digits = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                OutlinedTextField(
                    pin, { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                    label = { Text(if (isNew) "PIN (4 raqam)" else "Yangi PIN (ixtiyoriy)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits, modifier = Modifier.fillMaxWidth(),
                )
                if (pin.isNotEmpty()) OutlinedTextField(
                    pin2, { if (it.length <= 4 && it.all(Char::isDigit)) pin2 = it }, label = { Text("PIN-ni takrorlang") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits, modifier = Modifier.fillMaxWidth(),
                    isError = pin2.length == 4 && pin != pin2,
                )
            }
        },
        confirmButton = { TextButton(enabled = canSave, onClick = { onSave(name, role, active, pin.ifEmpty { null }) }) { Text("Saqlash") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}
