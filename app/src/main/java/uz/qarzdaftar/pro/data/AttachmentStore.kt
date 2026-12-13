package uz.qarzdaftar.pro.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.qarzdaftar.pro.database.AttachmentEntity
import uz.qarzdaftar.pro.database.ExtrasDao
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Rasmlarni ilova ichki xotirasiga (kichraytirib, to'g'ri burilgan holda) saqlash. */
@Singleton
class AttachmentStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ExtrasDao,
    private val audit: AuditLogger,
) {
    fun dir() = File(context.filesDir, "attachments").apply { mkdirs() }
    fun file(a: AttachmentEntity) = File(dir(), a.fileName)

    suspend fun add(uri: Uri, ownerType: String, ownerId: Long, note: String = ""): Long {
        val name = "${UUID.randomUUID()}.jpg"
        withContext(Dispatchers.IO) { saveScaled(uri, File(dir(), name)) }
        val id = dao.insertAttachment(AttachmentEntity(ownerType = ownerType, ownerId = ownerId, fileName = name, note = note))
        audit.log(ownerType, ownerId, "attach", "Rasm biriktirildi (#$id)")
        return id
    }

    suspend fun delete(a: AttachmentEntity) {
        withContext(Dispatchers.IO) { file(a).delete() }
        dao.deleteAttachment(a.id)
        audit.log(a.ownerType, a.ownerId, "detach", "Rasm o'chirildi (#${a.id})")
    }

    private fun saveScaled(uri: Uri, out: File) {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: error("Fayl ochilmadi")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2000) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: error("Rasm o'qilmadi")
        val rotation = runCatching { cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0 }.getOrDefault(0)
        val fixed = if (rotation != 0) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true) else bmp
        out.outputStream().use { fixed.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }
}
