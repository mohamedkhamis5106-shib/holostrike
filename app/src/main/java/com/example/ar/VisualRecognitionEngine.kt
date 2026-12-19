package com.example.ar

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.DetectedPersonOverlay
import com.example.data.model.RoomPlayer
import com.example.data.model.VisualSignature
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * On-device ML Kit analyzer combining Face Detection, Pose Detection, and optional QR Badge Scanning.
 * Extracts a compact HSV outfit + body proportion VisualSignature directly from camera frames so
 * enrolled whitelisted players are locked and unrecognized strangers are flagged & ignored.
 */
class VisualRecognitionAnalyzer(
    private val enrolledPlayersProvider: () -> List<RoomPlayer>,
    private val currentUserIdProvider: () -> String,
    private val scanQrEnabledProvider: () -> Boolean,
    private val onDetections: (List<DetectedPersonOverlay>) -> Unit,
    private val onQrCodeScanned: (String) -> Unit,
    private val isFrontCameraProvider: () -> Boolean = { false },
) : ImageAnalysis.Analyzer {

    private val isProcessing = AtomicBoolean(false)
    private var lastAnalyzedMs = 0L

    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.12f)
            .enableTracking()
            .build()
    )

    private val poseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val barcodeScanner = BarcodeScanning.getClient()

    val executor = Executors.newSingleThreadExecutor()

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedMs < 180L || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }
        lastAnalyzedMs = now

        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
            val width = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
            val height = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

            val faces = runCatching { Tasks.await(faceDetector.process(inputImage)) }.getOrDefault(emptyList())
            val pose = runCatching { Tasks.await(poseDetector.process(inputImage)) }.getOrNull()

            if (scanQrEnabledProvider()) {
                val codes = runCatching { Tasks.await(barcodeScanner.process(inputImage)) }.getOrDefault(emptyList())
                codes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue?.let { raw ->
                    onQrCodeScanned(raw)
                }
            }

            val bitmap = runCatching { imageProxy.toBitmap() }.getOrNull()
            val mirrored = isFrontCameraProvider()
            val enrolled = enrolledPlayersProvider().filter {
                it.isScanned && it.visualSignature != null && it.userId != currentUserIdProvider()
            }

            val overlays = mutableListOf<DetectedPersonOverlay>()

            // Compute primary body silhouette from Pose landmarks if present
            val poseBox = pose?.let { p ->
                val landmarks = p.allPoseLandmarks.filter { it.inFrameLikelihood > 0.45f }
                if (landmarks.size >= 5) {
                    val minX = landmarks.minOf { it.position.x }
                    val maxX = landmarks.maxOf { it.position.x }
                    val minY = landmarks.minOf { it.position.y }
                    val maxY = landmarks.maxOf { it.position.y }
                    val ls = p.getPoseLandmark(PoseLandmark.LEFT_SHOULDER)
                    val rs = p.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER)
                    val shoulderW = if (ls != null && rs != null) abs(ls.position.x - rs.position.x) else (maxX - minX) * 0.65f
                    Triple(
                        Rect(minX.toInt(), minY.toInt(), maxX.toInt(), maxY.toInt()),
                        shoulderW,
                        true,
                    )
                } else null
            }

            // Build overlays for each detected face (handles multiple people: friend + stranger in same frame!)
            for (face in faces) {
                val fb = face.boundingBox
                val faceW = fb.width().coerceAtLeast(1)
                val faceH = fb.height().coerceAtLeast(1)
                val faceRatio = (faceW.toFloat() / faceH.toFloat()).coerceIn(0.5f, 1.3f)

                val personRect = Rect(
                    (fb.left - faceW * 0.85f).toInt().coerceAtLeast(0),
                    (fb.top - faceH * 0.25f).toInt().coerceAtLeast(0),
                    (fb.right + faceW * 0.85f).toInt().coerceAtMost(width),
                    (fb.bottom + faceH * 3.2f).toInt().coerceAtMost(height),
                )
                val shoulderRatio = if (poseBox != null && faceW > 0) {
                    (poseBox.second / faceW).coerceIn(1.2f, 3.8f)
                } else 2.15f

                val sig = extractSignature(bitmap, personRect, faceRatio, shoulderRatio)
                val bestMatch = findBestWhitelistMatch(sig, enrolled)
                val norm = normalizeRect(personRect, width, height, mirrored)

                overlays.add(
                    DetectedPersonOverlay(
                        trackingId = "face-${face.trackingId ?: fb.centerX()}",
                        leftNorm = norm.first,
                        topNorm = norm.second,
                        rightNorm = norm.third,
                        bottomNorm = norm.fourth,
                        signature = sig,
                        matchedPlayerUid = bestMatch?.first?.userId,
                        matchedCallsign = bestMatch?.first?.callsign,
                        matchedTeam = bestMatch?.first?.team ?: com.example.data.model.Team.NONE,
                        matchedHp = bestMatch?.first?.hp ?: 100,
                        matchedMaxHp = bestMatch?.first?.maxHp ?: 100,
                        confidence = bestMatch?.second ?: 0f,
                        hasFace = true,
                        hasPose = poseBox != null,
                    )
                )
            }

            // If no face detected but pose detected (e.g. player facing sideways / across room), still track body!
            if (overlays.isEmpty() && poseBox != null) {
                val rect = poseBox.first
                val sig = extractSignature(bitmap, rect, 0.78f, (poseBox.second / (rect.width() * 0.35f).coerceAtLeast(1f)).coerceIn(1.2f, 3.6f))
                val bestMatch = findBestWhitelistMatch(sig, enrolled)
                val norm = normalizeRect(rect, width, height, mirrored)
                overlays.add(
                    DetectedPersonOverlay(
                        trackingId = "pose-primary",
                        leftNorm = norm.first,
                        topNorm = norm.second,
                        rightNorm = norm.third,
                        bottomNorm = norm.fourth,
                        signature = sig,
                        matchedPlayerUid = bestMatch?.first?.userId,
                        matchedCallsign = bestMatch?.first?.callsign,
                        matchedTeam = bestMatch?.first?.team ?: com.example.data.model.Team.NONE,
                        matchedHp = bestMatch?.first?.hp ?: 100,
                        matchedMaxHp = bestMatch?.first?.maxHp ?: 100,
                        confidence = bestMatch?.second ?: 0f,
                        hasFace = false,
                        hasPose = true,
                    )
                )
            }

            bitmap?.recycle()
            onDetections(overlays)
        } catch (e: Exception) {
            Log.w("VisualRec", "Frame analysis skipped: ${e.message}")
        } finally {
            isProcessing.set(false)
            imageProxy.close()
        }
    }

    private fun findBestWhitelistMatch(
        live: VisualSignature,
        enrolled: List<RoomPlayer>,
    ): Pair<RoomPlayer, Float>? {
        val threshold = 0.68f
        var best: Pair<RoomPlayer, Float>? = null
        for (p in enrolled) {
            val sig = p.visualSignature ?: continue
            val sim = live.similarityTo(sig)
            if (sim >= threshold && (best == null || sim > best.second)) {
                best = p to sim
            }
        }
        return best
    }

    private data class Quad(val first: Float, val second: Float, val third: Float, val fourth: Float)

    private fun normalizeRect(r: Rect, width: Int, height: Int, mirrored: Boolean): Quad {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        var l = (r.left / w).coerceIn(0f, 1f)
        var t = (r.top / h).coerceIn(0f, 1f)
        var ri = (r.right / w).coerceIn(0f, 1f)
        var b = (r.bottom / h).coerceIn(0f, 1f)
        if (mirrored) {
            val nl = 1f - ri
            val nr = 1f - l
            l = nl
            ri = nr
        }
        return Quad(l, t, max(ri, l + 0.08f).coerceAtMost(1f), max(b, t + 0.12f).coerceAtMost(1f))
    }

    private fun extractSignature(
        bitmap: Bitmap?,
        personRect: Rect,
        faceRatio: Float,
        shoulderRatio: Float,
    ): VisualSignature {
        if (bitmap == null) {
            return VisualSignature(faceAspectRatio = faceRatio, shoulderToHeadRatio = shoulderRatio)
        }
        val bw = bitmap.width
        val bh = bitmap.height
        // Sample upper torso region (30%..55% height of person box)
        val uTop = (personRect.top + personRect.height() * 0.30f).toInt().coerceIn(0, bh - 1)
        val uBot = (personRect.top + personRect.height() * 0.56f).toInt().coerceIn(uTop + 1, bh)
        val uLeft = (personRect.left + personRect.width() * 0.25f).toInt().coerceIn(0, bw - 1)
        val uRight = (personRect.left + personRect.width() * 0.75f).toInt().coerceIn(uLeft + 1, bw)

        // Sample lower torso region (60%..88% height of person box)
        val lTop = (personRect.top + personRect.height() * 0.60f).toInt().coerceIn(0, bh - 1)
        val lBot = (personRect.top + personRect.height() * 0.88f).toInt().coerceIn(lTop + 1, bh)

        val upperHsv = sampleAverageHsv(bitmap, uLeft, uTop, uRight, uBot)
        val lowerHsv = sampleAverageHsv(bitmap, uLeft, lTop, uRight, lBot)
        return VisualSignature(
            upperHue = upperHsv[0],
            upperSat = upperHsv[1],
            upperVal = upperHsv[2],
            lowerHue = lowerHsv[0],
            lowerSat = lowerHsv[1],
            lowerVal = lowerHsv[2],
            upperColorHex = hsvToHex(upperHsv),
            lowerColorHex = hsvToHex(lowerHsv),
            faceAspectRatio = faceRatio,
            shoulderToHeadRatio = shoulderRatio,
        )
    }

    private fun sampleAverageHsv(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int): FloatArray {
        val stepX = max(1, (right - left) / 6)
        val stepY = max(1, (bottom - top) / 6)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val pixel = bmp.getPixel(min(x, bmp.width - 1), min(y, bmp.height - 1))
                rSum += Color.red(pixel)
                gSum += Color.green(pixel)
                bSum += Color.blue(pixel)
                count++
                x += stepX
            }
            y += stepY
        }
        if (count == 0) return floatArrayOf(190f, 0.5f, 0.5f)
        val hsv = FloatArray(3)
        Color.RGBToHSV((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt(), hsv)
        return hsv
    }

    private fun hsvToHex(hsv: FloatArray): String {
        val c = Color.HSVToColor(hsv)
        return String.format("#%06X", 0xFFFFFF and c)
    }

    fun release() {
        runCatching { faceDetector.close() }
        runCatching { poseDetector.close() }
        runCatching { barcodeScanner.close() }
        executor.shutdown()
    }
}
