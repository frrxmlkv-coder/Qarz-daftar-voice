package uz.qarzdaftar.pro.feature.products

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.core.scanBarcode
import uz.qarzdaftar.pro.data.ProductRow
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.InfoRow
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SearchField
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.design.StatCard
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.feature.security.ToggleRow
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes

@Composable
fun ProductsScreen(nav: NavHostController) {
    val vm: ProductsViewModel = hiltViewModel()
    val items by vm.items.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val cat by vm.category.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current

    ScreenScaffold(
        "Mahsulotlar", onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = {
                scope.launch {
                    scanBarcode(context).onSuccess { code ->
                        if (code != null) vm.findByBarcode(code, { nav.navigate(Routes.product(it)) }, { nav.navigate(Routes.productEdit(barcode = it)) })
                    }.onFailure { snackbar.showSnackbar(it.message ?: "Skaner xatosi") }
                }
            }) { Icon(Icons.Default.QrCodeScanner, "Skaner") }
            IconButton(onClick = { nav.navigate(Routes.INVENTORY) }) { Icon(Icons.Default.Warehouse, "Ombor") }
            IconButton(onClick = { nav.navigate(Routes.productEdit()) }) { Icon(Icons.Default.Add, "Yangi mahsulot") }
        },
    ) { padding ->
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { SearchField(q, { vm.query.value = it }, "Nomi yoki shtrix-kod…") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProductFilter.entries.forEach { f -> FilterChip(filter == f, { vm.filter.value = f }, label = { Text(f.label) }) }
                    }
                }
                if (cats.isNotEmpty()) item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(cat == null, { vm.category.value = null }, label = { Text("Barcha kategoriyalar") })
                        cats.forEach { c -> FilterChip(cat == c.id, { vm.category.value = c.id }, label = { Text(c.name) }) }
                    }
                }
                if (items.isEmpty()) item {
                    EmptyState(Icons.Default.Inventory2, "Mahsulot yo'q", "Yangi mahsulot qo'shing yoki shtrix-kodni skanerlang.") {
                        Button(onClick = { nav.navigate(Routes.productEdit()) }) { Text("Mahsulot qo'shish") }
                    }
                }
                items(items, key = { it.product.id }) { r -> ProductRowCard(r) { nav.navigate(Routes.product(r.product.id)) } }
            }
        }
    }
}

@Composable
fun ProductRowCard(r: ProductRow, onClick: () -> Unit) {
    val fin = AppColors.finance
    val p = r.product
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(r.categoryName, p.barcode.ifBlank { null }, p.expiryDate?.let { "muddat ${Dates.formatDay(it)}" }).joinToString(" · "),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(p.salePrice), fontWeight = FontWeight.Bold)
                Text(SaleMath.formatQty(p.stockMilli, p.unit), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = when { p.stockMilli <= 0 -> fin.negative; r.lowStock -> fin.warning; else -> fin.positive })
            }
        }
    }
}

@Composable
fun ProductEditScreen(nav: NavHostController) {
    val vm: ProductEditViewModel = hiltViewModel()
    val f by vm.form.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var catMenu by remember { mutableStateOf(false) }

    ScreenScaffold(if (vm.isNew) "Yangi mahsulot" else "Mahsulotni tahrirlash", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(f.name, { v -> vm.update { it.copy(name = v) } }, label = { Text("Nomi *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    f.barcode, { v -> vm.update { it.copy(barcode = v) } }, label = { Text("Shtrix-kod / QR") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = {
                            scope.launch {
                                scanBarcode(context).onSuccess { code -> if (code != null) vm.update { it.copy(barcode = code) } }
                                    .onFailure { snackbar.showSnackbar(it.message ?: "Skaner xatosi") }
                            }
                        }) { Icon(Icons.Default.QrCodeScanner, "Skanerlash") }
                    },
                )
                Box {
                    OutlinedTextField(f.categoryName, { v -> vm.update { it.copy(categoryName = v) } }, label = { Text("Kategoriya") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { if (cats.isNotEmpty()) IconButton(onClick = { catMenu = true }) { Icon(Icons.Default.ArrowDropDown, "Kategoriyalar") } })
                    DropdownMenu(catMenu, { catMenu = false }) {
                        DropdownMenuItem(text = { Text("— Kategoriyasiz —") }, onClick = { vm.update { it.copy(categoryName = "") }; catMenu = false })
                        cats.forEach { c -> DropdownMenuItem(text = { Text(c.name) }, onClick = { vm.update { it.copy(categoryName = c.name) }; catMenu = false }) }
                    }
                }
                Text("O'lchov birligi", fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProductUnit.entries.forEach { u -> FilterChip(f.unit == u, { vm.update { it.copy(unit = u) } }, label = { Text(u.label) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmountField(f.salePrice, { v -> vm.update { it.copy(salePrice = v) } }, label = "Sotuv narxi", modifier = Modifier.weight(1f))
                    AmountField(f.costPrice, { v -> vm.update { it.copy(costPrice = v) } }, label = "Tannarx", modifier = Modifier.weight(1f))
                }
                val sp = Money.parse(f.salePrice); val cp = Money.parse(f.costPrice)
                if (sp != null && cp != null && cp > 0) {
                    val margin = sp - cp
                    Text("Ustama: ${Money.format(margin)} (${if (cp > 0) margin * 100 / cp else 0}%)", fontSize = 13.sp,
                        color = if (margin >= 0) AppColors.finance.positive else AppColors.finance.negative)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (vm.isNew) OutlinedTextField(f.initialStock, { v -> vm.update { it.copy(initialStock = v) } }, label = { Text("Boshlang'ich qoldiq") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    else OutlinedTextField(SaleMath.formatQty(f.stockMilli, f.unit), {}, readOnly = true, label = { Text("Qoldiq (kirim/chiqim orqali)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(f.minStock, { v -> vm.update { it.copy(minStock = v) } }, label = { Text("Minimal qoldiq") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(f.supplier, { v -> vm.update { it.copy(supplier = v) } }, label = { Text("Yetkazib beruvchi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DateField("Yaroqlilik muddati", f.expiryDate, { v -> vm.update { it.copy(expiryDate = v) } }, allowClear = true)
                OutlinedTextField(f.note, { v -> vm.update { it.copy(note = v) } }, label = { Text("Izoh") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (!vm.isNew) ToggleRow("Arxivlangan", "Savdo oynasida ko'rinmaydi", f.archived) { v -> vm.update { it.copy(archived = v) } }
                error?.let { Text(it, color = AppColors.finance.negative) }
                Button(onClick = { vm.save { id -> nav.popBackStack(); if (vm.isNew) nav.navigate(Routes.product(id)) } }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    Text("Saqlash")
                }
            }
        }
    }
}

@Composable
fun ProductDetailScreen(nav: NavHostController) {
    val vm: ProductDetailViewModel = hiltViewModel()
    val p by vm.product.collectAsStateWithLifecycle()
    val moves by vm.movements.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val fin = AppColors.finance
    var moveType by remember { mutableStateOf<MovementType?>(null) }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    val pr = p
    ScreenScaffold(pr?.name ?: "Mahsulot", onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate(Routes.productEdit(vm.id)) }) { Icon(Icons.Default.Edit, "Tahrirlash") } }) { padding ->
        if (pr == null) return@ScreenScaffold
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Omborda", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(SaleMath.formatQty(pr.stockMilli, pr.unit), fontSize = 30.sp, fontWeight = FontWeight.Bold,
                                color = if (pr.stockMilli <= 0) fin.negative else if (pr.minStockMilli > 0 && pr.stockMilli <= pr.minStockMilli) fin.warning else fin.positive)
                            InfoRow("Sotuv narxi", Money.format(pr.salePrice))
                            InfoRow("Tannarx", if (pr.costPrice > 0) Money.format(pr.costPrice) else "noma'lum")
                            InfoRow("Ombor qiymati (tannarxda)", Money.format(SaleMath.lineTotal(pr.costPrice, pr.stockMilli.coerceAtLeast(0))))
                            if (pr.minStockMilli > 0) InfoRow("Minimal qoldiq", SaleMath.formatQty(pr.minStockMilli, pr.unit))
                            if (pr.barcode.isNotBlank()) InfoRow("Shtrix-kod", pr.barcode)
                            if (pr.supplier.isNotBlank()) InfoRow("Yetkazib beruvchi", pr.supplier)
                            pr.expiryDate?.let { InfoRow("Yaroqlilik muddati", Dates.formatDay(it), if (Dates.daysFromToday(it) < 0) fin.negative else MaterialTheme.colorScheme.onSurface) }
                            if (pr.note.isNotBlank()) Text(pr.note, fontSize = 13.sp)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { moveType = MovementType.IN }, modifier = Modifier.weight(1f)) { Text("Kirim") }
                        FilledTonalButton(onClick = { moveType = MovementType.OUT }, modifier = Modifier.weight(1f)) { Text("Chiqim") }
                        OutlinedButton(onClick = { moveType = MovementType.ADJUST }, modifier = Modifier.weight(1.3f)) { Text("Inventarizatsiya") }
                    }
                }
                item { SectionTitle("Ombor harakatlari", action = { TextButton(onClick = { vm.verify() }) { Text("Tekshirish") } }) }
                if (moves.isEmpty()) item { Text("Harakat yo'q", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(moves, key = { it.id }) { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.type.label, fontWeight = FontWeight.SemiBold)
                            Text(Dates.formatDayTime(m.createdAt) + (if (m.note.isNotBlank()) " · ${m.note}" else ""), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                        Text((if (m.qtyMilli > 0) "+" else "") + SaleMath.formatQty(m.qtyMilli), fontWeight = FontWeight.Bold,
                            color = if (m.qtyMilli >= 0) fin.positive else fin.negative)
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    val t = moveType
    if (t != null && pr != null) {
        val requestId = remember(t) { newRequestId() }
        var qty by remember(t) { mutableStateOf(if (t == MovementType.ADJUST) SaleMath.formatQty(pr.stockMilli.coerceAtLeast(0)) else "") }
        var cost by remember(t) { mutableStateOf(if (pr.costPrice > 0) Money.format(pr.costPrice, false) else "") }
        var note by remember(t) { mutableStateOf("") }
        val q = if (t == MovementType.ADJUST && qty.trim() == "0") 0L else SaleMath.parseQty(qty, pr.unit)
        AlertDialog(
            onDismissRequest = { moveType = null },
            title = { Text(when (t) { MovementType.IN -> "Kirim (omborga keldi)"; MovementType.OUT -> "Chiqim (yaroqsiz, sovg'a…)"; else -> "Inventarizatsiya" }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t == MovementType.ADJUST) Text("Hisob bo'yicha: ${SaleMath.formatQty(pr.stockMilli, pr.unit)}. Sanab chiqilgan haqiqiy qoldiqni kiriting.")
                    OutlinedTextField(qty, { qty = it }, label = { Text(if (t == MovementType.ADJUST) "Haqiqiy qoldiq, ${pr.unit.label}" else "Miqdor, ${pr.unit.label}") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    if (t == MovementType.ADJUST && q != null) {
                        val diff = q - pr.stockMilli
                        Text("Farq: ${if (diff > 0) "+" else ""}${SaleMath.formatQty(diff)} ${pr.unit.label}", color = if (diff == 0L) fin.positive else fin.warning)
                    }
                    if (t == MovementType.IN) AmountField(cost, { cost = it }, label = "Kirim narxi (1 ${pr.unit.label})")
                    OutlinedTextField(note, { note = it }, label = { Text("Izoh") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = q != null, onClick = {
                    vm.stock(t, q!!, Money.parse(cost) ?: 0L, note, requestId); moveType = null
                }) { Text("Saqlash") }
            },
            dismissButton = { TextButton(onClick = { moveType = null }) { Text("Bekor") } },
        )
    }
}

@Composable
fun InventoryScreen(nav: NavHostController) {
    val vm: InventoryViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val fin = AppColors.finance
    var renaming by remember { mutableStateOf<uz.qarzdaftar.pro.database.CategoryEntity?>(null) }

    ScreenScaffold("Ombor", onBack = { nav.popBackStack() }) { padding ->
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Ombor qiymati", Money.short(s.costValue), Icons.Default.Warehouse, fin.info, Modifier.weight(1f), "tannarxda")
                        StatCard("Sotuv qiymati", Money.short(s.retailValue), Icons.Default.Inventory2, fin.positive, Modifier.weight(1f), "${s.products} ta mahsulot")
                    }
                }
                if (s.unknownCost > 0) item { Text("${s.unknownCost} ta mahsulotning tannarxi kiritilmagan — ombor qiymati va foyda to'liq emas.", fontSize = 12.sp, color = fin.warning) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { nav.navigate(Routes.PRODUCTS) }, modifier = Modifier.weight(1f)) { Text("Mahsulotlar") }
                        OutlinedButton(onClick = { nav.navigate(Routes.productEdit()) }, modifier = Modifier.weight(1f)) { Text("+ Yangi") }
                    }
                }
                listOf(
                    "Tugagan (${s.out.size})" to s.out,
                    "Kam qolgan (${s.low.size})" to s.low,
                    "Yaroqlilik muddati yaqin/o'tgan (${s.expiring.size})" to s.expiring,
                ).forEach { (title, list) ->
                    if (list.isNotEmpty()) {
                        item { SectionTitle(title) }
                        items(list, key = { "$title${it.product.id}" }) { r -> ProductRowCard(r) { nav.navigate(Routes.product(r.product.id)) } }
                    }
                }
                item { SectionTitle("Kategoriyalar (${cats.size})") }
                if (cats.isEmpty()) item { Text("Kategoriya mahsulot qo'shishda yaratiladi", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
                items(cats, key = { "c${it.id}" }) { c ->
                    Row(Modifier.fillMaxWidth().clickable { renaming = c }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Edit, "Tahrirlash", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    renaming?.let { c ->
        var name by remember(c.id) { mutableStateOf(c.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Kategoriya") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nomi") }) },
            confirmButton = { TextButton(onClick = { vm.rename(c, name); renaming = null }) { Text("Saqlash") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.delete(c); renaming = null }) { Text("O'chirish", color = fin.negative) }
                    TextButton(onClick = { renaming = null }) { Text("Bekor") }
                }
            },
        )
    }
}
