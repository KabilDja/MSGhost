package com.messengerz

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import com.messengerz.ui.IdsEditor
import com.messengerz.ui.SettingsDialog
import com.messengerz.ui.SettingsDialog.Mode
import com.messengerz.ui.SettingsDialog.Status
import com.zmods.shared.ui.SettingsKit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the settings UI to PNGs (build/previews) so the design can be reviewed without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class UiPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun render(name: String, sheet: View) {
        val w = 1080
        val frame = FrameLayout(ctx).apply {
            setBackgroundColor(0xFF05060C.toInt())
            val pad = SettingsKit.dp(ctx, 16)
            setPadding(pad, pad, pad, pad)
            addView(sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
        val bmp = Bitmap.createBitmap(frame.measuredWidth, frame.measuredHeight, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(bmp))
        val dir = File("build/previews").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settings(st: Status): View {
        val dash = SettingsDialog.newDash(ctx, "588.1.0.66.98", animate = false)
        dash.update(st)
        return SettingsKit.buildSheet(ctx, dash.hero.view, {}) { c -> SettingsDialog.populate(ctx, c, st, live = false, dash = dash) }
    }

    @Test fun settingsReady() = render("1_settings_ready", settings(Status("92", Mode.READY, "100", Mode.READY, Mode.READY)))

    @Test fun settingsLearning() = render("2_settings_learning_after_update", settings(Status("?", Mode.LEARNING, "?", Mode.LEARNING, Mode.LEARNING)))

    @Test fun settingsPartlyLearned() = render("3_settings_learning_partly_done", settings(Status("97", Mode.READY, "?", Mode.LEARNING, Mode.LEARNING)))

    // The sheet pins itself to LTR (English-only UI), so an RTL-locale render must look like LTR.
    @Test fun settingsRtl() = render("9_settings_rtl", settings(Status("92", Mode.READY, "100", Mode.READY, Mode.READY)))

    @Test fun idsEditor() = render("4_command_ids_editor", IdsEditor.build(ctx, "", "", { _, _ -> }, {}, {}))

    private fun bubble(text: String, dim: Boolean, rtl: Boolean): android.widget.TextView = android.widget.TextView(ctx).apply {
        this.text = text; textSize = 16f
        setTextColor(Color.WHITE)
        val p = SettingsKit.dp(ctx, 14); setPadding(p, SettingsKit.dp(ctx, 10), p, SettingsKit.dp(ctx, 10))
        background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFF2B2B2B.toInt()); cornerRadius = SettingsKit.dp(ctx, 20).toFloat() }
        layoutParams = android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = if (rtl) android.view.Gravity.END else android.view.Gravity.START
            setMargins(0, SettingsKit.dp(ctx, 4), 0, SettingsKit.dp(ctx, 4))
        }
    }

    private fun chat(unsent: (String, Boolean) -> View, title: String): View = android.widget.LinearLayout(ctx).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setBackgroundColor(Color.BLACK)
        val p = SettingsKit.dp(ctx, 16); setPadding(p, p, p, p)
        addView(android.widget.TextView(ctx).apply { text = title; setTextColor(0xFF9A9DB8.toInt()); textSize = 12f })
        addView(bubble("Are you coming tonight?", false, false))
        addView(unsent("See you at eight, bring the keys", false))
        addView(bubble("ok", false, false))
        addView(bubble("مرحبا، كيف حالك اليوم؟", false, true))
        addView(unsent("هل وصلت الرسالة؟", true))
        addView(bubble("ت", false, true))
    }

    /** A bubble that renders the REAL unsent display: StaticLayout with the marked text, then the
     *  same UnsentStyle.drawTag the Layout.draw hook calls in-app. */
    private fun tagBubble(text: String, rtl: Boolean): View {
        val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 44f
            color = Color.WHITE
        }
        val width = 780
        val layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(if (rtl) android.text.Layout.Alignment.ALIGN_OPPOSITE else android.text.Layout.Alignment.ALIGN_NORMAL)
            .build()
        val padH = SettingsKit.dp(ctx, 14)
        val padV = SettingsKit.dp(ctx, 10)
        return object : View(ctx) {
            init {
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    gravity = if (rtl) android.view.Gravity.END else android.view.Gravity.START
                    setMargins(0, SettingsKit.dp(ctx, 4), 0, SettingsKit.dp(ctx, 4))
                }
            }
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                setMeasuredDimension(width + 2 * padH, layout.height + 2 * padV)
            }
            override fun onDraw(canvas: Canvas) {
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF2B2B2B.toInt())
                    cornerRadius = SettingsKit.dp(ctx, 20).toFloat()
                    setBounds(0, 0, measuredWidth, measuredHeight)
                }
                bg.draw(canvas)
                canvas.save()
                canvas.translate(padH.toFloat(), padV.toFloat())
                layout.draw(canvas)
                com.messengerz.core.UnsentStyle.drawTag(layout, canvas)
                canvas.restore()
            }
        }
    }

    @Test fun unsentRedTag() = render("5_unsent_red_tag", chat({ t, r ->
        tagBubble(com.messengerz.core.UnsentStyle.format(t), r)
    }, "Unsent display (v0.2.0): original text + small red tag - real Layout render of the hook"))
}
