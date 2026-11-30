package com.messengerz.ui

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.net.toUri
import com.messengerz.core.GhostChats
import com.messengerz.core.IdLearner
import com.messengerz.core.Preferences
import com.messengerz.core.ReplyClear
import com.messengerz.global.Global
import com.zmods.shared.AppControl
import com.zmods.shared.ui.Glyph
import com.zmods.shared.ui.SettingsKit
import com.zmods.shared.ui.SettingsKit.Tone
import com.zmods.shared.ui.SettingsKit.actionRow
import com.zmods.shared.ui.SettingsKit.confirm
import com.zmods.shared.ui.SettingsKit.section
import com.zmods.shared.ui.SettingsKit.switchRow

/** MSGhost settings. Opened by long-pressing the "Messenger" title (see MenuInjector). */
object SettingsDialog {

    /** How sure the module is about one Messenger call. */
    enum class Mode { READY, LEARNING, MANUAL, MISSING }

    class Status(val seen: String, val seenMode: Mode, val typing: String, val typingMode: Mode, val reply: Mode) {
        val anyLearning get() = seenMode == Mode.LEARNING || typingMode == Mode.LEARNING || reply == Mode.LEARNING
    }

    fun currentStatus(): Status {
        IdLearner.ensure()
        fun mode(manual: Boolean, learning: Boolean, id: Int?) = when {
            manual -> Mode.MANUAL
            learning -> Mode.LEARNING
            id == null -> Mode.MISSING
            else -> Mode.READY
        }
        val reply = when (ReplyClear.statusText) { "learned" -> Mode.READY; "learning" -> Mode.LEARNING; else -> Mode.MISSING }
        return Status(
            IdLearner.seenId?.toString() ?: "?", mode(IdLearner.manualSeenActive, IdLearner.learningSeen, IdLearner.seenId),
            IdLearner.typingId?.toString() ?: "?", mode(IdLearner.manualTypingActive, IdLearner.learningTyping, IdLearner.typingId),
            reply,
        )
    }

    fun subtitle(messengerVersion: String?) = "${Global.VERSION}  ·  Messenger ${messengerVersion ?: com.messengerz.BuildConfig.MESSENGER_VER}"

    private fun heroStatus(st: Status): Triple<String, Tone, Boolean> = when {
        st.anyLearning -> Triple("Learning this Messenger update", Tone.WARN, true)
        st.seenMode == Mode.MISSING || st.typingMode == Mode.MISSING -> Triple("Some signals not found", Tone.WARN, false)
        !Preferences.isNoSeenEnabled && !Preferences.isNoTypingEnabled -> Triple("Ghost mode paused", Tone.INFO, false)
        else -> Triple("Ghost mode active", Tone.OK, false)
    }

    private fun modeWord(m: Mode) = when (m) { Mode.READY -> "Ready"; Mode.LEARNING -> "Learning"; Mode.MANUAL -> "Manual"; Mode.MISSING -> "Not found" }
    private fun tone(m: Mode) = when (m) { Mode.READY -> Tone.OK; Mode.MANUAL -> Tone.INFO; Mode.LEARNING, Mode.MISSING -> Tone.WARN }

    class Dash(val hero: SettingsKit.Hero, val seen: SettingsKit.Tile, val typing: SettingsKit.Tile, val reply: SettingsKit.Tile) {
        fun update(st: Status) {
            val (t, tn, p) = heroStatus(st)
            hero.setStatus(t, tn, p)
            seen.update(if (st.seenMode == Mode.MISSING || (st.seenMode == Mode.LEARNING && st.seen == "?")) "—" else st.seen, modeWord(st.seenMode), tone(st.seenMode), st.seenMode == Mode.LEARNING)
            typing.update(if (st.typingMode == Mode.MISSING || (st.typingMode == Mode.LEARNING && st.typing == "?")) "—" else st.typing, modeWord(st.typingMode), tone(st.typingMode), st.typingMode == Mode.LEARNING)
            reply.update(if (st.reply == Mode.READY) "Learned" else "—", modeWord(st.reply), tone(st.reply), st.reply == Mode.LEARNING)
        }
    }

    fun newDash(context: Context, messengerVersion: String?, animate: Boolean) = Dash(
        SettingsKit.hero(context, Global.MESSENGER_Z_TITLE, subtitle(messengerVersion), animate),
        SettingsKit.tile(context, Glyph.EYE_OFF, "Seen"),
        SettingsKit.tile(context, Glyph.TYPING, "Typing"),
        SettingsKit.tile(context, Glyph.REPLY, "Reply"),
    )

    fun show(context: Context) {
        val dash = newDash(context, com.messengerz.core.MessengerVersion.versionName, animate = true)
        dash.update(currentStatus())
        var dialog: android.app.AlertDialog? = null
        dialog = SettingsKit.show(context, dash.hero.view) { content, d ->
            populate(context, content, currentStatus(), live = true, dismiss = { d.dismiss() }, dash = dash)
        }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                if (dialog?.isShowing != true) return
                dash.update(currentStatus())
                handler.postDelayed(this, 1000)
            }
        }
        handler.postDelayed(tick, 1000)
    }

    /** Fills the settings content. [live] = false renders a static preview (no persistence, no actions). */
    fun populate(context: Context, content: LinearLayout, st: Status, live: Boolean, dismiss: () -> Unit = {}, dash: Dash) {
        content.addView(android.view.View(context), LinearLayout.LayoutParams(1, SettingsKit.dp(context, 10)))
        SettingsKit.tileRow(context, content, listOf(dash.seen, dash.typing, dash.reply))
        if (st.anyLearning) {
            SettingsKit.banner(context, content, "Learning this Messenger version",
                "Messenger updated, so MSGhost is working out its new internal calls. Until it is sure, it blocks anything that could be a seen or typing signal. Just use Messenger as usual.", Tone.WARN)
        }

        section(context, content, "Ghost mode").apply {
            switchRow(context, this, Global.NO_SEEN_FEATURE_TITLE, Global.NO_SEEN_FEATURE_DESC, Preferences.isNoSeenEnabled, Glyph.EYE_OFF) { if (live) Preferences.setNoSeenEnabled(it) }
            switchRow(context, this, Global.NO_TYPING_FEATURE_TITLE, Global.NO_TYPING_FEATURE_DESC, Preferences.isNoTypingEnabled, Glyph.TYPING) { if (live) Preferences.setNoTypingEnabled(it) }
            switchRow(context, this, Global.CLEAR_ON_REPLY_TITLE, Global.CLEAR_ON_REPLY_DESC, Preferences.isClearOnReplyEnabled, Glyph.REPLY) { if (live) Preferences.setClearOnReplyEnabled(it) }
            switchRow(context, this, Global.NO_STORY_SEEN_FEATURE_TITLE, Global.NO_STORY_SEEN_FEATURE_DESC, Preferences.isNoStorySeenEnabled, Glyph.STORY) { if (live) Preferences.setNoStorySeenEnabled(it) }
            lateinit var applies: TextView
            applies = actionRow(context, this, "Applies to", if (live) GhostChats.mode.label else "All chats", Glyph.USERS) {
                if (live) GhostChatsDialog.show(context) { applies.text = GhostChats.mode.label }
            }
            actionRow(context, this, "Command ids", "Found automatically. Override by hand.", Glyph.HASH) { if (live) IdsEditor.show(context) }
        }

        section(context, content, "Messages").apply {
            switchRow(context, this, Global.MESSAGE_LOG_FEATURE_TITLE, Global.MESSAGE_LOG_FEATURE_DESC, Preferences.isMessageLoggerEnabled, Glyph.LOG) { if (live) Preferences.setMessageLoggerEnabled(it) }
            switchRow(context, this, Global.LOGGER_INLINE_TITLE, Global.LOGGER_INLINE_DESC, Preferences.isLoggerInlineEnabled, Glyph.TRASH) { if (live) Preferences.setLoggerInlineEnabled(it) }
            actionRow(context, this, "Unsent & edited messages", "Open the log", Glyph.LOG) { if (live) MessageLogDialog.show(context) }
        }

        section(context, content, "Stories").apply {
            switchRow(context, this, Global.STORY_AUTOSWIPE_TITLE, Global.STORY_AUTOSWIPE_DESC, Preferences.isStoryAutoSwipeDisabled, Glyph.STORY) { if (live) Preferences.setStoryAutoSwipeDisabled(it) }
            switchRow(context, this, Global.STORY_DOWNLOAD_TITLE, Global.STORY_DOWNLOAD_DESC, Preferences.isStoryDownloadEnabled, Glyph.DOWNLOAD) { if (live) Preferences.setStoryDownloadEnabled(it) }
        }

        section(context, content, "Links & presence").apply {
            switchRow(context, this, Global.CLEAN_LINKS_TITLE, Global.CLEAN_LINKS_DESC, Preferences.isCleanLinksEnabled, Glyph.LINK) { if (live) Preferences.setCleanLinksEnabled(it) }
            switchRow(context, this, Global.APPEAR_OFFLINE_TITLE, Global.APPEAR_OFFLINE_DESC, Preferences.isAppearOfflineEnabled, Glyph.ACTIVE) { if (live) Preferences.setAppearOfflineEnabled(it) }
            switchRow(context, this, Global.SPOOF_VERSION_FEATURE_TITLE, Global.SPOOF_VERSION_FEATURE_DESC, Preferences.isSpoofVersionEnabled, Glyph.SHIELD) { if (live) Preferences.setSpoofVersionEnabled(it) }
        }

        section(context, content, "Tools").apply {
            actionRow(context, this, "Restart Messenger", "Apply changes that need a restart", Glyph.REFRESH) { if (live) AppControl.restart(context) }
            actionRow(context, this, "Clear Messenger cache", "Free space used by cached media", Glyph.TRASH) {
                if (live) confirm(context, "Clear cache?", "Cached images and videos will be downloaded again when needed.") {
                    val mb = AppControl.clearCache(context) / (1024 * 1024)
                    Toast.makeText(context, "Cleared $mb MB", Toast.LENGTH_SHORT).show()
                }
            }
            actionRow(context, this, "Reset learned data", "Re-detect message layout and chats, then restart", Glyph.RESET) {
                if (live) confirm(context, "Reset learned data?", "MSGhost will re-learn automatically. Your logs are kept.") {
                    AppControl.resetLearnedData(context, "MessengerZ_Prefs") { it.startsWith("logger_layouts_") || it == "ghost_chats" }
                    AppControl.restart(context)
                }
            }
            actionRow(context, this, "Debug Console", "Live list of Messenger's internal calls", Glyph.CONSOLE) {
                if (live) { dismiss(); DebugConsoleOverlay.show(context) }
            }
        }
    }
}
