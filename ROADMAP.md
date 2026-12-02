# NuvioDesktop roadmap (Spyder)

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
| 2 | Your Year in Nuvio | Music (and films) | NuvioDesktop |
| 3 | Intermission | Films & series | NuvioDesktop |
| 4 | Double bill from the phone | Phone remote | NuvioDesktop (desktop + `remote-android/`) |
| 5 | Goal lights | House & lights | NuvioDesktop |
| 6 | Era idents | Films & series | NuvioDesktop |
| 7 | Side A, side B | Music | NuvioDesktop |
| 8 | Remote widget and quick tile | Phone remote | NuvioDesktop (`remote-android/`) |
| 9 | Bedtime handoff | House & lights | NuvioDesktop, then Switchboard |
| 10 | Previously-on cards | Films & series | NuvioDesktop (desktop + `remote-android/`) |
| 11 | Lyrics light the room | Music | NuvioDesktop |
| 12 | Tonight queue | Phone remote | NuvioDesktop (desktop + `remote-android/`), after #4 |

Features 9–12 were added on 2 Dec 2026. #9 is small and can go ahead of the open ones above it.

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

- [ ] Done

**Why:** it's December. Nuvio already keeps a music play log (the Shelf's Recently played / Most played), watch
progress and Trakt/Simkl history. Turn the year into a show on the TV.

**What:** Settings > Music (and a card on the music home in December) → **Your 2026**: a full-screen, auto-advancing
story of 10–14 slides drawn by Nuvio: minutes listened, top 5 artists (artist fanart), top 5 songs (each plays a
15 s clip as its slide shows, through the existing music player), the year's "era" (most-played decade, from the
Shelf's Eras), the song you played most in one day, first and last plays of the year; then films: hours watched,
top genres, longest binge, the film you finished latest at night. Colours come from each slide's art (`ShelfAccent`).
Ends on a summary card. OK pauses, Left/Right steps, Back leaves. Nuvio Remote shows the current slide.

**Decided:**
- Calendar year, computed locally from the play log and watch history: no AI, nothing uploaded.
- Fewer than 30 plays in the year → the music slides are skipped; nothing at all → the entry doesn't show.
- Look: dark, big type, the shelf home's spaced capitals and accent slashes. No sharing/export in v1.

**Phases:**
1. `YearRules`: stats from a list of plays and watches (tops, streaks, decade, latest-night film), with tests.
2. Loaders from the play log (`MusicPlayback.kt`/`ShelfBrowser.kt`'s source) and watch progress/history; switch
   `nuvio_year` (off until switched on).
3. Slide models and the timeline (durations, which slides to drop), with tests.
4. The story screen: slides drawn, art and accent, keys. Render test saves `year_*.png` for the screen changelog.
5. Song clips on the music slides, through the music queue, ducked between slides.
6. Entry points (Settings > Music row, December card on the music home) and the phone line (`YEAR` in
   `PhoneRemoteProtocol.kt`, a plain slide card in the app). 7. Docs and TESTING.md `(must)` lines.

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

- [ ] Done

**Why:** Live scores already pops a card when a followed team scores. The room could celebrate too.

**What:** when a favourite team (Live Scores favourites) scores, the chosen WiZ/Govee bulbs flash the team's colours
for ~4 s, then go back to what they were. Opponent goals against a favourite: a short dim. Works whatever Nuvio is
showing (Live TV, a film, idle), using the same LAN paths as the beat lights.

**Decided:** switch in Settings > Lights out > **Goal lights** (off), bulbs picked like the beat lights. Team colours
from the scores feed if it has them, else from the team badge (`ShelfAccent`-style extraction), else white.
Paused during a film unless **During films too** is on. Respects DreamView: if a Govee light is in DreamView it's
skipped (see Switchboard README).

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

**What:** when a film or episode ends naturally after bedtime, Nuvio sends `BEDTIME` instead of `END`.
Switchboard maps `BEDTIME` to its new **Wind down** button: the lights fade to 10% warm over 60 s, then All off runs,
which puts the TV to sleep.

**Decided:**
- Bedtime is a time in Settings > Lights out > Film hooks, 23:00 to start with (Double bill's bedtime warning reads the
  same setting once #4 is built).
- Only a natural end sends `BEDTIME` (the credits run out or the post-show ends). Back out of the player still sends `END`.
- Same `NUVIO1` line format and repeat rules as #1. **Send test events** gains a BEDTIME line.

**Phases (NuvioDesktop):**
1. `BEDTIME` in `FilmHookRules`/`FilmHookMessage` plus a `BedtimeRules.isPastBedtime` (crossing midnight) with tests.
2. Bedtime setting in `nuvio_film_hooks`; the player sends `BEDTIME` from `onPlaybackCompleted` when past bedtime.
3. Docs, CHANGELOG, TESTING.md `(must)`: a film ending after bedtime fades the room and sleeps the TV.

**Phases (Switchboard, second mission):** see Switchboard README › Roadmap (parser, Wind down button, mapping).

---

## 10. Previously-on cards

- [ ] Done

**Why:** chosen 2 Dec. It's also the open "Previously on" line in `remote-android/IDEAS.md`.

**What:** when you go back to a series 3 or more days after the last episode you watched, a 20-second card plays before
the next one. It shows the previous episode's title, still and TMDB overview, on the Shelf home's look. OK skips it.
The phone remote shows the same card on its Remote tab.

**Decided:** only the episode just watched is covered (never anything ahead), so it's spoiler-safe. There's no card for
films, live TV or the first episode of a show. Switch: Settings > Pre-show > Previously on, off to start with.

**Phases:**
1. `PreviouslyOnRules` (gap from watch progress, which episode, when to skip) + `PreviouslyOnRulesTest`.
2. Desktop card before playback, after the pre-show gate.
3. `RECAP` line in `PhoneRemoteProtocol.kt`/`PhoneRemoteServer.kt` and the app's `RemoteClient.kt`/`LibraryLines.kt`
   (change both sides together), and the card on the phone. Tick the IDEAS.md line.
4. Docs, CHANGELOG, TESTING.md `(must)`.

---

## 11. Lyrics light the room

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

## 12. Tonight queue

- [ ] Done

**Why:** chosen 2 Dec as "phone remote 2.0". The phone can already browse, search and queue music; films and episodes
have no queue.

**What:** from the phone, add films and episodes to **Tonight**. The TV plays them in order, with Intermission's card
("Next: …") between each, and the phone shows the running order and end time against bedtime (#9's setting).

**Decided:** build after #4 Double bill and grow it: Double bill becomes a Tonight queue of two. Only the first item
gets the full pre-show/Auditorium, and later ones get a short one. If an item has no stream when its turn comes, the
phone is asked.

**Phases:**
1. `TonightQueueRules` (order, timings, end time) + tests.
2. `QUEUE_FILM` / `QUEUE_FILM_*` lines on both sides (`PhoneRemoteProtocol.kt`, `RemoteClient.kt`), with tests.
3. Desktop runner on top of Double bill's.
4. Phone: **Add to Tonight** on film and episode sheets, and the Tonight sheet.
5. Docs: `remote-android/README.md`, CHANGELOG, TESTING.md `(must)`.
