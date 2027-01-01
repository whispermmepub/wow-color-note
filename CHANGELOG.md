# Changelog

## 1.1.3 (versionCode 8) — in owner device test, not yet released

Source reconstruction of the shipped 1.1.2 build, whose source was never
saved to GitHub. Behaviour is intended to match 1.1.2 exactly; database
schema stays at version 2 so existing notes open untouched.

- Voice dictation restored to source: TinyASR engine (`libwowasr.so` reused
  from the 1.1.2 APK), Myanmar/English models downloaded once from
  HuggingFace with SHA-256 verification and resume, then fully offline.
- Myanmar and English voice commands (ပုဒ်မချ, ဖျက်လိုက်, နောက်တစ်ကြောင်း,
  comma, full stop, enter, delete, …) with polite-suffix handling.
- Settings: Voice dictation section (language, per-language model
  download/delete, voice-command help) and Open-source licenses.
- Project hygiene: Gradle wrapper, release signing from environment or
  untracked `keystore.properties`, unit tests for voice logic, GPL-3.0
  `LICENSE` + `THIRD_PARTY_NOTICES.md`, CI no longer commits APKs to `dist/`.

## 1.1.2 (versionCode 7) — 2026-12-28, APK only

- TinyASR voice dictation (Myanmar + English), model download, voice
  commands, license page. Source was not saved; recovered in 1.1.3.

## 1.1.1 / 1.1.0 (versionCode 6 / 5) — 2026-12-27, APK only

- First TinyASR voice dictation builds.

## 1.0.3 (versionCode 4)

- Last release with source in this repository before reconstruction:
  ColorNote-style notes, Myanmar calendar, custom fonts, PIN lock,
  reminders, JSON backup/restore.
