package uz.qarzdaftar.pro.feature.customers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun CustomerEditScreen(nav: NavHostController) {
    val vm: CustomerEditViewModel = hiltViewModel()
    val f by vm.form.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    var groupMenu by remember { mutableStateOf(false) }

    ScreenScaffold(if (vm.isNew) "Yangi mijoz" else "Mijozni tahrirlash", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    f.name, { v -> vm.update { it.copy(name = v) } }, label = { Text("Ism-familiya *") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    f.phone, { v -> vm.update { it.copy(phone = v) } }, label = { Text("Telefon") }, placeholder = { Text("+998 90 123 45 67") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    f.phone2, { v -> vm.update { it.copy(phone2 = v) } }, label = { Text("Qo'shimcha telefon") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(f.address, { v -> vm.update { it.copy(address = v) } }, label = { Text("Manzil") }, modifier = Modifier.fillMaxWidth())
                Box {
                    OutlinedTextField(
                        f.groupName, { v -> vm.update { it.copy(groupName = v) } }, label = { Text("Guruh (masalan: Qo'shnilar, Ulgurji)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { if (groups.isNotEmpty()) IconButton(onClick = { groupMenu = true }) { Icon(Icons.Default.ArrowDropDown, "Guruhlar") } },
                    )
                    DropdownMenu(groupMenu, { groupMenu = false }) {
                        DropdownMenuItem(text = { Text("— Guruhsiz —") }, onClick = { vm.update { it.copy(groupName = "") }; groupMenu = false })
                        groups.forEach { g -> DropdownMenuItem(text = { Text(g.name) }, onClick = { vm.update { it.copy(groupName = g.name) }; groupMenu = false }) }
                    }
                }
                OutlinedTextField(f.note, { v -> vm.update { it.copy(note = v) } }, label = { Text("Izoh") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().clickable { vm.update { it.copy(smsEnabled = !it.smsEnabled) } }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SMS eslatmalar", style = MaterialTheme.typography.titleMedium)
                        Text("Qarz va to'lovdan keyin SMS yuborishni taklif qilish", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(f.smsEnabled, { v -> vm.update { it.copy(smsEnabled = v) } })
                }
                error?.let { Text(it, color = AppColors.finance.negative) }
                Button(
                    onClick = {
                        vm.save { id ->
                            if (vm.isNew) { nav.popBackStack(); nav.navigate(Routes.customer(id)) } else nav.popBackStack()
                        }
                    },
                    enabled = !saving && f.name.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                ) { Text("Saqlash") }
            }
        }
    }
}
