package com.privacyscreen.filter

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.Executors

/**
 * Vigila la cámara frontal y cuenta cuántas caras miran la pantalla.
 * Todo se hace en el dispositivo; las imágenes nunca se guardan ni se envían.
 */
class FaceGuard(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val onBlackout: (on: Boolean, message: String) -> Unit,
) {
    var hideWhenEmpty = false

    private val executor = Executors.newSingleThreadExecutor()
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.08f) // detecta también caras pequeñas (personas detrás o al lado)
            .build()
    )

    private var provider: ProcessCameraProvider? = null
    @Volatile private var stopped = false
    @Volatile private var lastAnalysis = 0L

    private var extraSince = 0L
    private var emptySince = 0L
    private var lastThreat = 0L
    private var snoozeUntil = 0L
    private var blackout = false

    fun start() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (stopped) return@addListener
            val p = try { future.get() } catch (e: Exception) {
                Log.e(TAG, "No se pudo abrir la cámara", e); return@addListener
            }
            val selector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                )
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(selector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { analyze(it) }
            try {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                provider = p
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo vincular la cámara frontal", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyze(proxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = proxy.image
        if (stopped || media == null || now - lastAnalysis < ANALYSIS_INTERVAL_MS) {
            proxy.close(); return
        }
        lastAnalysis = now
        val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        detector.process(input)
            .addOnSuccessListener { faces -> evaluate(faces.size) }
            .addOnCompleteListener { proxy.close() }
    }

    /** Se ejecuta en el hilo principal. */
    private fun evaluate(count: Int) {
        if (stopped) return
        val now = SystemClock.elapsedRealtime()
        if (now < snoozeUntil) {
            extraSince = 0L; emptySince = 0L
            return
        }
        extraSince = if (count >= 2) (if (extraSince == 0L) now else extraSince) else 0L
        emptySince = if (count == 0) (if (emptySince == 0L) now else emptySince) else 0L

        val intruder = extraSince != 0L && now - extraSince >= INTRUDER_CONFIRM_MS
        val absent = hideWhenEmpty && emptySince != 0L && now - emptySince >= ABSENT_CONFIRM_MS

        if (intruder || absent) {
            lastThreat = now
            if (!blackout) {
                blackout = true
                onBlackout(true, if (intruder) "Otra persona está mirando tu pantalla" else "No se detecta a nadie mirando")
            }
        } else if (blackout && now - lastThreat >= RELEASE_MS) {
            blackout = false
            onBlackout(false, "")
        }
    }

    /** El usuario tocó la pantalla negra: dejar ver unos segundos. */
    fun snooze(ms: Long) {
        snoozeUntil = SystemClock.elapsedRealtime() + ms
        blackout = false
    }

    fun stop() {
        stopped = true
        try { provider?.unbindAll() } catch (_: Exception) { }
        provider = null
        detector.close()
        executor.shutdown()
    }

    private companion object {
        const val TAG = "FaceGuard"
        const val ANALYSIS_INTERVAL_MS = 250L
        const val INTRUDER_CONFIRM_MS = 300L
        const val ABSENT_CONFIRM_MS = 2500L
        const val RELEASE_MS = 1500L
    }
}
