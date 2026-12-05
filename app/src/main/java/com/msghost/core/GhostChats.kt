package com.msghost.core

import android.view.View
import java.lang.ref.WeakReference

/**
 * Chat helpers for the watcher. Ghost mode always applies to everyone.
 *
 * Seen and typing dispatches carry a per-chat token (e.g. "T_VEFNOnBrOjQxMDc3NTAwMQ==", base64
 * of "TAM:pk:<thread>"). The chat header's accessibility label "<name>, Thread details" tells us a
 * chat is on screen.
 */
object GhostChats {
    private const val HEADER_SUFFIX = ", Thread details"

    @Volatile private var headerView: WeakReference<View>? = null

    /** Called for every accessibility label Messenger sets; picks out the chat header. */
    fun onContentDescription(desc: String, view: View? = null) {
        if (desc.endsWith(HEADER_SUFFIX) && desc.length > HEADER_SUFFIX.length) {
            if (view != null) headerView = WeakReference(view)
            Watcher.chatEvent() // a chat header appeared: a real chat event
        }
    }

    /** True while a chat header is on screen, so a chat is really open (not just the inbox or startup). */
    fun chatOpen(): Boolean = try {
        val v = headerView?.get()
        v != null && v.isAttachedToWindow && v.isShown
    } catch (_: Throwable) { false }

    /** First non-numeric String argument of a dispatch = the chat token. */
    fun tokenOf(args: Array<Any?>): String? =
        args.firstOrNull { it is String && it.isNotEmpty() && !it.all(Char::isDigit) } as String?
}
