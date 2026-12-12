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
