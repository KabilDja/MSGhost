# Hook ID Log

Tracking the MSYS command ids each feature depends on, per Messenger version. Goal: log
enough versions to see whether the ids follow a predictable pattern (so a future update can
be anticipated instead of reverse-engineered each time).

**How to capture a value:** see `maintenance.md` §3 — open the in-app **Debug Console**,
perform the action, read the `id=` for the matching method. Append a row here every time you
verify a value on a new version.

---

## No Seen — `MailboxSDKJNI.dispatchVOOOO` (n=5), `dispatchVOOOOO` (n=6) from v582

| Messenger version | versionCode | command id | verified | date | notes |
|---|---|---|---|---|---|
| v82 (legacy base) | — | 81 | yes | — | original |
| 562.0.0.53.83 | 342412030 | 83 | yes | 2026-06-06 | found via Debug Console |
| 576.0.0.47.92 | 345212743 | ? | **not captured** | 2026-09-01 | shipped with 83 (likely broken); another mod reports 84 for 576, unverified here |
| 582.0.0.61.92 | 346415776 | 88 | yes | 2026-10-13 | **method changed** to `dispatchVOOOOO` (one more arg). Captured via logcat probe; a second account saw "Sent", not "Seen" (E2EE chat) |
| 587.0.0.54.96 | 347415355 | 88 | yes | 2026-11-16 | unchanged since v582; seen blocked, browser showed "Sent" (E2EE chat) |
| 588.1.0.66.98 | ? | 92 | captured | 2026-11-30 | `dispatchVOOOOO` n=6 during read events (Debug Console); same method as 587; not yet confirmed that seen is blocked |
| 589.0.0.118.98 | ? | 92 | yes | 2026-12-05 | `dispatchVOOOOO`; seen blocked, confirmed from a second phone |

## No Typing — `MailboxSDKJNI.dispatchVOOOZ` (n=5)

| Messenger version | versionCode | command id | verified | date | notes |
|---|---|---|---|---|---|
| v82 (legacy base) | — | 88 | assumed | — | from original code |
| 562.0.0.53.83 | 342412030 | 90 | pending | 2026-06-06 | captured as `dispatchVOOOZ id=90`; confirm typing is blocked |
| 576.0.0.47.92 | 345212743 | ? | **not captured** | 2026-09-01 | shipped with 90 (likely broken); another mod reports 91 for 576, unverified here |
| 582.0.0.61.92 | 346415776 | 96 | yes | 2026-10-13 | same method; a second account saw no typing bubble while blocked (shown when unblocked) |
| 587.0.0.54.96 | 347415355 | 96 | yes | 2026-11-16 | unchanged since v582; no typing bubble while blocked |
| 588.1.0.66.98 | ? | 100 | captured | 2026-11-30 | `dispatchVOOOZ` n=5 during typing events (Debug Console); not yet confirmed that typing is blocked |
| 589.0.0.118.98 | ? | 100 | yes | 2026-12-05 | `dispatchVOOOZ`; typing blocked, confirmed from a second phone |


## Clear on reply: `MailboxSDKJNI.dispatchVOOOOOOO` (send)
| Messenger version | command id | verified | date | notes |
|---|---|---|---|---|
| 589.0.0.118.98 | 82 | yes | 2026-12-05 | reply clears the unread banner for that chat |

---

## No Story Seen — DexKit lookup, no id

| Messenger version | handlers found | verified | date | notes |
|---|---|---|---|---|
| 582.0.0.61.92 | `KMI.C3m` (MSYS), `MSB.C3m` (GraphQL `MontageMarkSeenMutation`) | yes | 2026-10-13 | viewed the maintainer's own story from a second test account: not in the viewer list, ring stayed blue. Only `KMI` fired. |

## Observations / pattern notes

- From v82 → v562, **both** ids shifted by **+2** (seen 81→83, typing 88→90). Consistent
  with Meta inserting/reordering 2 MSYS procedures ahead of both. This is a hint, not a law
  — ids are generated procedure indices, so the shift can differ between versions and
  between procedures. More data points needed before trusting any formula.
- The `dispatch…` **method names are mostly stable** (signature-encoded); usually only the ids
  move. v582 broke this for seen: `dispatchVOOOO` → `dispatchVOOOOO` (an argument was added).
  When the old id never appears, look for the same id range on a sibling method.
- v562 → v582: seen 83 → 88 (+5), typing 90 → 96 (+6). Deltas differ, so one id does not
  reliably predict the other.
- Since ~v576 most MSYS traffic goes through ~240 per-feature `Mailbox*JNI` classes
  (`MailboxTypingIndicatorJNI`, `MailboxTamJNI`, ...). Seen/typing are still on
  `MailboxSDKJNI`. The logcat probe (`setprop log.tag.MSGhost-Probe VERBOSE`) hooks all of
  them and prefixes the class, e.g. `Tam.dispatchCqlOJO id=60`.
- Working hypothesis to test as we log more: ids in the same "neighborhood" tend to shift
  by the same delta within a single version bump. If that holds, finding one id (e.g. seen)
  lets us predict the delta for the other.

## Unidentified signals seen on v562 (for reference)

Captured while using the app; not yet mapped to a feature. Logged in case they become
useful (e.g. read-elsewhere, delivery receipts):

| method | id | n | context when seen |
|---|---|---|---|
| dispatchVO | 23 | 2 | reading a message |
| dispatchVOOOOO | 64 | 7 | reading a message |

---

## Adding a row

When a new Messenger version ships:
1. Build + install (see `maintenance.md` §3.1).
2. Debug Console → Clear → do the action → read the `id`.
3. Add a row to the matching table above with version, versionCode, id, date.
4. Add a row to the tables above.

## Automatic id learning (v0.1.5+)

The watcher (`core/Watcher.kt`) learns the seen, typing and reply ids itself and writes them, with the Messenger version, to `msghost_ids.json` in Messenger's files dir. Built-in ids are used until it has learned. Manual override: Settings > Command ids, or `manual_seen` / `manual_typing` / `manual_send` in the file.
