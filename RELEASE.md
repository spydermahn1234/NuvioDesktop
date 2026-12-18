# NuvioDesktop release plan: one coherent app (Spyder)

Written 18 Dec 2026 with Nick, from a design review of eleven screens. The rules are in `DESIGN.md`. This file is the
order of work to apply them.

## The goal

A stable build for Nick's sofa. Every screen looks like one app: the home look, white only, square, the same frame.
Nick and his girlfriend can pick something and watch it with one remote and no surprises.

## Feature freeze

**From 18 Dec 2026 there are no new features until phase 6 is ticked.** `ROADMAP.md` waits. The Spyder Forge and the
Brain bridge take work from this file first: the first unticked phase. Bug fixes are allowed at any time.

Rules for every phase:

- Follow `DESIGN.md`. If a phase needs a rule that is not there, add the rule to `DESIGN.md` in the same commit.
- **Cut means hidden, not deleted.** A cut feature goes behind its settings switch, off, and leaves the menus. Its
  code stays, so it can come back after the release.
- Every phase adds its CHANGELOG line under `## Unreleased` and its checks to `TESTING.md` under a new
  `## Release: <phase> (<date>)` heading. Things only the TV can prove get `(must)`.
- Give Nick no more than 15 checks at a time.
- New files go on CLAUDE.md's fork-UI list with a `fork:home-style` marker, as the earlier home-look work did.
- Tick a phase's box here in its last commit.

| # | Phase | Size |
|---|---|---|
| 1 | Foundations: one set of tokens, the frame everywhere | Small |
| 2 | Components: one of each | Medium |
| 3 | Fixes on screens already in the home look | Medium |
| 4 | Port Live TV, YouTube and Music | Large |
| 5 | Cut and clean | Small |
| 6 | Sofa week | One week of use |

---

## 1. Foundations

- [ ] Done

**Why:** today there are three ink sets and two header positions. Everything after this phase builds on one set.

**What:**

1. Merge `HomeStyleInk` (`HomeStyleBrowse.kt`) and the Dark `ShelfPalette` inks into `HomeStyle`. Use Soft 78%,
   Dim 60%. Delete `HomeStyleInk`.
2. Add a type scale to `core/ui/HomeStyle.kt`: `HomeType.Title` 56, `Item` 28, `Body` 17, `Label` 15, `Crumb` 17,
   `Hint` 13 (`DESIGN.md` section 3). Replace loose `fontSize` values in home-look files with these.
3. Shelf home hero: put its breadcrumb and clock at the `HomeFrame` position (today about 37 dp lower than on other
   screens).
4. Player: use `ShelfClock` for the clock (today all bold).
5. One format helper for episodes (`S4 E7`) and use it in What to watch (today `S04E07` there).
6. One separator constant (` · `). Replace `•` in Discover's breadcrumb.

**Decided:**
- "Colour from the art" stays off for the release (it is an accent).
- Paper theme is not part of the release look. Leave it as it is, off.

## 2. Components

- [ ] Done

**Why:** each screen has its own copy of tabs, cards, rows and search. One of each gives the same focus and spacing
everywhere.

**What:** in `core/ui/`, following `DESIGN.md` sections 4 and 5:

1. `HomeTabs`: spaced capitals, white underline on the focused tab, Dim on the rest. Optional count ("MOVIES 101").
2. `HomeCard16x9`: picture, 2 dp focus line on its bottom edge, title **under** the picture, meta line, progress bar
   12 dp under the picture.
3. `HomeListRow`: 4 dp left bar and Focus fill on focus; left, middle and right slots.
4. `HomeSearchField`: square, black, white line on top, mic at the right.
5. `HomeKeyStrip`: the A–Z strip from the Music home, made square; space at the left, mic and delete at the right.
6. `HomeLogoRow`: fixed boxes of the same width, logos tinted white and centred, text title when a logo is missing or
   too dark, progress bars on one baseline.
7. `HomeNavBar`: the top bar with the label of the focused icon under it. The same on every top-level screen.

**Decided:**
- Title under the picture, not inside it. Library changes to match What to watch.
- Use the new components in Library, What to watch and Sources in this phase. The ports in phase 4 use them too.

## 3. Fixes on screens already in the home look

- [ ] Done

**What:**

- **What to watch:** one hint line (today two, and Details is in both). Remove "You're on S3 E3" (it repeats
  "Next S3 E3").
- **Shelf home:** the logo row uses `HomeLogoRow`. The Continue count is the same number as Library's.
- **Sources:** show a status only when a source is not ready. Remove Close from the top row (Back closes). Only one
  row shows focus (clear the mouse hover when the remote moves). Sort "low-quality group" sources last, with no
  label. Fill the empty middle with size and language, or narrow the columns.
- **Player:** remove the "RTX HDR" text in the corner. Balance the bottom bar: move Episodes, Watch party and Mini
  player into More, so there are three words each side of the transport keys. Lift subtitles when the controls show.
- **Library:** tabs above the filters. Continue watching hides items not touched for 60 days (Hold OK › Show all).
- **Settings:** the big title says "Settings". Align the lower groups (Account, System, More to watch) to one top
  line. Merge "Home Layout" and "Layout", or rename them so the difference is clear.
- **Discover:** hide a fact that has no value (`IMDB N/A`).
- **Search drop-down:** square, `HomeSearchField`; the "Clear history" button square.

## 4. Port Live TV, YouTube and Music

- [ ] Done

**Why:** these three screens are a second app (purple, pills, glass, a serif, a gradient). This is the largest gap.

**What:** keep each screen's structure. Change its skin.

- **Live TV:** black page (no blurred gradient), the frame header ("HOME / LIVE TV" and the clock), `HomeTabs` in
  place of the chip row, square panels with the top line, `HomeListRow` for Favourites and Next up, `HomeCard16x9` for
  the pick, white focus, hint line ("OK WATCH · ▶ SOMETHING ELSE · BACK HOME"). Scores in Soft, not yellow.
- **YouTube:** frame header with the clock, `HomeTabs` for Home, Subscriptions, History, Channels, Playlists, square
  thumbnails, spaced-capital meta, "Hold OK" for the item menu in place of "⋮", hint line.
- **Music home:** the screen title style in place of the serif, black page in place of the glow, content starts under
  the header (no empty top), `HomeTabs` in place of the three-icon sub-nav, `HomeKeyStrip`, square Recent chips.

**Decided:**
- The Now Playing stage, album, artist and Shelf music pages are not in this phase. They are fork UI with their own
  design. Check them against `DESIGN.md` in phase 6 and list gaps only.

## 5. Cut and clean

- [ ] Done

**What:**

1. **What to watch modes:** keep Three cards, Ends by and Coin toss. Hide Three questions, Knockout, The map,
   Channel flick and The pile (switches off).
2. **Live TV tabs:** keep Home, Sport, Films, TV shows, Tonight and Following. Hide the others. Remove the duplicate
   (Films and Movies are both there).
3. **Data hygiene** (`DESIGN.md` section 7): one `cleanChannelName` rule that strips codec and quality tags
   (`HEVC`, `HB`, `UHD`, `FHD`, `(1080…`, `Atm…`) and feed codes (`AU (STAN 07)`), with a test. Remove "MPV" and
   "Click" from screen text.
4. **Words for a remote:** search all home-look strings for "click" and "tap"; change to OK / Hold OK.
5. Empty, loading and error states for Library, Live TV, YouTube and Sources: the frame, one line in Soft, no spinner
   in the middle of an empty black page.

**Decided** (suggested on 18 Dec; Nick edits here if wrong):
- The modes and tabs above. Anything hidden comes back after the release only if it was missed in the sofa week.

## 6. Sofa week

- [ ] Done

**What:**

1. Nick uses the build for one week of normal evenings.
2. A screenshot of every top-level screen goes through the Spyder Forge screenshot review against `DESIGN.md`'s
   "Check before you finish a screen" list.
3. Test the 13 sp hint line from the sofa. If it is hard to read, change `HomeType.Hint` to 15.
4. Each time Nick hesitates, presses the wrong key or sees something odd, it goes in `TESTING.md` as a check.
5. Fix what the week finds. Then tick this box. The freeze ends and `ROADMAP.md` continues.

---

## The review this came from (18 Dec 2026)

Screens reviewed: What to watch, Shelf home hero, Sources, Player, Search drop-down, Discover, Library, Live TV,
YouTube, Music home, Settings.

- **Strong:** What to watch, Sources, Library and Settings. Calm, symmetric, clear. The "Finish by" and "Bed at" lines
  are the best ideas in the app.
- **Main problem:** three looks in one app. The home look; a purple, rounded, glass look (Live TV, YouTube, Search
  drop-down); and a serif glow look (Music home).
- **Second problem:** too many choices. Eight ways to choose on What to watch, more than sixteen tabs on Live TV, ten
  filters on Library.
- **Third problem:** raw data shows to the user (codec tags, feed codes, `N/A`, tool names, debug text).
