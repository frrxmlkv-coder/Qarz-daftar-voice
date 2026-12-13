package uz.qarzdaftar.pro.feature.attachments

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.ShareFile
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AttachmentEntity
import uz.qarzdaftar.pro.database.ExtrasDao
import uz.qarzdaftar.pro.design.ConfirmDialog
import uz.qarzdaftar.pro.design.SectionTitle
import uz.qarzdaftar.pro.navigation.LocalSnackbar
import java.io.File
import java.util.UUID
import javax.inject.Inject

object Attachments {
    const val CUSTOMER = "customer"
    const val DEBT = "debt"
    fun dir(context: Context) = File(context.filesDir, "attachments").apply { mkdirs() }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AttachmentsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ExtrasDao,
    private val audit: AuditLogger,
) : ViewModel() {
    private val owner = MutableStateFlow<Pair<String, Long>?>(null)
    val items = owner.flatMapLatest { o -> if (o == null) flowOf(emptyList()) else dao.observeAttachments(o.first, o.second) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val busy = MutableStateFlow(false)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    fun bind(type: String, id: Long) { if (owner.value != type to id) owner.value = type to id }

    /** Rasmni nusxalab, 1600 px gacha kichraytirib, ilova ichki xotirasiga saqlaydi. */
    fun add(uri: Uri) = viewModelScope.launch {
        val o = owner.value ?: return@launch
        busy.value = true
        runCatching {
            val name = "${UUID.randomUUID()}.jpg"
            withContext(Dispatchers.IO) { saveScaled(uri, File(Attachments.dir(context), name)) }
            val id = dao.insertAttachment(AttachmentEntity(ownerType = o.first, ownerId = o.second, fileName = name))
            audit.log(o.first, o.second, "attach", "Rasm biriktirildi (#$id)")
        }.onFailure { _events.emit("Rasm saqlanmadi: ${it.message}") }
        busy.value = false
    }

    fun delete(a: AttachmentEntity) = viewModelScope.launch {
        withContext(Dispatchers.IO) { File(Attachments.dir(context), a.fileName).delete() }
        dao.deleteAttachment(a.id)
        audit.log(a.ownerType, a.ownerId, "detach", "Rasm o'chirildi (#${a.id})")
    }

    private fun saveScaled(uri: Uri, out: File) {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: error("Fayl ochilmadi")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: error("Rasm o'qilmadi")
        val rotation = runCatching {
            cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        val fixed = if (rotation != 0) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true) else bmp
        out.outputStream().use { fixed.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }
}

private fun loadThumb(file: File, max: Int): Bitmap? = runCatching {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, b)
    var s = 1
    while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= max) s *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
}.getOrNull()

/** Mijoz yoki qarz sahifasidagi "Rasmlar va hujjatlar" bo'limi. */
@Composable
fun AttachmentsSection(ownerType: String, ownerId: Long) {
    val vm: AttachmentsViewModel = hiltViewModel(key = "att-$ownerType-$ownerId")
    LaunchedEffect(ownerType, ownerId) { vm.bind(ownerType, ownerId) }
    val items by vm.items.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    var menu by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<AttachmentEntity?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.add(uri) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cameraUri?.let { vm.add(it) } }

    SectionTitle("Rasmlar va hujjatlar (${items.size})", action = {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.AddAPhoto, "Rasm qo'shish") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Kamera") }, leadingIcon = { Icon(Icons.Default.PhotoCamera, null) }, onClick = {
                    menu = false
                    val f = File(File(context.cacheDir, "camera").apply { mkdirs() }, "shot-${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
                    cameraUri = uri
                    runCatching { camera.launch(uri) }
                })
                DropdownMenuItem(text = { Text("Galereyadan") }, leadingIcon = { Icon(Icons.Default.PhotoLibrary, null) }, onClick = {
                    menu = false
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
            }
        }
    })
    if (items.isEmpty() && !busy) {
        Text("Tilxat, chek yoki hujjat rasmini biriktiring", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (busy) item { Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) } }
        items(items, key = { it.id }) { a ->
            val file = File(Attachments.dir(context), a.fileName)
            val bmp by produceState<Bitmap?>(null, a.fileName) { value = withContext(Dispatchers.IO) { loadThumb(file, 256) } }
            Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant).clickable { open = a }) {
                bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
        }
    }

    open?.let { a -> AttachmentViewer(a, onDelete = { vm.delete(a); open = null }, onClose = { open = null }) }
}

@Composable
private fun AttachmentViewer(a: AttachmentEntity, onDelete: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val file = remember(a.id) { File(Attachments.dir(context), a.fileName) }
    val bmp by produceState<Bitmap?>(null, a.id) { value = withContext(Dispatchers.IO) { loadThumb(file, 2048) } }
    var confirm by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Yopish", tint = Color.White) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Dates.formatDayTime(a.createdAt), color = Color.White, fontSize = 12.sp)
                }
                Row {
                    IconButton(onClick = { runCatching { ShareFile.share(context, copyForShare(context, file), "image/jpeg", "Rasmni ulashish") } }) {
                        Icon(Icons.Default.Share, "Ulashish", tint = Color.White)
                    }
                    IconButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, "O'chirish", tint = Color.White) }
                }
            }
        }
    }
    if (confirm) ConfirmDialog("Rasmni o'chirasizmi?", "Rasm butunlay o'chiriladi.", "O'chirish", onConfirm = { confirm = false; onDelete() }, onDismiss = { confirm = false })
}

/** Ulashish uchun nusxa (FileProvider "reports" papkasi orqali). */
private fun copyForShare(context: Context, f: File): File =
    File(ShareFile.reportsDir(context), "rasm-${f.name}").also { f.copyTo(it, overwrite = true) }
