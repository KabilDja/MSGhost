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

    private fun settings(st: Status) = SettingsKit.buildSheet(ctx, "MSGhost", SettingsDialog.subtitle("588.1.0.66.98"), SettingsDialog.footer(null), {}) { c ->
        SettingsDialog.populate(ctx, c, st, live = false)
    }

    @Test fun settingsReady() = render("1_settings_ready", settings(Status("92", Mode.READY, "100", Mode.READY, Mode.READY)))

    @Test fun settingsLearning() = render("2_settings_learning_after_update", settings(Status("?", Mode.LEARNING, "?", Mode.LEARNING, Mode.LEARNING)))

    @Test fun settingsPartlyLearned() = render("3_settings_learning_partly_done", settings(Status("97", Mode.READY, "?", Mode.LEARNING, Mode.LEARNING)))

    @Test fun idsEditor() = render("4_command_ids_editor", IdsEditor.build(ctx, "", "", { _, _ -> }, {}, {}))
}
