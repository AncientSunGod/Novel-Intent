# Novel Intent

<p align="center">
  <img src=".github/brand/novel-intent-mark.svg" width="144" alt="Novel Intent — open book and celestial Dao seal"/>
</p>

<p align="center">
  <strong>Every story, another path.</strong>
  <br/>
  A reader-first Android library for discovering, downloading and reading novels.
</p>

<p align="center">
  <a href="https://github.com/AncientSunGod/Novel-Intent/releases">Releases</a>
  ·
  <a href="https://github.com/AncientSunGod/Novel-Intent/issues">Issues</a>
  ·
  <a href="https://github.com/LagradOst/QuickNovel">Original QuickNovel project</a>
</p>

---

## About Novel Intent

**Novel Intent** is an independently maintained, modified fork of [QuickNovel](https://github.com/LagradOst/QuickNovel), an open-source Android application for finding and downloading novels, with an EPUB reading capability. This fork is maintained by the GitHub account [AncientSunGod](https://github.com/AncientSunGod). It is not an official QuickNovel release. Modifications are ongoing; see the repository history for the exact changes and dates.

The new identity takes inspiration from the idea of *intent* in cultivation fiction: a quiet determination that shapes one's path. The open-book emblem represents the stories themselves; the celestial seal gives the project its subtle xianxia-inspired character.

The goal is straightforward: make a comfortable, capable home for novel readers, with a clean library, a dependable reading experience and a flexible provider ecosystem. See [BRAND.md](BRAND.md) for the visual identity, colour palette, typography and interface principles.

> **Project status:** Novel Intent is an evolving fork. Features, provider compatibility and interface work can change between builds. Check the latest release notes and issue tracker for the state of a particular feature.

## What it is for

- **Discover novels** through the sources and provider integrations available in the current build.
- **Download novels** for reading in the app.
- **Read EPUB files** with the app's built-in reading capability.
- **Keep reading in one place** with a dedicated library and reader experience.
- **Explore provider integrations** as the fork develops. Compatibility depends on each provider, its website and the version of the app.

Provider websites can change without notice. A source listed below is not a guarantee that it is currently reachable or fully functional. Listing a website does not establish permission to access, copy, download, or redistribute its content.

## Screenshots

The screenshots below are the project's existing application screenshots. They may show the inherited QuickNovel interface rather than the completed Novel Intent rebrand.

<p align="center">
  <img src=".github/home.jpg" height="360" alt="Application home screen"/>
  <img src=".github/search.jpg" height="360" alt="Novel search screen"/>
  <img src=".github/downloads.jpg" height="360" alt="Downloads screen"/>
</p>
<p align="center">
  <img src=".github/result.jpg" height="360" alt="Novel details screen"/>
  <img src=".github/reader.jpg" height="360" alt="Novel reading screen"/>
</p>

## Provider ecosystem

The inherited project has included integrations for the following third-party novel sources. This list documents source domains associated with the upstream project; it is **not a live health check**, a promise of availability, or a statement that every source works in every Novel Intent build.

<details>
<summary>View source directory</summary>

- [AllNovel](https://allnovel.org)
- [Anna's Archive](https://annas-archive.org)
- [BestLightNovel](https://bestlightnovel.com)
- [Chrysanthemum Garden](https://chrysanthemumgarden.com)
- [FanMTL](https://www.fanmtl.com)
- [Fenrir Realm](https://fenrirealm.com)
- [KolNovel](https://free.kolnovel.com)
- [FreeWebNovel](https://freewebnovel.com)
- [FuckNovelPia](https://fucknovelpia.com)
- [Gray City](https://graycity.net)
- [Hiraeth Translation](https://hiraethtranslation.com)
- [IndoWebNovel](https://indowebnovel.id)
- [LibRead](https://libread.com)
- [Light Novels Translations](https://lightnovelstranslations.com)
- [Light Novel World](https://lightnovelworld.org)
- [LNMTL](https://lnmtl.com)
- [Meio Novels](https://meionovels.com)
- [MTL Novel](https://mtlnovel.me)
- [NoBadNovel](https://www.nobadnovel.com)
- [NovelBin](https://novelbin.com)
- [NovelBuddy](https://novelbuddy.com)
- [NovelFire](https://novelfire.net)
- [NovelFull](https://novelfull.com)
- [NovelsOnline](https://novelsonline.org)
- [NovLove](https://novlove.com)
- [PawRead](https://pawread.com)
- [ReadFrom](https://readfrom.net)
- [ReadNovelFull](https://readnovelfull.com)
- [ReadOnlineFreeBook](https://readonlinefreebook.com)
- [Rewayat](https://rewayat.club)
- [RiseNovel](https://risenovel.com)
- [Royal Road](https://www.royalroad.com)
- [SakuraNovel](https://sakuranovel.id)
- [Scribble Hub](https://www.scribblehub.com)
- [SkyNovels](https://www.skynovels.net)
- [SonicMTL](https://www.sonicmtl.com)
- [WTR-LAB](https://wtr-lab.com)
- [Wuxia.click](https://wuxia.click)
- [WuxiaBox](https://www.wuxiabox.com)

</details>

Third-party sites own and operate their respective services and content. Their availability, access rules and page structures are outside this project's control.

## Download

Get available Novel Intent builds from the repository's **[Releases](https://github.com/AncientSunGod/Novel-Intent/releases)** page.

If no release is published yet, there may not be a ready-to-install Novel Intent APK. Development builds and release builds may differ; read the notes attached to each release before installing. Every distributed APK must link to the exact source revision used to build it; do not assume the current `main` branch matches an older APK.

## Licensing, credits and legal notices

Novel Intent is a modified fork of [QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel), not an official upstream release. The repository retains its **GNU GPL v3** licence. Please read [LICENSE](LICENSE), [NOTICE.md](NOTICE.md), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The third-party inventory is preliminary and must be verified against the exact source and build before each public release. Preserve all upstream and component-level notices. See [AI_STUDIO_SYNC.md](AI_STUDIO_SYNC.md) before syncing or editing this repository with Google AI Studio.

## Build from source

Novel Intent is an Android project maintained in this repository.

1. Clone this repository:
   ```bash
   git clone https://github.com/AncientSunGod/Novel-Intent.git
   cd Novel-Intent
   ```
2. Open the project in Android Studio and allow Gradle sync to complete.
3. Build the debug APK using the included Gradle wrapper:
   ```bash
   ./gradlew assembleDebug
   ```
   On Windows, use:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
4. If the build succeeds, the debug APK is normally written under `app/build/outputs/apk/debug/`.

Build requirements can change with the Android Gradle Plugin and project configuration. If Android Studio reports a missing SDK or Java version, follow the version requested by the project build files.

## Reporting a problem

If a source, download or reading feature is not working:

1. Check whether the issue is reproducible on the latest build.
2. Include the app version, Android version and provider/source name.
3. Describe the steps that lead to the problem.
4. Attach relevant, redacted logs or screenshots when possible.

Please do not post passwords, session cookies, private account data or other secrets in an issue.

Report bugs and request improvements through [GitHub Issues](https://github.com/AncientSunGod/Novel-Intent/issues).

## Credits and upstream

Novel Intent is a fork of **[QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel)**. The original project and its contributors made the inherited application possible.

This fork retains the upstream project's lineage while developing its own identity and changes. Please consult the upstream repository for the original project's history, notices and contribution information. Changes in this fork do not imply endorsement by the upstream maintainers.

- **Fork repository:** [AncientSunGod/Novel-Intent](https://github.com/AncientSunGod/Novel-Intent)
- **Original project:** [LagradOst/QuickNovel](https://github.com/LagradOst/QuickNovel)

## Legal and content notice

Novel Intent is a client application. It does not claim ownership of, host, or grant rights to content made available by third-party websites. Third-party sources are independently operated and may have their own terms, copyright rules, access restrictions and regional requirements.

Users are responsible for ensuring that their use of third-party sources and downloaded material complies with applicable laws and the relevant websites' terms. If you believe your rights have been infringed, contact the responsible website or rights holder through its official process.

Novel Intent is not affiliated with or endorsed by the third-party providers listed in this README. Provider names and links are included for identification only.

---

<p align="center">
  <strong>Novel Intent</strong><br/>
  <sub>Every story, another path.</sub>
</p>
