# Third-party notices

WoW Note is free software under the GNU General Public License v3.0 or later
(see `LICENSE`). Source code: https://github.com/whispermmepub/wow-color-note

## TinyASR (Telegram)

Voice dictation uses TinyASR by Telegram, licensed under GPL-3.0-or-later.
The native engine ships as prebuilt `libwowasr.so` (arm64-v8a, armeabi-v7a,
x86_64) in `app/src/main/jniLibs/`, recovered from the owner's own v1.1.2
release APK; corresponding upstream source:
https://github.com/dkaraush/tinyasr and
https://huggingface.co/TelegramMessenger/TinyASR

Voice models are downloaded by the app at first use from HuggingFace
(TelegramMessenger/TinyASR), SHA-256 verified, and kept on device; they are
not redistributed in the APK. Models were trained primarily on YODAS v3
(ESPnet), CC BY 3.0.

## Silero VAD

Voice activity detection uses Silero VAD, MIT License.
https://github.com/snakers4/silero-vad

## Myanmar Calendar

Calendar data uses `com.github.chanmratekoko:myanmar-calendar` (JitPack).

## AndroidX

AndroidX Activity, AppCompat and RecyclerView, Apache License 2.0.
