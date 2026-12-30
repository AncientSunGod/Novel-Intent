## Novel Intent v3.9.2 (Build 58)

**Every story, another path.** — A major polish, performance, and stability release aligned with the new **Sword Intent** identity and Liquid Glass UI.

### Highlights
- **Updated Brand & Launch Identity** — Synced the repository emblem, brand guide, and documentation with the shipped obsidian-navy, glacial-silver, and cyan **Sword Intent** launcher icon and animated launch splash.
- **Liquid Glass UI & 4 Navigation Bar Styles** — Choose between `pill`, `lens`, `combined`, and `classic` bottom navigation with API 31+ `RenderEffect` blur, API 33+ AGSL refraction, and smoother tab switching.
- **Edge TTS Optimizations** — Pooled WebSockets, cached `MediaCodec` audio decoders, voice catalog controls (speed, pitch, sentence gap), and non-blocking reading-progress persistence.
- **Deep Performance & Frame-Pacing Pass** — Reduced recompositions and GC churn across Library, NeoNexus, Search, Downloads, Updates, History, Result, Settings, Reader, and providers (remembered brushes/shapes, `graphicsLayer` fades/offsets, `LazyColumn`/`LazyRow` `contentType` & keys, off-main-thread crash log reads, O(log N) TTS char lookup, hoisted regexes and date formatters).
- **Critical Bug Fixes**
  - **In-App Updater:** Fixed a bug where failed/partial downloads could attempt to install a corrupted APK; added reliable stream cleanup, temp file deletion, and 32 KB streaming buffer.
  - **Bottom Nav & Liquid Glass:** Fixed pre-layout lens positioning, stale `renderEffect`/`alpha` resets, and tab-switch relayout glitches; added `RenderEffect` caching.
  - **Coroutines:** Properly rethrow `CancellationException` in `TTSHelper` and `ReadActivityViewModel`.
- **Provider & Extension Ecosystem** — 57 active built-in providers + 4 legacy fallback providers (resolvable for saved libraries), LNReader-compatible Rhino JS extension runtime, and single/bulk provider migration.

### Package Details
| Property | Value |
|---|---|
| **Version** | `3.9.2` (`versionCode 58`) |
| **Release Package ID** | `com.lagradost.quicknovel` |
| **Debug Package ID** | `com.lagradost.quicknovel.debug` (`-DEBUG`) |
| **Android Support** | Android 6.0+ (`minSdkVersion 23`, `targetSdkVersion 37`) |
| **In-App Updater Asset** | Attach a signed `.apk` (e.g., `NovelIntent-v3.9.2-release.apk`) so existing installs detect the update automatically |

### Verification & Install Notes
- Android requires release APKs to be signed before installation or in-place upgrades.
- Debug APKs (`com.lagradost.quicknovel.debug`) install side-by-side with release APKs (`com.lagradost.quicknovel`).
- Verify downloaded files against `SHA256SUMS.txt` when attached.

### License & Attribution
Novel Intent is an independently maintained fork of [QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel), distributed under **GNU GPL v3.0**. Full source code corresponding to this release is available in this repository tag (`v3.9.2`). See `LICENSE`, `NOTICE.md`, and `THIRD_PARTY_NOTICES.md`.
