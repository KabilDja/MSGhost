<p align="center">
  <img src="screenshots/icon.png" alt="MSGhost icon" width="128">
</p>

<h1 align="center">MSGhost</h1>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-green" alt="Platform: Android">
  <img src="https://img.shields.io/badge/Framework-LSPosed-blueviolet" alt="Framework: LSPosed">
  <img src="https://img.shields.io/badge/Language-Kotlin-purple" alt="Language: Kotlin">
</p>

**MSGhost** is a privacy module for the official Messenger app (`com.facebook.orca`).
It runs inside the live app through LSPosed: no repack, no re-signed Messenger, and you
never uninstall Messenger or lose your chats. It adds privacy features (hide the seen and
typing indicators, watch stories anonymously, recover unsent messages) with a native
dark settings UI built into Messenger.

<p align="center">
  <img src="screenshots/msghost-settings-1.png" alt="MSGhost settings, part 1" width="30%">
  <img src="screenshots/msghost-settings-2.png" alt="MSGhost settings, part 2" width="30%">
  <img src="screenshots/msghost-settings-3.png" alt="MSGhost settings, part 3" width="30%">
</p>

---

## ⚡ Features

*   **👻 No Seen** — read messages without sending the read receipt.
*   **⌨️ No Typing** — hide the "…" typing indicator while you write.
*   **↩️ Clear Banner When You Reply** — sending a message clears that chat's unread banner. Only that chat, only right after you send.
*   **🕶️ No Story Seen** — watch stories without appearing in the viewer list.
*   **⬇️ Story Download** — a button in the story viewer saves the story to Downloads.
*   **⏸️ Stop Story Auto-Swipe** — stay on each story until you tap to move on.
*   **🌙 Appear Offline** — stop showing "Active now" while still seeing who else is active (off by default).
*   **🔗 Remove Link Tracking** — links open without Facebook's redirect wrapper or `fbclid`/`utm_*` tags.
*   **🗑️ Unsent Message Logger** — keep a copy of messages that were sent then removed, shown with a small red "deleted" tag.
*   **🧪 Spoof Version** — report a very high app version (handy when Meta blocks an old build).
*   **🤖 Auto-learn** — a watcher works out Messenger's internal seen, typing and reply signals by itself, so most Messenger updates need no module update. Built-in ids are used until it has learned.
*   **🛠️ Debug Console** — an in-app overlay that shows Messenger's internal signals live.
*   **🎨 Native UI** — dark settings built into Messenger, opened by long-pressing the **Messenger** title.

---

## 📋 Requirements

*   The **official Messenger** app, installed normally.
*   An LSPosed framework with the modern Xposed API (**API 101+**, e.g. Vector 2.1 or newer) on a rooted device.
*   Tested on Messenger **589**. Newer versions usually work: MSGhost learns the changed ids itself, and a manual override is built in.

---

## 📥 Installation

1.  If you have an older MSGhost module installed, uninstall it first. The app id is now `io.github.kabildja.msghost`. Messenger and its data are not affected.
2.  Download the latest **`MSGhost.apk`** from [Releases](../../releases).
3.  Install it like any APK. Messenger stays installed and untouched.
4.  Open **LSPosed → Modules**, enable **MSGhost**, and scope it to **Messenger** — it is the only app listed.
5.  Force-stop Messenger, or reboot.
6.  Open Messenger and **long-press the large "Messenger" title** at the top-left to open MSGhost settings.

---

## 🔄 After a Messenger update

Meta reshuffles its internal command ids between versions. MSGhost handles this itself:

*   The watcher follows Messenger's internal signals and learns the new seen, typing and reply ids on its own. Settings shows whether each one is **Learned** or **Manual**.
*   You can enter an id or a `/channel` by hand under **Command ids**. A manual value always wins.
*   The **Debug Console** shows the live signal stream for troubleshooting.

---

## 🧠 How it works

MSGhost hooks Messenger's native messaging bridge, `com.facebook.sdk.mca.MailboxSDKJNI`,
which routes operations through `dispatch…` methods like `dispatchVOOOOO(int commandId, …)`.

*   **No Seen / No Typing / Clear-on-reply** match a specific `(method, commandId)` or `/channel` and drop or hold the call.
*   **No Story Seen** uses [DexKit](https://github.com/LuckyPray/DexKit) at startup to find Messenger's obfuscated "mark story read" handlers, so it survives updates without edits.
*   The UI is built in pure Kotlin and attached by hooking `View.setContentDescription`.

---

## 🤝 Credits

*   [Messenger Z](https://github.com/hyowonbernabe/Messenger-Z) by Hyowon Bernabe — MSGhost is a rework of it
*   [MessengerPro](https://github.com/Mino260806/MessengerPro) by Mino260806 — reference and inspiration
*   Runs on [LSPosed](https://github.com/LSPosed/LSPosed), built with [DexKit](https://github.com/LuckyPray/DexKit)

---

## ⚠️ Disclaimer

For educational and research purposes only. Not affiliated with, endorsed by, or connected
to Meta Platforms, Inc. Using modifications with Messenger may violate Meta's terms of
service. Use at your own risk.
