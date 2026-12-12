# Google AI Studio — repository sync and handoff rules

This file is the canonical handoff note for AI-assisted work on this repository.

## Repository identity

- **Active project:** Novel Intent
- **Only repository to edit:** https://github.com/AncientSunGod/Novel-Intent
- **Default branch:** `main`
- **Original upstream for reference/compatibility only:** https://github.com/LagradOst/QuickNovel
- **Product name:** Novel Intent
- **Current Android application ID:** `com.lagradost.quicknovel`
- **Current Android namespace:** `com.lagradost.quicknovel`
- **Current configured Android version at the time this note was written:** `3.9.1` (always inspect the live project before assuming it remains current).

Do not confuse the repository rename with an Android package rename. The GitHub repository is Novel-Intent; the Android application ID intentionally remains unchanged unless the owner explicitly requests a separately planned migration.

The root `metadata.json` and `package.json` are workspace/preview metadata, not the Android application ID. Their project name should remain `Novel Intent` / `novel-intent`; do not silently rename the Android package to match them.

## Mandatory sync procedure

1. Connect/import **AncientSunGod/Novel-Intent**, not LagradOst/QuickNovel and not the former AncientSunGod/qn URL.
2. Fetch the latest `main` branch before inspecting or editing anything. Record the full starting commit SHA and confirm the checked-out branch is `main`.
3. If the workspace is not at the latest `main` commit, sync/pull it first. Do not start from a stale workspace, old ZIP, cached checkout or a previous generated copy.
4. Confirm that these repository handoff files are present and read them: `README.md`, `LICENSE`, `NOTICE.md`, `THIRD_PARTY_NOTICES.md`, `AI_STUDIO_SYNC.md`, `BRAND.md`, `metadata.json`, and `package.json`.
5. Confirm the workspace metadata identifies the project as **Novel Intent**. If any cached preview or generated workspace still displays **QuickNovel**, investigate and sync the metadata from the current repository rather than creating a new project.
6. Make changes on the active Novel Intent repository only. Never push project work to the upstream QuickNovel repository.
7. Before editing, inspect the actual current source and Git history. Do not recreate the app from scratch, replace the repository with upstream, or overwrite custom work with an upstream snapshot.
8. Keep unrelated changes intact. Make the smallest targeted changes that solve the owner's request. Do not delete, rename, regenerate or mass-format unrelated files.
9. Preserve upstream copyright headers, licence files, component notices, provider integrations, custom reader behaviour, settings, UI and existing project identity unless the owner explicitly asks to change them.
10. Do not change `applicationId`, `namespace`, signing configuration, version code/name, Gradle/AGP/Kotlin/SDK versions, dependency versions, or build variants as incidental cleanup. Explain and request approval before any such change.
11. Before pushing, show a concise file list and diff summary. Push only to `AncientSunGod/Novel-Intent` and report the resulting branch and full commit SHA.

## Required verification for Android code changes

For changes that affect app code, build configuration, resources, providers or tests:

- Run the relevant unit tests, including `./gradlew :app:testDebugUnitTest`.
- Run `./gradlew :app:assembleDebug`.
- Do not report a test/build as passed unless the command actually completed successfully in this workspace.
- Do not replace real tests with mocks, skipped tests or success claims based only on static inspection.
- Report failures and skipped tasks honestly.
- Tie every APK artifact to the exact commit SHA used to build it. Record the artifact path, byte size and SHA-256. Do not present an old artifact as the output of a new commit.
- Do not claim the APK was tested on a device/emulator unless that test actually occurred.

For documentation-only or workspace-metadata changes, do not rebuild the APK unless the owner separately requests it.

## Legal and attribution guardrails

- Keep the top-level GPL-3.0 licence and all upstream/component notices intact.
- Do not claim that a disclaimer makes third-party scraping, downloading or redistribution lawful.
- Do not bundle copyrighted novels, translations, covers, logos, fonts or website assets without verified permission or a valid legal basis.
- Do not invent component licences or say that a licence audit is complete when dependencies/assets remain unreviewed.
- For a release APK, identify and publish the exact Corresponding Source revision and satisfy the applicable licence requirements.
- Treat `THIRD_PARTY_NOTICES.md` as a starting inventory until the full dependency, vendored-code and asset audit is complete.


## One-task continuation boundary (when instructed to finish the legal review)

If the owner provides a prompt to finish the repository legal review, that is the **only task**. Do not start feature development, UI work, provider debugging, APK/build work, dependency upgrades, refactors, branding redesign, release publishing or unrelated cleanup.

Allowed scope:
- inspect repository history, source headers, bundled resources, provider/extension files and the actual Gradle-resolved dependency graph;
- verify licences and attribution against authoritative upstream source/release records;
- update only `NOTICE.md` and `THIRD_PARTY_NOTICES.md` with evidence-backed findings, exact source links, licence texts/attribution requirements and clearly labelled unresolved items;
- report any item that cannot be verified instead of guessing.

Not allowed:
- editing Android/Kotlin/Java/JavaScript application source, resources, providers, Gradle files, version catalog, package identity, signing, CI workflows or APKs;
- adding, removing or upgrading dependencies;
- changing app behaviour or attempting to "fix" unrelated technical issues;
- claiming legal clearance, permission, or licence compatibility without evidence.

Execution order:
1. Sync the latest `main` and state the exact starting SHA.
2. Inventory the full Gradle-resolved graph for the actual app variants, plus plugins, vendored code, fonts, images, icons, provider scripts and bundled files.
3. Verify each item from authoritative upstream sources. Preserve exact notices and source revisions.
4. Update only the two legal documentation files listed above.
5. Run a diff check proving no application/build/CI files changed. Do not build an APK.
6. Commit the documentation-only result to `main`; report the final full SHA, changed files, evidence links, and a short list of anything still blocked.
7. Stop. Do not suggest or begin another task unless the owner asks.

If an upstream licence or permission cannot be found, leave that component marked **UNVERIFIED — DO NOT CLAIM CLEARED**. Do not remove it, replace it, or change code without the owner's separate approval.

## Owner's instruction

The owner is not asking for a fresh app or an upstream replacement. Continue the existing Novel Intent project from its latest GitHub state. Ask before any destructive, identity-changing, broad refactor, or compatibility-breaking action.
