# Third-party software and asset notices — preliminary inventory

**Project:** Novel Intent  
**Repository:** https://github.com/AncientSunGod/Novel-Intent  
**Review date:** 2026-12-12  
**Status:** Preliminary — not a complete SBOM or legal clearance.

This file records only components whose local licence/provenance information was identified during a limited repository review. It must be updated from the exact dependency and asset set used for every public release. Do not interpret an absent entry as permission or as proof that a component has no licence obligations.

| Component / material | Evidence currently present in repository | Licence information identified | Follow-up required |
|---|---|---|---|
| QuickNovel inherited application | Upstream project: https://github.com/LagradOst/QuickNovel | Top-level project GPL-3.0 | Preserve upstream notices; verify all copied files and history. |
| Mihon-related code | `app/src/main/java/com/mihon/LICENSE` | Apache-2.0 text | Confirm exact code/version and preserve required notices. |
| me.ag2s-related code | `app/src/main/java/me/ag2s/LICENSE` | LGPL-3.0 text | Identify linked component/version and prove the selected LGPL combined-work compliance route. |
| LNReader-derived test/source material | `app/src/test/resources/lnreader/LICENSE` | MIT text; copyright attribution to Rajarshee Chatterjee (2021) | Confirm exactly which files are covered and retain notice on redistribution. |
| Compose color picker | `app/src/main/java/com/lagradost/cloudstream4/compose/colorpicker/LICENSE` | MIT text; copyright attribution to zt64 (2025) | Confirm source/version and retain notice. |
| CloudStream-related code | Source exists under `com.lagradost.cloudstream4` | Not verified file-by-file in this review | Resolve exact upstream repository, commit, licence, file headers and required attribution before release. |
| Gradle dependencies and bundled libraries | `app/build.gradle`, version catalog, local JAR/AAR files | Not fully inventoried | Generate a resolved dependency SBOM/licence report for the release variant; inspect transitive dependencies and bundled binaries. |
| Fonts, icons, images and other assets | Resource and asset directories | Not fully inventoried | Record creator/source, exact licence or permission for each asset; replace or remove unverified assets before public distribution. |
| Provider scripts and site-specific integrations | Provider/source code in the app | Not fully inventoried | Record origin, author, licence, website terms and whether copying/distribution is permitted. Do not assume publicly accessible code/content is reusable. |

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
