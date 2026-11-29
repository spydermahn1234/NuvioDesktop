# Shelf details: a title page to match the Shelf home (Nov 29 2026)

Nick's ask: the classic details page (purple Play pill, rating icon row, cast circles, trailer box on the right) should
match the Shelf home. Mockups: Design canvas "Nuvio Shelf Details — mockups". Nick picked **A · Stage & Shelf**, short
OK on a home card opens this page (hold OK / I still peeks with Info, Continue watching OK still plays), and a
text-first cast row (the focused person's portrait fades in). The trailer plays only on demand.

## Shape

- The home's frame: full-bleed art (`ShelfArt`), left scrim plus the bottom band, crumb top-left
  (`HOME / <ROW> / TITLE`, gaining `/ S1 E3` on a focused episode), `ShelfClock` top-right, colour-aware inks, Dark and
  Paper palettes.
- Hero lane: `ShelfTitleLogo`, the credit line, a series' episode line (`S1 E1 · SECRETS · 47M LEFT`), a three-line
  story, four score cells (IMDB, CRITICS, AUDIENCE, then ENDS or FINISH BY), and Info's pills: Play (Resume S1 E1 /
  Play S1 E5), Trailer, Add to list, Watched, More.
- One tabbed band in the home's row slot: EPISODES · S1, CAST & CREW, MORE LIKE THIS, SAME CAST, COLLECTION, TRAILERS,
  DETAILS (empty tabs hidden), with a `3 OF 10` counter.
- Keys: one root focus with virtual indices. Open on Play. Down: pills, tabs, row; Up back; Up from the pills opens the
  whole story. Left/Right on EPISODES (or `[` `]` anywhere) changes season. OK plays an episode, opens a person or a
  title. Hold OK / I peeks with Info. Back: story, row, pills, out.

## Where it hooks

The first lines of `MetaDetailsScreen` (`fork:shelf-details`): with the Shelf home on, not auto-playing, and a movie or
series that is not local, Live TV or a playlist, it shows `ShelfDetailsScreen` and returns. `App.kt` is untouched.
The row title for the crumb travels in `ShelfHomeMemory.detailsFrom`, set by the home's `openCard`.

## Files (all in `features/home/shelves/`, covered by the existing test filter)

- `ShelfDetailsRules.kt`: pure rules (tabs, labels, counter, crumb, episode line, scores, pills, crew, ledger, the
  focus machine), tested by `ShelfDetailsRulesTest`.
- `ShelfDetailsData.kt`: `rememberShelfDetailsData` (meta, the series action via `seriesPrimaryAction`, episodes and
  their states, same cast, list and watched state) and the play helpers, which call `onPlay` exactly as the classic
  page's Play does.
- `ShelfDetailsBand.kt`: the band's tab header, episode stills, cast and crew columns, trailer thumbs, the ledger.
- `ShelfDetailsScreen.kt`: the frame, hero, pills, story panel, keys and the Info peek.
- Visibility only: `ShelfArt`, `ShelfClock`, `scrimOf`, `MockScrim`, `ShelfTextAreas` (ShelfHome.kt) and `InfoPill`,
  `ScoreCell`, `playShowEpisode` (ShelfInfoOverlay.kt) became `internal`.

## Phases

1. Rules and test, visibility keywords, `detailsFrom` (no UI change).
2. Data and band, in parallel (disjoint files).
3. Screen, the hook, TESTING.md, CHANGELOG, CLAUDE.md.

## Motion (Nov 29, `ShelfDetailsMotion.kt`)

Navigation stays instant (App.kt's NavHost: a route crossfade dropped clicks), so the move happens inside the two
screens, handed over through `ShelfHomeMemory`:

- OK on a home card copies what the frame shows: the card, the backdrop on screen, and (Logos view) the title logo's
  window bounds. The page takes it once (`takeDetailsHandoff`), so coming back from the player does not replay it.
- The page opens on that very picture (keyed by the picture, so the record's card arriving does not fade it) and keeps
  it until its own art moves on. The logo is laid out in its place and drawn where the home had it, then glides up
  (520 ms, one scale by width, kept bottom-left). Credit, episode line, story, scores and pills rise 24 dp one after
  another (delays 120 to 280 ms, 320 ms each); the band rises 60 dp after 220 ms; the title joins the crumb (240 ms).
  Opened from anywhere else, the logo simply rises with the lines.
- Back: keys stop, the page fades (180 ms) while the logo glides home (260 ms), then the home's row rises 40 dp
  back in (280 ms, `returningFromDetails`).

## Risks

- The stream picker shows as a modal (no dock registered); the page takes focus back on `StreamPickerController.closedCount`.
- Checked on a `claude/**` branch with `claude-check.yml` before Spyder, since the cloud cannot compile.
