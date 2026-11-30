package com.messengerz.core

import android.text.Layout
import android.text.TextDirectionHeuristics
import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge

/**
 * How an unsent message looks in the chat (direction A): the original text, unchanged, with a short
 * "deleted" line under it (Arabic label when the message is RTL). Colour/size of the label cannot be set from a plain string. The text carries an invisible marker (U+2063) at the start; a hook on Layout.draw dims
 * any text layout that starts with it. Direction-aware: the label follows the message's own direction.
 */
object UnsentStyle {
    private const val TAG = "MessengerZ"
    const val MARK = '\u2063'
    private const val LEGACY = "🗑 "
    const val LABEL = "deleted"
    const val LABEL_AR = "محذوفة"
    const val DIM_ALPHA = 255 // direction A: bubble text stays normal; only the label line marks it

    fun isMarked(s: String) = s.isNotEmpty() && s[0] == MARK || s.startsWith(LEGACY)

    fun format(original: String): String {
        val rtl = TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(original, 0, original.length)
        val dirMark = if (rtl) '\u200F' else '\u200E'
        return "$MARK$original\n$dirMark${if (rtl) LABEL_AR else LABEL}"
    }

    fun init() {
        if (DIM_ALPHA >= 255) return // direction A: no dimming hook needed
        try {
            val methods = Layout::class.java.declaredMethods.filter { it.name == "draw" && (it.parameterTypes.size == 4 || it.parameterTypes.size == 6) }
            for (m in methods) {
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val l = param.thisObject as? Layout ?: return
                        val t = l.text
                        if (t.isEmpty() || t[0] != MARK) return
                        val paint = l.paint
                        param.setObjectExtra("a", paint.alpha)
                        paint.alpha = DIM_ALPHA
                    }
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val a = param.getObjectExtra("a") as? Int ?: return
                        (param.thisObject as Layout).paint.alpha = a
                    }
                })
            }
            Log.i(TAG, "UnsentStyle: hooked ${methods.size} Layout.draw overloads")
        } catch (e: Throwable) {
            Log.e(TAG, "UnsentStyle hook failed", e)
        }
    }
}
