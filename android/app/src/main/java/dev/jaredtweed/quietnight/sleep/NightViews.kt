package dev.jaredtweed.quietnight.sleep

import android.content.Context
import android.graphics.*
import android.view.*
import kotlin.math.*
import dev.jaredtweed.quietnight.NightColors

/** A quiet illustration drawn locally: no image downloads or animation running overnight. */
class MoonView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = NightColors(context)
    override fun onDraw(c: Canvas) {
        val x = width * .62f; val y = height * .45f; val r = min(width, height) * .26f
        p.shader = RadialGradient(x, y, r * 2.2f, intArrayOf(0x48674B68, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r * 2.2f, p); p.shader = null
        p.color = colors.primary; c.drawCircle(x, y, r, p)
        p.color = colors.background; c.drawCircle(x + r * .5f, y - r * .3f, r * .93f, p)
        p.color = colors.secondaryAccent
        for ((sx, sy) in listOf(.2f to .18f, .86f to .23f, .27f to .7f, .83f to .77f)) {
            val a = width * sx; val b = height * sy
            c.drawCircle(a, b, resources.displayMetrics.density * 1.5f, p)
        }
    }
}

/** Independent start/end handles on a 24-hour circle, including intervals across midnight. */
class SleepWindowDial(context: Context) : View(context) {
    var start = 1320
    var end = 420
    var onChange: ((Int, Int) -> Unit)? = null
    private var movingStart = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = NightColors(context)
    private val d = resources.displayMetrics.density
    init { contentDescription = "24-hour schedule. Set exact times with the Start and End buttons below." }
    private fun point(minute: Int): PointF {
        val a = Math.toRadians(minute / 1440.0 * 360 - 90)
        val r = min(width, height) / 2f - 29 * d
        return PointF(width / 2f + cos(a).toFloat() * r, height / 2f + sin(a).toFloat() * r)
    }
    override fun onDraw(c: Canvas) {
        val x = width / 2f; val y = height / 2f; val r = min(width, height) / 2f - 29 * d
        p.style = Paint.Style.STROKE; p.strokeWidth = 13 * d; p.strokeCap = Paint.Cap.ROUND
        p.color = colors.stroke; c.drawCircle(x, y, r, p)
        p.shader = SweepGradient(x, y, intArrayOf(colors.secondaryAccent, colors.primary, colors.secondaryAccent), null)
        val sweep = ((end - start + 1440) % 1440) / 1440f * 360
        c.drawArc(x-r, y-r, x+r, y+r, start / 1440f * 360 - 90, sweep, false, p)
        p.shader = null; p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        p.textSize = 11 * resources.displayMetrics.scaledDensity; p.color = colors.secondary
        c.drawText("00", x, y-r-17*d, p); c.drawText("12", x, y+r+24*d, p)
        c.drawText("18", x-r-21*d, y+4*d, p); c.drawText("06", x+r+21*d, y+4*d, p)
        val duration = (end - start + 1440) % 1440
        p.color = colors.text; p.textSize = 30 * resources.displayMetrics.scaledDensity
        p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        val hours = duration / 60; val mins = duration % 60
        c.drawText(if (mins == 0) "${hours}h" else "${hours}h ${mins}m", x, y + 10 * d, p)
        for ((minute, color) in listOf(start to colors.primary, end to colors.secondaryAccent)) {
            val at = point(minute)
            p.color = colors.background; c.drawCircle(at.x, at.y, 15*d, p)
            p.color = color; c.drawCircle(at.x, at.y, 10*d, p)
            p.color = colors.background; c.drawCircle(at.x, at.y, 3*d, p)
        }
    }
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            val a = point(start); val b = point(end)
            val toStart = hypot(event.x - a.x, event.y - a.y)
            val toEnd = hypot(event.x - b.x, event.y - b.y)
            // Leave the rest of the ring to the page's ScrollView.
            if (min(toStart, toEnd) > 24 * d) return false
            movingStart = toStart <= toEnd
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        if (event.actionMasked == android.view.MotionEvent.ACTION_MOVE) {
            val angle = (Math.toDegrees(atan2((event.y-height/2f).toDouble(), (event.x-width/2f).toDouble())) + 450) % 360
            val minute = ((angle / 360 * 1440 / 15).roundToInt() * 15) % 1440
            if (movingStart && minute != end) start = minute
            if (!movingStart && minute != start) end = minute
            invalidate(); onChange?.invoke(start, end); return true
        }
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            parent?.requestDisallowInterceptTouchEvent(false)
            if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            return true
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}

/**
 * A compact readout for the quiet steps, mirroring the dial's ladder: 0 dB at the
 * device minimum down to −30 dB. It is an indicator only; the phone's volume keys
 * are the controls.
 */
class QuietLevelIndicator(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = NightColors(context)
    private val d = resources.displayMetrics.density
    private var levelDb = 0f
    private var running = false
    private var readout = "off"
    init { contentDescription = "Media volume, off"; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    fun setLevel(db: Float, active: Boolean, state: dev.jaredtweed.quietnight.audio.FullRangeCoordinator.UiState? = null) {
        val nextDb = db.coerceIn(0f, 30f)
        val nextReadout = when {
            !active -> "off"
            state?.muted == true || state?.percent == 0 -> "muted"
            state != null && !state.zoneQuiet -> "${state.percent}%"
            nextDb < 1f -> "ready"
            else -> "−${nextDb.roundToInt()} dB"
        }
        if (nextDb == levelDb && active == running && nextReadout == readout) return
        levelDb = nextDb; running = active; readout = nextReadout
        contentDescription = "Media volume, $readout"
        invalidate()
    }

    private fun textPaint(sp: Float, style: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", style)
        textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
            sp, resources.displayMetrics)
        color = colors.secondary
    }
    private val label = textPaint(10f, Typeface.BOLD)
    private val value = textPaint(17f, Typeface.BOLD).apply { textAlign = Paint.Align.RIGHT }
    private val scale = textPaint(11f, Typeface.NORMAL)
    private val headerBaseline = 4 * d - min(label.fontMetrics.top, value.fontMetrics.top)
    private val barTop = headerBaseline + max(label.fontMetrics.bottom, value.fontMetrics.bottom) + 6 * d
    private val barHeight = 13 * d
    private val scaleBaseline = barTop + barHeight + 6 * d - scale.fontMetrics.top

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val required = ceil(scaleBaseline + scale.fontMetrics.bottom + 4 * d).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),
            resolveSize(max((84 * d).roundToInt(), required), heightMeasureSpec))
    }

    override fun onDraw(c: Canvas) {
        val left = 2 * d
        val right = width - 2 * d
        value.color = if (running) colors.secondaryAccent else colors.secondary
        c.drawText("MEDIA", left, headerBaseline, label)
        c.drawText(readout, right, headerBaseline, value)

        val steps = 6
        val gap = 5 * d
        val barWidth = (right - left - gap * (steps - 1)) / steps
        val filled = if (running) (levelDb / 5f).roundToInt().coerceIn(0, steps) else 0
        for (i in 0 until steps) {
            val x = left + i * (barWidth + gap)
            p.color = if (i < filled) colors.primary else colors.stroke
            c.drawRoundRect(x, barTop, x + barWidth, barTop + barHeight, 4 * d, 4 * d, p)
        }
        scale.textAlign = Paint.Align.LEFT
        c.drawText("0 dB", left, scaleBaseline, scale)
        scale.textAlign = Paint.Align.RIGHT
        c.drawText("−30 dB", right, scaleBaseline, scale)
    }
}
