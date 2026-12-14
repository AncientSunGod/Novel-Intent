# Novel Intent — notices, licences and credits

**Last documentation review:** 2026-12-13  
**Maintainer of this fork:** [AncientSunGod](https://github.com/AncientSunGod)  
**Repository:** https://github.com/AncientSunGod/Novel-Intent  
**Upstream project:** [QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel)  
**Audit status:** Evidence-backed repository, asset, and Gradle dependency audit completed — **RELEASE BLOCKERS IDENTIFIED (`ACTION REQUIRED`)**; this project must **NOT** be represented as legally cleared for public APK distribution until all `ACTION REQUIRED` and `UNVERIFIED — DO NOT CLAIM CLEARED` items below are resolved.

## Project identity and modification notice

Novel Intent is an independently maintained, modified fork of QuickNovel. It is not an official QuickNovel release and is not affiliated with, endorsed by, or sponsored by LagradOst or the upstream maintainers.

The Novel Intent name, tagline and fork emblem (`.github/brand/novel-intent-mark.svg`) identify this maintained fork; they do not replace or claim ownership of upstream code, names, marks, or contributions. The fork's changes are recorded in this repository's Git history. This notice is dated to identify the current maintenance state; consult commit history for the date and scope of each individual change.

## Main project licence

The top-level `LICENSE` file is the GNU General Public License, version 3 (GPL-3.0). Preserve it and all existing copyright, author, licence, warranty and attribution notices.

Anyone modifying or conveying a GPL-covered version must follow the full licence, including its requirements for prominent modification notices and relevant dates, licensing the covered modified work under GPL-3.0, and providing the Corresponding Source when conveying object-code builds. For network downloads, GPL-3.0 section 6(d) requires equivalent access to the Corresponding Source from the same place at no further charge, with clear directions. The source made available must correspond to the distributed build. See the complete [GPL-3.0 text](LICENSE); this summary does not replace it.

For every APK release, publish or clearly link the exact source revision used to build that APK. Record the full Git commit SHA in the release notes and retain the build workflow/run reference. Do not point users to a moving branch as the only identification of the source for a past binary. Keep the corresponding source accessible for as long as required by the licence.

## Critical release blockers identified (`ACTION REQUIRED`)

The complete dependency, vendored-code, font and asset review (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)) identified the following blockers that prevent a clean GPL-3.0 public APK release until remediated:

1. **Incompatible GPL-2.0-only dependency (`me.xdrop:fuzzywuzzy:1.4.0`) — `ACTION REQUIRED`:**  
   The Maven POM (`me.xdrop:fuzzywuzzy:1.4.0`) and upstream `xdrop/fuzzywuzzy` `LICENSE` file specify GNU General Public License v2.0 (`GPL-2.0`) with no "or any later version" grant. GPL-2.0-only is legally incompatible with GPL-3.0. Replace this dependency with a GPL-3.0-compatible alternative or remove it before distributing binaries under GPL-3.0.
2. **Proprietary Google binary SDKs linked in release classpath (`com.google.mlkit:translate:17.0.3`, `com.google.mlkit:common:18.11.0`, `com.google.android.gms:play-services-base:18.5.0`, `play-services-basement:18.4.0`, `play-services-tasks:18.2.0`) — `ACTION REQUIRED`:**  
   These AARs ship under proprietary **ML Kit Terms of Service** and **Android Software Development Kit License** terms rather than free/GPL-3.0-compatible licences. Bundling proprietary binary libraries inside a GPL-3.0 APK creates an unresolved GPL-3.0 Corresponding Source conflict unless the proprietary SDKs are removed, cleanly separated, or authorized by all GPL-3.0 copyright holders via Section 7 additional permissions.
3. **Proprietary Google Product Sans fonts (`app/src/main/res/font/productsans_*.ttf`, 12 TTF files) — `ACTION REQUIRED`:**  
   Inspection of the TrueType `name` tables of all 12 TTF files confirms every file is **Product Sans** (`Version 1.009`) pointing to `https://www.google.com/fonts/license/productsans`. Product Sans is a proprietary Google corporate typeface without an open-source redistribution grant (not SIL OFL or Apache-2.0). Remove and replace all 12 files with a properly licensed open-source font family (e.g., SIL OFL / Apache-2.0) before public distribution.
4. **Unlicensed silent MP3 binary (`app/src/main/res/raw/dummy_sound_500ms.mp3`) — `ACTION REQUIRED`:**  
   Embedded ID3 metadata identifies this file as *"500 Milliseconds of Silence"* by *Anar Software LLC* (*Blank Audio*, `anars/blank-audio`). That upstream repository contains no `LICENSE` file, so no redistribution licence is verified. Replace it with an original, newly generated silent audio asset before release.
5. **Third-party provider/website logos and brand marks (`app/src/main/res/drawable/`) — `ACTION REQUIRED` / `UNVERIFIED — DO NOT CLAIM CLEARED`:**  
   77 raster icons and 4 provider/site XML icons plus third-party brand marks (`ic_baseline_discord_24.xml`, `ic_github_logo.xml`, `icon_reddit.xml`, etc.) lack documented copyright owner permission. Replace unverified third-party logos/trademarks with original or permissively licensed generic artwork prior to public distribution.
6. **Vendored code with incomplete file-level licence provenance — `UNVERIFIED — DO NOT CLAIM CLEARED` / `CONDITIONAL`:**  
   - `app/src/main/java/me/ag2s/epublib/util/zip/` (`@author Jochen Hoenicke`, `@author Per Bothner`) lacks file-level GNU Classpath/jazzlib licence headers.  
   - `app/src/main/java/me/ag2s/umdlib/` (`@author Ray Liang`, imported via `gedoor/legado`) lacks a verified upstream licence file (`gedoor/legado` currently publishes no `LICENSE` file).  
   - `app/src/main/java/com/lagradost/quicknovel/util/BlurTransformation.kt` (`T8RIN/BlurTransformation`, upstream Apache-2.0) and `com.lagradost.cloudstream4.compose.Screen` (`adrielcafe/voyager`, upstream MIT) omit upstream copyright/licence headers in the copied source files.

## Known upstream and component notices

The full component-by-component evidence ledger (including all 255 resolved `releaseRuntimeClasspath` dependencies, test dependencies, build plugins, vendored packages, fonts, images, provider code, and raw assets) is maintained in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Summary of key software components:

- **QuickNovel** — inherited Android application and project lineage; upstream repository: https://github.com/LagradOst/QuickNovel (**GPL-3.0**, `VERIFIED` upstream licence; `CONDITIONAL` on maintaining modification notices and Corresponding Source). Preserve all upstream notices and GPL-3.0 terms.
- **CloudStream-derived code (`com.lagradost.cloudstream4`)** — adapted from https://github.com/recloudstream/cloudstream (**GPL-3.0**, `CONDITIONAL` — upstream commit SHA unrecorded). Within this package:
  - `compose/colorpicker/*` — **MIT License**, `Copyright (c) 2025 zt64` (`https://github.com/zt64/compose-pipette`, `VERIFIED`). Retain `compose/colorpicker/LICENSE`.
  - `compose/Screen.kt` — references `https://github.com/adrielcafe/voyager` (`adrielcafe/voyager`, upstream **MIT**, `Copyright (c) 2021 Adriel Café`, `CONDITIONAL` — restore full MIT copyright/permission header).
- **Mihon (`com.mihon`)** — adapted from https://github.com/mihonapp/mihon (**Apache License 2.0**, `VERIFIED` via `com/mihon/LICENSE` and upstream `LICENSE`; `CONDITIONAL` on recording fork modifications and exact upstream revision). Retain Apache-2.0 notice.
- **me.ag2s (`me.ag2s.epublib`, `me.ag2s.umdlib`)** — imported from `https://github.com/gedoor/legado/tree/master/modules/book/src/main/java/me/ag2s` at commit `2f59065228c7b4bac9c0156eaeb80b5c83b284e5` (forked from `positiondev/epublib` / `psiegman/epublib`):
  - Core `epublib` files: **LGPL-3.0-or-later** (`me/ag2s/LICENSE` contains LGPL-3.0 text; `CONDITIONAL` — compiled directly with the GPL-3.0 app; document modifications such as `EPUB_GENERATOR_NAME` and satisfy LGPL-3.0 §4 / GPL-3.0 Corresponding Source obligations).
  - `me/ag2s/epublib/util/commons/io/*` (6 files): **Apache License 2.0** (`VERIFIED` via in-file Apache Software Foundation headers).
  - `me/ag2s/epublib/util/zip/*` and `me/ag2s/umdlib/*`: `UNVERIFIED — DO NOT CLAIM CLEARED` (see blocker #6 above).
- **Android Open Source Project RoundedBgTextView (`com.lagradost.quicknovel.ui.roundedbg`)** — **Apache License 2.0**, `Copyright (C) 2018 The Android Open Source Project` (`VERIFIED` via explicit in-file headers).
- **LNReader-derived test fixtures (`app/src/test/resources/lnreader/`)** — copied from `https://github.com/LNReader/lnreader-plugins` (**MIT License**, `Copyright (c) 2021 Rajarshee Chatterjee`, `VERIFIED` via `LICENSE` and `official/LICENSE.txt`). Test-only resources; retain MIT notice if redistributed.
- **Launcher and Novel Intent brand artwork (`.github/brand/novel-intent-mark.svg`, adaptive/legacy launcher resources, `ic_launcher-playstore.png`)** — original sword-and-book Novel Intent artwork (`VERIFIED` project asset maintained by `AncientSunGod`).
- **Resolved Gradle dependencies** — full 255-artifact `releaseRuntimeClasspath` resolution, test dependencies, and build plugins are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), including `NiceHttp` (GPL-3.0), `Mozilla Rhino` (MPL-2.0), `Bouncy Castle` (Bouncy Castle Licence), `CommonMark` & `Shimmer` (BSD-2-Clause), `jsoup` & `SLF4J` (MIT), `org.json:json` 20251224 (Public Domain), `Reactive Streams` (CC0 1.0), ~234 Apache-2.0 libraries, and the GPL-incompatible/proprietary blockers noted above.

## Third-party websites, providers and novel content

Novel Intent contains 66 provider/base Kotlin files under `com.lagradost.quicknovel.providers` and a clean-room JavaScript runtime under `com.lagradost.quicknovel.extensions` that communicate with independent third-party websites or user-loaded LNReader plugins. **Software licensing (GPL-3.0 / MIT) is legally distinct from website, copyright, and content rights.** The operators of those websites and the authors, translators, publishers and other rights holders of the content are not part of this project unless separately stated.

- Provider names and URLs are included for identification and compatibility documentation only. They do not imply endorsement, partnership, permission, or guaranteed availability.
- The project does not claim ownership of third-party novels, translations, website content, logos, page designs or trademarks.
- The app's existence, a public webpage, a disclaimer, or a provider integration does not itself grant permission to scrape, access, reproduce, download, store, share, redistribute or monetize protected material.
- Do not bundle third-party novels, translations, covers, website assets, provider logos or other protected content in source releases, APKs, screenshots or promotional material unless the necessary rights or a valid legal basis have been confirmed.
- Before enabling or promoting a provider, review its current terms, access rules, robots/access policies where relevant, copyright notices, and applicable law. Do not bypass access controls or technical restrictions.
- Users are responsible for their own use of third-party sources and downloaded material, subject to applicable law and the relevant service terms.

A disclaimer does not eliminate copyright, contract, privacy, consumer-protection, or other legal risks. If a rights holder or website operator raises a concern, pause the affected integration or distribution while the issue is reviewed.

## Branding and app identity

Use **Novel Intent** as the fork's product name. Describe the software accurately as a modified QuickNovel fork and retain upstream attribution.

The Android application ID and namespace currently remain `com.lagradost.quicknovel`. This is a technical package identifier, not a statement that the app is official. Do not change it as part of a repository rename or documentation-only legal cleanup: changing it can affect installation identity, updates and existing app data. Any future package-ID change requires a separately planned migration and compatibility review.

The fork emblem (`.github/brand/novel-intent-mark.svg`) and Android launcher assets derived from it are original/maintained Novel Intent assets. Keep source/provenance records for them. Do not use upstream or provider logos in a way that implies endorsement.

## Release checklist

Before publishing an APK or app-store listing, the maintainer must resolve and verify all of the following:

1. **Resolve `ACTION REQUIRED` dependency conflicts:** Remove or replace `me.xdrop:fuzzywuzzy:1.4.0` (GPL-2.0-only) and resolve/remove proprietary Google ML Kit (`com.google.mlkit:*`) and Play Services (`com.google.android.gms:*`) SDKs so all shipped binary components comply with GPL-3.0.
2. **Replace proprietary/unlicensed bundled assets:** Replace all 12 `productsans_*.ttf` files (`https://www.google.com/fonts/license/productsans`), replace `app/src/main/res/raw/dummy_sound_500ms.mp3` (`anars/blank-audio` without licence), and remove/replace unverified third-party provider logos and brand marks (`app/src/main/res/drawable/`).
3. **Complete remaining vendored provenance repairs:** Verify or replace `me/ag2s/epublib/util/zip/*` and `me/ag2s/umdlib/*`, and restore missing upstream copyright/licence headers in `BlurTransformation.kt` and `Screen.kt` (Voyager).
4. The release is clearly named **Novel Intent** and described as an independent modified fork of QuickNovel by LagradOst.
5. The full GPL-3.0 licence and all applicable upstream/component notices (`NOTICE.md`, `THIRD_PARTY_NOTICES.md`, component `LICENSE`/`NOTICE` files) are included and accessible.
6. Any LGPL-covered component's actual integration and corresponding compliance route (`me/ag2s`) are documented and satisfied.
7. The exact source corresponding to the APK is available at no extra charge with clear directions, and the release identifies its full source commit SHA.
8. No third-party copyrighted novels, translations, covers, provider logos or website assets are bundled without permission or a valid legal basis.
9. Provider access and content practices have been reviewed against current terms and applicable law.
10. Privacy disclosures, permissions, data handling, app-store policies, trademarks and regional rules have been reviewed separately.

This checklist is a risk-reduction aid, not a guarantee that a release is lawful or free from claims.

## No warranty; no legal advice

The software is provided under the applicable licence terms, including the warranty disclaimer in GPL-3.0 where it applies. This notice is informational and does not modify or replace any licence.

This document is not legal advice and does not certify that the repository, any provider, or any APK is legally cleared. For commercial distribution, app-store publication, contested content, or unresolved licence questions, obtain advice from a qualified lawyer familiar with the relevant jurisdictions.
