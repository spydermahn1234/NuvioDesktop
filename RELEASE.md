# NuvioDesktop release plan: one coherent app (Spyder)

Written 18 Dec 2026 with Nick, from a design review of eleven screens and four rounds of questions. The rules are in
`DESIGN.md`. This file is the order of work to apply them.

## The goal

The sofa build: every screen looks like one app (the home look: white only, square, one frame), the motion is
impressive, and the words are plain. Nick and his girlfriend pick and play with one remote and one shared profile.

**Done when:** every screen passes the Spyder Forge screenshot review against `DESIGN.md` (Nick, 18 Dec). Phase 7
runs that review.

**Builds:** Nightly, built locally as now. No separate Stable channel.

**Not in this release:** the phone app (Nuvio Remote) gets the home look afterwards, in its own pass.

## Feature freeze

**From 18 Dec 2026 there are no new features until phase 7 is ticked.** `ROADMAP.md` waits. The Spyder Forge and the
Brain bridge take work from this file first: the first unticked phase. Bug fixes are allowed at any time. Motion,
sound and the title sequence are part of this plan, not new features.

Rules for every phase:

- Follow `DESIGN.md`. If a phase needs a rule that is not there, add the rule to `DESIGN.md` in the same commit.
- **Hide means hidden, not deleted.** A hidden feature is switched off and leaves the menus and Settings search. Its
  code and its setting stay, so it can come back after the release.
- Every phase adds its CHANGELOG line under `## Unreleased` and its checks to `TESTING.md` under a new
  `## Release: <phase> (<date>)` heading. Things only the TV can prove get `(must)`.
- Give Nick no more than 15 checks at a time.
- New files go on CLAUDE.md's fork-UI list with a `fork:home-style` marker, as the earlier home-look work did.
- Large phases are split into one Forge mission per screen.
- Tick a phase's box here in its last commit.

| # | Phase | Size |
|---|---|---|
| 0 | Pick the font | Nick, one board |
| 1 | Foundations: tokens, frame, font, hide the old look and unused extras | Medium |
| 2 | Components: one of each | Medium |
| 3 | Fixes on screens already in the home look | Medium |
| 4 | Port Live TV, YouTube and every music page | Large |
| 5 | Motion and sound | Large |
| 6 | Clean: words, data, loading | Medium |
| 7 | Review every screen | Review |

---

## 0. Pick the font

- [x] Done

**What:** a design board with the same three screens (What to watch, Library, Sources) in three candidate sans fonts,
each with a heavy weight for titles and a regular for spaced capitals. Nick picks one. Record it in `DESIGN.md`
(Decided and section 3). Check its licence allows bundling; add it under `licenses/`.

**Decided** (Nick, 18 Dec): **Schibsted Grotesk**, from the board "Nuvio font board"
(https://claude.ai/artifact/A7fJ3JoQvSNbqacPmyYwoY; Geist and Archivo were the other two). SIL Open Font Licence, so
it can be bundled. Phase 1 adds the font files and the licence.

## 1. Foundations

- [ ] Done

**Why:** today there are three ink sets, two header positions, and settings that bring the old look back. Everything
after this phase builds on one base.

**What:**

1. **Tokens.** Merge `HomeStyleInk` (`HomeStyleBrowse.kt`) and the Dark `ShelfPalette` inks into `HomeStyle`
   (Soft 78 %, Dim 60 %). Delete `HomeStyleInk`.
2. **Type.** Bundle Schibsted Grotesk (Regular, SemiBold, ExtraBold TTFs in `composeResources/font/`, the OFL text
   in `licenses/`). Add `HomeType` to `core/ui/HomeStyle.kt`: `Title` 56, `Item` 28, `Body` 17, `Label` 15,
   `Crumb` 17, `Hint` 13, all in Schibsted Grotesk. Replace loose `fontSize` values in home-look files.
3. **Frame.** Shelf home hero: breadcrumb and clock at the `HomeFrame` position (today about 37 dp lower). Player
   clock: `ShelfClock`.
4. **Formats.** One helper for episodes (`S4 E7`; What to watch shows `S04E07` today). One separator constant
   (` · `); replace `•` in Discover's breadcrumb.
5. **One look only.** Hide the accent picker, the font picker, the Paper theme and the Home look everywhere switch.
   Force the home look on and Paper off for the release. Keep "Colour from the art" off and hidden.
6. **One profile.** Start straight into the shared profile; no picker at start.
7. **Hide the extras Nick does not use** (switch off, remove from menus and Settings search):
   - Lights: Film hooks, Goal lights, Beat lights, Lights follow the home's art.
   - Live TV: Brakes, Starting soon reminders, Just ask (AI), Overnight weeding.
   - Home: Trailers behind the art.
   - Music: Side A, side B; Your Year in Nuvio.

**Decided** (Nick, 18 Dec): these stay visible and on as they are: The Auditorium, Era idents, Intermission,
Watch-along, Theme tunes on Home, Live score pop-ups.

## 2. Components

- [ ] Done

**Why:** each screen has its own copy of tabs, cards, rows and search. One of each gives the same focus and spacing
everywhere, and one place to add motion in phase 5.

**What:** in `core/ui/`, following `DESIGN.md` sections 4, 5 and 8:

1. `HomeTabs`: spaced capitals, white underline on the focused tab, Dim on the rest. Optional count ("MOVIES 101").
2. `HomeCard16x9`: picture, 2 dp focus line on its bottom edge, title **under** the picture, meta line, progress bar
   12 dp under the picture, an empty-frame state for loading.
3. `HomeListRow`: 4 dp left bar and Focus fill on focus; left, middle and right slots.
4. `HomeSearchField`: square, black, white line on top, mic at the right.
5. `HomeKeyStrip`: the A–Z strip from the Music home, made square; space at the left, mic and delete at the right.
6. `HomeLogoRow`: fixed boxes of the same width, logos tinted white and centred, the title as text when a logo is
   missing or too dark, progress bars on one baseline. The Shelf home keeps logos in its lower row.
7. `HomeNavBar`: the top bar's icons, with the focused icon's name under it. The same on every top-level screen.
8. `HomeEmptyFrame`: the loading frame (Tile grey, square) used by the cards, rows and logo boxes.

**Decided** (Nick, 18 Dec): title under the picture, never inside it (Library changes to match). Nav keeps its icons
and names the focused one.

## 3. Fixes on screens already in the home look

- [ ] Done

**What:**

- **What to watch:** keep Three cards, Ends by and Coin toss; hide Three questions, Knockout, The map, Channel flick
  and The pile. One hint line (today two, with Details in both). Remove "You're on S3 E3" (it repeats "Next S3 E3").
  Rename the title to plain words ("What to watch").
- **Shelf home:** the logo row uses `HomeLogoRow`. The Continue count is the same number as Library's.
- **Sources:** show a status only when a source is not ready. Remove Close from the top row (Back closes). Only one
  row shows focus. Sort "low-quality group" sources last, with no label. The middle shows audio, file size and
  language ("AAC 5.1 · 12.4 GB · EN").
- **Player:** remove the "RTX HDR" corner text. Bottom bar: Subs, Audio and Episodes to the left of the transport
  keys; Volume and More to the right. Watch party and Mini player go into More. Lift subtitles when the controls show.
- **Library:** tabs above the filters. Continue watching hides items not touched for 60 days (Hold OK › Show all).
- **Settings:** the big title says "Settings". Align the lower groups (Account, System, More to watch) to one top
  line. Merge "Home Layout" and "Layout" into one page, "Home screen".
- **Discover:** hide a fact that has no value (`IMDB N/A`). Trending and Discover ask for the UK region and put
  English-language titles first.
- **Search drop-down:** square, `HomeSearchField`; "Clear history" square.
- **Mouse:** a remote key clears the mouse hover mark everywhere.

## 4. Port Live TV, YouTube and every music page

- [ ] Done

**Why:** these screens are a second app (purple, pills, glass, a serif, a gradient). This is the largest gap.

**What:** keep each screen's structure. Change its skin. One Forge mission per screen, in this order:

1. **Live TV:** black page (no blurred gradient), the frame header ("HOME / LIVE TV" and the clock), `HomeTabs` with
   six tabs only (Home, Sport, Films, TV shows, Tonight, Following; the rest hidden, the Films/Movies duplicate gone),
   square panels with the top line, `HomeListRow` for Favourites and Next up, `HomeCard16x9` for the pick, white
   focus, hint line ("OK WATCH · ▶ SOMETHING ELSE · BACK HOME"). Scores in Soft, not yellow.
2. **YouTube:** frame header with the clock, `HomeTabs` (Home, Subscriptions, History, Channels, Playlists), square
   thumbnails, spaced-capital meta, Hold OK for the item menu in place of "⋮", hint line.
3. **Music home:** the screen title style in place of the serif, black page in place of the glow, content starts under
   the header, `HomeTabs` in place of the three-icon sub-nav, `HomeKeyStrip`, square Recent chips.
4. **Music album page**, then **artist page**, then **Shelf**: frame header and hint line, square panels and tiles,
   `HomeTabs` for the lenses, white focus, square tags in place of the Edit and Lossless pills.
5. **Now Playing stage (last):** square panels, white type, the visualisers, Beat Grid, Song Map and turntable drawn
   in white and greys. The album cover stays in colour (it is a picture).

**Decided** (Nick, 18 Dec):
- All music pages are in this phase, white everywhere, visualisers included.
- The stage keeps its own rules: symmetry, and nothing moves or resizes with content.
- The showpieces (Auditorium hall, Era idents, Intermission card, Your Year story) keep their colours. Only their
  text, buttons and hints change to the home look, in this phase.

## 5. Motion and sound

- [ ] Done

**Why:** Nick wants the motion to be super impressive. It comes after the ports so it is built once, on stable
screens, through the phase 2 components.

**What** (`DESIGN.md` sections 11 and 12):

1. `core/ui/HomeMotion.kt`: the durations, curves and `FocusScale` (1.04). Nothing animates outside it.
2. **Focus that flows:** in `HomeTabs`, `HomeCard16x9`, `HomeListRow`, `HomeLogoRow` and `HomeNavBar`: the focus line
   slides, the focused card grows 4 % on its own layer, text cross-fades.
3. **Glides between screens:** every card that opens a page glides its picture into the page's backdrop (extend the
   shelf details glide, `ShelfDetailsMotion.kt`). Back reverses it.
4. **Press play (episodes only):** the title sequence (art fills the screen, logo and "S4 E7 · Episode name" fade in,
   cut to black, about 2.5 s, any key skips). Films: the Auditorium when it is on, a plain start when it is off.
5. **Living backgrounds:** slow drift on backdrops, art cross-fades, the clock's minutes roll.
6. **UI sounds:** soft sounds for the glide, the title sequence and a pick landing on What to watch. One switch,
   UI sounds, on. Generated or short bundled files.

**Decided** (Nick, 18 Dec): big motion everywhere it fits. Some OLED flicker is accepted; fix a bad screen, do not
slow the system. A focused card grows; its neighbours never move.

## 6. Clean: words, data, loading

- [ ] Done

**What:**

1. **Plain words** (`DESIGN.md` section 6): go through every home-look string. Replace playful lines with facts
   ("Off your usual path" → "Different genre"; "New to you, and you like comedy" → "Comedy · New to you"; "One pick
   out of 11,391 channels" → "Pick for now"). Replace "click" and "tap" with OK / Hold OK.
2. **Data hygiene** (`DESIGN.md` section 7): one `cleanChannelName` rule that strips codec and quality tags (`HEVC`,
   `HB`, `UHD`, `FHD`, `(1080…`, `Atm…`) and feed codes (`AU (STAN 07)`), with a test. Remove "MPV" from screen text.
3. **Loading:** every screen that waits (Sources, Live TV guide, YouTube, Library, Discover) shows `HomeEmptyFrame`s
   in place. No spinner on an empty page. Errors are one plain line in Soft inside the frame.

## 7. Review every screen

- [ ] Done

**What:**

1. A screenshot of every screen (each top-level screen, each tab, each dialog, the player with controls, the pause
   screen, a loading state of each) goes through the Spyder Forge screenshot review against DESIGN.md's "Check before
   you finish a screen" list.
2. Fix every break it finds, then review those screens again.
3. Nick tests the 13 sp hint line from the sofa and decides then (15 sp if it is hard to read).
4. When the review finds no breaks, tick this box. The freeze ends and `ROADMAP.md` continues. The phone app's pass is
   the first job after it.

---

## The review this came from (18 Dec 2026)

Screens reviewed: What to watch, Shelf home hero, Sources, Player, Search drop-down, Discover, Library, Live TV,
YouTube, Music home, Settings.

- **Strong:** What to watch, Sources, Library and Settings. Calm, symmetric, clear. "Finish by" and "Bed at" are the
  best ideas in the app.
- **Main problem:** three looks in one app. The home look; a purple, rounded, glass look (Live TV, YouTube, Search
  drop-down); and a serif glow look (Music home).
- **Second problem:** too many choices. Eight ways to choose on What to watch, more than sixteen tabs on Live TV, ten
  filters on Library, and many switches for extras that are not used.
- **Third problem:** raw data shows to the user (codec tags, feed codes, `N/A`, tool names, debug text).
