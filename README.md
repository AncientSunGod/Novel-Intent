# Novel Intent

<p align="center">
  <img src=".github/brand/novel-intent-mark.svg" width="144" alt="Novel Intent — faceted glacial-silver open book crossed by a luminous cyan Sword Intent beam"/>
</p>

<p align="center">
  <strong>Every story, another path.</strong>
  <br/>
  A reader-first Android library for discovering, downloading, listening to, and reading novels.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-v3.9.2%20(build%2058)-6CD1FF?style=flat-square&labelColor=0A0F1A" alt="Version v3.9.2 (build 58)"/>
  <img src="https://img.shields.io/badge/Android-6.0%2B%20(API%2023%E2%80%9337)-B7C9DF?style=flat-square&labelColor=0A0F1A" alt="Android 6.0+ (API 23–37)"/>
  <img src="https://img.shields.io/badge/license-GPL--3.0-3B82F6?style=flat-square&labelColor=0A0F1A" alt="GNU GPL v3 License"/>
</p>

<p align="center">
  <a href="https://github.com/AncientSunGod/Novel-Intent/releases">Releases</a>
  ·
  <a href="CHANGELOG.md">Changelog</a>
  ·
  <a href="BRAND.md">Brand Guide</a>
  ·
  <a href="https://github.com/AncientSunGod/Novel-Intent/issues">Issues</a>
  ·
  <a href="https://github.com/LagradOst/QuickNovel">Upstream QuickNovel</a>
  ·
  <a href="README_RU.md">Русский</a>
</p>

---

## About Novel Intent

**Novel Intent** is an independently maintained, modified fork of [QuickNovel](https://github.com/LagradOst/QuickNovel), an open-source Android application for finding, downloading, and reading novels and EPUB files. This fork is maintained by [AncientSunGod](https://github.com/AncientSunGod) and is not an official QuickNovel release.

Its visual identity pairs deep obsidian-navy surfaces and glacial silver geometry with a luminous cyan **Sword Intent** mark—representing clarity, focus, and momentum through every story. See [BRAND.md](BRAND.md) for the updated emblem, colour palette, and interface guidelines.

> **Project status:** Novel Intent is actively evolving. Third-party provider compatibility and site availability can change outside the app's control. Check the latest release notes and issue tracker for build-specific details.

## Key Features

- **Liquid Glass UI & Navigation** — modern Jetpack Compose interface with four selectable bottom navigation bar styles (`pill`, `lens`, `combined`, and `classic`), hardware-accelerated API 31+ `RenderEffect` blur, API 33+ AGSL refraction, graceful fallbacks on older Android versions, and an animated **Sword Intent** launch splash.
- **Edge TTS & Android TTS** — listen to chapters with pooled Edge TTS WebSockets, cached `MediaCodec` audio decoding, full voice catalog selection, speed/pitch/sentence-gap controls, background media session playback, and saved line progress.
- **NeoNexus Library & Category Packs** — organize novels with curated category packs, reading states, continue-reading tracking, history, and offline downloads.
- **Update Center** — background WorkManager chapter checks, unread badges, and sorting/filtering to keep up with ongoing series.
- **LNReader-Compatible JS Extensions** — install and run JavaScript provider plugins via an instruction-budgeted Rhino runtime with a built-in compatibility scanner.
- **Provider Migration** — migrate individual novels or bulk-migrate saved entries between sources when a site changes domain or goes offline.
- **Full-Featured Reader** — custom fonts, themes, adjustable layout/margins, bionic reading, text replacements, dictionary lookup, offline ML Kit & Google Translate integration, and EPUB/PDF reading and export.
- **Backups & In-App Updates** — local backups, Telegram bot backup/restore, and an in-app updater that checks GitHub Releases (`AncientSunGod/Novel-Intent/releases/latest`) for newer `.apk` builds.

## Package & Build Information

| Field | Value |
|---|---|
| **Current version** | `v3.9.2` (`versionCode 58`) |
| **Release package ID** | `com.lagradost.quicknovel` |
| **Debug package ID** | `com.lagradost.quicknovel.debug` (`-DEBUG` suffix) |
| **Minimum Android** | Android 6.0 (`minSdkVersion 23`) |
| **Target / Compile SDK** | Android API `37` (`compileSdkVersion 'android-37.0'`) |
| **Java / JVM target** | Java `11` bytecode (CI builds with JDK `17`) |
| **License** | GNU GPL v3.0 |

## Download & Releases

Get builds from **[GitHub Releases](https://github.com/AncientSunGod/Novel-Intent/releases)**.

- The built-in in-app updater checks `releases/latest` (ignoring drafts) and selects the first `.apk` asset matching a semantic version tag (e.g., `v3.9.2`).
- Debug builds use package ID `com.lagradost.quicknovel.debug` and can be installed side-by-side with release builds (`com.lagradost.quicknovel`).
- Release builds must be signed before Android will allow installation or upgrades. Verify published downloads against `SHA256SUMS.txt` when attached.
- Every distributed APK must correspond to the exact source revision used to build it; do not assume `main` matches an older binary.

See [CHANGELOG.md](CHANGELOG.md) and [.github/RELEASE_NOTES_v3.9.2.md](.github/RELEASE_NOTES_v3.9.2.md) for full details of `v3.9.2` (build `58`).

## Screenshots

> **Note:** The images currently in `.github/` are older application captures and may show earlier interface styling until replaced with fresh screenshots of `v3.9.2`.

<p align="center">
  <img src=".github/home.jpg" height="360" alt="Application home screen"/>
  <img src=".github/search.jpg" height="360" alt="Novel search screen"/>
  <img src=".github/downloads.jpg" height="360" alt="Downloads screen"/>
</p>
<p align="center">
  <img src=".github/result.jpg" height="360" alt="Novel details screen"/>
  <img src=".github/reader.jpg" height="360" alt="Novel reading screen"/>
</p>

## Provider Ecosystem

Novel Intent ships with **57 active built-in providers** plus **4 legacy fallback providers** (kept resolvable for saved libraries, downloads, and history; toggleable in **Settings → Providers** where supported), along with support for user-installed LNReader-compatible JS extensions.

> This directory reflects provider definitions in `Apis.kt` as of `v3.9.2`. It is **not a live uptime check**, a guarantee that every source is reachable, or permission to access, copy, download, or redistribute third-party content.

<details>
<summary>View 57 active built-in providers</summary>

- **AllNovel** (`en`) — https://novelfull.com
- **Ar-No** (`ar`) — https://ar-no.com
- **Asian Novel** (`en`) — https://www.asianovel.net
- **Bright Novel** (`en`) — https://brightnovels.com
- **Chikari** (`en`) — https://chikari.moe
- **DevilNovels** (`es`) — https://devilnovels.com
- **FanMTL** (`en`) — https://www.fanmtl.com
- **FaqWiki** (`en`) — https://faqwiki.xyz/novel
- **FenrirRealm** (`en`) — https://fenrirealm.com
- **FreeWebNovel** (`en`) — https://freewebnovel.com
- **Galaxy Novels** (`ar`) — https://galaxynovels.com
- **HiraethTranslation** (`en`) — https://hiraethtranslation.com
- **IndoWebNovel** (`id`) — https://indowebnovel.id
- **Inori** (`en`) — https://lnori.com
- **KolNovel** (`ar`) — https://kolnovel.com
- **LibRead** (`en`) — https://libread.com
- **Light Novel Translations** (`en`) — https://lightnovelstranslations.com
- **LnMTL** (`en`) — https://lnmtl.com
- **Luxon Scan** (`en`) — https://lunoxscans.com
- **MeioNovel** (`id`) — https://meionovels.com
- **MtlNovel** (`en`) — https://mtlnovel.me
- **NoBadNovel** (`en`) — https://www.nobadnovel.com
- **Nova** (`es`) — https://novelasligeras.net
- **NovelArrow** (`en`) — https://novelping.com
- **NovelBin** (`en`) — https://novelping.com
- **Novel Buddy** (`en`) — https://novelbuddy.me
- **NovelFire** (`en`) — https://novelfire.net
- **Novel France** (`fr`) — https://novelfrance.fr
- **NovelFull** (`en`) — https://novelfull.com
- **NovelFull-Net** (`en`) — https://novelfull.net
- **Novel Light** (`en`) — https://novelight.net
- **Novelmania** (`pt-pt`) — https://novelmania.com.br
- **Novel Phoenix** (`en`) — https://novelphoenix.com
- **NovLove** (`en`) — https://novelnice.com
- **PawRead** (`en`) — https://pawread.com
- **Quanben** (`zh`) — https://www.quanben.io
- **RanobeHub** (`ru`) — https://ranobehub.org
- **Ranobes** (`en`) — https://ranobes.top
- **Ranovel** (`en`) — https://ranovel.com
- **ReadFrom.Net** (`en`) — https://readfrom.net
- **ReadHive** (`en`) — https://readhive.org
- **ReadNovelFreeBook** (`en`) — https://readonlinefreebook.com
- **ReadNovelFull** (`en`) — https://readnovelfull.com
- **Rewayat** (`ar`) — https://rewayat.club
- **Royal Road** (`en`) — https://www.royalroad.com
- **SakuraNovel** (`id`) — https://sakuranovel.id
- **Scribblehub** (`en`) — https://www.scribblehub.com
- **ScrollersPub** (`en`) — https://www.scrollerspub.com
- **SkyNovels** (`es`) — https://www.skynovels.net
- **SonicMTL** (`en`) — https://www.sonicmtl.com
- **Syosetu** (`ja`) — https://yomou.syosetu.com
- **Wattpad** (`en`) — https://www.wattpad.com
- **WeTriedTLS** (`en`) — https://wetriedtls.com
- **WTR-LAB** (`en`) — https://wtr-lab.com
- **WuxiaBox** (`en`) — https://www.wuxiabox.com
- **WuxiaClick** (`en`) — https://wuxia.click
- **WuxiaWorld** (`en`) — https://www.wuxiaworld.com

</details>

<details>
<summary>View 4 legacy fallback providers (hidden by default)</summary>

- **Reddit** (`en`) — https://www.reddit.com
- **Annas Archive** (`en`) — https://annas-archive.gl
- **Efrem.net** (`en`) — https://graycity.net
- **Chrysanthemum Garden** (`en`) — https://chrysanthemumgarden.com

</details>

Third-party sites own and operate their respective services and content. Their availability, access rules, and page structures are outside this project's control.

## Build from Source

1. Clone this repository:
   ```bash
   git clone https://github.com/AncientSunGod/Novel-Intent.git
   cd Novel-Intent
   ```
2. Open the project in Android Studio with JDK 17 and allow Gradle sync to complete.
3. Build a debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   On Windows:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
4. Output APKs are written under `app/build/outputs/apk/debug/` (or `release/` for `./gradlew assembleRelease`).

### CI & Automated Releases

- **Continuous Integration** (`.github/workflows/android-build.yml`): runs unit tests, Android Lint, Kover coverage reports, debug APK build, and an emulator reader smoke test (when KVM is available). Artifacts are published as `NovelIntent-*`.
- **Tagged Releases** (`.github/workflows/android-release.yml`): pushing a `v*` tag (such as `v3.9.2`) builds the APKs, optionally signs the release APK when repository signing secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) are configured, generates `SHA256SUMS.txt`, and publishes a GitHub Release compatible with the in-app updater.

## Reporting a Problem

When filing an issue on [GitHub Issues](https://github.com/AncientSunGod/Novel-Intent/issues):

1. Confirm whether the issue reproduces on the latest build (`v3.9.2` / build `58`).
2. Include your app version, Android version, and provider/extension name if relevant.
3. Describe the steps to reproduce the issue.
4. Attach redacted logs or screenshots when possible—never post passwords, cookies, bot tokens, or private account data.

## Licensing, Credits & Legal Notices

Novel Intent is a modified fork of **[QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel)** and retains the **GNU GPL v3** licence. Please read [LICENSE](LICENSE), [NOTICE.md](NOTICE.md), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The third-party inventory is preliminary and must be verified against the exact source and build before each public release. See [AI_STUDIO_SYNC.md](AI_STUDIO_SYNC.md) before syncing or editing this repository with Google AI Studio.

Novel Intent is a client application and is not affiliated with or endorsed by QuickNovel's upstream maintainers or any third-party source listed above. It does not host or grant rights to third-party content. Users are responsible for complying with applicable laws and each website's terms.

---

<p align="center">
  <strong>Novel Intent</strong><br/>
  <sub>Every story, another path.</sub>
</p>
