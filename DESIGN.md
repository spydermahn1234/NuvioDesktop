# NuvioDesktop design system: the home look

Written 18 Dec 2026 with Nick, from a review of eleven screens. This file is the rule book for every screen on
`Spyder`. The release plan that applies it is `RELEASE.md`.

**One look only.** The app is "the home look": black, white, square, spaced capitals, the same frame on every screen.
In code it is `fork:home-style` (`core/ui/HomeStyle.kt`, `core/ui/HomeFrame.kt`). Any screen that does not follow
this file is a bug, not a variant.

## Decided (18 Dec 2026)

| Question | Decision |
|---|---|
| Base look | The home look (Shelf home, Library, Settings, Sources, What to watch, player) |
| Accent colour | **None.** White and greys only. No purple, no theme accent, no glass |
| Corners | **Square everywhere.** Radius 0 on every panel, card, row, chip, key, field and button |
| Gradients | **None**, except the shade behind words on a picture, made with `homeShadeStops` |
| Who it is for | Nick and his girlfriend, on the sofa, with one remote |
| Card titles | Under the picture, never inside it |
| Top navigation | Icons; the focused icon shows its name under it |
| Music pages | All of them move to the home look, the Now Playing stage too |
| Music colour | **White everywhere**, visualisers and the Beat Grid included. Album art stays as a picture |
| Showpieces | The Auditorium, Era idents, Intermission card and Your Year story may keep their own colours (they are shows, like a film). Their text, buttons and hints follow this file |
| Look options | Accent picker, font picker, Paper theme and the Home look everywhere switch are hidden. The home look is the only look |
| Font | **Schibsted Grotesk** (Nick, 18 Dec, from the font board: Geist, Archivo, Schibsted Grotesk). Locked. SIL Open Font Licence |
| Voice | **Plain and factual**, like a TV guide (section 6) |
| Motion | **Big and impressive** (section 11). Nick accepts some OLED flicker; fix it case by case |
| Focus size | A focused card grows about 4 %. Its neighbours do not move |
| Sound | Soft sounds on big moments only (section 12) |
| Mouse | Works, but the remote comes first. Moving the remote clears any hover mark |
| Loading | Empty frames in place of what is coming. Nothing jumps when it fills |
| Profiles | One shared profile. No profile picker at start |
| Content | Trending and Discover use the UK region and English-language titles first |
| Phone app | Not in this release. Nuvio Remote gets the home look after the TV |

## 1. The frame

Every full screen uses `HomeFrameHeader` at the top and `HomeHintLine` at the bottom. Values are in `HomeFrame`.

| Part | Value |
|---|---|
| Left and right margin | `HomeFrame.Side` = 96 dp |
| Space above the breadcrumb row | `HomeFrame.Top` = 52 dp |
| Breadcrumb and clock row | `HomeFrame.CrumbRow` = 52 dp: breadcrumb left, clock right |
| Whole header | `HomeFrame.HeaderHeight` = 178 dp: crumb row, 56 sp title, one line in spaced capitals |
| Space under the header | `HomeFrame.UnderHeader` = 30 dp |
| Key-hint line | One line only, pinned 40 dp from the bottom edge |

Rules:

1. The breadcrumb and the clock are at the same place on every screen. This includes the Shelf home hero.
2. The big title is the name of the screen ("Settings"), not the name of the focused item.
3. The hint line has each action one time only. "Back Close" is in the hint line, not also in a top bar.
4. Content fills the area between the header and the hint line. It starts and ends on the side margins.
5. Use an even number of equal columns, or three equal columns. A centre panel has equal panels on its two sides.
6. Nothing moves or changes size because of content. A missing line keeps its height (see `TitleBlock`).
7. Rows of things that are not the same width (logos) go in boxes that are the same width. Space the boxes, not the
   things.

## 2. Colour

There is one set of inks. Use `HomeStyle` only.

| Token | Value | Use |
|---|---|---|
| `HomeStyle.Panel` | `#000000` | Every background and panel. True black (the OLED flickers on near-black greys) |
| `HomeStyle.Ink` | white | Titles, focused text, focus marks |
| `HomeStyle.Soft` | white 78% | Body text, meta lines |
| `HomeStyle.Dim` | white 60% | Labels, hints, unfocused tabs. The lowest alpha allowed for text |
| `HomeStyle.Rule` | white 14% | Hairlines, progress tracks |
| `HomeStyle.Focus` | white 10% | The fill behind a focused row |

Rules:

1. No colour in the UI. Colour comes only from pictures (posters, backdrops, logos, channel icons, album covers).
   Anything drawn by the app (visualisers, the Beat Grid, the turntable, charts, bars) is white and greys.
2. Text is never below 60% white. Use the Dim token, not a new grey.
3. Red is allowed for one thing only: a danger action (delete, remove). Use the existing danger token.
4. Today there are three ink sets: `HomeStyle`, `HomeStyleInk` (in `HomeStyleBrowse.kt`, Dim 62%, Soft 80%) and the
   Dark `ShelfPalette` (Dim 55%). Merge them into `HomeStyle` (RELEASE.md, phase 1).
5. "Colour from the art" (`ShelfAccent.kt`) breaks the no-accent rule. It stays **off** for the release.

## 3. Type

One sans family (the app font). Spaced capitals use `HomeStyle.CapsSpacing` (0.28 em) through `HomeCaps`.

| Role | Size | Weight | Case | Example |
|---|---|---|---|---|
| Screen title | 56 sp | Heavy | Sentence | "What to watch" |
| Item title | 28 sp | SemiBold | Title as named | "Line of Duty" |
| Body | 17 sp | Regular | Sentence | "New series · Comedy" |
| Label | 15 sp | Regular | Spaced capitals | "S1 E4 · 39M LEFT" |
| Breadcrumb, header line | 17 sp | Regular | Spaced capitals | "HOME / SOURCES" |
| Key hints | 13 sp | Regular | Spaced capitals | "OK PLAY" |
| Clock | `ShelfClock` | SemiBold hour, dim colon, Light minutes | — | "18:05" |

Rules:

1. The font is **Schibsted Grotesk**, weights Regular 400, SemiBold 600 and ExtraBold 800 (Heavy in the table
   means 800). It has no Light: the clock's minutes use Regular 400. Bundle its TTFs in
   `composeResources/font/` and its OFL text in `licenses/` (RELEASE.md phase 1).
2. Use only the sizes in this table. A new size needs a line here first.
3. No serif. The Music home headline changes to the screen title style.
4. The clock is always `ShelfClock`. The player clock too.
5. Test the 13 sp hints from the sofa (RELEASE.md, phase 6). If they are hard to read, make them 15 sp everywhere.

## 4. Shape

1. Every shape is `RectangleShape`. No rounded corners, no pills, no circles. Exception: a person's photo in a cast
   row.
2. A panel over other content is black with the 2 dp white line on top (`homeTopLine`). No border on the other sides.
3. No shadows, no glow, no blur, no glass.

## 5. Focus

Focus is always white. It never uses colour, glow or shadow. A focused card grows about 4 % (`HomeMotion.FocusScale`)
and its neighbours stay where they are. One kind of mark for each kind of element:

| Element | Focused | Not focused |
|---|---|---|
| Card (poster, 16:9 card, logo) | 2 dp white line under the picture; title goes to Ink | Title in Dim |
| List row (sources, settings, channels) | 4 dp white bar at the left, `HomeStyle.Focus` fill | No fill |
| Tab | White text, 2 dp white underline | Dim text |
| Button | White fill, black text | 1 dp white outline, white text |
| Key on the A–Z strip | White fill, black letter | Dim letter, no box |

Rules:

1. Only one item shows focus at a time. A hover mark from the mouse must not stay when the remote moves.
2. The focus line and a progress bar never touch. The progress bar is 12 dp under the card. The focus line is on the
   picture's bottom edge.

## 6. Words and formats

| Thing | Format | Not |
|---|---|---|
| Episode | `S4 E7` | `S04E07`, `4x07` |
| Time left | `40M LEFT`, `1H 5M LEFT` | `40 min left`, `0:40` |
| End time | `FINISH BY 18:46` (Continue), `ENDS 22:53` (picks) | `Ends at 18:46` |
| Separator | ` · ` (middle dot with spaces) | `•`, `|`, `-` |
| Position | `3 OF 27` | `3/27` |
| Keys | `OK PLAY`, `HOLD OK MORE`, `BACK CLOSE` | `Click to…`, `Press Enter` |

Rules:

1. **Plain and factual.** Write like a TV guide: "New series", "Next episode", "Fits before bed", "Nothing on".
   No jokes, no clever lines, no "you" sentences that guess why ("you like comedy"). A short reason is a fact
   ("Comedy · New to you").
2. Write for a remote. "OK", "Hold OK", "Back", arrows. Never "click" or "tap".
3. One fact one time on a screen. Do not show "Next S3 E3" and "You're on S3 E3" together.
4. Use plain words. "Low-quality group" changes to a sort order, not a label.
5. Numbers that count the same thing are the same number everywhere (Continue watching: "1 OF 27" on Home and
   "58" in Library must agree).

## 7. Data hygiene

Never show these to the user:

1. Missing values: `N/A`, `null`, `0`, `—` as a placeholder. Hide the field and keep its height.
2. Stream and codec strings in a name: `HEVC`, `HB`, `(1080…`, `UHD Atm…`. Strip them from channel names.
3. Feed and provider codes: `AU (STAN 07)`, addon IDs.
4. Tool names: `MPV`, `RTX HDR`, `AIOStreams` inside a label. The addon tabs on Sources may keep the addon's own
   name, once.
5. Debug text and overlays.
6. "READY" on every source row. Show a status only when a source is not ready.

## 8. Pictures and blends

1. A picture behind words gets a shade from `homeShadeStops` (black, eased, 24 steps). No other gradient.
2. A logo is drawn in flat white (tinted), in a fixed box, centred in the box. If there is no logo, or it is too dark,
   show the title in the item title style.
3. Unfocused logos and posters dim with the same black wash (`posterDim`), not with grey.
4. While something loads, draw empty frames (Tile grey, square) at the size of what is coming. No spinner on an empty
   page. When the data comes, the pictures fade in over the frames.

## 9. Components

Make each of these one time, in `core/ui/`, and use it everywhere. Phase 2 of RELEASE.md builds the missing ones.

| Component | Status | Where |
|---|---|---|
| Frame header and hint line | Exists | `HomeFrame.kt` |
| Spaced capitals | Exists | `HomeCaps` |
| Clock | Exists | `ShelfClock` |
| Panel with top line | Exists | `homeTopLine` |
| Dialog theme | Exists | `HomeDialogTheme` |
| Picture shade | Exists | `homeShadeStops` |
| Tab bar | To make | Library, Sources, Live TV, YouTube, Music |
| 16:9 card | To make | Library, What to watch, YouTube, Live TV |
| Logo row | To make | Shelf home hero, Discover |
| List row | To make | Sources, Settings, Live TV channels |
| Search field | To make | Search, Settings, Music |
| A–Z key strip | To make (from Music) | Search, Music |
| Top navigation | To make | Every top-level screen |

## 10. Screens

| Screen | In the home look? | Main fixes |
|---|---|---|
| Shelf home | Yes | Header position, logo row boxes, Continue count |
| What to watch | Yes | Fewer modes, one hint line, episode format |
| Sources | Yes | Status only when not ready, one focus, no top Close |
| Player | Mostly | Clock style, balanced controls bar, remove debug text |
| Library | Yes | Tabs above filters, card style, stale items |
| Settings | Yes | Title says Settings, align groups, merge Layout items |
| Discover | Mostly | Hide missing data, separator, nav labels |
| Search drop-down | No | Square, one search field |
| Live TV | **No** | Full port: black, square, fewer chips, clean names |
| YouTube | **No** | Full port: square cards, caps, hint line, clock |
| Music home | **No** | Full port: no serif, no glow, tabs, key strip |
| Music album, artist, Shelf | **No** | Port: square, white, frame header and hint line |
| Now Playing stage | **No** | Port last: white visualiser, square panels; keep its symmetry rules |

## 11. Motion

Nick wants the motion to be **super impressive**. It is still one system: the same timings and curves everywhere, in
`core/ui/HomeMotion.kt` (to make in RELEASE.md phase 5).

The four big moments:

1. **Glides between screens.** The picture travels from the card to the next page and becomes its backdrop (as the
   shelf details glide does now). Back reverses it. Every card that opens a page glides.
2. **Focus that flows.** The white focus line slides from item to item. The focused card grows 4 %. The title and meta
   lines cross-fade to the new item. Tabs slide their underline.
3. **Press play (episodes).** A short title sequence: the art fills the screen, the show logo and "S4 E7 · Episode
   name" fade in, a cut to black, the episode starts. About 2.5 s; any key skips it. Films do not get it: films have
   the Auditorium when it is on, and start plainly when it is off.
4. **Living backgrounds.** Backdrops drift slowly (Ken Burns, no faster than 4 % in 20 s), art cross-fades, the clock's
   minutes roll over.

Rules:

1. Motion never changes the layout. A thing may move, fade or grow on its own layer; it never pushes another thing.
2. Every animation has an exit. Back and any new key press finish or reverse it at once. The remote never waits.
3. Use the `HomeMotion` durations and curves only. A new timing needs a line in that file first.
4. Big motion may cost frames. Nick accepts some OLED flicker (18 Dec). If a screen flickers badly, fix that screen
   (fewer layers, no blur), do not slow the whole system down.

## 12. Sound

Soft sounds on the big moments only, quiet, under the theme-tune volume setting:

- opening a title (the glide), press play (the title sequence), a pick landing on What to watch.
- No sound on focus moves, tabs, Back or errors.
- Sounds are generated or short files in the app, like the interval tune. One switch, **UI sounds**, on.

## Check before you finish a screen

1. The header and hint line come from `HomeFrame`.
2. No colour except in pictures. No purple.
3. No rounded corner.
4. No gradient except `homeShadeStops`.
5. Only the type sizes in section 3.
6. One focus mark, from section 5.
7. Formats from section 6.
8. No item in section 7 shows.
9. Nothing moves when the data changes.
10. The left and right sides are in balance.
11. The words are plain and factual.
12. Loading shows empty frames, not a spinner.
13. It uses `HomeMotion` for every animation.
