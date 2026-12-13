package uz.qarzdaftar.pro.core

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object ShareFile {
    fun reportsDir(context: Context) = File(context.cacheDir, "reports").apply { mkdirs() }

    fun share(context: Context, file: File, mime: String, title: String = "Ulashish") {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Fayl nomi uchun xavfsiz matn. */
    fun safeName(s: String) = s.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().replace(' ', '_').ifEmpty { "hisobot" }

    const val PDF = "application/pdf"
    const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
}
