package x.vladgba.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Free-form resize/move frame for a widget. Sits on top of a page (fills its
 * content area) and owns every touch while active:
 *  - drag an edge or corner → resize (any size, no grid snapping)
 *  - drag inside the frame  → move
 *  - tap outside the frame  → done
 * Coordinates are relative to the page content area.
 *
 * With [cellW]/[cellH] set (widget fixed to the grid) the frame follows the
 * finger freely but snaps to whole cells, and only snapped rects are reported.
 */
@SuppressLint("ViewConstructor")
class ResizeFrame(
    context: Context,
    initial: Rect,
    private val onChange: (Rect) -> Unit,
    private val onDone: () -> Unit,
    private val cellW: Float = 0f,
    private val cellH: Float = 0f,
) : View(context) {

    private val snapping get() = cellW > 0f && cellH > 0f
    /** What the finger is dragging (unsnapped). */
    private val raw = RectF(initial)
    /** What is shown and reported: [raw], snapped to cells when [snapping]. */
    private val rect = RectF(initial)
    private val gridPaint = Paint().apply { color = 0x33FFFFFF; strokeWidth = context.dp(1f) }
    private val touchR = context.dp(26f)
    private val handleR = context.dp(7f)
    private val minSize = context.dp(32f)
    private var mode = 0
    private var lastX = 0f
    private var lastY = 0f
    private val out = Rect()

    private val dim = Paint().apply { color = 0x55000000 }
    private val dimPath = Path()
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = context.dp(2f); color = 0xFFFFFFFF.toInt()
        pathEffect = DashPathEffect(floatArrayOf(context.dp(8f), context.dp(5f)), 0f)
    }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        setShadowLayer(context.dp(3f), 0f, context.dp(1f), 0x80000000.toInt())
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textSize = context.dp(13f); textAlign = Paint.Align.CENTER
        setShadowLayer(context.dp(3f), 0f, context.dp(1f), 0xC0000000.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        dimPath.reset()
        dimPath.fillType = Path.FillType.EVEN_ODD
        dimPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        dimPath.addRect(rect, Path.Direction.CW)
        canvas.drawPath(dimPath, dim)
        if (snapping) {
            var x = cellW
            while (x < width - 1) { canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint); x += cellW }
            var y = cellH
            while (y < height - 1) { canvas.drawLine(0f, y, width.toFloat(), y, gridPaint); y += cellH }
        }
        canvas.drawRect(rect, border)
        val xs = floatArrayOf(rect.left, rect.centerX(), rect.right)
        val ys = floatArrayOf(rect.top, rect.centerY(), rect.bottom)
        for (x in xs) for (y in ys) if (x != rect.centerX() || y != rect.centerY()) canvas.drawCircle(x, y, handleR, handle)
        val d = resources.displayMetrics.density
        val text = if (snapping)
            "${(rect.width() / cellW).roundToInt()} × ${(rect.height() / cellH).roundToInt()} cells"
        else "${(rect.width() / d).roundToInt()} × ${(rect.height() / d).roundToInt()} dp"
        val ty = if (rect.top > label.textSize * 2) rect.top - label.textSize * 0.8f else rect.bottom + label.textSize * 1.6f
        canvas.drawText(text, rect.centerX(), ty, label)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y
                raw.set(rect)
                mode = hit(e.x, e.y)
                if (mode == 0) post(onDone)
            }

            MotionEvent.ACTION_MOVE -> if (mode != 0) {
                val dx = e.x - lastX
                val dy = e.y - lastY
                lastX = e.x; lastY = e.y
                apply(dx, dy)
                val before = RectF(rect)
                if (snapping) snapRect() else rect.set(raw)
                invalidate()
                if (rect != before || !snapping) {
                    rect.round(out)
                    onChange(out)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> mode = 0
        }
        return true
    }

    private fun apply(dx: Float, dy: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (mode == MOVE) {
            val ox = dx.coerceIn(-raw.left, w - raw.right)
            val oy = dy.coerceIn(-raw.top, h - raw.bottom)
            raw.offset(ox, oy)
            return
        }
        if (mode and L != 0) raw.left = (raw.left + dx).coerceIn(0f, raw.right - minSize)
        if (mode and R != 0) raw.right = (raw.right + dx).coerceIn(raw.left + minSize, w)
        if (mode and T != 0) raw.top = (raw.top + dy).coerceIn(0f, raw.bottom - minSize)
        if (mode and B != 0) raw.bottom = (raw.bottom + dy).coerceIn(raw.top + minSize, h)
    }

    /** [rect] = [raw] rounded to whole cells (at least one), kept inside the page. */
    private fun snapRect() {
        val cols = (width / cellW).roundToInt().coerceAtLeast(1)
        val rows = (height / cellH).roundToInt().coerceAtLeast(1)
        if (mode == MOVE) {
            // Moving keeps the size; only the position snaps.
            val cw = (rect.width() / cellW).roundToInt().coerceIn(1, cols)
            val ch = (rect.height() / cellH).roundToInt().coerceIn(1, rows)
            val cx = (raw.left / cellW).roundToInt().coerceIn(0, cols - cw)
            val cy = (raw.top / cellH).roundToInt().coerceIn(0, rows - ch)
            rect.set(cx * cellW, cy * cellH, (cx + cw) * cellW, (cy + ch) * cellH)
            return
        }
        var l = (raw.left / cellW).roundToInt().coerceIn(0, cols - 1)
        var r = (raw.right / cellW).roundToInt().coerceIn(1, cols)
        var t = (raw.top / cellH).roundToInt().coerceIn(0, rows - 1)
        var b = (raw.bottom / cellH).roundToInt().coerceIn(1, rows)
        // Never collapse below one cell: grow away from the edge being dragged.
        if (r <= l) { if (mode and L != 0) l = r - 1 else r = l + 1 }
        if (b <= t) { if (mode and T != 0) t = b - 1 else b = t + 1 }
        rect.set(l * cellW, t * cellH, r * cellW, b * cellH)
    }

    private fun hit(x: Float, y: Float): Int {
        val inY = y > rect.top - touchR && y < rect.bottom + touchR
        val inX = x > rect.left - touchR && x < rect.right + touchR
        var m = 0
        val dl = abs(x - rect.left); val dr = abs(x - rect.right)
        val dt = abs(y - rect.top); val db = abs(y - rect.bottom)
        if (inY && (dl < touchR || dr < touchR)) m = m or if (dl <= dr) L else R
        if (inX && (dt < touchR || db < touchR)) m = m or if (dt <= db) T else B
        if (m == 0 && rect.contains(x, y)) m = MOVE
        return m
    }

    private companion object {
        const val L = 1; const val T = 2; const val R = 4; const val B = 8; const val MOVE = 16
    }
}

/** Dot matrix showing the current page within the 2D page grid. */
class PageIndicator(context: Context) : View(context) {
    var pagesX = 1; var pagesY = 1
    var curX = 0; var curY = 0
    /** Which matrix cells have a page; null = all. */
    var exists: ((Int, Int) -> Boolean)? = null
    var homeX = 0; var homeY = 0
    var style = "dots"
        set(value) { field = value; requestLayout(); invalidate() }
    var sizeDp = 6
        set(value) { field = value; requestLayout(); invalidate() }
    private val dot get() = context.dp(sizeDp.toFloat())
    private val gap get() = context.dp(5f)
    private val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val off = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
    /** Ring around the default (home) page dot. */
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dp(1.2f)
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = context.dp(13f)
    }

    fun update(px: Int, py: Int, cx: Int, cy: Int, hx: Int = homeX, hy: Int = homeY) {
        homeX = hx; homeY = hy
        val resize = px != pagesX || py != pagesY
        pagesX = px; pagesY = py; curX = cx; curY = cy
        if (resize) requestLayout()
        invalidate()
    }

    private fun pageCount(): Int {
        val e = exists ?: return pagesX * pagesY
        var n = 0
        for (y in 0 until pagesY) for (x in 0 until pagesX) if (e(x, y)) n++
        return n.coerceAtLeast(1)
    }

    private fun pageNumber(): Int {
        val e = exists ?: return curY * pagesX + curX + 1
        var n = 0
        for (y in 0 until pagesY) for (x in 0 until pagesX) {
            if (!e(x, y)) continue
            n++
            if (x == curX && y == curY) return n
        }
        return n.coerceAtLeast(1)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (style == "hidden") { setMeasuredDimension(0, 0); return }
        if (style == "numbers") {
            numberPaint.textSize = context.dp((sizeDp + 7).toFloat())
            val total = pageCount()
            setMeasuredDimension((numberPaint.measureText("$total / $total") + context.dp(12f)).roundToInt(),
                (numberPaint.textSize * 1.6f).roundToInt())
            return
        }
        setMeasuredDimension(
            (pagesX * dot + (pagesX - 1) * gap + gap * 2).roundToInt(),
            (pagesY * dot + (pagesY - 1) * gap + gap * 2).roundToInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (style == "hidden" || pageCount() <= 1) return
        if (style == "numbers") {
            numberPaint.textSize = context.dp((sizeDp + 7).toFloat())
            numberPaint.color = Palette.dotOn
            canvas.drawText("${pageNumber()} / ${pageCount()}",
                width / 2f, height / 2f - (numberPaint.ascent() + numberPaint.descent()) / 2f, numberPaint)
            return
        }
        on.color = Palette.dotOn; ring.color = Palette.dotOn; off.color = Palette.dotOff
        for (y in 0 until pagesY) for (x in 0 until pagesX) {
            if (exists?.invoke(x, y) == false) continue
            val cx = gap + x * (dot + gap) + dot / 2
            val cy = gap + y * (dot + gap) + dot / 2
            canvas.drawCircle(cx, cy, dot / 2, if (x == curX && y == curY) on else off)
            if (x == homeX && y == homeY) canvas.drawCircle(cx, cy, dot / 2 + gap / 2, ring)
        }
    }
}
