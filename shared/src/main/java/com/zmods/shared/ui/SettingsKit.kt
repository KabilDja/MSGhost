package com.zmods.shared.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * MSGhost settings building blocks: dark rounded sheet, ghost hero header, icon rows, status tiles.
 * Pure Views drawn in code (no resources), so it works inside the host app. Start/end aware (RTL safe).
 */
object SettingsKit {
    const val COLOR_BG = 0xFF0F1020.toInt()
    const val COLOR_CARD = 0xFF1A1C30.toInt()
    const val COLOR_ACCENT = 0xFF8B8DFF.toInt()
    const val COLOR_OK = 0xFF4ADE80.toInt()
    const val COLOR_WARN = 0xFFFBBF24.toInt()
    const val COLOR_TEXT_PRIMARY = 0xFFF2F3F5.toInt()
    const val COLOR_TEXT_SECONDARY = 0xFF9A9DB8.toInt()
    private const val COLOR_ACCENT_DIM = 0x558B8DFF
    private const val COLOR_DIVIDER = 0xFF2A2D48.toInt()
    private const val COLOR_SWITCH_OFF = 0xFFB8BCC4.toInt()
    private const val COLOR_TRACK_OFF = 0xFF3A3C42.toInt()

    enum class Tone { OK, WARN, INFO }
    fun toneColor(t: Tone) = when (t) { Tone.OK -> COLOR_OK; Tone.WARN -> COLOR_WARN; Tone.INFO -> COLOR_ACCENT }

    private fun mp() = LinearLayout.LayoutParams.MATCH_PARENT
    private fun wc() = LinearLayout.LayoutParams.WRAP_CONTENT
    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }
    private fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)

    /** Shows the settings sheet in a dialog; [build] fills the scrolling content. */
    fun show(context: Context, header: View, build: (content: LinearLayout, dialog: AlertDialog) -> Unit): AlertDialog {
        val dialog = AlertDialog.Builder(context).create()
        val root = buildSheet(context, header, { dialog.dismiss() }) { c -> build(c, dialog) }
        val height = (context.resources.displayMetrics.heightPixels * 0.88).toInt()
        dialog.setView(LinearLayout(context).apply { addView(root, LinearLayout.LayoutParams(mp(), height)) })
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        root.alpha = 0f; root.translationY = dp(context, 28).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator()).start()
        return dialog
    }

    /** The sheet as a plain View (also used to render previews without a window). */
    fun buildSheet(context: Context, header: View, onDone: () -> Unit, build: (content: LinearLayout) -> Unit): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // English-only UI: force LTR even on RTL locales (approved: no RTL mirror).
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPaddingRelative(dp(context, 18), dp(context, 18), dp(context, 18), dp(context, 16))
            background = rounded(COLOR_BG, dp(context, 28).toFloat())
        }
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        content.addView(header)
        build(content)
        root.addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(content)
            layoutParams = LinearLayout.LayoutParams(mp(), 0, 1f)
        })
        root.addView(button(context, "Done", true, onDone).apply {
            (layoutParams as LinearLayout.LayoutParams).setMargins(0, dp(context, 12), 0, 0)
        })
        return root
    }

    // ---- hero ------------------------------------------------------------------------------

    class Hero(val view: View, private val status: TextView, private val dot: View, private val pill: View) {
        private var pulse: ObjectAnimator? = null
        fun setStatus(text: String, tone: Tone, pulsing: Boolean) {
            status.text = text
            val c = toneColor(tone)
            status.setTextColor(c)
            (dot.background as GradientDrawable).setColor(c)
            (pill.background as GradientDrawable).setColor(withAlpha(c, 0x24))
            pulse?.cancel(); dot.alpha = 1f
            if (pulsing) pulse = ObjectAnimator.ofFloat(dot, "alpha", 1f, 0.25f).apply {
                duration = 800; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
            }
        }
    }

    fun hero(context: Context, title: String, versionLine: String, animate: Boolean): Hero {
        val badge = GhostBadge(context).apply { layoutParams = LinearLayout.LayoutParams(dp(context, 120), dp(context, 120)) }
        if (animate) ObjectAnimator.ofFloat(badge, "translationY", 0f, -dp(context, 4).toFloat()).apply {
            duration = 2200; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; interpolator = android.view.animation.AccelerateDecelerateInterpolator(); start()
        }
        val dot = View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(COLOR_OK) }
            layoutParams = LinearLayout.LayoutParams(dp(context, 8), dp(context, 8)).apply { marginEnd = dp(context, 8) }
        }
        val status = TextView(context).apply { textSize = 13f; setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); setTextColor(COLOR_OK) }
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(context, 12), dp(context, 6), dp(context, 14), dp(context, 6))
            background = GradientDrawable().apply { cornerRadius = dp(context, 50).toFloat(); setColor(withAlpha(COLOR_OK, 0x24)) }
            addView(dot); addView(status)
            layoutParams = LinearLayout.LayoutParams(wc(), wc()).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(context, 12) }
        }
        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPaddingRelative(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8))
            addView(badge, LinearLayout.LayoutParams(dp(context, 120), dp(context, 120)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(TextView(context).apply {
                text = title; textSize = 28f; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(COLOR_TEXT_PRIMARY)
                letterSpacing = 0.02f; gravity = Gravity.CENTER
            })
            addView(TextView(context).apply {
                text = versionLine; textSize = 12f; setTextColor(COLOR_TEXT_SECONDARY); gravity = Gravity.CENTER; setPadding(0, dp(context, 2), 0, 0)
            })
            addView(pill)
        }
        return Hero(view, status, dot, pill)
    }

    // ---- sections and rows -----------------------------------------------------------------

    fun section(context: Context, parent: LinearLayout, title: String): LinearLayout {
        parent.addView(TextView(context).apply {
            text = title.uppercase(); textSize = 11f; letterSpacing = 0.1f
            setTypeface(null, Typeface.BOLD); setTextColor(COLOR_TEXT_SECONDARY)
            setPaddingRelative(dp(context, 6), dp(context, 20), 0, dp(context, 8))
        })
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(COLOR_CARD, dp(context, 20).toFloat())
            clipToOutline = true
        }
        parent.addView(card)
        return card
    }

    private fun iconBox(context: Context, glyph: Glyph?): View? {
        if (glyph == null) return null
        return FrameLayout(context).apply {
            background = rounded(withAlpha(COLOR_ACCENT, 0x26), dp(context, 12).toFloat())
            addView(GlyphView(context, glyph, COLOR_ACCENT), FrameLayout.LayoutParams(dp(context, 22), dp(context, 22), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(context, 38), dp(context, 38)).apply { marginEnd = dp(context, 14) }
        }
    }

    fun switchRow(context: Context, card: LinearLayout, title: String, desc: String, initial: Boolean, glyph: Glyph? = null, onToggle: (Boolean) -> Unit) {
        divider(context, card)
        val sw = Switch(context).apply {
            isChecked = initial
            thumbTintList = states(COLOR_ACCENT, COLOR_SWITCH_OFF)
            trackTintList = states(COLOR_ACCENT_DIM, COLOR_TRACK_OFF)
            setOnCheckedChangeListener { _, on -> onToggle(on) }
        }
        card.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(context, 14), dp(context, 13), dp(context, 12), dp(context, 13))
            iconBox(context, glyph)?.let { addView(it) }
            addView(textBlock(context, title, desc).first)
            addView(sw)
            setOnClickListener { sw.toggle() }
        })
    }

    /** Row that opens something; returns the subtitle view so callers can update it. */
    fun actionRow(context: Context, card: LinearLayout, title: String, subtitle: String, glyph: Glyph? = null, onClick: () -> Unit): TextView {
        divider(context, card)
        val (block, descView) = textBlock(context, title, subtitle)
        card.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(context, 14), dp(context, 13), dp(context, 14), dp(context, 13))
            iconBox(context, glyph)?.let { addView(it) }
            addView(block)
            addView(GlyphView(context, Glyph.CHEVRON, COLOR_TEXT_SECONDARY, 2f), LinearLayout.LayoutParams(dp(context, 18), dp(context, 18)))
            setOnClickListener { onClick() }
        })
        return descView
    }

    // ---- dashboard tiles ---------------------------------------------------------------------

    class Tile(val view: View, private val value: TextView, private val state: TextView, private val dot: View, private val box: LinearLayout) {
        private var pulse: ObjectAnimator? = null
        private var last: String? = null
        fun update(valueText: String, stateText: String, tone: Tone, pulsing: Boolean) {
            val key = "$valueText|$stateText"
            val changed = last != null && last != key
            last = key
            value.setSingleLine(true)
            value.text = valueText; state.text = stateText
            // Long words ("Learned") shrink instead of wrapping in the narrow tile.
            value.textSize = if (valueText.length <= 4) 24f else if (valueText.length <= 7) 18f else 14f
            val c = toneColor(tone)
            state.setTextColor(c)
            (dot.background as GradientDrawable).setColor(c)
            (box.background as GradientDrawable).setStroke(dp(view.context, 1), withAlpha(c, if (tone == Tone.WARN) 0x88 else 0x44))
            pulse?.cancel(); dot.alpha = 1f; box.alpha = 1f
            if (pulsing) pulse = ObjectAnimator.ofFloat(box, "alpha", 1f, 0.6f).apply {
                duration = 900; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
            }
            if (changed) view.animate().scaleX(1.06f).scaleY(1.06f).setDuration(140).withEndAction { view.animate().scaleX(1f).scaleY(1f).setDuration(180).start() }.start()
        }
    }

    fun tile(context: Context, glyph: Glyph, label: String): Tile {
        val value = TextView(context).apply { textSize = 24f; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(COLOR_TEXT_PRIMARY); setPadding(0, dp(context, 10), 0, 0) }
        val dot = View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(COLOR_OK) }
            layoutParams = LinearLayout.LayoutParams(dp(context, 7), dp(context, 7)).apply { marginEnd = dp(context, 6) }
        }
        val state = TextView(context).apply { textSize = 12f; setTextColor(COLOR_OK) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(context, 14), dp(context, 14), dp(context, 10), dp(context, 14))
            background = GradientDrawable().apply { setColor(COLOR_CARD); cornerRadius = dp(context, 20).toFloat(); setStroke(dp(context, 1), withAlpha(COLOR_OK, 0x44)) }
            addView(iconBox(context, glyph)!!.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 })
            addView(value)
            addView(TextView(context).apply { text = label; textSize = 12.5f; setTextColor(COLOR_TEXT_SECONDARY); setPadding(0, dp(context, 1), 0, dp(context, 8)) })
            addView(LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; addView(dot); addView(state) })
        }
        return Tile(box, value, state, dot, box)
    }

    /** Three tiles in a row; returns the row. */
    fun tileRow(context: Context, parent: LinearLayout, tiles: List<Tile>) {
        parent.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            tiles.forEachIndexed { i, t ->
                addView(t.view, LinearLayout.LayoutParams(0, wc(), 1f).apply { if (i > 0) marginStart = dp(context, 10) })
            }
        })
    }

    /** Tinted notice box, e.g. "learning" explanations. */
    fun banner(context: Context, parent: LinearLayout, title: String, body: String, tone: Tone) {
        val c = toneColor(tone)
        parent.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            background = GradientDrawable().apply { setColor(withAlpha(c, 0x1F)); setStroke(dp(context, 1), withAlpha(c, 0x66)); cornerRadius = dp(context, 16).toFloat() }
            addView(TextView(context).apply { text = title; textSize = 14f; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(c) })
            addView(TextView(context).apply { text = body; textSize = 12.5f; setTextColor(COLOR_TEXT_PRIMARY); setPadding(0, dp(context, 3), 0, 0) })
            layoutParams = LinearLayout.LayoutParams(mp(), wc()).apply { setMargins(0, dp(context, 14), 0, 0) }
        })
    }

    /** Full-width text button. */
    fun button(context: Context, label: String, primary: Boolean, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label; textSize = 15f
        setTypeface(null, Typeface.BOLD)
        setTextColor(if (primary) 0xFF0F1020.toInt() else COLOR_TEXT_PRIMARY)
        gravity = Gravity.CENTER
        setPadding(0, dp(context, 13), 0, dp(context, 13))
        background = rounded(if (primary) COLOR_ACCENT else COLOR_CARD, dp(context, 50).toFloat())
        layoutParams = LinearLayout.LayoutParams(mp(), wc()).apply { setMargins(0, dp(context, 8), 0, 0) }
        setOnClickListener { onClick() }
    }

    fun confirm(context: Context, title: String, message: String, onYes: () -> Unit) {
        AlertDialog.Builder(context)
            .setTitle(title).setMessage(message)
            .setPositiveButton("OK") { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun divider(context: Context, card: LinearLayout) {
        if (card.childCount == 0) return
        card.addView(View(context).apply {
            setBackgroundColor(COLOR_DIVIDER)
            layoutParams = LinearLayout.LayoutParams(mp(), dp(context, 1)).apply { marginStart = dp(context, 66); marginEnd = dp(context, 14) }
        })
    }

    private fun textBlock(context: Context, title: String, desc: String): Pair<LinearLayout, TextView> {
        val descView = TextView(context).apply { text = desc; textSize = 12.5f; setTextColor(COLOR_TEXT_SECONDARY); setPadding(0, dp(context, 2), 0, 0) }
        val block = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, wc(), 1f).apply { marginEnd = dp(context, 8) }
            addView(TextView(context).apply {
                text = title; textSize = 15f
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); setTextColor(COLOR_TEXT_PRIMARY)
            })
            addView(descView)
        }
        return block to descView
    }

    private fun states(on: Int, off: Int) = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(-android.R.attr.state_checked)), intArrayOf(on, off))

    fun dp(context: Context, dp: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), context.resources.displayMetrics).toInt()
}
