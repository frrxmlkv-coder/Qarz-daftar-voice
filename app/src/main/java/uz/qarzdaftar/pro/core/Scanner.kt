package uz.qarzdaftar.pro.core

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.tasks.await

/**
 * Shtrix-kod / QR skaner. Google Play xizmatlarining tayyor skaneri ishlatiladi – kamera ruxsati kerak emas.
 * Birinchi marta ishlatilganda skaner moduli yuklanadi (internet kerak), keyin oflayn ishlaydi.
 * null – foydalanuvchi bekor qildi.
 */
suspend fun scanBarcode(context: Context): Result<String?> = runCatching {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_QR_CODE,
        )
        .enableAutoZoom()
        .build()
    val result = GmsBarcodeScanning.getClient(context, options).startScan().await()
    result.rawValue?.trim()
}.recoverCatching { e ->
    if (e is java.util.concurrent.CancellationException) null
    else if (e is com.google.mlkit.common.MlKitException && e.errorCode == com.google.mlkit.common.MlKitException.CODE_SCANNER_CANCELLED) null
    else throw IllegalStateException(
        "Skaner ishga tushmadi. Google Play xizmatlari yangilanganini va birinchi marta internet borligini tekshiring.", e,
    )
}
