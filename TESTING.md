# Testing checklist

What has been tried on the TV, and what is left. Nick tests; Claude keeps this file.

**Rules (for every Claude session on this branch, see CLAUDE.md):**

- A feature's checks go in here in the same commit as the feature, under its area, as `- [ ]` lines. Each check is one
  thing to try on the TV, written so it can be answered Works / Broken / Not tried.
- The CHANGELOG entry may still say "Not yet tried", but the checks must be here.
- Results come from Nick, usually as clickable Works / Broken / Not tried questions, or from the **Checks** tab of Nuvio
  Remote (Nov 16), which writes them in here itself (a commit "TESTING: N results from the phone") or shares them as
  ready-made lines to paste. Record them as:
  - `- [x] check (2026-11-08)` when it works
  - `- [ ] **BROKEN** check (2026-11-08): what Nick said` when it does not (the phone adds the time,
    `(2026-11-16 21:04)`, to find the moment in nuvio.log)
  - `- [~] check (2026-11-08): works, but what Nick said needs doing` for "works, with a follow-up"
- At the start of a session, offer the open checks (unticked, oldest first) as clickable questions.
- **Must test** (Nov 22): `- [ ] (must) check` marks the few checks that matter most (re-checks of BROKEN lines,
  the core of each new feature, a sanity check after a merge). The phone asks them first, in a Must test section, and
  sessions offer them first. Tag one or two per new feature, not every line; keep the tag when recording a result.
- The Archived heading at the bottom (a single `#`, "Archived (not testing)") holds checks set aside by Nick. Nothing below it is asked; move a line back
  up to test it again.
- **Prove It** (Dec 27): `scripts/prove` ticks a line by itself when nuvio.log proves it (`(date): proved by the log, why`), and marks
  it BROKEN when the log shows that. Nick can still overrule one: put the box back and say why. A new feature adds its rule to `proofs.txt`.
- A fix for a broken or follow-up line adds a fresh `- [ ]` re-check under it rather than ticking it.
- **Batches** (Nov 29): at most 15 open checks across Nuvio, Brain and Switchboard at a time. The Forge triaged the other 660 on 2026-11-29: the ones still worth trying wait under Archived › *Next batches* (highest priority first); move the next lot up when this batch is answered. *Set aside by Forge triage* lists the rest with the reason (covered by code and tests, replaced, covered by a later check, or upstream's own).

## Spyder Desktop Sound (Jan 1)

- [ ] (must) With Spyder Desktop 0.7.3, turn on Playback from Nuvio and Remember the tunes. Play normal music for 30 seconds in fullscreen Nuvio, then return to Sound; its title and artist are in today's list.
- [ ] (must) Play music while Sound is visible: the poster moves with audio, correct track shows; pause or stop, and it goes quiet without adding time. Discover audition clips are not counted.

## Music Stage: cinematic artist photos (Dec 30)

- [ ] (must) Open a verified artist with sparse pictures: only high-resolution artwork with a clear performer appears; open Artwork credit in the menu to confirm original source and licence
- [ ] (must) Switch between same-name artists and leave unwanted pictures out: no crossed artist cache, no tiny or crowd shots, no repeated near-duplicates
- [ ] Turn off the network after a successful lookup: kept photos still appear and a failed refresh does not erase them

## Music Stage: reliable playback and pacing (Dec 30)

- [ ] (must) Skip quickly between different artists, then seek a video back from its end: no previous artist's words or cut-out appears on the new song, and the video resumes from the sought position
- [ ] (must) Play videos with lyric effects for 30 minutes, open and close Stage and its menu repeatedly: playback stays smooth, and closing Stage frees the second decoder and its frames
- [ ] Pause music or open the Stage menu: upcoming-song preparation waits; resume and the show carries on
- [ ] Play a dense final chorus: the strong effects remain but fast lines have space to read; lyrics, accent and fan-art look stay as before

## The show: new features and the first setup (Dec 29)

Needs the new Nuvio on the PC (build.cmd). Mockup: the page "Nuvio: the new features show".

- [ ] (must) Start the new Nuvio: no setup opens, and the Home line begins with New, with the number of new things under it
- [ ] (must) OK on New: the trailer runs, its cuts are on the beat of the music, and it does not stutter
- [ ] (must) Switch on a feature in the show: the picture gets its colours, the scene plays, and the next one comes through the letters
- [ ] The end of the show: the number is right, and the doors open into Home with the keys working at once
- [ ] Play music, then open New: the music comes back after the trailer, at the same place
- [ ] Go through the show once, then go Home: New is gone from the line
- [ ] Settings > Account > First-time setup: every line of "What Nuvio needs" says what you really have
- [ ] In that setup, OK on Add-ons: the page opens, and going back Home shows the setup where you left it
- [ ] The show with a click, the wheel and the phone's pad: each does what it does elsewhere

## The Stage's fourth act (Dec 29)

Needs the new Nuvio on the PC (build.cmd). Words must be "the show". Mockup: the page "Nuvio Stage: fourth act".

- [ ] (must) Play a song on the Stage and look at the artist's face for 20 seconds: a light goes slowly round it, its shadows are soft, and nothing stutters
- [ ] (must) Wait until the picture changes three times: the face comes to nearly the same place each time
- [ ] (must) A song with a big last chorus: the Stage goes dark and grey before it, then faces go by on the beats
- [ ] A part where nobody sings for a while: rings come out from behind the artist with the kick
- [ ] A line that stands in the photo: it is behind the guitar or the microphone, or partly behind the shoulder, and never on the face
- [ ] A song about water, fire, a road, stars or rain: the picture of it is larger in each chorus
- [ ] Press Page Down while a line goes round the singer, three times on three such lines: it does not come again

## The Director knows the pictures (Dec 29)

Needs the new Nuvio on the PC (build.cmd). Words must be "the show". Keep the Stage open for two songs of the same artist first, so that Nuvio can look at the pictures.

- [ ] (must) Play a song with a verse and a chorus on the Stage: the picture changes between two lines, never in the middle of one
- [ ] (must) A chorus of an artist with good photos: somebody stands on the coloured page, and the last chorus has a large face
- [ ] (must) Let two songs play one after another: the second one has its pictures and its moving words from the first line, without a stutter
- [ ] A song with a long last word on a line: the camera goes slowly in towards the face, and back
- [ ] A Metallica song with a drop: the camera goes in before it, and is thrown back when the band comes in
- [ ] A line that goes round somebody or comes out of a mouth: there is always somebody in the picture
- [ ] Stage menu > Next picture: your picture comes, and stays until the song changes it

## The Stage's third act (Dec 28)

- [ ] (must) Play a rap song by 2Pac on the Stage: four lines stand on one page, their rhymes have the same colour, and the colours are on words that do rhyme
- [ ] (must) Play a song with a picture of the artist's face on the Stage: a line goes round them, behind and in front, and words come out of the mouth and not beside it
- [ ] (must) A song with a drop: words pile up at the foot of the screen before it, and burst at the drop, without a stutter
- [ ] The last chorus of a song: it is larger than the first, and each line does something else
- [ ] A line with "rain", "cold", "dark", "remember" or "stop": it does what it says, and the words can still be read
- [ ] "Hi Ren": the two voices have different letters and a side each
- [ ] The Stage's menu > Save the word picture: the file is in Pictures, Nuvio, and you can see the artist in it

## Many more pictures of every artist (Dec 28)

- [ ] (must) Open 2Pac in Music and leave the keys alone for a minute: the picture changes every 20 seconds
- [ ] (must) Play a song by Ren on the Stage and press Next picture ten times: there are new pictures of him, and none of another Ren
- [ ] Three more artists you know, on the Stage: more pictures than before, and the right people
- [ ] A picture that is a title card or a cover: Not this picture takes it away

## Live videos on an artist's page (Dec 28)

- [ ] (must) Music > Ren > Up to the words over the name > Live videos: a list comes, and the live "Chalk Outlines" is in it
- [ ] (must) OK on a live video: that very video plays on the Stage, not the official one, and the next in the list follows
- [ ] Live videos of three other artists: they are really live and by that artist, with no reactions or covers by others
- [ ] The four words over the name stand on one line and can be read; Back from the list goes to the artist

## Words bring pictures on the Stage (Dec 28)

- [ ] (must) Play a song with "love" in its words on the Stage: a heart comes with the word, or the line forms a heart, and the words can still be read
- [ ] (must) The same in a music video with the words in it: the picture is behind the people
- [ ] Play three songs you know well: the pictures fit the words, and there are not too many
- [ ] The Stage's menu > Word pictures: off, and no picture comes; on, and they are back
- [ ] A line with "forever", "wind", "broken" or "run": it does what it says

## Single stops on the Stage (Dec 28)

- [ ] (must) Start Nuvio, wait half a minute on Home, then play three songs with their video: no stop at the first line or at a drop
- [ ] While Nuvio is on Home after its start: nothing flashes or shows for a moment
- [ ] Open a song's video on the Stage: the frame round it comes as before

## The log says what stopped the screen (Dec 28)

- [ ] With Performance logging on, play music with the video on for ten minutes and tell Claude: nuvio.log has a LongStop line for each hitch

## Less writing to the disk with music (Dec 28)

- [ ] (must) Play two songs, close Nuvio and start it again: Recently played has both at the top, and the older plays are still there

## Stutter with music videos (Dec 28)

- [ ] (must) Play a song with Watch the video and the words in the video, for two minutes: the picture and the words move smoothly
- [ ] (must) Go through five songs with the video on: the screen does not hitch as each video comes, and nothing flashes
- [ ] In the same video: the words are still behind the people, with no pieces of them missing

## Repairs from the logs (Dec 28)

- [ ] (must) Close Nuvio in the first minute of a new song with the Stage open, three times: no new nuvio_hs_err file is in the logs folder
- [ ] (must) Play a song, then start a film with Dolby or DTS sound, and close it after a minute: the same song goes on from where it was
- [ ] Run build.cmd twice with no change in between and start Nuvio twice: the second start is as quick as always

## Lyrics that follow the music video (Dec 28)

Needs the new Nuvio on the PC (build.cmd) and "Time the words on this PC" on.

- [ ] (must) Play "Numb" by Linkin Park, Watch the video: the words are with the singer from the first line to the last
- [ ] (must) Play "Thriller", Watch the video: no lyrics run during the story, and the words come in with the singing, also after the long middle
- [ ] A video with a longer intro than the song and no captions: within about a minute the Words row says "timing the words…", then the lines are right
- [ ] On such a video, Words earlier or later still moves the lines, and the next time the video plays they are where you put them
- [ ] A song played without its video: the lyrics are as they were before

## The Underground (Dec 28)

Needs the new Nuvio on the PC (build.cmd) and your TMDB key in Settings > Keys. It is a word in Discover.

- [ ] (must) Discover > The Underground > Explore > Films: a list comes within a few seconds, and none of the titles is one you have watched
- [ ] (must) Set depth to 20% and then to 95%, Show picks: the first list has films you know, the second has films you do not
- [ ] (must) Go deeper, Follow three times, My journey, Save journey; close Nuvio, start it, The Vault > Continue: the same stops, on the same one
- [ ] Explore > Music: artists near to one that you play, "Play album" plays the record it names, and what played before goes on until then
- [ ] On a journey go up to an earlier stop, Branch here, Follow: the first way is still there under "Another route from"
- [ ] Play a film from the list and come back: the same title and the same word are in focus
- [ ] Surprise me: nothing on the TV or on the phone names the film before "Reveal title", and Start Premiere starts that film
- [ ] M on a list > Discovery controls: seven out of ten and one country, Apply: every title fits, and Back without Apply changes nothing
- [ ] On a film's own page, hold OK > Go deeper: The Underground opens on that film
- [ ] M on a list > Add editorial notes > Ask once: the notes come in under Why this?, and "What Nuvio used" on ChatGPT's page goes up once
- [ ] A journey of four or more stops > My journey > Create issue > Continue to The Curator > Create: the issue has exactly your stops, in your order
- [ ] Every page can be read from the sofa, also over a bright picture

## The Curator (Dec 28)

Needs the new Nuvio on the PC (build.cmd). For a new issue: the ChatGPT plan, chosen and signed in under Settings > Discover.

- [ ] (must) Discover > The Curator > Open issue > Browse six picks > Memento > Connections, and Back all the way: every page is as you left it
- [ ] (must) Commission an issue on a subject of your own: it opens by itself, each title is a real one, and Play starts the right film
- [ ] In "Bristol after midnight", Play album on Mezzanine starts the whole album; Dummy is Portishead's
- [ ] Premiere on a pick opens the hall; a plain Play afterwards does not
- [ ] Save an issue after reading two picks and start Nuvio again: Saved > Continue opens the third
- [ ] The words are easy to read over the real pictures, also over a bright one, on the TV
- [ ] The Curator with the phone remote and the pad: arrows, OK, OK held and Back

## Explore ending and the Director's notebook (Dec 27)

Needs the new Nuvio on the PC (build.cmd), the ChatGPT plan, Settings > Pre-show > Post-show cards on, and a film that has no cards yet.

- [ ] (must) Watch a film to its credits: the card about the ending has "Explore ending" under it; Down and OK open it, and Back returns to the same card
- [ ] The film stays in its corner on every page of the guide, and no word goes under it
- [ ] A card about how the film was made has "Director's notebook": each detail is true for the film, and Next detail ends on Done
- [ ] Left and Right on a page of the guide never move the cards under it, also with the pad and the remote
- [ ] Read an ending until the credits are over: the page stays, and leaving it goes where the film always goes afterwards

## Catch-up before an episode (Dec 27)

Needs the new Nuvio on the PC (build.cmd), and Settings > Pre-show > Previously on cards on.

- [ ] (must) Start the next episode of a series after more than your break: memories of watched episodes only, "Through" names the last one before a gap, and the episode starts once
- [ ] The episode or its first memory is there within about two seconds, also the first time
- [ ] Characters stops the time, OK says what was last known of somebody, and Back goes on with the same memory
- [ ] Resume a half-watched episode after a long break: the last word is "Resume", and it goes on where you stopped

## Trivia made for a Premiere (Dec 27)

Needs the new Nuvio on the PC (build.cmd), Settings > Discover > AI > Provider on ChatGPT plan and signed in, and Settings > Pre-show with Trivia on.

- [ ] (must) Premiere of a well-known film that you have not tried yet: two facts and two questions come in the hall, true and with no spoiler, and the film starts after them
- [ ] (must) Start the same Premiere again: other facts and questions come, and nothing is asked of ChatGPT
- [ ] (must) Play (not Premiere) on another film: no pre-show, and "What Nuvio used" on ChatGPT's page does not go up
- [ ] Start a Premiere of Liar Liar again: it has its own facts and questions, not Wikipedia's (Dec 28 repair)
- [ ] On a question with Reveal answer: Left and Right move, OK shows the answer in its place, and Start film goes to the film
- [ ] Touch nothing through a whole Premiere: the trivia goes on by itself and the film starts once
- [ ] Every word of the trivia can be read from the sofa, in the hall and with the hall off; the clock is there only with the hall off
- [ ] Unplug the network before a Premiere of a film that you tried: its trivia still comes

## Pop-ups in films and series (Dec 27)

Needs the new Nuvio on the PC (build.cmd), and Settings > Pre-show > Watch-along on.

- [ ] (must) Start a film with the watch-along on: "N notes, spoiler-free" pops up in a top corner with a plop, and the notes after it do the same at their scenes
- [ ] (must) The plop of a note is right for the film: not too loud, not too soft, and none when the film is muted
- [ ] A note about an actor shows the actor's face in the tile
- [ ] The notes are short, true and a bit funny, and give nothing away
- [ ] Pause a film after some notes: the people and the last notes stand at the right as leaning slabs, over nothing else
- [ ] Settings > Pre-show > Watch-along > Plop off: the notes come without a sound

## The Morning After (Dec 28)

Needs the new Nuvio on the PC. Settings > Live TV > The Morning After (in development): On. Then the word stands on the Home line, before Settings.

- [ ] (must) Home > The Morning After: the page names the match and tells nothing of the result, on the TV and on the phone
- [ ] (must) Reveal result, read some pages, Back to Home; change the profile: there the same issue is hidden
- [ ] Verify remote-only navigation at 1080p and 4K, long text and reduced motion
- [ ] Verify playback is untouched through entry, page changes and exit
- [ ] Inspect the locked screen and archive after account changes and process restart
- [ ] Confirm turning off the feature restores existing Sport and Matchday navigation
- [ ] The morning after a match that Nuvio followed: a new issue is there, with the right scorers
- [ ] The archive has this season's matches, newest first, and none of the lines tells a result

## Matchday (Dec 28)

Needs the new Nuvio on the PC. Settings > Live TV > Matchday (in development): On. Then Live TV > Pick for me > Matches, a Manchester United match, hold OK > Matchday. The next one is on 30 December, 19:30.

- [ ] (must) Verify scores stay visible throughout Sport and no navigation starts playback
- [ ] (must) During a match: a goal changes the score and never moves the focus, and Back gives the exact row it was opened from
- [ ] Traverse every reachable Matchday page with the TV remote at 1080p and 4K: good to read from the sofa, and every key does something
- [ ] Where to watch > Remind me, twice: one card two minutes before it starts, and no channel changes by itself
- [ ] An hour before kick-off, Team news: both elevens stand in the right places, with ESPN's name under them
- [ ] After the match: the report names the right scorer, and League table and Next fixture are right
- [ ] Change the profile, the playlist and the ChatGPT account: nothing of the last match or its analysis is left
- [ ] Switch Matchday off: Sport, Matches, Pick for me and the score pop-ups are as before

## Intelligent guide (Dec 28)

Needs the new Nuvio on the PC (build.cmd). Settings > Live TV > Intelligent guide: On. Then Live TV > Groups > Pick for me > For you. For the week ahead, load the guide again once.

- [ ] (must) For you > Remind me on a pick: the card comes two minutes before it starts, and no channel changes by itself
- [ ] (must) Go through every page of For you with the arrows for a few minutes: no sound, no video, nothing starts
- [ ] (must) My channel > Preview > Save plan > Add reminders, twice: each programme has one reminder, and one that you set yourself is still there
- [ ] (must) You'd have missed this > Play replay: the recording plays; when it cannot, the page stays and no live channel comes
- [ ] The three picks and their reasons are right for you after you chose interests in Preferences
- [ ] Remind me becomes Watch at the minute the programme starts, on the same line
- [ ] For you > Guide: the guide opens on that programme, and Back comes to the same page again
- [ ] Watch a pick, then Back: the page is on the same line
- [ ] On your watchlist: a film from your library that is on television is there, and no other film of that name
- [ ] Week ahead: your favourites go more than two days ahead after the guide was loaded again; Open day and Back keep the line
- [ ] Week ahead: Manchester United's own match is marked, and none of the women's, youth or reserve sides
- [ ] Preferences > Hide scores: no score in these pages, and the Sport pages still have theirs
- [ ] Preferences > ChatGPT notes on > Done, then Generate notes: a line on the picks, from one request
- [ ] With the network off: the pages, the reasons and the line-up work, and the pictures may be missing
- [ ] The ten pages are good to read from the sofa, also with a long name and over a bright picture
- [ ] Switch it off: Pick for me is as it was, and the reminders that were set stay

## Read the Room (Dec 28)

Needs the new Nuvio on the PC (build.cmd). Settings > What to watch > Read the Room: On. Then What to watch > Read the Room.

- [ ] (must) Read the Room > Three picks > Play: the film starts, two presses after the first page
- [ ] (must) Every one of the three ends before the finish time, and Back and in again shows the same three
- [ ] (must) Build my evening > Preview plan > Accept: the times are right, and nothing starts by itself
- [ ] (must) Let the film's time go by for ten minutes, then Adjust: the film stays whole, and it says what is left out
- [ ] Start the film from the plan, then Back to What to watch: the plan says "Playing now" and the minutes that are left
- [ ] Just one > Something else > Too long: the next one is shorter, and Undo brings the first one back
- [ ] Hold OK on a pick: its page opens and nothing plays
- [ ] More > Watching together > Guest mode: two people choose, and Finish forgets it
- [ ] The phone, on Mood, Watching together and Privacy: it shows no title and no name, and its arrows still work
- [ ] More > Change mood > Leave me alone: the word is gone from What to watch, and Settings brings it back
- [ ] Turn Read the Room off in Settings: What to watch is as it was, with its bedtime and its Deal again
- [ ] Privacy > ChatGPT notes on, then Three picks > More > Add notes > Send once: a line under each title, from one request
- [ ] The words are good to read from the sofa, also over a bright picture

## Pop-ups on the Stage (Dec 27)

Needs the new Nuvio on the PC (build.cmd) and a free Genius key: genius.com/api-clients, "Client Access Token", into Settings > Keys > Genius.

- [ ] (must) With the Genius key set, play "Hi Ren" by Ren and open the Stage: bubbles with facts pop up in the corners, one at a time, each with a plop
- [ ] (must) A bubble with a question mark is about the line that is sung at that moment
- [ ] The bubbles are good to read: long enough on the screen, short enough, and true
- [ ] Press a key while a low bubble is there: it moves up, off the time
- [ ] The bubbles also come over a music video
- [ ] Stage menu > The story: the explained lines are there, and OK on one goes to it in the song
- [ ] Stage menu > The story, a song that samples another one: OK on the other song plays it
- [ ] Stage menu > Pop-ups: "without a sound" and "off" do what they say

## Better pictures in music videos (Dec 27)

Needs the new Nuvio on the PC (build.cmd).

- [ ] (must) Watch the video of "The Way You Make Me Feel" by Michael Jackson: a real video plays, not a still cover
- [ ] (must) The words in a video: the picture moves smoothly, and it is sharper than before
- [ ] The words still stand behind the people when they move fast
- [ ] A new song with a 4K video (try "Hi Ren"): the words come into the video within about 20 seconds

## Prove It (Dec 27)

Needs the new Nuvio on the PC (build.cmd). Page: `D:\NuvioBuild\prove.html`.

- [ ] (must) Use Nuvio for an evening, close it and start `D:\NuvioBuild\prove.cmd`: the page opens, and what it says you did is right
- [ ] (must) Nothing that the page calls proved is broken in truth
- [ ] After that, `build.cmd` still pulls and builds, and TESTING.md on GitHub has the ticks

## Songs start sooner (Dec 27)

Needs the new Nuvio on the PC (build.cmd).

- [ ] (must) Play "Smooth Criminal" by Michael Jackson from YouTube Music, not from the add-on: it starts within about 6 seconds (it took 41)
- [ ] (must) Play "The A Team" by Ed Sheeran: the album's recording plays, not a live one
- [ ] Play a few songs you never played before from the add-on: each starts within about 5 seconds, and none is much too loud or too soft

## Inside the video (Dec 27)

Needs the new Nuvio on the PC (build.cmd), Words on "the show", and the download that The Band makes. Stage menu > Watch the video, then the Video view.

- [ ] (must) "Lego House" by Ed Sheeran, Stage menu > Watch the video: the video plays (it said "No video for this track" on Dec 27)
- [ ] (must) Watch the video of "Smooth Criminal": it is sharper than before, or nuvio.log says "no sharper video"
- [ ] A new song's video, some minutes in: people move smoothly (every frame is drawn, not every second one)
- [ ] (must) Play "Leave Me Alone" by Michael Jackson, Stage menu > Watch the video: the official video plays (it said "No official video" on Dec 27)
- [ ] (must) A music video with timed words: after some seconds the video fills the screen, and the words stand behind the people in it
- [ ] (must) The picture and the singing stay together, also after holding Right to go forward
- [ ] (must) The video moves smoothly for a whole song, and the sound does not break
- [ ] Billie Jean's video (an old, narrow one): black at both sides, and nobody has holes or a pale rim
- [ ] A video with no timed words: the video in its frame, as before

## The Band, Two voices, It remembers, The Album Film (Dec 27)

Needs the new Nuvio on the PC (build.cmd). Words must be "the show". The first song starts two downloads (140 MB); go on when nuvio.log says "The model that takes songs apart is here", or play another song after some minutes.

- [x] (must) Play a song with "the show" on: Nuvio stays open while the song is taken apart (it closed by itself on Dec 27) (2026-12-27): proved by the log, a song was taken apart to its end
- [ ] (must) Play a song with words and drums: a verse begins with one word at a time that gets heavier with the voice, and a line under it that walks with the bass
- [ ] (must) Stage menu > Hear > all but the voice: after a moment the singer is gone and the music goes on at the same place; "everything" brings the voice back
- [ ] (must) While a song is taken apart, the picture on the Stage moves smoothly and the sound does not break
- [ ] (must) Hi Ren, or Stan: where two voices answer one another, the slash moves to the one who sings
- [ ] (must) Play an album from its first song: near the end of a song the last word fills with the next picture, you go through it, and the next song begins in that picture
- [ ] A song you have played often: marks stand behind its title, and one line gets the whole page
- [ ] The last song of an album: at its end you see the whole album as one line

## The Director on the Stage (Dec 27)

Needs the new Nuvio on the PC (build.cmd). Words must be "the show". Let the song play once from the start, so that Nuvio has read all of it.

- [ ] (must) Billie Jean, on the Stage: the page changes colour when the chorus begins, not before it and not late
- [ ] (must) A Jamiroquai song: some lines fall onto the page word by word with the kick drum, and the other lines are as before
- [ ] (must) Let a song play to its end: after the last line the words write the picture, and it becomes the photograph
- [ ] A Metallica song with a quiet start (One, or Fade to Black): when the band comes in, the slash cuts the words in two; in the quiet part the words fly past
- [ ] (must) A song with words such as rain, fire, whisper or shake: that line does what it says, and the lines next to it are normal
- [ ] (must) Play two songs with words, some minutes apart: in a verse the picture has depth, with the artist moving apart from the wall, and no edge tears or shakes
- [ ] A Ren song: on a long last word the page goes black and you see the picture through the word

## Every version of an album (Dec 27)

Needs the new Nuvio on the PC (build.cmd).

- [ ] (must) Music > Timbaland > Details > About > Read it all again, then back to his page: "Shock Value" is there as well as "Shock Value (Instrumental Version)", and each one opens and plays its own songs
- [ ] An artist with a deluxe edition of an album: their page shows the album and the deluxe edition

## YouTube, Discover and the start (Dec 26, evening)

Needs the new Nuvio on the PC (build.cmd).

- [ ] (must) Music > Discover > Portishead, then Missy Elliott: OK adds them, and they are in Artists
- [ ] (must) Music > Find > chappell roan: she is the first result as an artist, and Right or her page adds her to the library
- [ ] Discover, Right ten times quickly: artists keep coming; when YouTube wants a pause the page says so, and OK still adds the artist a little later
- [ ] **BROKEN** (must) Play five songs from YouTube Music, one after another: each starts within a few seconds and none stops part way (2026-12-28 11:49): the log says Info: (Prove) saw song never-started from=youtube
- [x] (must) Start Nuvio twice after the build: "Preparing Nuvio" may show the first time only, and the second start is quicker than before (2026-12-26): proved by the log, after the one preparation, two starts in a row were quicker than the 2.4 seconds of before
- [ ] Play an add-on album with a song of over five minutes: the visualiser works in the song after it too
- [ ] (must) After the Kotlin update: Home, Music, YouTube and Live TV open, a film plays, and your library and Continue watching are as before

## Repairs after the tour of every screen (Dec 26)

- [ ] (must) Films > a title > Details, then Back twice: the second Back goes to the list, without an arrow first
- [ ] (must) Settings > a page, then Escape: back to the front; Escape in an empty Search goes back too
- [ ] (must) A series > Sources: the 4K files stand over the 1080p and 720p ones, and Best match is a 4K file
- [ ] Leave Home alone until the words go, then press Down once: the words are back and the next title is in focus
- [ ] What to watch > Ends By in the morning: the times go on until bed, and no episode is hours long
- [ ] Live TV: a programme with a common name shows its own picture or the channel's logo, never another title's
- [ ] YouTube > New: an album put up at once is one tile with the artist's name; OK opens the channel
- [ ] Music > Your 2026: black page, no rings of colour, small type, and Back leaves
- [ ] Your 2026 > Top artists, and a film with a long title: all the words stand left of the slash
- [ ] (must) Music > Do It Again by The Beach Boys, the Stage: the words follow the song
- [ ] (must) Music > Discover: an artist you do not have, large, and after a moment the chorus of a song of theirs
- [ ] (must) Discover: OK, and the slash goes over the page and "In your library" is there; then they are in Artists
- [x] (must) Play an album, open Discover, let a song play, then Back: the album goes on where it was (2027-01-01): proved by the log, the album went on where it was
- [ ] Discover: Right is the next artist, Left the one before, Up another song, and Down artists like this one (Back returns)
- [x] Discover: hold OK > Not for me, and that artist does not come again (2026-12-31): proved by the log, twenty others came after it, and never that artist
- [ ] Music > Find an artist you do not have, OK: "Add to the library" is in focus over the name, and OK adds
- [ ] Music > Find, go down to a song and press Right: its artist is added
- [ ] The Stage > menu: Add and the name of the artist, when you do not have them
- [ ] F11 after a start in full screen: the window gets its old size and place back

## Music no longer ducks (Dec 25)

- [ ] (must) Music from YouTube Music, a song with heavy drums or bass: the voice and the other instruments stay at one level under each beat
- [ ] A song you have never played: the volume does not move from its start to its end
- [ ] An album, then a playlist of old and new songs: they are near enough the same volume, and a quiet one is not too quiet

## Old look removed, part 3 (Dec 25)

- [ ] (must) Settings: open five or six pages and change something on each; the keys, Back and Find work as before
- [ ] (must) Live TV: Groups, a group, a channel, the Guide, Pick for me and Fewer channels all open, and a channel plays
- [ ] (must) Live TV, the Search key: a line to type on stands at the top; type a part of a channel's name, Enter goes to the channels found, Escape shows all channels again
- [ ] Live TV > Groups: Films to play and Series to play open your provider's films and series, and Load again loads the playlist again
- [ ] Hold OK on a title and open a dialog (Delete in a playlist, for example): the clock is in its corner, and Back closes it
- [ ] Settings > Collections > open one: the page is in the new look; change its name and save it
- [ ] Music > Playlists > Change the list: OK on a song offers Play from here, Move up, Move down and Take it out, and each one works
- [ ] Films > a title > the source list > Sources: a source plays, and a series still starts the next episode

## AI on your ChatGPT plan (Dec 25)

- [ ] (must) Settings > Discover > AI > Provider > ChatGPT plan > Sign in with ChatGPT: the browser opens, and after the sign-in the row names your account
- [x] (must) With ChatGPT plan chosen, a season's recap (or an AI row's Generate) gives an answer (2026-12-25): proved by the log, a recap was written after the sign-in
- [x] Restart Nuvio: you are still signed in, and an answer still comes the next day (2026-12-26): proved by the log, an answer came on a later day, without another sign-in
- [ ] Sign out of ChatGPT: the row says Sign in again, and Nuvio is gone from the apps in ChatGPT's settings

## Low list (Dec 25)

- [ ] (must) Films > a row: press V until it says "Low list": the titles stand at the foot and the picture above is clear
- [ ] Low list: open a title and go back: the name flies up from its place at the foot and returns there

## Menu pictures of what the word opens (Dec 25)

- [ ] (must) Home line, Music: only artists behind it, a new one every few seconds, never a film or a series
- [ ] (must) Home line, YouTube: videos of your channels; Live TV: what is on now on your favourites
- [ ] Music's own line: Albums, Artists and Playlists each have a picture that fits
- [ ] Settings: Music, YouTube and Live TV show the same kind of picture as on the Home line

## Repairs after the close look (Dec 25)

- [ ] **BROKEN** (must) Start Nuvio: the splash fills the whole screen from the first moment (2026-12-26): it still goes from half the screen to all of it
- [ ] (must) Start Nuvio after the second repair (Dec 26): the splash fills the screen from the first moment and never changes its size
- [ ] (must) Home line: press Left and Right several times, also quickly: no picture looks double on either side of the slash
- [ ] F11 out of full screen and back: the picture fills the window both times
- [ ] (must) Films > Continue watching: the title in focus is fully white, with a thin line under it that is white as far as you saw it
- [ ] (must) Pause a film: the line is white up to the accent mark and dim after it; press Down and "Subtitles" is large and heavy
- [ ] (must) Open the sources of a film: "Best match" stands over the first line, and no two lines are the same
- [ ] A source line whose foot says "2 copies": hold OK, choose Another copy, and it plays
- [ ] A film with the watch-along on: small points stand over the line, and a note comes when the mark reaches one
- [ ] Start a film: the title, its size and the clock stay where they are when the film begins; no X unless the mouse moves
- [ ] Live TV: a channel loads with its name at the bottom left and three slashes, and changing channels stays quick
- [ ] Live TV guide: the picture shows faces, and no channel is cut in two at the foot
- [ ] Music and YouTube: the small line stands under the word in focus on each word, also on Source
- [ ] What to watch: the narrow panels show faces, and each panel in focus says when it ends
- [ ] What to watch in the evening: "Bed at" stands under "What to watch" and no slash goes through it; Up still changes it
- [ ] The Auditorium: somebody drinks with the elbow low, and the usher's hat and the scarf look right

## Sung letters take the slash's colour (Dec 24)

- [ ] (must) Play a song with Words: each letter turns the accent colour when the slash has gone past it, and the letters that are not sung yet stay dim
- [ ] In a chorus with a pink page the words are still black and light, and can be read

## Phone remote: one page (Dec 24, needs the new Brain too)

- [ ] (must) Brain > House > Remote, swipe up and down on the pad over Films: the TV's list moves with each swipe, and the phone shows the same title and picture
- [ ] (must) Tap Continue, Films, Series, Live TV, Music and YouTube one after the other: the TV goes to each, and the key of the place it is on is filled
- [ ] (must) Films, a title, then the red Play: the film starts (or the source list opens) without its page first
- [ ] Leave Home alone until only the picture is left, then swipe once: the words are back and the title has moved
- [ ] Open a title's page and swipe through its places, then Back on the phone: the pad follows, and Back goes one place up
- [ ] Music and YouTube: swipe on an album wall and on a video wall: the pad's names are the ones the TV goes to
- [ ] Continue pressed twice: from the series you go on with to the films, or back

## Fewer keys (Dec 24)

- [ ] (must) While a film plays: P, E, R, F8 and I do nothing; Space, J, L, S, A, C, O and Tab do what they did
- [ ] On Home: L, D, C, P, T, R, I and N do nothing; H, S, V, U, Y and O still work
- [ ] Settings > Keyboard shortcuts: a shortcut without a key says "No key", and one you give it works

## The words timed on this PC (Dec 24)

- [x] (must) Settings > Voice control: download Standard; Settings > Music > Time the words on this PC: on. Play a song whose Words row in the Stage's menu says "timed by line": it says "timing the words…" for a while, then "timed by word" (2026-12-24): proved by the log, songs were timed word by word
- [ ] (must) That song: the words light up as they are sung, better than before
- [x] Play the same song again: it says "timed by word" at once (2026-12-27): proved by the log, a song that was timed before had its words at once
- [ ] A song with loud guitars, and a fast rap song: the words are no worse than with the switch off
- [ ] While the words are being timed, the music does not stop or crackle and the Stage stays smooth
- [ ] Skip to another song while the words are being timed: the new song gets its own words
- [ ] Words earlier or later, a few steps: the words move with it
- [ ] The switch off: the song goes back to "timed by line"

## Old look removed, part 2 (Dec 24)

- [ ] (must) What to watch: choose a film and press Play: it starts (or the source list opens), and Back does not start it again
- [ ] (must) A YouTube video: Back closes it and you are in the YouTube tab where you were; no small player stays in the corner
- [ ] What to watch: choose a series and press Play: the right episode starts
- [ ] What to watch: a film with Premiere: the pre-show comes first
- [ ] YouTube playlist: play a video to its end: the next one starts
- [ ] YouTube watch page: OK on the channel's name opens that channel in the YouTube tab
- [ ] A film in the corner (the picture in picture button, then Browse): it plays on while you use Nuvio, and its X closes it
- [ ] Say "play" on a title's page: it plays

## Old look removed, part 1 (Dec 24)

- [ ] (must) Start Nuvio: Home opens with Continue watching first, as before, and all your rows are there
- [ ] (must) Library: a Playlists row and a History row are there; OK on a playlist opens it
- [ ] Open a long catalog page and go right for a while: more titles keep coming
- [ ] Open a collection's folder, a person, a studio (from a title's facts) and the calendar: each opens, and Back returns to where you were
- [ ] Search for a film, open it, and press Back: the results are still there
- [ ] Library with a media server connected: its library is a row, and it loads more at its end
- [ ] Change the profile: Home shows the other profile's rows

## Accent colour (Dec 24)

- [ ] (must) Settings > Home screen > Look > Accent colour > Blue: the slashes on that page change at once, and Home, Live TV and Music are blue too
- [ ] (must) Play a film: the slashes and the played line in the player are blue, also after Nuvio was closed and opened again
- [ ] Your own colour: type #35C274 and save: everything is green; type words that are no colour: nothing changes
- [ ] A song with Lyrics as a show, in the chorus: the page has your colour and the words on it can be read
- [ ] A Premiere's trailers: the slash before the name has your colour

## The cuts on every screen (Dec 24)

- [ ] (must) A title's Details: Right and Left through Episodes, Cast, More like this: the pink slash takes the words with it, and nothing flashes
- [ ] (must) The same page, Right to Cast and Left back, quickly and many times: the white or black page follows the slash, and the last place is the right one
- [ ] (must) Live TV: Left and Right between Groups, the channels and the Guide: the slash goes the way of the key, and the keys work at once
- [ ] Live TV, Up and Down through channels with a programme picture: the next picture slides in from the side the key points to
- [ ] Sources: Left and Right between the qualities: the old list goes behind the slash with its own rows
- [ ] Music and YouTube, first page: Left and Right bring the next picture behind the slash; OK dives in, Back dives out
- [ ] YouTube > History: Left and Right change the day behind the slash
- [ ] Settings: Left and Right between the groups, also to Find and back
- [ ] The Stage without Lyrics as a show: Right brings the next song's picture behind the slash
- [ ] Live TV > Pick for me and Fewer channels: Left and Right are the slash there too
- [ ] What to watch > The Map and The Pile: the picture moves the way of the key
- [ ] Is it too much anywhere? Say on which screen

## Fewer channels in the look (Dec 24)

- [ ] (must) Live TV > Groups > Fewer channels: choose countries, languages and kinds, go to Done, OK on Save: the lists and the guide have only those channels
- [ ] (must) Open it again, change something, and press Back until it closes: nothing has changed
- [ ] The large number and the slashes follow each OK, without a wait
- [ ] The examples at the foot are real channels of the choice in focus
- [ ] First ten: OK on a channel gives it the next number, and after Save it is in Favourites
- [ ] Done > Show every channel brings all channels back
- [ ] With the light theme on, everything on the page can be read

## Whole heads, or no cut-out (Dec 24)

- [x] (must) Play a song with words and leave it for a few minutes: the file `birefnet-lite-512.onnx` (192 MB) is in `models` in Nuvio's data folder (2026-12-24): proved by the log, the file is there, whole
- [ ] (must) 2Pac, Words, in the chorus: his whole head is on the pink page, the top too
- [ ] (must) Go through 10 pictures with Next picture and wait at each one: no cut-out has a part of a head missing (the words in front of the picture and nobody cut out is right too)
- [ ] (must) A chorus on a picture where nobody is cut out: the picture stays, there is no empty pink page
- [ ] The music does not stutter while a new picture is looked at (about 10 seconds the first time)
- [ ] A picture you have seen before, after a restart of Nuvio: the singer is there almost at once
- [ ] The Blues Brothers: both men are whole, and nobody from the crowd is on the pink page

## Repairs after the screenshots (Dec 24)

- [ ] (must) Player: pause with subtitles on: the subtitles go while the title and the tools show, and come back when you play again
- [ ] (must) Sources: the size is the first and largest word, and quality, WEB or Blu-ray, sound and language are beside it without touching
- [ ] YouTube: the words of the menu can be read on every picture
- [ ] Search: type "dune" on a keyboard: one letter is heavy, and with the remote the arrows go on from there
- [ ] Settings: the group is Appearance, with Home screen and Display and language in it
- [ ] What to watch > Ends By: The IT Crowd is there once, and all names at rest have the same size
- [ ] Search "room for romeo": the same picture is not there twice
- [ ] YouTube > New: a video with black bars in its picture fills its tile
- [ ] Music > an artist without a story (Jamiroquai): the slashes in the line under the name are pink
- [ ] Stage, Words, before the singing starts: only the artist stands at the top; the song's name comes there with the first line

## Many more pictures, and a better cut-out (Dec 24)

- [ ] (must) Michael Jackson on the Stage, hold OK: Next picture says how many there are, and it is far more than 4
- [ ] (must) Next picture shows the next one each time you press OK, and the menu stays open
- [ ] (must) Go through 10 pictures of an artist: all are of that artist (Not this picture takes a wrong one away)
- [ ] Two songs by the same artist start with different pictures
- [ ] (must) Thriller (white suit, tiger), Words: his arm and his leg are there; the Dangerous-style painting has no square holes on the pink page
- [ ] A long held word grows as a whole, without a step in a letter
- [ ] An artist with few pictures (Ren) also has more than before

## The player outside Music (Dec 24)

- [ ] (must) Play a song and go to Home: the old card is gone, a thin pink line at the bottom edge shows how far the song is, and the song's name is under the clock for 6 seconds when a new song starts
- [ ] (must) The music key (Y on a pad) on Home opens the new page: Pause / Next / Previous / Like / Queue / Stage, and Left, Right and OK work
- [ ] (must) Back closes it, and the arrows work on Home again at once, on the same title as before
- [ ] Up, or OK on Queue, goes to the next songs; OK plays one, Left or Back goes to the words again
- [ ] OK on Stage opens the Stage; Back from there goes to the page you came from, and the arrows work
- [ ] With the mouse: a click on the bottom edge opens the page, a click on an empty place closes it
- [ ] The pink line is not on the screen during a film, on the Stage or on the Music pages
- [ ] Settings, Live TV and What to watch: the line and the song's name are not in the way of anything

## Hands, more pictures and the early cut-out (Dec 23)

- [ ] (must) Money Game, Pt. 3 (Ren), Words, on the picture with his hand at his mouth: hand, nose and ear have their own colour, without grey patches, and the shirt is a light grey
- [ ] (must) Play a song, wait about ten seconds, then open the Stage on Words: the singer stands in front of the picture almost at once
- [ ] Skip to a song by another artist from the queue: the singer comes about as fast
- [ ] (must) Leave the Stage open on an artist who had one or two pictures: there are more now (each stays 20 seconds)
- [ ] In a close-up no word loses its whole last letter behind the singer, and the tail of a large y is not on the row under it

## Half a face was cut out (Dec 23)

- [ ] (must) She Caught the Katy (The Blues Brothers), Words, in the chorus: both men are whole, with their hats and faces
- [ ] Other artists whose cut-out was good before (2Pac, Plan B) are still good

## The words show: broken words, and white on white (Dec 23)

- [ ] (must) Do For Love (2Pac): "can't" is one word, without gaps round the apostrophe
- [ ] (must) On the picture with the white bandana every white word can be read, and his face looks natural

## Not this picture (Dec 23)

- [x] (must) On the Stage, with the picture you do not want, hold OK > Not this picture: another picture of the artist comes, and the bad one does not come back, also after a restart (2026-12-27): proved by the log, after a restart three other pictures of the artist came, and not the one you left out
- [ ] The picture does not change by itself while the menu is open
- [ ] Hold OK > Bring pictures back: the picture comes round again
- [ ] The picture you left out is not behind the artist in Music > Artists either

## Artists whose picture stayed blurred (Dec 23)

- [ ] (must) Music > Artists: 2Pac and The Blues Brothers each get their own sharp picture
- [ ] Go fast down the list of artists and stop: the picture is that of the artist in focus, if need be after some seconds
- [ ] Play a song by The Blues Brothers and open the Stage: the picture behind the words is sharp

## The words keep off the face (Dec 23)

- [ ] There is no small next line under the large words any more, and the large words stay clear of Words / Cover / Record / Visual
- [ ] (must) Play She Said (Plan B) with Words: no word is on his face, and every word shows its first letter
- [ ] (must) The dark shadow behind his neck does not hide letters any more, and his shirt is still whole
- [ ] When the picture changes during a line, the words go out and come back in their new places without a jump
- [ ] A picture of a band: the words are not on the faces, or on as few as there is room for

## The words are a show (Dec 23)

- [ ] (must) Play a song with lyrics and open the Stage's Words: every line fills the screen, and the pink slash goes through each word as it is sung
- [ ] (must) With a picture of one clear person, that person stands among the words, some behind and some in front, and the edge of the hair looks right
- [ ] (must) The movement is smooth on the TV, with no stops when a line changes
- [ ] In the chorus the screen turns pink along the slash and turns back after it; song name, clock and foot can still be read
- [ ] A long gap shows three great slashes, and the song's title is there before the first line and after the last
- [ ] Hold OK > Words goes through the show, Scroll, Calm, Loud and off, and the choice stays for the next song
- [ ] A picture of a whole band, or a cover with nobody on it, still looks right
- [ ] Skip through several songs quickly: the cut-out person is always the one in the picture

## The player's words at the top (Dec 23)

- [ ] (must) Start a film that has a parental guide (A Room for Romeo Brass) and press Pause at once: the ratings stand under "Playing" or "Paused" and not on it, as "Profanity / severe"
- [ ] The y and g of "Playing" are whole, and the clock is the same as on Home
- [ ] Open Subtitles while the ratings are there: they go, and nothing is written over the list

## Search opened the cast and not the sources (Dec 23)

- [ ] (must) Search for a film (George Michael: The Faith Tour, A Room for Romeo Brass) and press OK on it: its page opens with Play, and OK on Play goes to the sources
- [ ] (must) The same from the Library, a collection's folder, a person's titles, and Discover's Make your own
- [ ] On that page Down goes to the cast; Back comes to Play again, and Back once more to the results
- [ ] A series from Search opens on its page too: Play goes on with the right episode, and Episodes shows the list
- [ ] On Home, Details on a film's page still goes to the cast, and Episodes on a series' page to its episodes

## What to watch, the bar and the splash: eight repairs (Dec 23)

- [ ] (must) What to watch: a series says "3 episodes end at 00:11" with the whole time, and no words touch a pink slash, also with a long title at the side
- [ ] (must) Move the mouse to the top edge in What to watch: the page's own name does not show behind the words of the bar
- [ ] In What to watch, the thin words at the top left and over the title are easy to read on a bright picture
- [ ] The line at the foot of What to watch has only Deal again, Ends By and Coin Toss
- [ ] The splash: Nuvio and Home Theatre stand on one line, with the same space at the left and the right

## Premiere: no empty screen (Dec 23)

- [ ] (must) Start a Premiere and touch nothing: when the curtain opens, the film's picture stays on the screen until the intro clip starts, and "Starting your pre-show" is gone
- [ ] (must) The next clip starts almost at once after the one before it
- [ ] (must) Through a whole Premiere there are no words under the cinema screen (Trailers / Trivia / Rating / Film is gone); the trivia, rating and film cards still come on the screen itself
- [ ] Skip the hall quickly with OK: the picture stands there, and after a few seconds it goes darker with three slashes and "Esc to skip"
- [ ] Esc in the hall, and the film starts at once

## The splash, and Source in Music (Dec 23)

- [ ] (must) Start Nuvio: Nuvio / Home Theatre stands on a flat page, then the slash grows to the top and the foot and the screen opens along it, smoothly, on a finished Home
- [ ] The splash is the light page when the look is set to Light, and it also comes when you change profile
- [x] (must) Music has the word Source (with your add-on's link set). OK goes through Both, YouTube Music and Add-on, and it is still the same after a restart (2026-12-28): proved by the log, each source was chosen, and the last one was still there after a restart
- [ ] Source on YouTube Music: start an album the add-on has. It never changes to lossless, also not at the next songs
- [ ] Source on Add-on: start an album from Listen again. The first song is lossless, or plays from YouTube Music when the add-on does not have it
- [ ] (must) Find: type an album the add-on has. After a second or two it says lossless, and an album or song that only the add-on has opens and plays

## Upstream, under the hood (Dec 23)

- [ ] (must) Open a series' page, go to another title from it, then Back: the first page is complete, with all its seasons and episodes
- [ ] (must) Films and episodes start as before, with the right colours (HDR and RTX too), and no black screen when you pick another source in the player
- [ ] Stay on a title on Home until its trailer plays: it starts, and a title whose trailer YouTube refuses goes back to the art
- [ ] Use another program for two minutes, then go back to Nuvio: Home is there at once, with its picture

## Sleep check (Dec 23)

- [ ] (must) Set Sleep check to 2 episodes in Settings, Playback. Start an episode, touch nothing, let the next one play to its end: "Asleep?" fills the screen and no episode starts (to be quick, go to about 5 minutes before the end first)
- [ ] (must) Do not answer: after two minutes the lights go off and the screen is black. A key brings Nuvio back, and Continue watching offers the place where you last pressed a key
- [ ] After that, the episodes that played on are not marked as watched (also on Trakt or the service you use)
- [ ] Carry on starts the next episode
- [ ] Back to S.. E.. starts that episode at the place of your last key
- [ ] Press a key on the phone remote during the second episode: no question comes at its end

## You know this face, and Whole career (Dec 23)

- [ ] (must) Switch on You know this face in Settings, Playback. Play a film with an actor you know, wait a minute, press Up: under the names it says "You saw him in ..." with one or two titles you did see
- [ ] Up and Down through the names: the line changes with the name, and is not there for someone you have not seen
- [ ] The titles it names are right: the actor is in them, and you finished them
- [ ] In a series: the same, and the series that is playing is never named
- [ ] (must) Switch on Whole career in Settings, Layout. Open an actor's page: "N of M films" stands at the foot, with a line for each film
- [ ] The count is about right for an actor you know well
- [ ] Left to Films on that page: the films you did not see are dimmer than the ones you did
- [ ] A director's page counts the films they directed
- [ ] An actor you have never seen: the page is as it was, with no number

## New look: Home, Films and Series (Dec 22)

- [ ] (must) Home is one line of words over full-screen fan-art; Left and Right move it smoothly, with the word you are on heavy and in the middle, and each word opens the right place (Settings too)
- [ ] (must) Films opens on Continue watching; Up and Down go through the titles, Left and Right go to the next row, and OK on a started film plays it
- [ ] (must) Holding Down through a long list stays smooth on the TV, and the picture follows when you stop, with no black flash
- [ ] OK on a new film opens its page (title, facts, stars, story, Ends at); Left and Right go through Play, Details, Trailer and Add to library, and each one works
- [ ] A series page says Episodes, and it opens the episodes; Back returns to the same title in the list
- [ ] V or the Menu key goes through List, Strip, Grid and Billboard, and the choice is kept after a restart
- [ ] In Strip and Grid, Left and Right go through the titles; Up and Down past the edge go to the next row
- [ ] The words are easy to read over your brightest fan-art, from the sofa
- [ ] After about 15 seconds without a key the words fade and the art drifts; any key brings the words back and does nothing else
- [ ] Settings > Home screen: Theme Light makes Strip, Grid and Billboard pale with black type; Fan-art brightness changes the picture
- [ ] Nuvio Remote's Home still shows the row and moves the TV

## Nine more repairs (Dec 24)

- [ ] (must) Sources: at least six sources show at once when there are that many, and there is no pink line at the foot
- [ ] (must) What to watch: "New to you" is never something you have watched in Nuvio or on Trakt
- [ ] What to watch: Safe is not a title from Continue watching
- [ ] Ends By: the pink line has as many episodes as the row says, and stops before Bed
- [ ] Search "room for romeo": A Room for Romeo Brass is first, with only a few other titles after it
- [ ] Search: a title that has only a poster shows the whole poster, no words cut off
- [ ] Search an actor's name: their films still show
- [ ] YouTube: every video on the wall has its name under it, heavy for the one in focus
- [ ] Jamiroquai's page: the name does not cover his face, and Runaway is with the singles
- [ ] The player says "Skip recap" and "Skip intro"

## Through the title into the film (Dec 24)

- [ ] (must) Play a film, choose a source: the title stands large at the bottom left with three pink slashes, no logo and no spinner, then the camera goes through a letter and the film plays inside the letters until it fills the screen
- [ ] (must) The flight is smooth on the TV, and the film is moving inside the letters, not black
- [ ] The title does not jump between "Finding source" and "Loading"
- [ ] The same with an episode, and with a film that you carry on in the middle
- [ ] Start a Premiere: after the hall the film starts without a second flight
- [ ] A live channel still has its own loading page

## New look: Premiere (Dec 23)

- [ ] (must) A film that you have not started has a second word beside Play: Premiere (Home's page of the film, its full page, and What to watch). OK on it, pick a source, and the camera goes through a letter of the title into the film's picture, then back out of it into the hall
- [ ] (must) Play on the same film goes straight to the film: no trailers, no hall
- [ ] (must) In the hall: the curtain closes on the pink slash, people walk in, the lights go down, the curtain opens, and the trailers play inside the hall's screen, exactly on it and not beside it
- [ ] Each trailer comes in with the pink slash over its picture; its name and year stand at the bottom left for a few seconds, then go
- [ ] Under the screen: Trailers / Trivia / Rating / Film, and what plays now is heavy
- [ ] When the trailers are over, the camera goes nearer for trivia and the rating, and you can read every word from the sofa
- [ ] A fact with a number shows the number very large, and it counts up. In the quiz, wrong answers are struck through in pink
- [ ] The walls take the colour of the trailer, left and right by themselves
- [ ] (must) During a trailer the seat backs and people's shoulders take its colours too, those at the left the left side's and those at the right the right side's, and it does not pull your eyes off the trailer
- [ ] For trivia, the quiz and the rating the hall takes the colours of the picture behind the words, and changes when that picture does
- [ ] Feature presentation: the hall goes dark for the film's name, then fills with the picture's colours as the page opens, and the name stays inside the screen
- [ ] Arrows choose your seat while the curtain is closed, and the phone's seating plan still works
- [ ] OK goes on to the next part, Back leaves everything and starts the film
- [ ] (must) After the film (let it end by itself): the curtain closes, people leave, your ticket is printed and torn, then What next; OK there opens the title's page, Back returns to the film's page
- [ ] Settings > Pre-show > Premiere > Your tickets: your old tickets are all there, in the new form
- [ ] The intermission: the minutes left are as tall as the page over the film's picture, and OK brings the film back
- [ ] After the credits start: the post-show cards stand at the left and nothing is under the small video

## New look: motion on Home (Dec 23)

- [ ] (must) Left and Right on Home: the pink slash crosses the screen, with the old row in front of it and the new row and its picture behind it
- [ ] (must) Hold Down in a long row: the list runs evenly, without a jerk at each step, leans like the slash, and stops on the right title
- [ ] (must) OK on a title: its name flies to the middle while the others part; Back plays it the other way and lands on the same title
- [ ] Up and Down, a little slowly: the next picture is there at once (it is decoded ahead), and slides in from the side the key points to
- [ ] Press Left and Right fast, many times: no flash, no black picture, and the last row is the right one
- [ ] The last title of a row: Down gives a little and comes back
- [ ] Hold OK: a pink line fills under the name, then the page opens; a short press shows no line
- [ ] Leave Home alone for 15 seconds: the names go one after another; the pictures that follow change with slices, doors and a dive
- [ ] Mark a film as watched from More: the slash strikes its name in the list
- [ ] Strip, Grid and Billboard: a new row still comes in behind the slash, and the pink frame in Grid glides
- [ ] The same held key in Live TV, Settings, Music, YouTube and a season's episodes: the list runs evenly there too
- [ ] Is it as strong as you want it? Say faster, calmer or bigger, and which cut

## Games removed (Dec 23)

- [ ] (must) After the update Nuvio starts, and there is no Games in the navigation, the panel ring, Settings or the Keys page
- [ ] G does nothing on Home; Up from the list still reaches the top bar, and Back works as before

## New look: Pick for me in Live TV (Dec 23)

- [ ] (must) Live TV, Groups, Pick for me: each way says its answer beside it, and the picture changes with it; Back returns to the groups
- [ ] (must) One thing: OK watches it; Left or Right to Something else, OK, gives another
- [ ] (must) Films or Three things: OK on one that is on plays it; OK on a later one says when Nuvio changes to it, and it does
- [ ] Holding OK on a programme opens its page; Back returns to the same line
- [ ] Tonight: Yes to all of it changes channel at each start; Call it off stops that
- [ ] Starting soon and I have time: go up to the choices, OK opens them, and the list follows the new choice
- [ ] Sport and Matches: a match has its score or its time; holding OK offers its channels and It is not on that one
- [ ] Following: Follow something else takes a title typed or spoken; holding OK stops following
- [ ] Just ask: OK on an example answers; Not that gives the next one
- [ ] Nuvio Remote's Live TV shows the ways and their lines, and a tap does what OK does
- [ ] A channel's page (hold OK) now also has Your 40 and Hide this channel

## New look: All the details in Music (Dec 23)

- [ ] (must) An album, More, All the details: Left and Right go through Record, Songs, You, Cut to fit, Sound, Lineage and People; Back returns to the album
- [ ] (must) Songs there: the story of the song in focus is at the right; OK plays it; holding OK has Other versions and Read its story
- [ ] (must) Hold OK on an artist, All the details: About, Songs, Records, Career and Similar; Back returns
- [ ] Record: Read the notes opens the whole text; OK turns the page and closes the last one
- [ ] Write your own (a keyboard is needed): type, Ctrl and Enter saves, Escape leaves; the first text comes back with Go back to the first notes
- [ ] Cut to fit: How long and What for open a list on the choice made; Play the cut plays only those songs
- [ ] Sound: the songs you have played are on the map; Play it that way follows the pink line
- [ ] Lineage: OK on a record you own opens it; OK on a grey one looks for it in Find
- [ ] People: OK on a name has their songs here and their other records
- [ ] An artist's Records: Show changes the kind; Only what plays here, no, adds the ones that don't play, in grey
- [ ] An artist's Career: the pink mark moves along the line of years with the row in focus

## New look: Calendar (Dec 23)

- [ ] (must) The Calendar opens on today, or the next day with something in it; Left and Right change the day, Up and Down go through that day
- [ ] A title says its episode and time ("S2 E5 / 21:00"); OK opens its page and Back returns to the same day
- [ ] Going far to the right loads the next months

## New look: Library, folders, people and studios (Dec 23)

- [ ] (must) Library: Films or Series, then Left and Right go through Added last, Not watched, your lists, A to Z and genres
- [ ] (must) A collection folder on Home opens in the look, with its sources as rows; more titles load near the end of a row
- [ ] A face in a title's Cast opens the person: name, facts and life story with the portrait; Down reads on, Right goes to their titles
- [ ] A studio, a network or an award in a title's Facts opens as rows (Popular films, Newest series, Winners)
- [ ] OK on a title there opens its page; Back returns to the same title, and Back again leaves the page
- [ ] V changes the view there too, and holding OK opens the title's menu

## New look: Trailers on Home (Dec 23)

- [ ] (must) Settings, Home Layout, Trailers on Silent: stay on a film for about 6 seconds; the words go, the screen goes dark and the trailer fills it
- [ ] Any key stops it and only brings the list back (it does not also move or open)
- [ ] A move of the mouse stops it too, and the keys still work after it
- [ ] When it ends the words stay away and the pictures go on; the same title does not start again by itself
- [ ] With sound: it is heard; with music playing it stays silent and the music goes on

## New look: Settings cleaned up (Dec 23)

- [ ] (must) Settings, Sources, Integrations, Keys: the keys you had are all there as Saved, and films still have pictures and scores
- [ ] (must) Home, Films, Live TV, Music and the player all open in the new look after the update
- [ ] Home Layout has two short parts, The look and What is in the rows, then Continue watching and the catalogs
- [ ] On a page that needs a key (TMDB, Lights) the key's row opens Keys on that key, and Back returns
- [x] Type a key once in Keys: AIOMetadata and AIOStreams restart by themselves and still answer (2026-12-23): proved by the log, on the Keys page the add-ons stopped, started again and were ready, while Nuvio stayed open
- [ ] There is no Random Play row or page; Settings, Playback, What to watch has the bedtime and the rest

## New look: Rating, comments, lists, theme tune (Dec 23)

- [ ] (must) A title, More, Your rating: Left and Right change the large number, OK saves it, and it is there when you open the title again
- [ ] (must) A well-known film with Trakt connected: Comments is after Facts; OK reads one, Down reads on, Right goes to the next
- [ ] A comment that gives the story away is hidden until you press OK
- [ ] More, Choose its lists: tick a list, Save, and the title is in it
- [ ] The theme tune plays on a series' page (when it is on in Settings) and stops when you go Back
- [ ] An episode has its IMDb score at the foot; on an anime with filler it says Filler

## New look: More for a title, and the last panels (Dec 23)

- [ ] (must) A film's page, More, Watched: the page then says Watched; do it again to take it back
- [ ] (must) A series, hold OK on its page or on Cast, Any episode: an episode plays, by chance
- [ ] The story so far (AI recap on in Settings): it tells the story up to your next episode and gives nothing away after it
- [ ] A series, More, All watched: the first OK only asks "sure?"; moving away forgets the question
- [ ] Hold OK on a season: Watched marks that season only
- [ ] Facts: awards are there on a well-known film, and OK on a studio opens its titles
- [ ] (must) In a film: More, Everything else opens the player menu in the new look, and the keys reach all of it
- [ ] In a film: Subtitles, Look, Everything else: change the size and the colour, Back returns to the film
- [ ] In a film: Picture, Your own colour: Left and Right change it while the film is in sight
- [ ] Hold the mouse on the profile picture at the end of the bar: the profiles are a list; a locked one asks for its PIN
- [ ] Right-click Library in the bar: a list with Local library and its settings

## New look: Menus, dialogs and the top bar (Dec 23)

- [ ] (must) Hold OK on a title you are watching: what you can do is a list over the dark, OK does it, Back leaves
- [ ] (must) A question (take a title off, delete something): it opens on Cancel, Right goes to the other answer, OK answers
- [ ] (must) A dialog with something to type (an API key in Settings): type it, Down leaves the line, Save saves it
- [ ] (must) A long dialog (Pre-show, What plays; a Usenet provider): Down gets to its last answer, and what is in focus is in sight
- [ ] Put the mouse at the very top edge: the bar comes as words, and a click opens the place
- [ ] The mouse on a page's own words at the top (Live TV's groups): the bar does not come in the way
- [ ] Right-click a title with the mouse: a small black list at the pointer
- [ ] A message (add a title to your library) is under the clock, and it can be read from the couch
- [ ] The profile picture at the end of the bar still opens the profiles
- [ ] Click beside a dialog with the mouse: it closes

## New look: Settings (Dec 23)

- [ ] (must) Settings opens on its front: Left and Right go through the groups at the top, Up and Down through the pages, OK opens one, Back comes back to it
- [ ] (must) On a page, Up and Down go through every setting; Left and Right change the one in focus, and it does change
- [ ] (must) OK on a setting with more than two choices opens them as a list; pick one, and you are back on the same setting
- [ ] (must) Type a few letters of a setting's name anywhere in Settings: it is found, and OK goes to it on its page
- [ ] The text at the foot is about the setting in focus, and all of it can be read from the couch
- [ ] A slider (App UI Scale): Left and Right go in steps, and the line moves with it
- [ ] Addons, with your own addons: every button can be reached with the arrows, and the pink slash shows where you are
- [ ] Local Library, Controls and Collections: the parts that are not plain settings are large enough to read and can be used
- [ ] A setting that opens a dialog (an API key): the dialog is as before, and after it you are on the same setting
- [ ] The mouse: point at a setting and it is lit, click changes it, the wheel goes through the page

## New look: Search and Discover (Dec 23)

- [ ] (must) Search: type two or three letters on the keyboard; the results come in under the line, Enter goes to them, and OK opens the title's page
- [ ] (must) Search with the pad or the remote: the letters under the line work, Down goes to the results, and Back goes up a step at a time and then leaves
- [ ] (must) Discover, Make your own: Left and Right choose a word, Up and Down change it, and the results change with it
- [ ] Type a search on the phone, and say one: both are in the line, and the results are there
- [ ] Down in the results goes on to Films and to Series, and the numbers are right
- [ ] Open a result and press Back: you are on the same result
- [ ] An empty line shows what you searched before; OK searches it again, and hold OK takes it away
- [ ] Discover, Films and Series: one row at a time, as on Home, with rows that suit you
- [ ] Make your own: change films to series, and pick a service and a year; what is found fits the sentence
- [ ] Go far to the right in what is found: more titles come in, with no stop

## New look: The player (Dec 23)

- [ ] (must) Play something: OK pauses and shows the title very large, OK plays again, and Back from the picture leaves the player
- [ ] (must) Down, then OK on Subtitles: pick another one, and it changes; Left and Right go on to Audio, Speed, Picture, Episodes, Sources and More
- [ ] (must) Left and Right seek at once, also when you hold the key, and Back goes to where you started
- [ ] (must) The same with the pad: A pauses, and picks in the lists
- [ ] Up shows the cast with their faces, and the film goes on when you press Back
- [ ] Skip intro: OK skips it; Back sends the words away and you stay in the film
- [ ] At the end of an episode the next one cuts in at the right; OK plays it, Back leaves the credits on, and the next one starts at the end
- [ ] Episodes: pick another episode, and it plays; the old list does not come back by itself
- [ ] Sources: pick another source, and it goes on from the same place
- [ ] Subtitles, Timing: the subtitle stays in sight while you move it; Look: Left and Right change the size and the colour
- [ ] Live TV: Up opens the channels on the one you watch, and OK changes channel
- [ ] More, Watch together and What is playing: the panel opens, the arrows work in it, and Back closes it
- [ ] A YouTube video: Comments and the related videos still open
- [ ] The mouse: moving it shows the controls, the words and the line can be clicked, and the wheel changes the volume

## New look: Details and Sources (Dec 23)

- [x] The screen as a whole, tried on the TV (2026-12-23)
- [ ] (must) Open a series, then Episodes: it opens on the episode to go on with, and OK plays it (or shows Sources)
- [ ] (must) In Sources, the list has quality, size, sound and language in columns, and OK plays the one you are on
- [ ] (must) Close the player: you are back on the same episode, and the arrows work at once
- [ ] An episode you have not started shows the series' picture, not its own still
- [ ] Hold OK on an episode, then Sources: the list opens even when Nuvio picks sources by itself
- [ ] Hold OK on an episode, then Watched up to here: the ones above go dim
- [ ] Cast: the faces are not cut badly, and OK on one shows their other titles
- [ ] Sources: Right goes to 4K, then 1080p; sources that are not ready are dim and last
- [ ] A film: Details opens on Cast, and Back goes to the film's own page

## New look: YouTube (Dec 23)

- [x] The screen as a whole, tried on the TV (2026-12-23)
- [ ] (must) YouTube opens on one line of words over a picture; New shows your own subscriptions, three wide, and OK plays one
- [ ] (must) Close the player: you are back on the same video, and the arrows work at once
- [ ] Hold OK on a video: Save for later, Add to the queue and Like each do what they say
- [ ] Scroll far down New or For you: more videos keep coming
- [ ] Channels: open one, Up and Down change between Videos, Live and Playlists
- [ ] Find: type a few letters; the search key also comes here. Your channels are listed first, then YouTube's answers
- [ ] Open Later or a playlist and let a video end: the next one plays

## Beat Grid: the drum network (Dec 22)

- [ ] (must) On the Stage's Visual view, with a song whose beat you know, the snare row lights on the snare (mostly 2 and 4) and not on the voice
- [ ] The kick row follows the kick drum, not the bass guitar; try a hip-hop song and a rock song
- [ ] Beat lights still flash on the kick

## New look: first fixes from the TV (Dec 22)

- [ ] (must) In Live TV, over a bright picture with faces (Midsomer Murders was the bad one), every channel, programme and time can be read from the sofa
- [ ] In What to watch, the line that begins with Deal again is on black under the pictures and no pink slash crosses it
- [ ] In What to watch, a picture does not have the film's own title painted in it under Nuvio's title (some titles have no other picture)
- [ ] On the Stage, Visual has thin lettering like the rest of the look, square corners and bright pink

## New look: Music (Dec 22)

- [ ] (must) Music opens on the line of words; open an album from the Albums wall, and its cover flies to full height; OK on a song plays it, and Back returns to the same cover
- [ ] (must) On the Stage, a song with timed words shows the sung line very large, lighting up word by word in time, and nothing else moves as it goes
- [ ] On the Stage, Up and Down go through Words, Cover, Record and Visual (and Video after Watch the video), Left and Right change the song, and hold OK opens the menu
- [ ] Type the start of an artist's name on a keyboard, or pick letters in Find with the remote, and OK on a result opens or plays it

## New look: What to watch (Dec 22)

- [ ] (must) What to watch opens on three pictures cut by pink slashes; Left and Right open each one up smoothly, OK plays it, and holding OK opens its page with a working Trailer
- [ ] (must) Down, then each way in turn (Three Questions, Knockout, The Map, Ends By, Channel Flick, Coin Toss, The Pile) opens, works with the arrows, and Back returns to the three
- [ ] In Ends By, Left and Right move bedtime and the line at the foot follows; in Channel Flick the trailer plays beside the words

## New look: Live TV (Dec 22)

- [ ] (must) Live TV opens on the channels; a film or a series on a channel shows its own fan-art, and news, sport and the rest show the channel's logo
- [ ] (must) Left goes to Groups and Right to the Guide; in the Guide, Right goes later, Down keeps the time, and OK on what is on now watches it
- [ ] Holding Down through All channels stays smooth, with the right picture when you stop; typing a number goes to that channel

## Settings and Search bugs (Dec 17 evening)

- [ ] (must) Settings menu: move with the keys while the mouse rests on another row: only one row is highlighted, and the big title always names it
- [ ] Settings menu: the groups fill four even columns, with no empty corner at the bottom right
- [ ] (must) Search "room for romeo": while it searches it says Searching; then only matching titles show (no Live TV, Random Play or For You tabs)

## Still downloading clips (Dec 17)

- [ ] (must) Play a source that is not cached yet (it plays a short "Torrent is being downloaded to debrid..." clip): with failover on, Nuvio moves to the next source by itself; with it off, the clip pauses and a card asks Other sources / Play it anyway
- [ ] Other sources on that card opens the source list; Play it anyway plays the clip
- [ ] A normal film or episode, and a trailer, never show the card

## Live TV: your provider's movies and TV shows (Dec 12)

Your Xtream playlist added; Settings > Live TV > Movies and TV shows on (it is by default).

- [ ] (must) Live TV > Movies opens your provider's films with posters; picking one opens its page and Play starts it
- [ ] (must) Live TV > TV shows: a series lists its seasons and episodes, and an episode plays
- [ ] Home has IPTV Movies and IPTV TV Shows rows, newest first (move them in the Home catalog order if wanted)
- [ ] Search finds a film that only your provider has
- [ ] A half-watched IPTV film shows in Continue Watching and carries on from the same place

## Tonight on Brain: picks over the phone remote (Dec 14)

A paired phone that can tap a pick (the card in Spyder's Brain).

- [ ] (must) Tap a pick on the phone and the TV starts it, both for a film and a series, also while something else is playing

## Phone remote

- [x] Pairing with the code; D-pad, OK, Back, play/pause and typing into search drive the TV (2026-11-08)
- [x] Now playing on the phone (cover, seek bar), with lock-screen and notification controls (2026-11-08)
- [x] Send to Nuvio: a YouTube or YouTube Music link from the phone's share menu plays on the TV (2026-11-08)
- [x] Movies & TV tab: library posters show; tapping one opens its details on the TV (2026-11-08)
- [x] Watch tab sometimes lists the Torbox cloud files as "Your library" (no section chips, about 250 titles), and tapping one fails on the TV; other times the real library (My Shows, My Movies..., about 760) (2026-11-09) - fixed (2026-11-09)
  - [x] Re-check after the fix: the Watch tab always ends up with the real library and its section chips (it keeps asking for up to half a minute after Nuvio starts, and again when the tab is reopened); Torbox files are no longer in it (2026-11-09)
- [x] Music tab: albums and artists show; Play / Shuffle / Add to queue and an artist's Shuffle all / Radio play on the TV (2026-11-08)
- Remote tab bottom row of five keys: dropped, the glass redesign replaced that layout (2026-11-08)
- [x] The big key is the only play/pause: it shows Pause while playing and Play while paused, and matches the TV (2026-11-08)
- [x] Long titles and artists show in full on the film card and the music screen (they scroll slowly) (2026-11-08)
- [x] The seek bar is thin with a round marker; tapping or dragging it seeks the TV once, on release (2026-11-08)
- [x] Glass redesign: the app wears the TV's theme (change it in Nuvio's Settings and the phone follows within a second), and opens in that colour next time (2026-11-08)
- [x] Remote while browsing: touchpad, swipe moves one tile per short swipe and keeps going on a long one, tap is OK; Back, Home, Search (opens the TV's search and the phone keyboard), More (2026-11-08)
- [x] Moving around Nuvio's Settings from the phone, fixed (2026-11-09); was broken (2026-11-08): neither the touchpad nor the D-pad moves there, and a controller does not either, so Settings ignores the arrow and OK presses the pad layer sends
  - [ ] **BROKEN** Re-check after the first fix (2026-11-08): still broken
  - [ ] **BROKEN** Re-check after the second fix (2026-11-09): nothing highlighted and Down seemed to do nothing, with all three inputs. Focus was moving (OK after two Downs opened Screensaver); Settings simply draws no focus ring
  - [ ] **BROKEN** Re-check after the third fix (2026-11-09): no ring
  - [x] Re-check after the fourth fix: a ring in the theme's focus colour sits on the open category when Settings opens, and moves with the phone's touchpad and D-pad, a controller's D-pad and the keyboard's arrows over categories, rows, switches and buttons; OK opens or toggles what has the ring; the ring hides when the mouse moves (2026-11-09)
- [x] Touchpad / D-pad switch (the tag in the panel's corner, or More) is remembered after closing the app (2026-11-08)
- [x] Remote during a film: Now playing card, Subtitles and Audio tiles show the current track and tap to the next, back 10s / play-pause / ahead 10s, Back / Sources / More (2026-11-08)
- [x] Remote during music: cover, title, artist, seek, previous / play-pause / next; the Touchpad tag switches to the pad and back (2026-11-08)
- [x] More sheet: Mute, Vol −, Vol +, Type, D-pad/Touchpad, Other PC (2026-11-08)
- [x] Watch and Music tabs in the glass style: header label, glass search, pill chips, section labels with counts, glass album sheet (2026-11-08)

### Phone remote: Dark mode and the demo TV (phase 2)

- [x] Dark mode: the Dark key (film or music screen, or More) turns the phone black and dims it (Medium, 15%, to start), hides the status and navigation bars, and the screen stays on (2026-11-09)
- [x] Dark mode hints (tap, swipe, hold) show for a few seconds and fade; Back brings them back instead of leaving (2026-11-09)
- [x] Dark mode brightness: Low / Medium / High under the hints (Back shows them again) changes the phone's brightness at once, is kept for next time, and tapping one does not also pause the film (2026-11-09)
- [x] Dark mode, a film: tap is play/pause, swipe left/right is 10 s back/ahead per step with a tick each, swipe up/down is volume; each shows faintly in the middle (2026-11-09): tap works, but no swipe does anything, in any direction - fixed (2026-11-09)
  - [x] Re-check after the fix: swipes left/right (10 s, or songs for music) and up/down (volume) work, each with a tick; hold for a second leaves (2026-11-09)
- [x] Dark mode, music: swipe left/right is the previous/next song (one per swipe) (2026-11-09)
- [x] Dark mode: holding a finger anywhere for a second draws a faint ring and leaves; brightness and the bars come back (2026-11-09)
- [x] Demo TV: Try the demo TV (on the PC list) asks for the code 123456, then connects as "Demo TV" and stays in the paired list (2026-11-09)
- [x] Demo TV: the "Demo TV received" strip shows each key, swipe and typed text (2026-11-09, from Nick's screenshots)
- [x] Demo TV: More > Demo TV plays a film or an album, stops it, and changes the theme (the app follows) (2026-11-09)
- [x] Film screen with the demo strip (2026-11-09, from Nick's screenshots): the D-pad / touchpad panel is squeezed down to its title bar, with no pad left to use - fixed (2026-11-09)
  - [~] Re-check after the fix (2026-11-09, from Nick's screenshots): the keys stay whole at the bottom, but the pad was still pushed off the screen
  - [x] Re-check after the second fix: the film screen has no pad on it any more; the Touchpad tag in its header (as on the music screen) swaps to the full-size pad and Now playing swaps back; Sources brings the pad up by itself (2026-11-09)
- [x] Music screen (2026-11-09, from Nick's screenshot): the Back / Search / Dark / More keys are cut in half by the tab bar - fixed (2026-11-09)
  - [x] Re-check after the fix: the cover shrinks to fit, and the keys show whole above the tab bar (2026-11-09, from Nick's screenshot)
- [x] Demo TV: Watch and Music tabs show the pretend library (with photos when online); opening a title plays it after 2 s; an album plays, shuffles, next and previous work (2026-11-09, from Nick's screenshots)
- [x] Demo TV: the lock-screen controls show the pretend film or song and work (2026-11-09)

### Phone remote: Continue watching (phase 3)

- [x] The Watch tab opens with a Continue watching row (landscape pictures, a progress line, the episode and time left), the same titles as Nuvio's Continue Watching (2026-11-09)
- [x] The "Opening … on the TV" note shows at the top of the remote, clear of the keys (it covered them at the bottom) (2026-11-09)
- [x] Tapping one opens a sheet: poster, title, episode, how far in, and the source it last played from (2026-11-09)
- [x] Resume on the TV plays it straight away from the same source, from where it stopped (with a film already playing, that one closes first) (2026-11-09)
- [x] Resume on a title whose last link no longer plays opens its source list on the TV instead (2026-11-09)
- [x] Details on the TV opens the title's page on the TV (2026-11-09)
- [x] Demo TV: Resume plays a pretend title from its saved place (2026-11-09, from Nick's screenshots)

### Phone remote: QR pairing (phase 4)

- [x] Nuvio's Settings › Keyboard shortcuts › Phone remote shows a QR code ("Or scan to pair") under the pairing code, while Phone remote is on (2026-11-09)
- [x] In the app, "Scan the TV's code" on the PC list opens Google's scanner (no camera permission asked); scanning the TV's code pairs and connects with no typing (2026-11-09)
- [x] The phone's own camera app, pointed at the code, offers to open Nuvio Remote, which then pairs (2026-11-09)
- [x] "Scan the TV's code instead" on the code screen works the same (2026-11-09)
- [x] New code on the PC changes the QR code too; an old QR then says the code isn't right (2026-11-09)
- [x] Demo TV: scanning the demo QR picture (sent in the chat) pairs with Demo TV (2026-11-09)

### Phone remote: pick the source on the phone (phase 5)

- [x] When a film or episode's source list opens on the TV, the remote shows the same list in the same order: name, addon, size, an Instant tag for cached ones, and the file details (2026-11-09)
- [x] It fills in as the TV finds sources ("Finding sources… N so far" with a thin bar), then shows the total (2026-11-09)
- [x] Tapping a source plays that one on the TV; greyed-out rows (the ones the TV greys) do nothing (2026-11-09)
- [x] The Instant tag at the top shows only the cached sources (2026-11-09)
- [x] The header tag (or the Pad key) swaps to the touchpad and back, for anything else on the TV's list (2026-11-09)
- [x] Sources during a film (the player's sources panel) shows its list on the phone too (2026-11-09)
- [x] Back closes the list on the TV and the phone goes back to the remote (2026-11-09)
- [x] Demo TV: opening a title shows four pretend sources (the last greyed); picking one plays it (2026-11-09)

### Phone remote: search everything and voice search (phase 6)

- [x] Watch tab: typing a search (and pausing) adds "From your addons" under your library's matches: what Nuvio's Search tab finds, with posters, filling in while it searches (2026-11-09)
- [x] Tapping a result opens its page on the TV, and the phone says its name (2026-11-09)
- [x] The mic in the Watch and Music search boxes (while empty) opens the phone's voice typing; what you say becomes the search (2026-11-09)
- [x] Remote tab: Search, then the mic beside the text box, types what you say into the TV's search box (2026-11-09)
- [x] A search on the phone while the TV is on its own Search tab does not upset it (2026-11-09)
- [x] Demo TV: searching "signal" shows The Long Signal and two pretend catalog results (2026-11-09)

### Phone remote: wake the PC (phase 7)

- [x] Once connected with this Nuvio, the remote remembers the PC's network card (no setting needed on the phone) (2026-11-28)

### Phone remote: music queue and lyrics (phase 8)

- [x] Music screen keys are Back, Queue, Lyrics, Dark, More (Search is on the pad view now) (2026-11-09)
- [x] Queue opens a sheet of the TV's queue (cover, title, artist, length), the playing song highlighted and scrolled to (2026-11-09)
- [x] Music tab (2026-11-09): tapping an album only plays the whole album; there is no way to play one of its songs - fixed (2026-11-09)
  - [x] Re-check after the fix: the album sheet lists the album's songs under Play / Shuffle / Add to queue; tapping one plays the album from that song on the TV (2026-11-09)
- [x] Tapping a song in the queue plays it on the TV; Play next and Remove (on songs still to come) change the queue, and the sheet shows the change (2026-11-09)
- [x] Lyrics (or a tap on the cover) shows the song's lyrics in the cover's place; timed ones follow the song with the sung line bright and kept in view (2026-11-09)
- [x] Lyrics follow to the next song by themselves; a song with none says so (2026-11-09)
- [x] Lyrics on the phone look like the stage's Loud style: each line big in its own face and colour, words outlined and landing as sung (on the beat for word-timed songs); the next line small underneath (2026-11-09): works, but the words were too big: the next line went off the box and the words ran under the List tag - fits and shows whole lines after the third fix (2026-11-09)
  - [~] Re-check after the fix (2026-11-09): fits now, but long lines were cut short with … instead of shown whole
  - [~] Re-check after the second fix (2026-11-09): whole lines now, but the last row of a two- or three-row line was cut off at the bottom ("ALL FOR NOTHING", "DID YOU REALLY WANT ?")
  - [x] Re-check after the third fix: every row of a long line is fully visible, none cut at the bottom, and the next line still shows under it (2026-11-09)
- [x] The List / Loud tag in the lyrics' corner switches to the scrolling list and back (2026-11-09)
- [x] Demo TV: an album's queue and pretend timed lyrics (2026-11-09)

### Phone remote: a show's episodes on the phone

- [x] Watch tab: tapping a show (not a film) opens its sheet on the phone with season tags and the episodes (picture, number, title, how far watched), instead of only opening it on the TV (2026-11-09)
- [x] It opens on the first season with an episode not yet watched through (2026-11-09)
- [x] Tapping an episode plays it on the TV as its details page would: its source list comes up on the remote to pick from (2026-11-09)
- [x] Details on the TV in the sheet still opens the show's page on the TV; a film still opens straight on the TV (2026-11-09)
- [x] Demo TV: Harbour Lights shows two seasons of six episodes, the first three watched (2026-11-09)

### Phone remote: add-on subtitles

- [x] The Subtitles tile shows the add-on subtitle's name (English (SubSens…) once one is on (2026-11-09)
- [x] Hold the Subtitles tile: a sheet lists Off, the file's own subtitles, then each add-on's (under its name), the one in use marked "On"; with none yet it says it is asking and fills in as the add-ons answer (2026-11-10)
- [x] Tapping a row in that sheet switches the TV's subtitles to it (an add-on one loads and shows), the tile follows, and Off turns them off; a quick tap on the tile still cycles to the next (2026-11-10)
- [x] Scrolling the sheet's list does not pick a row by accident (2026-11-10)
- [x] Demo TV: hold Subtitles shows a list of six; picking one changes the tile (2026-11-16)
- [x] Hold the Audio tile: a sheet lists the film's audio tracks (the one playing marked "On"); tapping one switches the TV's audio and the tile follows; a quick tap still cycles to the next (2026-11-10)
- [x] The audio list leaves out commentary and audio-description tracks, as the TV's own audio panel does (2026-11-10)

- [x] A film with no built-in subtitles (the screenshot case): once the add-on subtitles are found, the Subtitles tile reads "Off" instead of "Tap for the next"; tapping it picks the first add-on subtitle and the tile shows its name; further taps go through the rest (2026-11-16)

### Phone remote: Sources cards

- [x] Open a film's or episode's source list on the phone: each source is a card with the add-on's name on top, then badges for resolution (4K, 1080p), HDR or Dolby Vision, codec (HEVC, H.264) and size (2026-11-10)
- [x] The raw release name sits on one muted line under the badges; holding the card shows all of it, holding again hides it (2026-11-10)
- [x] A quick tap on a card still plays that source on the TV (and holding does not play it); greyed cards still do nothing (2026-11-10)
- [x] The filter row under the title (All, Instant, 4K, HDR, Dolby Vision) only offers filters that match something; tapping one narrows the list, tapping it again (or All) shows everything (2026-11-10)
- [x] A source whose name says nothing readable shows its name as before, not an empty card (2026-11-16)
- [x] Demo TV: the first source shows 4K, Dolby Vision and HEVC; the second shows 1080p, HDR10 and H.264 (2026-11-16)

### Phone remote: film extras, music extras and the More sheet

- [x] Film screen: top panel, Subtitles and Audio tiles, play buttons, volume slider and Skip / Next episode (when shown) fit without scrolling on your phone; a smaller phone may scroll a little (2026-11-10)
- [x] Under the play button a slim volume slider changes the TV's volume, and the number follows (2026-11-10)
- [x] More > Playback has Speed chips on a film (0.75x to 2x); tapping one changes the film's speed on the TV and the chip lights; the TV's own speed panel agrees; Speed is not shown for music (2026-11-10)
- [x] During a show's intro (or recap, credits) a "Skip intro" (or "Skip credits", "Skip recap") button shows above the card; tapping it jumps the TV past it; it disappears once the part is over (2026-11-16)
- [x] On a show with a next episode, "Next episode" shows and tapping it starts that episode on the TV; on a film it is not there (2026-11-16)
- [x] More > Playback > Sleep: 15 / 30 / 60 min starts a timer and the row says "N min left"; when it ends the TV (or music) pauses; Off cancels it (2026-11-10)
- [x] Music screen: a row of Shuffle, Repeat, Like and Radio under the play button. Shuffle and Repeat (off, all, one) change the TV's queue and light up; Radio starts a radio from the playing song (2026-11-10)
- [x] Like shows only when signed in to YouTube Music on the TV; tapping it fills or empties the heart and the TV's heart agrees (2026-11-10)
- [x] More sheet is in three groups (Playback with volume and sleep, Display with pad and dark mode, Device with Type and Other PC) and scrolls on a small phone (2026-11-10)
- [x] Demo TV: the film shows "Skip intro" for its first minute; speed, sleep, shuffle, repeat and like all answer (2026-11-16)

### Phone remote: Tonight on the phone (Nov 10)

Needs this Nuvio and the new NuvioRemote app together.

- [x] With the Tonight picker on the TV, the phone's Remote tab says "Choosing tonight" and shows Three Questions and Three Cards as two big buttons (the one used last marked LAST TIME) (2026-11-28)
- [x] Tapping Three Questions starts it on the TV; the phone shows the same question, "Question 2 of 3", "214 → 41 left" and two big answers (2026-11-28)
- [x] Tapping an answer answers it on the TV; "Either is fine" and "Back a question" do what Down and Back do on the TV; the buttons never move between questions (2026-11-28)
- [x] After the questions, the three cards show on the phone with their posters, SAFE / NEW TO YOU / WILDCARD, the reason and "ends 23:06"; tapping a card plays it on the TV, Details opens its page (2026-11-28)
- [x] Reshuffle on the phone deals three new cards once, then says "No reshuffles left" (2026-11-28)
- [x] The header tag swaps the Tonight mirror for the pad and back (Nov 11: the modes are mirrored too, see below) (2026-11-28)
- [x] Choosing something with the TV remote while the phone is open keeps the phone in step (2026-11-28)
- [x] Once a title starts playing, the phone switches to the film screen as usual (2026-11-28)

### Phone remote: every Tonight mode on the phone (Nov 11)

Needs this Nuvio and the new NuvioRemote app together.

- [x] The phone's Tonight launcher lists all eight ways to choose in the TV's order (the one used last marked LAST TIME); tapping any of them opens it on the TV and on the phone (2026-11-28)
- [x] Coin Toss: the phone shows the picked title and "Plays by itself in 7 s" counting down; Not this tosses again on the TV, Play now plays, Hold stops the clock (and Start the clock restarts it), Its page opens the page; the last three noes and the lean show under the buttons (2026-11-28)
- [x] Knockout: the phone shows "Round 1 of 3" and the two titles; tapping one keeps it on the TV; Undo undoes the last pick (and on the first match goes back to the launcher); "A 20 second taste of each" plays the tastes on the TV and the phone says which; the winner shows with its countdown and Play now (2026-11-28)
  - [ ] **BROKEN** (2026-11-11): after a pick the names changed but the posters stayed the old ones
  - [x] (must) Re-check: after each pick both posters on the phone change with the names (and the same for Three Cards' reshuffle and Coin Toss' next title) (2026-11-28)
- [x] Channel Flick: the phone shows the channel playing, "CH 3 of 40", and the next three; Never show me this, Play it, Save for later and Next channel do what Left, OK, Up and Right do on the TV; the note ("… saved for later") shows on the phone too (2026-11-28)
- [x] Ends By: the phone shows "Bed at 23:30" with −15 and +15 (they move bedtime on the TV too) and the list, the ones past bed faded; tapping a title plays it (2026-11-28)
- [x] The Pile: tapping a title plays it; Let go asks "Let go for good?" and a second tap takes it off the pile on the TV (2026-11-28)
- [x] The Map: dragging on the phone's touchpad moves the lens on the TV; the title under the lens (and what is nearby) shows above the pad, a small square shows where the lens is, a tap plays the title under the lens (2026-11-28)
- [x] Back on the phone does what Back does on the TV in every mode, and the buttons never move as titles change (2026-11-28)
- [x] With an older phone app, the modes still show "… is on the TV" and the two-button launcher still works (2026-11-28)

### Phone remote: long-press menus on the Watch tab (Nov 11)

Needs this Nuvio and the new NuvioRemote app together. Hold anything for about half a second.

- [x] (must) Mark as watched on a poster: the phone says so, the green tick appears on the poster, and the TV's Library shows it watched (and Trakt/Simkl get it as they do from the TV) (2026-11-29)

### Phone remote: the "Ends at" clock on the film screen (Nov 11)

Needs the new NuvioRemote app (no change on the PC).

- [x] Playing a film: the gap between the volume slider and Back / Sources / Dark / More is now a glass card with "ENDS AT" and the finishing time in big type (in your phone's 12 or 24 hour format), and the film's length ("Runs 1h 50m") under it (2026-11-16)
- [x] The time is right: it matches the clock plus the time left on the seek bar, and jumps at once when you seek or skip 10 s (2026-11-16)
- [x] Pause: the label reads "Ends at · paused" and the time creeps forward with the clock (it is when it would end if you played now) (2026-11-16)
- [x] Speed 1.5x (More sheet): the finishing time comes forward and "1.5x" shows on the line under it; the sleep timer shows "Sleep in N min" there too (2026-11-16)
- [x] On a show, Next episode sits in the card's bottom row; during an intro, recap or credits Skip appears beside it. The big time does not move when they come and go (2026-11-16)
- [x] Nothing on the film screen scrolls on your phone; the card fills the gap with no blank space under it (2026-11-16)
- [ ] **BROKEN** (2026-11-11): on a show the screen scrolled and the card was cut off under the keys
  - [ ] **BROKEN** Re-check (2026-11-11): no scroll, but the time was tiny and Next episode filled the card: on a show (taller top panel) nothing scrolls; the card shrinks to fit and its big time gets smaller, with Next episode fully visible inside it
  - [~] Re-check: on a show the card lays out sideways: "ENDS AT" and a big time on the left, Next episode on the right (Skip stacked above it during an intro or credits); nothing scrolls, and the time keeps its size when Skip comes and goes (2026-11-11): works, but the time was cut off ("00:1" for 00:16)
    - [x] Re-check: the whole time shows on a show (try a late one like 00:16 and a wide one like 23:58); it shrinks a little if it has to, never cut off (2026-11-16)

### Phone remote: music search with YouTube Music (Nov 15)

Needs the new Nuvio on the PC (build.cmd) and the new NuvioRemote app.

### Phone remote: updates itself (Nov 15)

Install this build once by hand from the NuvioRemote release; from then on the app updates itself. No change on the PC.

### Phone remote: Checks, TESTING.md on the phone (Nov 16)

Needs the new Nuvio Remote build (it updates itself); nothing changes on the PC. A fourth tab, **Checks**, beside Music.

- [x] (must) Must test (Nov 22): the Checks tab lists "Must test" first, with the (must) checks from every area; each card names its area above the check, and "(must)" is not shown in the text (2026-11-28)

### Phone remote: the Forge tab (Nov 28)

Needs the new Nuvio Remote build (it updates itself); nothing changes on the PC. The Checks tab is now **Forge** (a spanner icon), with the checks under the Forge's part.

- [x] (must) The Forge tab opens on a "Last run · today HH:MM" card with the Forge's headline (red with "N need you" when something does), then one card per mission of that run, "Needs you" and "Reverted" first, each with its project, commit, title and why (2026-11-28)

### Phone remote: quick settings (Nov 29)

Needs the new Nuvio on the PC (build.cmd) and the new Nuvio Remote build (it updates itself). The gear is in the Remote tab's header while connected.

- [x] (must) With the gear sheet open, switching Binge Mode, Skip Intro, Trailers and The Auditorium on the phone flips the same switches on the TV's Settings pages at once, and flipping one on the TV moves the phone's switch (2026-12-06)
- [x] Picking a subtitle language in the gear sheet changes Settings › Playback › Preferred Language on the TV, and the next film picks subtitles in that language (2026-12-06)
- [x] (must) With Lights out on and Films, TV and music each get their own room off, setting When playback starts to Dim and Dim to 40% on the phone dims the room to about 40% when a film starts; Turn off from the phone turns them off on the next film (2026-12-06)

## Music playback

- [x] Gapless: songs in an album run straight into each other (2026-11-08)
- [x] Volume is right from the first second, no jump a few seconds in (2026-11-08)
- [x] Constant volume for music: no gain riding during a song (2026-11-08)
- [x] Lossless: an album playing from YouTube Music switches to the addon's lossless copy; tiles show the Lossless badge (2026-11-08)
- [x] Calm lyrics stay in order without jumbling (2026-11-08)
- [x] After the upstream merge (mpv 0.42, FFmpeg 9.0.2): gapless, steady volume and the Beat Grid all still work (2026-11-09)

## Mini player

- [x] Open dock: cover-tinted seek bar, beat dot, Radio tag, "Keep going?" inside the card (2026-11-08)
- [x] Heart likes the song on YouTube Music, and un-likes on a second click (2026-11-08)
- [x] Quality pill, Previous, times at both ends of the bar, Up next with Play next / Remove, Shuffle, Repeat, Clear (2026-11-08)

## Radio

- [x] "Keep going?" near a radio's end, and Keep going adds more songs (2026-11-08)
- [~] Stations and mixes play from search; Start radio on songs and artists (2026-11-08): works, but genre keyword
  detection needs to be better. Plan: remove the Ladder and move genre into search. Built (2026-11-09), see Music home
  and search below.

## Shelf

- [x] Three-panel browser fits one screen; Artists A to Z and All albums work with the remote and the mouse (2026-11-08)
- [x] Smart shelves (New from your artists, Recently played, Most played, Gathering dust) fill from the play log (2026-11-08)
- [x] Liked Music, Unplayed and Listen again shelves fill and play (2026-11-08)
- [x] Liked Music shows your liked songs as their own rows after the card (2026-11-08)
- [x] Play history: Import from YouTube Music and Clear (2026-11-08)
- [x] YouTube Music as you: your own mixes, playlists and Liked Music (2026-11-08)

## Music home and search

- [x] Sentence chips, the narrow row, Remix / Live panels (2026-11-08)
- [x] Top-match morph, the action row and More menus (2026-11-08)
- [x] More menu on songs and releases (right-click, Menu key, hold OK), with Play next (2026-11-08)
- [x] The Ladder is gone from the Music tab: no Ladder pills beside the search kinds, no "Ladder starters" or "Continue your ladder" on the old search's start screen, no "Ladder from here" or "Climb into" buttons in the preview pane (2026-11-10)
- [x] Stage: tapping a genre chip closes the stage, opens the Music tab and searches that genre (the genre card shows) (2026-11-10)
- [x] Type a genre (shoegaze, post punk, trip hop): a genre card leads Top Match, with "IN YOUR LIBRARY" artists and "TOP ARTISTS" under it; OK on the card plays a radio or playlist for it (2026-11-10)
- [x] Spelling and word order are forgiven: "postpunk", "hip hop music", "rock indie", "punks" all show the card (2026-11-10)
- [x] Moods, activities and decades: "chill", "workout music", "90s", "90s rock" show a card (and "90s rock" plays something sensible) (2026-11-10)
- [x] An artist wins a clash: with an artist as the top match (try "Soul" or "Dance" if you own one), the artist stays Top Match and the genre card sits second (2026-11-10)
- [x] Tapping a TOP ARTISTS row searches that artist (2026-11-10)

## Artist page

- [x] Photo hero, three panels, Essentials and Discography, six buttons on one row (2026-11-08)

## Album page

- [x] Lineage fills from open data (Wikidata, YouTube Music) instead of waiting on the AI (2026-11-08)
- [~] The Story shows text even when the AI key is out for the day (2026-11-08): works, but it only says "From
  Wikipedia", so it is not clear whether the Gemini / Google Search backup ever answered. Needs a way to tell which
  source wrote the story.
- [x] Album intro uses YouTube Music's own Wikipedia blurb (2026-11-08)
- [x] Who made it: credits for most albums, without waiting on the AI (2026-11-08)
- [x] Sonic Map and Your History tabs (2026-11-08)
- [x] Cut to fit (2026-11-08)
- [x] Albums with two editions (Ren, Vincent's Tale) stay on one (2026-11-08)
- [ ] **BROKEN** Song by song > Other versions finds the clean or explicit edition (2026-11-08): not all of the time,
  needs work
  - [x] (must) Re-check after the fix (Nov 20): on an explicit album with a clean edition (2001, or one whose clean titles are starred out like "F**k"), Song by song > Other versions lists "Clean edition" for every song, the starred ones included, and playing it plays the clean copy (2026-11-28)
- [x] Edit pills: small card, intro, trivia and the song story edit on the album page and the Stage, and stick (2026-11-08)

## Music facts

- [ ] **BROKEN** The facts filler fills in the background within the AI key's limits (2026-11-08): on Groq's free tier
  it hits the limits within seconds
  - [x] (must) Re-check after the fix (rolling-minute limit, 1773853, Nov 8): with a free Groq key and the filler on for half an hour, Settings > Music shows it filling and now and then "Keeping under the AI key's minute limit; next lookup in N s", never "Several lookups failed in a row", and a song story you open yourself meanwhile still loads (2026-11-28)
- [x] Share music facts as JSON; Fill album facts in the background (Settings > Music) (2026-11-08)

## Now Playing stage

- [x] Beat Grid drum rows read on the beat; Song Map has the right tempo and bar lines and fills the width (2026-11-08)
- [~] Beat Grid: beat one in the right place, e.g. Billie Jean (2026-11-08): much better, still needs work
- [x] Visualiser in the Liner Notes box (2026-11-08)
- Bigger album case on wide windows: dropped, the new screen replaced it (2026-11-08)

## Beat lights (Nov 22)

Settings > Lights out > Beat lights (music). Needs the WiZ bulb's IP address (your router's device list shows it).

- [x] (must) **BROKEN** With the bulb's address in and Flash a light on the beat on, a four-to-the-floor track from the Music tab flashes the bulb on every kick drum, and not on the bass line or hi-hats (2026-11-22): the Beat Grid shows a kick on every beat (120 BPM), but the bulb pulses softly and misses runs of kicks for seconds at a time (2026-11-28)
  - [x] (must) **BROKEN** Re-check with Flash style Strobe (the new default): the bulb goes hard on and off on every kick of a four-to-the-floor track; if not, copy the nuvio.log lines starting "BeatLights" (one every 10 s) into a chat (2026-11-22): not a hard on/off. The log shows every flash sent and every command answered by the bulb, no playhead jumps: the WiZ firmware fades every change, so WiZ cannot strobe hard (2026-11-28)
  - [ ] **BROKEN** Flash style Swap: the light flips on or off on every kick, never skipping a run of kicks (2026-11-22): soft, as Strobe (the bulb's own fade)
  - [x] (must) Govee: Find Govee lights lists the Govee lights with LAN Control on (model and address) (2026-11-28)
  - [x] (must) Govee: a picked light strobes hard on and off on every beat of a four-to-the-floor track (Flash on Every beat, Flash style Strobe) (2026-11-28)
  - [x] (must) Govee floor lamp: between flashes it stays dark (Strobe), instead of going back to warm white (2026-11-22 video: hard white flash, then warm white) (2026-11-28)
  - [x] (must) Switchboard's Beat lights switch, with Movie DreamView running: within a few seconds the Govee lights strobe to Nuvio's music, without pressing All off first (2026-11-22: DreamView stayed in charge until All off) (2026-11-28)
- [x] (must) Flash early by: after setting it once by eye, the flashes land on the kick, not after it (note the value that works) (2026-11-28)

## Live TV

- [x] Stalker portals log in, load channels and play (2026-11-08)

## Live TV: Decide for me (Nov 13)

Settings > Live TV > Decide for me (needs On Now). Four sections appear under Films: Three things, I have 25 minutes, Earlier today, Following.

## Live TV: Starting soon (Nov 13)

Settings > Live TV > Starting soon (needs On Now). It needs a playlist with a programme guide.

## Live TV: Your 40 (Nov 13)

Settings > Live TV > Your 40 (off by default). Turn it on, open Live TV.

## Live TV: Triage (Nov 13)

The sliders button in the Live TV header, beside Refresh.

## Live TV: On Now (Nov 13)

Settings > Live TV > On Now (off by default). Best tried in the evening with a match you follow under Live scores.

## Saving settings (hardening, Nov 10)

- [x] (must) Change a setting (e.g. a Music setting), then close Nuvio with the X and reopen it: the change is still there (stores now force their data to disk before the swap) (2026-11-29)

## Artist page and Previously on (Nov 10)

- [~] Artist page, Story tab (third tab beside Essentials and Discography): a timeline of a few points (DEBUT, FIRST ALBUM, BEST KNOWN, COMEBACK, LATEST), each with the year, a line saying why, and the record from then; OK on a row opens that record; More menu works on a row (2026-11-10): works, but the years did not make sense (Jamiroquai: rows evenly spaced, "back after 7 years" from an album not on the line, 16 albums in the heading vs 17 on the right, a 2025 single with no cover as LATEST)

## Profiles and the phone app (Nov 10)

## Settings sidebar groups (Nov 24)

- [x] (must) Open Settings on the PC: the sidebar is split under Sources, Home and look, Playback, Home theatre, More to watch, Account and System, and every page is still there (2026-11-28)

## Settings search

## Byte in What to watch (Dec 25)

- [ ] (must) On first open, Byte shows Connect Byte off and sends nothing. Pair following Docs/Byte.md. Only the random target is announced until sharing is enabled.
- [ ] (must) Send a guide pack, select Sync now, then restart offline. Picks remain readable, credits stay hidden until OK and Back hides them.
- [ ] Changing profile hides the guide. The other profile cannot share or control playback.
- [ ] A skipped film from Byte stays out of Tonight on Brain. A favourite live programme tunes only while on air.
- [ ] Disconnect clears the local pages. A fresh connection has a different target.

## Tonight picker (phases 0 and 1, Nov 10)

Turn it on in Settings > Random Play > Tonight picker > "Open on Tonight".

- [ ] **BROKEN** Back from Three Cards (2026-11-10): Esc on the keyboard did nothing (the Android remote's Back works); fixed the same evening (Back now acts on the key coming up)
  - [x] (must) Re-check: the remote's Back (and a pad's B, the phone remote's Back, the mouse's back button) leaves every Tonight mode: cards and questions step back, the modes return to the launcher; on the launcher Back does what it did before (2026-11-28)

### Tonight picker: the What to watch button and a way out (Nov 10 evening)

  - Nov 12: the ✕ is gone (user: "Just browse everything" is the way out); nothing to check here now

### Tonight picker: the launcher redesign with backdrops (Nov 12)

### Tonight picker: the modes redesigned (Nov 12)

Every mode below has a "← Back" button in a strip under its content (hint line, separator, buttons), as the launcher does.

### Tonight picker: Coin Toss and Knockout (phase 2, Nov 10)

- [ ] **BROKEN** (2026-11-11): the winner (The White Lotus) opened "Failed to load: could not load details from any addon", though it opens fine from Home
  - [x] (must) Re-check: a trending winner (one not in your library) plays; the same for Three Cards, Coin Toss, Channel Flick, Ends By and The Map, and for Down = details (2026-11-28)

### Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10)

  - [ ] **BROKEN** (2026-11-12): every channel stuck on "Finding the trailer…"; YouTube answered every trailer lookup "Sign in to confirm you're not a bot"
  - [x] (must) Re-check after the fix (signed-in fallback, ed0e022): Channel Flick plays trailers again while YouTube is asking for a sign-in; `nuvio.log` shows `TrailerSignedIn … trailer opened signed in` for the ones it rescued (2026-11-28)
  - [x] (must) The same while YouTube is asking for a sign-in: a new Home hero trailer, a details page trailer and the pre-show trailers play (2026-11-29)

### Tonight picker: no repeats night after night (Dec 14)

- [ ] (must) Note the three cards from Three Cards (or Coin Toss's pick). Reopening it the same evening shows the same; the next evening it shows different titles, while The Pile still lists the old ones

### Tonight picker: taste from what you finish (Dec 14)

- [ ] (must) After finishing several films or episodes of one genre, Three Cards' SAFE and NEW TO YOU cards lean to that genre rather than to one you have only saved to the library

### Tonight picker: Ends By and The Pile (phase 4, Nov 10)

### Tonight picker: The Map and the AI (phase 5, Nov 10)

## Film player (from upstream, Nov 11)

## Live scores (Nov 11)

Settings > Live TV > Live scores (off by default). Best tried while Man Utd or a followed competition is playing.

## AIOStreams and AIOMetadata inside Nuvio (Nov 11)

- [x] Settings > Addons shows "AIOStreams and AIOMetadata on this PC" with the switch off; the Nightly includes the servers (the switch is not greyed out with "This build does not include the servers") (2026-11-11)
- [x] Turning the switch on: within about a minute AIOStreams, AIOMetadata and Cache (Redis) all say "Running at http://127.0.0.1:…" (2026-11-11)
- [x] Windows Firewall does not ask about node.exe or redis-server.exe (2026-11-11)
- [x] "Open configure page" on AIOStreams opens its configure page in the browser; add TorBox there, save, and copy the manifest address it gives (2026-11-11)
- [x] Paste that address into "Install an addon address" and press Install: it says "Installed …" and the addon is in the Addons list; a film's sources come from it (2026-11-11)
- [x] Enter a TMDB key (and TVDB if you have one) and press "Save and restart": both servers restart and come back Running (2026-11-11) (TMDB; the TVDB key was rejected as invalid, left for now)
  - [x] TMDB key: the AIOStreams configure page said "Failed to validate TMDB API Key/Access Token ... 401" on Create (2026-11-11). Nuvio now tells the 32-character API key from the long Read Access Token (starts eyJ) and passes each where it works; with the API key in Nuvio and nothing in the configure page's Metadata TMDB fields, Create succeeds (2026-11-11)
- [x] "Open configure page" on AIOMetadata opens its page; set up catalogues, save, install its address the same way; Home shows its catalogues and details pages fill (2026-11-11)
  - [ ] **BROKEN** (2026-11-11): on start the two local addons showed "Unavailable, Failed to connect to /127.0.0.1:4734x" until refreshed by hand, because Nuvio loads its addons before the servers answer. Re-check: start Nuvio and leave Settings > Addons alone; within about half a minute both show as loaded and Home has their rows (nuvio.log has "Server on port … is ready: loading its addon again")
    - [~] (2026-11-11): AIOStreams came back by itself; AIOMetadata's reload got "Request failed with HTTP 503" (it answered /health/live while still initialising) and needed a manual refresh. Re-check: after a start both load without touching them
      - [x] (must) Re-check after the /health/ready fix: start Nuvio and leave Settings > Addons alone; AIOStreams and AIOMetadata both load by themselves, with no manual refresh (2026-11-28)

## Top bar search predictions (from upstream, Nov 11)

## Music search rows, seek bar and strings (from upstream, Nov 12)

The "Music search" lines are upstream's search, which this fork shows only while Settings > Music > New music home is **off** (with it on, the music home searches as before). Upstream's album page, artist page and Stage changes of Nov 11-12 were not taken (see CHANGELOG, Upstream merge of Nov 13), so their checks are not listed here.

## Live TV: Brakes (Nov 13)

Settings > Live TV > Brakes (off by default).

## Live TV: Running order and Just ask (Nov 13)

Settings > Live TV > Running order and Just ask (needs On Now). Two sidebar items appear: Tonight's running order, Just ask.

## Live TV: Overnight weeding (Nov 13)

Settings > Live TV > Overnight weeding. It works only between 02:00 and 05:00 with the app running and nothing playing, so these need a night.

## Live TV: Stage (Nov 14)

Settings > Live TV > Stage. Live TV opens on Three things with a strip of stages under the heading.
- [ ] **BROKEN** Starting soon: the chips narrow the departures; the right panel follows the highlighted row; Tune in at switches to the channel at the start; Go to ... now plays it (2026-11-15): Tune in at did nothing while another channel was playing
  - [x] (must) Re-check after the fix (the channel is now changed inside the playing player): Tune in at on Starting soon, keep watching another channel, and at the start time it switches; the same while a film plays (the film closes and the channel opens) (2026-11-28)

## Live TV: Stage v2 (Nov 14)

Settings > Live TV > Stage. The first start after updating reads the guide again (it takes a little longer once).

## Live TV: stages on the phone remote (Nov 14)

Needs the new Nuvio Remote build (android-remote workflow) and Settings > Live TV > Stage on.

## Live TV: From the start, on demand (Nov 14)

Settings > Live TV > From the start, on demand (and Stage) on; add-ons with TorBox (or another source) set up.

## Live TV: Just ask finds more (Nov 14)

## Live TV: Reminder card (Nov 14)

Set a plain reminder (Remind me, not Tune in at) on something starting in a few minutes.

## Live TV: Just ask with your AI (Nov 14)

Needs an AI key under Settings > Discover. Settings > Live TV > Let the AI answer Just ask.

## Live TV: Brakes finished (Nov 14)

Settings > Live TV > Brakes and Stage on.

## Live TV: smarter picks (Nov 14)

Settings > Live TV > Stage. Watch a few programmes on Live TV first (each one at least 5 minutes; some to the end).

## Phone remote: poster wallpaper (Nov 14)

- [x] Remote › More shows a Lock screen row: Poster off/on, My picture, and a line saying what it does (2026-11-14)
- [x] With Poster on, start a film on the TV: within a few seconds the phone's lock screen shows its poster, whole and centred on a blurred copy (home screen unchanged) (2026-11-14)
- [x] The poster is sharp, not blurry, on the phone's screen (2026-11-14); layout and darkness kept as they are (the clock and media card sit over it)

## Live TV: triage languages and countries (Nov 15)

## Live TV: Tonight never runs dry (Nov 15)

## Live TV: learned teams (Nov 15)

## Live TV: sport badges and merged copies (Nov 15)

## Live TV: reminder banner (Nov 15)

## Live TV: more views (Nov 15)

## Live TV: subtitles for films on live channels (Nov 15)

- [ ] **BROKEN** With it on, tune to a film (Jaws on Sky Cinema): the player's subtitles list shows add-on subtitles (Subsense) within about half a minute (2026-11-15): 21 Jump Street and Mission: Impossible showed nothing
  - [x] (must) Re-check after the fix (films the guide does not mark as films are now recognised by their channel or category, so they are not looked up as the TV series of the same name): 21 Jump Street or Mission: Impossible on a Sky Cinema channel lists Subsense subtitles (2026-11-28)

### Matching live subtitles by their words (Nov 15)

## Live TV: the front door (Nov 15)

- [x] (must) With Stage on, Live TV opens on the front door ("Live TV", Home first on the strip): favourites on the left, one pick in the centre with Watch highlighted, scores and Next up on the right (2026-11-28)
- [x] (must) OK on Watch plays the pick; a pick that starts within 5 minutes puts its channel on at once ("Watch · starts 20:00") (2026-11-28)
- [x] (must) Back from the player lands on the front door, whichever stage you left from (2026-11-28)

## Live TV: polish after the first look (Nov 15)

## Phone remote: pointer (upstream merge, Nov 15)

Upstream's windows-tv-adaptive (94a5b339) merged into Spyder: the phone as a pointer came in; everything else stayed the fork's.

## Nuvio Lights (Nov 18)

- Nuvio Lights, the tray app: dropped, film-night lighting belongs to Switchboard on the phone (2026-11-21)

## Lights out: Govee Movie DreamView (Nov 18)

- Movie DreamView in Settings > Lights out: dropped, Switchboard on the phone starts and stops it (2026-11-21)
- [x] (must) With Lights out on, play and pause a film: the lights ticked under Lights to control still dim and come back (2026-12-06)

## Phone remote: picture shape (Nov 21)

- [x] (must) During a film, More › Playback shows a Shape row (Fit, Stretch, Zoom, Auto crop) with the TV's current one lit (2026-11-28)
- [x] (must) The shape picked from the phone is still in use when the next film starts (2026-11-28)

## Bedtime: stop after this episode (Nov 24)

Nuvio Remote, during an episode: More › Playback › Bedtime. Needs this Nuvio and the new Nuvio Remote build.

- [x] (must) During an episode, More › Playback shows a Bedtime row (Off, Stop after this episode); picking Stop after this episode lights it and the Now playing card says "Lights off after this one" (2026-11-28)
- [x] (must) With it on and Lights out on, the episode ends: no next episode starts (no Binge Mode advance at the credits either), the player closes and the lights go off instead of coming back up (2026-11-29)

## Lights out: per content (Nov 24)

Settings > Lights out > Per content (new switch under When playback starts).

## Live TV favourites on Home (Nov 24)

Settings > Live TV > Favourites on Home (on by default). Needs at least one favourite channel (the star in Live TV).

- [x] (must) From Home, select a card: the channel plays straight away (two presses from Home) (2026-11-29)

## Upstream merge (Nov 23)

Upstream's windows-tv-adaptive (42426994) merged into Spyder. A sanity check, and the one change to a fork page (the music dock):

## Upstream merge (Nov 21)

Upstream's windows-tv-adaptive (56d7c587) merged into Spyder. Its new things, and a check that the fork's own pages are untouched:

## Shelf home (Nov 26)

- [ ] **BROKEN** (must) With the remote or a controller: moving up and down the shelf names shows each shelf's cards along the bottom; Left goes into the cards, Right comes back to the names (2026-11-26): no keyboard or D-pad focus at all, only the mouse
  - [ ] **BROKEN** (must) Re-check after the fix: opening Home with Shelf home on, the current shelf name is highlighted and the arrows, D-pad and controller move it without touching the mouse (2026-11-26): still no keyboard navigation on the new screens
      - [x] (must) Re-check on the fan-art design: with only the remote, keyboard or controller, Left/Right move along the row, Up/Down change row, Up on the first row opens Shelves, and nothing needs the mouse (2026-11-29)

## Shelf home, fan-art first (Nov 26, night)

The shelf home rebuilt to the v2 mockups (canvas "Nuvio home — Kodi-style mockups", page "v2 · Fan-art first", and its interactive prototype). Guesses made while Nick was away are marked GUESS: say if one is wrong.

## Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27)

Plan in design-notes/home-shelves-v3.md. Trailers, theme tunes and lights are off until switched on. Guesses are marked GUESS.

- [ ] **BROKEN** (must) Phone: with the TV on the shelf home, Nuvio Remote shows the home: the backdrop, the title and "ENDS" time, the row and its posters following the TV; tapping a poster moves the TV to it, tapping it again plays it (2026-11-27): swiping the row instantly taps the poster under the thumb
  - [x] (must) Re-check after the fix: swiping the phone's poster row (and scrolling the Shelves list) only scrolls; a plain tap still picks; "ON THE TV · HOME" reads on a bright backdrop (2026-11-29)

## Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27)

Plan in design-notes/home-shelves-v3.md; boards on the canvas page "v3 · What's next". Guesses are marked GUESS.

## Shelf home, Continue watching source shortcut (Nov 27)

## Shelf home, look fixes (Nov 27)

From the review of the Logos screenshot (Nathan For You, Continue watching).

## Screen changelog (Nov 28)

## Shelf home, Live TV hero (Nov 28)

- [ ] **BROKEN** On the shelf home's Live TV row, a channel showing a film (a Sky Cinema channel) has the film's backdrop behind it, not the plain purple (2026-11-28): no TMDB look-up for live channels; Sky Cinema Hits showed only LIVE TV and the sky
  - [x] (must) Re-check: straight after starting Nuvio (Live TV not opened), Sky Cinema Hits on the shelf home shows the film on now: its TMDB backdrop, "ON NOW", its name and "Until ..." under the logo (2026-11-29)

## Watch-along (Nov 28)

Settings > Pre-show > Watch-along on; Nuvio Remote needs the new build for the Along tab.

- [ ] **BROKEN** A film with Watch-along on and an AI provider set: within a minute or so a card top right says "N notes, spoiler-free", and notes then turn up at their scenes in quiet moments (not over someone talking) (2026-11-28): nothing showed on the TV, but the notes did show on the phone
  - [x] (must) Re-check after the fix (cards now go through the player's own HUD, like its volume pill): starting or resuming any film, a "N notes, spoiler-free" card shows top right within a few seconds, then notes at their scenes; if not, nuvio.log has a "WatchAlong: card sent ..." line saying where it went (2026-11-29)

## Watch-along, phone extras from Wikipedia and IMDb (Nov 28)

## Shelf home, Paper logos and Live TV (Nov 28)

## The Auditorium (Nov 28)

Settings > Pre-show > The Auditorium on (off until switched on).

- [~] (must) Play a film from the start: the hall fades in, the house lights dim, the beam comes on, the curtains part on the film's picture, then the camera glides into the screen and the film starts with no flash or jump (2026-11-29): works, but There is a fanart card that appears as the stream is resolving and so there is a flash. Can the stream be pre warmed when pre show is playing the feature presentation or BBFC card?

## Film hooks (Nov 28)

Settings > Lights out > Film hooks (Switchboard) on (off until switched on).

- [x] (must) With Switchboard listening, a film's START dims the room through Switchboard's Movie button (2026-11-29)

## Shelf home, right-click on logos (Nov 29)

## Shelf home, colour-aware type (Nov 29)

- [x] (must) On a title with a white or light-grey backdrop top right (My Wife and Kids, The Rehearsal), the clock and the lines under it turn near-black and read clearly; moving to a dark backdrop they ease back to white (2026-11-29)
- [x] The breadcrumb (HOME / CONTINUE WATCHING) stays white on dark art and only turns dark over a very light picture (2026-11-29)
- [x] The LIGHTS and THEME lines are gone from under the clock, and the row header reads just "CONTINUE WATCHING" in Logos (no "· VIEW AS LOGOS"); the theme tune and the lights still work as before (2026-11-29)

## Shelf details (Nov 29)

- [x] (must) With Shelf home on, OK on a film or show on the home opens its page in the home's look (art, crumb with the row's name, clock, logo, scores, pills) with Play picked; with Shelf home off the classic page opens unchanged (2026-12-06)
- [x] (must) With the remote or controller only: Down goes pills, tabs, row and Up comes back; Back steps back to the pills and then out to Home on the same card (2026-12-06)
- [x] A show: Play reads Resume or Play S·E and plays that episode; moving along Episodes changes the story, the Play pill and the crumb (/ S1 E3), and [ ] changes season (2026-12-06)
- [x] (must) OK on a home card in the logo view: the art stays, the logo glides up into the page and the rest rises in; Back glides it back down and the row rises, with no flash or black frame (2026-12-06)
- [x] Shelf details on a bright, busy backdrop (a party or cast photo): the story reads cleanly; on a dark backdrop nothing extra darkens (2026-12-06)

## The Auditorium: the crowd (Nov 29)

Settings > Pre-show > The Auditorium on, hall Modern big screen. New switches: An audience fills the hall, Crowd murmur, Someone tall in front of you.

- [x] (must) Play a new, popular film: with the lights up the hall fills with silhouettes who walk down the aisles, squeeze along the rows (neighbours half-stand) and sit, then the lights dim and the curtains part; it runs smoothly at 4K (2026-12-06)
- [x] (must) The crowd sounds like a real audience, hushes as the lights go down, stays as a faint murmur under the trailers and fades at the glide into the film; the amp shows no audio dip or Dolby flash when the trailers or the film start (2026-12-06)
- [x] (must) With the crowd on, every trailer in the hall shows its picture, not only its sound (several films, the whole pre-show) (2026-12-06)
- [x] People walk in at a believable pace, and latecomers keep coming in (crouched, some with torches) through the trivia and trailers, not all at the start (2026-12-06)
- [x] The tall person in front covers the bottom of the picture as the curtains open, then sinks out of the way before the trailers; latecomers with torches come in during the trailers; at a film's natural end everyone files out (a few stay for an after-credits film like a Marvel one) (2026-12-06)

## The Auditorium: people with legs (Dec 25)

Premiere on a popular film's page, with the audience on.

- [ ] (must) As the hall fills, people walk down the stairs beside the seats and in by the two doors next to the screen; their feet do not slide, and nobody passes in front of the screen
- [ ] (must) At the film's end everyone gets up, files along the rows and leaves by the stairs and the doors, and nobody passes in front of the screen
- [ ] (must) It runs smoothly at 4K with a full hall, as they come in and as they leave
- [ ] As the lights go down the usher in the pink hat goes out by the right door and closes it, and hats come off in the rows
- [ ] During the trailers a latecomer opens a door by the screen, light falls on the floor, and it closes behind them
- [ ] Choosing a seat still works from the front row to the back, and the hall looks right from each

## The Auditorium: the extras (Nov 29)

Settings > Pre-show > The Auditorium: the new switches are all on by default.

- [x] (must) During the trailers the hall and the audience take the trailer's colours and brightness (a red scene reddens the walls, an explosion lights the room), the trailers still play smoothly, and the art-light bulbs follow the screen (2026-12-06)
- [x] (must) The audience reacts during the trailers (a flinch at a jump scare, a gasp, laughter in a comedy) and applauds at the end of a well-rated film, without spamming (2026-12-06)
- [x] (must) Choosing a seat (arrows during the doors, or Nuvio Remote's seating plan) redraws the hall from that seat, and the trailers still sit exactly on the drawn screen through the glide into the film (2026-12-06)
- [ ] Each film leaves a ticket stub (torn at the door) and Your ticket stubs shows the box; nuvio.log says whether the crowd got 5.1/7.1 or stereo, and footsteps and applause move around you
## Era idents (Nov 29)

Settings > Pre-show > Era ident on (off until switched on).

- [x] (must) A 1970s film (e.g. Jaws) plays the countdown leader with grain and a beep on 2 after the trailers, before the rating card, then the film starts (2026-12-06)
- [ ] OK during an ident skips straight to the next part of the pre-show and the sting stops
- [ ] With Grain on the whole pre-show on, a pre-1980 film's trailers and cards have film grain, and a 2010s film's do not
- [x] (must) With The Auditorium on (pre-show on the hall's screen), an 80s film's VHS ident plays on the hall's screen with the curtains open and its sting, then the glide into the film (2026-12-06)

## Intermission (Nov 30)

Settings > Pre-show > Intermission on (off until switched on).

- [x] (must) A film over 2h30 shows the "Intermission coming up" pill near the middle, then the INTERMISSION card with its countdown, and at zero carries on from the same frame (2026-12-06)
- [ ] OK on the "Intermission coming up" pill skips the interval and the film plays straight on
- [ ] With The Auditorium on, the curtains close for the interval and the interval tune plays, then the curtains reopen and the film carries on
- [ ] Back on the INTERMISSION card (remote, keyboard or the HUD's back arrow) brings the film back early without leaving the player
- [x] (must) During the interval the phone's Remote tab shows the countdown card with the film's title, Back now on it plays the film on at once, and the card goes when the interval ends (2026-12-06)

## Side A, side B (Dec 1)

Settings > Music > Play albums as records on (off until switched on), Crackle on under it.

- [x] (must) Play as a record on an album (album page button, or the album's menu): the Stage shows the turntable with the sleeve in place of the CD case, the record drops and the needle lands with a quiet crackle, and the label reads "SIDE A · 1. <song>" and turns with the music (2026-12-06)
- [x] (must) At the end of side A the music stops, the needle lifts with a click and the "Turn it over" card waits (Next on the last song of a side waits too); OK turns it over and side B plays from its first song (2026-12-06)
- [x] (must) While the record waits, Nuvio Remote's music screen shows Turn it over · Side B and tapping it plays side B on the TV; with beat lights on, the bulbs breathe slowly while it waits and flash on the beat again once side B plays (2026-12-06)
- [ ] An album with a vinyl release on MusicBrainz turns to side B (and C, D on a double album) at the song where that record's side starts on its MusicBrainz track list; an album with none is split in two by length

## Upstream merge (Dec 2)

Upstream's windows-tv-adaptive (569b2510, release 1.17.1) merged into Spyder: Library History row, the Dismiss key rebinding fix, V2 badge packs, VRR in setup. Nothing of the fork's was replaced; Intermission's Back now follows the new Dismiss key handling.

- [x] (must) Nuvio starts; the Shelf home, music Stage, Live TV stages and the phone remote work as before (2026-12-06)
- [ ] With Settings > Keyboard shortcuts > Dismiss rebound away from Escape, that key (and Escape) still closes menus, leaves the player, and on the INTERMISSION card brings the film back early

## Upstream merge (Dec 4)

Upstream's windows-tv-adaptive (88e66450) merged into Spyder: Usenet downloads, Adaptive Full backdrop, Live TV stages with Sport/Fixtures/Films and Fix Channel, catch-up from the Guide and M3U, seeking in catch-up, YouTube on the phone remote. The phone remote conflicted (both sides kept).

- [x] (must) Nuvio starts; Live TV opens on the stages, and the Home Live TV row still shows your favourites on Home (2026-12-06)
- [x] (must) Nuvio Remote shows six tabs (Remote, Watch, Music, YouTube, Along, Forge); the Music tab's search still finds songs, and the YouTube tab's Home loads and plays a video on the TV (2026-12-06)
- [ ] Live TV > Fixtures lists today's matches for your Live Scores competitions, with channels
- [ ] Live TV > Guide: a finished programme with a replay mark plays from its start, and the seek bar covers the whole programme
- [ ] Right-clicking a built-in Usenet result in the sources list offers Download, and it downloads into the library folder
- [ ] With Adaptive, Settings > Home screen > Full backdrop on: the hero dissolves into a blurred copy filling the window behind the rows

## Upstream merge (Dec 3)

Upstream's windows-tv-adaptive (a63b3087) merged into Spyder: TV Mode's Two rows, the YouTube "not a bot" fallback and message, centred stacked logos. No code conflicts; nothing of the fork's was replaced.

- [x] (must) Nuvio starts; the Shelf home (switch on) still replaces the classic home, and with it off the classic TV Mode home works as before (2026-12-06)
- [ ] With TV Mode and Landscape posters on, Settings > Home screen > Two rows shows the next row dimmed under the focused one, and the title and details move up above it

## Goal lights (Dec 2)

Settings > Lights out > Goal lights on, with a WiZ or Govee LAN light ticked under Lights to flash; Settings > Live TV > Live scores on with a favourite team.

- [x] (must) Flash a test goal: the picked lights flash the team's two colours for about 4 seconds, then go back to exactly how they were (2026-12-06)
- [x] (must) A real favourite goal during Live TV flashes the room once, and an opponent's goal only dims it briefly (2026-12-06)
- [ ] With During films too off, a favourite's goal while a film plays leaves the lights alone
- [ ] With During films too on, a favourite's goal while a film plays flashes the WiZ bulb, and the Govee lights in Movie DreamView are left alone
- [ ] A second goal within 20 seconds of the first does not flash again
- [ ] With beat lights on and music playing, a goal leaves the beat lights' bulbs to the music

## Your Year in Nuvio (Dec 2)

Settings > Music > Play history, signed in under YouTube account.

- [x] (must) Import the whole year adds months of plays (the Shelf's Recently played and Most played reach back to earlier months), and pressing it a second time says Nothing new to add (2026-12-06)

## Your Year in Nuvio (Dec 3)

Settings > Music > Your Year in Nuvio on (off until switched on); optionally Import the whole year under Play history first.

- [x] (must) Play your 2026 in Settings > Music: the story opens full screen and the slides advance by themselves; OK pauses and resumes, Left and Right step back and on, Back leaves (2026-12-06)
- [x] (must) On Top songs each song plays a 15 second clip, fading out and the next fading in as the slide counts down to #1; afterwards the clips are not in the Shelf's Recently played or Most played (2026-12-06)
- [ ] The music home shows a YOUR 2026 card under the greeting, and the Shelf home's shelves overlay a Your 2026 entry after Library; OK on either opens the story
- [ ] While the story plays, Nuvio Remote shows the current slide (heading, big words, "N of M") and follows it as it moves or pauses
- [ ] Without Trakt signed in, the films and series acts have no biggest binge, most rewatched or busiest month slides

## Your Year: real pictures (Dec 3)

Settings > Music > Your Year in Nuvio on, then Play your 2026 (with Trakt signed in, so the most rewatched and biggest binge slides are there).

- [ ] **BROKEN** (must) On the TV, film, show and artist slides show sharp (not blurred) backdrops that slowly push in, with the film's or show's poster or the album cover beside the words (2026-12-06 09:42): No film art
- [ ] Top artists, songs and shows have a picture on each row, and the summary ends on a tilted wall of the year's pictures

## Auto Crop revert (Dec 10)

- [ ] (must) A 2.39 film with Auto Crop on: the black bars are removed and the picture fills the screen
- [ ] A Home hero trailer with black bars shows, then crops to fill the hero

# Archived (not testing)

Set aside on 2026-11-22 (Nick): upstream merge checks for upstream's own features, and the old Live TV views that Stage replaced. Kept for the record; the phone's Checks tab asks nothing below this heading. To test one again, move it back up.

## Next batches (Forge triage, 2026-11-29)

Still worth Nick trying on the TV, highest priority first. Move up to 15 at a time above the Archived heading (tag them `(must)`) when the current batch is answered.

- [ ] With the built-in AIOStreams and AIOMetadata on, close Nuvio: within a few seconds Task Manager shows no node.exe or redis-server.exe left, and an in-app update installs without "file in use" _(from Fix: local addon servers left running after Nuvio closes (Nov 29); stopped in the exit path and before the update helper starts)_
- [ ] Govee: pausing the music (or turning beat lights off) hands the light back to what it was doing before _(from Beat lights (Nov 22); p4: Govee hand-back to prior state: real-light behaviour)_
- [ ] A Man Utd match: kick-off, each goal (with the scorer; "pen" or "own goal" when it is one), half-time and full-time pop up within about 20 seconds of the TV coverage, and nothing pops for what had already happened when Nuvio was opened mid-match _(from Live scores (Nov 11); p4: Core feature: real match events within 20 s, no replay mid-match; network timing)_
- [ ] Over a playing film, an episode and a Live TV channel the card shows over the video (not hidden behind it), then fades away; the remote still controls the player while it is up _(from Live scores (Nov 11); p4: Card over mpv video relies on HUD copy; video surface covers Compose layer)_
- [ ] OK on a film that started more than 3 minutes ago asks: From the start, on demand / Join live, N min in / Close; it says what TMDB found _(from Live TV: From the start, on demand (Nov 14); p4: Core of From the start: the choice and TMDB lookup on real guide data)_
- [ ] From the start plays the film from 0:00 through your add-ons (the source they pick), not the live channel _(from Live TV: From the start, on demand (Nov 14); p4: Actual playback from 0:00 via add-ons/TorBox; network and player behaviour)_
- [ ] Within a few minutes the HUD says "synced to the audio (+x.xs)" and the lines match the speech _(from Live TV: subtitles for films on live channels (Nov 15); p4: Core of live subtitles: audio sync on real broadcast audio)_
- [ ] With a model downloaded in Settings > Voice control (voice control can stay off) and the switch on, pick an English subtitle on a film: within about a minute the HUD says "synced to the audio" and the lines match the speech _(from Matching live subtitles by their words (Nov 15); p4: Core of word match: whisper on real audio within a minute)_
- [ ] (must) Per content on, Films Dark: starting a film switches the ticked lights off _(from Lights out: per content (Nov 24); p4: Per content Films Dark on real lights)_
- [ ] (must) Lights (Settings > Lights > Follow the home's art, pick the bulbs): while browsing the shelf home the chosen bulbs fade to the art's colour (slowly, never while scrolling fast), "● LIGHTS · DESERT GOLD" (or similar) under the clock _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); p4: Real bulbs following art: hardware, network and timing)_
- [ ] With the PC asleep, the remote shows "Asleep or off?" with a Wake tag; Wake sends the wake-up, shows "Waking it up", and connects once the PC is up _(from Phone remote: wake the PC (phase 7); p3: Wake-on-LAN from sleep is network/hardware behaviour code cannot prove)_
- [ ] Music tab: typing two letters or more (or the mic) shows Artists, Songs and Albums; your library's matches come at once and YouTube Music's fill in a moment later ("Searching YouTube Music on the PC…" meanwhile) _(from Phone remote: music search with YouTube Music (Nov 15); p3: Core of music search: YouTube Music fill-in over network)_
- [ ] On an album with deluxe or remastered editions as well, the Clean (or Explicit) edition is listed first, above the others _(from Album page; p3: Follow-up to a fixed BROKEN feature: edition ordering)_
- [ ] In the player, typing 1, 2, 3 on the remote or keyboard switches to lineup channels 1, 2, 3 (not the provider's numbers); channel up/down from the lineup steps through it in order _(from Live TV: Your 40 (Nov 13); p3: Number typing in player via remote: key handling)_
- [ ] Start over: on a channel your provider records, the film page has "Start from the beginning" and it plays the film from its start, not live _(from Live TV: On Now (Nov 13); p3: Catch-up playback on a real provider; network behaviour)_
- [ ] A merged channel whose first copy is dead still plays: it moves to the next copy by itself within a few seconds (nuvio.log says "trying") _(from Live TV: On Now (Nov 13); p3: Dead-copy failover is network timing on real streams)_
- [ ] Previously on: pick up a half-watched episode of a show (Continue Watching or the phone's Resume) after more than your break (3 days by default): the "Previously on" cards show before it carries on from where you stopped _(from Artist page and Previously on (Nov 10); p3: Previously on before resume after break; playback flow)_
- [ ] With a controller, move down the sidebar from top to bottom: focus skips the headings and lands on every entry in turn _(from Settings sidebar groups (Nov 24); p3: Controller focus skipping headings is focus behaviour)_
- [ ] With "Open on Tonight" off, Nuvio opens on Home; with it on, Nuvio opens on Tonight once at start, and after closing it stays closed until the button is pressed _(from Tonight picker: the What to watch button and a way out (Nov 10 evening); p3: Open-on-Tonight at start once, then stays closed)_
- [ ] Three Cards: Back, Its page and Reshuffle sit in a row under the cards; Down from a card reaches them (on Its page), Left/Right move along them, Up goes back to the card, OK presses one _(from Tonight picker: the modes redesigned (Nov 12); p3: Focus path from cards to button row)_
- [ ] Keys still work while a trailer plays (the trailer never takes the remote's focus) _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); p3: Trailer must not steal remote focus)_
- [ ] Close Nuvio: Task Manager shows no node.exe or redis-server.exe left running; start Nuvio again and the servers come back on their own, with the same addresses (installed addons still work) _(from AIOStreams and AIOMetadata inside Nuvio (Nov 11); p3: No node/redis left on close: exit guard halts after 4 s, Windows child kill unproven)_
- [ ] An in-app update while the servers are on installs cleanly (no "file in use" error) _(from AIOStreams and AIOMetadata inside Nuvio (Nov 11); p3: Update with servers running: file-in-use risk, update path not shown stopping them)_
- [ ] Leave Nuvio open overnight with the switch on and Your 40 set up; in the morning Settings > Overnight weeding says "Now marked dead: 0" if all your channels work _(from Live TV: Overnight weeding (Nov 13); p3: Overnight check must not falsely mark good channels dead (8 s open timeout))_
- [ ] Tonight: the running order ends before the bedtime chip; Swap one replaces the highlighted slot; Approve and start switches at each start; Approved: cancel and Not tonight undo it _(from Live TV: Stage (Nov 14); p3: Tonight Approve and start: auto-switching at each slot, core daily feature)_
- [ ] Earlier today: OK or Play from the start plays a programme from its beginning (Xtream catch-up) _(from Live TV: Stage (Nov 14); p3: Xtream catch-up playback depends on provider)_
- [ ] Opening Live TV on the TV: the phone's Remote tab shows the same stage (heading, the strip of stages as chips, the programmes as cards with a picture, a LIVE slot and a progress bar) _(from Live TV: stages on the phone remote (Nov 14); p3: Core of phone stage mirror; two-device sync only provable on real phone and TV)_
- [ ] Just ask: type "something to cheer me up" and leave the box: "Asking your AI" shows under the answer, then the label reads ONE ANSWER · FROM YOUR AI with the AI's reason in Why this _(from Live TV: Just ask with your AI (Nov 14); p3: Core of AI Just ask; real AI call over network)_
- [ ] Five channel changes inside two minutes: the card has three answers (Keep flicking, Pick something for me, Turn Live TV off) on one line each; Pick something for me leaves the player for Live TV's Three things stage _(from Live TV: Brakes finished (Nov 14); p3: Core Brakes zap card: timing of channel changes and leaving player)_
- [ ] Rewind with the buffer, then Go live: the subtitles stay in time _(from Live TV: subtitles for films on live channels (Nov 15); p3: Rewind buffer then Go live vs subtitle timing: player timing, not unit tested)_
- [ ] On a channel with ad breaks: after a break the HUD says "re-synced" and the lines are back in time _(from Live TV: subtitles for films on live channels (Nov 15); p3: Ad-break re-sync on real channel; timing only provable live)_
- [ ] After `build.cmd`, `out\Nuvio\nuvio_whisper.dll` is there (the build fetched whisper.cpp into `D:\NuvioBuild\whisper.cpp`); Settings > Voice control no longer says the engine is missing _(from Matching live subtitles by their words (Nov 15); p3: Nick's own PC build must fetch whisper; CI-only proof does not cover build.cmd)_
- [ ] Settings > Live TV > Front door picture: the pick plays its channel, muted, with rounded corners and no player controls (the art shows until the picture moves); Watch opens the player with no second connection hanging on; a menu (hold OK) is not hidden behind the picture; off, the art only _(from Live TV: the front door (Nov 15); p3: Muted live preview, single connection: playback/network on TV)_
- [ ] Hold OK on any programme on the stages (Home's pick and Next up, Three things, Starting soon, Tonight, Earlier, the views): a menu with Watch, Follow <title> (or Stop following), Remind me (before it starts) and Close; Follow shows a toast and the show appears under Following _(from Live TV: polish after the first look (Nov 15); p3: Hold-OK programme menu is daily core; focus on TV)_
- [ ] (must) Per content on, TV Half: starting an episode (or a live channel) dims the lights that are on to half _(from Lights out: per content (Nov 24); p3: TV Half dims on episode/live, real lights)_
- [ ] (must) Nuvio starts; the music home, Stage, album and artist pages, the Live TV stages and the phone remote work as before _(from Upstream merge (Nov 23); p3: Latest upstream merge sanity check of fork pages)_
- [ ] (must) On a pinned collection's tab (Spotlight, Genres...), a folder shelf shows that folder's titles within a few seconds, not just the folder card _(from Shelf home (Nov 26); p3: Folder shelves load over network from addons)_
- [ ] (must) the Shelves overlay's YOURS column ends with "+ New shelf": it opens the shelf builder; name it "The Hang", tick two rows, choose 100 min, Hide watched, Save: the shelf appears after Continue watching with titles from both rows alternating _(from Shelf home (Nov 26); p3: Shelf builder end to end, core new feature)_
- [ ] In the shelf builder the remote reaches every control, the home behind never takes focus, and Back closes without saving _(from Shelf home (Nov 26); p3: Builder focus; remote focus broke on these screens)_
- [ ] (must) Up/Down swap the whole row in place: the old row slides down and fades, the new one rises; coming back to a row lands on the card you left; the line bottom-left names the next row _(from Shelf home, fan-art first (Nov 26, night); p3: Core row navigation: animation and remembered card position need the remote)_
- [ ] (must) Up on the first row, or Menu, or Back on the row's first card opens Shelves: the art dims, the tabs run across the top and the rows sit in four columns, YOURS / FOR YOU / CHARTS / CATALOGS, with a preview of the focused row's posters at the bottom _(from Shelf home, fan-art first (Nov 26, night); p3: Core of Shelves overlay; three key routes in, focus behaviour)_
- [ ] (must) Trailers (Settings > Home screen > Trailers beside the art): staying 4 s on a title plays its trailer, muted, in a 16:9 window in the open part of the picture on the right (not full-screen: the video is a native window the words cannot sit on), with a thin line along the top and "● TRAILER · MUTED" under the clock _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); p3: Muted native trailer window placement and playback need the TV)_
- [ ] (must) Phone (new Nuvio and new Nuvio Remote): on the home, swipe Continue watching and tap a poster well along (Shrek, not the first card); Play opens that title's sources on the TV and the phone's "CHOOSING A SOURCE" names it too; Info opens that title's Info; tapping a poster still moves the TV's focus to it, and the row, Shelves and View buttons still work. Try it after watching something new (so Continue watching has changed since Nuvio started) and after starting Nuvio on another screen _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); p3: Phone-to-TV Play on a card well along the row; state after changes)_
- [ ] (must) Info on a show (I or hold OK): the season strip and the episode list (watched / time left with a line), opened on the episode you are up to; Up/Down move episodes, Left/Right change season, OK plays that episode _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); p3: Core show Info: season/episode focus and playing an episode on the TV)_
- [ ] (must) Settings > Home screen > **Live picture on Live TV favourites** on: after under a second on a channel it plays, muted, in the open part of the picture, with "LIVE · MUTED" at the top; moving on stops it and the next channel starts _(from Shelf home, Live TV hero (Nov 28); p3: Muted live stream preview: playback timing on the TV)_
- [ ] (must) Re-check after the fix (Nov 28: Pirates got 8 cast cards and no facts): when a film gets the offline track, its Along tab has FACT notes as well as cast, and nuvio.log's "WatchAlong: <title>: offline track" line shows more than 0 facts _(from Watch-along (Nov 28); p3: Re-check of offline-track facts fix)_
- [ ] (must) Re-check after the fix (a 60s cut-off and Google's "high demand" 503 stopped it): a long film waits up to three minutes for Gemini, and a 503 line is followed by "trying the next" rather than the offline track _(from Watch-along (Nov 28); p3: Re-check: 3-min Gemini wait and 503 fallback, network behaviour)_
- [ ] (must) With the pre-show on and "Pre-show on the hall's screen" on: the trailers, clips and trivia play on the hall's screen (curtains open, hall around them), then the glide, then the film; the pre-show is not played a second time _(from The Auditorium (Nov 28); p3: Pre-show on hall screen then glide; sequencing with real playback)_
- [ ] (must) With The Auditorium on and Switchboard listening, the room dims in step with the drawn hall's lights _(from Film hooks (Nov 28); p3: Room dims in step with drawn hall: timing across two apps)_
- [ ] Holding a library poster buzzes and opens a glass sheet with its poster and name straight away; the rows fill in a moment later without anything jumping _(from Phone remote: long-press menus on the Watch tab (Nov 11); p2: Haptic, instant sheet, no jumping: feel on the phone needs eyes)_
- [ ] Holding a Continue watching card: Resume, Start from the beginning, Choose a source, Mark episode (or film) as watched, Add to a playlist, Details, Remove from Continue watching; Remove takes the card off the phone and the TV _(from Phone remote: long-press menus on the Watch tab (Nov 11); p2: Continue watching card menu incl. remove, daily use)_
- [ ] Tapping a song: Play on the TV plays it (a Video row plays as the video), Play next and Add to queue join the queue, Start radio plays its radio _(from Phone remote: music search with YouTube Music (Nov 15); p2: Song actions play/queue/radio/video on the TV)_
- [ ] Constant volume for trailers: check they get the same treatment as music (Nick, 2026-11-08) _(from Music playback; p2: Nick's own request; trailer loudness is audible only)_
- [ ] Switchboard's Movie while beat lights run: beat lights switch off and Movie DreamView takes over _(from Beat lights (Nov 22); p2: Cross-app handover Switchboard Movie vs beat lights)_
- [ ] The next song (also when it follows on gaplessly) flashes in time too _(from Beat lights (Nov 22); p2: Gapless song change timing is runtime behaviour)_
- [ ] The kinds are right for your playlist: no sport category filed under Entertainment and so on; if any are wrong, say which category names _(from Live TV: Triage (Nov 13); p2: Category-to-kind guessing depends on Nick's real playlist names)_
- [ ] The whole thing works with arrows and OK (and the pad): the first press shows the highlight, Down from the last row reaches the buttons, Back goes to the previous question and leaves from the first without saving _(from Live TV: Triage (Nov 13); p2: Remote/pad focus through the triage questions)_
- [ ] The answers are still there after restarting Nuvio _(from Live TV: Triage (Nov 13); p2: Triage answers surviving a restart not covered by tests)_
- [ ] No two different channels have been merged into one row; if any have, say which names _(from Live TV: On Now (Nov 13); p2: Wrong merges depend on real playlist names)_
- [ ] Channel up/down in the player steps through merged channels (BBC One, then BBC Two), not through the copies of one _(from Live TV: On Now (Nov 13); p2: Channel up/down in player with remote)_
- [ ] Re-check (Jamiroquai): a year line above the rows runs 1992 to 2017 to scale, a tick for each of the 8 studio albums, a dot per point, the decades marked, and the 2010 to 2017 gap dashed with "7-year break" over it _(from Artist page and Previously on (Nov 10); p2: Re-check of Story years on real Jamiroquai data)_
- [ ] Set something different in two profiles (Settings, Gamepad dead zone; Playback, anime filler badges), then switch profile from the profile picker: each profile shows its own values straight away, without restarting Nuvio _(from Profiles and the phone app (Nov 10); p2: Profile switch applying settings live, not testable here)_
- [ ] Three Questions: the first question is always "A film, or a show?"; Left and Right answer at once, Down means "Either is fine", Back goes back a question _(from Tonight picker (phases 0 and 1, Nov 10); p2: Three Questions arrow keys answer; remote input)_
- [ ] A "What to watch" button (sparkle icon) sits beside Search in the top bar and the sidebar; it opens the Tonight launcher over Home, Library or Discover (from Music or Live TV it goes to Home first) _(from Tonight picker: the What to watch button and a way out (Nov 10 evening); p2: What to watch button across tabs, focus and nav)_
- [ ] Phone remote: a "What to watch?" button above the pad on the Remote tab opens Tonight on the TV, and the phone switches to the Tonight mirror _(from Tonight picker: the What to watch button and a way out (Nov 10 evening); p2: Phone button opens Tonight on TV and mirror)_
- [ ] The screen behind is a colour wash (no picture) of the chosen tile's backdrop colours, easing from one to the next; the header text stays readable over any colour; nothing on the screen moves or changes size _(from Tonight picker: the launcher redesign with backdrops (Nov 12); p2: Look of colour wash and stability; no CI picture)_
- [ ] Up holds the countdown (the ring greys and shows II) and Up again restarts it; OK plays at once; Down opens the title's page _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); p2: Countdown hold/restart timing with remote)_
- [ ] The Channel Flick tile opens trailers one after another in a large frame, with sound at the hero trailers' volume; music pauses while they play _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); p2: Trailer sound level and music pausing)_
- [ ] Memory: with both running for an evening, Task Manager's node.exe processes stay around 1.3 GB in total, and Nuvio stays smooth _(from AIOStreams and AIOMetadata inside Nuvio (Nov 11); p2: Memory over an evening can only be seen on the PC)_
- [ ] While watching something: the same question appears on the player's HUD, and the answers work the same _(from Live TV: Reminder card (Nov 14); p2: Reminder on player HUD shares choice card with Brakes; focus in player)_
- [ ] With the switch off, or no model downloaded, it works as before (speech detection alone); CPU stays reasonable while it listens _(from Matching live subtitles by their words (Nov 15); p2: CPU load while whisper listens is hardware-only)_
- [ ] The phone remote on Home (new Nuvio Remote build): the pick is one big card with its picture, why it was picked, Watch and Something else; Watch plays it on the TV and Something else changes it on both _(from Live TV: the front door (Nov 15); p2: Phone Home pick card driving TV; real device interaction)_
- [ ] Live TV subtitles on a film the guide does not mark (The Ring on Film4, Matilda on ITV2): the log says "as a film -> movie tt...", and the add-ons' subtitles are offered; "Channel 4 News" is not looked up _(from Live TV: polish after the first look (Nov 15); p2: Live subtitle lookup for unmarked films depends on real guide/addons)_
- [ ] With it on, the TV's own Next episode (or the phone's) still plays the next episode, and Bedtime is still set for that one _(from Bedtime: stop after this episode (Nov 24); p2: Next episode swaps inside the same player, so Bedtime stays; the phone's season list reopens the player and now carries it, composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerBedtime.kt)_
  - [ ] Re-check: with Bedtime set, play the next episode from the phone's season list: it plays, the phone still says "Lights off after this one", and at its end the room goes dark; then a film started afterwards ends as usual
- [ ] Leaving Home and coming back lands on the same tab and shelf _(from Shelf home (Nov 26); p2: Returning to same tab and shelf; state on real nav)_
- [ ] (must) In Shelves, Up from the tab line goes on to the app's top bar: it stays shown, the Home icon has a soft highlight, Left/Right move along the icons and OK opens one; Down, Back or Escape come back to Shelves _(from Shelf home, fan-art first (Nov 26, night); p2: Focus hand-off between shelf home and top bar; focus can't be proved by reading)_
- [ ] Re-check: open Live TV, go back to Home and wait over 5 minutes: the Live TV hero still shows what is on now (not LIVE TV) _(from Shelf home, Live TV hero (Nov 28); p2: Re-check: guide freshness after 5 min is timing, not provable)_
- [ ] (must) With Watch-along on and a well-known film playing, the phone's Along tab says "Looking it up on Wikipedia and IMDb…", then "Plus 0 of N extras from Wikipedia and IMDb" under the status line _(from Watch-along, phone extras from Wikipedia and IMDb (Nov 28); p2: Phone fetches Wikipedia/IMDb live; network can't be proved by reading)_
- [ ] Tapping a mission with a commit opens that commit on GitHub; scrolling the list never opens one by accident _(from Phone remote: the Forge tab (Nov 28); p1: Tap opens commit vs scroll misfire: touch behaviour)_
- [ ] Turning Flash a light on the beat off stops the flashing; the setting and address are still there after restarting Nuvio _(from Beat lights (Nov 22); p1: Settings persistence not verified in code read)_
- [ ] Home, the movie/show page and the album page (JIT flag for the biggest screens): after about a minute of use, scrolling Home and opening a title or an album feels the same or smoother than before; say if Home hitches in its first minute, or Task Manager shows Nuvio's CPU staying high after it has settled _(from Profiles and the phone app (Nov 10); p1: Startup smoothness feel; only on the TV)_
- [ ] PC build (D:\NuvioBuild\build.cmd, Nov 11): after a build the setting no longer says "This build does not include the servers"; the first build after a bundle change also builds the bundle (10 to 20 minutes, "Local addons: bundle ready" in build.log), later ones say "Local addons: bundle up to date" and keep the servers _(from AIOStreams and AIOMetadata inside Nuvio (Nov 11); p1: Local build.cmd path, not in repo; only if Nick still builds locally)_
- [ ] An older Nuvio Remote build still shows Home as a plain list of rows that work _(from Live TV: the front door (Nov 15); p1: Old remote build fallback not verified; low value)_
- [ ] Info: Trailer plays the trailer full screen (the message says "Opening the trailer…"); a title with no trailer says so _(from Shelf home, fan-art first (Nov 26, night); p1: the message is shown by youTubeRemoteLaunch, composeApp/src/commonMain/kotlin/com/nuvio/app/features/youtube/YouTubeRemoteOpen.kt:15; no-trailer toast in ShelfInfoOverlay.kt)_

## Set aside by Forge triage (2026-11-29)

A team of Claude reviewers read the code, tests and CI screen pictures for each of these and judged them not worth Nick's time. Move a line back up to test it.

### Feature since replaced or removed (27)

- [ ] With Decide for me off none of these appear _(from Live TV: Decide for me (Nov 13); Classic wall sections hidden/replaced by Stage; TESTING.md:976,1296)_
- [ ] Two minutes before the start a glass card (bottom left, fixed size) says the programme and "BBC One · starts in 2 min" and goes after about 20 seconds _(from Live TV: Starting soon (Nov 13); Bottom-left card replaced by top banner; TESTING.md:908)_
- [ ] A coming-up sport tile inside the hour shows the countdown at the top _(from Live TV: Starting soon (Nov 13); Classic wall sport tiles hidden with Stage; TESTING.md:976)_
- [ ] With Starting soon off, there is no section, no reminder actions and the sport tiles show clock times as before _(from Live TV: Starting soon (Nov 13); Classic wall off-state; Stage replaced it; TESTING.md:976,1296)_
- [ ] OK on a film opens its page (picture, blurb, "Started 18:30 · 71 min in · ends 20:15"); Watch live plays the channel; Back (Esc or the pad's B) returns to the wall, not out of Live TV _(from Live TV: On Now (Nov 13); On Now wall archived; Stage replaced it; TESTING.md:1372-1374)_
- [ ] The launcher's eight tiles keep their size; the six unbuilt ones are dimmed with "COMING SOON", and OK on one says it is coming later _(from Tonight picker (phases 0 and 1, Nov 10); All eight modes built; nothing coming soon; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModels.kt:59)_
- [ ] Every Tonight screen has an ✕ in the top-right corner; clicking it closes Tonight and the rows behind come straight back _(from Tonight picker: the What to watch button and a way out (Nov 10 evening); The X was removed Nov 12; TESTING.md:548)_
- [ ] Channel Flick: a "← Back" button sits at the left of the buttons and returns to the launcher _(from Tonight picker: the modes redesigned (Nov 12); Back pill renamed to Esc Back; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightChrome.kt:77)_
- [ ] The Pile lists library titles you have never started, newest on top, each spine with "added 3 days ago" ... "added 8 months ago"; older spines are dustier and fainter _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Spines replaced by 3 x 3 poster grid; TESTING.md:580; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightEndsByPileScreen.kt:408)_
- [ ] The chosen spine slides out and the panel shows how long it has waited, its poster, length and genres _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Spine slide-out replaced by grid and panel; TESTING.md:590)_
- [ ] Tonight's running order shows up to six numbered programmes with start times, in order, and the bedtime from What to watch in its heading _(from Live TV: Running order and Just ask (Nov 13); Classic-wall running order sidebar replaced by Stage Tonight; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] None of them runs past bedtime; with a very early bedtime the screen says nothing fits _(from Live TV: Running order and Just ask (Nov 13); Classic-wall running order replaced by Stage Tonight; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] Approve: the button becomes "Approved"; Starting soon's reminders list does not need to be on, and at the first slot's start Nuvio switches to its channel by itself, and again at each later start _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Approve replaced by Stage Tonight's Approve and start; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] Selecting Approved cancels them; no switching happens _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Approved cancel replaced by Stage Tonight; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] Just ask with an empty search box tells you what to type _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Just ask replaced by Stage Just ask; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] Type "something funny, half an hour": one answer tile marked THE ANSWER, a "Why this" tile and Not that _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Just ask replaced by Stage Just ask; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] Not that shows a different answer; after the last it wraps round to the first; editing the text starts again at the first _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Just ask replaced by Stage Just ask; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] "a film, an hour" offers a film that fits; "any bond film" finds a title with bond in it, if one is on _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Just ask replaced by Stage Just ask; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] A line nothing fits says "Nothing fits" and no button _(from Live TV: Running order and Just ask (Nov 13); Classic-wall Just ask replaced by Stage Just ask; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] With the switch off neither item appears _(from Live TV: Running order and Just ask (Nov 13); Sidebar items exist only with Stage off; classic views archived; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:391; TESTING.md:1296)_
- [ ] On Now (stages off): a film or episode well under way opens its page with "From the start, on demand" (it says what TMDB found) above Watch live _(from Live TV: From the start, on demand (Nov 14); On Now wall (stages off) archived as replaced by Stage; TESTING.md:1372)_
- [ ] Two minutes before, away from the player: the card bottom left asks Switch now / At the start / Not now, with At the start highlighted; left and right move, OK picks, Back is Not now; the screen behind keeps its place once it closes _(from Live TV: Reminder card (Nov 14); Bottom-left card replaced by top-centre reminder banner; TESTING.md:908; IptvReminderOverlay.kt:59)_
- [ ] Turning Shelf home on shows the Shelf home placeholder on Home straight away; turning it off brings the classic home back _(from Shelf home (Nov 26); Placeholder stage replaced by real shelf home; TESTING.md:1107)_
- [ ] Paper: warm paper with dark type and no backdrop picture; slashes, the focused tab and Ledger's focused title in the accent colour (darkened if pale) and readable; the focused shelf name filled with the accent and readable _(from Shelf home (Nov 26); Ledger and shelf panel removed by fan-art design; TESTING.md:1300)_
- [ ] Paper: card titles in Strip and Wall and the logos in Logos are readable (no white on paper); "View … as" opens a light card with dark text _(from Shelf home (Nov 26); Strip and Wall views removed; TESTING.md:1124)_
- [ ] Moving onto a tab in the slash menu (Home / a pinned collection) switches to it; selecting Library opens the Library page _(from Shelf home (Nov 26); Slash menu replaced by Shelves tabs; TESTING.md:1118)_
- [ ] (must) It looks like the mockups: the focused title's backdrop fills the screen behind everything (darker on the left), the slash menu top left, the clock top right (hour heavy, minutes light), the shelf names in a dark panel down the right with the focused one filled in the accent colour _(from Shelf home (Nov 26); Panel design replaced: no panel anywhere; TESTING.md:1111)_

### Covered by a later check or re-check (106)

- [ ] On the PC: Wake on Magic Packet on for the network card (Device Manager) and Wake-on-LAN in the BIOS, as Settings › Phone remote now says _(from Phone remote: wake the PC (phase 7); PC setup step, not a check; tested by the wake check; TESTING.md:113)_
- [ ] Tapping any album (in the library or not) opens the album sheet with its songs; Play, Shuffle, Add to queue and a song all play on the TV _(from Phone remote: music search with YouTube Music (Nov 15); Album sheet with songs already ticked; TESTING.md:123)_
- [ ] Clearing the search goes back to the Albums / Artists view _(from Phone remote: music search with YouTube Music (Nov 15); Trivial part of the music search flow; TESTING.md:242)_
- [ ] After a newer build is published, opening the app (or Update in More) downloads it, and a card at the top says "Update ready · Nuvio Remote build N" with Later and Install _(from Phone remote: updates itself (Nov 15); Newer builds evidently arrived: Forge/Must test ticked 11-28; TESTING.md:274,282)_
- [ ] Install, the first time: Android asks to allow Nuvio Remote to install apps; after allowing and coming back, the install carries on and Android's confirm screen appears; the app updates and keeps the paired PCs _(from Phone remote: updates itself (Nov 15); First self-install must have worked to reach later builds; TESTING.md:282)_
- [ ] The next update installs with no "allow" step (on Android 12 and up, often no confirm screen at all) _(from Phone remote: updates itself (Nov 15); Later builds installed (Forge tab ticked); TESTING.md:282)_
- [ ] The Checks tab reads TESTING.md from GitHub: "N open" under the title, then one glass row per area with its open count, in the file's order _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Checks list proven by Must test tick; Forge now hosts it; TESTING.md:274,286)_
- [ ] Tapping an area opens its first unanswered check as a card: the check in large type, "Re-check of" with the broken line above it for a re-check, and "Getting there" with where to turn the feature on; "1 of N" and the arrows step through _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Check cards proven by Must test answers; TESTING.md:274)_
- [ ] Works moves to the next check at once; Not tried moves on and writes nothing; after the last check the area list comes back _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Answering flow used for 11-28 results; TESTING.md:274,359)_
- [ ] Broken and Works, but… open a sheet to type or say (the mic) what happened; Save answer moves on, and the line under the card says what was answered (tap it to take the answer back) _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Broken notes saved from phone (11-28 Broken lines); TESTING.md:373-374)_
- [ ] Answers survive closing the app; the header says "N answered, not saved yet" _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Answer flow in daily use; covered by Forge check; TESTING.md:286)_
- [ ] GitHub opens the token sheet; "Make a token on GitHub" opens the fine-grained token page; a token with Contents read and write on NuvioDesktop is saved, and the tag turns to Save N _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Token set up; saves happened 11-28; TESTING.md:274,286)_
- [ ] Save N commits to Spyder ("TESTING: N results from the phone"): the lines are ticked as the header says (Broken with the time), the answers leave the phone, and the list refreshes with fewer open _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Phone saves recorded many 11-28 results; TESTING.md:274,282)_
- [ ] Below that, "Checks" and the areas work as before (Must test first, answering, Save/Share, GitHub token); Refresh reads the Forge's report again too _(from Phone remote: the Forge tab (Nov 28); Must test under Forge ticked; same checks flow; TESTING.md:274,282)_
- [ ] Flash style Dim: still drops to the resting brightness between kicks (as before) _(from Beat lights (Nov 22); WiZ fades anyway; Govee Strobe is the path in use; TESTING.md:374,377)_
- [ ] The bulb stops flashing when the music is paused, and starts again on play _(from Beat lights (Nov 22); Pause behaviour covered by Govee hand-back check; TESTING.md:382)_
- [ ] Flash on Every beat: one flash per beat, steady through a breakdown with no drums _(from Beat lights (Nov 22); Every beat strobing already ticked; TESTING.md:377)_
- [ ] Three things shows three cards the same size: SAFE, STARTS SOON, WILDCARD, each with its channel; a card with nothing says so in words instead of vanishing _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:774; TESTING.md:976)_
- [ ] SAFE is something on now from the channels you usually watch; STARTS SOON begins within half an hour; WILDCARD is a film from outside those; no two cards share a channel _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:774; TESTING.md:976)_
- [ ] The Reshuffle tile changes the cards once; after that it says "used tonight" and does nothing until tomorrow (after 05:00) _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:774; TESTING.md:976)_
- [ ] OK on a card goes to the channel (or its page, when it has not started) _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:774; TESTING.md:976)_
- [ ] "I have N minutes" has five choices (15, 25, 45, 60, 90); OK on one selects it, the sidebar label follows, and the three rows change _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:777; TESTING.md:976)_
- [ ] Nothing in the three rows runs over the minutes, except a dimmed tile that says how many minutes over (at most 10) _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:777; TESTING.md:976)_
- [ ] Earlier today lists finished programmes from your lineup or usual channels that the provider still has, films and followed first; OK opens a page with Start from the beginning _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:779; TESTING.md:976)_
- [ ] Earlier today explains itself when the provider keeps no catch-up _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:779; TESTING.md:976)_
- [ ] On a programme's page "Follow ..." adds it; the Following section then lists the channels that have it next, soonest first, and a lineup channel before others _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:780; TESTING.md:976)_
- [ ] A followed thing that is not in the guide is shown dimmed with "Not in the guide yet"; "Stop following" on a page removes it _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:780; TESTING.md:976)_
- [ ] Everything in these sections works with arrows, OK and Back, and the mouse _(from Live TV: Decide for me (Nov 13); Classic wall section replaced by Stage equivalent; TESTING.md:772; TESTING.md:976)_
- [ ] Live TV's sidebar has "Starting soon" under Films, with a count; it opens three titled groups: Within 15 minutes, 15 to 30 minutes, 30 to 60 minutes _(from Live TV: Starting soon (Nov 13); Stage's Starting soon replaces the classic group; TESTING.md:775-776)_
- [ ] Every tile is something that has not started yet, shows "in N min" at the top and its start and end below; nothing already on is there _(from Live TV: Starting soon (Nov 13); Stage's Starting soon replaces the classic group; TESTING.md:775-776)_
- [ ] With Your 40 on, only the lineup's channels appear; with it off, any channel with a guide can _(from Live TV: Starting soon (Nov 13); Stage's Starting soon replaces the classic group; TESTING.md:775-776)_
- [ ] OK on a tile opens its page with "Remind me when it starts" and "Switch to it at HH:MM" above "Go to the channel" _(from Live TV: Starting soon (Nov 13); Remind/Switch now on stage hold-OK menu; TESTING.md:981,776)_
- [ ] After Remind me, the same page offers "Cancel the reminder" instead; cancelling brings the two choices back _(from Live TV: Starting soon (Nov 13); Reminder flow re-done on stages; TESTING.md:981)_
- [ ] While a channel is playing, the same text shows as a pill on the player instead _(from Live TV: Starting soon (Nov 13); Player HUD question covered by reminder card check; TESTING.md:835)_
- [ ] "Switch to it" puts the channel on by itself at the start, from the Live TV tab and while something else is playing, and the card says "Switching to ..." _(from Live TV: Starting soon (Nov 13); Switch while playing re-check ticked; TESTING.md:776)_
- [ ] Live TV opens on "Your 40", a numbered list: the channels you watch most and starred first, then channels from what the triage kept; the numbers run 1, 2, 3 from the top _(from Live TV: Your 40 (Nov 13); Stage Your 40 grid checks; TESTING.md:782,794)_
- [ ] Right from a channel's star reaches a "..." button; OK opens a card with Move up / Move down / Take out of Your 40 / Never again (no Move up on number 1, no Move down on the last) _(from Live TV: Your 40 (Nov 13); Hold OK move/take out/Never again on Stage; TESTING.md:782)_
- [ ] Settings > Live TV > "Bring back channels thrown out" shows them again; they are not back in the lineup _(from Live TV: Your 40 (Nov 13); Bring back checked in Overnight weeding; TESTING.md:764)_
- [ ] A channel with several copies (FHD, HD, SD) is one row in the lineup and plays the next copy when one fails _(from Live TV: Your 40 (Nov 13); Merged copies checked in its own section; TESTING.md:473,477)_
- [ ] Back and Escape close the "..." card; the mouse works too (click the "...", click an action) _(from Live TV: Your 40 (Nov 13); Menu handling redone (solid menus); TESTING.md:978)_
- [ ] After Done the sidebar has only the kept categories, All channels counts only those, and with On Now on the wall only draws from them _(from Live TV: Triage (Nov 13); Re-asked in languages triage; On Now wall archived; TESTING.md:882; TESTING.md:1372)_
- [ ] Typing in the search box under All channels still finds a channel the triage left out, and it plays _(from Live TV: Triage (Nov 13); Same check repeated in later triage section, also tested; TESTING.md:882; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/iptv/IptvTriageScreenTest.kt:36)_
- [ ] Start over: the "Earlier on <channel>" lines on the page play that finished programme _(from Live TV: On Now (Nov 13); Same catch-up path as 469; TESTING.md:469)_
- [ ] Phone remote after the connection limit: the phone still pairs, reconnects after the screen was off, and a second phone can connect at the same time (the PC now refuses more than 16 open connections and gives a new one 30 s to pair) _(from Saving settings (hardening, Nov 10); Phone remote pairing proven by later ticked phone checks; TESTING.md:1021)_
- [ ] Phone remote: pairing still works after the update (scan the QR or enter the address and PIN), and it reconnects the next day without asking again _(from Profiles and the phone app (Nov 10); Phone pairing proven by later ticked phone checks; TESTING.md:1021)_
- [ ] With the switch on, Nuvio opens on "How shall we choose tonight?" instead of the Home rows; with it off, Home is as before _(from Tonight picker (phases 0 and 1, Nov 10); Same as later open-on-Tonight check; TESTING.md:550)_
- [ ] "Just browse everything" goes to the normal Home rows; pressing Home again brings the picker back _(from Tonight picker (phases 0 and 1, Nov 10); Later rule: stays closed until button pressed; TESTING.md:550)_
- [ ] OK on a card plays it (a film from where you left it, a show's next episode); Down opens its page instead _(from Tonight picker (phases 0 and 1, Nov 10); Ticked re-check covers play and Down = details; TESTING.md:605)_
- [ ] Back on the launcher closes Tonight (Back inside a mode still steps back first) _(from Tonight picker: the What to watch button and a way out (Nov 10 evening); Ticked Back re-check covers launcher Back; TESTING.md:525)_
- [ ] The tiles' rounded corners are smooth, not stair-stepped, on every tile (with and without a picture) _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Visual polish covered by 559 look-over; TESTING.md:559)_
- [ ] Three Questions: the background is a colour wash; hovering an answer glows it in its colour (amber left, teal right) and shifts the wash toward what that answer would leave _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] Three Questions: the two answer boxes mirror each other: "◀ LEFT" top left and "RIGHT ▶" top right, the left box's answer right-aligned and the right box's left-aligned; "Exciting" fits in its box _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] Three Cards: the cards sit higher, the chosen card glows in its poster's colour (no accent border) and the background takes its colours _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] Coin Toss: the poster and its panel are centred as one block, the poster glows, the background takes its colours, and the buttons (with Back) are in the strip below _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] Three Cards: the chosen card's glow hugs its rounded corners, with no faint square line round the poster at the corners _(from Tonight picker: the modes redesigned (Nov 12); Later Three Cards glow fix covers it; TESTING.md:584)_
- [ ] Knockout: the bracket's posters have no glow; the pair in play has a thin edge in its own colour instead, and neighbouring posters never overlap _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] Three Cards: moving from one card to the next, the old card's bloom fades all round, with no green or blue arcs left at its corners _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] Knockout: the heading and its line sit where Three Cards' do, the two posters and "vs" are centred on the screen at the same height as Three Cards' cards, the buttons sit straight under them, and the bracket fills the left without touching the posters _(from Tonight picker: the modes redesigned (Nov 12); Visual polish; fold into one Tonight look-over; TESTING.md:559)_
- [ ] The launcher's Knockout and Coin Toss tiles are no longer "coming soon" and open their modes _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); All modes built; ticked re-check played them; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModels.kt:59; TESTING.md:605)_
- [ ] Coin Toss: one title with its poster, name and "ends 23:06" line, and a ring counting down from 10; doing nothing plays it _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Ticked re-check played Coin Toss winner; TESTING.md:605)_
- [ ] The winner shows with a five-second ring and then plays; OK plays at once, Back reopens the final _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Ticked re-check: Knockout winner plays; TESTING.md:605)_
- [ ] When a trailer ends the next channel starts by itself; a title with no trailer says so briefly and is skipped _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Ticked re-check: Flick plays trailers again; TESTING.md:613)_
- [ ] Knockout: Down plays a 20-second taste of the left title, Down again (or the end) the right one, then back to the posters; Left/Right still keep one while tasting; Back stops the tastes _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Trailer key handling in modes covered by 618; TESTING.md:618)_
- [ ] Three Cards: holding OK on a card plays its trailer in place of the cards; a quick OK still plays the title; Back returns to the cards _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Trailer key handling in modes covered by 618; TESTING.md:618)_
- [ ] Up/Down move through the rows (six at a time; the list moves, rows never resize); Left/Right move bedtime and the bars and order update; OK plays the row _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Six-row limit replaced by fill-the-page check; TESTING.md:576)_
- [ ] OK plays it; Left once asks "again to let it go", Left again removes it from the pile and from Discover's suggestions (Not interested) _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Same as later Pile check; TESTING.md:590)_
- [ ] OK plays the title under the lens; clicking a small tile moves the lens to it, clicking the one under the lens plays it _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Ticked re-check: The Map plays; TESTING.md:605)_
- [ ] With Brakes on, the switch's text shows a week line ("0 min watching, 0 channel changes, 0 programmes seen to the end"); after an evening of watching it counts up _(from Live TV: Brakes (Nov 13); Week counts now shown on the strip; later check covers it; TESTING.md:855)_
- [ ] On a channel, press channel up five times quickly: a glass card "That's a lot of flicking" appears over the video with Keep flicking and Turn Live TV off; arrows and Enter pick, Escape dismisses _(from Live TV: Brakes (Nov 13); Zap card re-checked with three answers in Brakes finished; TESTING.md:850)_
- [ ] Stay on one programme for 15 minutes or more: at its end a card shows its title with Stop here (focused) and One more; Stop here leaves the player, One more carries on _(from Live TV: Brakes (Nov 13); End card after 15 min re-checked in Brakes finished; TESTING.md:852)_
- [ ] Flicking past channels quickly never shows the end card _(from Live TV: Brakes (Nov 13); Flicking past and no end card covered later; TESTING.md:853)_
- [ ] Every stage has the centred heading, the strip, and either two equal side panels round a centre or three equal columns; nothing changes size as you move or as the guide loads _(from Live TV: Stage (Nov 14); Layout stability re-checked in Stage v2 and polish; TESTING.md:787)_
- [ ] Three things: three cards the same size, films with a backdrop, others with the channel logo; OK plays one that is on, tunes in for one that starts soon; Deal again works once a night _(from Live TV: Stage (Nov 14); Three things cards re-checked in Stage v2 and polish; TESTING.md:788)_
- [ ] I have N minutes: the dial changes the three columns; nothing runs over except dimmed rows that say how far _(from Live TV: Stage (Nov 14); I have N minutes re-checked in Stage v2; TESTING.md:792)_
- [ ] Just ask: type "something funny, half an hour" (or use the mic): one answer with artwork, why this on the right, Not that for the next; the line is kept under Asked before _(from Live TV: Stage (Nov 14); Stage Just ask re-checked later (v2, AI, polish); TESTING.md:795)_
- [ ] Your 40: the numbered grid with a progress bar per channel; OK plays; type 1 2 to go to 12; hold OK for move / take out / Never again; Redo the triage opens the questions _(from Live TV: Stage (Nov 14); Your 40 re-checked in Stage v2 and polish; TESTING.md:794)_
- [ ] Three things: each card has a picture (film backdrop, series art or the channel logo) with LIVE / STARTS / FILM marks, chips (genre, year, length, episode), three lines of description, why it was picked and a button _(from Live TV: Stage v2 (Nov 14); Three things card content re-checked in polish; TESTING.md:966)_
- [ ] Switch now goes to the channel straight away; Not now (or leaving it 20 seconds) just closes it _(from Live TV: Reminder card (Nov 14); Banner answers re-checked later; 20s timeout is a constant; TESTING.md:909; IptvReminderEngine.kt:66)_
- [ ] Favourites now lists the starred channels with what is on and a progress bar; the last channel watched sits above them as Carry on; OK plays, hold OK unstars _(from Live TV: the front door (Nov 15); Hold-OK unstar changed by polish; menu has Unstar; TESTING.md:980)_
- [ ] Nuvio starts and the Live TV stages, the music home, the Stage, the album and artist pages look as they did before the merge _(from Phone remote: pointer (upstream merge, Nov 15); Later merge sanity check covers it; TESTING.md:1056)_
- [ ] (must) Nuvio starts; the music home, Stage, album and artist pages, the Live TV stages and the phone remote work as before _(from Upstream merge (Nov 21); Same sanity check, later merge; TESTING.md:1056)_
- [ ] (must) With Shelf home on, the Shelves overlay (Up on the first row) lists Home's rows in the same order as the classic home's rows (custom row names kept, hidden rows missing) _(from Shelf home (Nov 26); Shelves overlay redesigned to four columns; TESTING.md:1117)_
- [ ] (must) Re-check after the second fix: the arrow keys, D-pad and controller move between the shelf names, into the cards (Left), back (Right) and up to the slash menu, in every view _(from Shelf home (Nov 26); Fan-art re-check replaces it; TESTING.md:1081)_
- [ ] The mouse wheel over the cards scrolls them sideways _(from Shelf home (Nov 26); Fan-art mouse check covers wheel; TESTING.md:1132)_
- [ ] A shelf's chosen view is still there after restarting Nuvio; "Use the default" puts it back; each profile keeps its own choices _(from Shelf home (Nov 26); Per-row view kept after restart; TESTING.md:1122)_
- [ ] Long-pressing a Continue watching card on the shelf home opens the same menu as on the classic home _(from Shelf home (Nov 26); Long-press menu now right-click; hold OK is Info; TESTING.md:1132)_
- [ ] Menu on a built shelf shows "Edit this shelf" under the views; edits stick, Delete removes it, and both survive a restart and stay per profile _(from Shelf home (Nov 26); Edit this shelf in fan-art View as; TESTING.md:1121)_
- [ ] The focused title shows big as "Name / YEAR / 2H 9M" with accent slashes, a letter-spaced line of genres, IMDb and rating, "starts now, ends 9:30 PM" (12-hour clock if set in Tonight), and two lines of description; the cards do not jump as it changes _(from Shelf home (Nov 26); Fan-art title block check; TESTING.md:1112)_
- [ ] On Continue watching it reads "Show / S4 E1 / 1H 16M LEFT", the episode title, and "finish by 8:41 PM" _(from Shelf home (Nov 26); Continue watching lines re-specified; TESTING.md:1190)_
- [ ] The backdrop cross-fades as focus moves between cards and shelves _(from Shelf home (Nov 26); Cross-fade covered by fan-art check; TESTING.md:1112)_
- [ ] Selecting a poster opens its details; a Continue watching card resumes as on the classic home; a folder card opens the folder _(from Shelf home (Nov 26); OK plays/resumes/opens folder re-checked; TESTING.md:1116)_
- [ ] (must) No panel anywhere: the focused title's fan-art fills the screen, darkened only on the left and along the bottom; the words sit lower left, the clock top right, "HOME / ROW NAME" top left _(from Shelf home, fan-art first (Nov 26, night); Base fan-art layout already reviewed from screenshots; look fixes re-cover band and layout; TESTING.md:1182,1184)_
- [ ] Shelves: arrows move between and within the columns; OK on a row clears the screen back to that row; Back closes it; Up from a column reaches the tabs, Left/Right switch tab, OK on Library opens the Library _(from Shelf home, fan-art first (Nov 26, night); Shelves navigation exercised by 1117 and 1133 tab/top-bar checks; TESTING.md:1117,1133)_
- [ ] (must) V in Browse switches the row between Posters and Logos, with a short "View this row as Logos" message; the choice is kept per row after a restart (on the shelf home V no longer opens Live TV, as Nick chose) _(from Shelf home, fan-art first (Nov 26, night); Nick already uses Logos on Continue watching; toggle and codec tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfPresentationRulesTest.kt:24,61; TESTING.md:1182,1290)_
- [ ] Logos: the title's clearlogo stands in for its name in big, facts and end time below it, and a row of logos along the bottom, the focused one bright with a white bar under it; a title with no logo shows its name in heavy capitals in the same place _(from Shelf home, fan-art first (Nov 26, night); Logos look re-checked by look-fix lines 1185-1195; TESTING.md:1185,1195)_
- [ ] (must) I, or holding OK, opens Info: the row drops away and the full story, director, scores, cast and Play / Trailer / More like this / Add to list rise in its place; Back (or I) returns to the same card _(from Shelf home, fan-art first (Nov 26, night); Opening Info is exercised by Info on film and show checks; TESTING.md:1143,1166)_
- [ ] Info: Play on a film starts it (resuming where you left off); on a show it opens the show's page (GUESS: a show needs an episode picked) _(from Shelf home, fan-art first (Nov 26, night); Show half redesigned: Info on a show now plays episodes; TESTING.md:1166-1167)_
- [ ] At rest on the Shelf home the app's top bar is fully gone, not faint; it shows only when the mouse is at the top or the keyboard goes up to it _(from Shelf home, look fixes (Nov 27); Top bar visibility exercised by the top-bar focus check; TESTING.md:1133)_
- [ ] After a build that changes how a screen looks, the reel shows that screen going from before to after with the change ringed in red, and its compare picture on the Screens page shows the two side by side _(from Screen changelog (Nov 28); Same CI reel output as 1199; TESTING.md:1199)_
- [ ] Screens that did not change are listed under "The same" and are not in the reel _(from Screen changelog (Nov 28); Same CI reel output as 1199; TESTING.md:1199)_
- [ ] With Settings > Lights > Follow the home's art on, the bulbs take the channel's colour while you move along the Live TV row _(from Shelf home, Live TV hero (Nov 28); Lights-follow-art core check covers bulbs on the home; TESTING.md:1146)_
- [ ] Write it with AI off (or no AI provider): the cast are introduced as their names are first said ("Played by ..."), and the pre-show's facts, if it had some, are spread through the film _(from Watch-along (Nov 28); Offline facts fix in code; re-check 1229 below; composeApp/src/commonMain/kotlin/com/nuvio/app/features/watchalong/WatchAlongRepository.kt:83,97; TESTING.md:1229)_
- [ ] (must) With the Gemini key set in Settings > Music, a film you have not watched before gets its notes from Gemini: nuvio.log has "WatchAlong: <title>: asking Gemini for a track" then "Gemini gave N moments" _(from Watch-along (Nov 28); Gemini path re-checked after timeout/503 fix; TESTING.md:1235)_
- [ ] The hall runs smoothly (no stutter in the dust and haze) at 4K on the TV _(from The Auditorium (Nov 28); Smoothness seen as part of the core opening check; TESTING.md:1258)_
- [ ] (must) Play a film: once the pre-show (or The Auditorium) is done and the film plays, nuvio.log has one "FilmHooks sent NUVIO1 START" line _(from Film hooks (Nov 28); START proved end-to-end by Switchboard dimming check; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookTimelineTest.kt:20; TESTING.md:1284)_
- [ ] (must) With The Auditorium on: one HALL_DIM line as the hall's lights go down, and one HALL_UP line as they come up at the closing _(from Film hooks (Nov 28); HALL edges tested; end-to-end in hall dimming check; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookHallEdgeTest.kt:33,43; TESTING.md:1285)_

### Upstream Nuvio's own features (49)

- [ ] Subtitles carry over to the next episode: play an episode with your preferred subtitle on, let it go to the next one (or start the next from the list), and the same subtitle comes on by itself _(from Film player (from upstream, Nov 11); Subtitle carry-over to next episode is upstream's film player change; TESTING.md:646)_
- [ ] Typing in the top bar's Search (films and shows): the panel under the box swaps the recent searches for predictions, recent searches that match first (clock icon), then TMDB titles (film icon), with the typed part in bold _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] Enter with nothing highlighted searches exactly what was typed _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] Down/Up walk the predictions and put each one in the box; Up from the top one gives back what was typed; Enter runs the one shown _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] Tab puts the top prediction in the box without searching; Tab again moves to the next and wraps round; Tab never jumps to Discover from the search box _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] Mouse: hovering a prediction lights it; clicking runs it; "Clear history" shows only under the recent searches (empty box) _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] Escape hides the panel first (and gives back the typed text if you were walking it); a second Escape leaves the search _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] The same panel works on the Music tab (music note, YouTube Music completions), YouTube tab (YouTube autocomplete) and Live TV (channel names) _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] The search box no longer has the Discover (compass) button; Tab outside search still opens Discover _(from Top bar search predictions (from upstream, Nov 11); Top bar search predictions came from upstream; TESTING.md:690)_
- [ ] Seek bar (Stage, dock, mini player): a drag or click lands where you let go, also after the song has changed a few times _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search waits for Enter, like the films and shows search: typing shows predictions only, the Library stays until Enter; a voice search or a genre chip on the Stage still searches straight away; clearing the box goes back to the Library _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero (TV Mode / Adaptive): more results have a description, each its own: an artist shows their story (saved artist's, else TheAudioDB, else Wikipedia); an album or single its own (TheAudioDB, else its Wikipedia page); a song or video the song's own; none of them falls back to the artist's story _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero: an artist result shows their name logo in the logo slot like a film's (when one exists); songs and albums keep artwork with the name under it _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] TV Mode hero on Home: the logo and description sit a little higher and the description's last lines are no longer hidden under the first shelf row _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Album page: with a white or very bright cover, the left side stays dark enough that the left panel and its text read clearly _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Settings > Music > Word-by-word lyrics: descriptions read "the song's title" with no backslashes (also the Gemini and Last.fm key descriptions) _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Settings > Playback: the custom shader paths and custom mpv options hints show "e.g." and each example on its own line _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] The P2P consent text (first P2P stream) shows its paragraphs and bullet points on separate lines _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] French and the other languages: no stray backslash before apostrophes or quotes _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Settings > Music > Music facts: the daily token limit is a dropdown (50k to 600k), like the app's other choices _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search in TV Mode: the logo and description sit clearly higher above the shelf, and a long description shows up to about nine lines before it starts scrolling _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] TV Mode hero on Home is back where it was (the column a little lower, short synopses no longer look stranded); music search keeps its higher column _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, songs: several songs by one artist each get a different artist photo behind them (when the artist has more than one); a song with no artist photo gets a gradient of its cover's colours, not a small picture blown up _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, albums and singles: a large cover (1000 px or more) stands whole and uncropped at the right of the hero, full height, its left edge fading into a gradient of its own colours behind the text; a smaller cover gives the gradient alone _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, albums: when TheAudioDB has disc art, the disc peeks out to the right of the cover _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, facts line under the genres: a song shows e.g. "2013 · 128 BPM · No. 3 of CHVRCHES's most played · Explicit"; an album e.g. "20 Sep 2013 · Virgin · 12 tracks · 49 min · ★ 8.4"; a live or remix result is not given the studio version's facts _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, videos: the picture beside the name is the video's own large thumbnail _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search: browse quickly through many results; descriptions, facts and photos keep filling in (no stretch where everything comes back empty); people-panel photos may fill in a little later when browsing fast _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, album gradients: brighter than before, still dark enough for the text _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search hero, disc: shows for more than the first result: albums with "(Deluxe)" style titles, and songs (their album's disc), when TheAudioDB or fanart.tv has disc art _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search guesses what you want: "Eminem" puts Artists first; "Eminem without me" puts Songs first with that song leading the row; "Eminem encore" puts Albums first with Encore leading; an ordinary search keeps the usual Songs, Albums, EPs, Singles, Artists, YouTube order _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] "Against the current gravity": the Gravity (The Acoustic Sessions Volume II) record shows in the EPs row (YouTube Music calls it a single) and EPs come first, ahead of the song Gravity; a release YouTube Music calls a single but your library (saved artist) knows as an EP is always in EPs _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] When an EP and a song (or single) share the search's title, EPs come first; an album of that name still beats them _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search rows put well-known artists ahead of near-unknown uploads among equally good matches: "love is dead" shows CHVRCHES' album before Gofun's (7 fans); rows don't reshuffle after they appear (they may take up to about 1.5 s longer to show) _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Music search: move quickly off an album before its details load, then come back: it fills in (description, genres, facts) instead of staying with the plain cover and no words (Kerli's Love Is Dead in "love is dead" was one) _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Artwork that was half grey (Momento's Love Is Dead (Extended Mix) and the other song tiles in "love is dead") shows whole after its next load, in the row and in the hero; posters and other artwork across the app are no longer kept when a download is cut short _(from Music search rows, seek bar and strings (from upstream, Nov 12); Upstream music search/strings; fork shows it only with New music home off; TESTING.md:701)_
- [ ] Nuvio Remote: the tag in the pad's corner (or More) goes Touchpad, D-pad, Pointer and back, and the choice is remembered _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: turning and tilting the phone moves the Windows cursor on the TV; it holds still while a finger is on the screen and does not drift when the phone is still _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: a tap clicks where the cursor is (a poster opens, a button presses) _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: dragging up or down scrolls a page; left or right scrolls a poster row sideways _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: hold until it buzzes and lift = right-click (Live TV's programme menu opens); hold and turn the phone = drag _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: two fingers = Back _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: Centre puts the cursor in the middle of the TV; Slow / Normal / Fast changes the speed and is remembered _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Pointer: the Remote tab stays the pointer while a film, music, the source list, What to watch or Live TV is on the TV _(from Phone remote: pointer (upstream merge, Nov 15); Phone pointer came from upstream merge; TESTING.md:985)_
- [ ] Nuvio Remote still updates itself only through its own card (Install / Later) and More > Device > Update: no second "Update available" banner _(from Phone remote: pointer (upstream merge, Nov 15); Updater banner check from upstream pointer merge; TESTING.md:985)_
- [ ] Music dock: click a button in the open dock with the mouse, then move the pointer away: the dock folds back (it no longer stays pinned open) _(from Upstream merge (Nov 23); Upstream merge behaviour change; TESTING.md:1054)_
- [ ] Music dock with the keyboard or a pad: reaching the dock opens it and puts focus on its play button, and it stays open while focus is inside _(from Upstream merge (Nov 23); Upstream merge behaviour change; TESTING.md:1054)_
- [ ] After using the mouse, the player's B key moves focus to the dock and opens it with a focus ring (it used to look like it did nothing) _(from Upstream merge (Nov 23); Upstream merge behaviour change; TESTING.md:1054)_
- [ ] Live TV with Stage on: opening the tab waits on Stage's background instead of flashing the plain channel page first _(from Upstream merge (Nov 23); Upstream merge behaviour change; TESTING.md:1054)_

### Covered by code and tests (375)

- [ ] If it does not wake within about 90 s, the remote says so _(from Phone remote: wake the PC (phase 7); Timeout message implemented plainly; remote-android/.../RemoteViewModel.kt:852)_
- [ ] Demo TV: More › Demo TV › Sleep drops the phone; Wake brings it back after a few seconds _(from Phone remote: wake the PC (phase 7); Demo sleep/wake covered by unit test; remote-android/app/src/test/.../DemoTvTest.kt:241)_
- [ ] A film's sheet: Mark as watched / unwatched, Add to or Remove from library, Choose a source on the TV, Add to a playlist, Not interested, Details on the TV (plus Start from the beginning when it is half-watched, Add to all libraries with Trakt or another library connected, and Start a rewatch with Simkl rewatches on and the film watched) _(from Phone remote: long-press menus on the Watch tab (Nov 11); Film sheet rows built in titleMenu, sheet tested; composeApp/src/desktopMain/.../remote/PhoneRemoteActions.kt:168; PhoneRemoteMenuTest.kt:48)_
- [ ] Mark as watched on a show's poster marks every released episode (the TV's toast says how many); Mark as unwatched clears them _(from Phone remote: long-press menus on the Watch tab (Nov 11); Show-wide toggle handled in toggleWatched/toggleEpisodes; PhoneRemoteActions.kt:374,408)_
- [ ] Remove from library takes the poster off the phone's list and the TV's Library; Add to library on a search result adds it _(from Phone remote: long-press menus on the Watch tab (Nov 11); toggleLibrary simple add/remove; PhoneRemoteActions.kt:438)_
- [ ] Start from the beginning plays it from 0:00 on the TV; Choose a source opens the TV's source list (and the phone's Sources cards) _(from Phone remote: long-press menus on the Watch tab (Nov 11); FromStart/ChooseSource modes routed via play(); PhoneRemoteActions.kt:357-359,456)_
- [ ] In a show's season list, holding an episode: Mark as watched, Mark earlier episodes as watched, Mark Season N as watched, Choose a source, Recap the story so far (with AI recaps on), Add episode / Add Season N to a playlist; the episode list ticks over without closing the show sheet _(from Phone remote: long-press menus on the Watch tab (Nov 11); Episode menu and earlier/season marking implemented; PhoneRemoteActions.kt:229,408; DemoTvTest.kt:258)_
- [ ] Holding a season tag (shows with more than one season): Mark Season N as watched, Mark earlier seasons as watched, Recap before Season N, Add Season N to a playlist, Details _(from Phone remote: long-press menus on the Watch tab (Nov 11); Season menu implemented; PhoneRemoteActions.kt:268)_
- [ ] Add to a playlist opens a picker on the phone with the TV's playlists and New playlist; adding says "Added ... to <playlist>" and the TV's playlist has it. A whole show from its poster offers Every season or one season first _(from Phone remote: long-press menus on the Watch tab (Nov 11); Playlist picker lines tested both sides; PhoneRemoteMenuTest.kt:78; MenuLinesTest.kt:54; DemoTvTest.kt:283)_
- [ ] Recap shows "Writing the recap…" then the recap text on the phone (scrolls if long); with recaps off it says so _(from Phone remote: long-press menus on the Watch tab (Nov 11); Recap line tested; recapReady gate; PhoneRemoteActions.kt:138,360; PhoneRemoteMenuTest.kt:94)_
- [ ] Not interested on a poster: the title no longer appears in Discover on the TV _(from Phone remote: long-press menus on the Watch tab (Nov 11); Not interested maps to existing Discover action; PhoneRemoteActions.kt:340)_
- [ ] Demo TV: holding a poster, card, episode or season opens the sheet; marking an episode watched ticks it; the playlist picker and the pretend recap appear _(from Phone remote: long-press menus on the Watch tab (Nov 11); Demo menus covered by unit tests; DemoTvTest.kt:258,283)_
- [ ] Artists and albums already in your library carry a LIBRARY tag, and are not listed twice _(from Phone remote: music search with YouTube Music (Nov 15); LIBRARY tag and dedupe tested; DemoTvTest.kt:296; PhoneRemoteMusicSearchTest.kt:9)_
- [ ] A library artist opens its page on the phone; an artist not in the library opens a sheet with Radio on the TV, which plays their radio _(from Phone remote: music search with YouTube Music (Nov 15); Artist radio via searchedArtistRadio; PhoneRemoteLibrary.kt searchedArtistRadio)_
- [ ] With an older Nuvio on the PC: after about 20 s it says the PC didn't answer, and the library matches still show _(from Phone remote: music search with YouTube Music (Nov 15); Empty/failed answer handled and tested; remote-android/.../MusicResultsLineTest.kt:31)_
- [ ] Demo TV: a music search shows the demo albums with LIBRARY tags plus one "(Live)" album without; a song plays _(from Phone remote: music search with YouTube Music (Nov 15); Demo music search unit-tested; DemoTvTest.kt:296)_
- [ ] More › Device shows an Update key and, under it, "Build N" (the build installed); Update checks at once and says "up to date" _(from Phone remote: updates itself (Nov 15); Update key and Build N line simple; remote-android/.../AppUpdater.kt:326,342,353)_
- [ ] Later hides the card until a newer build; More › Install still installs it _(from Phone remote: updates itself (Nov 15); Later dismisses per build; AppUpdater.kt:146-149; AppUpdaterTest.kt:20)_
- [ ] Without a token, Share N opens the share sheet with the answers as TESTING.md lines under their headings; pasted into a Claude chat, Claude can record them _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Share text grouping unit-tested; remote-android/.../ChecksTest.kt:119)_
- [ ] A wrong or expired token says so in plain words, and the answers stay on the phone _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); 401/403 mapped to plain messages; remote-android/.../ChecksStore.kt:108-109)_
- [ ] Answering a check under Must test ticks it in its own area too, and Save writes it to its own line in TESTING.md, tag kept _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Must answers go to own line, tested; ChecksTest.kt:134)_
- [ ] Nothing from the "Archived (not testing)" part at the bottom of TESTING.md is asked, and the open count at the top no longer counts it _(from Phone remote: Checks, TESTING.md on the phone (Nov 16); Archived heading skipped, tested on real file; Checks.kt:57; ChecksTest.kt:177)_
- [ ] With a token that can't read Spyder-s-Brain (or none), the Forge card says the token needs Contents: Read on Spyder-s-Brain and the checks still show; after adding the repo to the token on GitHub, Refresh shows the report _(from Phone remote: the Forge tab (Nov 28); 403 maps to NO_ACCESS message; remote-android/.../ForgeStore.kt:44-45)_
- [ ] "Building" lists the features the Forge is part way through ("Film hooks for Switchboard · Phase 4 of 5 shipped") _(from Phone remote: the Forge tab (Nov 28); Plans parsing unit-tested; remote-android/.../ForgeTest.kt:29)_
- [ ] With the offline MusicBrainz copy installed, a niche tag the hand list lacks (try "vaportrap", "witch house") still gets a card; without the copy it does not _(from Music home and search; Offline tag lookup unit-tested; composeApp/src/commonTest/.../GenreQueryTest.kt:57)_
- [ ] Govee: Add a Govee light by address (its IP from the router) adds it ticked, and it flashes, when Find can't reach it from the PC's 5 GHz network _(from Beat lights (Nov 22); Add by address picks light, unit-tested; BeatLightsTest.kt:180)_
- [ ] Govee: a light left unticked (the Sync Box's for Movie) is not touched _(from Beat lights (Nov 22); Unpicked lights are let go; BeatLightsEngine.desktop.kt:221)_
- [ ] Seeking ahead or back in a song: no burst of flashes, and it carries on in time from the new place _(from Beat lights (Nov 22); Seek fires nothing, unit-tested; BeatLights.kt:106,251; BeatLightsTest.kt:93)_
- [ ] Flash on Beat one: one flash per bar, on beat one (try a song where the Stage's Beat Grid has the bar line right) _(from Beat lights (Nov 22); Beat one follows bar line, tested; BeatLightsTest.kt:51)_
- [ ] Quit Nuvio with a reminder set and start it again before the time: the reminder still fires _(from Live TV: Starting soon (Nov 13); Reminders stored in IptvSettings; due logic tested; IptvDepartureTest.kt:64,83; IptvRepository.kt reminders)_
- [ ] Start Nuvio after a reminder's time has passed by more than ten minutes: nothing fires _(from Live TV: Starting soon (Nov 13); Stale reminder rule unit-tested; composeApp/src/commonTest/.../IptvDepartureTest.kt:75)_
- [ ] Leave and come back (or restart Nuvio): the lineup and its numbers are exactly as they were, nothing reshuffles itself _(from Live TV: Your 40 (Nov 13); Lineup stored list, numbers follow list, tested; IptvLineupTest.kt:45)_
- [ ] Move up and Move down swap the channel's number and the highlight stays on it _(from Live TV: Your 40 (Nov 13); Move swaps numbers, tested; IptvLineupTest.kt:45)_
- [ ] "Take out of Your 40" removes it from the lineup only: it is still in All channels and its category _(from Live TV: Your 40 (Nov 13); Take out only from lineup, tested; IptvLineupScreenTest.kt:30)_
- [ ] On a channel in All channels or a category, the "..." offers "Add to Your 40" (not when the lineup is full at 40), and the channel gets the next number at the end _(from Live TV: Your 40 (Nov 13); Full lineup takes no more, tested; IptvLineupTest.kt:65)_
- [ ] "Never again" removes the channel from the lineup, the favourites, the On Now wall and every list; typing its name in the search box still finds it _(from Live TV: Your 40 (Nov 13); Never again hides by any copy, tested; IptvLineupTest.kt:29; IptvLineupScreenTest.kt:30)_
- [ ] With Your 40 off, Live TV looks and numbers channels as before _(from Live TV: Your 40 (Nov 13); lineupOn off by default, branches gated; IptvRepository.kt lineupOn)_
- [ ] The Triage button opens "Which countries do you watch?": a grid of countries with flags and channel counts, biggest first, "No country marked" last, between two equal side panels (So far, What is left) _(from Live TV: Triage (Nov 13); Country grid biggest first, no-country last; drawn by CI; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTriageTest.kt:47; /tmp/nuvio-screens/iptv-triage-countries.png)_
- [ ] Ticking countries moves the big number on the right ("1,280 of 12,014 channels") and the list on the left; Next is dimmed until one is ticked _(from Live TV: Triage (Nov 13); Count and narrowing tested; picture shows What is left panel; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/iptv/IptvTriageScreenTest.kt:36; /tmp/nuvio-screens/iptv-triage-countries.png)_
- [ ] The second question lists only kinds your countries have, with sensible ones already ticked (not adult, shopping, religious, radio or 24/7 loops), and the count on the right follows _(from Live TV: Triage (Nov 13); Kinds counted in chosen countries; now question 3 after languages; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTriageTest.kt:54; /tmp/nuvio-screens/iptv-triage-kinds.png)_
- [ ] "Your first ten" offers channels from what is left, the ones you watch most first; ticking stars them (ten at most) and they are in Favourites afterwards _(from Live TV: Triage (Nov 13); First ten ordering unit-tested; picture drawn; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTriageTest.kt:71; /tmp/nuvio-screens/iptv-triage-first-ten.png)_
- [ ] Favourites and Recently watched still show channels from countries or kinds you left out _(from Live TV: Triage (Nov 13); Triage never hides favourites or recents by design; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvTriage.kt:9)_
- [ ] The Triage button is lit while a triage is in force; opening it again starts from your answers, and "Show everything" brings every category back _(from Live TV: Triage (Nov 13); Reopen from answers drawn by CI after-screen; /tmp/nuvio-screens/iptv-triage-after.png)_
- [ ] Start over: left running to the end, the recording carries on into the live channel instead of stopping or starting again _(from Live TV: On Now (Nov 13); Recording then joins live is unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvMergedPlaybackTest.kt:50)_
- [ ] Start over: on a channel without catch-up the page says it can only be joined live and has no Start from the beginning _(from Live TV: On Now (Nov 13); Picture shows join-live-only message; tested; /tmp/nuvio-screens/iptv-on-now-film.png; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvMergedPlaybackTest.kt:75)_
- [ ] All channels and the categories: a channel your playlist lists several times (FHD / HD / SD / backup) is one row marked like "FHD · 4 sources"; +1 channels and 4K copies are still their own rows _(from Live TV: On Now (Nov 13); Copy merging and quality labels unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvChannelMergeTest.kt:13)_
- [ ] Starring a merged row stars it once (Favourites shows one row); unstarring removes it _(from Live TV: On Now (Nov 13); Merged row stars once; screen test covers rows; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/iptv/IptvOnNowScreenTest.kt:46)_
- [ ] After a normal day of use, nothing about settings, library, play history or music facts has reset on its own; if something has, say which (a zero-length store now falls back to its `.bak`, and the log says "is empty; recovering") _(from Saving settings (hardening, Nov 10); Empty store falls back to .bak and logs; composeApp/src/desktopMain/kotlin/com/nuvio/app/core/storage/DesktopStorage.kt:866)_
- [ ] Artist page, Essentials: an artist whose YouTube Music list is short (Gang Starr had 5) now shows up to 10 songs; the extra ones come after YouTube Music's own, are real songs you can play, and Play Essentials plays them too _(from Artist page and Previously on (Nov 10); Essentials fill after YouTube Music's own, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/music/library/ArtistEssentialsTest.kt:193)_
- [ ] Artist page, Essentials: an artist with a full list of 10 looks and plays exactly as before _(from Artist page and Previously on (Nov 10); Full list untouched by fill; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/music/library/ArtistEssentialsTest.kt:193)_
- [ ] Previously on: pick up a half-watched episode you left a few hours ago: no cards, it just resumes (with "Only after a break" off, every resume gets the cards) _(from Artist page and Previously on (Nov 10); Break gate returns null when too recent; composeApp/src/commonMain/kotlin/com/nuvio/app/features/preroll/PreviouslyOnGate.kt:69)_
- [ ] Re-check: the heading reads "8 studio albums · ... · 1992–2025" and the right panel's tile says "Studio albums 8" (reissues, deluxe editions, best-ofs and live albums no longer count) _(from Artist page and Previously on (Nov 10); Studio album counting unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/music/library/ArtistStoryTest.kt:130)_
- [ ] Re-check: COMEBACK reads "Back 7 years after Rock Dust Light Star (2010)" _(from Artist page and Previously on (Nov 10); Comeback names what it came back from; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/music/library/ArtistStoryTest.kt:139)_
- [ ] Re-check: LATEST is never a release with no cover that plays nowhere (Jamiroquai's 2025 single is gone; Automaton is the last point) _(from Artist page and Previously on (Nov 10); Latest needs cover or playable; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/music/library/ArtistStoryTest.kt:146)_
- [ ] Artist page, Story tab: nothing moves or resizes between artists (every row the same height, the record slot the same width, long titles cut); an artist with almost no dated releases says so instead of showing an empty panel _(from Artist page and Previously on (Nov 10); Nothing dated gives no story; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/music/library/ArtistStoryTest.kt:94)_
- [ ] Hide a whole group's entries (Categories > untick them): its heading goes too and no gap is left _(from Settings sidebar groups (Nov 24); Hidden group leaves no gap; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/settings/DesktopSettingsGroupHeadingsTest.kt:30)_
- [ ] Long-press and drag one entry into another group: the headings disappear; drag it back and they return _(from Settings sidebar groups (Nov 24); Split group drops headings; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/settings/DesktopSettingsGroupHeadingsTest.kt:25)_
- [ ] If the sidebar was reordered before this build, it keeps that order (no headings until each group is back together) _(from Settings sidebar groups (Nov 24); Old order kept, headings only when whole; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/settings/DesktopSettingsGroupHeadingsTest.kt:20)_
- [ ] Search "subtitle size", "outline", "blur" and "vertical offset": each result opens Player settings at the Subtitle rendering section _(from Settings search; Search rows have page and section; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRowsTest.kt:17; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRows.kt:89)_
- [ ] Search "failover", "player ui scale", "controls layout", "seek bar handle": each lands on its section of Player or Streams settings _(from Settings search; Failover and player rows indexed; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearch.kt:1654)_
- [ ] Search "tvdb", "hero artwork", "proxy address", "links to prepare", "minimum score": each opens the right page at the right section _(from Settings search; TVDB and fork rows indexed with sections; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRows.kt:119)_
- [ ] Search "music addon link", "daily allowance", "export facts", "dim to", "theme song volume": each opens its page at the right section _(from Settings search; Fork rows indexed with page and section; composeApp/src/commonTest/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRowsTest.kt:17)_
- [ ] Search "mpv options", "low vram", "audio passthrough", "close to notification area": each opens its page (desktop only) _(from Settings search; Desktop rows indexed (mpv, passthrough); composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRows.kt:78)_
- [ ] Typing "Tonight" or "bedtime" in the Settings search finds the Tonight picker rows and opens Random Play at that section (also listed first in the Random Play page's sidebar) _(from Tonight picker (phases 0 and 1, Nov 10); Tonight and bedtime search rows exist; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRows.kt:106)_
- [ ] The tile used last time has "LAST TIME" on it and is selected when the launcher opens _(from Tonight picker (phases 0 and 1, Nov 10); LAST TIME label on last-used tile; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightScreen.kt:846)_
- [ ] Up from the tiles reaches the bedtime chip; Left/Right on it move bedtime by 15 minutes, and the Bedtime slider in Settings matches _(from Tonight picker (phases 0 and 1, Nov 10); Bedtime moves by quarter hours in settings store; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightSettings.kt:88)_
- [ ] The two questions after it differ from one night to the next, and a question is never one where every title would give the same answer _(from Tonight picker (phases 0 and 1, Nov 10); Questions vary by night, non-splitting skipped; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightQuestionsAndDealTest.kt:42)_
- [ ] The "214 → 41 titles left" count and the SO FAR chips follow the answers _(from Tonight picker (phases 0 and 1, Nov 10); Answer filtering tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightQuestionsAndDealTest.kt:35)_
- [ ] After the questions, three cards: SAFE (something you're watching or have seen), NEW TO YOU, WILDCARD; never the same title twice _(from Tonight picker (phases 0 and 1, Nov 10); Three distinct cards in slot order; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightQuestionsAndDealTest.kt:58)_
- [ ] Each card shows the right poster and a sensible line under it (year, length, "ends 23:06" for films; "Next: S2 E4 · 30 min eps · 3 before bed" for shows) _(from Tonight picker (phases 0 and 1, Nov 10); Episode line and labels tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightQuestionsAndDealTest.kt:73)_
- [ ] No film that would end well after bedtime is dealt (with bedtime still at least 20 minutes away) _(from Tonight picker (phases 0 and 1, Nov 10); Film must end by bedtime; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightRulesTest.kt:62)_
- [ ] Reshuffle deals three different titles once; after that it says "No reshuffles left tonight" until tomorrow evening _(from Tonight picker (phases 0 and 1, Nov 10); One reshuffle per night, label switches; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightScreen.kt:199)_
- [ ] Three Cards straight from the launcher deals from everything that fits before bed _(from Tonight picker (phases 0 and 1, Nov 10); Deal from pool fitting bedtime; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightQuestionsAndDealTest.kt:89)_
- [ ] Titles marked "Not interested" in Discover never appear _(from Tonight picker (phases 0 and 1, Nov 10); Pool filters Not interested; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightPool.kt:162)_
- [ ] A mouse works too: hovering a tile or card selects it, clicking plays or opens _(from Tonight picker (phases 0 and 1, Nov 10); Hover selection wired on tiles and cards; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModesScreen.kt:121)_
- [ ] The button can be moved in Settings > Appearance > Navigation order ("What to watch") _(from Tonight picker: the What to watch button and a way out (Nov 10 evening); Navigation order lists What to watch; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/NavigationOrderDialog.kt)_
- [ ] Each of the eight launcher tiles shows a film or show backdrop, no icons, with the mode's name, its line and an arrow at the bottom left and LAST TIME at the top left; the eight backdrops are all different titles _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Distinct backdrops per tile; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightTileArtTest.kt:20)_
- [ ] The backdrops fit the mode: The Pile shows something in your library you have never started, Ends By something that ends before bed _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Pile tile shows something from the pile; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightTileArtTest.kt:35)_
- [ ] The chosen tile glows all round (no bright border) in its own backdrop's colour: a green backdrop glows green; the glow fades as you move between tiles and lies over the gaps, not under the next tile _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Glow colour from backdrop; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightTileArtTest.kt:41)_
- [ ] Tonight fills the whole screen from the very top (no strip left empty for the top bar), and there is no ✕ on any Tonight screen _(from Tonight picker: the launcher redesign with backdrops (Nov 12); No X left; Back pill only; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightChrome.kt:77)_
- [ ] The header reads "How shall we choose tonight?" ("tonight?" tinted) over "A little inspiration goes a long way.", with the day and time above it _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Header text as described; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightScreen.kt:716)_
- [ ] Before the titles have loaded (first open after start) the tiles are plain glass and fill in with backdrops when they arrive _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Titles without backdrop never used; glass fallback; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightTileArtTest.kt:28)_
- [ ] Under the key hint is a thin separator, and "Just browse everything →" (a rounded pill) sits straight beneath it rather than at the foot of the screen; Down from the tiles reaches it and OK closes Tonight _(from Tonight picker: the launcher redesign with backdrops (Nov 12); Browse-everything pill present; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightScreen.kt:743)_
- [ ] Knockout: the bracket on the left is small posters, eight down the first column, then four, two and the winner; the pair in play glows, losers fade back, unplayed slots are empty glass _(from Tonight picker: the modes redesigned (Nov 12); Bracket columns keep width; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightCoinTossAndKnockoutTest.kt:95)_
- [ ] Knockout: the background mixes the two posters' colours; hovering a poster glows it; Undo last pick and Taste each work from the buttons _(from Tonight picker: the modes redesigned (Nov 12); Undo last pick and Taste buttons present; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModesScreen.kt:564)_
- [ ] Ends By: the rows fill the page down to the buttons (more than six on a big screen), the mouse wheel moves up and down the list, and the last hour label and BED are never cut off at the right _(from Tonight picker: the modes redesigned (Nov 12); Ends By axis past bedtime tested; wheel steps helper; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightEndsByAndPileTest.kt:56)_
- [ ] Ends By: the chosen row glows in its title's colour and the background takes its colours; Bed earlier / Bed later / Play it buttons work _(from Tonight picker: the modes redesigned (Nov 12); Bed earlier/later buttons present; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightEndsByPileScreen.kt:270)_
- [ ] The Pile: a centred 3 x 3 grid of posters, each with its name and how long it has waited underneath; arrows and the wheel move (a row at a time with the wheel); the chosen poster glows and the background takes its colours _(from Tonight picker: the modes redesigned (Nov 12); 3 x 3 grid with wait under each; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightEndsByPileScreen.kt:408)_
- [ ] Three Cards: SAFE / NEW TO YOU / WILD CARD are headings above each poster (brighter on the chosen one), not printed on the picture; the row of cards and the buttons below do not move _(from Tonight picker: the modes redesigned (Nov 12); Slot labels as headings; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightDeal.kt:104)_
- [ ] Three Cards: the button under the cards reads "Detail page" (Coin Toss's hint says "▼ opens the detail page") _(from Tonight picker: the modes redesigned (Nov 12); Detail page label and hint text; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightScreen.kt:1208; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModesScreen.kt:304)_
- [ ] Settings > Random Play > Tonight picker: "Cards pick from the top" slides from 1 to 20 (5 to start); at 1 the same three cards come up every visit, at 15 or more they change from night to night _(from Tonight picker: the modes redesigned (Nov 12); Range 1..20, default 5; pick-from tested; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightSettings.kt:33; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightPickFromAndDiscoverTest.kt:17)_
- [ ] Settings > Random Play > Tonight picker: turning on "Add Top picks for you", "Add Because you watched" and "Add More like your favourites" brings those Discover titles into Three Cards (a New to you card can say "Because you watched ..." or "A top pick for you"); all three are off to start _(from Tonight picker: the modes redesigned (Nov 12); Discover reason lines tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightPickFromAndDiscoverTest.kt:32)_
- [ ] With a Discover source on, Channel Flick shows the Discover reason ("BECAUSE YOU WATCHED ...") over those titles; Settings search finds the new rows by "top picks" and "pick from" _(from Tonight picker: the modes redesigned (Nov 12); Flick origin shows Discover reason; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightFlick.kt:29)_
- [ ] The Pile: a small panel at the top right shows the chosen title's wait, name, length and genres; Down from the bottom row reaches Back / Finally watch it / Let it go, and Let it go needs pressing twice _(from Tonight picker: the modes redesigned (Nov 12); Pile buttons and double-press let go; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightEndsByPileScreen.kt:454)_
- [ ] Left tosses again with a new title and a fresh countdown; a vetoed title never comes back that evening _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Toss never repeats a veto; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightCoinTossAndKnockoutTest.kt:45)_
- [ ] The "What your no's said" panel lists the last three vetoes with a reason ("too long", "too heavy"...) and a lean ("leaning shorter and lighter"), and the next tosses follow it _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Veto reasons and lean tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightCoinTossAndKnockoutTest.kt:32)_
- [ ] Knockout: eight titles (fewer only if fewer fit before bed) in a bracket on the left; two at a time in the middle, with the pair highlighted in the bracket _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Bracket of eight, power of two; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightCoinTossAndKnockoutTest.kt:105)_
- [ ] Left or Right keeps one; losers are struck through; three rounds, the last called "THE FINAL" _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Three rounds and THE FINAL label; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightCoinTossAndKnockoutTest.kt:66; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModesScreen.kt:495)_
- [ ] Back undoes the last pick (Back with nothing picked goes to the launcher) _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Undo steps back one match; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightCoinTossAndKnockoutTest.kt:86)_
- [ ] Clicking a poster with the mouse keeps it in Knockout _(from Tonight picker: Coin Toss and Knockout (phase 2, Nov 10); Click/hover wired on Knockout posters; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightModesScreen.kt:121)_
- [ ] Under the frame: where the title comes from (FROM YOUR LIBRARY, TRENDING THIS WEEK, YOU'RE ON S2 E4), its name and "ends 23:06"; the frame and the lines under it never move _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Origin line tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightFlickTest.kt:37)_
- [ ] Right flicks to the next channel; the three UP NEXT pictures in the top corner match what comes next _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Up next cards from channel order; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightFlickScreen.kt:101)_
- [ ] Left says "won't come up again" and the title is gone from Tonight and from Discover's rows (it is in Not interested) _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Left marks not interested with note; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightFlickScreen.kt:80)_
- [ ] Up saves the title to your library ("saved for later") and moves on; OK plays the title _(from Tonight picker: Channel Flick and trailer tastes (phase 3, Nov 10); Up saves for later with note; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightFlickScreen.kt:88)_
- [ ] Ends By opens on "It's 21:10. Bed at 23:30." with hour marks, a white NOW line and a BED line _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Bed at label and axis tested; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightEndsByPileScreen.kt:113; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightEndsByAndPileTest.kt:56)_
- [ ] Films are bars from now ending in "ends 22:52"; shows are a block per episode that fits ("3 eps · 22:40") with one faded block past bed _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Film/episode blocks tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightEndsByAndPileTest.kt:21)_
- [ ] Rows that fit come first (the one that fills the evening best on top); ones that run past bedtime are faded at the bottom _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Past-bedtime rows sink; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightEndsByAndPileTest.kt:10)_
- [ ] With nothing on the pile it says so instead of showing an empty panel _(from Tonight picker: Ends By and The Pile (phase 4, Nov 10); Empty pile says so; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightEndsByPileScreen.kt:420)_
- [ ] The Map tile opens a field with no rows: LIGHT left, HEAVY right, SOMETHING NEW top, COMFORT bottom, and a ring (the lens) _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Map field layout; placement tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightMapTest.kt:9)_
- [ ] The lens starts over the kind of thing you keep; the arrows move it; titles near it grow and show their posters, the rest stay small and dim _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Lens starts on what you keep; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightMapTest.kt:53)_
- [ ] The side panel shows the title nearest the lens (picture, name, "ends 23:06", "Light, and new to you", up to two nearby titles) and its lines never move _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Nearest title under lens tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightMapTest.kt:46)_
- [ ] Light things (comedies, family) sit left and heavy ones (war, drama) right; things you're watching sit low, trending ones you've never seen high _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Light left, new high; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightMapTest.kt:9)_
- [ ] The bedtime chip at the top says "Ends before 23:30" and nothing on the field runs past it _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Ends before chip and bedtime filter; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightMapScreen.kt:144)_
- [ ] Settings > Random Play > Tonight picker > "Let the AI refine The Map": turning it on asks for AI consent if not given yet _(from Tonight picker: The Map and the AI (phase 5, Nov 10); AI needs switch, key and consent; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightMapAi.kt:50)_
- [ ] With it on and The Map open, the panel's footer counts titles "placed with the AI's reading of their tone" and some tiles shift sideways; a dark comedy moves right of a family comedy _(from Tonight picker: The Map and the AI (phase 5, Nov 10); AI tone moves title; tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/tonight/TonightMapTest.kt:20)_
- [ ] With it off, nothing is sent to the AI (no "Tonight map" lines in the log) _(from Tonight picker: The Map and the AI (phase 5, Nov 10); Nothing asked unless switch on; composeApp/src/commonMain/kotlin/com/nuvio/app/features/tonight/TonightMapAi.kt:50)_
- [ ] Settings > Live TV has a "Live scores" section with "Live score pop-ups" off; Settings search finds it by typing "live score" _(from Live scores (Nov 11); Section, default-off switch and fork search row present; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearchForkRows.kt:105)_
- [ ] Turn it on, type "Man Utd" under "Add a favourite team": Manchester United is offered; Add puts it in the list with Remove _(from Live scores (Nov 11); Team search for Man Utd unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/livescores/LiveScoreRulesTest.kt:230)_
- [ ] "Follow: Football / Rugby / Fight nights" start empty; ticking Premier League and Six Nations keeps them after closing and reopening Nuvio _(from Live scores (Nov 11); Followed competitions saved to storage and reloaded; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreSettings.kt:85)_
- [ ] "Show a sample" shows the card for the chosen look, with the chime (favourites only by default) _(from Live scores (Nov 11); Show a sample goes through the real overlay, HUD and chime; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreEngine.kt:105)_
- [ ] Look: Corner card sits bottom right, Top ticker runs across the top, Big flash fills the centre for a favourite; none of them changes size with long names _(from Live scores (Nov 11); Fixed-size cards, one-line ellipsised text, three alignments; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreOverlay.kt:110)_
- [ ] A red card, a missed penalty and a VAR decision ("Goal ruled out") in a Man Utd match pop up _(from Live scores (Nov 11); Red cards, missed penalties and VAR diffing unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/livescores/LiveScoreRulesTest.kt:71)_
- [ ] A followed competition's match that is not a favourite pops up too, as the corner card (no big flash, no chime by default) _(from Live scores (Nov 11); Favourite flag decides big flash vs corner card; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreEngine.kt:312)_
- [ ] On the music stage and in menus the card shows and does not move anything on screen _(from Live scores (Nov 11); Overlay is a root-level layer that takes no input or space; composeApp/src/commonMain/kotlin/com/nuvio/app/App.kt:5474)_
- [ ] Rugby: a followed match's tries, penalty goals and yellow or red cards pop up; conversions do not pop on their own _(from Live scores (Nov 11); Rugby tries, points and cards unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/livescores/LiveScoreRulesTest.kt:104)_
- [ ] Fight nights (UFC, boxing): a card when the night starts and one with the main event's result _(from Live scores (Nov 11); Fight night start and result unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/livescores/LiveScoreRulesTest.kt:124)_
- [ ] "Pop up for": unticking a group (for example Red cards) stops those cards _(from Live scores (Nov 11); Events filtered by ticked groups; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreEngine.kt:316)_
- [ ] Phone remote: with "Notify the phone remote" on and the app connected, a Man Utd goal arrives as a notification ("GOAL · Man United 1 – 0 …"); the next event replaces it rather than stacking. On Android 13+ the app asked to allow notifications on first start _(from Live scores (Nov 11); Per-match notification id replaces; permission asked on Android 13+; remote-android/app/src/main/java/com/spydermahn/nuvioremote/ScoreNotifications.kt:51)_
- [ ] The Status row says what is being watched ("Watching 1 live match", "No followed matches today") _(from Live scores (Nov 11); Status strings built directly from live count; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreEngine.kt:195)_
- [ ] Optional: with an API-Football key saved, nothing changes while ESPN works (nuvio.log tag LiveScores shows no api-sports calls) _(from Live scores (Nov 11); API-Football used only after three ESPN failures; composeApp/src/commonMain/kotlin/com/nuvio/app/features/livescores/LiveScoreEngine.kt:37)_
- [ ] Turning the switch off stops all three (no node.exe or redis-server.exe left) _(from AIOStreams and AIOMetadata inside Nuvio (Nov 11); Switch off runs stopAll and sets Off, killing descendants; composeApp/src/desktopMain/kotlin/com/nuvio/app/features/localaddons/LocalAddonServers.desktop.kt:84)_
- [ ] Keep flicking: the card goes and does not come back that night, however much you flick _(from Live TV: Brakes (Nov 13); Brake offered once per night, unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvBrakesTest.kt:29)_
- [ ] Turn Live TV off leaves the player _(from Live TV: Brakes (Nov 13); Turn Live TV off maps to TurnOff answer; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvBrakes.kt:43)_
- [ ] With Brakes off none of this appears and the week line is not shown as counting _(from Live TV: Brakes (Nov 13); Engine returns early when Brakes off; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvBrakeEngine.kt:45)_
- [ ] The log of the night (Windows build log) shows no flood: one channel at a time, a few seconds apart _(from Live TV: Overnight weeding (Nov 13); Channels opened one at a time with 4 s pause; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvWeedEngine.kt:79)_
- [ ] A channel you know is dead (change its stream in the provider, or add a broken test channel to the lineup) is still in Your 40 after one and two nights, and gone after the third; "Now marked dead" counts it _(from Live TV: Overnight weeding (Nov 13); Three bad nights rule unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvWeedTest.kt:19)_
- [ ] "Bring back channels thrown out" returns it _(from Live TV: Overnight weeding (Nov 13); Bring back button present in settings; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/IptvSettingsPage.kt:368)_
- [ ] Starting a channel in the night stops the weeding until the next quiet check _(from Live TV: Overnight weeding (Nov 13); Active playback ends the night's weeding; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvWeedEngine.kt:77)_
- [ ] With the switch off nothing is opened at night _(from Live TV: Overnight weeding (Nov 13); Tick returns when switch is off; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvWeedEngine.kt:42)_
- [ ] Up from the top of a stage goes to the strip; left and right there change stage as you go; down comes back; Back goes to the strip _(from Live TV: Stage (Nov 14); Highlight leaving upward to the strip unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvStageTest.kt:65)_
- [ ] All channels (end of the strip, OK) opens the classic Live TV; its "Stages" sidebar item brings the stages back _(from Live TV: Stage (Nov 14); Stages sidebar item added when Stage on; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvScreen.kt:386)_
- [ ] Following: type a name in the box and press Enter to follow it; Follow on a suggestion; hold OK on a followed one to stop; one on now plays, one later sets a reminder _(from Live TV: Stage (Nov 14); Enter follows typed text; hold OK unfollows; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:851)_
- [ ] The whole stage glows softly in the colours of the highlighted programme's picture, and the glow fades over as the highlight moves; nothing moves or changes size _(from Live TV: Stage v2 (Nov 14); Ambient picture crossfades over 700 ms; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:2773)_
- [ ] No 24/7 loop channel (SpongeBob, American Pie, Luke Wilson), radio or Teleshopping appears in Three things, Starting soon, minutes, Tonight or Just ask unless it is on Your 40; the stages say how many were hidden _(from Live TV: Stage v2 (Nov 14); Filler channels kept out of picks unless on Your 40; tested; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:240)_
- [ ] Titles show without "- S02E01" and without ᴺᵉʷ / ᴸⁱᵛᵉ; those show as badges instead _(from Live TV: Stage v2 (Nov 14); Title cleaning of episode numbers and marks unit-tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvGuideTextTest.kt:11)_
- [ ] Starting soon, Earlier today: the right panel shows a picture, marks, a description and what comes on after _(from Live TV: Stage v2 (Nov 14); What follows on the channel computed for the panel; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:611)_
- [ ] I have N minutes: rows have pictures; things on now have LIVE and a progress line _(from Live TV: Stage v2 (Nov 14); Minutes rows have thumbs, LIVE badge and progress; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:2171)_
- [ ] Tonight, opened in the morning: plans from 18:00, the ribbon shows the evening up to bedtime, Starts chips (Now, 18:00, 20:00) change it, and something that runs past bed is shown dimmed as left for another night _(from Live TV: Stage v2 (Nov 14); Starts chips Now/18:00/20:00 defined; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:379)_
- [ ] Your 40: the band at the top shows the highlighted channel's programme with its picture and what is next; tiles show the logo, what is on and progress; placeholder logos ("Content not viewable") are replaced by the channel name _(from Live TV: Stage v2 (Nov 14); Placeholder provider logos treated as no logo; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageArt.kt:56)_
- [ ] Just ask: the three example lines under the answer fill in the question; the answer card shows the picture, marks and description _(from Live TV: Stage v2 (Nov 14); Example lines fill the question on OK; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:1050)_
- [ ] Tapping a stage chip changes the stage on the TV; changing it on the TV changes it on the phone _(from Live TV: stages on the phone remote (Nov 14); Stage chip taps parsed and routed to TV; tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/remote/PhoneRemoteLiveTvTest.kt:33)_
- [ ] Three things: tapping a card does what OK does (watch, or tune in at its start); Deal again works once a night _(from Live TV: stages on the phone remote (Nov 14); Card tap is an Item action handled like OK; Deal again once a night in code; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:1657)_
- [ ] I have N minutes: the minute chips change the board; Tonight: Approve and start / Not tonight work from the phone _(from Live TV: stages on the phone remote (Nov 14); Same Item tap routing as other phone buttons; composeApp/src/commonMain/kotlin/com/nuvio/app/features/remote/RemoteLiveTv.kt:53)_
- [ ] Your 40: tapping a channel plays it; Following: Remind me on something not yet on sets the reminder _(from Live TV: stages on the phone remote (Nov 14); Same Item tap routing as other phone buttons; composeApp/src/commonMain/kotlin/com/nuvio/app/features/remote/RemoteLiveTv.kt:53)_
- [ ] The header tag swaps to the pad and back; All channels opens the classic list and the mirror goes away _(from Live TV: stages on the phone remote (Nov 14); All action parsed; mirror cleared when stage leaves; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/remote/PhoneRemoteLiveTvTest.kt:36)_
- [ ] Leaving Live TV (or starting something) puts the phone back on its usual screens _(from Live TV: stages on the phone remote (Nov 14); clear() nulls the published stage, phone falls back; composeApp/src/commonMain/kotlin/com/nuvio/app/features/remote/RemoteLiveTv.kt:81)_
- [ ] It starts playing by itself, with no source list, even with Settings' auto-play set to choose manually _(from Live TV: From the start, on demand (Nov 14); StreamAutoPlayOverride armed before play, skips source list; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvOnDemandPlay.kt:79)_
- [ ] Friends (S3 E22 in the description, not the guide's episode field) plays S3 E22 from the start instead of opening the series page _(from Live TV: From the start, on demand (Nov 14); Numbers from description unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvOnDemandTest.kt:64)_
- [ ] An episode with no numbers but a description starting with its title ("The One With ...") finds and plays that episode _(from Live TV: From the start, on demand (Nov 14); Episode found by name in description unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvOnDemandTest.kt:74)_
- [ ] An episode with S/E numbers in the guide plays that episode from the start; one without opens the series' page _(from Live TV: From the start, on demand (Nov 14); Numbered episode plays, else series page; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvOnDemandTest.kt:45)_
- [ ] A programme TMDB doesn't know says so and offers only Join live; news, sport and Live-marked programmes join live straight away _(from Live TV: From the start, on demand (Nov 14); Live-only kinds not offered; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvOnDemandTest.kt:17)_
- [ ] Up/Down, OK and Back work on the choice; tapping a card on the phone mirror opens the same choice on the TV _(from Live TV: From the start, on demand (Nov 14); Up/Down/Enter handling on the choice is simple key code; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:1215)_
- [ ] The classic channel list, Your 40 and the guide: picking a channel whose programme is well under way opens the same page; a channel with news, sport or nothing worth it just plays _(from Live TV: From the start, on demand (Nov 14); Same offer rules for channel list, Your 40, guide; worth-offering unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvOnDemandTest.kt:17)_
- [ ] "news, ten minutes" answers with a news programme on now (Live: dip in), even when the guide has no categories _(from Live TV: Just ask finds more (Nov 14); News without categories fits ten minutes; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvEveningTest.kt:131)_
- [ ] "the football" answers with sport, a football match first when there is one _(from Live TV: Just ask finds more (Nov 14); The football prefers football; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvEveningTest.kt:139)_
- [ ] Asking for more time than anything fits ("a film, 15 minutes") gives the closest and says "Nothing fits 15 minutes, so this is the closest" _(from Live TV: Just ask finds more (Nov 14); Closest answer with message unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvEveningTest.kt:124)_
- [ ] When truly nothing fits, Why this shows what it looked for _(from Live TV: Just ask finds more (Nov 14); Nothing fits says so; unit tested and shown in Why this; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvEveningTest.kt:117)_
- [ ] At the start: nothing happens until it starts, then Nuvio switches to the channel _(from Live TV: Reminder card (Nov 14); At the start turns into an auto-switch reminder; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvReminderEngine.kt:122)_
- [ ] With Brakes on, a programme reached through Switch now or At the start gets the end card _(from Live TV: Reminder card (Nov 14); Only chosen programmes get end card; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvBrakesTest.kt:88)_
- [ ] Turning the switch on without having agreed before shows the AI privacy dialog; agreeing turns on only this switch _(from Live TV: Just ask with your AI (Nov 14); Consent dialog shown when key set and not agreed; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/IptvSettingsPage.kt:285)_
- [ ] Not that steps through the AI's picks (up to three), then on to the rules' answers _(from Live TV: Just ask with your AI (Nov 14); AI picks first then rules; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvAskAiTest.kt:50)_
- [ ] With no key (or the switch off) Just ask answers by the rules as before; if the AI fails, it says so and shows the rules' answer _(from Live TV: Just ask with your AI (Nov 14); Failure note and rules fallback in code; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:2563)_
- [ ] Nothing on the Ask stage moves or changes size while the AI is asked _(from Live TV: Just ask with your AI (Nov 14); Buttons keep place via alpha; note is inline; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:2551)_
- [ ] With Stage off, the zap card still has two answers _(from Live TV: Brakes finished (Nov 14); Pick answer only with stage on; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvBrakesTest.kt:74)_
- [ ] A programme picked on a stage (or switched to by a reminder, or tuned in to before it was 10 minutes in) and watched 15 minutes: the end card shows as it ends _(from Live TV: Brakes finished (Nov 14); Chosen programme end card rule unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvBrakesTest.kt:88)_
- [ ] Landing on something half-way through while flicking and staying: no end card at its end _(from Live TV: Brakes finished (Nov 14); Not-chosen programme gets no end card; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvBrakesTest.kt:88)_
- [ ] Approve Tonight's running order and watch it through: as the last slot ends the card says "That's tonight" with Stop here focused _(from Live TV: Brakes finished (Nov 14); That's tonight card with Stop here focused; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvBrakeEngine.kt:80)_
- [ ] Your week is on the strip of stages (only with Brakes on): tonight's numbers on the left, seven equal bars (tonight highlighted) with changes under each, the week's totals with changes an hour on the right; nothing moves or changes size _(from Live TV: Brakes finished (Nov 14); Week of seven nights with labels unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvBrakesTest.kt:98)_
- [ ] After watching the same programme a few times, mostly to the end, Three things' SAFE card says "You finished 4 of the last 5" (or similar) before "Your usual at this hour" _(from Live TV: smarter picks (Nov 14); Safe card leans on finishes; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTasteTest.kt:109)_
- [ ] Following: a programme you watched 3 or more times in three weeks (and do not follow) is listed under "You keep watching" with how often you saw it, at its next airing _(from Live TV: smarter picks (Nov 14); You keep watching rule unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTasteTest.kt:90)_
- [ ] Just ask: a programme you usually finish comes first and says "you usually finish it"; its reasons include "You usually finish it" _(from Live TV: smarter picks (Nov 14); Just ask usually-finish reason unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTasteTest.kt:123)_
- [ ] Where the guide marks a new episode it is picked above an episode you have already seen; Tonight and Earlier today favour programmes with a picture and a description _(from Live TV: smarter picks (Nov 14); New episodes and picture/words preference unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTasteTest.kt:76)_
- [ ] Settings > Live TV > Forget what I watched clears it (the row says how many programmes it learned from, and goes away after) _(from Live TV: smarter picks (Nov 14); Forget row with count calls forgetWatched; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/IptvSettingsPage.kt:359)_
- [ ] An episode of a show: the lock screen shows the show's poster; the next episode does not make it flicker _(from Phone remote: poster wallpaper (Nov 14); Same URL not refetched; 20s grace stops flicker between episodes; remote-android/app/src/main/java/com/spydermahn/nuvioremote/NowPlayingService.kt:265)_
- [ ] Music on the TV: the lock screen shows the album cover; a new album changes it _(from Phone remote: poster wallpaper (Nov 14); Album cover layout unit tested; new URL triggers new picture; remote-android/app/src/test/java/com/spydermahn/nuvioremote/WallpaperRulesTest.kt:22)_
- [ ] Pausing keeps the poster _(from Phone remote: poster wallpaper (Nov 14); Paused still non-null playing; restore only on idle; remote-android/app/src/main/java/com/spydermahn/nuvioremote/NowPlayingService.kt:266)_
- [ ] My picture: pick a photo; about 20 seconds after stopping playback on the TV, that photo is back on the lock screen _(from Phone remote: poster wallpaper (Nov 14); WALLPAPER_BACK_MS 20s then restore chosen picture; remote-android/app/src/main/java/com/spydermahn/nuvioremote/NowPlayingService.kt:441)_
- [ ] Without My picture: after stopping, the lock screen goes back to matching the home screen _(from Phone remote: poster wallpaper (Nov 14); restore puts normal picture back after idle; remote-android/app/src/main/java/com/spydermahn/nuvioremote/PosterWallpaper.kt:79)_
- [ ] Turning Poster off while something plays puts the normal picture back straight away _(from Phone remote: poster wallpaper (Nov 14); Switch off calls restore immediately; remote-android/app/src/main/java/com/spydermahn/nuvioremote/WallpaperSection.kt:61)_
- [ ] Redo the triage: countries written out ("Germany | TV", "Costa Rica | TV", "Czech | TV") have their own tiles, not "No country marked" _(from Live TV: triage languages and countries (Nov 15); Written-out countries parsed; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvRegionsTest.kt:22)_
- [ ] A second question asks about languages; with United Kingdom and United States ticked only English starts ticked _(from Live TV: triage languages and countries (Nov 15); Language detection by name/category/country; simple rules; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvLanguages.kt:73)_
- [ ] With English only: Univision, Telemundo and ESPN Deportes are gone from the US categories, and an all-Spanish US category leaves the sidebar _(from Live TV: triage languages and countries (Nov 15); English-only US drops Spanish channels and category; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvLanguagesTest.kt:27)_
- [ ] The sidebar counts and All channels match what is left; search still finds a Spanish channel _(from Live TV: triage languages and countries (Nov 15); Follows from the same kept-category filter; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTriageTest.kt:62)_
- [ ] Three things never offers a channel from a country or language the triage left out (the Wildcard included) _(from Live TV: triage languages and countries (Nov 15); Picks drawn from triage-kept categories; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTriageTest.kt:62)_
- [ ] On Tonight, press Swap ten times or more: the running order keeps filling, never stopping half way _(from Live TV: Tonight never runs dry (Nov 15); Swapping never empties the order; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvEveningTest.kt:52)_
- [ ] A programme swapped out comes back only after the others are used up _(from Live TV: Tonight never runs dry (Nov 15); Oldest swap returns last; same unit test; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvEveningTest.kt:52)_
- [ ] After watching three matches of one team in six weeks (two to the end), Following shows "Follow <team>?" under Learned from what you watch _(from Live TV: learned teams (Nov 15); Offered once watched enough; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTeamsTest.kt:31)_
- [ ] OK follows it and the toast says it was added to Live Scores; the team is in Settings > Live scores favourites _(from Live TV: learned teams (Nov 15); Yes follows and adds Live Scores favourite; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:597)_
- [ ] Hold OK on it: it goes and is not offered again _(from Live TV: learned teams (Nov 15); A no is kept so it is not asked again; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvTeams.kt:10)_
- [ ] A team followed as "Manchester United" also finds "Man Utd v ..." listings _(from Live TV: learned teams (Nov 15); Every spelling of a followed team found; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvTeamsTest.kt:57)_
- [ ] Sport tiles show the competition and round on top, "Team v Team" as the title and both badges beside it _(from Live TV: sport badges and merged copies (Nov 15); Competition, round, sides parsed; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvSportArtTest.kt:13)_
- [ ] Premier League, rugby, NHL and NBA teams get badges; teams not found show their initials, never a wrong sport's badge _(from Live TV: sport badges and merged copies (Nov 15); ESPN lists keyed by sport, initials fallback; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvSportSources.kt:26)_
- [ ] A boxing live-score tile shows the fight night on top and the fighters' names (with photos where found) _(from Live TV: sport badges and merged copies (Nov 15); Fight night name split from fighters; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvSportArtTest.kt:46)_
- [ ] A match listed twice (once with "ᴸⁱᵛᵉ") is one tile, with "also on" when the other channel has another name _(from Live TV: sport badges and merged copies (Nov 15); Live-marked and plain copies merged with also-on; unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvSportArtTest.kt:54)_
- [ ] On the stages, a fixture with no picture shows the two badges instead of the channel logo _(from Live TV: sport badges and merged copies (Nov 15); Same sport art source used for stage cards; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvSportSources.kt:26)_
- [ ] A reminder comes as a solid banner at the top centre: picture, title, channel, a countdown and a filling bar; nothing shows through it _(from Live TV: reminder banner (Nov 15); Banner top centre on solid popover surface with picture and bar; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvReminderOverlay.kt:88)_
- [ ] Left, right and OK pick Switch now / At the start / Not now; Back is Not now _(from Live TV: reminder banner (Nov 15); Left/right/OK/Back key handling simple and clear; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvReminderOverlay.kt:110)_
- [ ] A reminder due while the triage questions are open waits and shows when they close _(from Live TV: reminder banner (Nov 15); Triage holds the card and shows it on release; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvReminderEngine.kt:33)_
- [ ] Map: blocks by kind; OK opens one into tiles with the highlighted one on the right; Back zooms out _(from Live TV: more views (Nov 15); Map grouping unit tested; now reached via Views chip; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvViewsTest.kt:27)_
- [ ] For you now: big tiles are what you would pick first; OK plays or tunes in _(from Live TV: more views (Nov 15); Mosaic likeliest-first unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvViewsTest.kt:34)_
- [ ] River: lanes by kind with the now line; left/right moves along a lane; OK on a later one sets a switching reminder _(from Live TV: more views (Nov 15); River lanes unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvViewsTest.kt:42)_
- [ ] Picture wall: tiles turn from art to real stills one by one ("waiting", then minutes); none are taken while a channel plays _(from Live TV: more views (Nov 15); Stills never taken while anything plays, stated in code; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStills.kt:26)_
- [ ] Tonight grid: darker cells where more starts; OK on a cell lists them on the right; OK on one plays or tunes in _(from Live TV: more views (Nov 15); Grid counts per half-hour unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvViewsTest.kt:51)_
- [ ] Dial: up/down flip one channel at a time with two peeking above and below; typing a number jumps there; OK plays _(from Live TV: more views (Nov 15); Dial numbering unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvViewsTest.kt:63)_
- [ ] The phone remote shows For you now, Dial and Picture wall as lists, and says the other three are on the TV _(from Live TV: more views (Nov 15); Map/River/Grid send 'This view is on the TV' to phone; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:1752)_
- [ ] Settings > Live TV has "Subtitles for films on live channels"; Settings search finds it _(from Live TV: subtitles for films on live channels (Nov 15); Switch exists and registered in settings search; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearch.kt:698)_
- [ ] Pick one: the HUD says "timed from the guide", and the lines are roughly right straight away _(from Live TV: subtitles for films on live channels (Nov 15); Guide offset placement unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveAudioSubtitleSyncTest.kt:18)_
- [ ] Pick one subtitle, then another a minute later: the second syncs within about half a minute (the speech already heard is kept), not after another few minutes _(from Live TV: subtitles for films on live channels (Nov 15); Heard speech kept for second subtitle; unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveAudioSubtitleSyncTest.kt:45)_
- [ ] On a channel with ads (Film4, ITV), tuned in well after the film started: it still syncs, even when the film is many minutes behind the guide (it used to give up past a minute) _(from Live TV: subtitles for films on live channels (Nov 15); Twelve minutes behind guide locks; unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveAudioSubtitleSyncTest.kt:53)_
- [ ] A film shown sped up (most UK film channels): still in time half an hour later _(from Live TV: subtitles for films on live channels (Nov 15); 25fps speed-up guesses unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveAudioSubtitleSyncTest.kt:24)_
- [ ] When the film ends and the next programme starts, the subtitle goes off; the next film offers its own _(from Live TV: subtitles for films on live channels (Nov 15); Programme change takes subtitle off; per-programme lookup; composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerScreenRuntimeIptv.kt:114)_
- [ ] News and sport offer no add-on subtitles; playback is never interrupted by the sync (no second connection) _(from Live TV: subtitles for films on live channels (Nov 15); News and sport not looked up; explicit checks; composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerScreenRuntimeIptv.kt:143)_
- [ ] Settings > Live TV has "Match live subtitles by their words" under the subtitles switch; Settings search finds it _(from Matching live subtitles by their words (Nov 15); Switch exists and registered in settings search; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearch.kt:704)_
- [ ] Nativity 3 (or another film with songs): the lines are in time, not thrown off by the singing _(from Matching live subtitles by their words (Nov 15); Matching by words, not speech energy; placement unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveWordMatchTest.kt:42)_
- [ ] On a channel with ads, after a break the lines are back in time within a couple of minutes _(from Matching live subtitles by their words (Nov 15); Disagreeing recent words start a new piece; unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveWordMatchTest.kt:69)_
- [ ] A subtitle for a different cut, or for another film, does not lock (stays "timed from the guide") _(from Matching live subtitles by their words (Nov 15); Words from another film place nothing; unit tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/player/audiosync/LiveWordMatchTest.kt:63)_
- [ ] The pick's line says why: you follow it, starts in N min, your usual at this hour (with its Your 40 number), or a film that began N min ago _(from Live TV: the front door (Nov 15); Why line built by tested rules; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:77)_
- [ ] Something else swaps the pick for the next one; the pick otherwise stays the same for 15 minutes, unless a followed match comes on _(from Live TV: the front door (Nov 15); Pick holds 15 min unless skipped, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:65)_
- [ ] A followed team playing live becomes the pick, and its score is on the right with the channel showing it; OK on the score plays that channel _(from Live TV: the front door (Nov 15); Followed match becomes pick, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:57)_
- [ ] Hide scores empties the scores box (it says hidden); Show scores brings them back, and the choice is kept after a restart _(from Live TV: the front door (Nov 15); Hide scores stored via setDoorHideScores setting; CLAUDE.md IptvRepository doorHideScores)_
- [ ] First run: on a playlist with no triage yet, Live TV opens on the triage questions; Done (or Back out of them) leads to the front door, and they don't come back by themselves until Nuvio is restarted _(from Live TV: the front door (Nov 15); Triage offered once per playlist per session, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:96)_
- [ ] Below the pick on the phone: Favourites now (Carry on first, then the starred channels, even ones with nothing on), Scores (a dot while live; tapping a match on a channel plays it) and Next up (tapping sets the switch at its start) _(from Live TV: the front door (Nov 15); Next up rules tested; phone list is plain rendering; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:87)_
- [ ] Hide scores on the phone empties the TV's scores box and the phone's Scores; Show scores brings both back _(from Live TV: the front door (Nov 15); Same doorHideScores setting as TV toggle; TESTING.md:954)_
- [ ] Home and Three things: the picture fills the card down to four lines of description, with no empty gap; cards stay the same size whatever the text _(from Live TV: polish after the first look (Nov 15); Weighted pictures, fixed-line ProgrammeWords in DoorPickCard/StageCard; CLAUDE.md polish: ProgrammeWords(fixed))_
- [ ] Earlier today shows at most two of one show (not a dozen Friends), so other things are in the list _(from Live TV: polish after the first look (Nov 15); EARLIER_PER_TITLE, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:142)_
- [ ] Tonight grid: a cell lists only what starts in that half-hour (no 15:00 starts under 18:00) _(from Live TV: polish after the first look (Nov 15); Grid counts only starts in half-hour, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvViewsTest.kt:51)_
- [ ] Your 40: "Copies merged" counts the merged copies, and "Unwatched" and the heading's "the other N" agree with the channel count _(from Live TV: polish after the first look (Nov 15); keptMerged counts on IptvStageModel; simple arithmetic; CLAUDE.md polish keptMerged)_
- [ ] No doubles: I have N minutes (one 5 Minutes, one Abby Hatcher), Following's Coming up (one Brit Cops), Home's favourites (one WSL match) _(from Live TV: polish after the first look (Nov 15); sameShowing de-dupe tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:151)_
- [ ] Scores on Home say the day for a match that is not today ("Kick-off tomorrow 12:30", "Kick-off Sat 15:00") and are no longer greyed out _(from Live TV: polish after the first look (Nov 15); scoreState(match, now) day wording; CLAUDE.md polish scoreState)_
- [ ] Follows typed in lower case show with capitals (Man Utd, Line Of Duty) _(from Live TV: polish after the first look (Nov 15); Capitalised follows, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:160)_
- [ ] Just ask: Watch and Not that are hidden until there is an answer, and nothing moves when they appear _(from Live TV: polish after the first look (Nov 15); Fixed layout rule; minor visual; CLAUDE.md polish)_
- [ ] The strip has one Views chip instead of six; OK on it opens a picker (Map, For you now, River, Picture wall, Tonight grid, Dial); on a view the chip says "Views · Map"; Back closes the picker _(from Live TV: polish after the first look (Nov 15); Single Views chip and picker in strip; composeApp/src/commonMain/kotlin/com/nuvio/app/features/iptv/IptvStageScreen.kt:757)_
- [ ] Settings > Live TV no longer has the six View switches _(from Live TV: polish after the first look (Nov 15); View switches removed from settings; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/IptvSettingsPage.kt:329)_
- [ ] All channels (the classic list) with Stage on: the sidebar has Stages, Your 40, Favourites, Recently watched, All channels and the categories, not On now / Sport / Films / Three things and the rest _(from Live TV: polish after the first look (Nov 15); Classic sidebar wall sections hidden with Stage on; CLAUDE.md polish IptvScreen.kt)_
- [ ] Settings > Live TV > Home country (United Kingdom): For you now and the picks put UK channels first, and US/Australian local news drops out of the big tiles; "From the triage" uses the triage's country when it kept one _(from Live TV: polish after the first look (Nov 15); Home country bonus tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/iptv/IptvFrontDoorTest.kt:129)_
- [ ] Menus over Live TV (Views, the programme menu, Your 40's channel menu, From the start) are solid cards in the middle of the screen over a dark backdrop, nothing shows through them, and the highlighted option is filled with the accent _(from Live TV: polish after the first look (Nov 15); Shared iptvDialog/IptvDialogScrim solid menus; picture iptv-lineup-menu.png)_
- [ ] Right-click with the mouse on any programme on the stages (rows, cards, view tiles) opens the same menu as holding OK; on a favourite on Home the menu has Unstar too (holding OK there no longer unstars straight away) _(from Live TV: polish after the first look (Nov 15); stageSecondary modifier on all stage items; CLAUDE.md polish IptvRightClick)_
- [ ] Settings still has the built-in AIOStreams and AIOMetadata, and the update check still looks at this fork's Nightly _(from Phone remote: pointer (upstream merge, Nov 15); Local addons and fork updater channel still present; CLAUDE.md built-in AIOStreams, windows-build.yml)_
- [ ] Settings > Lights out > Govee has no Movie DreamView rows, and loading the Govee devices still lists the lights _(from Lights out: Govee Movie DreamView (Nov 18); No DreamView code left in Kotlin sources; grep -i dreamview: only a comment in BeatLightsEngine.desktop.kt:199)_
- [ ] (must) Close and reopen Nuvio: the Govee lights stay as Switchboard left them (no DreamView starting by itself) _(from Lights out: Govee Movie DreamView (Nov 18); DreamView start code removed entirely; grep -i dreamview composeApp/src)_
- [ ] Each of Fit, Stretch, Zoom and Auto crop changes the picture on the TV, and the TV briefly shows its name _(from Phone remote: picture shape (Nov 21); Uses player resize modes; phone row and persistence ticked; TESTING.md:1012,1015)_
- [ ] Changing the shape from the TV's own Aspect ratio menu lights the matching chip on the phone within a second _(from Phone remote: picture shape (Nov 21); aspect published from resizeMode in STATE; composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerScreenRuntimeEffects.kt:993)_
- [ ] During music the Shape row is not shown _(from Phone remote: picture shape (Nov 21); Shape row only during film playback state; composeApp/src/commonMain/kotlin/com/nuvio/app/features/remote/RemoteNowPlaying.kt:46)_
- [ ] Bedtime Off after setting it: the episode ends and the next one plays as usual _(from Bedtime: stop after this episode (Nov 24); Off means armed false, normal advance path; composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerScreenRuntimeEffects.kt:2112)_
- [ ] Leaving the player early clears Bedtime: the next film you start ends as usual _(from Bedtime: stop after this episode (Nov 24); onDispose clears Bedtime; composeApp/src/commonMain/kotlin/com/nuvio/app/features/player/PlayerScreenRuntimeEffects.kt:623)_
- [ ] (must) Per content on, Music: beat lights on: music from the Music tab flashes the beat lights even with Flash a light on the beat off _(from Lights out: per content (Nov 24); Music beat lights rule tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/LightsPerContentTest.kt musicTurnsOnBeatLightsOnly...)_
- [ ] Films or TV set to Leave: starting one leaves the room alone, and stopping it changes nothing _(from Lights out: per content (Nov 24); Leave means no scene, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/LightsPerContentTest.kt leaveMeansNoScene)_
- [ ] As above: uses the When playback starts choice (and its dim level) _(from Lights out: per content (Nov 24); Usual falls back to start action, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/LightsPerContentTest.kt unknownKindAndUsual...)_
- [ ] Per content off: everything is as before (the When playback starts choice for all, beat lights only with their own switch) _(from Lights out: per content (Nov 24); Off uses usual start action, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/LightsPerContentTest.kt offUsesTheUsualStartAction)_
- [ ] Pause with Bring up, then play again: the room goes back to the same scene it started with (Dark or Half) _(from Lights out: per content (Nov 24); Scene captured per session, stored scenes tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/LightsPerContentTest.kt storedSettingsKeepTheirScenes)_
- [ ] (must) Home shows a Live TV row first, one card per favourite: the channel's logo, what is on now and until when _(from Live TV favourites on Home (Nov 24); Row cards and now-on tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/LiveTvHomeRowTest.kt theProgrammeOnNowIsTheOneAiring...)_
- [ ] In the player, channel up and down move through the other favourites _(from Live TV favourites on Home (Nov 24); Card plays with favourites as channel up/down list; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/HomeLiveTvRow.kt:31)_
- [ ] Starring or unstarring a channel in Live TV adds or removes its card on Home _(from Live TV favourites on Home (Nov 24); Cards follow favourites order, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/LiveTvHomeRowTest.kt cardsFollowTheFavouritesOrder...)_
- [ ] After a programme ends, its card shows the next one within a minute _(from Live TV favourites on Home (Nov 24); Now-on picked by time, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/LiveTvHomeRowTest.kt theProgrammeOnNowIsTheOneAiring...)_
- [ ] Favourites on Home off: the row goes; on again: it comes back _(from Live TV favourites on Home (Nov 24); homeRow setting gates row; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/LiveTvHomeRowTest.kt noCardsNoRow...)_
- [ ] The row works with the mouse, the keyboard and the controller, and the hero does not show a broken page for a card _(from Live TV favourites on Home (Nov 24); Uses standard HomePosterCard input; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/components/HomePosterCard.kt:47)_
- [ ] (must) Settings > Home screen > Shelf home is off by default, and with it off Home looks and behaves exactly as before _(from Shelf home (Nov 26); enabled defaults false; switch replaces home only when on; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfHomeSettings.kt:21)_
- [ ] With Shelf home on, Search, Library and Discover still open their classic pages _(from Shelf home (Nov 26); Switch only in HomeScreen; other pages untouched; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/HomeScreen.kt:2192)_
- [ ] Settings search for "shelf" finds the Shelf home switch _(from Shelf home (Nov 26); Search row present; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearch.kt:2392)_
- [ ] Shelf home is remembered per profile: on for one profile, off for another after switching _(from Shelf home (Nov 26); Reloaded on profile switch; composeApp/src/commonMain/kotlin/com/nuvio/app/features/profiles/ProfileRepository.kt:309)_
- [ ] A collection pinned to the top shows as its own tab with one shelf per folder; an unpinned one is a single shelf on Home _(from Shelf home (Nov 26); Pinned collection tab rules tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfHomeModelTest.kt:88)_
- [ ] Continue watching (and Up next / Upcoming when they are separate rows) lead Home's shelves when they have something _(from Shelf home (Nov 26); Continue watching leads, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfHomeModelTest.kt:74)_
- [ ] A long folder shelf loads more titles at its end, and the cards already showing do not move _(from Shelf home (Nov 26); Append-only paging tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFolderItemsTest.kt:56)_
- [ ] Switching to another folder shelf and back shows the titles at once; the classic folder page still works after using the shelf _(from Shelf home (Nov 26); Snapshot cache, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFolderItemsTest.kt:64)_
- [ ] A folder whose addon is missing still shows the folder card rather than an empty shelf _(from Shelf home (Nov 26); Folder tabs/fallback need no network, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFolderItemsTest.kt:94)_
- [ ] The Hang shows nothing over 100 minutes and nothing watched; with "Must finish before bedtime" on, late in the evening nothing ends after bedtime _(from Shelf home (Nov 26); Runtime, watched, bedtime filters tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfMixRulesTest.kt:68)_
- [ ] A built shelf with few matches loads more pages by itself, then stops (no endless loading) _(from Shelf home (Nov 26); needsMore stops at page cap, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfMixRulesTest.kt:131)_
- [ ] (must) Settings > Home screen: with Shelf home on, a "Shelf home look" Dark / Paper choice appears (gone when Shelf home is off); Dark looks exactly as before _(from Shelf home (Nov 26); Look row shown only when enabled; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/HomescreenSettingsPage.kt:430)_
- [ ] Scrolling to the end of a long catalog shelf (e.g. Trending) loads more titles _(from Shelf home (Nov 26); Catalog paging append-only, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFolderItemsTest.kt:83)_
- [ ] Left/Right move along the row: the art cross-fades to each title (holding the key, it waits until you stop); the title, facts line ("1999 · ANIMATION / FAMILY · 1H 26M · IMDB 8.1"), "Starts now, ends 21:23" and one line of story change in place without moving _(from Shelf home, fan-art first (Nov 26, night); Facts and ends lines unit tested; art swap window coded; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFrameRulesTest.kt:46,66; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfArt.kt:41)_
- [ ] The row header reads "9 OF 50 · ROW 7 OF 85"; the focused poster is bigger with a white outline and its name inside; the first and last posters are never cut off _(from Shelf home, fan-art first (Nov 26, night); Position/count label and in-row clamping unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFrameRulesTest.kt:79,87)_
- [ ] A title with no fan-art shows its poster enlarged and blurred instead, never a black screen _(from Shelf home, fan-art first (Nov 26, night); No-backdrop fallback to wide picture then poster unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfArtRulesTest.kt:66)_
- [ ] OK plays or resumes the focused card, as before (a folder card opens the folder) _(from Shelf home, fan-art first (Nov 26, night); OK reuses classic click paths for cards and folders; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoOverlay.kt:1191-1192)_
- [ ] Shelves: with more than 8 catalog rows, CATALOGS shows letter ranges (A – C, D – F…); OK opens a range in place with "‹ All catalogs" at the top, and Back closes it first _(from Shelf home, fan-art first (Nov 26, night); Bucketing at nine catalogs unit tested; All catalogs line coded; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfGroupRulesTest.kt:89,102; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfShelvesOverlay.kt:435)_
- [ ] Shelves: a long column shows "N more" at the bottom and scrolls as you go down it (GUESS: 7 rows plus "N more") _(from Shelf home, fan-art first (Nov 26, night); N more line implemented with column cap constant; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfShelvesOverlay.kt:75,461)_
- [ ] Shelves: Menu or V on a row opens "View as" Posters / Logos; on a built shelf it also offers "Edit this shelf" _(from Shelf home, fan-art first (Nov 26, night); View picker offers views and Edit this shelf for built shelves; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfViewPicker.kt:57-58)_
- [ ] A row you had set to Ledger, Spotlight, Wall or Strip opens as Posters; a Netflix, Disney+ or other service row starts as Logos _(from Shelf home, fan-art first (Nov 26, night); Removed views read as Posters; network rows default Logos, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfPresentationRulesTest.kt:13,74)_
- [ ] Info: More like this opens the details page; Add to list adds the title and the button then reads "In your list" (pressing it again takes it out, GUESS) _(from Shelf home, fan-art first (Nov 26, night); Add to list toggles saved; label reads In your list, tested; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoOverlay.kt:197,1220; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoRulesTest.kt:215)_
- [ ] Info: nothing on the page jumps when the director and cast arrive a moment later; CRITICS and AUDIENCE only show for titles whose details page was opened with MDBList set up _(from Shelf home, fan-art first (Nov 26, night); Credit/score lines unit tested including MDBList fallback; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoRulesTest.kt:93,128)_
- [ ] (must) Leave the home untouched for 12 s: everything fades except the title lower left and the clock, which moves to the bottom right; the art drifts slowly and moves to the next title every 20 s _(from Shelf home, fan-art first (Nov 26, night); Idle 12 s and 20 s gallery step are plain constants and delays; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfHome.kt:144-147,376,386)_
- [ ] Any key wakes the gallery without doing anything else, and the row is on the title the gallery had reached (GUESS) _(from Shelf home, fan-art first (Nov 26, night); Gallery wraps along the row; GUESS minor, low risk; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFrameRulesTest.kt:95)_
- [ ] The mouse: clicking a poster focuses it, clicking it again opens it, the wheel moves along the row, right-click opens the long-press menu _(from Shelf home, fan-art first (Nov 26, night); Wheel and secondary click wired on poster and logo rows; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfHome.kt:729,941; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfPosterRow.kt:119)_
- [ ] With the sidebar layout instead of the top bar, Up from Shelves' tab line does nothing (and nothing breaks) _(from Shelf home, fan-art first (Nov 26, night); enter() returns false and clears callbacks when no bar is shown; composeApp/src/commonMain/kotlin/com/nuvio/app/features/navbar/TopBarKeys.kt:24-33)_
- [ ] Paper look: the fan-art screens are readable on paper (no backdrop, as before) _(from Shelf home, fan-art first (Nov 26, night); Paper has no backdrop, readable contrast unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfThemeTest.kt:51,62)_
- [ ] Trailers: any key or mouse move stops it at once; moving to another title starts the 4 s again; nothing plays in Shelves, Info, the gallery or while a player is up _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Arming rules (only while browsing) unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfTrailerRulesTest.kt:54)_
- [ ] (must) Info on a film: the cast as photo circles (initials until the photo loads); Up from the buttons reaches them, Left/Right move along, and the focused one shows "MORE WITH <NAME>" and their titles; OK opens their person page _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Cast list, initials, MORE WITH and focus zones unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoPeopleRulesTest.kt:36,64,72,159)_
- [ ] Info on a film in a series (The Lord of the Rings): "PART 2 OF 3 · THE LORD OF THE RINGS" with the parts (watched ones ticked) and a line like "Watched part 1 · 3h 21m for part 3"; OK on a part opens its Info, Back returns to the film _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Collection part, window, watched parts and line unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoPeopleRulesTest.kt:102,121,129,145)_
- [ ] Nothing on the Info page jumps when the cast or the parts arrive; Info on a show is unchanged (episodes, no cast) _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Show seasons separate from film cast; seasons only for shows tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoSeasonsRulesTest.kt:48)_
- [ ] Lights: the brightness stays under the cap (40% by default); starting a film puts the room back and Lights out takes over as before; leaving Home puts the room back too _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Cap and restore rules unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfArtLightsRulesTest.kt:75,104,138)_
- [ ] Lights: bulbs that were off are switched on for the art and off again afterwards; at night (after bedtime) the cap is halved (GUESS) _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Halved cap after bedtime and restore-to-off tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfArtLightsRulesTest.kt:75,104)_
- [ ] (must) Theme tunes (Settings > Home screen > Theme tunes): on a show for 1.5 s its theme plays quietly and fades out when you move on; "♪ THEME · QUIET" under the clock; never on films, never over music or a player _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Who gets a tune, 1.5 s wait, no-sound-clash and fade unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfThemeTunesRulesTest.kt:36,52,89,99)_
- [ ] Phone: Play / Info / View: Posters do the same on the TV; the arrows beside the row name change row _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Phone home commands and taps read back, tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/remote/PhoneRemoteShelfHomeTest.kt:61,83)_
- [ ] Phone: Shelves opens a list of every row grouped as on the TV, with "ON TV" on the current one; typing in its search box leaves only matching rows; tapping one moves the TV to that row _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Phone Shelves sheet with search and HOME_DO jump implemented; remote-android/app/src/main/java/com/spydermahn/nuvioremote/ShelfHomeRemote.kt:68-71,165-176)_
- [ ] Phone: in the shelf builder, the view picker or the top bar, the phone goes back to its pad; the demo TV (More > Shelves) shows a pretend shelf home _(from Shelf home v3, batches 2 and 3: trailers, cast, lights, theme tunes, phone (Nov 27); Demo TV has pretend shelf home handlers; low value; remote-android/app/src/main/java/com/spydermahn/nuvioremote/DemoTv.kt:341-342)_
- [ ] (must) Clean art: on a title with several backdrops, the first one has no title printed in it; staying on the title, another backdrop fades in every 8 s and the row header reads "ART 2 OF 5 ● · …" _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Textless first, 8 s hold, ART label unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfArtRulesTest.kt:12,29,34)_
- [ ] Moving along the row quickly does not flicker through pictures; a title with no extra backdrops keeps its own (no "ART" label) _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Quick-set and single-picture label rules unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfArtRulesTest.kt:12,79,84)_
- [ ] With Settings > Home screen > Clean art first off, each title shows only its own backdrop, as before _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Off means card's own backdrop only, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfArtRulesTest.kt:53)_
- [ ] (must) Colour from the art: the slashes, the dots, the "ART" dot and the focused poster's outline take a colour from the backdrop and ease to the next one; always bright enough to read _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Accent lifting for readability unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfAccentRulesTest.kt:17,25,35)_
- [ ] With Colour from the art off (or the Paper look), the colours are the theme's as before (white outline) _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Paper/dark theme accent behaviour unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfThemeTest.kt:14,91)_
- [ ] Info on a show: Play reads "Resume S4 E2" or "Play S4 E3" and plays that episode (resuming where you left off); Down from the last episode reaches the buttons, Up comes back; Back closes Info _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Play label Resume/Play SxEy unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoSeasonsRulesTest.kt:176; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoRulesTest.kt:222)_
- [ ] Info on a film looks and works as before; Specials come last as "SPECIALS" (GUESS) _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Specials ordered last, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoSeasonsRulesTest.kt:63)_
- [ ] (must) Evening home: after 21:00 (Settings > Home screen > Evening starts at) Home starts with "Fits before bed": titles from your rows that end before your bedtime, each with "ENDS 22:53" under it, and "37 min to spare" after the end time _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Evening window, fits-before-bed and spare minutes unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfEveningRulesTest.kt:41,61,74,82)_
- [ ] Evening home: "BED AT 23:30 · 2H 20M" under the clock and a warm tint that grows in the last hour; both gone after bedtime and before the evening starts _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Bed label and warming wash unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfEveningRulesTest.kt:128,149)_
- [ ] Evening home: the row loads more titles by itself and never sits empty; with Evening home off it never appears; it sits in Shelves under YOURS _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Paging until enough and Home-only placement tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfEveningRulesTest.kt:115; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfHomeModelTest.kt:163)_
- [ ] The four new rows in Settings > Home screen show only with Shelf home on, and Settings search finds them _(from Shelf home v3, batch 1: art, colour, seasons, evening (Nov 27); Settings rows and search; trivial UI gating; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfExtrasSettings.kt)_
- [ ] (must) Info (I or hold OK) on a Continue watching card has a second pill beside Play: "Choose a source" when Play replays the last link, or "Play last source" when Play opens the source list; it does that _(from Shelf home, Continue watching source shortcut (Nov 27); Shortcut placement and naming unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoRulesTest.kt:187,201)_
- [ ] With Settings' Continue watching source shortcut set to Off, the pill is not there; a title that is not Continue watching never has it _(from Shelf home, Continue watching source shortcut (Nov 27); Shortcut only on Continue watching, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoRulesTest.kt:187)_
- [ ] An Up next card that has not been started (with Play opening the source list) has no pill _(from Shelf home, Continue watching source shortcut (Nov 27); Shortcut rule covers unstarted Up next, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfInfoRulesTest.kt:187,201)_
- [ ] (must) Logos and Posters: the bottom of the screen is a dark band from just above the row header down, so the backdrop (a hand, a suit) never shows through the logos; it fades in with no visible line where it starts _(from Shelf home, look fixes (Nov 27); Band rule tested and scrim render test exists; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFrameRulesTest.kt:116; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/home/components/ImmersiveShelfScrimRenderTest.kt)_
- [ ] (must) Logos: wide wordmarks (Black Mirror, Line of Duty) are shorter and square badges (Peep Show, Only Fools) taller than before, so no logo shouts or looks tiny next to the others _(from Shelf home, look fixes (Nov 27); Logos sized by area, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:104)_
- [ ] Logos: the logos not in focus are grey at about 60%; the focused one is in full colour and a little bigger, and the change fades in about a fifth of a second _(from Shelf home, look fixes (Nov 27); Simple alpha/scale fade; sizes follow mockup tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:41)_
- [ ] (must) Logos on Continue watching: every logo has a thin track under it filled as far as you got (an Up next card not started: just the track); the focused one's is bright, the others dim; on other rows only the focused logo has a (full) bar _(from Shelf home, look fixes (Nov 27); Progress bar only for Continue watching, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:120)_
- [ ] No logo moves up or down as the focus moves along the row _(from Shelf home, look fixes (Nov 27); Logo vertical layout fixed by size rules, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:41,71)_
- [ ] The clock top right reads "07:03" with a dim colon (and in the gallery, bottom right); with Tonight's 12-hour clock "7:03 PM" _(from Shelf home, look fixes (Nov 27); Clock with dim colon, 12-hour from Tonight's clockLabel; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfHome.kt:1268-1276; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfTime.kt:6)_
- [ ] (must) Continue watching: the spaced capitals line is only "S1 E3 · 6M LEFT"; the episode's name ("Clothing Store / Restaurant") is its own line under it in normal type, then "Finish by 07:09" _(from Shelf home, look fixes (Nov 27); CW facts and episode title line unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFrameRulesTest.kt:52,60)_
- [ ] A film (no episode name): the empty line leaves the same gap every time, so nothing moves between cards; nothing overlaps the row header in Posters or Logos _(from Shelf home, look fixes (Nov 27); Episode line reserved; covered by frame rules tests; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfFrameRulesTest.kt:60)_
- [ ] (must) Logos: no logo is ever cut off at the left or right edge of the row; one that would not fit whole is not shown at all, and fades in as the row slides it fully into view _(from Shelf home, look fixes (Nov 27); Edge-cut logos hidden, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:130)_
- [ ] (must) Logos: moving Left/Right, the row glides so the focused logo settles on the left edge without overshooting past it and springing back _(from Shelf home, look fixes (Nov 27); Scroll easing without overshoot unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:138)_
- [ ] (must) Logos, a title with no logo (The Class of '92): its name in the big title spot is shown whole, smaller and on two lines if it needs to, never cut to "THE CLAS..." and never split inside a word _(from Shelf home, look fixes (Nov 27); No-logo name shrinks and breaks only between words, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripRulesTest.kt:151)_
- [ ] (must) After the next Windows build, the **Screens** release on GitHub has reel.mp4, and it plays on the phone: a "First look" title card, then each screen from the tests fading in _(from Screen changelog (Nov 28); CI job makes and uploads reel.mp4 to Screens release; not a TV check; .github/workflows/windows-build.yml:382,416,431)_
- [ ] From the build after that, the Nightly's release notes end with a line like "Screens: 2 changed, 0 new..." that opens the Screens release _(from Screen changelog (Nov 28); CI adds Screens line to release notes; .github/workflows/windows-build.yml:436-439)_
- [ ] A film channel whose guide does not mark films (Film4, Sky Cinema) still gets the film's backdrop, and the backdrop looks sharp on the TV _(from Shelf home, Live TV hero (Nov 28); Film channels count as films; sharper backdrop requested, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLiveRulesTest.kt:76,87)_
- [ ] Under the channel's logo: "ON NOW · FILM · 2014" (or similar), the film's name, then a progress bar and "Until 09:10 · Next: ..." that match the guide _(from Shelf home, Live TV hero (Nov 28); ON NOW facts and Until/Next lines unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLiveRulesTest.kt:55,65)_
- [ ] A channel with no guide picture and no TMDB match shows a sky that suits the time of day (rose and blue in the morning, amber around 18:30, navy at night) with a glow in the channel's colour, and the slashes take that colour too (Sky Cinema red) _(from Shelf home, Live TV hero (Nov 28); Time-of-day sky unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLiveRulesTest.kt:39)_
- [ ] The live picture never plays while a channel is already playing full screen, and OK on a channel still plays it full screen as before _(from Shelf home, Live TV hero (Nov 28); Live cards play nothing extra; OK path unchanged, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLiveRulesTest.kt:22,32)_
- [ ] Films and shows on the other rows still have their own art, trailers and colours (nothing changed there) _(from Shelf home, Live TV hero (Nov 28); Live cards ask TMDB/trailers only when live, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfLiveRulesTest.kt:32)_
- [ ] (must) Nothing shown gives away anything ahead: no note, pause panel or phone entry mentions a scene the film has not reached yet _(from Watch-along (Nov 28); Nothing before the film reaches it, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/watchalong/WatchAlongRulesTest.kt:25)_
- [ ] Pause the film: beside the pause screen on the right, "Around now" shows the people in the scene (photo, character, actor) and "So far" the last few notes; play again and it goes _(from Watch-along (Nov 28); Pause panel filled by live session, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/watchalong/WatchAlongRulesTest.kt:156)_
- [ ] Seek far ahead or back: no burst of old cards; the next note pops up when the film reaches it _(from Watch-along (Nov 28); Only normal play pops a card, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/watchalong/WatchAlongRulesTest.kt:34)_
- [ ] Settings > Watch-along > How many pop-ups: A few / Some / Lots changes how often cards appear on the TV (the phone still has every note) _(from Watch-along (Nov 28); TV card thinning unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/watchalong/WatchAlongRulesTest.kt:42)_
- [ ] Pop-ups on the TV off: no cards on the film, but the pause panel and the phone still work _(from Watch-along (Nov 28); Simple setting gate on cards; panel separate; composeApp/src/commonMain/kotlin/com/nuvio/app/features/watchalong/WatchAlongSettings.kt)_
- [ ] The same film a second time starts its notes straight away (the AI track is kept, not asked for again) _(from Watch-along (Nov 28); AI track cached and never asked twice; composeApp/src/commonMain/kotlin/com/nuvio/app/features/watchalong/WatchAlongRepository.kt:42)_
- [ ] Nuvio Remote's Along tab: the title, "N of M so far", the people the film has reached (those around now ringed first; tap one for their note and when they were first seen) and every note so far, newest at the top, each with its time _(from Watch-along (Nov 28); Along tab payload travels as one line, tested; composeApp/src/desktopTest/kotlin/com/nuvio/app/features/remote/PhoneRemoteAlongTest.kt:15)_
- [ ] Along tab with nothing playing (or Watch-along off) explains how to turn it on instead of an empty screen _(from Watch-along (Nov 28); Empty-state text on phone; low risk; remote-android/app/src/main/java/com/spydermahn/nuvioremote/AlongRemote.kt)_
- [ ] An episode of a show gets its own notes; Live TV, trailers and YouTube videos get none _(from Watch-along (Nov 28); Low risk scope rule; covered by live session rules; composeApp/src/commonMain/kotlin/com/nuvio/app/features/watchalong/WatchAlongRules.kt)_
- [ ] Settings > Pre-show > Watch-along > Write it with AI says Gemini (the key in Settings > Music) writes the notes, and switches on without asking for the Discover AI consent _(from Watch-along (Nov 28); Gemini key switches on without consent dialog; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/WatchAlongSettingsSection.kt:22,38,55)_
- [ ] (must) As the film plays, extras turn up in the "So far" list among the PC's notes, each marked "Wikipedia · 12:04" or "IMDb · 16:20", and none ahead of the film's time _(from Watch-along, phone extras from Wikipedia and IMDb (Nov 28); Extras revealed only at or before position; remote-android/app/src/main/java/com/spydermahn/nuvioremote/AlongExtras.kt:233-238)_
- [ ] No extra gives away the plot: nothing about the ending, deaths or twists (note any that do) _(from Watch-along, phone extras from Wikipedia and IMDb (Nov 28); Spoiler filter on extracted facts; remote-android/app/src/main/java/com/spydermahn/nuvioremote/AlongExtras.kt:187)_
- [ ] The extras still come while the PC says "Getting the notes ready…", and stay after the AI notes arrive _(from Watch-along, phone extras from Wikipedia and IMDb (Nov 28); Extras merged with PC notes independently; remote-android/app/src/main/java/com/spydermahn/nuvioremote/AlongExtras.kt:238)_
- [ ] A film IMDb blocks or has no trivia for: Wikipedia extras still come ("extras from Wikipedia") _(from Watch-along, phone extras from Wikipedia and IMDb (Nov 28); Wikipedia and IMDb facts taken separately; remote-android/app/src/main/java/com/spydermahn/nuvioremote/AlongExtras.kt:218-219)_
- [ ] (must) In the Paper look, on Continue watching in Logos, white logos (Ellie & Natasia, You Can See Everything, Nova, Mourinho) are now dark ink and easy to read _(from Shelf home, Paper logos and Live TV (Nov 28); White logo inked in Paper, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfPaperLogoRulesTest.kt:23)_
- [ ] A logo with real colour in it (Sally4Ever's red 4) keeps its colours in Paper _(from Shelf home, Paper logos and Live TV (Nov 28); Coloured logo keeps colour, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/home/shelves/ShelfPaperLogoRulesTest.kt:29)_
- [ ] The big title logo above the facts line follows the same rule (a white one is ink, a coloured one is not) _(from Shelf home, Paper logos and Live TV (Nov 28); Same Paper logo rule applies to title logo; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfPaperLogos.kt)_
- [ ] Switching back to Dark, every logo is in its own colours again _(from Shelf home, Paper logos and Live TV (Nov 28); Inking only in Paper theme; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfPaperLogos.kt)_
- [ ] In Paper, on the Live TV row, a channel showing a film has the film's picture in a thin frame in the open part of the page; moving to another channel changes it _(from Shelf home, Paper logos and Live TV (Nov 28); Paper Live TV picture printed on page implemented; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfLiveTv.kt:230)_
- [ ] "Pre-show on the hall's screen" off: the hall opens and glides in first, then the pre-show plays full screen as before, then the film _(from The Auditorium (Nov 28); Alternate ordering; opening timeline unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:114,120)_
- [ ] OK / Enter during the opening jumps ahead a stage; Back / Escape skips the hall straight to what comes next (the pre-show or the film) _(from The Auditorium (Nov 28); Simple key handling over tested stages; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:147)_
- [ ] Hall: Picture palace (red velvet, gold arch, sconces), Modern big screen (dark panels, LED lines) and Drive-in (night sky, car roofs, the screen lighting up) each look right; "A different hall per film" gives the same film the same hall every time _(from The Auditorium (Nov 28); Halls render in CI pictures; per-film random stable, tested; picture auditorium_*_settled.png; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:77,86)_
- [ ] A film that plays right to the end (or past the credits): the picture comes back on the screen, the camera pulls back, the curtains close, the lights come up, then back on the film's page _(from The Auditorium (Nov 28); Closing timeline unit tested; pictures lightsup; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:217,223; picture auditorium_palace_lightsup.png)_
- [ ] Back during that closing goes straight to the film's page; leaving a film part way with Back gets no closing _(from The Auditorium (Nov 28); Closes only at a natural end, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:62)_
- [ ] Resuming a film part way, a series episode (with "Series episodes too" off), a playlist and a trailer get no hall at all _(from The Auditorium (Nov 28); No hall for resume, trailer, playlist, series, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:43,51)_
- [ ] Length Short makes both sequences about half as long _(from The Auditorium (Nov 28); Short is the normal timeline scaled, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:158)_
- [ ] The Auditorium off: pressing Play is exactly as before _(from The Auditorium (Nov 28); Off means never, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/auditorium/AuditoriumRulesTest.kt:30)_
- [ ] (must) A film with a long title (Pirates of the Caribbean: The Curse of the Black Pearl): the BBFC card's title wraps onto clean, separate lines above the orange rule, not printed over itself _(from The Auditorium (Nov 28); Title given its own lineHeight with maxLines 3; composeApp/src/commonMain/kotlin/com/nuvio/app/features/preroll/PreshowCard.kt:109-118)_
- [ ] The Film hooks switch stays on after closing and reopening Nuvio _(from Film hooks (Nov 28); Enabled setting persists and loads back, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookSettingsTest.kt:40)_
- [ ] Pause the film for a couple of seconds, then play: one PAUSE and one RESUME line; a quick seek sends neither _(from Film hooks (Nov 28); Pause/resume each once over a film, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookTimelineTest.kt:20)_
- [ ] Play into the credits: one CREDITS line; skipping straight to the credits sends none _(from Film hooks (Nov 28); Credits once; seek into credits sends none, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookTimelineTest.kt:20,41)_
- [ ] Back part way through a film sends one END line; a film that plays to its natural end sends END once _(from Film hooks (Nov 28); END once, unit tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookTimelineTest.kt:20,77)_
- [ ] Live TV, a trailer, a video from the YouTube tab and music send nothing _(from Film hooks (Nov 28); Live never sends; kind flags tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookRulesTest.kt:75)_
- [ ] Film hooks off: a film sends nothing (no "FilmHooks sent" lines) _(from Film hooks (Nov 28); Off sends nothing, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookTimelineTest.kt:111; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookSettingsTest.kt:58)_
- [ ] Send test events (under the switch, only while it is on): Run sends START, PAUSE, RESUME, CREDITS, HALL_UP, END and HALL_DIM, two seconds apart, each once in nuvio.log as "Nuvio test" _(from Film hooks (Nov 28); Test sequence once each two seconds apart, tested; composeApp/src/commonTest/kotlin/com/nuvio/app/features/lights/filmhooks/FilmHookTestEventsTest.kt:40,66)_
- [ ] Settings search for "Switchboard" or "test events" finds both Film hooks rows and opens Lights out at them _(from Film hooks (Nov 28); Settings search entries; trivial; composeApp/src/commonMain/kotlin/com/nuvio/app/features/settings/SettingsSearch.kt)_
- [ ] (must) In Logos (Continue watching · View as logos), right-clicking a logo opens the actions menu (Mark as watched and the rest) for that title, at the mouse _(from Shelf home, right-click on logos (Nov 29); Today's fix: logo row wires secondaryClick to the long-press menu; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripView.kt:281; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfHome.kt:941)_
- [ ] Right-click on a logo in another row (a catalog in Logos) opens that title's long-press menu _(from Shelf home, right-click on logos (Nov 29); Same onSecondaryClickCard for every Logos row; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfHome.kt:1414-1475)_
- [ ] Left-click on a logo still focuses it, and a second click opens it _(from Shelf home, right-click on logos (Nov 29); Click handling unchanged alongside secondary click; composeApp/src/commonMain/kotlin/com/nuvio/app/features/home/shelves/ShelfLogoStripView.kt:221-281)_


## Shelf home, first design (replaced Nov 26)

Set aside by Claude on 2026-11-26 (night): the panel, Ledger, Spotlight and Wall views these check were removed by the fan-art design. Move a line back up if Nick wants it.

- [ ] (must) Pressing Menu or V (or holding OK, or right-clicking) on a shelf name opens "View <shelf> as" with Strip, Ledger and Spotlight; the current one is ticked, and picking one switches the shelf at once
- [ ] Back or Escape closes the view picker and focus returns to the same shelf name; Up/Down never leave the picker
- [ ] Continue watching and a "Top 10" or "Top 100" shelf open as Ledger without choosing it
- [ ] Ledger: a big-type list with no artwork; the focused row has an accent bar and accent title and nothing moves or resizes
- [ ] Ledger: a film row shows its length and end time on the right ("1h 49m · 21:16"); a Continue watching row shows "1h 16m left · 20:41"; a Top 10 shelf numbers its rows
- [ ] Ledger: OK opens the focused title; scrolling to the bottom of a long catalog loads more; switching shelf starts back at the top
- [ ] (must) Spotlight: one big poster with smaller ones either side; Left/Right slide the posters past while the big one stays in the same place
- [ ] Spotlight: Right on the last poster moves to the shelf names; Left on the first poster stays put; OK opens the big poster; clicking a small poster makes it the big one; the mouse wheel moves one poster per notch
- [ ] Spotlight: the backdrop and title block follow the big poster; the accent ring shows only while the posters have focus; Top 10 shelves show the rank on the big poster
- [ ] The view picker now offers Wall and Logos too; a streaming service or network row (Netflix, Disney+, BBC...) starts as Logos
- [ ] (must) Wall: a grid of posters about 8 across with a title under each; the focused poster gets an accent ring and brightens, and nothing moves or resizes
- [ ] Wall: Down scrolls the grid and more titles load at the end; Right from the last column reaches the shelf names; OK opens, a long press opens the menu
- [ ] (must) Logos: the focused title's logo big with an underline, smaller faded logos either side; Left/Right slide them past a fixed spot
- [ ] Logos: a title with no logo shows its name in big capitals in the same space; under the strip "year · genres" (Continue watching "S4 E1"); the underline turns accent while the strip has focus

## Upstream merge (Nov 13)

Upstream's windows-tv-adaptive (8e2adb00) merged into Spyder. These check that what the fork kept still works and that what came in did not break it.

- [ ] Nuvio starts, and Settings > About (or the update check) still looks at this fork's Nightly, not UmbraProjects'
- [ ] Music tab with "New music home" on: the music home is still the first screen, typing searches as before, and its Library tab opens the three-panel Shelf
- [ ] With the music home on, the Search key (S) and the top bar's Search on the Music tab put the cursor in the music home's own search line
- [ ] A genre chip on the Stage still opens the Music tab searching that genre
- [ ] Settings > Music still has "New album page", "New artist page" and "New music home", each as you left it; the album page and the artist page look as they did before the merge
- [ ] Settings > Music has a new "Album notes and facts" switch, on: liner notes, song stories and the facts filler work as before
- [ ] Settings > Music > Library views (new): Crates (the three-panel Shelf) and Playlists are on; Shelf (the old row-per-artist one), Constellation and Eras are off and do not show in the Library
- [ ] The Stage looks as it did before the merge: three panels, nothing moves, the liner notes / visualiser box is there, the options menu has no "Side box" row
- [ ] Stage options menu: the arrow keys stay inside the open menu (they do not jump to the page behind it)
- [ ] The dock still shows the quality pill (FLAC) and the beat dot; the mini bar's line still ends with the quality
- [ ] Release tiles still show the "Lossless" text pill (not upstream's icon)
- [ ] Loud lyrics on the Stage: no row is cut off at the top or the foot (upstream's fit fix came in)
- [ ] Music pages from the keyboard: after closing a menu or a dialog the arrows still move (upstream's focus router); Escape or B gets out of the dock and the player panel
- [ ] Live TV with On Now on opens on the wall; the top bar's Search on the Live TV tab narrows the wall and the channel list; Triage still opens from the header
- [ ] Tonight ("What to watch"): the launcher shows real backdrops and every mode has the new look; each mode still shows on the phone remote and a pick from the phone plays on the TV
- [ ] Tonight: a trending title (one with a tmdb id) still opens its details page
- [ ] Phone remote: connects as before; a live-score notification still arrives on the phone
- [ ] R (or holding LB) brings up the panel ring; O opens Settings
- [ ] Top bar Search on the YouTube tab searches YouTube

## Upstream merge (Nov 16)

Upstream's windows-tv-adaptive (43492138) merged into Spyder. Its new things, and a check that the fork's own pages are untouched:

- [ ] Nuvio starts; the music home, Stage, album and artist pages and the Live TV stages look as before
- [ ] Settings > Keyboard shortcuts > Phone remote > Aim assist for the pointer: Off / Light / Medium / Strong; with Medium, the phone's pointer slows over buttons and posters and is pulled gently toward them
- [ ] Clicking a text field with the phone's pointer opens Nuvio's on-screen keyboard
- [ ] Two-finger Back on the pointer always goes back at once and never freezes the cursor
- [ ] TV mode: the pointer's sideways drag (or Shift + wheel) walks along whichever row the cursor is over
- [ ] YouTube at 2x, or a 4K video: plays without stalling (FastStream turns itself on); the watch page's FastStream button offers downloading the whole video
- [ ] Library: every card is a portrait poster, even one saved from a landscape row
- [ ] A person page (click a cast or crew member): the new layout, and a director or writer opens on their crew work
- [ ] A controller's stick moves a cursor where a screen has no focusable item
- [ ] Settings > Appearance > Sidebar items at top: the sidebar's items sit under the profile
- [ ] Live TV: a playlist whose password was pasted with a line break now plays
- [ ] Simkl Next up updates after marking an episode watched

## Upstream merge (Nov 21)

- [ ] Home and Library posters show at once after a reboot, with no blank cards while they load
- [ ] Sources: late addon results show at once while the mouse is over the list, without moving the row under the pointer
- [ ] Settings > Media servers: a Jellyfin, Emby or Plex server can be added, and its files show as a source group for a title it has
- [ ] A film from a media server plays, and its watch progress shows on the server afterwards
- [ ] Settings > Usenet: a provider and indexer can be added and each Test button answers
- [ ] With Search my indexers on, a title's source list has a Built-in Usenet group (playing one may say the engine is missing in this build)
- [ ] Settings > Usenet > Usenet info opens and shows the indexer and provider counts
- [ ] Settings > Random Play > Tonight > 12-hour clock shows What to watch's times as 11:30 PM
- [ ] With TorBox set up, picking a torrent from the player's Sources panel plays through TorBox with no P2P warning
- [ ] Continue watching's click action offers Details for upcoming only, and it opens details for a Next Up episode not aired yet
- [ ] Removing a Next Up card keeps it gone after a restart

## Live TV: On Now (Nov 13), the classic wall

The wall's own tiles and sidebar sections, which Stage replaces. Start over and merged channels stay up in their section.

- [ ] Settings > Live TV has an "On Now" switch under "Show in navigation", off; Settings search finds it by typing "on now"; with it off the Live TV tab is exactly as before
- [ ] With it on, the sidebar starts with On now, Sport and Films, and the tab opens on On now: rows of glass tiles titled Live sport, Films and Your channels (a row with nothing in it is left out)
- [ ] Arrow keys and the pad move a highlight tile to tile, Left from the first tile goes to the sidebar, Up from the top row reaches the header buttons, and a mouse click on a tile does the same as OK
- [ ] Films: the tiles are films that are really on now or start within half an hour, each with how far in it is, a progress bar and the channel; with a TMDB key they show posters
- [ ] Sport, with Live scores on and a followed match in play: its tile shows both teams, the score and the minute, names the right channel, and OK plays that channel
- [ ] Sport, a followed match the guide has no channel for says "Not found in the guide" and does nothing on OK
- [ ] Sport with Live scores off still lists sport programmes from the guide
- [ ] Your channels after a few days: the row leads with what you usually watch at that time of day
- [ ] The header's search box narrows the wall by a film, team or channel name

## Live TV: more views (Nov 15)

The six switches were replaced by the Views chip (Nov 15 polish).

- [ ] Settings > Live TV has six "View:" switches; each adds its stage to the strip, and off takes it away


## Set aside on Dec 25: the look these checks were for is gone

### Source picker: the designer's fixes (Dec 17)

- [ ] (must) Open the sources from a details page and from Home: the background is solid black, nothing of the page under it shows (no second crumb, clock, title or logos)
- [ ] (must) The header matches What to watch: the title in large heavy type in the same place, and one line of capitals with the episode, how many sources, and what is still searching
- [ ] The rows line up with the title and tabs at the left; the row the keys are on has a white edge at the margin, as in Settings
- [ ] With "cached first" sorting, the list has READY NOW and NEEDS DOWNLOADING headings, and the rows no longer each say READY; Up/Down still walks every row in order
- [ ] A long name like BLURAY REMUX · 2160P is not cut off; a source with no known size shows nothing there (no dash, no empty bar)
- [ ] Refresh and Close are words on the tab line (no icons, no layout switch); the hint line names the keys for addons and sort
- [ ] "HDR Only HDR" now reads "HDR Only"

### Discover as the Shelf home (Dec 18)

- [ ] (must) With Shelf home and the home look on, the Discover tab looks like Home: the big art, title block and one row at a time, with Discover's rows (Trending, Because you watched …); the crumb says DISCOVER
- [ ] (must) F on a Discover row, or Right past its last card, opens the row's full page; on the Trending browser row that page has the tabs and filters
- [ ] Going between Home and Discover, each keeps the row you were on
- [ ] Hold OK (Info) and OK on a card work on Discover as they do on Home

### Catalog pages in the home look (Dec 18)

- [ ] (must) Open a "See all" catalog (for example Trending) with the home look on: black page, HOME / name at the top, the card you are on shown big at the top with its backdrop on the right, square posters seven to a row with FILM · YEAR · SCORE under each
- [ ] (must) Moving along the posters changes the big title, facts and story at the top, and nothing above the posters moves or resizes
- [ ] The card you are on has a white line along its foot; the others are dimmed
- [ ] Discover's TMDB browser opened out: tabs TRENDING, POPULAR, NEW, TOP RATED; Left from the first filter reaches them, Left and Right change the tab, Down goes back to the posters
- [ ] The filters are words (GENRE …, TYPE …), not icons, and still open their menus
- [ ] Home look off: the catalog page is the classic one again

### Library and Sources: evening pass (Dec 17)

- [ ] (must) Library: the filters are words in spaced capitals (SORT: …, SHOW: …, GENRES …), underlined when set or reached by the keys, and still open their menus
- [ ] Library: the card you are on has a white line along the foot of its picture, not a white box; the tab reads MOVIES, not MOVIE
- [ ] Sources: REFRESH (not REFRESH STREAMS) beside CLOSE; when no source shows a size, there is no empty size column and the details sit closer

### Settings: evening pass (Dec 17)

- [ ] (must) Sliders (for example Hero height) are a thin white line with a short white tick, not a round knob; Left and Right still move them
- [ ] Every Settings page has a line under its title (for example HOME AND LOOK, or SOURCES · INTEGRATIONS on a page inside Integrations)
- [ ] With the home look on, Home Layout no longer shows the Source picker "In the hero / Pop-up" choice

### Home screen: evening pass (Dec 17)

- [ ] (must) The top bar is a square black bar with a white line on top; the page you are on has a white icon with a white line under it, no purple and no glow
- [ ] The slash in HOME / CONTINUE WATCHING is white (dim), not blue
- [ ] (must) Under the title or logo there is one line of capitals: S1 E2 · MOUNTAINS · 16M LEFT · FINISH BY 20:39 (a film: year, genres, length, finish by)
- [ ] The dark shading behind the words and the row is smooth, with no bands, over dark and bright art

### Player, Home layout: evening pass (Dec 17)

- [ ] (must) The player's title and clock sit at the same margins as the app's screens (no sideways jump when the player opens or closes); the pause screen too
- [ ] Over a bright sky, the title and the two lines under it are easy to read, with no bands in the shade
- [ ] (must) Subtitles are white with a thin soft edge and a soft shadow, not a heavy black outline (a subtitle with a background box keeps it)
- [ ] There is a clear gap between the skip buttons and the tools; tools that do not fit go under MORE
- [ ] No bars at the top centre; on a series, EPISODES is one of the tools and opens the episodes
- [ ] Pause screen: the cast tiles spread evenly across the whole band

### Pause screen in the home look (Dec 17)

Home controls layout, pause a film or episode and wait for the pause screen.

- [ ] (must) The pause screen has the title in large heavy type (not the logo), the line S1 E2 · MOUNTAINS, the description, and PAUSED 00:29 / 47:52 as plain capitals (no pill); the picture is dimmed evenly, with no bands
- [ ] (must) The cast is square tiles with the name and role under each, on a solid black band with a thin white line along its top showing how far through you are
- [ ] With the watch-along on, Around now is a solid black card under the clock, with square photos, ending above the cast

### Player's Home controls: fixes after the first look (Dec 17)

Settings → Playback → Controls layout: Home.

- [ ] (must) The tools (Subs, Audio, Sources and the rest) show as capital words at the bottom right, with a white line under the one you reach
- [ ] (must) With the controls showing over a dark scene, the shade at the top and bottom has no visible bands or steps
- [ ] (must) Home layout: the content warnings are spaced capitals with a white edge and a gap above them; the episode line reads S1 E2 · MOUNTAINS
- [ ] Home layout with an addon subtitle: the tag line says CC ENGLISH (the language), not the file name
- [ ] Home layout: the episodes tab at the top and the sources tab at the right are thin white lines (no rounded handles) and still open their panels; the speed tool reads SPEED 1X
- [ ] (must) A watch-along card in the Home layout sits under the clock and end time (never over them), as a solid black square card with a white line on top and no yellow
- [ ] Every tool in the bottom row fits on screen; the names read HDR MODE, COLOUR and MINI PLAYER
- [ ] Over a bright scene, the clock, title and tools are easy to read, and the shade still has no bands
- [ ] (must) The play/pause button is a neat white ring with a small glyph in its centre
- [ ] The volume is a thin line, white up to the level, with a short white tick you can drag
- [ ] Under the title, quality and subtitles are spaced capitals with a dot between (4K HDR · CC OPENSUBTITLES …), not boxes

### Home look: one frame for every screen (Dec 17)

- [ ] (must) What to watch, its modes and Settings have a plain black background: no shading or bands across the screen
- [ ] (must) Go from What to watch to Three Questions, Knockout and Settings: the crumbs, clock, big title and the line under it sit in exactly the same place on each, and the key hints sit at the very bottom
- [ ] Buttons on the What to watch screens say only the words (PLAY NOW, not OK PLAY NOW); the keys are said once, in the hint line, and the arrows sit level with the words
- [ ] (must) The source picker over a details page: nothing of the details page shows through (no second DETAILS crumb or logo), and "Still searching" is a thin line of capitals, not a rounded chip
- [ ] Search: the words you typed are the big title, a long row of tabs fades out at the right edge instead of cutting a word, the Top result has a picture, and a Live TV channel with no picture shows its initials once with its name under it
- [ ] Search with the home look: the search bar at the top is square and black with a white line, not the rounded pill
- [ ] (must) Settings: open a category, then press Esc (or the mouse's back button): you are back on the menu screen; clicking SETTINGS in the crumbs at the top does the same
- [ ] Settings: the menu screen's title is the category you are on; a page fills the width to both margins, and its title stays put when you scroll
- [ ] Settings → Addons: the table, filters, Order box and buttons are square and black, the heading is in capitals and the bins are grey, not pink

### Home look: the small leftovers (Dec 17)

- [ ] (must) Open a dialog with a main button (for example, a confirm in Settings): the button is white with black text, nothing purple
- [ ] The Sort menu in the source picker is square and black
- [ ] The home-style Library shows the sort and filter bar; changing the sort or a filter changes the cards, and a filter that leaves nothing says so

### Home look everywhere switch (Dec 17)

Settings → Home screen, under Shelf home.

- [ ] (must) Switched back on, all of them are in the home look again without a restart
- [ ] The switch is found by searching Settings for "home look"

### What to watch's other modes in the home screen's look (Dec 17)

The Shelf home switched on; open each mode from the tabs on What to watch.

- [ ] (must) Every mode (Three Questions, Knockout, The Map, Ends By, Channel Flick, Coin Toss, The Pile) has HOME / WHAT TO WATCH / <MODE> and the clock at the top, a large heavy title and a capital line, square pictures with no purple and no coloured glow, and its buttons as capital words
- [ ] (must) Each mode still works with the keys as before (answer, keep, steer the lens, move bedtime, next channel, toss again, through the pile), and Back returns to the three cards
- [ ] Three Questions shows the two answers as wide pictures; Knockout shows the match as two wide pictures with "vs"; Coin Toss counts down with a thin bar and PLAYS IN
- [ ] The Pile: Left and Right walk the pile one title at a time with the next four in a strip; Down reaches the buttons; Let it go still asks twice

### What to watch in the home screen's look (Dec 17)

The Shelf home switched on.

- [ ] (must) What to watch opens straight on three cards: HOME / WHAT TO WATCH and the clock, "Three for tonight", the bedtime line, capital tabs for every way of choosing, and three wide pictures with the title, the facts in capitals and why it was picked
- [ ] (must) On the cards, Left and Right move the white line, OK plays the card, holding OK plays its trailer in place of the cards, and Back closes What to watch
- [ ] Up to the tabs, then OK on another tab (Knockout, The Map...) opens that mode; Back from it returns to the three cards
- [ ] Up from the tabs reaches the bedtime, and Left and Right move it; Down from the cards reaches Details and Reshuffle, which work

### Settings in the home screen's look (Dec 17)

The Shelf home switched on.

- [ ] (must) Settings opens on a menu screen: SETTINGS and the clock at the top, a large title, and every category under its group heading in columns; OK opens a category
- [ ] (must) A category opens full width with SETTINGS / <NAME>, a large title and the rows; Back returns to the menu screen with the highlight on that category
- [ ] On a page, the On/Off pairs, buttons and drop-downs are square and white (no purple), headings are spaced capitals, and the row reached with the keys has a white edge at its left
- [ ] Search settings (top right) finds a setting and opens its page

### Library and Search in the home screen's look (Dec 17)

The Shelf home switched on.

- [ ] (must) Library opens with LIBRARY / CONTINUE WATCHING, the clock, capital tabs and a grid of wide cards with progress bars; OK on a card plays it
- [ ] Library: the arrow keys move between the tabs and the cards, and each library row has its own tab
- [ ] (must) Search for a title: the words show large, with a Top result and a grid of posters; Details and the posters open the title
- [ ] Search: the tabs (All and each result row) change the posters shown

### Player controls in the home screen's look (Dec 17)

Settings > Playback > Controls layout > Home.

- [ ] (must) Play a film: the title is large, the small lines are spaced capitals, the seek bar is thin and white, and the tools are capital words without icons
- [ ] Move along the tools with the arrow keys: the one reached gets a white underline, and OK opens it (Subs, Audio, Sources)

### Menus, dialogs and messages in the home screen's look (Dec 17)

- [ ] (must) Hold OK on a Continue watching card: the menu is a square black panel with a white line on top and large light words, and each choice still works
- [ ] A confirm dialog (for example, Remove from Continue watching) is square and black with white buttons, and Back closes it
- [ ] A short message (for example, after Mark as watched) shows as a black note with a white bar at its left

### Sources picker in the home screen's look (Dec 16)

Open a title's sources from Home (for example, Continue watching), then from a title's details page.

- [ ] (must) The sources fill the window in the home style (clock top right, logo, capital tabs, one row per source), and OK or a click on a row plays it
- [ ] Each row shows the size with a thin bar, and READY or NOT CACHED; the selected tab and the sort are underlined
- [ ] Back and the close button leave the picker and Home is as it was
- [ ] (must) From a details page (Play or Sources) the same full-window screen opens, with DETAILS / SOURCES at the top, and Back returns to the details page
