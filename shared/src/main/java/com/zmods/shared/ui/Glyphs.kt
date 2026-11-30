package com.zmods.shared.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** Line icons drawn in code (a module has no access to the host app's resources). 24x24 grid. */
enum class Glyph { EYE_OFF, TYPING, REPLY, STORY, GHOST, DOWNLOAD, ACTIVE, LINK, LOG, CODE, HASH, REFRESH, RESET, TRASH, USERS, SHIELD, CONSOLE, CHEVRON, SPARK }

class GlyphView(context: Context, private val glyph: Glyph, var tint: Int, private val stroke: Float = 1.8f) : View(context) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        c.save()
        c.translate((width - 24 * s) / 2f, (height - 24 * s) / 2f)
        c.scale(s, s)
        line.color = tint; line.strokeWidth = stroke
        fill.color = tint
        if (glyph == Glyph.CHEVRON && layoutDirection == LAYOUT_DIRECTION_RTL) c.scale(-1f, 1f, 12f, 12f)
        drawGlyph(c)
        c.restore()
    }

    private fun poly(c: Canvas, vararg p: Float) {
        val path = Path(); path.moveTo(p[0], p[1])
        var i = 2; while (i < p.size) { path.lineTo(p[i], p[i + 1]); i += 2 }
        c.drawPath(path, line)
    }

    private fun drawGlyph(c: Canvas) {
        when (glyph) {
            Glyph.EYE_OFF -> {
                val p = Path(); p.moveTo(2f, 12f); p.quadTo(12f, 3f, 22f, 12f); p.quadTo(12f, 21f, 2f, 12f); c.drawPath(p, line)
                c.drawCircle(12f, 12f, 3f, line); poly(c, 4f, 4f, 20f, 20f)
            }
            Glyph.TYPING -> {
                c.drawRoundRect(RectF(3f, 4f, 21f, 17f), 5f, 5f, line); poly(c, 8f, 17f, 8f, 21f, 12f, 17f)
                for (x in floatArrayOf(8.5f, 12f, 15.5f)) c.drawCircle(x, 10.5f, 1.3f, fill)
            }
            Glyph.REPLY -> {
                poly(c, 10f, 6f, 4f, 12f, 10f, 18f)
                val p = Path(); p.moveTo(4f, 12f); p.lineTo(14f, 12f); p.quadTo(20f, 12f, 20f, 18f); c.drawPath(p, line)
            }
            Glyph.STORY -> {
                c.drawCircle(12f, 12f, 9f, line); poly(c, 10.5f, 8.8f, 15.2f, 12f, 10.5f, 15.2f, 10.5f, 8.8f)
            }
            Glyph.GHOST -> {
                val p = Path(); p.moveTo(5f, 21f); p.lineTo(5f, 10f); p.arcTo(RectF(5f, 3f, 19f, 17f), 180f, 180f, false)
                p.lineTo(19f, 21f); p.lineTo(16.3f, 18.5f); p.lineTo(12f, 21f); p.lineTo(7.7f, 18.5f); p.close(); c.drawPath(p, line)
                c.drawCircle(9.5f, 10.5f, 1.3f, fill); c.drawCircle(14.5f, 10.5f, 1.3f, fill)
            }
            Glyph.DOWNLOAD -> { poly(c, 12f, 4f, 12f, 15f); poly(c, 7f, 10f, 12f, 15f, 17f, 10f); poly(c, 4f, 20f, 20f, 20f) }
            Glyph.ACTIVE -> { c.drawCircle(12f, 12f, 9f, line); c.drawCircle(12f, 12f, 3f, fill) }
            Glyph.LINK -> {
                c.save(); c.rotate(-45f, 12f, 12f)
                c.drawRoundRect(RectF(2f, 8.5f, 13f, 15.5f), 3.5f, 3.5f, line); c.drawRoundRect(RectF(11f, 8.5f, 22f, 15.5f), 3.5f, 3.5f, line)
                c.restore()
            }
            Glyph.LOG -> { c.drawRoundRect(RectF(4f, 3f, 20f, 21f), 3f, 3f, line); poly(c, 8f, 8f, 16f, 8f); poly(c, 8f, 12f, 16f, 12f); poly(c, 8f, 16f, 13f, 16f) }
            Glyph.CODE -> { poly(c, 8f, 7f, 3f, 12f, 8f, 17f); poly(c, 16f, 7f, 21f, 12f, 16f, 17f); poly(c, 14f, 5f, 10f, 19f) }
            Glyph.HASH -> { poly(c, 9f, 4f, 7f, 20f); poly(c, 17f, 4f, 15f, 20f); poly(c, 4f, 9f, 20f, 9f); poly(c, 3.5f, 15f, 19.5f, 15f) }
            Glyph.REFRESH, Glyph.RESET -> {
                if (glyph == Glyph.RESET) { c.save(); c.scale(-1f, 1f, 12f, 12f) }
                val p = Path(); p.arcTo(RectF(4f, 4f, 20f, 20f), 150f, 270f, true); c.drawPath(p, line)
                poly(c, 16f, 13.5f, 16f, 19f, 10.5f, 19f)
                if (glyph == Glyph.RESET) c.restore()
            }
            Glyph.TRASH -> {
                poly(c, 4f, 6f, 20f, 6f); poly(c, 9f, 6f, 9f, 3f, 15f, 3f, 15f, 6f)
                poly(c, 6f, 6f, 7f, 21f, 17f, 21f, 18f, 6f); poly(c, 10f, 10f, 10f, 17f); poly(c, 14f, 10f, 14f, 17f)
            }
            Glyph.USERS -> {
                c.drawCircle(9f, 8f, 3.5f, line)
                val p = Path(); p.moveTo(3f, 20f); p.cubicTo(3f, 13f, 15f, 13f, 15f, 20f); c.drawPath(p, line)
                c.drawCircle(17f, 9f, 3f, line)
                val q = Path(); q.moveTo(17f, 14f); q.cubicTo(19f, 14f, 21f, 16f, 21f, 20f); c.drawPath(q, line)
            }
            Glyph.SHIELD -> {
                val p = Path(); p.moveTo(12f, 3f); p.lineTo(20f, 6f); p.lineTo(20f, 12f); p.cubicTo(20f, 17f, 16f, 20f, 12f, 21f)
                p.cubicTo(8f, 20f, 4f, 17f, 4f, 12f); p.lineTo(4f, 6f); p.close(); c.drawPath(p, line)
                poly(c, 8.5f, 12f, 11f, 14.5f, 15.5f, 9.5f)
            }
            Glyph.CONSOLE -> { c.drawRoundRect(RectF(3f, 4f, 21f, 20f), 3f, 3f, line); poly(c, 7f, 9f, 10f, 12f, 7f, 15f); poly(c, 12f, 16f, 17f, 16f) }
            Glyph.CHEVRON -> poly(c, 9f, 5f, 16f, 12f, 9f, 19f)
            Glyph.SPARK -> {
                val p = Path(); p.moveTo(12f, 3f); p.quadTo(12f, 12f, 21f, 12f); p.quadTo(12f, 12f, 12f, 21f); p.quadTo(12f, 12f, 3f, 12f); p.quadTo(12f, 12f, 12f, 3f); p.close(); c.drawPath(p, fill)
            }
        }
    }
}

/** The ghost mark: gradient disc with a white ghost, like the launcher icon. */
class GhostBadge(context: Context) : View(context) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ghost = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2680.toInt() }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val cx = w / 2; val r = w * 0.36f
        glow.shader = android.graphics.RadialGradient(cx, cx, w / 2, intArrayOf(0x558B8DFF, 0x008B8DFF), null, android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(cx, cx, w / 2, glow)
        bg.shader = android.graphics.LinearGradient(0f, 0f, w, w, 0xFF5B5BF0.toInt(), 0xFF1E1B4B.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(cx, cx, r, bg)
        val s = r * 1.15f / 24f
        c.save(); c.translate(cx - 12 * s, cx - 12.5f * s); c.scale(s, s)
        val p = Path(); p.moveTo(5f, 21f); p.lineTo(5f, 10f); p.arcTo(RectF(5f, 3f, 19f, 17f), 180f, 180f, false)
        p.lineTo(19f, 21f); p.lineTo(16.3f, 18.5f); p.lineTo(12f, 21f); p.lineTo(7.7f, 18.5f); p.close()
        c.drawPath(p, ghost)
        c.drawCircle(9.3f, 10.5f, 1.5f, hole); c.drawCircle(14.7f, 10.5f, 1.5f, hole)
        c.restore()
    }
}
