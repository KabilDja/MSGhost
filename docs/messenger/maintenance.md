# MSGhost — Maintenance Guide

How MSGhost works internally and how to fix it when a new Messenger release breaks the
hooks. If you forked this repo, or you are picking up a broken build months
later, start here.

---

## 1. What MSGhost is

A **standalone LSPosed module** for the official Messenger app (`com.facebook.orca`).
It runs inside the live, unmodified Messenger app through LSPosed: Messenger is never
repacked or re-signed, and uninstalling/updating the module never touches Messenger data.

- Module code: `app/src/main/java/com/msghost/`
- Entry point: `core/MSGhost.kt` (`XposedModule`, modern libxposed API 101+) → guards on the
  Messenger package, then `ContextInjector`, `FeatureManager`, `MenuInjector`.
- Module package id and Kotlin namespace: `com.msghost`.
- The scope is fixed to Messenger (`META-INF/xposed/scope.list` + `staticScope=true`), so the
  manager lists Messenger only and the daemon refuses any other target.
- UI is generated programmatically (no XML layouts) to avoid `Resources$NotFoundException`
  inside the host app. Settings open by **long-pressing the "Messenger" title**
  (`core/MenuInjector.kt`).
- Settings and learned data are stored under **Messenger's** app data via the injected
  context, so they survive module reinstalls. They are lost if Messenger itself is
  uninstalled — never do that as a troubleshooting step.

---

## 2. Why it breaks on Messenger updates

Messenger talks to its native messaging engine (MSYS) through
`com.facebook.sdk.mca.MailboxSDKJNI`, which exposes ~60 `dispatch…` methods. Each call
starts with an integer **command id**; features work by matching `(method, commandId)`
and dropping or holding the call. Meta renumbers the ids between versions, which is the
usual way a feature breaks.

The full per-version id log and pattern notes live in [`hook-ids.md`](hook-ids.md).

### Auto-learn (v0.1.5+)

On a Messenger version with no confirmed ids, the module learns the seen/typing ids by
itself (see `core/IdLearner.kt`): a thread-scoped `dispatchVOOOOO` shortly after message
text is read is a seen candidate; a `dispatchVOOOZ` shortly after the composer text
changes is a typing candidate. Two sightings as the unique top candidate locks the id;
it is written to `msghost_ids.json` with the Messenger version. **Fail-closed:** while an
id is unconfirmed, candidates stay blocked. Manual override: Settings → Command ids.
Exactly confirmed builds (see `EXACT` in `IdLearner.kt`) skip learning.

---

## 3. Capturing ids by hand

1. Install the build, enable it in LSPosed (scope: Messenger), force-stop Messenger.
2. Open Messenger → long-press the title → **Debug Console** → Clear.
3. Perform the action (read a message / type / watch a story).
4. Read the `id=` for the matching method, add a row to `hook-ids.md`, and if the id
   belongs in the confirmed set, add it to `EXACT` in `IdLearner.kt`.

Headless alternative: `adb shell setprop log.tag.MSGhost-Probe VERBOSE` before launch
makes DispatchProbe log every dispatch (all `Mailbox*JNI` classes, class-prefixed) to
logcat. This mode is for short capture sessions only — see §5 for why.

---

## 4. Building and shipping

```bash
./gradlew :messenger:assembleRelease
```

Prerequisites: JDK 21, Android SDK. Releases are built and signed by GitHub Actions
(`.github/workflows/module-apk.yml`): pushing a `vX.Y.Z` tag builds versionName X.Y.Z with
versionCode X*100+Y*10+Z (v1.0.0 = 100), so the tag is the single source of truth for the
version. Builds before v1.0.0 used higher codes (1120x), so updating from a pre-1.0.0 test
build means uninstalling and reinstalling the module once (Messenger untouched).
Manual dispatch builds a test build with the `gradle.properties` version; test builds ship as
**pre-releases** with the APK's SHA-256 in the notes. UI changes are previewed by `ui-preview.yml`, which renders the settings sheet
in a JVM test and uploads the PNGs — check those renders before shipping visual changes.

---

## 5. Hard-won lessons (read before touching hooks)

- **Never mass-hook the per-feature `Mailbox*JNI` classes.** Since ~v576 Messenger
  splits dispatch across ~240 such classes whose JNI bindings register lazily when each
  native library loads. v0.1.5 hooked all 1438 dispatch methods across them at startup;
  hooking before registration left native methods unbound, and the first real call
  aborted the process (`UnsatisfiedLinkError` on `MailboxCatchUpJNI.dispatchCqlOIJJO`
  → SIGABRT, seconds after launch, 2026-11-30). Hook **only `MailboxSDKJNI`** — the
  surface DispatchProbe and the seen/typing hooks have used safely since v0.1.4.
  DispatchProbe's all-classes logcat mode (§3) is the sole exception, for short
  diagnostic sessions.
- **Fail closed.** When a signal is uncertain, block/hold rather than leak. A privacy
  feature that fails open is worse than one that pauses.
- **Don't hook what you can correlate.** Clear-on-reply (`core/ReplyClear.kt`) never
  hooks a send path directly; it learns which dispatch correlates with the composer
  clearing and lets exactly one seen through for that thread.
- **No Messenger reinstalls, no downgrades.** Module updates install over; Messenger
  itself is never touched. Android refuses module downgrades — uninstall the module app
  only (Messenger data and module settings survive).
- **Modern libxposed format only (since v0.2.0).** The module declares itself through
  `META-INF/xposed/` (`java_init.list`, `scope.list` = `com.facebook.orca`,
  `module.prop` with `minApiVersion=101`, `targetApiVersion=102`, `staticScope=true`).
  staticScope is what locks the manager's scope screen to Messenger and lets the daemon
  refuse any other target. Feature code still calls the classic `de.robv.android.xposed`
  API, but those classes are our own shims (`app/src/main/java/de/robv/`) translating
  onto `XposedInterface.hook(...).intercept(...)`: before = run before `chain.proceed`,
  `setResult` (even null) skips the original, after runs always. The entry is
  `core/MSGhost.kt : XposedModule` (`onPackageReady` ≈ legacy `handleLoadPackage`:
  final classloader, before Application creation). Old frameworks (pre-API 101) are not
  supported; Vector 2.1+ is the target.

---

## 6. Repo layout

| Folder | What |
|---|---|
| `app/` | MSGhost module (Gradle project `:messenger`) |
| `shared/` | Shared code: settings UI kit, restart/cache tools |
| `docs/messenger/` | This guide, the hook-id log |
| `.github/workflows/` | `module-apk.yml` (build/sign), `ui-preview.yml` (UI renders) |
