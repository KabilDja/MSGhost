package com.msghost.core

import android.app.AndroidAppHelper
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import org.json.JSONObject

/**
 * The one global watcher. It sees every Mailbox call ("door") and every MQTT topic ("channel")
 * and works out by itself which one carries typing, seen and send. All three kinds use exactly
 * the same method; only the compared moment differs:
 *  - typing: the message composer text changed
 *  - seen:   Messenger read chat message text (a chat is on screen)
 *  - send:   the composer text went from something to empty
 *
 * A call that fires shortly after a moment is a hit; a call that fires outside the window is an
 * off-hit. Keys are scored over time (hits, bonus, off-hits), never banned after one odd firing.
 * A key becomes the answer for a kind once it has enough hits with good precision and is clearly
 * the top key. Answers are saved per Messenger version and loaded again on the next start.
 *
 * Manual overrides (settings) always win. Hints are only a starting point until something is learned.
 */
object Watcher {
    private const val TAG = "MSGhost-Watcher"
    private const val NEED_HITS = 2
    private const val MIN_PRECISION = 0.6
    private const val MARGIN = 1.0
    private const val SCHEMA = 3 // answers saved by an older schema (build 4) are ignored
    private const val SAVE_EVERY_MS = 15_000L
    private const val MAX_EVENTS = 200

    enum class Kind(val label: String, val windowMs: Long, val needsToken: Boolean) {
        TYPING("typing", 2500, false),
        SEEN("seen", 4000, true),
        SEND("send", 1500, true),
    }

    /** [hits] counts distinct moments in which the key fired, not calls. */
    class Stat {
        var hits = 0
        var callsIn = 0     // every call inside a window (hits counts distinct moments)
        var off = 0
        var bonus = 0
        var noChat = 0      // calls while no chat was open
        var lastMoment = -1
        var reported = false
        val total get() = callsIn + off
        val precision get() = if (total == 0) 0.0 else callsIn.toDouble() / total
        val score get() = hits + bonus - off * 0.25
    }

    private val stats = Kind.values().associateWith { HashMap<String, Stat>() }
    private val learned = HashMap<Kind, String>()
    private val hintKeys = HashMap<Kind, Set<String>>()
    private val hintBase = HashMap<Kind, Set<String>>()
    private val manualKeys = HashMap<Kind, String>()
    private val momentAt = LongArray(3)
    private val momentNo = IntArray(3)
    private val doorsThisMoment = Array(3) { HashSet<String>() }
    private val chansThisMoment = Array(3) { HashSet<String>() }
    private val warnings = LinkedHashSet<String>()
    private val typingTimeCalls = HashMap<String, Int>() // calls in typing time but outside the send moment
    private val lastWhy = HashMap<Kind, String>()
    private val libs = LinkedHashSet<String>()
    private val events = ArrayDeque<String>()
    @Volatile private var lastSentText: String? = null
    @Volatile private var lastComposerText: String? = null
    @Volatile private var version: String? = null
    @Volatile private var ready = false
    private var dirty = false
    private var lastSave = 0L
    @Volatile private var activeCache: Map<Kind, Set<String>> = emptyMap()

    // ---- setup ---------------------------------------------------------------------------

    @Synchronized
    fun ensure() {
        if (ready) return
        IdLearner.ensure()
        val vn = IdLearner.messengerVersion ?: return
        ready = true
        version = vn
        // starting hints
        val major = vn.substringBefore('.').toIntOrNull()
        val seenIds = linkedSetOf(92)
        major?.let { MessengerVersion.byMajor(it) }?.let { seenIds.add(it.seen) }
        hintKeys[Kind.SEEN] = seenIds.map { "dispatchVOOOOO#$it" }.toSet()
        val typing = linkedSetOf("mqtt:/t_st")
        major?.let { MessengerVersion.byMajor(it) }?.let { typing.add("dispatchVOOOZ#${it.typing}") }
        hintKeys[Kind.TYPING] = typing
        hintKeys[Kind.SEND] = emptySet()
        hintBase.putAll(hintKeys)
        // manual
        IdLearner.manualSeen()?.let { manualKey(Kind.SEEN, it)?.let { k -> manualKeys[Kind.SEEN] = k } }
        IdLearner.manualTyping()?.let { manualKey(Kind.TYPING, it)?.let { k -> manualKeys[Kind.TYPING] = k } }
        IdLearner.manualSend()?.let { manualKey(Kind.SEND, it)?.let { k -> manualKeys[Kind.SEND] = k } }
        // what worked before
        try {
            val saved = IdLearner.cfgGet("watcher")?.let { JSONObject(it) }
            if (saved != null && saved.optInt("schema", 1) != SCHEMA) {
                event("Ignored saved answers from an older build (schema ${saved.optInt("schema", 1)}); starting clean")
            } else if (saved != null) {
                val sameVersion = saved.optString("version") == vn
                val lk = saved.optJSONObject("learned")
                for (k in Kind.values()) {
                    val key = lk?.optString(k.label, "").orEmpty()
                    if (key.isEmpty()) continue
                    if (sameVersion) learned[k] = key
                    else hintKeys[k] = hintKeys[k].orEmpty() + key // previous version's answer is only a start (hint)
                }
                if (sameVersion) {
                    val st = saved.optJSONObject("stats")
                    for (k in Kind.values()) {
                        val o = st?.optJSONObject(k.label) ?: continue
                        for (key in o.keys()) {
                            val a = o.optJSONArray(key) ?: continue
                            stats[k]!![key] = Stat().apply { hits = a.optInt(0); off = a.optInt(1); bonus = a.optInt(2); noChat = a.optInt(3); callsIn = a.optInt(4) }
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "load failed", e)
        }
        rebuildActive()
        event("Watcher ready for Messenger $vn: " + statusText())
    }

    /** "92" = a door id (seen: dispatchVOOOOO, typing: dispatchVOOOZ, reply: that id on any core door); "/t_st" = an MQTT channel. */
    private fun manualKey(k: Kind, v: String): String? = when {
        v.startsWith("/") -> "mqtt:$v"
        v.toIntOrNull() != null -> when (k) { Kind.SEEN -> "dispatchVOOOOO#$v"; Kind.TYPING -> "dispatchVOOOZ#$v"; Kind.SEND -> "*#$v" }
        else -> null
    }

    private fun rebuildActive() {
        val m = HashMap<Kind, Set<String>>()
        for (k in Kind.values()) {
            m[k] = manualKeys[k]?.let { setOf(it) } ?: learned[k]?.let { setOf(it) } ?: hintKeys[k].orEmpty()
        }
        activeCache = m
    }

    // ---- public reads ---------------------------------------------------------------------

    fun isActive(kind: Kind, key: String): Boolean {
        if (!ready) ensure()
        val a = activeCache[kind] ?: return false
        if (a.contains(key)) return true
        val w = manualKeys[kind]
        return w != null && w.startsWith("*#") && !key.startsWith("mqtt:") && !key.contains('.') && key.endsWith(w.substring(1))
    }

    fun isLearned(kind: Kind): Boolean = learned.containsKey(kind)
    fun isManual(kind: Kind): Boolean = manualKeys.containsKey(kind)
    fun hasActive(kind: Kind): Boolean = !activeCache[kind].isNullOrEmpty()

    /** Numeric id of the active door for a kind, if the answer is a door. */
    fun idOf(kind: Kind): Int? {
        ensure()
        return activeCache[kind]?.firstNotNullOfOrNull { k -> if (k.startsWith("mqtt:")) null else k.substringAfter('#').toIntOrNull() }
    }

    fun activeLabel(kind: Kind): String {
        ensure()
        return activeCache[kind]?.firstOrNull()?.removePrefix("mqtt:") ?: "?"
    }

    fun statusText(): String = Kind.values().joinToString(" · ") { k ->
        val a = activeCache[k].orEmpty()
        val how = when { manualKeys.containsKey(k) -> "manual"; learned.containsKey(k) -> "learned"; a.isEmpty() -> "none"; else -> "hint" }
        "${k.label}: ${if (a.isEmpty()) "-" else a.joinToString("|")} ($how)"
    }

    @Synchronized
    fun reportLines(): List<String> {
        val out = ArrayList<String>()
        out.add(statusText())
        for (k in Kind.values()) {
            val top = stats[k]!!.entries.sortedByDescending { it.value.score }.take(3)
            if (top.isNotEmpty()) out.add("  ${k.label} top: " + top.joinToString("  ") { "${it.key} m${it.value.hits}/o${it.value.off}/n${it.value.noChat}/b${it.value.bonus}" })
        }
        if (libs.isNotEmpty()) out.add("libs loaded: ${libs.size} (last: ${libs.last()})")
        return out
    }

    @Synchronized fun warningList(): List<String> = warnings.toList()
    @Synchronized fun eventLog(): List<String> = events.toList()
    @Synchronized fun libList(): List<String> = libs.toList()

    // ---- diagnostics ----------------------------------------------------------------------

    @Synchronized
    fun event(msg: String) {
        events.addLast(msg)
        while (events.size > MAX_EVENTS) events.removeFirst()
        Log.i(TAG, msg)
        if (DebugLog.capturing) DebugLog.note(msg)
    }

    /** A feature that could not be hooked: shown in the console and as a toast, once. */
    fun warn(msg: String) {
        val first = synchronized(this) { warnings.add(msg) }
        event("WARNING: $msg")
        if (!first) return
        try {
            val app = AndroidAppHelper.currentApplication() ?: return
            Handler(Looper.getMainLooper()).post {
                try { Toast.makeText(app, "MSGhost: $msg", Toast.LENGTH_LONG).show() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    @Synchronized
    fun noteLib(name: String) {
        if (libs.add(name)) event("lib loaded: $name")
    }

    // ---- moments --------------------------------------------------------------------------

    fun moment(kind: Kind) {
        if (!ready) ensure()
        val i = kind.ordinal
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (now - momentAt[i] > kind.windowMs) { // a pause longer than the window starts a new moment
                momentNo[i]++
                doorsThisMoment[i].clear(); chansThisMoment[i].clear()
            }
            momentAt[i] = now
        }
    }

    /** Composer text changed. [text] is the new text, [prevLen] the length before. */
    fun composerChanged(text: String, prevLen: Int) {
        if (text.isNotEmpty()) {
            lastComposerText = text.take(200)
            moment(Kind.TYPING)
        } else if (prevLen > 0) {
            lastSentText = lastComposerText
            moment(Kind.SEND)
        }
    }

    /** Messenger read chat text: only a real chat event when a chat header is on screen. */
    fun readSeen() { if (GhostChats.chatOpen()) moment(Kind.SEEN) }

    /** A chat header appeared on screen. */
    fun chatEvent() = moment(Kind.SEEN)

    /** May this active key be blocked right now? Learned answers are never blocked with no chat open. */
    fun mayBlock(kind: Kind, key: String): Boolean {
        if (!isActive(kind, key)) return false
        if (manualKeys[kind] == key) return true
        if (hintBase[kind]?.contains(key) == true) return true
        return GhostChats.chatOpen()
    }

    private fun inWindow(k: Kind, now: Long): Boolean {
        val t = momentAt[k.ordinal]
        return t != 0L && now - t <= k.windowMs
    }

    // ---- calls ----------------------------------------------------------------------------

    /** Every door call and every MQTT topic comes through here. Never throws. */
    fun onCall(key: String, args: Array<Any?>?, channel: Boolean) {
        try {
            if (!ready) ensure()
            if (!ready) return
            val token = if (args != null && !channel) GhostChats.tokenOf(args) else null
            val now = System.currentTimeMillis()
            val chat = GhostChats.chatOpen()
            synchronized(this) {
                if (inWindow(Kind.TYPING, now) && !inWindow(Kind.SEND, now)) typingTimeCalls[key] = (typingTimeCalls[key] ?: 0) + 1
                for (k in Kind.values()) {
                    if (k.needsToken && !channel && token == null) continue // call carries no chat: cannot be seen/send
                    // a key that is already the answer for another kind is not a candidate here
                    if (Kind.values().any { o -> o != k && (learned[o] == key || manualKeys[o] == key) }) continue
                    val s = stats[k]!!.getOrPut(key) { Stat() }
                    if (!chat) s.noChat++
                    if (inWindow(k, now)) {
                        s.callsIn++
                        val mn = momentNo[k.ordinal]
                        if (s.lastMoment == mn) continue // same moment, already counted as a hit
                        s.lastMoment = mn
                        s.hits++
                        dirty = true
                        // what the call carries: a send carries the text that was just sent
                        if (k == Kind.SEND && !channel && args != null) {
                            val t = lastSentText
                            if (!t.isNullOrEmpty() && args.any { it is String && it == t }) s.bonus += 3
                        }
                        crossCheck(k, key, channel)
                        if (s.hits == 2 && !s.reported) {
                            s.reported = true
                            event("candidate ${k.label} $key: ${evidence(s)} -> ${reason(k, key, s) ?: "eligible"}")
                        }
                        evaluate(k)
                    } else {
                        s.off++
                        dirty = true
                    }
                }
                if (dirty && now - lastSave > SAVE_EVERY_MS) save(now)
            }
        } catch (_: Throwable) {
            // the watcher must never affect Messenger
        }
    }

    private fun evidence(s: Stat) = "moments ${s.hits}, calls-in ${s.callsIn}, off ${s.off}, no-chat ${s.noChat}, bonus ${s.bonus}"

    /** Why a key may not be locked yet, or null if it is eligible. Same rules for every kind. */
    private fun reason(k: Kind, key: String, s: Stat): String? {
        if (s.hits < NEED_HITS) return "needs ${NEED_HITS} distinct moments"
        if (s.precision < MIN_PRECISION) return "most calls fall outside the window (${s.callsIn} in, ${s.off} out)"
        if (s.noChat * 3 > s.callsIn) return "fires with no chat open"
        if (Kind.values().any { o -> o != k && (learned[o] == key || manualKeys[o] == key) }) return "already used for another kind"
        // a send call must stay quiet while the user is only typing (calls in the send moment do not count)
        if (k == Kind.SEND && (typingTimeCalls[key] ?: 0) > 1) return "fires while typing (${typingTimeCalls[key]} calls)"
        val hints = hintBase[k].orEmpty()
        if (hints.isNotEmpty() && key !in hints) {
            val hintBest = hints.maxOfOrNull { stats[k]!![it]?.score ?: 0.0 } ?: 0.0
            if (!(s.hits >= 3 && s.precision >= 0.9 && s.score >= hintBest + MARGIN)) return "does not beat the hint clearly (needs 3 moments, 90% inside, ahead of the hint)"
        }
        return null
    }

    /** Bonus only: a door and a channel both firing in the same moment back each other up. */
    private fun crossCheck(k: Kind, key: String, channel: Boolean) {
        val i = k.ordinal
        val mine = if (channel) chansThisMoment[i] else doorsThisMoment[i]
        val other = if (channel) doorsThisMoment[i] else chansThisMoment[i]
        if (!mine.add(key)) return
        if (other.isEmpty()) return
        val map = stats[k]!!
        map[key]?.let { it.bonus += 1 }
        for (o in other) map[o]?.let { it.bonus += 1 }
    }

    private fun evaluate(k: Kind) {
        if (manualKeys.containsKey(k)) return
        val map = stats[k]!!
        val eligible = map.entries.filter { (key, s) -> reason(k, key, s) == null }.sortedByDescending { it.value.score }
        val best = eligible.firstOrNull() ?: return
        val second = eligible.getOrNull(1)
        if (second != null && best.value.score - second.value.score < MARGIN) {
            val why = "${k.label}: ${best.key} and ${second.key} are too close, staying on Learning"
            if (lastWhy[k] != why) { lastWhy[k] = why; event(why) }
            return
        }
        val cur = learned[k]
        if (cur == best.key) return
        if (cur != null) {
            val cs = map[cur]
            if (cs != null && best.value.score - cs.score < 2 * MARGIN) return // keep the old answer unless clearly beaten
        }
        learned[k] = best.key
        rebuildActive()
        save(System.currentTimeMillis())
        event("LEARNED ${k.label} = ${best.key}  (${evidence(best.value)})")
    }

    private fun save(now: Long) {
        try {
            lastSave = now; dirty = false
            val o = JSONObject()
            o.put("schema", SCHEMA)
            o.put("version", version)
            val lk = JSONObject()
            for ((k, v) in learned) lk.put(k.label, v)
            o.put("learned", lk)
            val st = JSONObject()
            for (k in Kind.values()) {
                val ko = JSONObject()
                stats[k]!!.entries.filter { it.value.hits > 0 }.sortedByDescending { it.value.score }.take(30).forEach { (key, s) ->
                    ko.put(key, org.json.JSONArray(listOf(s.hits, s.off, s.bonus, s.noChat, s.callsIn)))
                }
                st.put(k.label, ko)
            }
            o.put("stats", st)
            IdLearner.cfgPut("watcher", o.toString())
        } catch (e: Throwable) {
            Log.e(TAG, "save failed", e)
        }
    }

    /** Forget what was learned; the next launch starts again from the hints. */
    @Synchronized
    fun relearn() {
        ensure()
        learned.clear()
        for (m in stats.values) m.clear()
        rebuildActive()
        try { IdLearner.cfgPut("watcher", "") } catch (_: Throwable) {}
    }
}
