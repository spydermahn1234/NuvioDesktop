<div align="center">

# Nuvio HTPC: Spyder

A Windows media centre for the big screen: films, series, live TV, YouTube and music, in one look.

[Download](https://github.com/spydermahn1234/NuvioDesktop/releases/tag/Nightly) · [What is new](CHANGELOG.md) · [Phone remote](remote-android/README.md) · [Design rules](DESIGN.md)

</div>

This is the `Spyder` branch: Nick's own version of [Nuvio HTPC](https://github.com/UmbraProjects/Nuvio-HTPC) by UmbraProjects,
which is built on [Nuvio](https://github.com/NuvioMedia/NuvioDesktop). It has its own look and many features that the original
does not have. It is not affiliated with the Nuvio team. If you want the original, get it from
[UmbraProjects](https://github.com/UmbraProjects/Nuvio-HTPC/releases/latest).

Many features are off until you turn them on in Settings, and some are not yet tested on a TV. [CHANGELOG.md](CHANGELOG.md) says which.

## The look

One picture fills the screen, and the words sit on it. There are no boxes, no panels and no gradients. Every page uses the same
type, the same slash and one accent colour, which you can change. The whole app works with a remote, a gamepad, a keyboard, a mouse
or your phone. There is an OLED black page and a light page, and Home has several views.

## Watch

- **Films and series** from the add-ons that you install, with Trakt, SIMKL, MDBList and Nuvio Sync for your history.
- **Play or Premiere.** Play goes straight to the film. Premiere makes an evening of it: a cinema with an audience, trailers,
  trivia and a quiz, then a ticket and "What next" at the end.
- **What to watch** helps you to choose: three questions, a coin toss, a knockout, "ends by" and more. *Read the Room* plans a
  whole evening around your finish time.
- **Discover** has your own search as a sentence, *The Curator* (a magazine of films, series and albums) and *The Underground*
  (how little known the results are to be).
- **Extras while you watch:** notes that pop up, a catch-up before an episode, an explanation of the ending, an intermission and a
  sleep check.

## Live TV

- M3U, Xtream and XMLTV guides, with a full guide, favourites and catch-up where your provider has it.
- **Pick for me** answers "what is on?" from the guide, and the *Intelligent guide* plans an evening of whole programmes.
- **Fewer channels** cuts a list of thousands to the countries, languages and kinds that you want.
- Live scores, reminders, and subtitles for films on live channels.
- In development: *Matchday* and *The Morning After*, pages for Manchester United matches.

## Music

- Your library, albums, artists and radio from YouTube Music, and from a music add-on if you have one.
- **The Stage** turns the lyrics into a show. The words fill the screen, the singer stands among them, and drops, long notes and
  quiet parts each have their own effect.
- **Inside the video:** the words stand in the music video itself, behind the people who move in it.
- **Lyrics that follow the video,** also when it has a longer intro or a scene that the song does not have.
- **The band:** each song is split into voice, drums, bass and the rest while it plays.
- Pop-up facts about the song, *Discover* for new artists, vinyl mode with sides to turn, and your year in review.

## The player

- mpv with HDR, audio passthrough, SVP, anime shaders and colour profiles, or your own mpv configuration.
- Stream scoring, automatic failover to the next source, and built-in Usenet.
- Automatic subtitle sync, seek thumbnails and skip for intros and credits.

## The room

- **Phone remote:** an [Android app](remote-android/README.md) with a touchpad, your library, lyrics and the queue. It can also wake
  the PC.
- **Lights:** WiZ and Govee lights can dim for a film, move with the music and flash for a goal.
- Voice control, a screensaver, casting and watch parties.

## Install

You need 64-bit Windows.

1. Open the [Nightly release](https://github.com/spydermahn1234/NuvioDesktop/releases/tag/Nightly) and download
   `NuvioHTPC-portable.zip`.
2. Extract it to any folder.
3. Start `Nuvio.exe`. A setup guide opens the first time.

There is no installer. Copies on the Nightly channel update themselves. The Nightly can be older than this branch: its title shows the
commit that it was built from. To get the newest code, build it yourself.

**For the music show:** a graphics card is needed for *The band* and *Inside the video*. The models download by themselves the first
time. The two were made and measured on an RTX 3060 Ti at 4K.

## Optional accounts and keys

Nuvio works without these. Add them in **Settings > Keys**, or on the page that the table names.

| For | You need |
|---|---|
| More artwork and details | A TMDB key |
| Scores from IMDb, Rotten Tomatoes and others | An MDBList key |
| Pop-up facts about songs | A free [Genius](https://genius.com/api-clients) client access token |
| More artist pictures | A fanart.tv key |
| Recaps, trivia, The Curator and other AI features | A ChatGPT Plus or Pro plan, or an API key (**Settings > Discover > AI**) |

## Build it yourself

You need Windows, Git and JDK 21. The player also needs native parts (libmpv, WebView2 and others).
[windows-build.yml](.github/workflows/windows-build.yml) has every
step in order, and the options for the last one, `gradlew.bat :composeApp:createReleaseDistributable`.

## Your own studios and directors

Nuvio marks titles from well-known studios and directors. To add your own, put a file named `hero_discovery.json` in
`%LOCALAPPDATA%\NuvioHTPC\Badges`, and start Nuvio again. In portable mode the `Badges` folder goes in the `data` folder beside
`Nuvio.exe`.

```json
{
  "version": 1,
  "mergeWithDefaults": true,
  "studios": { "Janus Films": "Janus Films" },
  "directors": { "Akira Kurosawa": "A. Kurosawa" }
}
```

The left side is the name as the title's details give it. The right side is the short name that Nuvio shows. Set
`mergeWithDefaults` to `false` to use only your own list.

## Problems

This is a personal version. Please do not report its problems to UmbraProjects or to the Nuvio team: they did not make these
changes. The log is `nuvio.log`, in `%LOCALAPPDATA%\NuvioHTPC\logs` (portable mode: `data\logs`). Read it before you share it. It can hold
the names of titles and the addresses of streams.

## Credits

- [UmbraProjects](https://github.com/UmbraProjects/Nuvio-HTPC), who makes Nuvio HTPC, the base of this branch.
- Everyone who works on [Nuvio](https://github.com/NuvioMedia/NuvioDesktop).
- [Copacetic](https://github.com/realcopacetic/skin.copacetic), a Kodi skin by realcopacetic, which the look follows. Its designs are
  under CC BY-NC-SA 4.0, and none of its code or image files are used here.
- Deigue, for pull requests, advice and a large amount of testing.
- Slokker, whose GoatTV is the basis of live TV, and who makes the [Linux version](https://github.com/iamSlokker/NuvioDesktop-Linux) of Nuvio HTPC.
- Allesc, developer of Stremio Kai, for the colour presets and anime shaders.
- The models in the music show: [Beat This!](https://github.com/CPJKU/beat_this),
  [Demucs](https://github.com/adefossez/demucs), [Robust Video Matting](https://github.com/PeterL1n/RobustVideoMatting),
  [BiRefNet](https://github.com/ZhengPeng7/BiRefNet), [Depth Anything V2](https://github.com/DepthAnything/Depth-Anything-V2) and
  [Whisper](https://github.com/ggml-org/whisper.cpp).

See [LICENSE](LICENSE) and [licenses](licenses) for the terms.

## Legal

Nuvio functions solely as a client-side interface for browsing metadata and playing media provided by user-installed extensions and/or user-provided sources. It is intended for content the user owns or is otherwise authorized to access.

Nuvio is not affiliated with any third-party extensions, catalogs, sources, or content providers. It does not host, store, or distribute any media content.

For comprehensive legal information, including our full disclaimer, third-party extension policy, and DMCA/Copyright information, please visit our [Legal & Disclaimer Page](https://nuvioapp.space/legal).
