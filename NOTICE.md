# Novel Intent — notices, licences and credits

**Last documentation review:** 2026-12-12  
**Maintainer of this fork:** [AncientSunGod](https://github.com/AncientSunGod)  
**Repository:** https://github.com/AncientSunGod/Novel-Intent  
**Upstream project:** [QuickNovel by LagradOst](https://github.com/LagradOst/QuickNovel)

## Project identity and modification notice

Novel Intent is an independently maintained, modified fork of QuickNovel. It is not an official QuickNovel release and is not affiliated with, endorsed by, or sponsored by LagradOst or the upstream maintainers.

The Novel Intent name, tagline and fork emblem identify this maintained fork; they do not replace or claim ownership of upstream code, names, marks, or contributions. The fork's changes are recorded in this repository's Git history. This notice is dated to identify the current maintenance state; consult commit history for the date and scope of each individual change.

## Main project licence

The top-level `LICENSE` file is the GNU General Public License, version 3 (GPL-3.0). Preserve it and all existing copyright, author, licence, warranty and attribution notices.

Anyone modifying or conveying a GPL-covered version must follow the full licence, including its requirements for prominent modification notices and relevant dates, licensing the covered modified work under GPL-3.0, and providing the Corresponding Source when conveying object-code builds. For network downloads, GPL-3.0 section 6(d) requires equivalent access to the Corresponding Source from the same place at no further charge, with clear directions. The source made available must correspond to the distributed build. See the complete [GPL-3.0 text](LICENSE); this summary does not replace it.

For every APK release, publish or clearly link the exact source revision used to build that APK. Record the full Git commit SHA in the release notes and retain the build workflow/run reference. Do not point users to a moving branch as the only identification of the source for a past binary. Keep the corresponding source accessible for as long as required by the licence.

## Known upstream and component notices

The following items have been identified in the repository during a limited documentation review. This is **not** a complete software bill of materials (SBOM), and it is not a certification that every dependency or source file has been audited.

- **QuickNovel** — inherited Android application and project lineage; upstream repository: https://github.com/LagradOst/QuickNovel. Preserve upstream notices and the applicable GPL-3.0 terms.
- **CloudStream-related source** — code exists under `com.lagradost.cloudstream4`. The exact origin, revision, licence and notice requirements for every copied file have not yet been verified. Do not treat this entry as cleared for redistribution until the file-level provenance and upstream licence are checked.
- **Mihon** — `app/src/main/java/com/mihon/LICENSE` contains Apache License 2.0 text. Preserve the licence and applicable notices for the covered material.
- **me.ag2s** — `app/src/main/java/me/ag2s/LICENSE` contains GNU LGPL version 3. Determine the exact library/component, version, how it is incorporated into the APK, and the applicable LGPL section 4 requirements before distributing binaries. In particular, verify the required notice, licence copies, and either the corresponding-source/relinking route or a qualifying suitable shared-library mechanism. Merely including the licence text is not proof that the combined-work requirements are met.
- **LNReader-derived test/source material** — `app/src/test/resources/lnreader/LICENSE` contains MIT licence text attributed to Rajarshee Chatterjee (2021). Preserve the copyright and permission notice with covered redistributed material.
- **Compose color picker** — `app/src/main/java/com/lagradost/cloudstream4/compose/colorpicker/LICENSE` contains MIT licence text attributed to zt64 (2025). Preserve the copyright and permission notice with covered material.
- **Other dependencies and assets** — Gradle dependencies, bundled JAR/AAR files, fonts, images, icons, copied snippets, provider scripts and generated assets may each have separate terms. Their terms are not replaced by the top-level GPL file.

Before a public release, generate a complete dependency inventory from the exact Gradle resolution for that build, inspect all vendored/bundled files and assets, record name/version/source/licence/required notices, and resolve every unknown or incompatible entry. Keep the resulting machine-readable SBOM and human-readable notices with the release. Do not invent a licence where provenance is unknown.

## Third-party websites, providers and novel content

Novel Intent may contain provider integrations that communicate with independent third-party websites. The operators of those websites and the authors, translators, publishers and other rights holders of the content are not part of this project unless separately stated.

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

The fork emblem and brand assets must be original or properly licensed. Keep source/provenance records for them. Do not use upstream or provider logos in a way that implies endorsement.

## Release checklist

Before publishing an APK or app-store listing, the maintainer should verify all of the following:

1. The release is clearly named Novel Intent and described as an independent modified fork of QuickNovel by LagradOst.
2. The full GPL-3.0 licence and all applicable upstream/component notices are included and accessible.
3. The complete dependency, vendored-code, font and asset licence review is finished for the exact release commit; unresolved provenance is not silently treated as approved.
4. Any LGPL-covered component's actual integration and corresponding compliance route are documented and satisfied.
5. The exact source corresponding to the APK is available at no extra charge with clear directions, and the release identifies its full source commit SHA.
6. No third-party copyrighted novels, translations, covers, provider logos or website assets are bundled without permission or a valid legal basis.
7. Provider access and content practices have been reviewed against current terms and applicable law.
8. Privacy disclosures, permissions, data handling, app-store policies, trademarks and regional rules have been reviewed separately.

This checklist is a risk-reduction aid, not a guarantee that a release is lawful or free from claims.

## No warranty; no legal advice

The software is provided under the applicable licence terms, including the warranty disclaimer in GPL-3.0 where it applies. This notice is informational and does not modify or replace any licence.

This document is not legal advice and does not certify that the repository, any provider, or any APK is legally cleared. For commercial distribution, app-store publication, contested content, or unresolved licence questions, obtain advice from a qualified lawyer familiar with the relevant jurisdictions.
