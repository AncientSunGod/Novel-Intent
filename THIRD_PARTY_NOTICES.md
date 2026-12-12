# Third-party software and asset notices — preliminary inventory

**Project:** Novel Intent  
**Repository:** https://github.com/AncientSunGod/Novel-Intent  
**Review date:** 2026-12-12  
**Status:** Preliminary — not a complete SBOM or legal clearance.

This file records only components whose local licence/provenance information was identified during a limited repository review. It must be updated from the exact dependency and asset set used for every public release. Do not interpret an absent entry as permission or as proof that a component has no licence obligations.

## Repository scan findings

A recursive scan of the current repository tree found:

- 7 licence/notice files, counting the top-level GPL file, this project's notice, and component/test licence copies.
- 12 font files under `app/src/main/res/font/`, all named `productsans_*.ttf`. Their exact source and redistribution permission have not been established by this scan. Do not assume the name proves a particular licence.
- 87 image/vector resources under `app/src/main/res/`, including provider/site icons and launcher graphics. Their individual creators, origins and reuse permissions have not been verified.
- No local application JAR/AAR files under `app/libs/`. This does not inventory Gradle-resolved or transitive dependencies. The repository does contain the Gradle wrapper JAR, which is build tooling rather than an app library.
- Multiple in-app provider implementations and imported JavaScript extension/test fixtures. Their origins and licences require file-level review; a repository URL or public availability does not itself grant redistribution rights.

## Identified components and unresolved items

| Component / material | Evidence currently present in repository | Licence information identified | Follow-up required |
|---|---|---|---|
| QuickNovel inherited application | Upstream project: https://github.com/LagradOst/QuickNovel | Top-level project GPL-3.0 | Preserve upstream notices; verify copied files and history. |
| Mihon-related code | `app/src/main/java/com/mihon/LICENSE` | Apache-2.0 text | Confirm exact code/version and preserve required notices. |
| me.ag2s-related code | `app/src/main/java/me/ag2s/LICENSE` | LGPL-3.0 text | Identify linked component/version and prove the selected LGPL combined-work compliance route. |
| LNReader-derived test/source material | `app/src/test/resources/lnreader/LICENSE` and `app/src/test/resources/lnreader/official/LICENSE.txt` | Both contain MIT text attributed to Rajarshee Chatterjee (2021) | Confirm exactly which fixtures are covered and retain the notice if those files are redistributed. |
| Compose color picker | `app/src/main/java/com/lagradost/cloudstream4/compose/colorpicker/LICENSE` | MIT text; copyright attribution to zt64 (2025) | Confirm source/version and retain the notice. This file does not establish the licence for all CloudStream-related code. |
| CloudStream-related code | Source exists under `com.lagradost.cloudstream4` | Not verified file-by-file in this review | Resolve exact upstream repository, commit, licence, file headers and required attribution before release. |
| Product Sans-named fonts | 12 TTF files under `app/src/main/res/font/` | Not established | Identify the exact font files/source and written redistribution terms. Replace/remove any font whose use in a distributed APK is not authorised. |
| App resource images | 87 resources under `app/src/main/res/`, including provider/site icons and launcher graphics | Not inventoried individually | Record creator/source and licence or permission for every image; replace/remove unverified third-party logos or artwork before release. |
| Gradle dependencies | `app/build.gradle`, `build.gradle.kts`, `settings.gradle.kts`, and `gradle/libs.versions.toml` | Direct declarations are visible; resolved direct/transitive licence inventory is not | Generate a dependency/SBOM report from the exact release variant and record every resolved component and notice. |
| Provider implementations and extension fixtures | Provider Kotlin sources and JavaScript files under `app/src/main` and `app/src/test/resources/lnreader/` | Not fully inventoried | Record origin, author, licence, source revision and any redistribution conditions. Separately review each website's current terms and content rights. |


## Direct Gradle declarations observed (not a resolved SBOM)

The following direct dependency declarations were visible in `app/build.gradle` and `gradle/libs.versions.toml` during this review. This is a declaration snapshot only: it does **not** establish the complete resolved graph, transitive dependencies, embedded licences, or redistribution compliance. Versions must be re-read from the live build before a release.

| Declared dependency | Version shown in repository | Licence verification status |
|---|---:|---|
| androidx.core:core-ktx | 1.16.0 | Not independently verified |
| androidx.appcompat:appcompat | 1.7.1 | Not independently verified |
| androidx.constraintlayout:constraintlayout | 2.2.1 | Not independently verified |
| androidx.compose.ui:ui-text | 1.11.4 (catalog) | Not independently verified |
| org.jsoup:jsoup | 1.22.2 | Not independently verified |
| org.mozilla:rhino | 1.7.15 | Not independently verified |
| androidx.navigation:navigation-fragment-ktx | 2.9.6 | Not independently verified |
| androidx.navigation:navigation-ui-ktx | 2.9.6 | Not independently verified |
| androidx.swiperefreshlayout:swiperefreshlayout | 1.1.0 | Not independently verified |
| androidx.work:work-runtime-ktx | 2.10.0 | Not independently verified |
| junit:junit | 4.13.2 (test) | Not independently verified |
| androidx.test.ext:junit | 1.3.0 (androidTest) | Not independently verified |
| androidx.test:core | 1.7.0 (androidTest) | Not independently verified |
| androidx.test:runner | 1.7.0 (androidTest) | Not independently verified |
| androidx.test.espresso:espresso-core | 3.7.0 (androidTest) | Not independently verified |
| com.fasterxml.jackson.module:jackson-module-kotlin | 2.13.1 | Not independently verified |
| androidx.preference:preference-ktx | 1.2.1 | Not independently verified |
| me.xdrop:fuzzywuzzy | 1.4.0 | Not independently verified |
| org.slf4j:slf4j-android | 1.7.36 | Not independently verified |
| androidx.recyclerview:recyclerview | 1.4.0 | Not independently verified |
| android.arch.lifecycle:extensions | 1.1.1 | Not independently verified |
| io.reactivex.rxjava2:rxjava | 2.2.21 | Not independently verified |
| io.reactivex.rxjava2:rxandroid | 2.1.1 | Not independently verified |
| com.google.android.material:material | 1.13.0 | Not independently verified |
| androidx.media:media | 1.7.1 | Not independently verified |
| com.jaredrummler:colorpicker | 1.1.0 | Not independently verified |
| com.github.lagradost:simplestorage | commit `3ed3a412b701106b4ee11ac230d21bda365f4833` | Custom fork; source and licence need explicit review |
| com.github.Blatzar:NiceHttp | 0.4.18 | Not independently verified |
| io.coil-kt.coil3:coil | 3.5.0 | Not independently verified |
| io.noties.markwon:core | 4.6.2 | Not independently verified |
| io.noties.markwon:html | 4.6.2 | Not independently verified |
| com.facebook.shimmer:shimmer | 0.5.0 | Not independently verified |
| com.google.mlkit:translate | 17.0.3 | Not independently verified |
| com.tom-roush:pdfbox-android | 2.0.27.0 | Not independently verified |
| org.jetbrains.compose.foundation:foundation | 1.11.1 (catalog) | Not independently verified |
| org.jetbrains.compose.material3:material3 | 1.11.0-alpha07 (catalog) | Not independently verified |
| org.jetbrains.compose.components:components-resources | 1.11.1 (catalog) | Not independently verified |
| org.jetbrains.compose.runtime:runtime | 1.11.1 (catalog) | Not independently verified |
| org.jetbrains.compose.ui:ui | 1.11.1 (catalog) | Not independently verified |
| org.jetbrains.compose.ui:ui-tooling-preview | 1.11.1 (catalog) | Not independently verified |
| org.jetbrains.compose.ui:ui-tooling | 1.11.1 (catalog) | Not independently verified |
| org.jetbrains.kotlinx:kotlinx-collections-immutable | 0.5.1 | Not independently verified |
| androidx.lifecycle:lifecycle-viewmodel-compose | 2.11.0 | Not independently verified |
| io.coil-kt.coil3:coil-compose | 3.5.0 | Not independently verified |
| io.coil-kt.coil3:coil-network-okhttp | 3.5.0 | Not independently verified |
| androidx.activity:activity-compose | 1.13.0 | Not independently verified |
| org.jetbrains.kotlinx:kotlinx-io-core | 0.9.1 | Not independently verified |
| me.zhanghai.compose.preference:preference | 2.2.0 (catalog entry; confirm whether resolved/used) | Not independently verified |
| androidx.navigation:navigation-compose | 2.9.8 (catalog entry; confirm whether resolved/used) | Not independently verified |

Build plugins/tooling also require a separate inventory: Android Gradle Plugin 9.1.0, Kotlin Gradle Plugin 2.4.10, Compose Multiplatform plugin 1.11.1, Kotlin Compose compiler plugin 2.4.10, Kover 0.9.11, and Gradle wrapper 9.4.1. Do not treat build-tool licences as automatically covering app dependencies.

**Required next verification:** run the Gradle dependency reports for the actual release variant and collect the full resolved direct/transitive component graph, including plugin/buildscript dependencies and any platform-provided or embedded artefacts. Then verify each component's exact licence from its authoritative upstream release/source. Do not infer licence from a Maven group name or a general web search result.

## Release gate

A maintainer must not mark this inventory complete until every shipped direct/transitive dependency, vendored source file, binary, font, image, icon, provider script and other third-party asset has been accounted for. Record at least:

- component name and exact version/tag/commit;
- upstream project and source URL;
- files or artifact included in the app;
- exact licence and copyright holder;
- required notices, source/relinking obligations and redistribution conditions;
- evidence/source of the licence determination;
- review date and reviewer.

Include the final inventory and required licence texts in the release materials. Resolve unknown, incompatible or restrictive terms before distributing the affected material. Do not invent a licence or silently classify an unknown item as permissive.

This inventory is informational, not legal advice. See [NOTICE.md](NOTICE.md) for the project's broader release and third-party content guidance.
