# WoW Note — handoff / current record

## Current record (2027-01-02)

- Version: **1.1.7 / versionCode 12** — rescue release. Code is identical
  to 1.1.4 (mixed Myanmar+English dictation, owner device-tested) with
  only the version bumped. Owner confirmed 2027-01-02 it opens fine and
  approved saving this known-good state to GitHub.
- 1.1.5 (batch voice re-decode on stop, no live preview, WoW Reader
  themes, card/dialog UI redesign) and the 1.1.6 hotfix would not open
  on the owner's device; cause unproven (no logcat/screenshot). Top
  suspects: theme startup code and card binding with real note data.
  Re-add stepwise later, owner-testing each step: batch voice first,
  then themes palette/picker, then sheets/cards. Nara read-aloud is
  deferred by owner decision. Never push file-by-file through the
  connector (122 approval prompts on 2027-01-01) — batched snapshot
  push only, binaries stay as existing base64 chunks.
- 1.1.3 (versionCode 8) reconstructed the shipped v1.1.2 voice source
  from its APK (decompiled) on top of the v1.0.3 source in this repo.
- Package `com.whispermmepub.wowcolornote`, minSdk 26, targetSdk 35,
  database `wow_note.db` **version 2** (unchanged — update-install safe).
- Voice: Telegram TinyASR (`libwowasr.so`, 3 ABIs, reused binary) + Silero
  VAD. Models download once from HuggingFace `TelegramMessenger/TinyASR`
  into `files/voice-models/`, SHA-256 pinned, then offline. Audio never
  leaves the device. GPL-3.0-or-later (see `LICENSE`,
  `THIRD_PARTY_NOTICES.md`).
- Signing: release key is the owner's production key (cert SHA-256 starts
  `d255f7d4`). Credentials come from environment variables
  `WOW_RELEASE_STORE_FILE/_STORE_PASSWORD/_KEY_ALIAS/_KEY_PASSWORD` or an
  untracked `keystore.properties`. **Never commit signing material.**
  The `dist/` v1.0.3 APK is debug-signed and cannot update over v1.1.2+.
- Workflow: owner device-test gate first (signed APK, install over the
  existing app, **never uninstall / clear data** — notes DB and downloaded
  voice models must survive). GitHub push/merge only after owner approval.
  Owner uploads to Play personally if/when decided; no Play listing yet.

## Build

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease   # signed when signing env is present
```

JDK 17+. CI (`.github/workflows/android.yml`) builds debug + runs unit
tests and uploads the APK as a workflow artifact; it no longer commits
APKs into `dist/`.

## Roadmap (owner-approved direction, staged)

1. Phase 1 (this branch): source reconstruction + signed 1.1.3 test APK.
2. Phase 2: voice upgrade — MBoard-style presentation (live preview,
   VAD endpoint tuning, chunked long dictation, undo, cursor-safe insert)
   and TinyASR accuracy levers (context/hotwords, threads, Myanmar
   post-processing), measured with same-sentence tests.
3. Phase 3: WoW Reader theme family (White, Black, Navy Premium, Custom,
   System, Blurred Glass, Rose Glass) via a palette mirroring Reader's
   `AppThemePalette` token names/theme IDs.
4. Phase 4: WoW Reader connection foundation (note UUID/source fields,
   deep-link/share contract, common backup envelope).

## Known risks carried from the 2027-01-01 audit

- PIN lock is weak (Settings change/clear does not ask the old PIN,
  empty-PIN edge, plaintext storage). Fix when touching Security code.
- Reminders: POST_NOTIFICATIONS handling and reboot rescheduling need work.
- No trash/undo; restore is replace-all without a pre-restore backup and
  excludes fonts/PIN/settings.
