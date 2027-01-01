# WoW Note

A speed-first offline Android note app inspired by the simplicity of
ColorNote, with Myanmar calendar support, custom fonts, fast edit/preview,
note colors, local SQLite storage and on-device voice dictation
(Myanmar + English, Telegram TinyASR — models download once, then offline;
your voice is never uploaded).

## Design goals
- Instant startup and note opening
- Unlimited local notes (device-storage limited)
- Lightweight native Android Views (no Compose runtime)
- Reliable Edit / Preview for very long notes
- Myanmar calendar data
- Import and use custom TTF/OTF fonts
- Premium theme family shared with other WoW apps

## Build
JDK 17+:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Release signing reads `WOW_RELEASE_STORE_FILE`, `WOW_RELEASE_STORE_PASSWORD`,
`WOW_RELEASE_KEY_ALIAS`, `WOW_RELEASE_KEY_PASSWORD` from the environment (or
an untracked `keystore.properties`). See `docs/HANDOFF.md` for the current
record, workflow and roadmap, and `CHANGELOG.md` for release history.

## License
GPL-3.0-or-later (see `LICENSE`). Third-party components are listed in
`THIRD_PARTY_NOTICES.md`.
