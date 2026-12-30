package com.soroush.wirecat.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.soroush.wirecat.R
import com.soroush.wirecat.data.TrafficSample
import com.soroush.wirecat.util.FormatUtils
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class LiveTrafficChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val scaledDensity = density * resources.configuration.fontScale
    private val axis30sLabel = context.getString(R.string.traffic_axis_30s)
    private val axis15sLabel = context.getString(R.string.traffic_axis_15s)
    private val axisNowLabel = context.getString(R.string.traffic_axis_now)
    private val idleHintText = context.getString(R.string.traffic_idle_hint)
    private val waitingHintText = context.getString(R.string.traffic_waiting_hint)
    private var cachedPeakRate = Long.MIN_VALUE
    private var cachedPeakLabel = ""
    private var cachedTooltipSample: TrafficSample? = null
    private var cachedTooltipDownload = ""
    private var cachedTooltipUpload = ""
    private var cachedTooltipTime = ""

    private val downloadStartColor = ContextCompat.getColor(context, R.color.wc_chart_download_start)
    private val downloadEndColor = ContextCompat.getColor(context, R.color.wc_chart_download_end)
    private val uploadStartColor = ContextCompat.getColor(context, R.color.wc_chart_upload_start)
    private val uploadEndColor = ContextCompat.getColor(context, R.color.wc_chart_upload_end)
    private val axisColor = ContextCompat.getColor(context, R.color.wc_text_secondary)
    private val primaryTextColor = ContextCompat.getColor(context, R.color.wc_text_primary)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.7f)
        color = Color.argb(18, 255, 255, 255)
        pathEffect = DashPathEffect(floatArrayOf(dp(3f), dp(4f)), 0f)
    }

    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.9f)
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(40, 255, 255, 255)
    }

    private val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textSize = sp(9f)
        color = withAlpha(axisColor, 0.86f)
        textAlign = Paint.Align.RIGHT
        fontFeatureSettings = "tnum"
    }

    private val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = sp(11f)
        color = withAlpha(axisColor, 0.92f)
        textAlign = Paint.Align.CENTER
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = sp(9.5f)
        color = Color.WHITE
    }

    private val badgeBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(230, 11, 17, 29)
    }

    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.8f)
        color = Color.argb(56, 255, 255, 255)
    }

    private val badgeLeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.9f)
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(76, 255, 255, 255)
    }

    private val tooltipBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(230, 10, 15, 25)
    }

    private val tooltipStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.8f)
        color = Color.argb(52, 255, 255, 255)
    }

    private val tooltipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textSize = sp(9.5f)
        color = primaryTextColor
        fontFeatureSettings = "tnum"
    }

    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.argb(72, 255, 255, 255)
    }

    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }

    private val downloadGlowOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(7f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(downloadStartColor, 0.08f)
    }

    private val downloadGlowInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(4f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(downloadStartColor, 0.13f)
    }

    private val uploadGlowOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(6.5f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(uploadStartColor, 0.07f)
    }

    private val uploadGlowInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = withAlpha(uploadStartColor, 0.11f)
    }

    private val downloadLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val uploadLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val downloadAreaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val uploadAreaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val plotRect = RectF()
    private val drawingRect = RectF()
    private val downloadPath = Path()
    private val uploadPath = Path()
    private val downloadAreaPath = Path()
    private val uploadAreaPath = Path()
    private val sampleTimes = DoubleArray(MAX_SAMPLES)
    private val sampleValues = DoubleArray(MAX_SAMPLES)
    private val slopes = DoubleArray(MAX_SAMPLES)
    private val tangents = DoubleArray(MAX_SAMPLES)

    private var samples: List<TrafficSample> = emptyList()
    private var currentSessionStartMillis = -1L
    private var monitoringActive = false
    private var animatedLatestMillis = 0.0
    private var animatedCeiling = MIN_SCALE_BYTES_PER_SECOND
    private var latestAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null
    private var pulseProgress = 1f
    private var scrubAnimator: ValueAnimator? = null
    private var scrubElapsedMillis: Long? = null
    private var scrubAlpha = 0f

    init {
        isClickable = true
    }

    fun submitSnapshot(
        sessionStartMillis: Long,
        history: List<TrafficSample>,
        active: Boolean
    ) {
        val incoming = sanitizeSamples(history)
        val sessionChanged = sessionStartMillis != currentSessionStartMillis
        currentSessionStartMillis = sessionStartMillis
        monitoringActive = active

        if (incoming.isEmpty()) {
            latestAnimator?.cancel()
            latestAnimator = null
            stopPulse()
            samples = emptyList()
            animatedLatestMillis = 0.0
            animatedCeiling = MIN_SCALE_BYTES_PER_SECOND
            pulseProgress = 1f
            scrubElapsedMillis = null
            scrubAlpha = 0f
            invalidate()
            return
        }

        val previousLatest = animatedLatestMillis
        val wasEmpty = samples.isEmpty()
        val targetLatest = incoming.last().elapsedMillis.toDouble().coerceAtLeast(0.0)
        val targetCeiling = computeCeiling(findPeak(incoming))
        samples = incoming

        if (sessionChanged || wasEmpty || targetLatest < previousLatest - 0.5 || !isShown) {
            latestAnimator?.cancel()
            latestAnimator = null
            animatedLatestMillis = targetLatest
            animatedCeiling = targetCeiling
            invalidate()
        } else {
            val latestChanged = abs(targetLatest - animatedLatestMillis) > 0.01
            val ceilingChanged = abs(targetCeiling - animatedCeiling) > 0.01
            if (latestChanged || ceilingChanged) {
                animateTo(targetLatest, targetCeiling)
            } else {
                invalidate()
            }
        }

        if (scrubElapsedMillis != null && samples.none { it.elapsedMillis == scrubElapsedMillis }) {
            scrubElapsedMillis = null
            scrubAlpha = 0f
        }
        if (active && isShown) {
            startPulse()
        } else {
            stopPulse()
        }
    }

    fun setMonitoringActive(active: Boolean) {
        if (monitoringActive == active) return
        monitoringActive = active
        if (!active) {
            latestAnimator?.cancel()
            latestAnimator = null
            samples.lastOrNull()?.let { latest ->
                animatedLatestMillis = latest.elapsedMillis.toDouble()
                animatedCeiling = computeCeiling(findPeak(samples))
            }
            stopPulse()
        }
        invalidate()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        updatePlotRect()
        updateShaders()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            settleAnimations()
        }
    }

    override fun onDetachedFromWindow() {
        latestAnimator?.cancel()
        pulseAnimator?.cancel()
        scrubAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (plotRect.width() <= 0f || plotRect.height() <= 0f) return

        drawGridAndAxes(canvas)
        if (samples.isEmpty()) {
            drawEmptyState(canvas)
            return
        }

        val ceiling = animatedCeiling.coerceAtLeast(MIN_SCALE_BYTES_PER_SECOND)
        val windowEnd = animatedLatestMillis
        buildSmoothPaths(samples, true, downloadPath, downloadAreaPath)
        buildSmoothPaths(samples, false, uploadPath, uploadAreaPath)

        val layer = canvas.save()
        canvas.clipRect(plotRect)
        drawSeries(
            canvas,
            downloadAreaPaint,
            downloadAreaPath,
            downloadGlowOuterPaint,
            downloadGlowInnerPaint,
            downloadLinePaint,
            downloadPath
        )
        drawSeries(
            canvas,
            uploadAreaPaint,
            uploadAreaPath,
            uploadGlowOuterPaint,
            uploadGlowInnerPaint,
            uploadLinePaint,
            uploadPath
        )
        drawLatestMarkers(canvas, windowEnd, ceiling)
        val peak = findVisiblePeak(windowEnd)
        if (peak != null) {
            drawPeakMarker(canvas, peak, windowEnd, ceiling)
        }
        canvas.restoreToCount(layer)

        if (peak != null) {
            drawPeakCallout(canvas, peak, windowEnd, ceiling)
        }
        drawScrubOverlay(canvas, windowEnd, ceiling)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (samples.isEmpty()) return super.onTouchEvent(event)
        val touchX = event.x
        val touchY = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!plotRect.contains(touchX, touchY)) return super.onTouchEvent(event)
                val nearestElapsed = nearestSampleElapsed(touchX)
                if (nearestElapsed == null) return super.onTouchEvent(event)
                parent?.requestDisallowInterceptTouchEvent(true)
                scrubAnimator?.cancel()
                scrubAnimator = null
                scrubAlpha = 1f
                scrubElapsedMillis = nearestElapsed
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (scrubElapsedMillis != null) {
                    scrubAlpha = 1f
                    scrubElapsedMillis = nearestSampleElapsed(
                        touchX.coerceIn(plotRect.left, plotRect.right)
                    )
                    invalidate()
                    return true
                }
            }

            MotionEvent.ACTION_UP -> {
                if (scrubElapsedMillis != null) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    performClick()
                    animateScrubClear()
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (scrubElapsedMillis != null) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    animateScrubClear()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun sanitizeSamples(history: List<TrafficSample>): List<TrafficSample> {
        if (history.isEmpty()) return emptyList()
        val sanitized = ArrayList<TrafficSample>(minOf(history.size, MAX_SAMPLES))
        for (sample in history.sortedBy { it.elapsedMillis }) {
            val cleanSample = TrafficSample(
                elapsedMillis = sample.elapsedMillis.coerceAtLeast(0L),
                downloadRate = sample.downloadRate.coerceAtLeast(0L),
                uploadRate = sample.uploadRate.coerceAtLeast(0L)
            )
            if (sanitized.isNotEmpty() && sanitized.last().elapsedMillis == cleanSample.elapsedMillis) {
                sanitized[sanitized.lastIndex] = cleanSample
            } else {
                sanitized.add(cleanSample)
            }
        }
        if (sanitized.size <= MAX_SAMPLES) return sanitized
        return sanitized.subList(sanitized.size - MAX_SAMPLES, sanitized.size).toList()
    }

    private fun findPeak(history: List<TrafficSample>): TrafficSample? {
        var peak: TrafficSample? = null
        for (sample in history) {
            if (peak == null || sample.downloadRate > peak.downloadRate) {
                peak = sample
            }
        }
        return peak
    }

    private fun findVisiblePeak(windowEnd: Double): TrafficSample? {
        var peak: TrafficSample? = null
        for (sample in samples) {
            val xPosition = xForElapsedMillis(sample.elapsedMillis.toDouble(), windowEnd)
            if (xPosition < plotRect.left || xPosition > plotRect.right) continue
            if (peak == null || sample.downloadRate > peak.downloadRate) {
                peak = sample
            }
        }
        return peak
    }

    private fun computeCeiling(peak: TrafficSample?): Double {
        val peakRate = peak?.downloadRate?.toDouble()?.coerceAtLeast(0.0) ?: 0.0
        val target = max(peakRate * HEADROOM, MIN_SCALE_BYTES_PER_SECOND)
        if (!target.isFinite() || target <= 0.0) return MIN_SCALE_BYTES_PER_SECOND

        val unitExponent = floor(log10(target) / log10(1024.0)).toInt().coerceIn(0, 4)
        val unit = 1024.0.pow(unitExponent.toDouble())
        val normalized = target / unit
        val magnitude = 10.0.pow(floor(log10(normalized)))
        val scaled = normalized / magnitude
        val nice = when {
            scaled <= 1.0 -> 1.0
            scaled <= 1.2 -> 1.2
            scaled <= 1.5 -> 1.5
            scaled <= 2.0 -> 2.0
            scaled <= 2.5 -> 2.5
            scaled <= 3.0 -> 3.0
            scaled <= 4.0 -> 4.0
            scaled <= 5.0 -> 5.0
            scaled <= 6.0 -> 6.0
            scaled <= 8.0 -> 8.0
            else -> 10.0
        }
        return (nice * magnitude * unit).coerceAtLeast(MIN_SCALE_BYTES_PER_SECOND)
    }

    private fun animateTo(targetLatest: Double, targetCeiling: Double) {
        latestAnimator?.cancel()
        val startLatest = animatedLatestMillis
        val startCeiling = animatedCeiling
        latestAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SLIDE_DURATION_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { animation ->
                val fraction = animation.animatedValue as Float
                animatedLatestMillis = startLatest + (targetLatest - startLatest) * fraction
                animatedCeiling = startCeiling + (targetCeiling - startCeiling) * fraction
                invalidate()
            }
            start()
        }
    }

    private fun startPulse() {
        if (!monitoringActive || samples.isEmpty() || !isShown) return
        pulseAnimator?.cancel()
        pulseProgress = 0f
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = PULSE_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { animation ->
                pulseProgress = animation.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    pulseProgress = 1f
                    invalidate()
                }
            })
            start()
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        pulseProgress = 1f
    }

    private fun settleAnimations() {
        latestAnimator?.cancel()
        latestAnimator = null
        samples.lastOrNull()?.let { latest ->
            animatedLatestMillis = latest.elapsedMillis.toDouble()
            animatedCeiling = computeCeiling(findPeak(samples))
        }
        stopPulse()
        scrubAnimator?.cancel()
        scrubAnimator = null
        scrubElapsedMillis = null
        scrubAlpha = 0f
    }

    private fun updatePlotRect() {
        val left = paddingLeft + dp(66f)
        val top = paddingTop + dp(10f)
        val right = maxOf(left, width - paddingRight - dp(4f))
        val bottom = maxOf(top, height - paddingBottom - dp(24f))
        plotRect.set(left, top, right, bottom)
    }

    private fun updateShaders() {
        if (plotRect.width() <= 0f || plotRect.height() <= 0f) return
        val horizontalStart = plotRect.left
        val horizontalEnd = plotRect.right
        downloadLinePaint.shader = LinearGradient(
            horizontalStart,
            0f,
            horizontalEnd,
            0f,
            intArrayOf(downloadStartColor, downloadEndColor),
            null,
            Shader.TileMode.CLAMP
        )
        uploadLinePaint.shader = LinearGradient(
            horizontalStart,
            0f,
            horizontalEnd,
            0f,
            intArrayOf(uploadStartColor, uploadEndColor),
            null,
            Shader.TileMode.CLAMP
        )
        downloadAreaPaint.shader = LinearGradient(
            0f,
            plotRect.top,
            0f,
            plotRect.bottom,
            intArrayOf(
                withAlpha(downloadStartColor, 0.28f),
                withAlpha(downloadStartColor, 0.09f),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        uploadAreaPaint.shader = LinearGradient(
            0f,
            plotRect.top,
            0f,
            plotRect.bottom,
            intArrayOf(
                withAlpha(uploadStartColor, 0.19f),
                withAlpha(uploadStartColor, 0.06f),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private fun buildSmoothPaths(
        history: List<TrafficSample>,
        download: Boolean,
        linePath: Path,
        areaPath: Path
    ) {
        linePath.reset()
        areaPath.reset()
        val count = history.size
        if (count < 2) return

        val windowEnd = animatedLatestMillis
        val ceiling = animatedCeiling.coerceAtLeast(MIN_SCALE_BYTES_PER_SECOND)
        for (index in 0 until count) {
            val sample = history[index]
            sampleTimes[index] = sample.elapsedMillis.toDouble() / 1000.0
            sampleValues[index] = (if (download) sample.downloadRate else sample.uploadRate)
                .toDouble()
                .coerceAtLeast(0.0)
        }

        for (index in 0 until count - 1) {
            val deltaTime = sampleTimes[index + 1] - sampleTimes[index]
            slopes[index] = if (deltaTime > 1e-6) {
                (sampleValues[index + 1] - sampleValues[index]) / deltaTime
            } else {
                0.0
            }
        }

        tangents[0] = slopes[0]
        tangents[count - 1] = slopes[count - 2]
        for (index in 1 until count - 1) {
            val previousSlope = slopes[index - 1]
            val nextSlope = slopes[index]
            tangents[index] = if (
                previousSlope == 0.0 ||
                nextSlope == 0.0 ||
                (previousSlope < 0.0) != (nextSlope < 0.0)
            ) {
                0.0
            } else {
                val previousTime = sampleTimes[index] - sampleTimes[index - 1]
                val nextTime = sampleTimes[index + 1] - sampleTimes[index]
                val previousWeight = 2.0 * nextTime + previousTime
                val nextWeight = nextTime + 2.0 * previousTime
                (previousWeight + nextWeight) /
                    (previousWeight / previousSlope + nextWeight / nextSlope)
            }
        }

        fun screenX(timeSeconds: Double): Float =
            xForElapsedMillis(timeSeconds * 1000.0, windowEnd)

        fun screenY(rate: Double): Float = yForRate(rate, ceiling)

        linePath.moveTo(screenX(sampleTimes[0]), screenY(sampleValues[0]))
        for (index in 0 until count - 1) {
            val startTime = sampleTimes[index]
            val endTime = sampleTimes[index + 1]
            val startValue = sampleValues[index]
            val endValue = sampleValues[index + 1]
            if (endTime <= startTime + 1e-6) {
                linePath.lineTo(screenX(endTime), screenY(endValue))
                continue
            }

            val interval = endTime - startTime
            val minimumValue = minOf(startValue, endValue)
            val maximumValue = maxOf(startValue, endValue)
            val firstControlValue = (startValue + tangents[index] * interval / 3.0)
                .coerceIn(minimumValue, maximumValue)
            val secondControlValue = (endValue - tangents[index + 1] * interval / 3.0)
                .coerceIn(minimumValue, maximumValue)
            val firstControlTime = startTime + interval / 3.0
            val secondControlTime = endTime - interval / 3.0

            linePath.cubicTo(
                screenX(firstControlTime),
                screenY(firstControlValue),
                screenX(secondControlTime),
                screenY(secondControlValue),
                screenX(endTime),
                screenY(endValue)
            )
        }

        areaPath.set(linePath)
        areaPath.lineTo(screenX(sampleTimes[count - 1]), plotRect.bottom)
        areaPath.lineTo(screenX(sampleTimes[0]), plotRect.bottom)
        areaPath.close()
    }

    private fun xForElapsedMillis(elapsedMillis: Double, windowEndMillis: Double): Float {
        val windowStartMillis = windowEndMillis - WINDOW_MS
        val fraction = ((elapsedMillis - windowStartMillis) / WINDOW_MS).toFloat()
        return plotRect.left + fraction * plotRect.width()
    }

    private fun yForRate(rate: Double, ceiling: Double): Float {
        val safeCeiling = if (ceiling.isFinite() && ceiling > 0.0) {
            ceiling
        } else {
            MIN_SCALE_BYTES_PER_SECOND
        }
        val fraction = (rate / safeCeiling).coerceIn(0.0, 1.0).toFloat()
        return plotRect.bottom - fraction * plotRect.height()
    }

    private fun drawGridAndAxes(canvas: Canvas) {
        val hasData = samples.isNotEmpty()
        val ceiling = animatedCeiling.coerceAtLeast(MIN_SCALE_BYTES_PER_SECOND)
        val middleY = (plotRect.top + plotRect.bottom) / 2f

        if (hasData) {
            canvas.drawLine(plotRect.left, plotRect.top, plotRect.right, plotRect.top, gridPaint)
            canvas.drawLine(plotRect.left, middleY, plotRect.right, middleY, gridPaint)
        }
        canvas.drawLine(plotRect.left, plotRect.bottom, plotRect.right, plotRect.bottom, baselinePaint)
        drawYAxisLabel(canvas, "0", plotRect.bottom)

        if (!hasData) return
        drawYAxisLabel(
            canvas,
            FormatUtils.formatSpeed((ceiling / 2.0).roundToLong()),
            middleY
        )
        drawYAxisLabel(
            canvas,
            FormatUtils.formatSpeed(ceiling.roundToLong()),
            plotRect.top
        )
        drawXAxisLabels(canvas)
    }

    private fun drawYAxisLabel(canvas: Canvas, text: String, centerY: Float) {
        axisTextPaint.textAlign = Paint.Align.RIGHT
        val metrics = axisTextPaint.fontMetrics
        val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, plotRect.left - dp(6f), baseline, axisTextPaint)
    }

    private fun drawXAxisLabels(canvas: Canvas) {
        val baseline = plotRect.bottom + dp(16f)
        axisTextPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            axis30sLabel,
            plotRect.left + dp(2f),
            baseline,
            axisTextPaint
        )
        axisTextPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(
            axis15sLabel,
            plotRect.centerX(),
            baseline,
            axisTextPaint
        )
        axisTextPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(
            axisNowLabel,
            plotRect.right,
            baseline,
            axisTextPaint
        )
    }

    private fun drawEmptyState(canvas: Canvas) {
        val message = if (monitoringActive) waitingHintText else idleHintText
        val metrics = emptyTextPaint.fontMetrics
        val baseline = plotRect.centerY() - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(message, plotRect.centerX(), baseline, emptyTextPaint)
    }

    private fun drawSeries(
        canvas: Canvas,
        areaPaint: Paint,
        areaPath: Path,
        glowOuterPaint: Paint,
        glowInnerPaint: Paint,
        linePaint: Paint,
        linePath: Path
    ) {
        if (!areaPath.isEmpty) {
            canvas.drawPath(areaPath, areaPaint)
        }
        if (!linePath.isEmpty) {
            canvas.drawPath(linePath, glowOuterPaint)
            canvas.drawPath(linePath, glowInnerPaint)
            canvas.drawPath(linePath, linePaint)
        }
    }

    private fun drawLatestMarkers(canvas: Canvas, windowEnd: Double, ceiling: Double) {
        val latest = samples.lastOrNull() ?: return
        val xPosition = xForElapsedMillis(latest.elapsedMillis.toDouble(), windowEnd)
        drawLatestDot(
            canvas,
            xPosition,
            yForRate(latest.downloadRate.toDouble(), ceiling),
            downloadStartColor
        )
        drawLatestDot(
            canvas,
            xPosition,
            yForRate(latest.uploadRate.toDouble(), ceiling),
            uploadStartColor
        )
    }

    private fun drawLatestDot(
        canvas: Canvas,
        xPosition: Float,
        yPosition: Float,
        seriesColor: Int
    ) {
        markerPaint.color = withAlpha(seriesColor, 0.18f)
        canvas.drawCircle(xPosition, yPosition, dp(5.5f), markerPaint)
        if (monitoringActive && pulseProgress < 1f) {
            pulsePaint.color = withAlpha(seriesColor, ((1f - pulseProgress) * 0.55f).coerceIn(0f, 1f))
            canvas.drawCircle(xPosition, yPosition, dp(3f) + dp(5f) * pulseProgress, pulsePaint)
        }
        markerPaint.color = seriesColor
        canvas.drawCircle(xPosition, yPosition, dp(2.7f), markerPaint)
        markerPaint.color = withAlpha(Color.WHITE, 0.88f)
        canvas.drawCircle(xPosition, yPosition, dp(1f), markerPaint)
    }

    private fun drawPeakMarker(
        canvas: Canvas,
        peak: TrafficSample,
        windowEnd: Double,
        ceiling: Double
    ) {
        val xPosition = xForElapsedMillis(peak.elapsedMillis.toDouble(), windowEnd)
        val yPosition = yForRate(peak.downloadRate.toDouble(), ceiling)
        markerPaint.color = withAlpha(downloadStartColor, 0.12f)
        canvas.drawCircle(xPosition, yPosition, dp(7f), markerPaint)
        markerPaint.color = withAlpha(downloadStartColor, 0.24f)
        canvas.drawCircle(xPosition, yPosition, dp(4.4f), markerPaint)
        markerPaint.color = Color.WHITE
        canvas.drawCircle(xPosition, yPosition, dp(1.8f), markerPaint)
    }

    private fun drawPeakCallout(
        canvas: Canvas,
        peak: TrafficSample,
        windowEnd: Double,
        ceiling: Double
    ) {
        val text = peakLabel(peak.downloadRate)
        val metrics = badgeTextPaint.fontMetrics
        val horizontalPadding = dp(9f)
        val verticalPadding = dp(4f)
        val badgeWidth = badgeTextPaint.measureText(text) + horizontalPadding * 2f
        val badgeHeight = metrics.descent - metrics.ascent + verticalPadding * 2f
        val peakX = xForElapsedMillis(peak.elapsedMillis.toDouble(), windowEnd)
        val peakY = yForRate(peak.downloadRate.toDouble(), ceiling)

        val maximumLeft = maxOf(plotRect.left, plotRect.right - badgeWidth)
        val badgeLeft = (peakX - badgeWidth / 2f).coerceIn(plotRect.left, maximumLeft)
        val aboveTop = peakY - badgeHeight - dp(7f)
        val maximumTop = maxOf(plotRect.top, plotRect.bottom - badgeHeight)
        val preferredTop = if (aboveTop >= plotRect.top) aboveTop else peakY + dp(7f)
        val badgeTop = preferredTop.coerceIn(plotRect.top, maximumTop)
        val badgeBottom = badgeTop + badgeHeight

        val leaderStartY: Float
        val leaderEndY: Float
        if (badgeTop >= peakY) {
            leaderStartY = peakY + dp(4f)
            leaderEndY = badgeTop
        } else {
            leaderStartY = peakY - dp(4f)
            leaderEndY = badgeBottom
        }
        if (abs(leaderEndY - leaderStartY) > dp(2f)) {
            canvas.drawLine(peakX, leaderStartY, peakX, leaderEndY, badgeLeaderPaint)
        }

        drawingRect.set(badgeLeft, badgeTop, badgeLeft + badgeWidth, badgeBottom)
        val radius = badgeHeight / 2f
        canvas.drawRoundRect(drawingRect, radius, radius, badgeBackgroundPaint)
        canvas.drawRoundRect(drawingRect, radius, radius, badgeStrokePaint)
        val baseline = badgeTop + verticalPadding - metrics.ascent
        canvas.drawText(text, badgeLeft + horizontalPadding, baseline, badgeTextPaint)
    }

    private fun drawScrubOverlay(canvas: Canvas, windowEnd: Double, ceiling: Double) {
        val selectedElapsed = scrubElapsedMillis ?: return
        val sample = samples.firstOrNull { it.elapsedMillis == selectedElapsed } ?: return
        val alpha = scrubAlpha.coerceIn(0f, 1f)
        if (alpha <= 0.001f) return

        val sampleX = xForElapsedMillis(selectedElapsed.toDouble(), windowEnd)
        if (sampleX < plotRect.left || sampleX > plotRect.right) return
        val downloadY = yForRate(sample.downloadRate.toDouble(), ceiling)
        val uploadY = yForRate(sample.uploadRate.toDouble(), ceiling)
        val layer = canvas.saveLayerAlpha(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            (alpha * 255f).roundToInt()
        )
        canvas.drawLine(sampleX, plotRect.top, sampleX, plotRect.bottom, cursorPaint)
        drawScrubDot(canvas, sampleX, downloadY, downloadStartColor)
        drawScrubDot(canvas, sampleX, uploadY, uploadStartColor)
        drawTooltip(canvas, sampleX, minOf(downloadY, uploadY), sample)
        canvas.restoreToCount(layer)
    }

    private fun drawScrubDot(
        canvas: Canvas,
        xPosition: Float,
        yPosition: Float,
        seriesColor: Int
    ) {
        markerPaint.color = withAlpha(seriesColor, 0.22f)
        canvas.drawCircle(xPosition, yPosition, dp(5f), markerPaint)
        markerPaint.color = seriesColor
        canvas.drawCircle(xPosition, yPosition, dp(2.8f), markerPaint)
        markerPaint.color = withAlpha(Color.WHITE, 0.9f)
        canvas.drawCircle(xPosition, yPosition, dp(1.1f), markerPaint)
    }

    private fun drawTooltip(
        canvas: Canvas,
        sampleX: Float,
        topSeriesY: Float,
        sample: TrafficSample
    ) {
        if (cachedTooltipSample !== sample) {
            cachedTooltipSample = sample
            cachedTooltipDownload = context.getString(
                R.string.traffic_tooltip_download,
                FormatUtils.formatSpeed(sample.downloadRate)
            )
            cachedTooltipUpload = context.getString(
                R.string.traffic_tooltip_upload,
                FormatUtils.formatSpeed(sample.uploadRate)
            )
            cachedTooltipTime = context.getString(
                R.string.traffic_tooltip_time,
                FormatUtils.formatDuration(sample.elapsedMillis)
            )
        }
        val downloadLine = cachedTooltipDownload
        val uploadLine = cachedTooltipUpload
        val timeLine = cachedTooltipTime
        val metrics = tooltipTextPaint.fontMetrics
        val lineHeight = metrics.descent - metrics.ascent + dp(2f)
        val horizontalPadding = dp(8f)
        val verticalPadding = dp(5f)
        val textWidth = maxOf(
            tooltipTextPaint.measureText(downloadLine),
            tooltipTextPaint.measureText(uploadLine),
            tooltipTextPaint.measureText(timeLine)
        )
        val boxWidth = textWidth + horizontalPadding * 2f
        val boxHeight = lineHeight * 3f + verticalPadding * 2f

        val minimumTop = paddingTop + dp(2f)
        val maximumTop = maxOf(minimumTop, height - paddingBottom - dp(2f) - boxHeight)
        val aboveTop = topSeriesY - boxHeight - dp(10f)
        val belowTop = topSeriesY + dp(28f)
        val boxTop = (if (aboveTop >= minimumTop) aboveTop else belowTop)
            .coerceIn(minimumTop, maximumTop)
        val minimumLeft = paddingLeft + dp(2f)
        val maximumLeft = maxOf(minimumLeft, width - paddingRight - dp(2f) - boxWidth)
        val boxLeft = (sampleX - boxWidth / 2f).coerceIn(minimumLeft, maximumLeft)

        drawingRect.set(boxLeft, boxTop, boxLeft + boxWidth, boxTop + boxHeight)
        canvas.drawRoundRect(drawingRect, dp(8f), dp(8f), tooltipBackgroundPaint)
        canvas.drawRoundRect(drawingRect, dp(8f), dp(8f), tooltipStrokePaint)

        var baseline = boxTop + verticalPadding - metrics.ascent
        canvas.drawText(downloadLine, boxLeft + horizontalPadding, baseline, tooltipTextPaint)
        baseline += lineHeight
        canvas.drawText(uploadLine, boxLeft + horizontalPadding, baseline, tooltipTextPaint)
        baseline += lineHeight
        canvas.drawText(timeLine, boxLeft + horizontalPadding, baseline, tooltipTextPaint)
    }

    private fun peakLabel(rate: Long): String {
        if (rate != cachedPeakRate) {
            cachedPeakRate = rate
            cachedPeakLabel = context.getString(
                R.string.traffic_peak_download,
                FormatUtils.formatSpeed(rate)
            )
        }
        return cachedPeakLabel
    }

    private fun nearestSampleElapsed(touchX: Float): Long? {
        if (samples.isEmpty()) return null
        val windowEnd = animatedLatestMillis
        var closestSample: TrafficSample? = null
        var closestDistance = Float.MAX_VALUE
        for (sample in samples) {
            val sampleX = xForElapsedMillis(sample.elapsedMillis.toDouble(), windowEnd)
            if (sampleX < plotRect.left - dp(4f) || sampleX > plotRect.right + dp(4f)) continue
            val distance = abs(sampleX - touchX)
            if (distance < closestDistance) {
                closestDistance = distance
                closestSample = sample
            }
        }
        return closestSample?.elapsedMillis
    }

    private fun animateScrubClear() {
        scrubAnimator?.cancel()
        val startAlpha = scrubAlpha
        scrubAnimator = ValueAnimator.ofFloat(startAlpha, 0f).apply {
            duration = SCRUB_FADE_DURATION_MS
            addUpdateListener { animation ->
                scrubAlpha = animation.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    scrubElapsedMillis = null
                    scrubAlpha = 0f
                    invalidate()
                }
            })
            start()
        }
    }

    private fun dp(value: Float): Float = value * density

    private fun sp(value: Float): Float = value * scaledDensity

    private fun withAlpha(color: Int, alpha: Float): Int = Color.argb(
        (alpha.coerceIn(0f, 1f) * 255f).roundToInt(),
        Color.red(color),
        Color.green(color),
        Color.blue(color)
    )

    private companion object {
        const val MAX_SAMPLES = 30
        const val WINDOW_MS = 30_000.0
        const val MIN_SCALE_BYTES_PER_SECOND = 1024.0
        const val HEADROOM = 1.2
        const val SLIDE_DURATION_MS = 420L
        const val PULSE_DURATION_MS = 650L
        const val SCRUB_FADE_DURATION_MS = 160L
    }
}
