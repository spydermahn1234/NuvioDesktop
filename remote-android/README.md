# Nuvio Remote

An Android app that drives Nuvio HTPC from a phone over the home Wi-Fi. It works as a remote, shows what is playing,
browses the library and music, and can wake the PC. It is part of the `Spyder` branch (Nick's HTPC fork) and is not in
upstream Nuvio.

- **Download:** the APK in the [NuvioRemote release](https://github.com/spydermahn1234/NuvioDesktop/releases/tag/NuvioRemote).
  It is rebuilt by `.github/workflows/android-remote.yml` on every push to `Spyder` that touches `remote-android/` or that workflow.
- **Updates:** after installing once, the app updates itself. On opening it checks the release (at most every six
  hours), downloads a newer build in the background and offers **Install**; **More › Device › Update** checks at
  once. The release notes carry "Build N." (the workflow's run number, which is also the app's versionCode): keep it.
- **Needs:** Android 8 or newer, and a Nuvio build from the same branch. Most features need the PC and the phone on
  the same build: an older PC ignores what it does not know, and an older phone never asks for it.

## Getting connected

1. In Nuvio, turn on **Settings › Keyboard shortcuts › Phone remote**. It shows a six-digit pairing code and a QR code.
2. In the app, either tap **Scan the TV's code** and point the camera at the QR code (no typing, no permission
   asked), or pick the PC from the list (the app finds it on the network) and type the code.
3. The phone is remembered. Next time it connects by itself.

No PC to hand? **Try the demo TV** on the PC list connects to a pretend Nuvio that runs inside the app (code
`123456`). It speaks the real protocol, plays pretend films and albums, has an invented library, timed lyrics and a
queue, and can "sleep" to try Wake. A strip shows what it was sent. This is for testing away from the PC.

## What it does

**Remote tab**
- Touchpad (swipe to move a tile, tap for OK), D-pad or **Pointer**, with Back, Home, Search (opens the phone keyboard)
  and More. The tag in the pad's corner switches between them, and the choice is remembered.
- **Pointer**: the phone as the PC's mouse, like a Magic Remote, made to be used without looking down. The whole
  Remote tab becomes one touch zone (over What to watch and the Back, Home, Search and More keys), and it never
  swaps itself for the source list, the What to watch, Live TV or shelf home mirrors, or the film and music screens: the TV's own
  screens are driven with the cursor. Point the phone at the TV and turn or tilt it; the real Windows cursor follows,
  over Nuvio, the player and any other window, and holds still while a finger is on the zone. **Tap** = click.
  **Drag up or down** = scroll, **left or right** = scroll sideways (a poster row); the first movement picks the
  direction. **Hold** still until it buzzes, then lift = right-click; hold and **turn the phone** = drag (as holding OK
  does on a Magic Remote; it buzzes again when the button goes down). **Two fingers** = Back. Tags at the top:
  **Centre** (puts the cursor mid-screen when it no longer lines up with the phone, which only ever sends how it
  moved), the speed (Slow, Normal, Fast, remembered) and the way back to the Touchpad. The gyro stops whenever the
  app is not on screen. A phone without a gyroscope cannot point and says so.
- Works everywhere in Nuvio, including Settings (arrow keys there show a focus ring in the theme's colour).
- **During a film:** a Now playing card, Subtitles and Audio tiles (tap for the next track), back 10s / play-pause /
  ahead 10s, Back, Sources, More. **Sources** shows the TV's source list on the phone, in the same order, and tapping
  one plays it. **More › Playback › Shape** sets the picture's aspect: Fit (bars), Stretch, Zoom (fills the screen,
  cropping the edges) or Auto crop (trims bars baked into the video), as the player's Aspect ratio menu does.
  **More › Playback › Bedtime › Stop after this episode** (episodes only) ends the evening: when the episode ends
  nothing plays next and Lights out switches the room off instead of bringing it back up.
- **During music:** the cover, title and artist, a seek bar, previous / play-pause / next, and Back, Queue, Lyrics,
  Dark, More.
  - **Queue** lists what the TV will play. Tap a song to play it; Play next and Remove work on songs still to come.
  - **Lyrics** shows the stage's *Loud* style: each line big in its own font and colour, with the words landing as
    they are sung. It uses the source's own word times when it has them. A line is never cut; it is split into rows
    and fitted to the box. The **List** tag switches to a scrolling list.
- **Dark** turns the phone black and dims it (Low / Medium / High) so it does not light up the room. Tap for play or
  pause, swipe left and right to seek, swipe up and down for volume.
- Lock-screen and notification controls while something plays.
- **Poster wallpaper** (More › Lock screen, off until turned on): while the TV plays, the phone's lock screen shows
  the film or show's poster, or the album cover for music, whole and centred over a blurred copy of itself. The home
  screen is not touched. About 20 seconds after playback stops your normal lock-screen picture goes back: choose it
  once with **My picture** (Android does not let apps read the current wallpaper, so it cannot simply undo); without
  one, the lock screen goes back to matching the home screen. Pausing keeps the poster.
- The app takes the TV's theme colours and follows them when they change.
- **Quick settings** (the gear in the header, while connected): a sheet with Binge Mode and Skip Intro, the subtitle
  language (the TV's Preferred Language choices, the one in use ticked), Trailers and The Auditorium under Pre-show,
  and Lights out (greyed out until Govee or a webhook is set up on the TV) with When playback starts (Turn off or
  Dim) and, for Dim, a Dim to slider. They change the same settings as the TV's Settings pages, and the sheet follows
  the TV live: flip one on the TV and the phone's switch moves. An older Nuvio on the PC that has no quick settings
  is noticed after a few seconds, and the sheet says to update it.
- **Intermission** (with Settings > Pre-show > Intermission on, on the TV): while a long film's interval counts down,
  the Remote tab shows its card with the film's title, the countdown and a big **Back now** that plays the film on at
  once. The card goes when the interval ends.
- **Turn it over** (with Settings > Music > Play albums as records on, on the TV): when an album playing as a record
  reaches the end of a side, the music screen shows a **Turn it over · Side B** button above its shuffle and repeat
  keys; tapping it turns the record over on the TV (as OK on the TV's Turn it over card does) and it goes as soon as
  the next side plays. The demo TV never plays albums as records, so it never shows the button.

**Watch tab**
- **Continue watching** from the PC. **Resume** plays it on the TV straight away, from the same source and the same
  place.
- The library as posters, with the same sections as Nuvio's Library tab. Tapping a film opens it on the TV. Tapping a
  show lists its seasons and episodes on the phone, with progress; tapping an episode plays it.
- **Hold** a poster, a Continue watching card, an episode or a season tag for the TV's long-press menu as a glass
  sheet: mark watched or unwatched (an episode, the earlier episodes, a season, earlier seasons, or a whole film or show),
  add to or remove from the library (or all libraries), start from the beginning, choose a source on the TV, start a
  Simkl rewatch, add to a playlist (a picker on the phone, with a season choice for a whole show, or a new playlist),
  an AI recap of the story so far, Not interested, Remove from Continue watching, and Details on the TV. The TV words
  the rows, so they match what it would offer.
- **Search** covers your library first. Once typing pauses, it also covers everything Nuvio's Search tab finds in every
  addon. The mic searches by voice.

**Music tab**
- Albums and artists from the PC. An album lists its songs under Play, Shuffle and Add to queue; tap a song to play the
  album from it. An artist has Shuffle all and Radio.
- **Search** covers the library and, once typing pauses, YouTube Music (asked on the PC, as its music home does):
  artists, songs and albums, with a **LIBRARY** tag on anything already in the library. A song plays now, next, at
  the end of the queue or as a radio; any album opens with its songs; an artist outside the library plays as a radio.

**Other**
- **Tonight:** while the TV shows the Tonight picker (Movies & TV's "How shall we choose tonight?"), the Remote tab
  mirrors it: start Three Questions or Three Cards, answer each question with a big tap (Left, Right, Either is fine,
  Back), and tap a card to play it on the TV (Details opens its page; Reshuffle once a night). Since Nov 11 every mode is
  on the phone too: the launcher lists all eight; Coin Toss, Knockout and Channel Flick have big buttons for the TV's
  keys, Ends By and The Pile are lists (tap to play, Let go asks first), and The Map is a touchpad that moves the TV's
  lens. The header tag still swaps to the pad. Needs a Nuvio from Nov 11, 2026 or later for the modes.
- **Live TV:** while the TV shows Live TV's stages (Settings > Live TV > Stage), the Remote tab mirrors the stage on
  screen: its heading, a chip for every stage (and All channels), its programmes as cards with a picture and progress,
  and its buttons (Deal again, Approve and start, Not that, the minutes). A tap does what OK does on the TV; the tag in
  the header swaps to the pad. On the TV's front door (Home) the phone has its own layout: the pick as one big card
  with **Watch** and **Something else**, then Favourites now (Carry on first), the scores of the teams you follow (tap
  one on a channel to watch it) and Next up, with **Hide scores** at the bottom.
- **Shelf home:** while the TV shows the shelf home (Settings > Home > Shelf home), the Remote tab mirrors it: the TV's
  backdrop at the top with the focused title and its line ("2007 · DRAMA · ENDS 23:42"), the row's name and place
  ("3 OF 50") with arrows for the rows above and below, and the row's posters: swipe along them, tap one to show it on
  the TV (tap the one already shown to open it). Under them, **Play**, **Info**, **Shelves** and **View** (the row's
  Posters or Logos). Shelves is a list on the phone of every row, grouped as on the TV (Yours, For you, Charts,
  Catalogs, the catalogs folded by letter), with a search box: type "horror" and only those rows stay; "ON TV" marks the
  row on screen, a tap jumps the TV there, and **Show on the TV** opens the TV's own Shelves. The tag in the header
  swaps to the pad. In the demo TV, More > **Shelves** turns a pretend shelf home on and off. Needs a Nuvio from
  Nov 27, 2026 or later.
- **Along (watch-along):** with Settings > Pre-show > Watch-along on in Nuvio, this tab follows the film on the TV:
  the title and how many notes so far, the people the film has reached (those around now ringed first; tap one for
  their note and when they were first seen) and every note so far, newest at the top, each with its time. The PC only
  sends what the film has already reached, so nothing here can spoil what's coming. Needs a Nuvio from Nov 28, 2026 or
  later. The phone also looks the film up on Wikipedia (making-of sections only) and IMDb (trivia
  before its Spoilers section) and adds those facts to the list, each at its own time in the film, marked with where it
  came from (`AlongExtras.kt`, `AlongExtrasFetch.kt`).
- **Forge (dev only, not for end users; never merged upstream):** the fifth tab (Checks until Nov 28) opens on what the
  Spyder Forge last did (its run, each mission with a link to the commit, and the features it is building, read from
  Spyder-s-Brain's brain-bridge branch; the token needs Contents: Read on Spyder-s-Brain too), then asks TESTING.md's open checks one at a time (Works, Broken, Works but…, Not tried, with
  a typed or spoken note). Answers wait on the phone; with a GitHub token (under **GitHub** on the tab; fine-grained,
  Contents read and write on this repo) **Save** writes them into TESTING.md on Spyder as one commit, and without one
  **Share** sends them as text to paste to Claude. It talks to GitHub, not the PC.
- **Send to Nuvio:** share a YouTube or YouTube Music link from any app and it plays on the TV.
- **Wake:** when the PC is asleep or off, the app offers to wake it with Wake-on-LAN. The PC sends its network card and
  broadcast addresses while connected. Wake-on-LAN must be on in the PC's BIOS and network adapter settings.

## How it talks to Nuvio

Plain TCP on port 47321 (or the next free one above), one UTF-8 line per message. Every free-text field is
URL-encoded. The phone finds PCs with a UDP broadcast on 47320. The handshake and now-playing lines are described at the top of
`composeApp/src/desktopMain/kotlin/com/nuvio/app/features/remote/PhoneRemoteProtocol.kt`; the library, music and
source lines are built in `PhoneRemoteLibraryLines.kt` and answered in `PhoneRemoteServer.kt`. The app's side is
`RemoteClient.kt` and `LibraryLines.kt`. **Change both sides together.**

| Area | Phone sends | PC sends |
| --- | --- | --- |
| Pairing | `HELLO`, `PAIR` | `WELCOME`, `PIN_REQUIRED`, `PAIRED`, `BAD_PIN`, `LOCKED` |
| Keys | `KEY`, `TEXT`, `SEEK`, `VOLUME`, `PING` | `PONG` |
| Now playing | `SUBSCRIBE` | `STATE` / `IDLE`, `THEME`, `WAKE`, `SOURCES`, `LYRICS` |
| Library | `LIBRARY`, `OPEN_TITLE`, `CONTINUE`, `RESUME`, `EPISODES`, `PLAY_EPISODE`, `SEARCH` | `LIBRARY`, `CONTINUE`, `EPISODES`, `SEARCH_RESULTS` |
| Music | `PLAY_ALBUM`, `ALBUM_TRACKS`, `PLAY_TRACK`, `ARTIST`, `QUEUE`, `QUEUE_PLAY`, `QUEUE_NEXT`, `QUEUE_REMOVE`, `MUSIC_SEARCH`, `PLAY_SONG` | `ALBUM_TRACKS`, `QUEUE`, `MUSIC_RESULTS` |
| Sources | `PICK_SOURCE` | `SOURCES` |
| Tonight | `TONIGHT_DO` | `TONIGHT` (after `SUBSCRIBE`, whenever it changes) |
| Tonight's picks | `PICKS`, `PICKS_SKIP <type> <id>` (not this one), `PLAY_TITLE <type> <id>` (used by Spyder's Brain, not by this app) | `PICKS <bedMinuteOfDay> <picks>` (to the phone that asked, also after a skip; up to three `type,id,name,year,minutes,why,poster` joined by `;`, `-` for none, or `-` alone for no picks), `OPENING <name>` / `CANT_OPEN` for `PLAY_TITLE` |
| Live TV | `LIVETV_DO` | `LIVETV` (after `SUBSCRIBE`, whenever it changes) |
| Shelf home | `HOME_DO move <delta>` / `pick <index>` / `row <delta>` / `play [<index> <title>]` / `info [<index> <title>]` / `shelves` / `view` / `shelf <tabId> <shelfKey>` | `HOME`, `SHELVES` (after `SUBSCRIBE`, whenever they change) |
| Live scores | (none) | `SCORE <sport> <kind> <title> <text>` (after `SUBSCRIBE`, a favourite team's event; shown as a notification) |
| Watch-along | (none) | `ALONG 0` or `ALONG 1 <status> <title> <total> <fromAi> <moments> <people>` (after `SUBSCRIBE`, when a new note or person is reached; never anything ahead of the film) |
| Auditorium seat | `PICK_SEAT <row> <col>` or `PICK_SEAT back` | `SEATS 0` or `SEATS 1 <title> <row> <col> <rows>` (after `SUBSCRIBE`, while the hall's doors are open; rows front first as `first,pattern`, `.` aisle, `o` free, `x` taken) |
| Intermission | `BACK_NOW` (the card's Back now) | `INTERMISSION 0` or `INTERMISSION 1 <remainingMs> <totalMs> <title>` (after `SUBSCRIBE`, when a film's interval starts and ends; the phone counts down by itself) |
| Side A, side B | `FLIP` (Turn it over) | `RECORD 0` or `RECORD 1 <side> <awaiting> <title>` (after `SUBSCRIBE`, whenever it changes: the side's letter, 1 while it waits to be turned over, the album) |
| Your Year in Nuvio | (none; the pad's OK, Left and Right steer the story) | `YEAR 0` or `YEAR 1 <slide> <slides> <paused> <kicker> <big> <small>` (after `SUBSCRIBE`, whenever the story moves, pauses, opens or closes: the step from 1 of how many, 1 while paused, then the slide's heading, big words and the line under them; the phone shows them as a card) |
| The pad (Brain's one-page remote only) | `PAD_DO <up/down/left/right/ok/hold/go/wake>`, `GO <continue/films/series/livetv/music/youtube>` | `PAD 0 <places>` or `PAD 1 <places> <place> <heading> <row> <title> <facts> <up> <down> <left> <right> <art> <index> <count> <key>` (after `SUBSCRIBE`, whenever it changes) |
| Quick settings | `QUICK`, `QUICK_SET <key> <value>` (keys: binge, skip_intro, subs, trailers, auditorium, lights, lights_start, dim) | `QUICK <key=value;...> <subtitle choices>` (when asked, then whenever one changes while the sheet has been opened) |
| Long-press menus | `MENU`, `DO` | `MENU`, `DONE`, `PLAYLISTS`, `RECAP` |
| Links | `OPEN` | `OPENING`, `CANT_OPEN` |
| Pointer | `POINT <dx> <dy>` (ten-thousandths of the screen's width), `POINT_CENTRE`, `CLICK <left\|right\|middle>`, `PRESS` / `RELEASE <button>` (a drag; the PC lets go if the phone disconnects), `SCROLL <notches>`, `HSCROLL <notches>` (Shift + wheel) | (none) |

The QR code holds `nuvioremote://pair?n=<name>&p=<port>&c=<code>&a=<addresses>`. The app tries each address until one
answers.

## Building

```bash
cd remote-android
./gradlew :app:assembleRelease
```

With the repository secrets `NUVIO_REMOTE_KEYSTORE_B64` and `NUVIO_REMOTE_KEYSTORE_PASSWORD` set, every build is
signed with the same key, so a new APK installs over the old one. Without them each build gets a throwaway key, and the
old app has to be uninstalled first. The unit tests (`DemoTvTest`, `PairingLinkTest`, `WakeOnLanTest`) run with
`./gradlew testReleaseUnitTest`, as CI does before every build.

What has been tried on the TV, and what is still open, is in [`TESTING.md`](../TESTING.md) under *Phone remote*.
