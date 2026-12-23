# NuvioDesktop roadmap (Spyder)

> **Feature freeze from 18 Dec 2026, kept for the new look (22 Dec).** Work `RELEASE.md` first (design rules in `DESIGN.md`). Take no feature from this
> file until RELEASE.md's phase 10 is ticked.
>
> **Except features 12–19** (Nick, 23 Dec: "start working on them"): these may be built now, in the fan-art look, beside phases 9
> and 10. The rest of this file still waits.

Written 28 Nov 2026 for the **Spyder Forge** (`Spyder-s-Brain/forge/`). Work it **top down, one feature at a time**
(`autopilot.maxActiveFeatures` is 1). Each feature is one Forge feature mission; the phases below are the suggested
split for the Planner, sized for `maxChangedLinesPerFix` (300 lines) and ordered logic → wiring → UI → docs.

Rules for every feature here:

- **Off by default** behind its own settings switch (its own `nuvio_<name>` store, like `nuvio_auditorium`), so upstream
  and anyone not opting in see Nuvio exactly as before. With it off, nothing new runs.
- Logic lives in `commonMain/**/features/<name>/` with a `*Rules` object and a `commonTest` test, in the shape of
  `features/auditorium/` and `features/watchalong/`. Add the test filter to `windows-build.yml`'s test list
  (that file is in Forge's `neverTouch`: if the Builder can't add it, say so in the report and Nick adds it).
- Every phase that changes behaviour adds its CHANGELOG line under `## Unreleased` and its checks to `TESTING.md`
  under a new `## <Feature> (<date>)` heading, above `# Archived (not testing)`. Anything only the TV can prove gets
  `(must)`. Add the feature's file list to CLAUDE.md's fork-areas list so upstream merges leave it alone.
- The **Decided** lines are Nick's defaults so the Planner doesn't need to stop and ask. If one looks wrong, Nick edits
  it here before the mission starts.
- Tick a feature's box here in its last phase.

| # | Feature | Area | Repo(s) |
|---|---|---|---|
| 1 | Film hooks for Switchboard | House & lights | NuvioDesktop, then Switchboard |
| 2 | Your Year in Nuvio | Music, films and series | NuvioDesktop |
| 3 | Intermission | Films & series | NuvioDesktop |
| 12 | You know this face | Player | NuvioDesktop |
| 13 | Whole career | Films & series | NuvioDesktop, after #12 |
| 14 | Living wall | Screensaver | NuvioDesktop |
| 15 | The thread | Films & series | NuvioDesktop |
| 16 | The original | Films & series | NuvioDesktop |
| 17 | From the page | Films & series | NuvioDesktop, with #16 |
| 18 | Which version? | Sources | NuvioDesktop |
| 19 | Sleep check | Player | NuvioDesktop |
| 4 | Double bill from the phone | Phone remote | NuvioDesktop (desktop + `remote-android/`) |
| 5 | Goal lights | House & lights | NuvioDesktop |
| 6 | Era idents | Films & series | NuvioDesktop |
| 7 | Side A, side B | Music | NuvioDesktop |
| 8 | Remote widget and quick tile | Phone remote | NuvioDesktop (`remote-android/`) |
| 9 | Bedtime handoff | House & lights | NuvioDesktop, then Switchboard |
| 10 | Lyrics light the room | Music | NuvioDesktop |
| 11 | Tonight queue | Phone remote | NuvioDesktop (desktop + `remote-android/`), after #4 |

Features 9–11 were added on 2 Dec 2026 (a Previously-on idea was dropped: Pre-show › Previously on already does it). #9 is small and can go ahead of the open ones above it. Features 12–19 were added on 23 Dec 2026 and moved above #4 the same day: the order of this file is the order of work, the numbers are only names.

---

## 1. Film hooks for Switchboard

- [x] Done

**Why:** chosen 22 Nov as the next feature. Switchboard owns film-night lighting, but it can't tell when a film starts,
pauses or ends, so Nick still presses Movie and All off by hand.

**What:** Nuvio announces film events on the LAN; Switchboard listens and runs a button for each.
Events: `START` (film or episode plays, after the pre-show/Auditorium), `PAUSE`, `RESUME`, `CREDITS` (credits begin:
the post-show or skip-outro marker), `END` (natural end, or Back out of the player), plus `HALL_DIM` / `HALL_UP`
when The Auditorium's house lights move, so the real room dims with the drawn one.

**Decided:**
- Transport: one UDP datagram per event, broadcast to `255.255.255.255:47331` (next to the beat lights' 47330),
  text line `NUVIO1 <EVENT> kind=<film|episode|live> id=<tmdb or imdb id> t=<position s> title=<urlencoded>`.
  Sent 3 times 150 ms apart (UDP on Wi-Fi drops); receivers ignore repeats by `seq=`.
- Live TV, trailers, the YouTube tab and music never send events.
- Switchboard side: a **Film hooks** section with a button picked per event (defaults: START → Movie,
  PAUSE → a new "Pause glow" (all bulbs 25% warm), RESUME → Movie, CREDITS → "Pause glow", END → Morning-style
  "Lights up"). Listening runs in a foreground service only while **Listen for Nuvio** is on.
- DreamView rules in Switchboard's README stand: Movie still owns DreamView; the hooks only press buttons.

**Phases (NuvioDesktop):**
1. `FilmHookRules` + `FilmHookMessage` (encode/decode, repeat filter) and `FilmHookRulesTest`. *Done when:* the test
   round-trips every event and rejects malformed lines.
2. `FilmHookSender` (desktop actual, UDP broadcast) and settings store `nuvio_film_hooks` with a switch in
   Settings > Lights out. *Done when:* the switch saves and reads back; sender is unit-tested with a fake socket.
3. Wire START/PAUSE/RESUME/END from the player runtime (`PlayerScreenRuntimeEffects.kt`, `App.kt`'s
   `onPlaybackCompleted`/`finishFromBack`), CREDITS from the post-show trigger (`PostShowTrigger.kt`), HALL_* from
   `AuditoriumGate.kt`/`AuditoriumClosing.kt`. One `nuvio.log` line per event sent. *Done when:* a test feeds a fake
   playback timeline and gets the right event list.
4. Settings: **Send test events** row, docs, TESTING.md `(must)` lines (START dims the room; Auditorium dims in step).

**Phases (Switchboard, a second mission once Nuvio's are green):**
1. Message parser shared with the Nuvio format, with tests. 2. Foreground listener service and the **Listen for Nuvio**
toggle. 3. Event → button mapping screen and the two new buttons. 4. README › Status and a Film hooks section.

---

## 2. Your Year in Nuvio

- [x] Done

**Why:** it's December. Nuvio keeps a music play log (the Shelf's Recently played / Most played), watch progress and
Trakt/Simkl history. Turn the year into a show on the TV, Spotify Wrapped style: music, films and series.

**What:** Settings > Music (and a card on the music home and the Shelf home in December) → **Your 2026**: a
full-screen, auto-advancing story of about 14–18 slides drawn by Nuvio, in three acts:
- **Music:** minutes listened, top 5 artists (artist fanart), top 5 songs (each plays a 15 s clip as its slide shows,
  through the existing music player), the year's "era" (most-played decade, from the albums' release years), the song
  you played most in one day, first and last plays of the year.
- **Films:** hours watched, number of films, top film genres, most rewatched film, the film you finished latest at
  night, your busiest month.
- **Series:** episodes and hours, top 5 shows (backdrop art), biggest binge (most episodes of one show in one day),
  shows finished this year, the show you started and dropped, your usual viewing hour.

Colours come from each slide's art (`ShelfAccent`). Ends on a summary card (music, films, series side by side).
OK pauses, Left/Right steps, Back leaves. Nuvio Remote shows the current slide.

**Decided:**
- Calendar year, computed locally: no AI, nothing uploaded.
- **Films and series come from a new full-year Trakt fetch**, not `TraktProgressRepository`'s Continue Watching fetch
  (that keeps only the newest play per episode and caps the pages, so rewatches and binge days are lost). Fetch
  `/sync/history/movies` and `/sync/history/episodes` with `start_at`/`end_at` for the year, every page,
  `extended=full` (runtimes, genres); cache the result per profile for the day. Without Trakt, fall back to the local
  watched list and watch progress (dates of the last mark only) and drop the slides that need every play (binge,
  rewatch, busiest month).
- **Music backfill (Nick, 2 Dec):** the play log only started with 1.17.1 (Dec 1), so 2026 needs a **deeper YouTube
  Music History import**: page through all of History (not just the latest three pages), date each heading as well as
  it can (month headings → the middle of that month), never add a song twice. History likely lists a song once, at
  its last play, so imported rows count as one play each: label the music act "from your YouTube Music history and
  Nuvio" when most of it is imported.
- **The play log keeps track length from now on** (`PlayEntry.durationMs`, optional) so minutes listened is real; rows
  without it count the album's track length when known, else 3:30. Raise `PLAY_LOG_MAX` from 3000 to 20000 (or keep
  older years in a yearly summary) so a full year fits.
- The Shelf's Eras view was removed on this branch: the decade comes from the albums' release years (the album page's
  data, cached), not from Eras.
- Fewer than 30 plays in the year → the music act is skipped; fewer than 3 films or 20 episodes → that act is skipped;
  nothing at all → the entry doesn't show.
- Look: dark, big type, the shelf home's spaced capitals and accent slashes. No sharing/export in v1.
- Defaults as built (Dec 3): slides 7 s, lists 9 s, each Top songs clip 15 s fading over 0.8 s at each end (a one-track copy through the music player, never logged as a play or a skip); the summary waits for a key; the decade reads at most 80 album pages a load; the December cards show only with the switch on and something to show; built in 14 phases rather than 8.

**Phases:**
1. `YearRules`: stats from a list of plays and watches (music tops, decade, top day; films' hours, genres, rewatches,
   latest-night film, busiest month; series' tops, binge, finished, dropped, usual hour), with tests.
2. Music data: `PlayEntry.durationMs` written by the play log, the bigger `PLAY_LOG_MAX`, and the deeper History
   import (all pages, month headings dated) behind a "Import the whole year" row in Settings > Music > Play history.
   Tests in `MusicPlayLogTest`.
3. Watch data: `YearHistoryLoader` (the full-year Trakt fetch with paging, runtimes and genres, cached per profile per
   day) and the local fallback; switch `nuvio_year` (off until switched on). Tested with recorded Trakt pages.
4. Slide models and the timeline (three acts, durations, which slides to drop), with tests.
5. The story screen: slides drawn, art and accent, keys. Render test saves `year_*.png` for the screen changelog.
6. Song clips on the music slides, through the music queue, ducked between slides.
7. Entry points (Settings > Music row, December cards on the music home and the Shelf home) and the phone line
   (`YEAR` in `PhoneRemoteProtocol.kt`, a plain slide card in the app). 8. Docs and TESTING.md `(must)` lines.

---

## 3. Intermission

- [x] Done

**Why:** The Auditorium makes starting a film an event; long films have nothing in the middle. Old picture palaces
had an interval.

**What:** for films longer than 2h30, Nuvio offers an intermission near the middle. It picks the longest dialogue gap
(from the subtitles the watch-along already loads) between 45% and 60% of the runtime, and at that point: the picture
fades, the Auditorium hall's curtains close over it (or a plain "INTERMISSION" card without the Auditorium), an
original interval tune plays, a countdown (default 10 min) runs with "Back in 9:41", the house lights come up
(film hooks: `HALL_UP`), and at zero (or OK) everything reverses and the film carries on from the same frame.
The phone shows the countdown and a **Back now** button.

**Decided:** switch in Settings > Pre-show > **Intermission** (off), length 5 / 10 / 15 min, offered (a 10 s
"Intermission coming up, OK to skip" pill) rather than forced. Never for episodes, Live TV or resumes past 60%.
Interval music is generated in-app (simple synth loop) so nothing is copied.

**Phases:**
1. `IntermissionRules`: pick the gap from subtitle cues and runtime, with tests (no subtitles → 52% mark).
2. Settings store and section in `PreshowSettingsPage.kt`.
3. The pause/resume plumbing: hold the player, keep position, restore audio (reuse the pre-show's keep-alive).
4. The card and countdown (plain version), the offer pill. 5. The Auditorium version (curtains close/open via
   `AuditoriumGate`), `HALL_UP`/`HALL_DIM` through film hooks if feature 1 is in. 6. The interval tune.
7. Phone: `INTERMISSION` line and the countdown card in Nuvio Remote. 8. Docs and TESTING.md `(must)` lines.

---

# Chosen on 23 Dec 2026 (features 12–19)

Nick picked these eight in a brainstorm; the pictures to build to are the canvas **Nuvio from scratch**, page *New ideas*
(https://claude.ai/artifact/DcqekoV96pgAnRy27wu79W#page-copanew). Films, people and facts on it are examples.
For all of them:

- They are in the fan-art look only, by `DESIGN.md`, and do not wait for `RELEASE.md`'s phase 10 (Nick, 23 Dec).
- They tell, they do not ask: no votes and no reminders (Nick turned those ideas down). A line with nothing true to say is
  not there, and a missing line does not move anything else.
- A wrong link is worse than none: match people and titles by id, never by name alone.
- "Seen" is what Nuvio counts as finished (local watched list, Trakt, Simkl). Nothing is uploaded, and no AI is used.
- The **Decided** lines below are first defaults written by Claude from the mockup; Nick has not gone through them one by one.

## 12. You know this face

- [x] Done (23 Dec 2026; not yet tried on the TV)

**Why:** you pause because you know the actor, and want to know from where.

**What:** on Who is this (Up in the player), the person in focus gets one line over the facts: "You saw him in **Keepers** and
**Low Water Mark**."

**Decided:** at most two titles, never the one that is playing: the ones where the person is highest in the cast, then the
last seen. "Him", "her" or "them" from TMDB's gender field, "them" when it is not set. Self appearances (talk shows, awards)
do not count. The line is looked up from five seconds after the film starts, one person after the other.

**As built:** `features/seenpeople/`. A title is first found by name and year, then only said when its id is the same one at
TMDB. A series is said only when the episodes you saw and the ones they are in cannot miss each other. Kept for the session,
not on disk. Off as it starts (Settings > Playback).

**Phases:**
1. `SeenPeopleRules` (a person's credits + what was seen → the titles to name), with tests. #13 uses it too.
2. Look-up and a cache per person for a week; switch (off to start with).
3. The line in `player-ui/fanart.js` / `fanart.css` (the `about` view) through `NativePlayerBridge`. 4. Docs, TESTING.md.

## 13. Whole career

- [x] Done (23 Dec 2026; not yet tried on the TV)

**Why:** a person's page lists their work, but not how much of it you have seen.

**What:** on a person's page: "14 of 52", the number very large and thin; under it one small leaning line per film in order of
year, bright for seen, dim for not, pink for the one in focus. In the list, films not seen are grey.

**Decided:** films only, released, no self appearances and nothing uncredited; for a director, what they directed. More films:
the lines get thinner, never a second row. None seen: no number, the page is as it is now.

**As built:** at the foot of the person's first page, under the life story, which only gets shorter for it. Short films count
too: TMDB's list does not say how long a film is. No line is pink yet, because no film is in focus on that page. Off as it
starts (Settings > Layout).

**Phases:**
1. `CareerRules` (which credits count, seen or not, the lines' width), with tests, on #12's rules.
2. The number and the lines on the person's About page (`FanartRowsPage.about`). 3. Grey for not seen, the pink line follows
   the focus. 4. Render tests (12, 52 and 120 films), docs, TESTING.md.

## 14. Living wall

- [ ] Done

**Why:** an idle screen that is about your own evenings, not about what is popular.

**What:** when Nuvio is idle, fan-art of films you finished, each with one large fact: "A Tuesday in March", and under it "You
saw North by Rail / 2025". Every fifth picture is five films as leaning slices: "Five films / Since the clocks went back".

**Decided:** a third choice beside Showcase and the plain screensaver (Settings > Screensaver), with the same idle time.
20 seconds a picture, drifting as the gallery does, with its cuts (Slices, Doors, Dive). A film comes back only when all have
been shown. A day of the week needs a real watch date; imports that give many titles the same minute have none, and those films
only say their name. The place of the words changes from picture to picture, because of the OLED. Any key only wakes the screen.

**Phases:**
1. `WallRules` (facts from a watch date, bulk imports, order, groups of five), with tests.
2. The source: finished films with fan-art and dates. 3. The single picture. 4. The five slices.
5. The Screensaver setting beside `ShowcaseController`; docs, TESTING.md with a `(must)` for burn-in (nothing stands still).

## 15. The thread

- [ ] Done

**Why:** the film ends and you are still in it: one real link to the next one, not a list.

**What:** after a film, the screen is cut by the slash: the film that ended is narrow and dark at the left, one film at the
right with the link as a sentence: "Slow Harbour wrote the music for both." OK opens its page, Back closes it.

**Decided:** one film, not seen, that can be played here (in the library, or a source is found). The best link wins: composer,
director of photography, writer, director, a lead actor; not the same set (What next has that). No link, no screen. It is one
screen of Premiere's What next, and stands alone after a film started with Play. Never after an episode or Live TV, never when
Bedtime is set.

**Phases:**
1. `ThreadRules` (credits of the film + candidates → one film and its sentence), with tests.
2. Look-up during the film, so nothing loads at the end. 3. The screen (`TonightPanels`' cut).
4. Its place in `PremiereAfter` / `PostShowController`; docs, TESTING.md.

## 16. The original

- [ ] Done

**Why:** a remake is better when you know what it was made from.

**What:** a remake's page has a place **The original**: the two versions beside each other, cut by the slash, the years very
large (1978 thin, 2024 heavy), each with its length and whether you saw it. OK opens the one in focus.

**Decided:** the link comes from Wikidata (`OpenLineage.kt` already asks it for music) by TMDB or IMDb id, films with films and
series with series. More than two versions: the first one, the others as a list under it. The old picture is shown as it is:
grey only if the film is black and white.

**Phases:**
1. `OriginalRules` + the Wikidata query and parser, tested with recorded answers. 2. Cache (30 days, "none" as well).
3. The place on the page (`features/details/fanart/`). 4. Docs, TESTING.md.

## 17. From the page

- [ ] Done

**Why:** a lot of films were books first.

**What:** a title from a book has a place **The book**: its name very heavy, the writer, the year and the pages, one or two
sentences, and the cover at the right.

**Decided:** built with #16: the same query, another kind of work. Cover and pages from Open Library by the book's id. The
sentence is the book's own short description; how film and book differ is not promised, because no source here says it and it
can give the story away (the mockup's sentence is an example only). No cover: the words alone.

**Phases:**
1. Books in #16's query, `BookRules` with tests. 2. Open Library look-up and cache. 3. The place on the page. 4. Docs, TESTING.md.

## 18. Which version?

- [ ] Done

**Why:** Sources knows that a file is an extended cut (`StreamTraits.isSpecialEdition`), but not what that means tonight.

**What:** Sources has a column with the version (Cinema, Director's cut, Extended). For the one in focus the foot says "17
minutes longer than the cinema version", with a line: the cinema version light, the extra minutes pink.

**Decided:** the column is there only when the results have more than one version. "Cinema" is said only when a source says so;
nothing in the name stays empty. The minutes are shown only when the length of that cut is known (from the source, the file or
a list of cuts by TMDB id); with a different frame rate (PAL) nothing is said. Ends at uses that length.

**Phases:**
1. `isSpecialEdition` grows into the edition's name (`StreamTraits`, `StreamParser`), with tests on real names.
2. `EditionRules` (length, difference, PAL), with tests. 3. The column and the foot (`features/streams/fanart/`).
4. Docs, TESTING.md.

## 19. Sleep check

- [x] Done (23 Dec 2026; not yet tried on the TV)

**Why:** you fall asleep and the series goes on without you.

**What:** after three episodes in a row without a key, the next one does not start. The screen is almost black and says
**Asleep?**, with Carry on / Back to S2 E4 / Turn off, and a pink line that runs out in two minutes. Then the screen goes off.

**Decided:** three episodes (2, 3, 4 or Off in Settings). A key, the phone, the mouse or the voice counts as awake. Back to is
the place of the last key, and that place is what Continue watching gets; the episodes after it are marked not watched only
when that is chosen or nobody answers. When the line runs out it ends the night as `PlayerBedtime` does (Lights out off, and
#9's `BEDTIME` if that is in). Not for films, Live TV or music, and not while Bedtime is set.

**As built:** the question comes at the end of the file, not at the credits, so a key during the credits still counts. The
episode with the last key in it is the first of the three. A key in the last tenth of an episode means the start of the next
one. Episodes you had seen before that evening stay watched. A key while the question is up starts the two minutes again. The
screen is made black by the app (the screensaver's shade) and any key brings it back; the TV itself stays on. Not in a watch
party or a playlist. Off as it starts (Settings > Playback).

**Phases:**
1. `SleepCheckRules` (episodes since the last key, the kept place), with tests.
2. The last key from every input, and the stop before the next episode (`PlayerNextEpisodeAutoPlay.kt`).
3. The screen in the player. 4. No answer: the place, the watched marks, the lights. 5. Setting, docs, TESTING.md with a
   `(must)`: after no answer, Continue watching offers the right episode.

---

# The rest of the list

## 4. Double bill from the phone

- [ ] Done

**Why:** film nights are often two films. Put the night together on the phone, then let Nuvio run it.

**What:** in Nuvio Remote, a **Double bill** sheet: pick film A and film B (search, or from Continue watching and
lists), see "Starts 20:00 · interval · ends 00:41" against bedtime (Tonight's bedtime setting). **Start the night**
sends it to the PC: Nuvio plays A with the full pre-show/Auditorium, a short interval (Intermission's card with
"Next: B"), then B with a shorter pre-show (no trailers twice). The PC shows a "Tonight's double bill" card while
waiting; the phone shows the programme and what's next.

**Decided:** two films only (no triple bills in v1). Streams use the normal auto-pick; if B has no stream when A ends,
the phone is asked. Bedtime only warns, never stops anything.

**Phases:**
1. `DoubleBillRules` (timings, end time, bedtime warning) with tests. 2. Protocol: `BILL` / `BILL_DO` lines in
   `PhoneRemoteProtocol.kt` and `PhoneRemoteServer.kt`, with tests. 3. Desktop runner: play A, interval, play B,
   using `RemotePlayerHub` and the pre-show gate. 4. Desktop waiting card and the between-films card.
5. Remote app: the sheet (`DoubleBillRemote.kt`), parsing in `LibraryLines.kt`, the demo in `DemoTv.kt`.
6. Docs: `remote-android/README.md`, CHANGELOG, TESTING.md `(must)` lines.

---

## 5. Goal lights

- [x] Done

**Why:** Live scores already pops a card when a followed team scores. The room could celebrate too.

**What:** when a favourite team (Live Scores favourites) scores, the chosen WiZ/Govee bulbs flash the team's colours
for ~4 s, then go back to what they were. Opponent goals against a favourite: a short dim. Works whatever Nuvio is
showing (Live TV, a film, idle), using the same LAN paths as the beat lights.

**Decided:** switch in Settings > Lights out > **Goal lights** (off), bulbs picked like the beat lights. Team colours
from the scores feed if it has them, else from the team badge (`ShelfAccent`-style extraction), else white.
Paused during a film unless **During films too** is on. Respects DreamView: if a Govee light is in DreamView it's
skipped (see Switchboard README).
Defaults as built (Dec 2): goals, tries and points only; the flash is 8 half-second steps of the team's two colours
at full brightness, the dim 20% for 1.5 s and never turns on a light that was off; one cue every 20 s shared by both;
LAN lights only (Govee cloud lights are not offered); during a film only WiZ flashes; a playback start cuts a flash
short; Flash a test goal needs the switch on.

**Phases:**
1. `GoalLightRules` (which events flash, colours, the 4 s pattern, rate limit 1 per 20 s) with tests on
   `LiveScoreDiff` events. 2. Colour lookup (feed field, badge sampling) with tests. 3. Engine: subscribe to
   `LiveScoreEngine`'s events, drive bulbs through the beat lights' WiZ/Govee senders, restore state.
4. Settings section and **Flash a test goal**. 5. Docs and TESTING.md `(must)` lines.

---

## 6. Era idents

- [x] Done

**Why:** the pre-show is the same shape for a 1974 film and a 2024 one. Give each film an opening that feels like
its own decade.

**What:** before the film (after trailers, before the BBFC card), a 6–10 s animated ident drawn by Nuvio in the style
of the film's release decade: 1950s–60s Technicolor "Feature Presentation" with a starburst, a 1970s countdown
leader with film grain and gate weave, a 1980s VHS tracking wobble and blue screen "PLAY ▶", a 1990s glossy
digital sweep, a 2000s+ clean light-leak. Audio is a short generated sting. With the Auditorium on it plays on the
hall's screen.

**Decided:** all original drawing and sound (no studio logos, no THX/Dolby trailers, no real wordmarks). Switch in
Settings > Pre-show > **Era ident** (off), plus **Grain on the whole pre-show** for pre-1980 films (off).
Defaults as built (Nov 29): before 1950 gets the Technicolor ident; no year, no ident; films only; OK skips the ident
(Back the whole pre-show); it goes before the first enabled rating or feature-presentation card after the trailers, else last.

**Phases:**
1. `EraIdentRules`: decade from release date, which ident, durations, with tests. 2. Shader pieces (grain, gate
   weave, VHS wobble) beside `AuditoriumShaders.kt`, with a render test. 3. Idents for 50s–70s.
4. Idents for 80s–2000s+. 5. The sting sounds (generated). 6. Into the pre-show order (`PrerollGate.kt`) and on the
   hall's screen. 7. Docs and TESTING.md `(must)` lines; render tests feed the screen changelog.

---

## 7. Side A, side B

- [x] Done

**Why:** the Music tab plays albums gaplessly but treats them like playlists. Make an album an occasion, the way
vinyl was.

**What:** **Play as a record** on an album: the Stage shows a turntable with the sleeve, the record drops, the
needle lands (a little crackle on the first second), and a side label ("SIDE A · 1. Track name") turns with the
music. At the side break (from the release's vinyl track list on MusicBrainz, or split in half when unknown) the
music stops, the stylus lifts, and "Turn it over" waits: OK (or the phone) flips it with a short animation. Between
tracks the liner-notes line (the song stories already written with the Gemini key) sits under the label.
With beat lights on, the bulbs breathe slowly while the record is being turned.

**Decided:** switch in Settings > Music > **Play albums as records** (off; the menu item shows only when on).
Crackle is generated, quiet, and can be switched off. No auto-flip in v1: the pause is the point.
Defaults as built (Dec 1): sides from the album's first vinyl release on MusicBrainz, else split in two by length;
Next on a side's last song also waits, and Play (or OK, or the phone) turns it over; Shuffle and Repeat all are
ignored while a record plays; the menu item is in the album menus on the music home and the artist page, plus a button
on the album page.

**Phases:**
1. `RecordSideRules`: sides from a MusicBrainz medium/track list, fallback split, with tests. 2. MusicBrainz lookup
   and cache (reuse the album editions lookup in `MusicAlbumEditions.kt`). 3. Queue: stop at the side break, flip
   resumes. 4. The turntable on the Stage (`MusicNowPlaying.kt`), label, needle, flip animation; render test.
5. Crackle and needle sounds. 6. Phone: **Turn it over** button on the remote's Now Playing; beat-lights breathing.
7. Docs and TESTING.md `(must)` lines.

---

## 8. Remote widget and quick tile

- [ ] Done

**Why:** reaching for Nuvio Remote means unlocking, opening the app and waiting for it to connect.

**What:** an Android home-screen widget (poster or cover, title, play/pause, skip ±30 s, volume) and a Quick
Settings tile (play/pause, long-press opens the app), both using the existing connection from `NowPlayingService`;
when the PC is asleep the widget shows **Wake** (Wake-on-LAN, `WakeOnLan.kt`).

**Decided:** Glance widget in the app's `RemoteTheme` colours; one widget size (4×2) in v1; nothing new on the PC.

**Phases:**
1. Widget state model from `RemoteViewModel`/`NowPlayingService`, with tests. 2. Glance widget layout and actions.
3. Quick Settings tile. 4. Wake state and errors. 5. `remote-android/README.md`, CHANGELOG, TESTING.md `(must)` lines.

---

## 9. Bedtime handoff

- [ ] Done

**Why:** chosen 2 Dec. Film hooks already light the room for a film, but at the end of the last one of the night
Nick still turns everything off by hand.

**What:** the end of the night tells Switchboard, which owns the room's lights. Nuvio sends `BEDTIME` instead of `END`
when Bedtime (Stop after this episode, `PlayerBedtime`) fires, or when a film or episode ends naturally after the
bedtime that's already set in Tonight's settings (`TonightSettingsRepository`). Switchboard maps `BEDTIME` to its new
**Wind down** button: the lights fade to 10% warm over 60 s, then All off runs, which puts the TV to sleep.

**Decided:**
- No new bedtime setting: reuse Tonight's. A second switch under Film hooks, **Bedtime after the last one**, turns the
  time-based send on (off to start with). An armed `PlayerBedtime` always sends `BEDTIME` when Film hooks are on.
- Only a natural end counts (the credits run out or the post-show ends). Back out of the player still sends `END`.
- Same `NUVIO1` line format and repeat rules as #1. **Send test events** gains a BEDTIME line.

**Phases (NuvioDesktop):**
1. `BEDTIME` in `FilmHookRules`/`FilmHookMessage`, plus `isPastBedtime` (crossing midnight), with tests.
2. Send it from `PlayerBedtime` firing and from `onPlaybackCompleted` when past bedtime; the new switch.
3. Docs, CHANGELOG, TESTING.md `(must)`: a film ending after bedtime fades the room and sleeps the TV.

**Phases (Switchboard, second mission):** see Switchboard README › Roadmap (parser, Wind down button, mapping).

---

## 10. Lyrics light the room

- [ ] Done

**Why:** chosen 2 Dec as "synced lyrics stage". The Stage's word-by-word Loud lyrics already exist, so this one is
about the room: the lyrics drive the lights as well as the beat.

**What:** with Beat lights on, the chorus shifts the Govee lights to the playing artist's accent colour (from the
Identity layer). On word-timed songs, held words (sung for over 1 s) fire a bright flash on top of the beat. The
sung line on the Stage glows on each beat.

**Decided:** it only runs with Beat lights on. Movie DreamView on the Sync Box still blocks it. WiZ only fades, as now.
The chorus is the most-repeated group of 2+ lines. Songs with no timed lyrics behave exactly as today.

**Phases:**
1. `LyricCueRules` (chorus from repeated line groups, held words from word times) + `LyricCueRulesTest`.
2. Cues into the beat-lights sender (colour shift, flash).
3. Stage glow on the beat (inside the existing lyrics pane: no layout change, see CLAUDE.md).
4. Docs, CHANGELOG, TESTING.md `(must)`.

---

## 11. Tonight queue

- [ ] Done

**Why:** chosen 2 Dec as "phone remote 2.0". The phone can already browse, search and queue music; films and episodes
have no queue.

**What:** from the phone, add films and episodes to **Tonight**. The TV plays them in order, with Intermission's card
("Next: …") between each, and the phone shows the running order and end time against Tonight's bedtime.

**Decided:** build after #4 Double bill and grow it: Double bill becomes a Tonight queue of two. Only the first item
gets the full pre-show/Auditorium, and later ones get a short one. If an item has no stream when its turn comes, the
phone is asked.

**Phases:**
1. `TonightQueueRules` (order, timings, end time) + tests.
2. `QUEUE_FILM` / `QUEUE_FILM_*` lines on both sides (`PhoneRemoteProtocol.kt`, `RemoteClient.kt`), with tests.
3. Desktop runner on top of Double bill's.
4. Phone: **Add to Tonight** on film and episode sheets, and the Tonight sheet.
5. Docs: `remote-android/README.md`, CHANGELOG, TESTING.md `(must)`.
