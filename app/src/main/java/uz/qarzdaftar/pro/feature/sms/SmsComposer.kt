package uz.qarzdaftar.pro.feature.sms

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import uz.qarzdaftar.pro.design.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.pro.data.SmsDraft
import uz.qarzdaftar.pro.design.AppColors

/**
 * SMS oynasi. Google Play siyosati tufayli ilova SMS'ni o'zi yubormaydi:
 * matn tayyorlanadi va telefonning standart SMS ilovasi ochiladi – foydalanuvchi "Yuborish"ni o'zi bosadi.
 * Operator narxi foydalanuvchi tarifiga ko'ra olinadi.
 */
@Composable
fun SmsDraftDialog(draft: SmsDraft, onSent: (String) -> Unit, onDismiss: () -> Unit, onSendDirect: (String) -> Unit = onSent) {
    val context = LocalContext.current
    var body by remember(draft) { mutableStateOf(draft.body) }
    val segments = (body.length + 69) / 70
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SMS: ${draft.type.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kimga: ${draft.phone}")
                if (draft.autoSend) Text("To'g'ridan-to'g'ri yuboriladi", fontSize = 12.sp, color = AppColors.finance.info)
                OutlinedTextField(body, { body = it }, modifier = Modifier.fillMaxWidth(), minLines = 4)
                Text("${body.length} belgi · taxminan $segments ta SMS (kirill/apostrof bilan 70 belgidan)", fontSize = 12.sp)
                if (draft.alreadySentRecently) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, null, tint = AppColors.finance.warning, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Bu turdagi SMS oxirgi 24 soatda allaqachon yuborilgan.", color = AppColors.finance.warning, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (draft.autoSend) {
                TextButton(enabled = body.isNotBlank(), onClick = { onSendDirect(body) }) { Text("Yuborish") }
            } else {
                TextButton(enabled = body.isNotBlank(), onClick = {
                    if (openSmsApp(context, draft.phone, body)) onSent(body) else onDismiss()
                }) { Text("SMS ilovasida ochish") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

fun openSmsApp(context: Context, phone: String, body: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).putExtra("sms_body", body).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    android.widget.Toast.makeText(context, uz.qarzdaftar.pro.design.tr("Telefonda SMS ilovasi topilmadi"), android.widget.Toast.LENGTH_LONG).show()
    false
}

fun dial(context: Context, phone: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(context, uz.qarzdaftar.pro.design.tr("Qo'ng'iroq ilovasi topilmadi"), android.widget.Toast.LENGTH_LONG).show()
    }
}
