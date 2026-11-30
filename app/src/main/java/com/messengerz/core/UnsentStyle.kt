package com.messengerz.core

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.TextDirectionHeuristics
import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge

/**
 * How an unsent message looks in the chat (direction A): the original text, unchanged, with a tiny
 * red "deleted" tag on a line under it. The text carries an invisible marker (U+2063) at the start
 * and ends with a newline + direction mark, which reserves an empty line under the message. A hook
 * on Layout.draw paints the red tag on that reserved line: red pill, small white label, Arabic
 * label when the message is RTL, placed on the message's own side.
 */
object UnsentStyle {
    private const val TAG = "MessengerZ"
    const val MARK = '\u2063'
    private const val LEGACY = "🗑 "
    const val LABEL = "deleted"
    const val LABEL_AR = "محذوفة"
    private const val TAG_BG = 0xFFE5484D.toInt() // small red tag
    private const val TAG_TEXT = 0xFFFFFFFF.toInt()

    fun isMarked(s: String) = s.isNotEmpty() && s[0] == MARK || s.startsWith(LEGACY)

    /** Marked display text: the original, plus a reserved (invisible) last line for the tag. */
    fun format(original: String): String {
        val rtl = TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(original, 0, original.length)
        val dirMark = if (rtl) '\u200F' else '\u200E'
        return "$MARK$original\n$dirMark"
    }

    fun init() {
        try {
            val methods = Layout::class.java.declaredMethods.filter {
                it.name == "draw" && it.parameterTypes.isNotEmpty() && it.parameterTypes[0] == Canvas::class.java
            }
            for (m in methods) {
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val l = param.thisObject as? Layout ?: return
                        val t = l.text
                        if (t.isEmpty() || t[0] != MARK) return
                        drawTag(l, param.args[0] as Canvas)
                    }
                })
            }
            Log.i(TAG, "UnsentStyle: red-tag hook on ${methods.size} Layout.draw overloads")
        } catch (e: Throwable) {
            Log.e(TAG, "UnsentStyle hook failed", e)
        }
    }

    /**
     * Paints the small red tag on the layout's reserved last line. Called from the draw hook; also
     * called directly by the UI preview test to render the real effect off-device.
     */
    fun drawTag(l: Layout, canvas: Canvas) {
        val line = l.lineCount - 1
        if (line < 1) return
        val bounds = Rect()
        l.getLineBounds(line, bounds)
        val lineH = (bounds.bottom - bounds.top).toFloat()
        if (lineH <= 0f) return

        val rtl = l.getParagraphDirection(line) == Layout.DIR_RIGHT_TO_LEFT
        val label = if (rtl) LABEL_AR else LABEL

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        textPaint.textSize = lineH * 0.5f
        val padH = textPaint.textSize * 0.6f
        val padV = textPaint.textSize * 0.24f
        val tagW = textPaint.measureText(label) + 2 * padH
        val tagH = textPaint.textSize + 2 * padV

        val centerY = (bounds.top + bounds.bottom) / 2f
        val top = centerY - tagH / 2f
        // The reserved line is invisible and widthless, so its line edge is unreliable (it put
        // the tag off-screen for RTL in the preview render). Use the paragraph's own edges.
        val left = if (rtl) l.width - tagW else l.getLineLeft(line)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TAG_BG }
        canvas.drawRoundRect(RectF(left, top, left + tagW, top + tagH), tagH / 2f, tagH / 2f, bg)

        textPaint.color = TAG_TEXT
        val baseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(label, left + padH, baseline, textPaint)
    }
}
