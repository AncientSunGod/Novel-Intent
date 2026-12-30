# Changelog

All notable changes to **Novel Intent** are documented in this file.

## [3.9.2] — Build 58

### Branding, Release & Repository
- Replaced the repository emblem (`.github/brand/novel-intent-mark.svg`) to match the shipped **Sword Intent** adaptive Android launcher icon (obsidian-navy radial backdrop, faceted glacial-silver open book, luminous cyan-to-white diagonal beam).
- Updated [BRAND.md](BRAND.md) palette tokens and visual guidelines to reflect the shipped icon and Liquid Glass UI.
- Synced `package.json` version from `3.8.1` to `3.9.2` to match `app/build.gradle` (`versionCode 58`).
- Updated [README.md](README.md) and [README_RU.md](README_RU.md) with accurate features, package details, Android API 23–37 requirements, and the 57 active + 4 legacy fallback provider directory from `Apis.kt`.
- Updated `.github/workflows/android-build.yml` concurrency group and artifact names from `QuickNovel-*` to `NovelIntent-*`.
- Added `.github/workflows/android-release.yml` to build, optionally sign, checksum (`SHA256SUMS.txt`), and publish tagged GitHub Releases compatible with `InAppUpdater`.
- Added `.github/RELEASE_NOTES_v3.9.2.md` for GitHub Release publishing.

### Performance & Stability
- **In-App Updater safety (`InAppUpdater.kt`):** prevented installing corrupted/partial APKs after failed downloads, closed streams reliably in `finally`, removed stale temp files on failure, and increased download buffer size to 32 KB.
- **Navigation & Liquid Glass polish (`MainActivity.kt`, `KototoroBottomNav.kt`, `LiquidGlassLens.kt`):** fixed tab-switch relayout glitches, guarded pre-layout backdrop/lens bounds, explicitly reset `renderEffect`/`alpha` states, and cached `RenderEffect` instances to cut frame overhead.
- **Coroutine cancellation safety (`TTSHelper.kt`, `ReadActivityViewModel.kt`):** rethrew `CancellationException` cleanly to avoid swallowing cancellations during TTS playback and reader updates.
- **Rendering & scroll responsiveness:** reduced recompositions and per-frame allocations across `ResultScreen`, `DownloadScreen`, `HistoryScreen`, `UpdatesScreen`, `NeoNexusScreens`, `SettingScreen`, `TabSelection`, `ProviderIcon`, `SearchViews`, `NovelIntentLaunchSplash`, and `TextAdapter` (using `graphicsLayer` animations, remembered brushes/shapes/`ImageRequest`s, `LazyList` keys and `contentType`s, O(log N) `findInnerIndexForChar`, off-main-thread crash report reads, and hoisted regex/date formatters across providers and helpers).
- **Edge TTS optimizations:** pooled WebSockets, cached `MediaCodec` decoders, and non-blocking line progress persistence.
- **State & image pipeline:** avoided unnecessary empty `NetworkHeaders`, shared card blur transformations, and optimized logcat parsing with `ThreadLocal` `SimpleDateFormat`.

### Lineage
- **Novel Intent** is a modified fork of [QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel), licensed under GNU GPL v3.0. Earlier changes are tracked in the repository commit history.
