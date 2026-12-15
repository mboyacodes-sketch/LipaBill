@file:OptIn(androidx.camera.core.ExperimentalGetImage::class)

package com.lipabill.app.ui.tickets

import com.lipabill.app.metrics.AppLog
import com.lipabill.app.ui.theme.lipaTextButtonColors
import android.view.ViewGroup
import com.lipabill.app.metrics.AppCrashReporting
import androidx.activity.compose.BackHandler
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberUpdatedState
import com.lipabill.app.ui.scan.QrImageDecoder
import java.util.concurrent.atomic.AtomicReference
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Space
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import android.os.SystemClock
import com.lipabill.app.data.tickets.BarcodeSpec
import com.lipabill.app.data.tickets.BarcodeSpecReader
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

private const val TAG = "LipaBill.QrScan"

/** How long to keep scanning for a frame zxing can read before accepting ML Kit alone. */
private const val SpecWaitMs = 1_500L

private class Luminance(val bytes: ByteArray, val rowStride: Int, val width: Int, val height: Int)

private fun copyLuminance(proxy: androidx.camera.core.ImageProxy): Luminance {
    val plane = proxy.planes[0]
    val buffer = plane.buffer.duplicate().apply { rewind() }
    val bytes = ByteArray(plane.rowStride * proxy.height)
    buffer.get(bytes, 0, minOf(buffer.remaining(), bytes.size))
    return Luminance(bytes, plane.rowStride, proxy.width, proxy.height)
}

/** Ticket defaults; Scan to Pay narrows to QR and adds torch, gallery, and haptics. */
data class QrScannerOptions(
    val formats: List<Int> = listOf(
        Barcode.FORMAT_QR_CODE,
        Barcode.FORMAT_PDF417,
        Barcode.FORMAT_AZTEC,
        Barcode.FORMAT_DATA_MATRIX
    ),
    /** Wait briefly for zxing to read EC level / version (passes need it). */
    val readSpec: Boolean = true,
    /** False keeps scanning (e.g. a Wi-Fi QR when paying) and calls [onRejected] once per value. */
    val accept: (String) -> Boolean = { true },
    val onRejected: ((String) -> Unit)? = null,
    val title: String = "Rear camera · hold steady on the QR",
    val hint: String = "Hold the code inside the frame",
    /** Overrides [hint] while set, e.g. why the last code was rejected. */
    val message: String? = null,
    val frameColor: Color = Color.White.copy(alpha = 0.92f),
    val showTorch: Boolean = false,
    val onPickImage: (() -> Unit)? = null,
    val pickImageLabel: String = "Pick from gallery",
    /** Decode QR frames with zxing when ML Kit's model isn't downloaded yet. */
    val zxingFallback: Boolean = false,
    val hapticOnLock: Boolean = false
)

/**
 * In-app QR scanner using CameraX (back camera) + ML Kit.
 * Follows the current window size; it does not lock orientation.
 * Locks onto the first accepted value and stops analysing.
 */
@Composable
fun QrScannerScreen(
    /** Raw payload (untrimmed) and, when zxing could read the frame, its encoding spec. */
    onResult: (value: String, spec: BarcodeSpec?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    options: QrScannerOptions = QrScannerOptions()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val handled = remember { AtomicBoolean(false) }
    val firstHitAt = remember { AtomicLong(0L) }
    val lastRejected = remember { AtomicReference<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    val currentOptions by rememberUpdatedState(options)
    val currentOnResult by rememberUpdatedState(onResult)

    fun lock(view: PreviewView, value: String, spec: BarcodeSpec?, analysis: ImageAnalysis) {
        if (!handled.compareAndSet(false, true)) return
        view.post {
            analysis.clearAnalyzer()
            if (currentOptions.hapticOnLock) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.CONFIRM
                    } else {
                        HapticFeedbackConstants.VIRTUAL_KEY
                    }
                )
            }
            currentOnResult(value, spec)
        }
    }

    /** True when the value may lock; otherwise reports it once and keeps scanning. */
    fun accepted(view: PreviewView, value: String): Boolean {
        if (currentOptions.accept(value)) return true
        if (lastRejected.getAndSet(value) != value) {
            view.post { currentOptions.onRejected?.invoke(value) }
        }
        return false
    }

    BackHandler(onBack = onCancel)

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    val scanner = remember {
        val formats = options.formats.ifEmpty { listOf(Barcode.FORMAT_QR_CODE) }
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(formats.first(), *formats.drop(1).toIntArray())
                .build()
        )
    }

    DisposableEffect(scanner) {
        onDispose { scanner.close() }
    }

    LaunchedEffect(previewView, lifecycleOwner) {
        val view = previewView ?: return@LaunchedEffect
        try {
            val cameraProvider = awaitCameraProvider(context)
            cameraProvider.unbindAll()

            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .build()
                .also { it.surfaceProvider = view.surfaceProvider }

            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()

            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                if (handled.get()) {
                    imageProxy.close()
                    return@setAnalyzer
                }
                val mediaImage = imageProxy.image
                if (mediaImage == null) {
                    imageProxy.close()
                    return@setAnalyzer
                }
                val image = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees
                )
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val value = barcodes
                            .asSequence()
                            .mapNotNull { it.rawValue }
                            .firstOrNull { it.isNotBlank() }
                        if (value == null || handled.get()) return@addOnSuccessListener
                        if (!accepted(view, value)) return@addOnSuccessListener
                        if (!currentOptions.readSpec) {
                            lock(view, value, null, analysis)
                            return@addOnSuccessListener
                        }
                        // Copy luminance while the frame is still open, then read the
                        // EC level / version with zxing off the main thread.
                        val luma = runCatching { copyLuminance(imageProxy) }.getOrNull()
                        runCatching {
                            analysisExecutor.execute {
                                val spec = luma?.let {
                                    runCatching {
                                        BarcodeSpecReader.fromLuminance(
                                            it.bytes, it.rowStride, it.width, it.height, value
                                        )
                                    }.getOrNull()
                                }
                                val now = SystemClock.elapsedRealtime()
                                firstHitAt.compareAndSet(0L, now)
                                val waited = now - firstHitAt.get()
                                if (spec != null || waited >= SpecWaitMs) {
                                    lock(view, value, spec, analysis)
                                }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        AppLog.w(TAG, "barcode_scan_fail", e)
                        // Unbundled model still downloading: read the frame with zxing instead.
                        if (!currentOptions.zxingFallback || handled.get()) return@addOnFailureListener
                        val luma = runCatching { copyLuminance(imageProxy) }.getOrNull()
                            ?: return@addOnFailureListener
                        runCatching {
                            analysisExecutor.execute {
                                val value = QrImageDecoder.decodeLuminance(
                                    luma.bytes, luma.rowStride, luma.width, luma.height
                                ) ?: return@execute
                                if (accepted(view, value)) lock(view, value, null, analysis)
                            }
                        }
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            }

            val selector = CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                .build()

            camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                analysis
            )
            cameraError = null
        } catch (t: Throwable) {
            AppLog.e(TAG, "camera_bind_failed", t)
            AppCrashReporting.recordCaught(t)
            cameraError = t.message ?: "Couldn’t open the rear camera"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }.also { previewView = it }
            }
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val box = size.minDimension * 0.68f
            val left = (size.width - box) / 2f
            val top = (size.height - box) / 2.4f
            drawRoundRect(
                color = options.frameColor,
                topLeft = Offset(left, top),
                size = Size(box, box),
                cornerRadius = CornerRadius(28f, 28f),
                style = Stroke(width = 5f)
            )
        }

        IconButton(
            onClick = onCancel,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(
                    WindowInsets.statusBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(Space.page)
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Close",
                tint = Color.White
            )
        }

        val flash = camera?.takeIf { options.showTorch && it.cameraInfo.hasFlashUnit() }
        if (flash != null) {
            IconButton(
                onClick = {
                    torchOn = !torchOn
                    flash.cameraControl.enableTorch(torchOn)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(
                        WindowInsets.statusBars.union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(Space.page)
                    .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                Icon(
                    if (torchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                    contentDescription = if (torchOn) "Turn torch off" else "Turn torch on",
                    tint = Color.White
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(Space.page)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .padding(Space.card),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = options.title,
                style = HomeType.rowTitle,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(Space.tight))
            Text(
                text = cameraError ?: options.message ?: options.hint,
                style = HomeType.caption,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
            options.onPickImage?.let { pick ->
                Spacer(modifier = Modifier.height(Space.gap))
                TextButton(colors = lipaTextButtonColors(), onClick = pick) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(Space.tight))
                    Text(options.pickImageLabel, style = HomeType.rowTitle, color = Color.White)
                }
            }
        }
    }
}

private suspend fun awaitCameraProvider(context: android.content.Context): ProcessCameraProvider {
    val future = ProcessCameraProvider.getInstance(context)
    return suspendCancellableCoroutine { cont ->
        future.addListener(
            {
                try {
                    cont.resume(future.get())
                } catch (t: Throwable) {
                    cont.resumeWithException(t)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }
}
