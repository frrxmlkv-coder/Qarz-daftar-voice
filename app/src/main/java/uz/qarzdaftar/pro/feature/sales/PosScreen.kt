package uz.qarzdaftar.pro.feature.sales

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import uz.qarzdaftar.pro.design.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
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
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.scanBarcode
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.InfoRow
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.design.SearchField
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes
import uz.qarzdaftar.pro.voice.VoiceParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(nav: NavHostController) {
    val vm: PosViewModel = hiltViewModel()
    val products by vm.products.collectAsStateWithLifecycle()
    val cart by vm.cart.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val b by vm.breakdown.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wide = LocalConfiguration.current.screenWidthDp >= 840

    var qtyFor by remember { mutableStateOf<ProductEntity?>(null) }
    var showCart by remember { mutableStateOf(false) }
    var freeItem by remember { mutableStateOf(false) }
    var unknownCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.done.collect { id -> showCart = false; nav.navigate(Routes.saleCreated(id)) } }

    val scan: () -> Unit = {
        scope.launch {
            scanBarcode(context).onSuccess { code -> if (code != null) vm.onBarcode(code) { unknownCode = it } }
                .onFailure { snackbar.showSnackbar(it.message ?: "Skaner xatosi") }
        }
    }

    ScreenScaffold(
        "Savdo",
        actions = {
            IconButton(onClick = scan) { Icon(Icons.Default.QrCodeScanner, "Shtrix-kod") }
            IconButton(onClick = { nav.navigate(Routes.SALES) }) { Icon(Icons.AutoMirrored.Filled.ReceiptLong, "Savdo tarixi") }
            IconButton(onClick = { nav.navigate(Routes.PRODUCTS) }) { Icon(Icons.Default.Inventory2, "Mahsulotlar") }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    SearchField(q, { vm.query.value = it }, "Mahsulot nomi yoki shtrix-kod…")
                }
                if (products.isEmpty()) {
                    EmptyState(
                        Icons.Default.Inventory2, if (q.isBlank()) "Mahsulotlar yo'q" else "Topilmadi",
                        "Mahsulot qo'shing yoki ro'yxatda yo'q tovarni «Erkin summa» orqali soting.",
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { nav.navigate(Routes.productEdit()) }) { Text("Mahsulot qo'shish") }
                            TextButton(onClick = { freeItem = true }) { Text("Erkin summa") }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(150.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, if (wide) 16.dp else 170.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(products, key = { it.product.id }) { row ->
                            ProductTile(
                                row.product, inCart = cart.filter { it.productId == row.product.id }.sumOf { it.qtyMilli },
                                low = row.lowStock,
                                onClick = { if (row.product.unit.fractional) qtyFor = row.product else vm.add(row.product) },
                                onLongClick = { qtyFor = row.product },
                            )
                        }
                        item { FreeTile { freeItem = true } }
                    }
                }
            }
            if (wide) {
                Surface(Modifier.width(380.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    CartPanel(vm, onDone = {})
                }
            }
        }
        if (!wide && cart.isNotEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.BottomCenter) {
                Surface(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 88.dp, bottom = 12.dp).clickable { showCart = true },
                    shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary, shadowElevation = 6.dp,
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ShoppingCart, null, tint = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${cart.size} ta mahsulot", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f), fontSize = 12.sp)
                            Text(Money.format(b.total), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Text("To'lov →", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showCart && !wide) {
        ModalBottomSheet(onDismissRequest = { showCart = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            CartPanel(vm, onDone = { showCart = false })
        }
    }
    qtyFor?.let { p ->
        QtyDialog(p, onDismiss = { qtyFor = null }) { milli -> vm.add(p, milli); qtyFor = null }
    }
    if (freeItem) FreeItemDialog(onDismiss = { freeItem = false }) { name, price, qty -> vm.addFree(name, price, qty); freeItem = false }
    unknownCode?.let { code ->
        AlertDialog(
            onDismissRequest = { unknownCode = null },
            title = { Text("Mahsulot topilmadi") },
            text = { Text("Shtrix-kod: $code\nBu kod bilan mahsulot yo'q. Yangi mahsulot sifatida qo'shasizmi?") },
            confirmButton = { TextButton(onClick = { unknownCode = null; nav.navigate(Routes.productEdit(barcode = code)) }) { Text("Qo'shish") } },
            dismissButton = { TextButton(onClick = { unknownCode = null }) { Text("Bekor") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProductTile(p: ProductEntity, inCart: Long, low: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val fin = AppColors.finance
    Card(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = CardDefaults.cardColors(containerColor = if (inCart > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(12.dp).height(92.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Column {
                Text(Money.format(p.salePrice), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Row {
                    Text("Qoldiq: ${SaleMath.formatQty(p.stockMilli, p.unit)}", fontSize = 11.sp,
                        color = if (low || p.stockMilli <= 0) fin.negative else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (inCart > 0) Text("×${SaleMath.formatQty(inCart)}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FreeTile(onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(12.dp).height(92.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Add, null)
            Text("Erkin summa", fontWeight = FontWeight.SemiBold)
            Text("ro'yxatda yo'q tovar", fontSize = 11.sp)
        }
    }
}

@Composable
private fun CartPanel(vm: PosViewModel, onDone: () -> Unit) {
    val cart by vm.cart.collectAsStateWithLifecycle()
    val co by vm.checkout.collectAsStateWithLifecycle()
    val b by vm.breakdown.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val fin = AppColors.finance
    var priceEdit by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp).navigationBarsPadding().imePadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Savatcha", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (cart.isNotEmpty()) TextButton(onClick = { vm.clear() }) { Text("Tozalash") }
        }
        if (cart.isEmpty()) Text("Mahsulotni bosib savatchaga qo'shing", color = MaterialTheme.colorScheme.onSurfaceVariant)
        cart.forEachIndexed { i, l ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { priceEdit = i }) {
                    Text(l.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${Money.format(l.price, false)} × ${SaleMath.formatQty(l.qtyMilli, l.unit)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.step(i, -1) }) { Icon(Icons.Default.Remove, "Kamaytirish") }
                Text(SaleMath.formatQty(l.qtyMilli), fontWeight = FontWeight.Bold)
                IconButton(onClick = { vm.step(i, 1) }) { Icon(Icons.Default.Add, "Ko'paytirish") }
                Text(Money.format(l.total, false), fontWeight = FontWeight.Bold, modifier = Modifier.width(84.dp), maxLines = 1)
                IconButton(onClick = { vm.remove(i) }) { Icon(Icons.Default.Delete, "O'chirish", tint = fin.negative) }
            }
            HorizontalDivider()
        }
        if (cart.isNotEmpty()) {

        AmountField(co.discountText, { v -> vm.updateCheckout { it.copy(discountText = v) } }, label = "Chegirma")
        InfoRow("Jami", Money.format(b.subtotal))
        if (b.discount > 0) InfoRow("Chegirma", "−" + Money.format(b.discount), fin.negative)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("To'lash kerak", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(Money.format(b.total), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Text("To'lov turi", fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PayMode.entries.forEach { m -> FilterChip(co.mode == m, { vm.updateCheckout { it.copy(mode = m) } }, label = { Text(m.label) }) }
        }
        if (co.mode == PayMode.MIXED) {
            AmountField(co.cashText, { v -> vm.updateCheckout { it.copy(cashText = v) } }, label = "Naqd")
            AmountField(co.cardText, { v -> vm.updateCheckout { it.copy(cardText = v) } }, label = "Karta")
            InfoRow("Nasiyaga qoladi", Money.format(b.debt), if (b.debt > 0) fin.warning else MaterialTheme.colorScheme.onSurface)
        }
        if (b.debt > 0 || co.mode == PayMode.DEBT || co.attachCustomer || co.customerName.isNotBlank()) {
            CustomerPicker(co.customerName, co.customerId != null, customers.map { it.customer.id to it.customer.name }) { id, name ->
                vm.updateCheckout { it.copy(customerId = id, customerName = name) }
            }
            if (b.debt > 0) DateField("Nasiyani qaytarish muddati", co.dueDate, { v -> vm.updateCheckout { it.copy(dueDate = v) } }, allowClear = true)
        } else {
            TextButton(onClick = { vm.updateCheckout { it.copy(attachCustomer = true) } }) { Text("+ Mijozni biriktirish") }
        }
        b.error?.let { Text(it, color = fin.negative) }
        Button(onClick = { vm.submit() }, enabled = !saving && b.error == null, modifier = Modifier.fillMaxWidth().height(54.dp)) {
            if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text("Sotish · ${Money.format(b.total)}", fontSize = 16.sp)
        }
        Spacer(Modifier.height(8.dp))
        }
    }

    val editIndex = priceEdit
    val editLine = editIndex?.let { cart.getOrNull(it) }
    if (editIndex != null && editLine != null) {
        val i = editIndex
        val l = editLine
        var price by remember(i) { mutableStateOf(Money.format(l.price, false)) }
        var qty by remember(i) { mutableStateOf(SaleMath.formatQty(l.qtyMilli)) }
        AlertDialog(
            onDismissRequest = { priceEdit = null },
            title = { Text(l.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmountField(price, { price = it }, label = "Narx (1 ${l.unit.label})")
                    OutlinedTextField(qty, { qty = it }, label = { Text("Miqdor, ${l.unit.label}") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Money.parse(price)?.let { vm.setPrice(i, it) }
                    SaleMath.parseQty(qty, l.unit)?.let { vm.setQty(i, it) }
                    priceEdit = null
                }) { Text("Saqlash") }
            },
            dismissButton = { TextButton(onClick = { priceEdit = null }) { Text("Bekor") } },
        )
    }
}

@Composable
fun CustomerPicker(name: String, selected: Boolean, customers: List<Pair<Long, String>>, onPick: (Long?, String) -> Unit) {
    val suggestions = if (!selected && name.isNotBlank()) {
        val k = VoiceParser.looseKey(name)
        customers.filter { VoiceParser.looseKey(it.second).contains(k) }.take(5)
    } else emptyList()
    OutlinedTextField(
        name, { onPick(null, it) }, label = { Text("Mijoz") }, singleLine = true,
        supportingText = { if (name.isNotBlank()) Text(if (selected) "Mavjud mijoz" else "Ro'yxatdan tanlang yoki yangi mijoz qo'shiladi") },
        modifier = Modifier.fillMaxWidth(),
    )
    suggestions.forEach { (id, n) ->
        Text(n, Modifier.fillMaxWidth().clickable { onPick(id, n) }.background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp))
    }
}

@Composable
private fun QtyDialog(p: ProductEntity, onDismiss: () -> Unit, onOk: (Long) -> Unit) {
    var text by remember { mutableStateOf("") }
    val qty = SaleMath.parseQty(text, p.unit)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Narx: ${Money.format(p.salePrice)} / ${p.unit.label}. Omborda: ${SaleMath.formatQty(p.stockMilli, p.unit)}")
                OutlinedTextField(text, { text = it }, label = { Text("Miqdor, ${p.unit.label}") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                if (qty != null) Text("Summa: ${Money.format(SaleMath.lineTotal(p.salePrice, qty))}", fontWeight = FontWeight.SemiBold)
                if (text.isNotBlank() && qty == null) Text(if (p.unit.fractional) "Miqdor noto'g'ri" else "Butun son kiriting", color = AppColors.finance.negative)
            }
        },
        confirmButton = { TextButton(enabled = qty != null, onClick = { onOk(qty!!) }) { Text("Qo'shish") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
private fun FreeItemDialog(onDismiss: () -> Unit, onOk: (String, Long, Long) -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    val p = Money.parse(price)
    val q = SaleMath.parseQty(qty, ProductUnit.DONA)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Erkin summa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nomi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AmountField(price, { price = it }, label = "Narx")
                OutlinedTextField(qty, { qty = it }, label = { Text("Soni") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Text("Ombor hisobiga kirmaydi, tannarx noma'lum.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && p != null && p > 0 && q != null, onClick = { onOk(name, p!!, q!!) }) { Text("Qo'shish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}
