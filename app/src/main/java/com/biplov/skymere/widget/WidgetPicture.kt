package com.biplov.skymere.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.text.TextPaint
import android.text.TextUtils
import android.util.SizeF
import android.util.TypedValue.COMPLEX_UNIT_PX
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.biplov.skymere.MainActivity
import com.biplov.skymere.R
import com.biplov.skymere.data.Place
import com.biplov.skymere.data.Units
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.scene.*
import com.biplov.skymere.ui.LabelInks
import com.biplov.skymere.ui.hourName
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * What one widget has to show. [says] stands under the name, and [note] is a smaller remark, such as the age of the weather.
 * [lines] tell of the hour, from the longest to the shortest. [busy] while new weather is on its way.
 */
internal class Face(val id: Int, val small: Boolean, val place: Place, val scene: ScenePlace, val hour: Int, val units: Units, val grey: Boolean, val says: String, val note: String?, val lines: List<String>, val busy: Boolean)

/** Draws a widget: the scene and its words as pictures, with real buttons on top. */
internal class WidgetPicture(private val c: Context, private val painter: Painter) {
    private val dp = c.resources.displayMetrics.density
    private val sp = dp * min(c.resources.configuration.fontScale, 1.3f)
    private val fonts = c.resources.getFont(R.font.instrument_sans).let { font -> listOf(400, 500).associateWith { w -> Paint().apply { typeface = font; setFontVariationSettings("'wght' $w") }.typeface } }
    private val sharp = Paint().apply { isFilterBitmap = false }
    private val pen = TextPaint(Paint.ANTI_ALIAS_FLAG)

    /** The scene's shape in a widget of [size], and how much memory one moving picture and the part that stands still take. */
    inner class Plan(val face: Face, val size: SizeF) {
        // A little larger than asked for, since launchers round.
        val width = ceil(size.width * dp).toInt() + 2; val height = ceil(size.height * dp).toInt() + 2
        val beside = SceneLayout.beside(width, height, dp)
        /** Wide enough for the buttons and the words between them in one row. */
        val row = !beside && width >= 330 * dp
        val nameSize = if (face.small) (if (SceneLayout.low(height, dp)) 16f else 18f) else if (width >= 330 * dp) 22f else 19f
        val layout = style(nameSize, 500).let { val name = ceil(pen.measureText(face.place.name)).toInt(); val room = Digits.room(face.scene.day)
            if (face.small) SceneLayout.small(width, height, dp, name, room) else SceneLayout.of(width, height, dp, nameWidth = name, tempRoom = room, widget = true) }
        val split = layout.floor * layout.cell
        val moving = width * min(split, height) * 2; val still = width * (height - split).coerceAtLeast(0) * 2
        /** Rows that can be seen, pixels for each cell in a passing picture, and the memory such a picture takes. */
        val rows = min(layout.h, (height + layout.cell - 1) / layout.cell); val fine = min(2, layout.cell); val step = layout.w * fine * rows * fine * 2
    }

    /**
     * The widget with [frames] pictures that follow each other, [clock] seconds into their round. Null when nothing could be painted.
     * With [steps] it first shows that many pictures of the way from the hour [from].
     */
    suspend fun views(p: Plan, frames: Int, steps: Int = 0, from: Double = 0.0, clock: Double = 0.0): RemoteViews? {
        val face = p.face; val l = p.layout; val to = face.hour.toDouble()
        fun motion(hour: Double) = SceneMotion(face.scene, hour).apply { grey = face.grey; calm = true; still = frames == 1 && steps == 0 }
        val way = List(steps) { painter.paint(l, motion(from + (to - from) * ease(it / steps.toDouble())), clock + it * WAY_MS / 1000.0)?.bitmap ?: return null }
        // The last pictures dissolve into the first ones, so the round has no seam.
        val motion = motion(to); val seam = frames / 3; val prints = List(frames + seam) { painter.paint(l, motion, if (it == 0) clock + steps * WAY_MS / 1000.0 else FRAME)?.bitmap ?: return null }
        for (i in 0 until seam) dissolve(prints[frames + i], prints[i], (i + 1.0) / (seam + 1))
        val inks = LabelInks.of(motion); val v = RemoteViews(c.packageName, if (face.small) R.layout.widget_small else R.layout.widget_large)
        v.removeAllViews(R.id.moving); v.removeAllViews(R.id.words)
        for (i in 0 until frames) v.addView(R.id.moving, RemoteViews(c.packageName, R.layout.widget_frame).apply { setImageViewBitmap(R.id.frame, picture(p, prints[i], 0, min(p.split, p.height))) })
        v.top(p, inks)
        if (!face.small) {
            v.bottom(p, inks); v.removeAllViews(R.id.way)
            if (steps > 0) v.addView(R.id.way, RemoteViews(c.packageName, R.layout.widget_way).apply { for (print in way.reversed()) addView(R.id.steps, step(p, print)) })
            v.setImageViewBitmap(R.id.panel, picture(p, prints[0], p.split, p.height)); v.setViewLayoutMargin(R.id.panel, RemoteViews.MARGIN_TOP, p.split.toFloat(), COMPLEX_UNIT_PX)
            v.setViewVisibility(R.id.between, if (p.row) View.VISIBLE else View.GONE); v.setViewVisibility(R.id.after, if (p.row) View.GONE else View.VISIBLE)
            v.setViewLayoutMargin(R.id.buttons, RemoteViews.MARGIN_LEFT, if (p.beside) l.w / 2f * l.cell else 9 * dp, COMPLEX_UNIT_PX)
            for (view in intArrayOf(R.id.back, R.id.next)) v.setViewVisibility(view, if (face.scene.known) View.VISIBLE else View.INVISIBLE)
            for ((view, by) in listOf(R.id.back to -1, R.id.next to 1)) {
                val on = face.hour + by in 0..face.scene.day.last; button(v, view, inks, if (on) 1f else .35f); v.setOnClickPendingIntent(view, tap(if (by < 0) SkyWidget.BACK else SkyWidget.NEXT, face))
            }
        }
        button(v, R.id.refresh, inks, 1f); v.setOnClickPendingIntent(R.id.refresh, tap(SkyWidget.REFRESH, face))
        v.setColorStateList(R.id.busy, "setIndeterminateTintList", ColorStateList.valueOf(inks.light)); v.setViewVisibility(R.id.busy, if (face.busy) View.VISIBLE else View.GONE); v.setInt(R.id.refresh, "setImageAlpha", if (face.busy) 0 else 255)
        v.setViewVisibility(R.id.refresh, if (face.place.id == Place.NOWHERE.id) View.GONE else View.VISIBLE)
        v.setContentDescription(android.R.id.background, listOfNotNull(face.place.name, face.scene.day.hours[face.hour].temp.takeIf { face.scene.known }?.let { "$it ${face.units.degrees}" }, face.says, face.note, face.lines.firstOrNull().takeIf { !face.small }).joinToString(", "))
        val open = if (face.place.id == Place.NOWHERE.id) WidgetSetup::class.java else MainActivity::class.java
        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, face.id, Intent(c, open).putExtra(EXTRA_APPWIDGET_ID, face.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), FLAGS))
        return v
    }

    private fun button(v: RemoteViews, id: Int, inks: LabelInks, alpha: Float) {
        v.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(ColorUtils.blendARGB(inks.dark, inks.light, .16f))); v.setColorStateList(id, "setImageTintList", ColorStateList.valueOf(inks.light)); v.setFloat(id, "setAlpha", alpha)
    }
    private fun tap(action: String, face: Face): PendingIntent = PendingIntent.getBroadcast(c, face.id, Intent(c, if (face.small) SmallWidget::class.java else LargeWidget::class.java).setAction(action).putExtra(EXTRA_APPWIDGET_ID, face.id).putExtra(SkyWidget.HOUR, face.hour).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), FLAGS)

    /** The rows of the widget from [from] to [to], with every cell a sharp square. */
    private fun picture(p: Plan, print: Bitmap, from: Int, to: Int): Bitmap {
        val out = Bitmap.createBitmap(p.width, (to - from).coerceAtLeast(1), Bitmap.Config.RGB_565); val cell = p.layout.cell
        Canvas(out).drawBitmap(print, null, Rect(0, -from, print.width * cell, print.height * cell - from), sharp)
        return out
    }
    /** A picture that is only passing by: painted smaller to save memory, and enlarged by the launcher. */
    private fun step(p: Plan, print: Bitmap) = RemoteViews(c.packageName, R.layout.widget_step).apply {
        val out = Bitmap.createBitmap(print.width * p.fine, p.rows * p.fine, Bitmap.Config.RGB_565); Canvas(out).drawBitmap(print, null, Rect(0, 0, out.width, print.height * p.fine), sharp)
        setImageViewBitmap(R.id.step, out); setViewLayoutWidth(R.id.step, (print.width * p.layout.cell).toFloat(), COMPLEX_UNIT_PX); setViewLayoutHeight(R.id.step, (p.rows * p.layout.cell).toFloat(), COMPLEX_UNIT_PX)
    }

    /** Words are a picture of their own, so they stay sharp and in place while the scene moves behind them. [draw] uses the widget's own measures. */
    private fun RemoteViews.words(left: Float, top: Float, width: Float, height: Float, draw: Canvas.() -> Unit) {
        val x = floor(left).toInt(); val y = floor(top).toInt(); val b = Bitmap.createBitmap(ceil(width).toInt().coerceAtLeast(1), ceil(height).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(b).apply { translate(-x.toFloat(), -y.toFloat()); draw() }
        addView(R.id.words, RemoteViews(c.packageName, R.layout.widget_words).apply {
            setImageViewBitmap(R.id.line, b); setViewLayoutMargin(R.id.line, RemoteViews.MARGIN_LEFT, x.toFloat(), COMPLEX_UNIT_PX); setViewLayoutMargin(R.id.line, RemoteViews.MARGIN_TOP, y.toFloat(), COMPLEX_UNIT_PX) })
    }

    private fun RemoteViews.top(p: Plan, inks: LabelInks) {
        val l = p.layout; val x = l.nameX * l.cell.toFloat(); val from = l.nameY * l.cell.toFloat(); val room = l.nameRoom * l.cell.toFloat(); val f = p.face; val halo = 6 * dp
        words(x - halo, from - halo, room + 2 * halo, (p.nameSize + 14 + 12) * 1.3f * sp + 2 * dp + 2 * halo) {
            style(p.nameSize, 500, inks.light, inks.sky); var y = put(f.place.name, x, from, room, .8f)
            val small = if (f.small) 13f else 14f; style(small, 400, inks.light, inks.sky); y = put(if (f.small) f.note ?: f.says else f.says, x, y + dp, room, .8f)
            if (!f.small && f.note != null) { style(12f, 400, inks.light, inks.sky); put(f.note, x, y + dp, room) }
        }
    }

    private fun RemoteViews.bottom(p: Plan, inks: LabelInks) {
        val l = p.layout; val f = p.face; if (!f.scene.known) return
        val under = (l.barBase + 4f) * l.cell
        if (p.row || p.beside) words(0f, under, p.width.toFloat(), 12 * 1.4f * sp) {
            style(12f, 400, inks.soft); for (h in intArrayOf(0, 6, 12, 18)) put(if (h == 0 && !f.units.clock24) "12 am" else hourName(h, f.units.clock24), (l.barX(h.toDouble()).toInt() - 3f) * l.cell, under, Float.MAX_VALUE) }
        style(if (p.row) 15f else 13f, 500, inks.light)
        val from = if (p.row) 61 * dp else if (p.beside) l.w / 2f * l.cell + 5 * dp else l.nameX * l.cell.toFloat(); val to = if (p.row) p.width - 109 * dp else p.width - 15 * dp; val room = to - from
        val line = f.lines.firstOrNull { pen.measureText(it) <= room } ?: f.lines.lastOrNull() ?: return; val m = pen.fontMetrics; val high = m.descent - m.ascent
        val y = if (p.row) p.height - 28 * dp - high / 2 else if (p.beside) p.height - 53 * dp - high else under + dp
        words(from, y, room + 2, high + 2) { put(line, if (p.row) from + (room - pen.measureText(line)) / 2 else from, y, room) }
    }

    private fun style(size: Float, weight: Int, color: Int = 0, edge: Int? = null) = pen.apply {
        typeface = fonts[weight]; textSize = size * sp; this.color = color; if (edge == null) clearShadowLayer() else setShadowLayer(5 * dp, 0f, 0f, edge)
    }
    /** Writes [text] with its upper edge at [y] and tells where the next line starts. Text too long for [room] shrinks a little, to [least] of its size, before its end is cut off. */
    private fun Canvas.put(text: String, x: Float, y: Float, room: Float, least: Float = 1f): Float {
        val wide = pen.measureText(text); if (wide > room) pen.textSize *= (room / wide).coerceIn(least, 1f)
        val m = pen.fontMetrics; drawText(TextUtils.ellipsize(text, pen, room + 1, TextUtils.TruncateAt.END).toString(), x, y - m.ascent, pen); return y + m.descent - m.ascent
    }

    /** Turns [part] of the way from [old] into [new], cell by cell. The result is in [new]. */
    private fun dissolve(old: Bitmap, new: Bitmap, part: Double) {
        val w = new.width; val h = new.height; val a = IntArray(w * h); val b = IntArray(w * h); old.getPixels(a, 0, w, 0, 0, w, h); new.getPixels(b, 0, w, 0, 0, w, h)
        for (y in 0 until h) for (x in 0 until w) if (screen(x, y) > part) b[y * w + x] = a[y * w + x]
        new.setPixels(b, 0, w, 0, 0, w, h)
    }

    companion object {
        /** Seconds from one picture to the next. The layouts name the same time. */
        const val FRAME = 1 / 6.0
        /** Milliseconds one picture takes to fade into the next on the way to another hour. */
        const val WAY_MS = 70L
        fun ease(k: Double) = k * k * (3 - 2 * k)
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
