# Novel Intent — Brand guide

## Brand idea

**Novel Intent** is a modern, reader-first Android novel library built around a sharp, minimal *Sword Intent* identity. Reading comes first; atmospheric obsidian surfaces, glacial silver geometry, and luminous cyan accents support focus without clutter.

**Tagline:** Every story, another path.

### Brand pillars

1. **Reader first** — book covers, titles, chapters, reading progress, and library actions remain immediately scannable.
2. **Sharp and calm** — deep obsidian-navy surfaces paired with crisp silver facets and restrained cyan highlights.
3. **Comfort over spectacle** — long-form reading stays legible, smooth, and customizable with optional Liquid Glass navigation and surfaces.
4. **Open library** — designed for web novels, progression fiction, fantasy, romance, sci-fi, light novels, and local EPUB/PDF readers alike.

## Logo

Primary mark: a faceted glacial-silver open book sliced diagonally from bottom-left to top-right by a luminous cyan-to-white **Sword Intent** beam on a dark obsidian-navy radial backdrop.

- The open book is the primary reading symbol.
- The diagonal light slash represents *intent*—clarity, focus, and momentum through a story.
- Keep the mark on a clean, dark rounded square with generous padding.
- Do not add small lettering inside the app icon.
- Do not stretch, skew, rotate, or recolor the mark arbitrarily.

Assets:
- Repository emblem: [Novel Intent emblem](.github/brand/novel-intent-mark.svg)
- Android adaptive icon background: `app/src/main/res/drawable/ic_launcher_background.xml`
- Android adaptive icon foreground: `app/src/main/res/drawable/ic_launcher_foreground.xml`

## Colour palette

| Token | Hex | Intended use |
|---|---|---|
| Deep Void | `#06080E` | Outer icon gradient and deepest backdrop edge |
| Obsidian Navy | `#0A0F1A` | Primary dark backdrop and base surfaces |
| Elevated Navy | `#16243B` | Icon center glow, elevated panels, and tinted glass bases |
| Glacial White | `#FAFCFF` | Bright upper-page facet and crisp foreground highlights |
| Frost Silver | `#B7C9DF` | Lower-page highlight gradient and muted metallic surfaces |
| Slate Steel | `#445B78` | Shadowed book facets and subtle depth |
| Sword Intent Cyan | `#6CD1FF` | Primary luminous accent, active highlights, and slash origin |
| Ice Glow | `#E0F2FE` | Mid-beam glow and soft active rim accents |
| Spine Azure | `#3B82F6` | Supporting structural blue accent |

Accent hues must never replace accessible text contrast. Never communicate state through colour alone.

## Typography

- **Navigation and controls:** clean sans-serif (Android system / Roboto / Inter-style hierarchy).
- **Reading text:** user-selectable fonts including bundled and custom fonts, with adjustable size, line height, margins, alignment, and optional bionic reading.
- **Keep body text clean:** avoid ornate display styling for chapter text, navigation labels, or practical controls.

## Interface direction

### Library & NeoNexus
- Keep novel covers, titles, unread indicators, and continue-reading progress immediately readable.
- Support calm category packs and organized library tabs without noisy badges.
- Provide clear empty, loading, retry, and update states.

### Search & Discovery
- Prioritize query input, provider attribution, result titles, and crisp cover art.
- Make source/provider identity visible without overpowering novel metadata.
- Provide smooth pagination and clear filter/extension controls.

### Navigation (Liquid Glass)
- Support four selectable bottom navigation styles: **Pill**, **Lens**, **Combined**, and **Classic**.
- Use hardware-accelerated blur/refraction gracefully (API 31+ `RenderEffect` blur, API 33+ AGSL refraction) with clean fallbacks on older Android versions.
- Never sacrifice scrolling or tab-switching smoothness for glass effects.

### Reader & Speech
- Prioritize uninterrupted chapter reading with customizable themes, fonts, text replacements, dictionary lookup, and offline/online translation.
- Support Edge TTS and Android TTS with voice selection, speed, pitch, sentence gap, and seamless chapter playback.

## Voice and writing

Use concise, warm, plain-language copy. Subtle literary phrasing fits brand headers; practical UI controls stay direct.

Good:
- "Continue reading"
- "Your library"
- "Update center"
- "Choose a reading theme"

Avoid:
- Overly cryptic jargon for basic controls.
- Claims that every third-party source is always reachable or permanently compatible.
- Presenting mockups or older screenshots as captures of the current UI.

## Naming and attribution

Use **Novel Intent** as the fork's product name and **Every story, another path.** as its tagline.

Describe the codebase as an independently maintained fork of QuickNovel by LagradOst. Keep upstream attribution, GPL-3.0 licence terms, and component notices intact. This branding does not imply endorsement by the upstream maintainers.
