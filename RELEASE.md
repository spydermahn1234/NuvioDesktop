# NuvioDesktop release plan: the new look (Spyder)

Written 22 Dec 2026. It replaces the plan of 18 Dec (the "home look": white, square, spaced capitals), which Nick
dropped: "a whole new UI, starting from scratch". Nothing of the old look has to stay. The rules are in `DESIGN.md`.
The pictures to build to are the canvas **Nuvio from scratch**, page *Copacetic style*:
https://claude.ai/artifact/DcqekoV96pgAnRy27wu79W

## The goal

Nuvio looks like the Kodi skin Copacetic: full-screen fan-art, one very heavy word in focus among very thin ones, one
pink, and flat black (OLED) or light pages. It is cinematic: the art is the screen, and everything that moves glides.

**Done when:** every screen below follows `DESIGN.md`, and phase 9's review finds no breaks.

**The only look** (Nick, 22 Dec): this is the only view Nuvio will use from now on. The original Nuvio UI and the Shelf
home UI are removed in the end (phase 10). Until then they stay only so that a screen which is not ported yet still works:
do not improve them, do not add settings for them, and do not make a new screen that can fall back to them.

## Rules for every phase

- Until phase 10 is ticked there are no new features: the Spyder Forge and the Brain bridge take the **first unticked
  phase here**, not a ROADMAP.md feature. Bug fixes are fine at any time.
  Two exceptions: ROADMAP.md's features 12 to 19 are being built now (Nick, 23 Dec), and the title that fills up with the names
  at the edges is built (Nick, 24 Dec; canvas page *Title and edges*; not yet tried on the TV).
- Code goes in the feature's own `fanart` files, marked `fork:fanart-look`, drawn with the shared parts in
  `features/home/fanart/` (`FanartLook.kt`: inks, type, facts, clock; `FanartViews.kt`: the list, strip, grid and
  billboard; `FanartArt.kt`: the art layer). Do not copy them; make a missing part there.
- The gate is `fanartLookOn()`. Off, every screen is what it was. A screen that is not done yet keeps the home look.
- Behaviour stays: a phase changes how a screen looks and moves, not what its actions do. Rules are pure and tested
  (`Fanart*Rules`), and each screen gets a render test that writes `fanart_*.png`.
- Each phase adds its CHANGELOG line, its checks in `TESTING.md` (one or two `(must)`, 15 or fewer) and its new files to
  CLAUDE.md's fork-UI list, and ticks its box here in its last commit.

| # | Phase | Size |
|---|---|---|
| 1 | Home, Films and Series, a title's page | Done 22 Dec |
| 2 | Live TV | Done 22 Dec |
| 3 | Search and Discover | done 23 Dec, not yet tried on the TV |
| 4 | Settings | done 23 Dec, not yet tried on the TV |
| 5 | Player controls and the pause screen | done 23 Dec, not yet tried on the TV |
| 6 | The full details page and Sources | done 23 Dec, not yet tried on the TV |
| 7 | What to watch | Done 22 Dec |
| 8 | Music and YouTube | done 23 Dec, not yet tried on the TV |
| 9 | Dialogs, menus, top bar; remove the old looks' switches; review every screen | Medium |
| 10 | Remove the original Nuvio UI and the Shelf home UI | Large |

## 1. Home, Films and Series, a title's page

- [x] Done (22 Dec 2026; not yet tried on the TV)

The Home line (Films / Series / Live TV / What to watch / Music / YouTube / Discover / Search / Settings), one row of
titles as List, Strip, Grid or Billboard, the title's page with one action in focus, the gallery, the OLED and light
themes, and automatic darkening of the art. **Decided** (Nick, 22 Dec): one row at a time, starting on Continue
watching; Left and Right go to the next row.

## 2. Live TV

- [x] Done (22 Dec 2026; not yet tried on the TV)

`features/iptv/FanartTv*.kt`. Groups / the channels / Guide, side by side; Left and Right go between them (Nick approved the
mockup, canvas page *Live TV*). **Decided** (Nick, 22 Dec): the picture is what is playing on the channel, a film's or a
series' fan-art from TMDB, else the channel's logo. The Stages (Tonight, sport, scores, films) stay as they were behind
Groups > Pick for me. Still to do: the channel list over the live picture belongs to phase 5 (the player), and the Stages'
own screens to phase 9.

## 3. Search and Discover

- [x] Done (23 Dec 2026; not yet tried on the TV)

`features/search/fanart/*`. Mockup: canvas page *Search and Discover*. Search is one heavy line that the keyboard, the phone,
voice and the letters all fill, with the results as leaning slices of their pictures. Discover is Films / Series (Home's
screen with Discover's rows) and **Make your own**: its browser as a sentence whose words are turned. Not in the sentence on
purpose: studios, networks, certificates, ratings and tags of the old filter bar; phase 9 decides if any comes back.

## 4. Settings

- [x] Done (23 Dec 2026; not yet tried on the TV)

`features/settings/FanartSettings.kt`. Mockup: canvas page *Settings*. The groups on one line, their pages as the list, a page
as names with their values after a pink slash; anything typed finds a setting. Every page is made of the same rows, so all of
them came over at once. Left for phase 9: dialogs opened from Settings, and what a page draws itself (the addons table, the
keys, the local library's folders, the theme's colours), which is only larger and lighter now.

## 5. Player controls and the pause screen

- [x] Done (23 Dec 2026; not yet tried on the TV)

`player-ui/fanart.js` and `fanart.css`, joined to controls.js and controls.css by `NativePlayerBridge`; the default layout
(Nick approved the mockup, canvas page *Player*). **Decided** (Nick, 23 Dec): Up pauses and shows who is on the screen; it
replaces the layout in use. Still in the old look, borrowed as they are: watch party, stream info, timestamps, the colour
panel, the player menu, YouTube's comments, the opening screen and the cards (phase 9 and the last polish).

Paused: "Paused" top left, the title very heavy bottom left, "41 mins left / Ends at 22:51", one thin line with the played
part in pink. Playing controls: the same frame with the tools as words. In `controls.css` / `controls.js` as a fifth
layout (`DesktopHudLayout.Fanart`), so the other layouts stay.

## 6. The full details page and Sources

- [x] Done

Seasons and episodes as the list with the episode's still as the art; cast, trailers and more like this as strips;
Sources as the list with quality, size and language as facts.

`features/details/fanart/` and `features/streams/fanart/`. Marking watched, a random
episode, the recap, awards and companies came on 23 Dec under **More** and in Facts. The rating, comments, the
lists of connected services, the theme tune, downloading by itself, and the scores and filler marks of episodes followed
the same day (`FanartDetailsExtras.kt`), as Nick asked. Nothing is known that only the old page does. Nick tried Details,
Sources and YouTube on the TV on 23 Dec: they work.

## 7. What to watch

- [x] Done (22 Dec 2026, before phases 3 to 6 at Nick's request; not yet tried on the TV)

`features/tonight/FanartTonight*.kt`. Tonight's three titles as three pictures cut by a slash, the other ways to choose as a
line along the foot, and all seven other modes. The rules underneath are the modes' own; the old mode screens stay until
phase 10.

## 8. Music and YouTube

### Music

- [x] Done (22 Dec 2026, before phase 3 at Nick's request; not yet tried on the TV)

`features/music/fanart/` has the new pages and the Stage; the Stage's own rule stays: symmetry, and nothing moves or
resizes with content. **All the details** (the lenses of the old album and artist pages) followed on 23 Dec 2026
(`FanartMusic*Details.kt`); the old pages are not opened by the look any more and go in phase 10.

### YouTube's lists

- [x] Done

YouTube's lists, in the look.

## 9. The rest, and the review

- [x] Done (25 Dec 2026; depth in two layers, in 3, is an extra and was not made)

1. ~~Dialogs, menus, messages and the top bar in the look.~~ Done 23 Dec 2026, not yet tried on the TV (canvas page *Menus and
   dialogs*). The last parts (the player's
   older panels and cards, the profiles, the Library's quick menu, the drop-downs) followed the same day.
2. ~~Remove what the new look replaced from Settings; the new look always on; one page for the keys; no Random Play.~~ Done
   23 Dec 2026, not yet tried on the TV. The stores keep the old values; the code behind them goes in phase 10. The accent
   colour, fonts, poster cards and page theme stay until the pages below are ported.
   Nick chose the pages that get the look next (23 Dec). Done: Library, folders and See all; people, studios and badges;
   trailers on Home; the Calendar; Music's All the details; Pick for me in Live TV. `DownloadsScreen` is not used by anything (downloads are a page of Settings, in the look
   already). Games was removed instead (Nick, 23 Dec: not needed). Live TV's questions (Fewer channels) followed on 24 Dec, not
   yet tried on the TV (canvas page *Fewer channels*): no page of the old look is left to port.
   The six extra views of the stages go with the stages in phase 10, and so do the tests that click through the old Live TV
   pages by their words (`IptvOnNowScreenTest`, `IptvScreenTest`, `IptvLineupScreenTest`, `IptvTriageScreenTest`): the look is always on now.
3. The motion (Nick, 23 Dec: "buttery smooth and mind blowing"; his choices from the motion lab: one cut for each key, all five
   cuts, as strong as in the lab). ~~Smoothness everywhere, then Home.~~ Done 23 Dec 2026, not yet tried on the TV.
   ~~The cuts on the other screens.~~ Done 24 Dec 2026, not yet tried on the TV. Next: depth in two layers from real fan-art (the
   subject-finding network in `backdrop-framing/`; try it on real pictures before promising it).
4. ~~Premiere: the Auditorium, the pre-show and what follows the film in the look, and the way in through the letters of the
   title.~~ Done 23 Dec 2026, not yet tried on the TV (Nick's choices: only the new hall; ask on the film's page; people, sounds,
   seats and tickets stay). The parameter `AuditoriumTheme` of the crowd's rules goes in phase 10.
5. ~~A screenshot of every screen goes through the review against `DESIGN.md`; fix, then review again.~~ Done 25 Dec 2026 on the
   test pictures of every screen and the player's own check (`scripts/fanart-hud/check.py`); not on the TV.

## 10. Remove the old UIs

- [x] Done (24 and 25 Dec 2026, Nick: "Remove old ui", "Finish the new look"; CLAUDE.md has the list). Left: the pages before Home (sign-in,
  Who's watching, Add profile), still in the look of before (the first-run wizard is the show since Dec 29); on purpose the old layouts inside `controls.js` (nothing can choose them), and `AuditoriumTheme` (old tickets name it).

Only after Nick has used the new look on the TV for every screen and says so. One commit per screen, so one can be put back.

1. **Shelf home:** `ShelfHome.kt` and its overlays, poster row, logo strip, Paper theme and details page; the
   `fork:home-style` screens. Keep what the new look is built on, and move it to `features/home/fanart/` first: the row model
   (`ShelfHomeModel`), cards, times, folder items, mixes, evening, art sets, accent, theme tunes, art lights, the picture
   grids and the details hand-off.
2. **Original Nuvio UI:** the classic home, details, library, search, settings chrome, sidebar and top bar.
3. After this, a merge from UmbraProjects conflicts on every screen that was removed. Write in CLAUDE.md which files are
   gone, so that a merge drops upstream's changes to them and keeps only the engine (player, addons, streams, sync).
4. Tick this box. Then `ROADMAP.md` continues, and Nuvio Remote gets the look first.

## Kept from the plan of 18 Dec

Still wanted, taken with the screen they belong to: plain and factual words; hide a value that is missing; strip codec and
feed codes from channel names; Continue watching counts that agree; the UK region and English titles first on Trending and
Discover; empty frames in place of spinners; soft UI sounds on the big moments (one switch).
