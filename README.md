<!-- DRAFT for Kabil's review before the public flip. Not final. -->

# MSGhost

![Platform](https://img.shields.io/badge/Platform-Android-green) ![Framework](https://img.shields.io/badge/Framework-LSPosed-blueviolet) ![Language](https://img.shields.io/badge/Language-Kotlin-purple)

**MSGhost** is a privacy module for the official Messenger app (`com.facebook.orca`).
It runs inside the live app through LSPosed: no repack, no re-signed Messenger, and you
never uninstall Messenger or lose your chats. It adds privacy features (hide the seen and
typing indicators, watch stories anonymously, recover unsent messages) with a native
dark settings UI built into Messenger.

<p align="center">
  <img src="screenshots/msghost-settings.png" alt="MSGhost settings" width="30%">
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
*   **🎯 Per-chat ghost mode** — apply seen/typing/story hiding to everyone, everyone except chosen chats, or only chosen chats.
*   **🗑️ Unsent Message Logger** — keep a copy of messages that were sent then removed.
*   **🧪 Spoof Version** — report a very high app version (handy when Meta blocks an old build).
*   **🤖 Auto-learn** — detects Messenger's internal command ids by itself after a Messenger update, no module update needed. Fails closed: while it is learning, nothing new leaks.
*   **🛠️ Debug Console** — an in-app overlay that shows Messenger's internal signals live.
*   **🎨 Native UI** — dark settings built into Messenger, opened by long-pressing the **Messenger** title.

---

## 📋 Requirements

*   The **official Messenger** app, installed normally.
*   **LSPosed** (or another Xposed framework) on a rooted device.
*   Developed and tested against Messenger **588.1.0.66.98**. Newer versions usually work: MSGhost learns the changed ids itself, and manual override is built in.

---

## 📥 Installation

1.  Download the latest **`MessengerZ-module.apk`** from [Releases](../../releases).
2.  Install it like any APK. Messenger stays installed and untouched.
3.  Open **LSPosed → Modules**, enable **MSGhost**. Messenger is the recommended (and only) scope.
4.  Force-stop Messenger, or reboot.
5.  Open Messenger and **long-press the large "Messenger" title** at the top-left to open MSGhost settings.

> Test builds ship as pre-releases and are not device-verified. Each release lists the SHA-256 of the APK so you can check your download.

---

## 🔄 After a Messenger update

Meta reshuffles its internal command ids between versions. MSGhost handles this itself:

*   On the first launch after an update it watches Messenger's signals and learns the new
    seen/typing ids automatically (a "Learning" state shows in settings).
*   If auto-learn can't pin an id down, the feature stays blocked rather than leaking,
    and you can enter ids by hand under **Command ids** in settings.
*   The **Debug Console** shows the live signal stream for troubleshooting.

---

## 🧠 How it works

MSGhost hooks Messenger's native messaging bridge, `com.facebook.sdk.mca.MailboxSDKJNI`,
which routes operations through `dispatch…` methods like `dispatchVOOOOO(int commandId, …)`.

*   **No Seen / No Typing / Clear-on-reply** match a specific `(method, commandId)` and drop or hold the call.
*   **No Story Seen** uses [DexKit](https://github.com/LuckyPray/DexKit) at startup to find Messenger's obfuscated "mark story read" handlers, so it survives updates without edits.
*   The UI is built in pure Kotlin and attached by hooking `View.setContentDescription`.

---

## 🛠️ Building from source

```bash
./gradlew :messenger:assembleRelease
```

**Prerequisites:** JDK 21 and the Android SDK. Releases are built and signed by GitHub
Actions (`.github/workflows/module-apk.yml`).

---

## 📦 Repo layout

| Folder | What |
|---|---|
| `app/` | MSGhost module (Gradle project `:messenger`) |
| `shared/` | Shared code: settings UI kit, restart/cache tools |
| `docs/messenger/` | Maintenance guides and the hook-id log |

---

## 🤝 Credits

*   **Creator:** [Hyowon Bernabe](https://github.com/hyowonbernabe)
*   **Reference/Inspiration:** [MessengerPro by Mino260806](https://github.com/Mino260806/MessengerPro)
*   **Tools:** [LSPatch (JingMatrix)](https://github.com/JingMatrix/LSPatch), [DexKit](https://github.com/LuckyPray/DexKit), [APKEditor](https://github.com/REAndroid/APKEditor), [uber-apk-signer](https://github.com/patrickfav/uber-apk-signer)

---

## ⚠️ Disclaimer

For educational and research purposes only. Not affiliated with, endorsed by, or connected
to Meta Platforms, Inc. Using modifications with Messenger may violate Meta's terms of
service. Use at your own risk.

---

## Credits and license

This project is a rework of **Messenger Z** by Hyowon Bernabe (<https://github.com/hyowonbernabe/Messenger-Z>).
It keeps the upstream hook approach and parts of its code, and adds a standalone LSPosed module build,
automatic detection of Messenger's internal ids, clear-on-reply, a new settings UI and other changes.

At the time of this fork the upstream repository published no license file and no copyright headers,
so there is no upstream license text to carry over. All rights in the upstream code stay with its author.
If upstream adds a license, it applies to the upstream parts and will be added here.
