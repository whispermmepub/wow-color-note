# Changelog

## 1.1.7 (versionCode 12) — rescue release, owner-confirmed working

- Identical code to 1.1.4 with only the version bumped. The 1.1.5
  (batch voice + themes/UI) and 1.1.6 (hotfix) builds would not open on
  the owner's device (cause unproven, no logcat); this rescue build
  restored the known-good 1.1.4 code so the app and notes are usable
  again. Owner confirmed 2027-01-02 that it opens fine.
- 1.1.5 features will be re-added stepwise later (batch voice first,
  then themes), owner device-testing each step. Nara read-aloud is
  deferred by owner decision.

## 1.1.4 (versionCode 9) — owner device-tested, shipped as 1.1.7 rescue

- Mixed Myanmar + English dictation is the new default: both TinyASR models
  hear the same audio and the real-language phrase is picked per segment,
  so both languages can be spoken in one session without switching.
  Myanmar-only and English-only remain as options (mic long-press /
  Settings). Mixed mode uses one inference thread per model (same total
  as before) for low-end phones.
- Live preview: interim words show underlined on a tinted background in
  the note while speaking, then the final phrase replaces them.
- Pause spacing: phrases are joined with a single space; no space before
  ၊/။ or English punctuation; sensible spacing at language boundaries.
  Long pauses still insert one space, never an unwanted newline.
- Voice bar shows elapsed time and a live level meter; ↩ undoes the last
  dictated phrase; mic long-press while dictating cancels the session;
  dictation auto-finishes after 20 s of silence; each phrase autosaves.
- Removed the "Voice commands" help dialog and its Settings row (the
  commands themselves still work in both languages).
- Recognition context now uses the note title plus the text before the
  cursor; microphone permission rationale is in Burmese and English.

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
