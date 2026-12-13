package uz.qarzdaftar.pro.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.data.AttachmentStore
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.design.AmountField
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.DateField
import uz.qarzdaftar.pro.design.EmptyState
import uz.qarzdaftar.pro.design.ScreenBox
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.NewDebt
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.feature.attachments.Attachments
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import uz.qarzdaftar.pro.navigation.Routes
import uz.qarzdaftar.pro.voice.ScanParser
import uz.qarzdaftar.pro.voice.VoiceParser
import java.io.File
import javax.inject.Inject

data class EditRow(val key: Int, val raw: String, val name: String, val amountText: String, val include: Boolean)

@HiltViewModel
class ScanImportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    debts: DebtRepository,
    private val store: AttachmentStore,
    private val createDebt: CreateDebtUseCase,
    private val saveCustomer: SaveCustomerUseCase,
) : ViewModel() {
    val image = MutableStateFlow<Uri?>(null)
    val processing = MutableStateFlow(false)
    val rows = MutableStateFlow<List<EditRow>>(emptyList())
    val direction = MutableStateFlow(DebtDirection.GIVEN)
    val date = MutableStateFlow(Dates.now())
    val message = MutableStateFlow<String?>(null)
    val saving = MutableStateFlow(false)
    private var requestBase = newRequestId()
    private var nextKey = 0

    val customers = debts.ledger.map { l -> l.customers }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Rasmni matnga aylantirish (ML Kit, internetsiz) va qatorlarni ism+summa ga ajratish. */
    fun recognize(uri: Uri) = viewModelScope.launch {
        image.value = uri
        processing.value = true
        message.value = null
        requestBase = newRequestId()
        runCatching {
            val input = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
            val result = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(input).await()
            val lines = result.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
            val heights = lines.map { it.boundingBox!!.height() }.sorted()
            val h = heights.getOrElse(heights.size / 2) { 30 }.coerceAtLeast(10)
            // Bir xil balandlikdagi bo'laklarni bitta qatorga birlashtirish ("Alisher ....... 50 000")
            val groups = mutableListOf<MutableList<com.google.mlkit.vision.text.Text.Line>>()
            lines.sortedBy { it.boundingBox!!.centerY() }.forEach { ln ->
                val g = groups.lastOrNull()
                val cy = ln.boundingBox!!.centerY()
                if (g != null && kotlin.math.abs(g.map { it.boundingBox!!.centerY() }.average() - cy) < h * 0.55) g += ln
                else groups += mutableListOf(ln)
            }
            val texts = groups.map { g -> g.sortedBy { it.boundingBox!!.left }.joinToString(" ") { it.text } }
            ScanParser.parse(texts)
        }.onSuccess { parsed ->
            rows.value = parsed.map { r ->
                EditRow(nextKey++, r.raw, r.name, r.amount?.let { Money.format(it, false) }.orEmpty(), r.confident)
            }
            message.value = if (parsed.isEmpty()) "Rasmda yozuv topilmadi. Varaqni yorug' joyda, tekis va yaqinroqdan suratga oling." else null
        }.onFailure { message.value = "Rasmni o'qib bo'lmadi: ${it.message}" }
        processing.value = false
    }

    fun update(key: Int, f: (EditRow) -> EditRow) { rows.value = rows.value.map { if (it.key == key) f(it) else it } }
    fun addEmpty() { rows.value = rows.value + EditRow(nextKey++, "", "", "", true) }

    fun save(onDone: (Int) -> Unit) {
        if (saving.value) return
        val todo = rows.value.filter { it.include && it.name.isNotBlank() && (Money.parse(it.amountText) ?: 0) > 0 }
        if (todo.isEmpty()) { message.value = "Saqlash uchun kamida bitta to'liq qatorni belgilang"; return }
        saving.value = true
        viewModelScope.launch {
            runCatching {
                val known = customers.value.associate { VoiceParser.looseKey(it.customer.name) to it.customer.id }.toMutableMap()
                todo.forEach { r ->
                    val k = VoiceParser.looseKey(r.name)
                    val cid = known[k] ?: saveCustomer(CustomerEntity(name = r.name)).getOrThrow().also { known[k] = it }
                    createDebt(
                        NewDebt(
                            customerId = cid, direction = direction.value, principal = Money.parse(r.amountText)!!, date = date.value,
                            dueDate = null, note = "Daftardan import: ${r.raw}".take(200), source = "scan", requestId = "$requestBase-${r.key}",
                        )
                    ).getOrThrow()
                }
                image.value?.let { store.add(it, Attachments.SCAN, 0, "${todo.size} ta qarz import qilindi") }
                todo.size
            }.onSuccess { n ->
                rows.value = emptyList(); image.value = null
                onDone(n)
            }.onFailure { message.value = "Saqlashda xato: ${it.message}" }
            saving.value = false
        }
    }
}

@Composable
fun ScanImportScreen(nav: NavHostController) {
    val vm: ScanImportViewModel = hiltViewModel()
    val image by vm.image.collectAsStateWithLifecycle()
    val processing by vm.processing.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val dir by vm.direction.collectAsStateWithLifecycle()
    val date by vm.date.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val fin = AppColors.finance
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var done by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(done) { done?.let { snackbar.showSnackbar("$it ta qarz saqlandi"); nav.popBackStack() } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) vm.recognize(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cameraUri?.let { vm.recognize(it) } }
    val takePhoto = {
        val f = File(File(context.cacheDir, "camera").apply { mkdirs() }, "daftar-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        cameraUri = uri
        runCatching { camera.launch(uri) }
        Unit
    }
    val knownKeys = remember(customers) { customers.map { VoiceParser.looseKey(it.customer.name) }.toSet() }
    val selected = rows.filter { it.include && it.name.isNotBlank() && (Money.parse(it.amountText) ?: 0) > 0 }

    ScreenScaffold(
        "Daftardan import", onBack = { nav.popBackStack() },
        actions = { TextButton(onClick = { nav.navigate(Routes.SCANS) }) { Text("Rasmlar") } },
    ) { padding ->
        ScreenBox {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = takePhoto, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text("Suratga olish") }
                        OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PhotoLibrary, null); Spacer(Modifier.width(6.dp)); Text("Galereyadan")
                        }
                    }
                }
                if (image == null && rows.isEmpty()) item {
                    EmptyState(
                        Icons.Default.DocumentScanner, "Qo'lda yozilgan daftarni ko'chiring",
                        "Varaqni tekis, yorug' joyda suratga oling. Ilova «ism — summa» qatorlarini o'qiydi, siz tekshirib saqlaysiz. " +
                            "Aniq, alohida qatorlarda yozilgan yozuvlar yaxshi o'qiladi. Internet kerak emas.",
                    )
                }
                image?.let { uri ->
                    item {
                        val bmp by produceState<Bitmap?>(null, uri) {
                            value = withContext(Dispatchers.IO) {
                                runCatching {
                                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 }) }
                                }.getOrNull()
                            }
                        }
                        bmp?.let {
                            Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.medium))
                        }
                    }
                }
                if (processing) item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Yozuvlar o'qilmoqda…")
                    }
                }
                msg?.let { item { Text(it, color = fin.warning, fontWeight = FontWeight.SemiBold) } }
                if (rows.isNotEmpty()) {
                    item {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            DebtDirection.entries.forEachIndexed { i, d ->
                                SegmentedButton(dir == d, { vm.direction.value = d }, SegmentedButtonDefaults.itemShape(i, 2)) {
                                    Text(if (d == DebtDirection.GIVEN) "Ular menga qarzdor" else "Men ularga qarzdorman")
                                }
                            }
                        }
                    }
                    item { DateField("Qarz sanasi", date, { v -> if (v != null) vm.date.value = v }) }
                    item { Text("${rows.size} ta qator topildi. Noto'g'risini tuzating yoki belgini olib tashlang.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    itemsIndexed(rows, key = { _, r -> r.key }) { _, r ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(r.include, { v -> vm.update(r.key) { it.copy(include = v) } })
                                    OutlinedTextField(r.name, { v -> vm.update(r.key) { it.copy(name = v) } }, label = { Text("Ism") }, singleLine = true,
                                        modifier = Modifier.weight(1.3f))
                                    Spacer(Modifier.width(8.dp))
                                    AmountField(r.amountText, { v -> vm.update(r.key) { it.copy(amountText = v) } }, label = "Summa", modifier = Modifier.weight(1f))
                                }
                                Row(Modifier.padding(start = 48.dp)) {
                                    if (r.raw.isNotBlank()) Text("«${r.raw}»", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1)
                                    if (r.name.isNotBlank()) Text(
                                        if (VoiceParser.looseKey(r.name) in knownKeys) "mavjud mijoz" else "yangi mijoz",
                                        fontSize = 11.sp, color = if (VoiceParser.looseKey(r.name) in knownKeys) fin.positive else fin.info,
                                    )
                                }
                            }
                        }
                    }
                    item { TextButton(onClick = { vm.addEmpty() }) { Icon(Icons.Default.Add, null); Text(" Qator qo'shish") } }
                    item {
                        Button(onClick = { vm.save { done = it } }, enabled = !saving && selected.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text("Saqlash: ${selected.size} ta qarz · ${Money.format(selected.sumOf { Money.parse(it.amountText) ?: 0 })}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScansScreen(onBack: () -> Unit) {
    ScreenScaffold("Daftar rasmlari", onBack = onBack) { padding ->
        ScreenBox {
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Text("Import qilingan qo'lda yozilgan varaqlarning asl rasmlari.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                uz.qarzdaftar.pro.feature.attachments.AttachmentsSection(Attachments.SCAN, 0)
            }
        }
    }
}

