package com.lipabill.app.ui.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.lipabill.app.metrics.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Offline QR reading outside the live camera: gallery screenshots, and camera frames
 * while Play Services is still fetching the (unbundled) ML Kit barcode model.
 * ZXing is fully offline and already in the app.
 */
object QrImageDecoder {
    private const val TAG = "LipaBill.QrImage"
    /** Screenshots are big; QR modules stay readable well below this. */
    private const val MAX_SIDE = 2_048

    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    /** Y plane of a camera frame. */
    fun decodeLuminance(bytes: ByteArray, rowStride: Int, width: Int, height: Int): String? =
        decode(PlanarYUVLuminanceSource(bytes, rowStride, height, 0, 0, width, height, false))

    fun decodeBitmap(bitmap: Bitmap): String? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return decode(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))
    }

    private fun decode(source: LuminanceSource): String? {
        val reader = QRCodeReader()
        return try {
            reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
        } catch (_: NotFoundException) {
            // A dark-on-light screenshot inverted by a dark theme still scans.
            try {
                reader.reset()
                reader.decode(BinaryBitmap(HybridBinarizer(source.invert())), hints).text
            } catch (_: ReaderException) {
                null
            }
        } catch (_: ReaderException) {
            null
        }
    }

    /** Every QR value in a picked image: ML Kit first, ZXing when the model isn't ready. */
    suspend fun decodeUri(context: Context, uri: Uri): List<String> = withContext(Dispatchers.IO) {
        val bitmap = loadBitmap(context, uri) ?: return@withContext emptyList()
        try {
            val fromMlKit = runCatching {
                val scanner = BarcodeScanning.getClient(
                    BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                )
                try {
                    scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
                        .mapNotNull { it.rawValue?.takeIf(String::isNotBlank) }
                } finally {
                    scanner.close()
                }
            }.onFailure { AppLog.w(TAG, "mlkit_image_unavailable", it) }.getOrNull().orEmpty()
            fromMlKit.ifEmpty { listOfNotNull(decodeBitmap(bitmap)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun loadBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.onFailure { AppLog.w(TAG, "image_load_failed", it) }.getOrNull()
}
