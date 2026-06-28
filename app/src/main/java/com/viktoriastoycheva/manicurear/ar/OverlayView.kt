package com.viktoriastoycheva.manicurear.ar

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.viktoriastoycheva.manicurear.R
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlin.div
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.times

class OverlayView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private var results: HandLandmarkerResult? = null
    private var nailBitmap: Bitmap? = null

    // We keep the points to make it smoother (removes jitter/trembling)
    //private var smoothedPoints = mutableMapOf<Int, Pair<Float, Float>>()
    //private val smoothingFactor = 0.85f // Quick enough but also stable

    // TODOR
    private val density = context.resources.displayMetrics.density // Get the density of the display
    private var lastTimestampNs: Long = 0L

    //TODOR IMAGE SRC INFO
    private var imageWidth = 1
    private var imageHeight = 1
    private var isFrontCamera = false
    private var scaledW = 0f
    private var scaledH = 0f
    private var offsetX = 0f
    private var offsetY = 0f

    //TODOR
    fun setImageSourceInfo(imageWidth: Int, imageHeight: Int, isFrontCamera: Boolean = false) {
        this.imageWidth    = imageWidth
        this.imageHeight   = imageHeight
        this.isFrontCamera = isFrontCamera

    }

    // TODOR:
    // ── SMOOTHING ─────────────────────────────────────────────────────────────
    //
    // One Euro Filter per landmark index, per axis (X and Y tracked separately).
    //
    // We smooth ALL points that feed into the final nail transform — both the
    // fingertip AND the knuckle — because the rotation angle is derived from
    // the vector between them. If only one end is smoothed, the angle still
    // jitters.
    //
    // Map key: landmark index (0-20)
    // Map value: PointFilters(filterX, filterY) for that landmark
    //
    private data class PointFilters(
        val x: OneEuroFilterAlg = OneEuroFilterAlg(minCutoff = 1.0f, beta = 0.007f),
        val y: OneEuroFilterAlg = OneEuroFilterAlg(minCutoff = 1.0f, beta = 0.007f)
    )

    private val visibilityFilters = Array(2) {
        OneEuroFilterAlg(minCutoff = 3.0f, beta = 0.0f)
    }

    private val nailPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val landmarkFilters = mutableMapOf<Int, PointFilters>()

    init {
        try {
            // Loading texture
            val original = BitmapFactory.decodeResource(resources, R.drawable.nail_texture)
            nailBitmap = original
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * TODOR:
     * Called by the camera pipeline with fresh MediaPipe results.
     * Pass System.nanoTime() captured at the same moment as the camera frame
     * for the most accurate dt calculation inside the filter.
     */
    fun setResults(
        handLandmarkerResult: HandLandmarkerResult?,
        imageWidth:Int = this.imageWidth,
        imageHeight: Int = this.imageHeight,
        timestampNs: Long = System.nanoTime()
    ) {
        setImageSourceInfo(imageWidth, imageHeight, isFrontCamera)
        results = handLandmarkerResult
        lastTimestampNs = timestampNs
        // If there is no hand, we clear everything immediately
        if (handLandmarkerResult == null || handLandmarkerResult.landmarks().isEmpty()) {
            // If hand disappears reset all filters so there's no stale state the next time hand enters the frame
            landmarkFilters.values.forEach { pf ->
                pf.x.reset()
                pf.y.reset()
            }
            landmarkFilters.clear()
        }
        invalidate()
    }


    private fun isPalmFacingCamera(
        landmarks: List<NormalizedLandmark>,
        handLabel: String
    ): Boolean {
        val wrist = landmarks[0]
        val indexMCP = landmarks[5]
        val pinkyMCP = landmarks[17]

        val v1x = indexMCP.x() - wrist.x()
        val v1y = indexMCP.y() - wrist.y()
        val v2x = pinkyMCP.x() - wrist.x()
        val v2y = pinkyMCP.y() - wrist.y()

        val crossZ = v1x * v2y - v1y * v2x

        val threshold = 0.015f

        return if (isFrontCamera) {
            if (handLabel == "Right") crossZ > threshold else crossZ < -threshold
        } else {
            if (handLabel == "Left") crossZ > threshold else crossZ < -threshold
        }
    }

    private fun isHandClosed(landmarks: List<NormalizedLandmark>): Boolean {
        val wrist = landmarks[0]

        val fingerPairs = listOf(
            8 to 5,      // index
            12 to 9,     // middle
            16 to 13,    // ring
            20 to 17     // pinky
        )

        fun dist3d(a: NormalizedLandmark, b: NormalizedLandmark): Float {
            val dx = a.x() - b.x()
            val dy = a.y() - b.y()
            val dz = a.z() - b.z()
            return sqrt(dx * dx + dy * dy + dz * dz)
        }

        var curledCount = 0
        for ((tipIdx, mcpIdx) in fingerPairs) {
            val tipDist = dist3d(landmarks[tipIdx], wrist)
            val mcpDist = dist3d(landmarks[mcpIdx], wrist)
            if (tipDist < mcpDist * 1.35f) curledCount++
        }

        return curledCount >= 2
    }


    // Method to change the design in real time
    fun updateNailTexture(newBitmap: Bitmap) {
        // Sizing the new Bitmap immediately so that we don't do it in draw()
        nailBitmap = newBitmap
        invalidate() // Redrawing the screen
    }

    //TODOR ORIENTATION DETECTION
    // ── Orientation detection ─────────────────────────────────────────────────

    /**
     * Returns a raw visibility target [0.0, 1.0] for one detected hand.
     *
     *  1.0 = nails facing camera   → draw at full opacity
     *  0.0 = palm facing camera    → draw at zero opacity (hidden)
     *
     * METHOD — 2-D cross product of the palm plane:
     *
     *   v1 = landmark[5]  (index MCP) − landmark[0] (wrist)
     *   v2 = landmark[17] (pinky MCP) − landmark[0] (wrist)
     *   crossZ = v1.x × v2.y − v1.y × v2.x
     *
     * crossZ encodes the winding order of the palm triangle in image space:
     *
     *   Back camera, right hand (MediaPipe reports "Left"):
     *     nails toward camera → crossZ < 0   → show
     *     palm toward camera  → crossZ > 0   → hide
     *
     *   Back camera, left hand (MediaPipe reports "Right"):
     *     nails toward camera → crossZ > 0   → show
     *     palm toward camera  → crossZ < 0   → hide
     *
     * WHY THE LABELS SEEM INVERTED:
     *   A back camera produces a non-mirrored image. MediaPipe assigns
     *   handedness from the image's left/right, which is the mirror of the
     *   person's actual hand. So MediaPipe "Left" = person's right hand,
     *   "Right" = person's left hand. This flips the expected crossZ sign.
     *   The front camera does mirror the image, so no flip is needed there.
     *
     * THRESHOLD (0.015):
     *   A small dead-zone around zero prevents flickering when the hand is
     *   nearly edge-on (crossZ ≈ 0). Adjust if the transition feels too late
     *   or too early.
     */
    private fun computeRawVisibility(
        landmarks: List<NormalizedLandmark>,
        handLabel: String
    ): Float {
        val palmFacing = isPalmFacingCamera(landmarks, handLabel)
        val fist = isHandClosed(landmarks)

        val hidden = (palmFacing && !fist) || (!palmFacing && fist)
        return if (hidden) 0f else 1f
    }

    //TODOR
    /**
     * Converts a normalized MediaPipe landmark into view-space pixel coordinates,
     * correctly accounting for:
     *
     *  1. The 90° rotation between the landscape camera frame and the portrait view.
     *  2. The aspect-ratio difference between the camera image and the view — this
     *     is the root cause of the positional offset seen on the S25 Ultra.
     *  3. Whether the camera is front-facing (mirrors the X axis).
     *
     * The camera sensor delivers landscape frames. In portrait mode the image is
     * effectively rotated 90° CW, swapping the axes:
     *
     *   landscape width  (lm.x)  →  portrait height axis
     *   landscape height (lm.y)  →  portrait width  axis
     *
     * FILL_CENTER scale mode (default, matches CameraX PreviewView default):
     *   The image is scaled until it covers the full view; any overflow is cropped.
     *   offsetX / offsetY will be ≤ 0 (pixels hidden behind the view edges).
     *
     * If your PreviewView uses ScaleType.FIT_CENTER (letterbox / pillarbox), swap
     * `maxOf` for `minOf` in the scale calculation below. offsetX / offsetY will
     * then be ≥ 0 (black bars).
     */

    private fun updateTransformparams() {
        val rotatedW = imageHeight.toFloat()
        val rotatedH = imageWidth.toFloat()

        val scale = maxOf(width / rotatedW, height / rotatedH)

        scaledW = rotatedW * scale
        scaledH = rotatedH * scale

        offsetX = (width - scaledW) / 2f
        offsetY = (height - scaledH) / 2f
    }

    private fun toScreenCoords(lm: NormalizedLandmark): Pair<Float, Float> {
        val screenX = if (isFrontCamera) {
            lm.y() * scaledW + offsetX
        } else {
            (1f - lm.y()) * scaledW + offsetX
        }
        val screenY = lm.x() * scaledH + offsetY

        return Pair(screenX, screenY)
    }

    // TODOR RENDERING
    override fun draw(canvas: Canvas) {
        super.draw(canvas)

        val handLandmarks = results?.landmarks()
        if (handLandmarks.isNullOrEmpty()) return

        updateTransformparams()

        handLandmarks.forEachIndexed { handIndex, landmarks ->

            val handLabel = results
                ?.handedness()
                ?.getOrNull(handIndex)
                ?.firstOrNull()
                ?.categoryName()
                ?: "Right" //safe default

            val rawVisibility = computeRawVisibility(landmarks, handLabel)

            val visFilter = visibilityFilters.getOrElse(handIndex) { visibilityFilters[0] }
            val smoothVisibility = visFilter.filter(rawVisibility, lastTimestampNs)

            if (smoothVisibility <= 0.01f) return@forEachIndexed

            val alpha = (smoothVisibility * 255f).toInt().coerceIn(0, 255)
            nailPaint.alpha = alpha

            val fingerMap = mapOf(
                4 to 3,  // Thumb
                8 to 7,  // Index finger
                12 to 11, // Middle finger
                16 to 15, // Ring finger
                20 to 19  // Pinky finger
            )

            for ((tipIndex, baseIndex) in fingerMap) {
                val tip = landmarks[tipIndex]
                val base = landmarks[baseIndex]

                // --- 1. TRANSFORMING THE COORDINATES ---
 /*               fun getCanvasCoords(lm: com.google.mediapipe.tasks.components.containers.NormalizedLandmark): Pair<Float, Float> {
                    val rawX = (1 - lm.y()) * width
                    val rawY = lm.x() * height

                    // 1. Regulating the stretch on X axis
                    val stretchFactor = 1.08f
                    val centeredX = (rawX - (width * 0.5f)) * stretchFactor + (width * 0.5f)

                    // 2. CALCULATING finalX
                    val finalX = centeredX - (width * 0.01f) // It won't be grey anymore, if you put it under

                    // 3. CALCULATING finalY
                    val finalY = rawY - (height * 0.02f)

                    // IMPORTANT: Here you have to return the new variables!
                    return Pair(finalX, finalY)
                }
*/
                val (tipX, tipY) = toScreenCoords(tip)
                val (baseX, baseY) = toScreenCoords(base)

                // --- 2. FILTER FOR JITTER/TREMBLING ---
                // TODOR:
                //
                // Smooth both endpoints before we derive the rotation vector.
                // This eliminates jitter in both position AND nail angle.
                //

                val tipFilters = landmarkFilters.getOrPut(tipIndex) { PointFilters() }
                val baseFilters = landmarkFilters.getOrPut(baseIndex) { PointFilters() }

                val smoothTipX = tipFilters.x.filter(tipX, lastTimestampNs)
                val smoothTipY = tipFilters.y.filter(tipY, lastTimestampNs)
                val smoothBaseX = baseFilters.x.filter(baseX, lastTimestampNs)
                val smoothBaseY = baseFilters.y.filter(baseY, lastTimestampNs)

                // --- 3. DYNAMIC SIZE (Z-DEPTH) ---
                // tip.z() is negative, when it's close. 1.0 - (-0.1 * 4) = 1.4 (larger)
                // TODOR: CHANGED THIS AS FOLLOWS
                // Derive nail size from the screen-space distance between knuckle and the tip.
                // Distance is already in pixels that match the device's res, so it works on any screen without density maths (bleh).
/*                val dx = smoothTipX - smoothBaseX
                val dy = smoothTipY - smoothBaseY
                val segmentLengthPx = sqrt(dx*dy + dy*dy)
                    .coerceAtLeast(density * 8f) //sanity floor: >= 8dp

                val distanceScale = (1.0f - (tip.z() * 4.0f)).coerceIn(0.7f, 2.0f)

                // Change the ratios below (started with 0.9 and 1.35) for narrower/longer nails.
                */

                val dx3d = tip.x() - base.x()
                val dy3d = tip.y() - base.y()
                val dz3d = tip.z() - base.z()

                val trueSegmentNorm = sqrt(dx3d * dx3d + dy3d * dy3d + dz3d * dz3d)
                val segmentLengthPx = (trueSegmentNorm * scaledH).coerceAtLeast(density * 8f)

                val finalWidth = (segmentLengthPx * 0.90f)
                    .toInt().coerceAtLeast(1)
                val finalHeight = (segmentLengthPx * 1.35f)
                    .toInt().coerceAtLeast(1)


                // --- 4. ROTATION ---
                val angle = atan2((smoothTipY - smoothBaseY).toDouble(), (smoothTipX - smoothBaseX).toDouble())
                val rotationDegrees = Math.toDegrees(angle).toFloat() + 90f

                // --- 5. DRAWING ---
                nailBitmap?.let { bitmap ->
                    val scaledNail = Bitmap.createScaledBitmap(bitmap, finalWidth, finalHeight, true)

                    val matrix = Matrix()
                    // Center based on the NEW size
                    matrix.postTranslate(-scaledNail.width / 2f, -scaledNail.height / 2f)
                    matrix.postRotate(rotationDegrees)
                    matrix.postTranslate(smoothTipX, smoothTipY)

                    canvas.drawBitmap(scaledNail, matrix, nailPaint)
                }
            }
        }
    }
}