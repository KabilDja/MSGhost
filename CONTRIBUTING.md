# Contributing

## Bugs

Open an issue with the bug report template. The two things that make a report actionable:
the exact Messenger version and the MSGhost version, plus the LSPosed log zip for crashes
or broken features.

MSGhost's privacy features are fail-closed by design: if a fix makes behavior less
certain, the feature pauses instead of leaking. Keep that property.

## Code

Pull requests are welcome. Read `docs/messenger/maintenance.md` first - section 5 lists
hard-won constraints (most importantly: hook only `MailboxSDKJNI`, never mass-hook the
per-feature Mailbox*JNI classes).

## A note on upstream code

This repo is a rework of Messenger Z (see README credits and LICENSE). Upstream published
no license, so upstream-derived parts stay all-rights-reserved with their author. New
contributions are MIT (see LICENSE); by opening a PR you agree your contribution is
licensed that way.
