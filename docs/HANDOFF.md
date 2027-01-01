# WoW Note — handoff / current record

## Current record (2027-01-01)

- Version in this branch: **1.1.3 / versionCode 8**, branch
  `feature/reconstruct-v113`. Reconstructed from the shipped v1.1.2 APK
  (decompiled) on top of the v1.0.3 source in this repo.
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

Binary files (`libwowasr.so` x3, `gradle-wrapper.jar`) are stored
base64-encoded (`.b64.partNN` chunks) because the GitHub connector used to save this
source accepts UTF-8 text only. Decode first — the script verifies
SHA-256 of the restored bytes. Gradle also decodes the `.so` files
automatically on every build (`decodeNativeLibs` in
`app/build.gradle.kts`), so CI builds work without the script:

```sh
sh scripts/decode-binaries.sh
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
