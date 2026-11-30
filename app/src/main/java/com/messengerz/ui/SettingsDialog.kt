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
import com.zmods.shared.ui.SettingsKit
import com.zmods.shared.ui.SettingsKit.Tone
import com.zmods.shared.ui.SettingsKit.actionRow
import com.zmods.shared.ui.SettingsKit.confirm
import com.zmods.shared.ui.SettingsKit.section
import com.zmods.shared.ui.SettingsKit.statusRow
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

    fun footer(context: Context?) = listOf<Pair<String, (() -> Unit)?>>(
        Global.MESSENGER_Z_AUTHOR to null,
        Global.MESSENGER_Z_GITHUB.removePrefix("https://") to {
            try {
                context?.startActivity(Intent(Intent.ACTION_VIEW, Global.MESSENGER_Z_GITHUB.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {}
        },
    )

    fun show(context: Context) {
        SettingsKit.show(context, Global.MESSENGER_Z_TITLE, subtitle(com.messengerz.core.MessengerVersion.versionName), footer(context)) { content, dialog ->
            populate(context, content, currentStatus(), live = true, dismiss = { dialog.dismiss() })
        }
    }

    private fun label(m: Mode, id: String) = when (m) {
        Mode.READY -> "$id · ready"
        Mode.LEARNING -> "learning"
        Mode.MANUAL -> "$id · manual"
        Mode.MISSING -> "not found"
    }
    private fun tone(m: Mode) = when (m) { Mode.READY, Mode.MANUAL -> Tone.OK; Mode.LEARNING -> Tone.WARN; Mode.MISSING -> Tone.WARN }

    /** Fills the settings content. [live] = false renders a static preview (no persistence, no actions). */
    fun populate(context: Context, content: LinearLayout, st: Status, live: Boolean, dismiss: () -> Unit = {}) {
        if (st.anyLearning) {
            SettingsKit.banner(context, content, "Learning this Messenger version",
                "Messenger updated, so MSGhost is working out its new internal calls. Until it is sure, it blocks anything that could be a seen or typing signal. Just use Messenger as usual.", Tone.WARN)
        }

        section(context, content, "Ghost mode").apply {
            switchRow(context, this, Global.NO_SEEN_FEATURE_TITLE, Global.NO_SEEN_FEATURE_DESC, Preferences.isNoSeenEnabled) { if (live) Preferences.setNoSeenEnabled(it) }
            switchRow(context, this, Global.NO_TYPING_FEATURE_TITLE, Global.NO_TYPING_FEATURE_DESC, Preferences.isNoTypingEnabled) { if (live) Preferences.setNoTypingEnabled(it) }
            switchRow(context, this, Global.CLEAR_ON_REPLY_TITLE, Global.CLEAR_ON_REPLY_DESC, Preferences.isClearOnReplyEnabled) { if (live) Preferences.setClearOnReplyEnabled(it) }
            switchRow(context, this, Global.NO_STORY_SEEN_FEATURE_TITLE, Global.NO_STORY_SEEN_FEATURE_DESC, Preferences.isNoStorySeenEnabled) { if (live) Preferences.setNoStorySeenEnabled(it) }
            lateinit var applies: TextView
            applies = actionRow(context, this, "Applies to", if (live) GhostChats.mode.label else "All chats") {
                if (live) GhostChatsDialog.show(context) { applies.text = GhostChats.mode.label }
            }
        }

        section(context, content, "Detection").apply {
            statusRow(context, this, "Seen signal", label(st.seenMode, st.seen), tone(st.seenMode))
            statusRow(context, this, "Typing signal", label(st.typingMode, st.typing), tone(st.typingMode))
            statusRow(context, this, "Reply signal", label(st.reply, ""), tone(st.reply))
            actionRow(context, this, "Command ids", "Learned automatically after Messenger updates. Override by hand.") {
                if (live) IdsEditor.show(context)
            }
        }

        section(context, content, "Messages").apply {
            switchRow(context, this, Global.MESSAGE_LOG_FEATURE_TITLE, Global.MESSAGE_LOG_FEATURE_DESC, Preferences.isMessageLoggerEnabled) { if (live) Preferences.setMessageLoggerEnabled(it) }
            switchRow(context, this, Global.LOGGER_INLINE_TITLE, Global.LOGGER_INLINE_DESC, Preferences.isLoggerInlineEnabled) { if (live) Preferences.setLoggerInlineEnabled(it) }
            actionRow(context, this, "Unsent & edited messages", "Open the log") { if (live) MessageLogDialog.show(context) }
        }

        section(context, content, "Stories").apply {
            switchRow(context, this, Global.STORY_AUTOSWIPE_TITLE, Global.STORY_AUTOSWIPE_DESC, Preferences.isStoryAutoSwipeDisabled) { if (live) Preferences.setStoryAutoSwipeDisabled(it) }
            switchRow(context, this, Global.STORY_DOWNLOAD_TITLE, Global.STORY_DOWNLOAD_DESC, Preferences.isStoryDownloadEnabled) { if (live) Preferences.setStoryDownloadEnabled(it) }
        }

        section(context, content, "Links & presence").apply {
            switchRow(context, this, Global.CLEAN_LINKS_TITLE, Global.CLEAN_LINKS_DESC, Preferences.isCleanLinksEnabled) { if (live) Preferences.setCleanLinksEnabled(it) }
            switchRow(context, this, Global.APPEAR_OFFLINE_TITLE, Global.APPEAR_OFFLINE_DESC, Preferences.isAppearOfflineEnabled) { if (live) Preferences.setAppearOfflineEnabled(it) }
            switchRow(context, this, Global.SPOOF_VERSION_FEATURE_TITLE, Global.SPOOF_VERSION_FEATURE_DESC, Preferences.isSpoofVersionEnabled) { if (live) Preferences.setSpoofVersionEnabled(it) }
        }

        section(context, content, "Tools").apply {
            actionRow(context, this, "Restart Messenger", "Apply changes that need a restart") { if (live) AppControl.restart(context) }
            actionRow(context, this, "Clear Messenger cache", "Free space used by cached media") {
                if (live) confirm(context, "Clear cache?", "Cached images and videos will be downloaded again when needed.") {
                    val mb = AppControl.clearCache(context) / (1024 * 1024)
                    Toast.makeText(context, "Cleared $mb MB", Toast.LENGTH_SHORT).show()
                }
            }
            actionRow(context, this, "Reset learned data", "Re-detect message layout and chats, then restart") {
                if (live) confirm(context, "Reset learned data?", "MSGhost will re-learn automatically. Your logs are kept.") {
                    AppControl.resetLearnedData(context, "MessengerZ_Prefs") { it.startsWith("logger_layouts_") || it == "ghost_chats" }
                    AppControl.restart(context)
                }
            }
            actionRow(context, this, "Debug Console", "Live list of Messenger's internal calls") {
                if (live) { dismiss(); DebugConsoleOverlay.show(context) }
            }
        }
    }
}
