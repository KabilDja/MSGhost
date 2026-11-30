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

    private fun settings(st: Status, rtl: Boolean = false): View {
        val dash = SettingsDialog.newDash(ctx, "588.1.0.66.98", animate = false)
        dash.update(st)
        val sheet = SettingsKit.buildSheet(ctx, dash.hero.view, {}) { c -> SettingsDialog.populate(ctx, c, st, live = false, dash = dash) }
        if (rtl) sheet.layoutDirection = View.LAYOUT_DIRECTION_RTL
        return sheet
    }

    @Test fun settingsReady() = render("1_settings_ready", settings(Status("92", Mode.READY, "100", Mode.READY, Mode.READY)))

    @Test fun settingsLearning() = render("2_settings_learning_after_update", settings(Status("?", Mode.LEARNING, "?", Mode.LEARNING, Mode.LEARNING)))

    @Test fun settingsPartlyLearned() = render("3_settings_learning_partly_done", settings(Status("97", Mode.READY, "?", Mode.LEARNING, Mode.LEARNING)))

    @Test fun settingsRtl() = render("9_settings_rtl", settings(Status("92", Mode.READY, "100", Mode.READY, Mode.READY), rtl = true))

    @Test fun idsEditor() = render("4_command_ids_editor", IdsEditor.build(ctx, "", "", { _, _ -> }, {}, {}))

    private fun bubble(text: String, dim: Boolean, rtl: Boolean): android.widget.TextView = android.widget.TextView(ctx).apply {
        this.text = text; textSize = 16f
        setTextColor(if (dim) android.graphics.Color.argb(com.messengerz.core.UnsentStyle.DIM_ALPHA, 255, 255, 255) else Color.WHITE)
        val p = SettingsKit.dp(ctx, 14); setPadding(p, SettingsKit.dp(ctx, 10), p, SettingsKit.dp(ctx, 10))
        background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFF2B2B2B.toInt()); cornerRadius = SettingsKit.dp(ctx, 20).toFloat() }
        layoutParams = android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = if (rtl) android.view.Gravity.END else android.view.Gravity.START
            setMargins(0, SettingsKit.dp(ctx, 4), 0, SettingsKit.dp(ctx, 4))
        }
    }

    private fun chat(unsent: (String, Boolean) -> android.widget.TextView, title: String): View = android.widget.LinearLayout(ctx).apply {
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

    @Test fun unsentBefore() = render("5_unsent_before", chat({ t, r -> bubble("\uD83D\uDDD1 $t", false, r) }, "BEFORE (v0.1.4): emoji inside bubble"))

    @Test fun unsentAfter() = render("6_unsent_after", chat({ t, r ->
        bubble(com.messengerz.core.UnsentStyle.format(t).removePrefix(com.messengerz.core.UnsentStyle.MARK.toString()), true, r)
    }, "AFTER (v0.1.5): dimmed text + small unsent line (mock of the in-app effect)"))

    private fun metaBubble(text: String, label: String, rtl: Boolean, labelColor: Int, dimBody: Boolean): android.widget.TextView {
        val sp = android.text.SpannableStringBuilder(text)
        val start = sp.length
        sp.append("\n").append(label)
        sp.setSpan(android.text.style.RelativeSizeSpan(0.72f), start + 1, sp.length, 0)
        sp.setSpan(android.text.style.ForegroundColorSpan(labelColor), start + 1, sp.length, 0)
        if (dimBody) sp.setSpan(android.text.style.ForegroundColorSpan(Color.argb(170, 255, 255, 255)), 0, start, 0)
        return bubble("", false, rtl).apply { this.text = sp }
    }

    private fun mock(title: String, make: (String, String, Boolean) -> android.widget.TextView): View = android.widget.LinearLayout(ctx).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setBackgroundColor(Color.BLACK)
        val p = SettingsKit.dp(ctx, 16); setPadding(p, p, p, p)
        addView(android.widget.TextView(ctx).apply { text = title; setTextColor(0xFF9A9DB8.toInt()); textSize = 12f })
        addView(bubble("Are you coming tonight?", false, false))
        addView(make("See you at eight, bring the keys", "deleted", false))
        addView(bubble("ok", false, false))
        addView(bubble("مرحبا، كيف حالك اليوم؟", false, true))
        addView(make("هل وصلت الرسالة؟", "محذوفة", true))
        addView(bubble("ت", false, true))
    }

    @Test fun mockA() = render("7_mock_A_televip_style", mock("A: TeleVIP-style - normal bubble, small 'deleted' tag in the meta line") { t, l, r -> metaBubble(t, l, r, 0xFFFF6B6B.toInt(), false) })
    @Test fun mockB() = render("8_mock_B_dimmed", mock("B: dimmed text + small muted tag") { t, l, r -> metaBubble(t, l, r, 0xFF8B8DFF.toInt(), true) })
}
