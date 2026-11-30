package com.messengerz.ui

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
import com.messengerz.core.IdLearner
import com.zmods.shared.ui.SettingsKit
import com.zmods.shared.ui.SettingsKit.dp

/** Manual override for the learned command ids. Empty field = automatic. */
object IdsEditor {
    fun show(context: Context) {
        val dialog = AlertDialog.Builder(context).create()
        val view = build(context, IdLearner.manualSeen()?.toString() ?: "", IdLearner.manualTyping()?.toString() ?: "",
            onSave = { seen, typing ->
                IdLearner.setManual(seen, typing)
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

    fun build(context: Context, seen: String, typing: String, onSave: (Int?, Int?) -> Unit, onRelearn: () -> Unit, onCancel: () -> Unit): LinearLayout {
        fun field(hint: String, value: String) = EditText(context).apply {
            this.hint = hint; setText(value); inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(SettingsKit.COLOR_TEXT_PRIMARY); setHintTextColor(SettingsKit.COLOR_TEXT_SECONDARY); textSize = 15f
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
            background = GradientDrawable().apply { setColor(SettingsKit.COLOR_CARD); cornerRadius = dp(context, 14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(context, 8), 0, 0) }
        }
        val seenBox = field("Seen id (empty = automatic)", seen)
        val typBox = field("Typing id (empty = automatic)", typing)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 20), dp(context, 22), dp(context, 20), dp(context, 18))
            background = GradientDrawable().apply { setColor(SettingsKit.COLOR_BG); cornerRadius = dp(context, 26).toFloat() }
            addView(TextView(context).apply { text = "Command ids"; textSize = 22f; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(SettingsKit.COLOR_TEXT_PRIMARY) })
            addView(TextView(context).apply {
                text = "MSGhost finds these itself after a Messenger update. Only fill them in if you know the numbers. Restart Messenger to apply."
                textSize = 13f; setTextColor(SettingsKit.COLOR_TEXT_SECONDARY); setPadding(0, dp(context, 6), 0, dp(context, 6))
            })
            addView(seenBox); addView(typBox)
            addView(SettingsKit.button(context, "Save", true) { onSave(seenBox.text.toString().trim().toIntOrNull(), typBox.text.toString().trim().toIntOrNull()) })
            addView(SettingsKit.button(context, "Re-learn on next launch", false) { onRelearn() })
            addView(SettingsKit.button(context, "Cancel", false) { onCancel() })
        }
    }
}
