package com.viktoriastoycheva.manicurear.ar

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

/**
 * Wraps MediaPipe HandLandmarker.
 *
 * The result listener now receives [imageWidth] and [imageHeight] alongside
 * the result so callers can pass them to [OverlayView] for correct coordinate
 * mapping. Both values are the dimensions of the bitmap fed to MediaPipe —
 * i.e. the landscape camera frame BEFORE any rotation.
 */
class HandTrackingHelper(
    context: Context,
    private val resultListener: (result: HandLandmarkerResult, imageWidth: Int, imageHeight: Int) -> Unit
) {
    private var handLandmarker: HandLandmarker? = null

    // Captured in detectHands() and forwarded to the async result callback
    @Volatile private var lastImageWidth = 0
    @Volatile private var lastImageHeight = 0

    init {
        setupHandLandmarker(context)
    }

    private fun setupHandLandmarker(context: Context) {
        val baseOptionsBuilder = BaseOptions.builder()
            .setModelAssetPath("hand_landmarker.task")

        val optionsBuilder = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptionsBuilder.build())
            .setMinHandDetectionConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener { result, _ ->
                // REMOVING isNotEmpty() check
                // We want to ALWAYS send results, even if it's empty,
                // so that OverlayView knows when to clear the nails.
                resultListener(result, lastImageWidth, lastImageHeight)
            }

        handLandmarker = HandLandmarker.createFromOptions(context, optionsBuilder.build())
    }

    /**
     * Feed a new camera frame to the landmarker.
     *
     * @param bitmap    Raw camera frame (landscape orientation, before rotation).
     * @param timestamp Monotonically increasing timestamp in microseconds.
     */
    fun detectHands(bitmap: Bitmap, timestamp: Long) {
        lastImageWidth = bitmap.width
        lastImageHeight = bitmap.height

        try {
            // MediaPipe works best when the image is properly oriented.
            // As we are already correcting the coordinates in OverlayView, here we just pass the Bitmap.
            val mpImage = BitmapImageBuilder(bitmap).build()
            handLandmarker?.detectAsync(mpImage, timestamp)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // It's good practice to add a close method to not waste any resources
    fun close() {
        handLandmarker?.close()
    }
}