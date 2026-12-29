# NuvioDesktop design system: the fan-art look

Written 22 Dec 2026 with Nick. It replaces the "home look" of 18 Dec. This is the rule book for every screen on
`Spyder`; `RELEASE.md` is the order of work. The pictures: canvas **Nuvio from scratch**, page *Copacetic style*,
https://claude.ai/artifact/DcqekoV96pgAnRy27wu79W

**Where it comes from.** The look follows the Kodi skin [Copacetic](https://github.com/realcopacetic/skin.copacetic) by
realcopacetic. Its designs are CC BY-NC-SA 4.0: this fork may follow them **for its own, non-commercial use, with this
credit**. Do not copy its code (GPL-3.0) or its image files into Nuvio. The font, Inter, is under the SIL Open Font
Licence (`licenses/Inter-OFL.txt`).

In code: `fork:fanart-look`, `features/home/fanart/`. A screen that is not ported yet keeps the home look
(`fork:home-style`).

## 1. The page

1. Every screen is designed on a page **1920 wide**; `FanartHome` scales the whole page to the window. Give sizes in those
   units. Height may be more than 1080 (a 16:10 screen): anchor foot lines to the bottom.
2. The margin is **60**. Lists start at **140**.
3. Two kinds of page. **Fan-art pages** (Home, List, Low list, a title's page, Live TV, Settings, Search, Paused): one picture fills
   the screen, words are always light. **Flat pages** (Strip, Grid, Billboard, the TV guide, Music's Albums wall, album and
   Find): the page colour, OLED or light.
4. No panels, boxes, cards, borders, chips, pills or rounded corners. Words sit on the picture or the page.
5. The clock is top right on every screen: heavy hour, thin minutes, no colon.

## 2. Colour (`FanartInk`)

| Name | Value | Use |
|---|---|---|
| Light | `#EBEDEE` | Words on art and on black; the light page |
| Dark | `#000000` | The OLED page; words on the light page |
| Accent | `#FF5174`, or the user's | Slashes, the caret, the focus frame in the grid, where you are on a line. Never for words, but for the sung letters in the show |
| Star | `#FFED78` | Rating stars only |

The accent is one colour at a time, chosen in Settings > Home screen > Look (`FanartAccent.kt`; Nick, 24 Dec): seven ready ones, or
a code of one's own. Pink is what it is at first, and what these rules call it. Never write the value anywhere: `FanartInk.Accent`
in the app, read while drawing and never kept, and `var(--pink)` in the player. No yellow is offered: that is the stars'.

The Billboard's title may take its colour from the art (OLED only). No other colours.

**No gradients** (they band on Nick's OLED). A picture behind words is darkened evenly.

## 3. Words over a picture

`FanartRules.brightness` reads how bright the art is under the words and darkens the whole picture only as far as they
need (5:1), never brighter than the user's Fan-art brightness. Give each new screen its own areas. Never fix a hard-to-read
screen with a box, a gradient or a colour change.
The thinnest weight (200) is 300 over a picture; `FanartText(shadow = true)` does it, for all but the very large.
Thin words (400 and under) over a picture also get a dark edge that hugs the letters; `FanartText(shadow = true)` does it by
itself. A line of words that would cross a slash goes on a flat page under the pictures instead (What to watch's foot).

## 4. Type

Inter in four weights: 200 (words at rest), 300 (facts, stories), 600 (small facts), 900 (the one in focus, titles).
**Weight is the focus mark**: the word in focus is heavy and larger, the rest are thin. No underline, bar or fill.

| Role | At rest | In focus |
|---|---|---|
| Home line | 58, weight 300 | 86, weight 900 |
| List | 52, weight 200 | 78, weight 900 |
| Big title (Billboard) | | 150, smaller by length |
| Title's page | | 108 centred, two lines at most |
| Where you are | 40: heavy, pink slash, light | |
| Facts | 36 to 38, weight 600, pink slashes between them | |
| Story | 38 to 42, weight 300, four lines at most | |

Sentence case. No spaced capitals; lengths are small everywhere (Nick, 25 Dec): `45 mins`, `2 h 11 mins`.

## 5. Words and formats

A length in small type is `FanartRules.minutes`: `45 mins`, `2 h 5 mins`. The clock is always `00:19`, never `0:19`.
Facts: `2021 / 2 h 11 mins`, `S4 E1 / 33 mins left`. End time: `Ends at 22:51`, the time heavy. Plain and factual, like a TV
guide. Never show a missing value (`N/A`, `0`), a codec tag, a feed code or a tool's name.

## 6. Keys

- The list is walked with Up and Down; Left and Right go to the next row. Views that run sideways (Strip, Grid) swap the two.
- OK plays something already started, and opens the title's page for anything else. Hold OK always opens the page.
- On the page, Left and Right change the action, Up and Down the title. Hold OK opens Nuvio's own menu.
- V or Menu changes the view. Back goes one place up: page, list, Home line. Escape is Back too, on
  every page.
- Every key must do something at once, also in the middle of a movement. After a while without keys the gallery takes the
  screen; an arrow brings the words back and does its work at once, any other key only wakes it (Nick, 26 Dec). OK never starts
  what is not named on the screen.
- The mouse always works: a click focuses, a second click opens, the wheel moves, a right click is the menu.

**Live TV** is three places side by side, named by the line at the top left: Groups / the group / Guide. Left and Right go
between them, Up and Down always go through a list, and going down the guide keeps the time. Holding a key never changes the
place. Digits go to a channel.

### A started title, and the edges

- A started title in focus is at full strength, like every other, with a thin line under it (`Modifier.seenLine`): the seen part white
  and thick, the rest dim, the accent where you stopped (Nick, 25 Dec: the title itself filled up before, and one just begun looked
  switched off). Only the one in focus, and only what was started: never the next episode of a series.
- After 1.5 seconds without a key, what the arrows go to stands at the foot, left (`FanartEdges`): `‹ Apple TV+ / Library ›`, 36 light, or
  over and under the picture where rows change with Up and Down. Never turned on its side. Any key takes it away. Where an arrow goes
  nowhere there is no name.

### Live TV: Fewer channels

- A flat page. The questions are places on one line, as Live TV's own; a choice that is kept has a pink slash before it, one that
  is left out stands at half strength. In the first ten the favourite's number stands there.
- One number is very large: how many channels are left. It runs to its new value and keeps one size, that of the longest it can be.
- The playlist is 208 slashes that lean like the look's. Each question deals the ones still in to its choices, by size. Pink is only
  the choice in focus, weaker while it is left out.

### A page of rows

A folder, a person, a studio, the Library: Home's own screen with other rows. The page's name stands heavy at the top left with
the row's name after the slash. It has no line of words (the Library has Films and Series), OK goes straight to the title's page
and Back leaves. An order or a filter is a row to go to, not a control. A person's first place is who they are: name 124,
facts, life story 36 light, the portrait square-cornered at the right.

### A trailer

A trailer covers the whole screen or it is not there: no small window. After 6 seconds on a title the words go and the art goes
black together (500 ms), then the trailer's picture lifts from black (700 ms). A key takes it away at once and does nothing
else. When it ends the gallery goes on; the words do not jump back in. It never plays by itself in the gallery.

### Live TV's pictures and guide

- The picture is what is on: a film's or a series' fan-art, by its **exact** title. A near match is never used: a wrong picture
  is worse than none. Else the channel's logo: sharp beside the clock, very faint and large behind the words, on a flat
  page of its own colour. Alone on the screen (the gallery) the logo is at full strength.
- The guide has no boxes and no grid lines. A programme is its words after a pink slash, where it begins; on now is 600,
  later is 300. The line of time is pink up to now. Only the programme in focus is a picture, with the 8 px pink frame.

### Live TV: Pick for me

Built as Live TV is: the ways to choose are a list like the groups, over the picture of the answer. The note beside a way
is the answer, never a description of the way. A line has a time or a score at the left, the channel and why at its side,
and how long it lasts at the end. What a list can be narrowed by stands above its first programme, which is where the list
opens; OK on it opens the choices as a list, on the one made.

### A note over a film

A note of the watch-along is the one thing that stands on a flat black shape: a film cannot be darkened for it. The shape is a slash,
square-cornered, its lean 21% of its height; before it stands a tile in the accent with a black sign, or a face. It pops in and out like
the Stage's bubbles, with the same plop, in the two top corners by turns.

### A page to read: an ending, the notebook, a recap

- Where you are at the top left, the small line (40), one large heavy thing (124, smaller by length, two lines at most), the words (36 to
  52, light), and what can be done as a line of words at the foot. The top of the words never moves.
- Beside a playing film nothing goes further right than 1120. A line of words that is too long goes on two lines.
- What a card offers besides itself stands under it, thin, behind an arrow down; Down goes to it.
- What is a reading says so ("One interpretation"), always.

### Choosing: the slash

Where there is something to choose between (tonight's three, Three Questions, Knockout), the screen itself is cut: pictures
from edge to edge, with one pink slash from top to foot between them (`TonightPanels`). It is the same slash as between
facts, so it is the one line that may cross a picture. The side in focus is wide; a choice swings the slash. Keep
sentences on one side of it, clear of its lean at the foot. A panel's art is moved to show the face in it, or its middle
(`FanartTonightRules.moved`): read its brightness under the words there (`panelAreas`), and count a small white patch too (`BRIGHT_PARTS`).
Where you are stands as lines under one another there, clear of the first slash. Bedtime is said from eight hours before it. A countdown is one very large heavy number and a pink line that runs out. A map gives every
title its own place, and the one in focus the middle of the screen.

### Music: covers and the Stage

- The covers are one layer over every page. A cover that is on two pages is the same cover, and flies from its place on the
  one to its place on the other. There is one pink frame, and it glides from cover to cover.
- The Stage is symmetrical about its middle. Every box has one place and one size: a missing note, a long line or a short
  title never moves or resizes another.
- The line being sung has a box of 1800 x 340. Its type goes from 158 down to 62 to fit. A word that is sung changes its
  brightness, never its weight.
- A rest is three slashes that light up one after another until the singing starts.
- The show (Words, as it starts) is the exception to that box, and the only one: each line is a poster over the whole page,
  its place worked out once, before it comes. Nothing else on the Stage moves for it.
- In the show the singer is cut out of the picture and stands among the words: some words behind, some in front. A word is
  never on a face, and never loses its first letter: it is smaller or stands to the side instead. A line is read down, and
  does not jump from one side of the page to the other. Only the line being sung is there: the next one is not shown. With nobody clear in the picture, all words are in front of it.
- The Stage's fourth act (`StageActsFour.kt`, `FanartActsFour.kt`, the shader in `StagePlace.desktop.kt`): the light on a picture comes from its depth, with a grain of one step in 255 so that no shade shows bands;
  everything drawn over it (water, fire, rings) is one flat colour. One great moment for each song: before it everything is less, and nothing else may be as large.
- The Director (`FanartDirector.kt`) gives a few lines more to do: they fall on the kick, open a window, fly past, or are cut by the slash at a drop. Most lines stay
  the poster, a window is never within 35 seconds of another, and one song always has the same show. All of it is worked out from the place in the song. Only there may a word pass over a face.
- A held note makes the whole word larger, never one letter. Nobody is cut out when it is not sure where they end: half a head is worse than words in front of the picture.
- In the show the picture belongs to the song (`StageShots.kt`): it changes between two lines, where the song changes, never under a line and never inside a chorus. Quiet or dark words have
  a dark picture, the last chorus the best close-up. A plan that gets better begins with the next part of the song. The camera goes in towards the face on a long note and before a drop, and back at the drop.
- Each song starts with a different picture of the artist. The picture on the screen does not change because more came in.
- White clothes on who is cut out are taken down to a light grey, so that the words stay the lightest thing. It is done softly over a whole
  area, never point by point, so that a hand or a nose has no patches. A word does not lose its whole last letter either, and the tail of a large letter stays off the row under it.
- On the Video view the show stands in the video itself, behind the people in it; the video is the page, and there is no pink page over it.
- The show's other pages: the band (one word, as heavy as the voice), a fight of two voices, a line that is loved, the way into the
  next song. Each covers the whole page or none of it, comes and goes behind the slash, and says nothing that the sound does not.
- A pink slash goes through each word as it is sung. In the show each letter turns pink when the slash has gone past it, and
  not before: the letter under the slash is light. On the pink page the words stay black and light. In the show a letter may stretch upwards on a held note, but only where
  the word's own time is known.
- In a chorus the page is pink, with black words behind the singer and light words in front. It comes and goes along the
  slash. This is the only page in the accent colour. A song that is nearly all chorus has no pink page.
  Without somebody cut out there is no pink page either: the picture stays, and only the slash goes over it. The picture does
  not change by itself while the page is pink.
- Times are written as in the player: `3:07`.

### Music: Discover

- One artist over the whole screen, never a wall of faces: why they are here (40, light), the name on one line (84 to 190, heavy),
  the facts, two lines of their story, the song. Every line has its place; one that is missing leaves it empty.
- The page is heard. The chorus of the best known song starts by itself, and what played before goes on where it was afterwards.
- OK adds them, Right is the next, Down goes on with artists like this one, Up plays another song. The page says so at its foot,
  and never goes away as a gallery does. Whoever is added gets one slash in the accent colour over the whole page.
- On the page of an artist who is not in the library, "Add to the library" is in focus first. "Live videos" is the last of those words and opens a list. In Find, Right adds whoever made the row.

### The Underground

- One picture over the whole screen, the words at the left, and what can be done as a line of words at the foot (58, smaller for a long line).
  In a list the title in focus is a heading (120, smaller by length) with its facts under it; the others are 52, light.
- The depth is one number, 320 heavy, with a line under it. A mark stands where the name of the depth changes, and the pink slash is the depth.
- A depth is always said with what it was measured against ("Relative to 298 films by votes on TMDB"). Where it was not measured the page says
  so, and gives no number for it. A reason says what ties a title to the one before, never that somebody liked it.
- Left and Right are the words at the foot, OK does the heavy one. On a page of values they change the value, and Down goes to the foot.
- A surprise shows no name, no picture and no hint until "Reveal title": in its place a flat curtain with the slash. It never starts before its
  name was there, because OK never starts what is not named (6. Keys).

### Music: the player outside Music

- At rest it is a pink line on the bottom edge (8 px, the rest of the song 3 px at 40%), at half strength while the music
  does not play. No name, no buttons. A new song says its name under the clock (34) for 6 seconds: that is the one place
  where no page has words.
- Opened it is a page of its own over the artist's picture, never a panel: the song large at the left, what can be done as a line
  of words, the next songs at the right, the progress at the foot. Nothing moves when the focus goes from the words to the queue.
- In Music itself the pages' own foot says what plays, and the key opens the Stage.

### Your year

- A page of the look: flat black, small type, the one accent. A picture stands at the right behind the slash, evenly darkened; covers
  and posters have square corners, no edge and no shadow.
- The words beside such a picture end before the slash (`YEAR_WORDS_WIDTH`). A long name makes the whole list smaller, never one
  row, and a long title goes on two lines and then gets smaller. Only when that is not enough is it cut.

### Music: all the details

A flat page for what is mostly words. A line of words at the top, the name under it, a list at the left (eight rows) and
what the row in focus is about at the right, in a box of one size. Left and Right are the words, Up and Down the rows. A
row that is a choice shows it at its end ("How long, 45 min"); OK opens the choices as a menu, on the one made. What is not
here is grey, and OK looks for it. A text that does not fit is cut at a sentence and has a row that opens it whole
(`FanartReader`, a page at a time). A map or a line of years is drawn flat, with one pink thing in it.

### A title's full page and Sources

- It opens on the title with Play first, because Play is the way to the sources. Only from "Details" or "Episodes" on Home's
  own page of the title does it open on its places at once (`ShelfHomeMemory.detailsPageSeen`).
- Places side by side, as Live TV: one line at the top (size 39), Left and Right between them, Up and Down in the list.
- Facts: one line for each person, with all they did ("directed and wrote it"). In a title's menu what takes something away stands last.
- An episode's still is shown only once the episode was started; before that, the series' own picture.
- The number in focus stands at the right, as tall as the list, in weight 200: it is a picture, not a word in focus.
- Faces are slices that lean like the slash (113 over 1080). The open one stands beside the pink slash; on a person's page
  it is alone at the left and the words are on the flat page.
- Sources: lines that say the same are one, and the others are under OK held ("Another copy"). What is far too large for its length says
  Pack in the place of its size. The first line says "Best match" over it while the list is in its own order. The last line in sight
  is dim while there are more.
- The app's own order is by picture: 4K, 1080p, 720p, then the rest, whichever add-on found it; a pack or a film shot in a cinema comes after.
- What is compared is in columns, on every line (Sources: size first and largest, because it differs most, then quality, where it comes from, sound, language). What is only about the one in
  focus is at the foot. A source that cannot start now is at half strength and comes last.

### The Curator

- A page is where you are, one small line, one very large thing (150 at most, on two lines, as large as fits without a broken word), light words (36 to 50) in a column
  of 900, and what can be done as a line of words at the foot (62 heavy in focus, 50 light). The foot scrolls, so the word in focus is always whole.
- Its list has four rows in sight. The one in focus is open: the title heavy, its hook or its facts under it. Up and Down are the rows, Left and Right the words at the foot.
- The Newsstand is a flat page: three covers with 30 between them and square corners, the one in focus the widest. Down goes to the words at the foot, Up back.
- What the form says about a request (preparing, too few titles, the plan's limit) stands in the place of its large line; the form itself never moves.
- Between its pages goes the slash; Up and Down on a pick are Depth. With Music's "less motion" on, pictures only fade.

### The Intelligent guide

- The pages of Read the Room again (one large thing, rows from 60, a line of words), under "Live TV / <the page>". Titles and times are the guide's own, never drawn into a picture.
- A line that has nothing to change lets Left and Right go to the words at once; Down from the last line does too, and Up comes back to the same line.
- The word that is Remind me before the start is Watch after it, in the same place. What does something says so; being on it does nothing.
- The picture is that of the programme in focus. Pages of values, of a question and of a change are flat black.

### Matchday

- One match, under "Sport / <the page>": the score stands beside the clock on every page, one large thing (150, or 124 with more under it), light words, lines of two parts, and a line of words at the foot.
- The first page follows the match by itself; every other page stays where the viewer put it. The word in focus is kept by name.
- An eleven is circles with numbers on thin pitch lines, attacking upwards, and the same names stand in the list at the left. The keeper is a ring. A statistic is one line cut where one side ends: accent, a gap, and light at 0.4, so that it is right with a white accent.
- Whose facts these are stands at the bottom right, small, with the time. A late score has its time in place of the minute.

### The Morning After

- A magazine on the look: one picture evenly darkened, light words in a column of 1010, facts with slashes, the clock top right and the issue beside it. No gradient, although its design studies have one.
- **Its large words are Playfair Display, and nothing else in Nuvio is**: 110 to 150, a minute 270. All other words are Inter, also in it.
- A locked page is empty seats, the fixture and the words to choose from. No picture in the magazine shows a person or an outcome.
- Reading: Left and Right turn the page, Up is Contents, OK is More, Down goes into a list where there is one. The words at the foot say so and are never heavy then. Where something is chosen (locked, More) they are.
- What stands at the bottom right is the page and whose facts these are, with the time.

### Read the Room

- The page is where you are, one large thing (124 to 150 on one line, or two smaller ones), light words (40) in a column of 1010, rows from 60, and a line of words at the foot.
- On a page of titles the one in focus is open (its name 124, its facts 38, one line 34): Up and Down are the titles, Left and Right the words, OK does the heavy word.
- On a page of values Left and Right change the value, and Down from the last one goes to the words. What a value does stands once, over the words (34).
- Pages about people, moods and permissions are flat black, with no title's picture.

### Search, and a sentence to turn

- A line that is typed into is the heaviest thing on the page (170, 116 or 80 by length) with a pink caret; the letters under
  it are for a pad. A letter on a keyboard always goes to the line, wherever the focus is.
- While the line has the keys one letter is always heavy, also with a keyboard: the page always shows where you are.
- Results are slices that lean like the slash: the one in focus is 672 wide at the left, between two pink slashes, the others
  338. The title is under them, heavy only while the results have the keys. The page behind has the same picture at 0.38.
- Filters are a sentence, not a bar: each word is one filter in plain English ("from the 1990s", "on any service"). The word in
  focus is heavy, and what else it can be stands over and under it. Nothing narrows the results that the sentence does not say.
- While the next results are on their way the last ones stay, at a third of their strength: no empty frame, no spinner.

### Settings

- The front is a page of the look: the groups on one line (size 33, so all seven and Find fit), a group's pages as the list,
  one line about the page at the foot.
- A setting is its name, a pink slash and its value, one under the other, 80 apart. In focus the name is heavy and larger;
  the page moves under it, so it stays near the middle. No boxes, no lines between, no switches: On and Off are words.
- What a setting does stands once, at the foot (size 32, three lines), for the one in focus only.
- A slider's line shows on the row in focus only; its played part is pink.
- More than two choices open as the look's list in place of the page. Two just turn over.
- What a page draws itself is on a scale of 1.5, with small type 1.35 larger; the pink slash marks where the keys are.

### Menus, dialogs, messages and the bar

- No panels. The page behind goes to black at 0.96, so none of its words shows through, and the words stand at 140.
- A dialog's title is the only heavy thing in it besides the answer in focus. Answers are words on one line, pink slashes
  between them, Cancel first. A button in the text gets the slash beside it when it is in focus.
- Something has the keys as soon as it opens: a line to type on, else the first setting, else Cancel, or Done where the first
  answer would undo something.
- A line to type on is one line, 45% light, pink with the caret in it. Up and Down always leave it.
- From the mouse a menu is flat black at the pointer, one heavy word behind a pink slash; no icons, no edges.
- A message is one line on flat black under the clock, behind a pink slash.
- The bar: words across the top on flat black (not 0.96: the page has its own heavy words right behind it), 37 or smaller so that the clock keeps its corner. Only the top edge calls it.

- A value in a menu (your rating) changes with Left and Right, stands very large at the right, and OK saves it.
- What cannot be taken back asks in its own line of the menu ("sure? press OK again"); moving away forgets the question.
- A list that hangs off a control (`DropdownMenu`, `DropdownMenuItem` in `FanartDialogs.kt`): flat black, a word per line,
  heavy behind the slash. Import these in place of Material's.

### The player

- It is HTML (`player-ui/fanart.css`), on the same page of 1920, always dark: the film is behind it. The dark is flat black at
  one strength per place: 0.55 paused, 0.64 under a list, 0.36 while the subtitles must stay in sight. While the title and the tools
  show, the subtitles are away.
- One frame: where you are at the top left, the clock at the top right, the title above the line, the tools as words under it.
- The line: played is white and thick, the rest thin at 40%, real gaps at chapters, the accent where you are, and a small accent point over
  it for each note of the watch-along. One of the two always looks focused: the line (its mark is tall) or a word under it. Words that
  are not in focus are at 80%.
- A list puts the facts of every line beside it when two lines can have the same name (subtitles, sources).
- What is only a number (volume, speed, timing, a channel) is one number, 560 high, weight 200.
- An older panel keeps its contents and keys and is drawn by the last part of `fanart.css`: flat black from the left edge to a
  leaning pink line, so the film stays in sight. Where the keys are, the row's name is heavy behind the slash.
- What cuts in from outside the film (the next episode, faces) comes from the right, behind the pink slash.

### The way into a film

- While a film loads, the page of Sources stays: its picture at 45 percent, the title at the bottom left, one word and three
  slashes, and the clock. The title is where the player has it (284 over the foot, `FanartRules.titleSize` at 150), so nothing
  jumps. The X to close is there only while the mouse moves. No logo, no spinner. When the film is there the camera goes through a letter of the title (1.5 s), and what is
  inside the letters is the film itself, already playing. A Premiere goes through the title once, on its way to the hall.

### Premiere: the hall and its cards

- One hall, all black. Its walls are flat frames around the screen, each darker than the one before it, in the colour of what
  is on the screen; the curtain meets on the slash with a pink edge; the beam is two flat planes; seats and people are
  dark, with one thin lit edge. Each seat back and each pair of shoulders is one flat, dim colour, from the side of the picture
  that it stands at; heads stay black. No gradients, no glow, no grain.
- The screen is never empty: while something is looked up, the film's art that the curtain opened on stays there. A wait is
  shown as one (darker, three slashes) only after a few seconds.
- A card lights the hall with the picture behind its words. Nothing on the screen may leave the screen's edges.
- A row nearer to you leaves the picture faster than the screen grows.
- Cards are laid out once on 1920 x 1080 and only scaled (`PremiereCanvas`), because the hall's screen is smaller than the
  television. While a card is up the camera is nearer; for a video it is at the seat, since a video's window must not move.
- Words on a card are at least 50 units high, facts from 54. One thing is very large: the number, the certificate or the title.
- The official rating symbols and the era idents keep their own looks.
- A Premiere's own trivia stands at the left, in a column of 900, so that the subject of the picture stays free: one number (330) or heading
  (124 or 96) over light words. The film is named at the top left. What can be done is a line of words at the foot, 62 heavy in focus and 50
  light. An answer comes in the place of the heading, and is nowhere on the page before that. The clock is only there without the hall.

## 7. Motion (`FanartMotion`)

1. What a key moves is a spring (`FanartGlide`, `FanartChase`, `fanartSpring()`): it keeps its speed, so a held key is one
   movement. Never a tween for it, and never `LaunchedEffect(target) { animateTo }`: that ends the old movement first, and
   its speed with it. Fades are 300 ms.
2. **One number moves a list** (`rememberFanartPosition`). Weight, size and place all follow it, so a new key turns the
   movement round at once and nothing jumps.
3. Art is of what the word or page is about: artists for Music, videos for YouTube, programmes for Live TV. No film stands in for them; with no picture
   the page is dark. The new picture comes in only when it has loaded, over the old one. Never a black frame, and never two versions of one photograph
   through one another: a title keeps the picture it starts with, and what comes by itself waits until a cut is over. What lies beside the title in
   focus is decoded ahead.
4. **A key has its own cut** (`FanartCuts.kt`; Nick, 23 Dec, after the motion lab): Up and Down are Depth, Left and Right
   the pink Slash, which takes the words with it. Into a word and back is Dive. The slideshow takes turns with Slices,
   Doors and Dive. A picture that changes by itself only fades (Settle).
   - It is so on every screen. In a row that is gone through one by one (Strip, Search's results) Left and Right are Depth
     too: the slash is for another list, not for the next title.
   - Each screen has one `FanartCutter`. `plan` is for the picture alone; `start(quick = true)` is for a whole page, and does not
     wait when the picture stays. Words that change are a `FanartCutHost`; a part that comes or goes is `fade(on).withCut(on, cuts)`.
   - Where a flat page comes in over a picture, what stands on both (tabs, clock) is drawn once in each ink, cut by the same slash.
   - Where only a part of a page changes (an album's right half, the word lists of All the details, a wall of covers), it fades.
5. A title's page opens out of the list: its name flies to its place, the others part, the lines are dealt out. Back is
   the same movement the other way. The list leans like the slash with its speed, a row further away follows later, and the
   end of a list gives a little.
6. A fade is a `FanartAlpha`, read while drawing (`Modifier.alpha(it)`, or `.value` inside `graphicsLayer`). A Float read
   in the composition composes the whole page for every frame.
7. The gallery drifts slowly, and changes title every 20 seconds.
8. Nothing moves or resizes because of content: a missing line keeps its place.

## 8. The show (`features/show`)

New features and the first setup are the one place where the look may show off. The rules above still hold: four inks, no gradient, Inter, the slash. What is its own:
a feature that is off has a picture without colour, and gets it with the switch; the way to the next page goes through the letters of its name; the accent may fill the page for a moment.

## Check before you finish a screen

1. Only the four inks, no gradient, no box, no rounded corner.
2. Only Inter, only the four weights, the sizes above.
3. One thing in focus, and its weight says so.
4. A very bright picture and a very long title have been tried.
5. OLED and Light, if it is a flat page.
6. Every key does something at once; Back goes one place up.
7. No missing value, code or tool name shows.
