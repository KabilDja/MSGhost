package com.msghost.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.msghost.core.IdLearner
import com.zmods.shared.ui.SettingsKit
import com.zmods.shared.ui.SettingsKit.dp

/** Manual override for the learned command ids. Empty field = automatic. */
object IdsEditor {
    fun show(context: Context) {
        val dialog = AlertDialog.Builder(context).create()
        val view = build(context, IdLearner.manualSeen() ?: "", IdLearner.manualTyping() ?: "", IdLearner.manualSend() ?: "",
            onSave = { seen, typing, send ->
                IdLearner.setManual(seen, typing, send)
                android.widget.Toast.makeText(context, "Saved. Restart Messenger to apply.", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            },
            onRelearn = {
                IdLearner.relearn()
                android.widget.Toast.makeText(context, "Will re-learn on next launch.", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            },
            onCancel = { dialog.dismiss() })
        dialog.setView(view)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    fun build(context: Context, seen: String, typing: String, send: String, onSave: (String?, String?, String?) -> Unit, onRelearn: () -> Unit, onCancel: () -> Unit): LinearLayout {
        fun field(hint: String, value: String) = EditText(context).apply {
            this.hint = hint; setText(value); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(SettingsKit.COLOR_TEXT_PRIMARY); setHintTextColor(SettingsKit.COLOR_TEXT_SECONDARY); textSize = 15f
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
            background = GradientDrawable().apply { setColor(SettingsKit.COLOR_CARD); cornerRadius = dp(context, 14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 8), 0, 0) }
        }
        val seenBox = field("ID or /channel (empty = auto)", seen)
        val typBox = field("ID or /channel (empty = auto)", typing)
        val sendBox = field("ID or /channel (empty = auto)", send)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 20), dp(context, 22), dp(context, 20), dp(context, 18))
            background = GradientDrawable().apply { setColor(SettingsKit.COLOR_BG); cornerRadius = dp(context, 26).toFloat() }
            addView(TextView(context).apply { text = "Command ids"; textSize = 22f; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(SettingsKit.COLOR_TEXT_PRIMARY) })
            addView(TextView(context).apply {
                text = "Filled in automatically. Enter a value only to override it. Restart Messenger to apply."
                textSize = 13f; setTextColor(SettingsKit.COLOR_TEXT_SECONDARY); setPadding(0, dp(context, 6), 0, dp(context, 6))
            })
            fun label(t: String) = TextView(context).apply { text = t; textSize = 14f; setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); setTextColor(SettingsKit.COLOR_TEXT_PRIMARY); setPadding(dp(context, 4), dp(context, 10), 0, 0) }
            addView(label("Seen")); addView(seenBox)
            addView(label("Typing")); addView(typBox)
            addView(label("Reply")); addView(sendBox)
            addView(SettingsKit.button(context, "Save", true) {
                fun v(b: EditText): String? = b.text.toString().trim().ifEmpty { null }
                fun ok(x: String?) = x == null || x.toIntOrNull() != null || (x.startsWith("/") && x.length in 2..40 && x.none { it == ' ' })
                val s = v(seenBox); val t = v(typBox); val r = v(sendBox)
                if (ok(s) && ok(t) && ok(r)) onSave(s, t, r)
                else android.widget.Toast.makeText(context, "Use a number like 92 or a channel like /t_st", android.widget.Toast.LENGTH_SHORT).show()
            })
            addView(SettingsKit.button(context, "Re-learn on next launch", false) { onRelearn() })
            addView(SettingsKit.button(context, "Cancel", false) { onCancel() })
        }
    }
}
