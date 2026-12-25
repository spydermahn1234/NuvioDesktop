
// ================================================================================================
// fork:fanart-look - the player in the fan-art look (RELEASE.md phase 5, DESIGN.md). Joined to the end of controls.js by
// NativePlayerBridge, so it reads that file's state and helpers and answers with the same events: Kotlin has one player,
// whatever it looks like. The old controls stay under it, hidden, for the other layouts and for the panels it borrows
// (watch party, stream info, timestamps, colour, the player menu, YouTube's comments).
//
// The keys (Nick, Dec 23): OK pauses; Down goes to the tools; Up asks who is on the screen; Left and Right seek. Back closes
// what is open, and leaves the player only from the picture itself.
// ================================================================================================
window.fanartHud = (() => {
  if (isHeroTrailerSurface || isPreshowSurface || isChromelessSurface) return null;

  const ROW = 84;
  const SEEK_VIEW_MS = 2400;
  const SKIP_OWNS_OK_MS = 12000;
  const TOOLS_IDLE_MS = 8000;
  const CELL_MS = 30000;
  const SPEEDS = [0.5, 0.75, 1, 1.1, 1.25, 1.5, 1.75, 2, 2.5, 3];

  const make = (tag, className, parent) => {
    const el = document.createElement(tag);
    if (className) el.className = className;
    if (tag === "button") { el.type = "button"; el.tabIndex = -1; }
    if (parent) parent.appendChild(el);
    return el;
  };
  const put = (el, text) => { const value = String(text ?? ""); if (el.textContent !== value) el.textContent = value; };
  const css = (el, name, value) => { if (el.style[name] !== value) el.style[name] = value; };
  const on = (el, name, value) => { if (el.classList.contains(name) !== Boolean(value)) el.classList.toggle(name, Boolean(value)); };
  const clampTo = (value, low, high) => Math.max(low, Math.min(high, value));
  const wrap = (value, count) => ((value % count) + count) % count;
  const two = value => String(value).padStart(2, "0");

  // ---- The page ----------------------------------------------------------------------------------
  const layer = make("div", "fan", root);
  layer.id = "fanartHud";
  layer.setAttribute("aria-label", "Player");
  const dim = make("button", "fan-dim", layer);
  dim.setAttribute("aria-label", "Back");
  const page = make("div", "fan-page", layer);
  const views = Object.fromEntries(["about", "hud", "list", "seek", "next"].map(name => [name, make("div", `fan-view fan-${name}`, page)]));

  const hudHead = make("div", "fan-head", views.hud);
  const hudTitle = make("h2", "fan-title", views.hud);
  const hudFoot = make("div", "fan-foot", views.hud);
  const hudWords = make("div", "fan-words", views.hud);

  const listTabs = make("div", "fan-tabs", views.list);
  const listFoot = make("p", "fan-listfoot", views.list);
  const listWindow = make("div", "fan-window", views.list);
  const listRows = make("div", "fan-rows", listWindow);

  const seekHead = make("div", "fan-seekhead", views.seek);
  const seekTime = make("span", "fan-seektime", seekHead);
  const seekSlash = make("span", "fan-slash", seekHead);
  seekSlash.textContent = "/";
  const seekJump = make("span", "fan-seekjump", seekHead);
  const seekStrip = make("div", "fan-strip", views.seek);
  const seekFoot = make("div", "fan-foot", views.seek);

  const faces = make("div", "fan-faces", views.about);
  make("div", "fan-cut", views.about);
  const seenLine = make("p", "fan-seen", views.about); // fork:seen-people

  const nextArt = make("div", "fan-nextart", views.next);
  const nextImage = make("img", "", nextArt);
  nextImage.alt = "";
  nextImage.addEventListener("error", () => { nextImage.style.visibility = "hidden"; });
  nextImage.addEventListener("load", () => { nextImage.style.visibility = ""; });
  make("div", "fan-cut", views.next);
  const nextCount = make("div", "fan-nextcount", views.next);
  const nextWords = make("button", "fan-nextwords", views.next);
  const nextFacts = make("p", "", nextWords);
  const nextTitle = make("h2", "", nextWords);
  const nextHint = make("p", "fan-small", nextWords);
  const nextLine = make("div", "fan-nextline", views.next);
  const nextFill = make("div", "", nextLine);

  // The line: the played part white and thick, the rest thin and dim, gaps where chapters and openings begin, the accent where
  // you are, and a point over it for each note of the watch-along (Nick, Dec 25). Shared by two views.
  const line = make("button", "fan-line", page);
  line.setAttribute("aria-label", "Seek");
  const lineTrack = make("span", "fan-line-track", line);
  make("i", "fan-line-all", lineTrack);
  const lineFill = make("i", "fan-line-fill", lineTrack);
  const lineNotes = make("span", "", line);
  const lineMark = make("i", "fan-line-at", line);

  const clock = make("div", "fan-clock", page);
  const clockHour = make("b", "", clock);
  const clockMinute = make("span", "", clock);
  const big = make("div", "fan-big", page);
  const skip = make("button", "fan-skip", page);
  const note = make("div", "fan-note", page);
  // What the film is rated for, at its start. Under "Playing" and always there, so nothing moves when the words come or go.
  const guide = make("div", "fan-guide", page);

  const layout = () => {
    const width = Math.max(1, window.innerWidth);
    const height = Math.max(1, window.innerHeight);
    const scale = Math.min(width / 1920, height / 1080);
    page.style.width = `${Math.round(width / scale)}px`;
    page.style.height = `${Math.round(height / scale)}px`;
    page.style.transform = `scale(${scale})`;
    document.documentElement.style.setProperty("--fan-zoom", String(scale)); // the old panels, fanart.css
  };
  layout();

  // ---- What it knows -----------------------------------------------------------------------------
  // s: play (nothing is open), tools (on the row of words), list (a tool's list), seek, about.
  const F = { s: "play", tool: 0, sub: "", at: {}, resume: false };
  let enabled = false;
  let owning = false;
  let reported = null;
  let seekFrom = 0;
  let seekAt = 0;
  let seekTimer = 0;
  let dragging = false;
  let bigVolume = "";
  let bigTimer = 0;
  let idleTimer = 0;
  let skipSince = 0;
  let skipKey = "";
  let sentFor = "";
  let sentTimer = 0;
  let channelsPlaced = false;
  let old = false;

  const iptv = () => state.iptv || null;
  const isLiveNow = () => Boolean(iptv()) && !iptvRecording();
  const paused = () => !displayedIsPlaying() && !state.isLoading && Number(state.durationMs) > 0;

  /** The look can be drawn: the player fills its place, nothing covers it, and it is not locked. */
  const usable = () => Boolean(
    state.fanartHudEnabled && hasReceivedPlayerControls && !state.heroTrailerMode && !isCompactPlayerUi() && !state.watchPage &&
    !state.isLocked && !state.postShowInput && !playbackErrorText() && !isOpeningOverlayActive(),
  );
  /** One of the old panels is up, borrowed: it has the keys and the screen until it closes. */
  const oldOpen = () => Boolean(activeModal || contextMenuOpen || colorGradePanelOpen || subtitleHexField || choiceCardEl);

  // ---- Words -------------------------------------------------------------------------------------
  const slashed = (el, parts) => {
    // [text, weight class] parts with the pink slash between them.
    const key = JSON.stringify(parts);
    if (el.dataset.key === key) return;
    el.dataset.key = key;
    el.replaceChildren(...parts.filter(part => part && part[0]).flatMap((part, index) => {
      const word = document.createElement("span");
      word.className = part[1] || "";
      word.textContent = part[0];
      if (!index) return [word];
      const slash = document.createElement("span");
      slash.className = "fan-slash";
      slash.textContent = "/";
      return [slash, word];
    }));
  };
  const minutes = ms => {
    const total = Math.max(0, Math.round(ms / 60000));
    if (total < 1) return `${Math.max(0, Math.round(ms / 1000))} s`;
    const rest = `${total % 60} ${total % 60 === 1 ? "min" : "mins"}`;
    return total < 60 ? rest : total % 60 ? `${Math.floor(total / 60)} h ${rest}` : `${total / 60} h`;
  };
  const clockParts = date => {
    const parts = playerClockFormatter.formatToParts(date);
    const of = type => (parts.find(part => part.type === type) || {}).value || "";
    // "00:19" as on every other page; a 12-hour clock has no zero in front.
    return [of("dayPeriod") ? of("hour") : of("hour").padStart(2, "0"), of("minute")];
  };
  const episodeCode = text => {
    const match = /S\s*0*(\d+)\s*[:.\- ]?\s*E\s*0*(\d+)/i.exec(String(text || "")) || /Season\s+(\d+)\D+Episode\s+(\d+)/i.exec(String(text || ""));
    return match ? `S${match[1]} E${match[2]}` : "";
  };
  const withoutCode = text => String(text || "").replace(/^\s*S\s*0*\d+\s*[:.\- ]?\s*E\s*0*\d+\s*[\s•·:|,–-]*/i, "").trim();
  const position = () => {
    const recording = iptvRecording();
    const at = F.s === "seek" ? seekAt : Math.max(0, Number(state.positionMs) || 0);
    return at + (recording ? recording.offset : 0);
  };
  const duration = () => { const recording = iptvRecording(); return recording ? recording.duration : Math.max(0, Number(state.durationMs) || 0); };

  // ---- The tools ---------------------------------------------------------------------------------
  const tools = () => {
    const live = iptv();
    const list = [];
    if (live) list.push(["channels", live.channelsLabel || "Channels"], ["groups", "Groups"]);
    list.push(["subtitles", "Subtitles"], ["audio", "Audio"]);
    if (!isLiveNow()) list.push(["speed", "Speed"]);
    list.push(["picture", "Picture"]);
    if (normalizeItems(state.playlistPeekItems).length) list.push(["playlist", "Playlist"]);
    if (state.showEpisodes && !live) list.push(["episodes", state.isYouTubeVideo ? state.episodesLabel || "Related" : "Episodes"]);
    if (state.showSources) list.push(["sources", state.isYouTubeVideo ? state.sourcesLabel || "Comments" : "Sources"]);
    list.push(["more", "More"]);
    return list;
  };
  const toolId = () => { const list = tools(); return (list[clampTo(F.tool, 0, list.length - 1)] || ["more"])[0]; };
  const toolIndex = id => tools().findIndex(tool => tool[0] === id);

  /** Runs one of the old panels, driven by the keys; the look steps aside until it closes. */
  const borrow = open => {
    leaveTool();
    F.s = "play";
    F.sub = "";
    lastHudInput = "keyboard";
    open();
    if (keyboardPanelMode !== "controls" && keyboardPanelMode !== "sources" && keyboardPanelMode !== "episodes") enterBarNav();
  };

  const tell = (field, value, type, number) => { state = { ...state, [field]: value }; send(type, number); };
  const cycle = (labels, current, type, field) => {
    const at = labels.findIndex(label => label.toLowerCase() === String(current || "").toLowerCase());
    const next = wrap(at + 1, labels.length);
    tell(field, labels[next], type, next);
  };
  const onOff = value => (value ? "on" : "off");

  /** "4K Dolby Vision", "14.2 GB, Atmos": a source in few words, from whatever the add-on wrote. */
  const sourceWords = item => {
    const all = [item.label, item.subtitle, ...normalizeItems(item.badges).map(badge => badge.name)].filter(Boolean).join(" ");
    const resolution = /\b(2160p?|4k|uhd)\b/i.test(all) ? "4K" : (/\b(1440|1080|720|576|480)[pi]\b/i.exec(all) || [])[0] || "";
    const range = /\b(dv|dovi|dolby[ .]?vision)\b/i.test(all) ? "Dolby Vision" : /\bhdr10\+|hdr10plus/i.test(all) ? "HDR10+" : /\bhdr(10)?\b/i.test(all) ? "HDR" : "";
    const size = /(\d+(?:[.,]\d+)?)\s*(GB|MB|GiB|MiB)\b/i.exec(all);
    const sound = /\batmos\b/i.test(all) ? (/\btrue-?hd\b/i.test(all) ? "TrueHD Atmos" : "Atmos")
      : /\btrue-?hd\b/i.test(all) ? "TrueHD" : /\bdts[- :]?x\b/i.test(all) ? "DTS:X" : /\bdts[- .]?hd\b/i.test(all) ? "DTS HD"
        : (/(?:^|\D)([257]\.1)(?!\d)/.exec(all) || [])[1] || "";
    const first = String(item.label || "").split("\n").map(part => part.trim()).find(part => /[\p{L}\p{N}]/u.test(part)) || "Unknown quality";
    const words = [resolution && resolution.toLowerCase().replace("4k", "4K"), range].filter(Boolean).join(" ");
    return {
      t: words || first.replace(/^[^\p{L}\p{N}]+/u, "").slice(0, 40),
      m: [size ? `${size[1]} ${size[2].toUpperCase().replace("IB", "B")}` : "", sound, item.addonName].filter(Boolean).join(", "),
      foot: [item.label, item.subtitle].filter(Boolean).join("  ").replace(/\s+/g, " ").slice(0, 150),
    };
  };

  const subtitleRows = () => {
    const nativeTracks = normalizeTracks(state.subtitleTracks);
    const addons = normalizeItems(state.addonSubtitleItems);
    const addonOn = addons.some(item => item.isSelected);
    const selected = new Map(nativeTracks.map(track => [Number(track.index) || 0, Boolean(track.selected)]));
    const own = state.builtInSubtitleFilterActive
      ? normalizeItems(state.builtInSubtitleItems).map(item => ({
        ...item, language: item.languageLabel, selected: selected.has(Number(item.index) || 0) ? selected.get(Number(item.index) || 0) : item.isSelected,
      }))
      : nativeTracks;
    const rows = [{
      id: "off", t: "Off", on: !addonOn && !own.some(track => track.selected), go: () => send("selectBuiltInSubtitleTrack", -1),
    }];
    own.forEach(track => {
      const label = track.label || track.language || `Subtitle ${(Number(track.index) || 0) + 1}`;
      rows.push({
        id: `b${track.index}`, t: label, m: [String(track.language || "").length > 3 && track.language !== label ? track.language : "", "in the file"].filter(Boolean).join(", "),
        on: Boolean(track.selected) && !addonOn, go: () => send("selectBuiltInSubtitleTrack", Number(track.index) || 0),
      });
    });
    addons.forEach(item => {
      const label = item.languageLabel || item.display || "Subtitle";
      rows.push({
        id: `a${item.id || item.index}`, t: label, on: Boolean(item.isSelected),
        m: [item.display && item.display !== label ? item.display : "", item.addonName, item.isAutoSynced ? "matched to the voices" : ""].filter(Boolean).join(", "),
        go: () => send("selectAddonSubtitle", Number(item.index) || 0),
      });
    });
    if (state.isLoadingAddonSubtitles) rows.push({ id: "wait", t: "Looking for more", go: () => {} });
    else if (!addons.length) rows.push({ id: "fetch", t: "Look for more", m: "from your add-ons", go: () => send("fetchAddonSubtitles", 0) });
    rows.push({ id: "timing", t: "Timing", m: delayText(), on: Number(state.subtitleDelayMs) !== 0, go: () => openSub("timing") });
    if (state.hasSelectedAddonSubtitle) {
      rows.push({ id: "match", t: "Match a line", m: "press OK when you hear one", go: () => { send("subtitleAutoSyncCapture", 0); openSub("match"); } });
    }
    rows.push({ id: "look", t: "Look", m: "size, colour and place", go: () => openSub("look") });
    return rows;
  };
  const delayText = () => {
    const tenths = Math.round((Number(state.subtitleDelayMs) || 0) / 100);
    return `${tenths > 0 ? "+" : tenths < 0 ? "−" : ""}${(Math.abs(tenths) / 10).toFixed(1)}`;
  };
  const audioRows = () => visibleAudioTracks().map(track => {
    const label = track.label || track.language || `Track ${(Number(track.index) || 0) + 1}`;
    const language = String(track.languageLabel || "");
    return {
      id: `t${track.index}`, t: label, m: language && language.toLowerCase() !== label.toLowerCase() ? language : "",
      on: Boolean(track.selected), go: () => send("selectAudioTrack", trackIndexValue(track)),
    };
  });
  const speedNow = () => parsedPlaybackSpeed();
  const speedText = value => `${value}`.replace(/(\.\d*?)0+$/, "$1").replace(/\.$/, "");
  const speedRows = () => SPEEDS.map(speed => ({
    id: `x${speed}`, t: speed === 1 ? "As it was made" : `${speedText(speed)} times`, on: Math.abs(speedNow() - speed) < 0.01,
    m: `ends at ${clockParts(new Date(Date.now() + Math.max(0, duration() - position()) / speed)).join(":")}`, big: `${speedText(speed)}×`,
    go: () => { state = { ...state, playbackSpeedLabel: `${speedText(speed)}x` }; send("setPlaybackSpeed", speed); },
  }));
  const pictureRows = () => {
    const shapes = resizeModeLabels();
    const said = { [shapes[0]]: "as it was made", [shapes[1]]: "fills the screen", [shapes[2]]: "larger", [shapes[3]]: "black bars cut off" };
    const hdr = ["Auto", "Always Tonemap", "Always Passthrough"].map((label, index) =>
      hudText(["player_hdr_mode_auto_label", "player_hdr_mode_always_tonemap_label", "player_hdr_mode_always_passthrough_label"][index], label));
    const colours = ["Neutral", "Cinematic", "Vivid", "Custom"].map(label => hudText(`player_color_profile_${label.toLowerCase()}_label`, label));
    return [
      { id: "shape", t: "Shape", m: said[state.resizeModeLabel] || state.resizeModeLabel, on: state.resizeModeLabel !== shapes[0], go: () => cycle(shapes, state.resizeModeLabel, "selectResizeMode", "resizeModeLabel") },
      { id: "hdr", t: "HDR", m: state.desktopHdrModeLabel === hdr[0] ? "by itself" : state.desktopHdrModeLabel, on: state.desktopHdrModeLabel !== hdr[0], go: () => cycle(hdr, state.desktopHdrModeLabel, "selectDesktopHdrMode", "desktopHdrModeLabel") },
      { id: "colour", t: "Colour", m: state.desktopColorProfileLabel === colours[0] ? "as it was made" : state.desktopColorProfileLabel, on: state.desktopColorProfileLabel !== colours[0], go: () => cycle(colours, state.desktopColorProfileLabel, "selectDesktopColorProfile", "desktopColorProfileLabel") },
      { id: "grade", t: "Your own colour", m: "set it by hand", go: () => borrow(() => setColorGradePanelOpen(true)) },
      { id: "svp", t: "Smooth motion", m: onOff(playbackInfo.svpInChain), on: playbackInfo.svpInChain, go: () => { playbackInfo = { ...playbackInfo, svpInChain: !playbackInfo.svpInChain }; send("keyboardCycleAnimeSvp", 0); } },
      { id: "anime", t: "Anime shader", m: state.desktopAnimeModeLabel || "off", on: !/^off$/i.test(state.desktopAnimeModeLabel || "off"), go: () => send("keyboardCycleAnimeMode", 0) },
      { id: "vsr", t: "RTX larger picture", m: onOff(state.rtxVsrEnabled), on: state.rtxVsrEnabled, go: () => tell("rtxVsrEnabled", !state.rtxVsrEnabled, "toggleRtxVsr", 0) },
      { id: "rtxhdr", t: "RTX HDR", m: onOff(state.rtxTrueHdrEnabled), on: state.rtxTrueHdrEnabled, go: () => tell("rtxTrueHdrEnabled", !state.rtxTrueHdrEnabled, "toggleRtxTrueHdr", 0) },
    ];
  };
  // Every season in one list, in order, the specials last: Up from an episode goes to the one before it.
  const episodeRows = () => normalizeItems(state.episodeItems).slice()
    .sort((a, b) => (Number(a.season) || 999) - (Number(b.season) || 999) || Number(a.episode) - Number(b.episode))
    .map(item => ({
      id: `e${item.index}`, t: withoutCode(item.title) || item.title || item.code, on: Boolean(item.isCurrent), faint: Boolean(item.isWatched) && !item.isCurrent,
      m: item.isCurrent ? "this one" : item.isWatched ? "watched" : item.fillerLabel || "", big: String(item.episode ?? ""),
      foot: Number(item.season) ? `Season ${item.season}` : "Specials",
      go: () => { if (item.isCurrent) { play(); return; } send("selectEpisode", Number(item.index) || 0); play(); },
    }));
  const streamRows = () => normalizeItems(state.episodeStreamItems).map(item => {
    const words = sourceWords(item);
    return { id: `s${item.index}`, ...words, go: () => { send("selectEpisodeStream", Number(item.index) || 0); play(); } };
  });
  const sourceRows = () => normalizeItems(state.sourceItems).map(item => {
    const words = sourceWords(item);
    return {
      id: `s${item.index}`, ...words, on: Boolean(item.isCurrent),
      go: () => { if (!item.isCurrent) send("selectSource", Number(item.index) || 0); play(); },
    };
  });
  const channelRows = () => normalizeItems((iptv() || {}).channels).map(channel => ({
    id: `c${channel.uid}`, t: channel.name, m: channel.nowTitle || "", on: Boolean(channel.playing), big: String(channel.num ?? ""),
    go: () => { if (!channel.playing) send("iptvPanelPlay", Number(channel.uid)); play(); },
  }));
  const groupRows = () => normalizeItems((iptv() || {}).groups).map(group => ({
    id: `g${group.index}`, t: group.name, m: String(group.count ?? ""), on: Boolean(group.selected),
    go: () => { channelsPlaced = false; iptvPickGroup(Number(group.index)); F.tool = toolIndex("channels"); F.at.channels = 0; },
  }));
  const playlistRows = () => normalizeItems(state.playlistPeekItems).map(item => ({
    id: `p${item.position}`, t: item.title, m: item.state === "current" ? "this one" : item.subtitle || "", on: item.state === "current", faint: item.state === "played",
    foot: state.playlistPeekTitle, go: () => { if (item.state !== "current") send("playlistJump", Number(item.position) || 0); play(); },
  }));
  const moreRows = () => {
    const rows = [{ id: "volume", t: "Volume", m: localMuted ? "muted" : `${Math.round(localVolume)}`, go: () => openSub("volume") }];
    if (iptv()) {
      const behind = Boolean(iptvRecording()) || iptvBehindLiveMs() > IPTV_LIVE_SLACK_MS;
      if (behind) rows.unshift({ id: "live", t: "Go to live", m: "", go: () => { iptvLiveBadge.click(); play(); } });
    } else if (state.showEpisodes && !state.isYouTubeVideo) {
      rows.push({ id: "bedtime", t: "Stop after this episode", m: onOff(state.stopAfterEpisode), on: state.stopAfterEpisode, go: () => tell("stopAfterEpisode", !state.stopAfterEpisode, "stopAfterEpisode", state.stopAfterEpisode ? 0 : 1) });
    }
    rows.push({ id: "pip", t: "Small window", m: "over your desktop", go: () => { play(); send("pictureInPicture", 0); } });
    if (!state.isYouTubeVideo) {
      if (!iptv()) rows.push({ id: "party", t: "Watch together", m: currentParty().active ? "a party is on" : "start a party", go: () => borrow(() => openPartyModal()) });
      rows.push({ id: "info", t: "What is playing", m: "the file, in numbers", go: () => borrow(() => openDockModal("streamInfo")) });
    }
    rows.push({ id: "numbers", t: "Numbers on the picture", m: onOff(mpvDiagnosticsEnabled), on: mpvDiagnosticsEnabled, go: () => window.nuvioToggleMpvDiagnostics() });
    rows.push({ id: "lock", t: "Lock the keys", m: "", go: () => { play(); send("lock", 0); } });
    if (state.showSubmitIntro) rows.push({ id: "times", t: "Report the opening’s times", m: "", go: () => borrow(() => openPlayerModal("submitIntro")) });
    rows.push({ id: "menu", t: "Everything else", m: "the player menu", go: () => { leaveTool(); F.s = "play"; window.nuvioOpenPlayerMenu(); } });
    return rows;
  };
  // A list whose Left and Right change the value; the subtitles stay in sight under it.
  const lookRows = () => {
    const style = state.subtitleStyle || {};
    const swatches = Array.isArray(state.subtitleColorSwatches) ? state.subtitleColorSwatches : [];
    const colour = swatches.findIndex(swatch => sameRgb(parseArgb(swatch), parseArgb(style.textColor)));
    const fonts = Array.isArray(state.subtitleFontFamilies) ? state.subtitleFontFamilies : [];
    const step = (id, t, m, less, more, isOn, dot) => ({ id, t, m, dot, on: Boolean(isOn), less, more, go: more });
    const flip = (id, t, value, type) => step(id, t, onOff(value), () => send(type, 0), () => send(type, 0), value);
    const rows = [
      step("size", "Size", String(style.fontSizeSp ?? ""), () => send("subtitleFontSizeDelta", -2), () => send("subtitleFontSizeDelta", 2)),
      step("place", "Height", String(style.bottomOffset ?? ""), () => send("subtitleBottomOffsetDelta", -5), () => send("subtitleBottomOffsetDelta", 5)),
    ];
    if (swatches.length) {
      const pick = by => send("subtitleTextColor", wrap((colour < 0 ? 0 : colour) + by, swatches.length));
      rows.push(step("colour", "Colour", "", () => pick(-1), () => pick(1), false, parseArgb(style.textColor).css));
    }
    if (fonts.length > 1) rows.push(step("font", "Letters", String(style.fontFamily || "as they come"), () => send("subtitleFontDelta", -1), () => send("subtitleFontDelta", 1)));
    rows.push(
      flip("edge", "Edge", style.outlineEnabled, "subtitleOutlineToggle"),
      flip("shadow", "Shadow", style.shadowEnabled, "subtitleShadowToggle"),
      flip("bold", "Bold", style.bold, "subtitleBoldToggle"),
      { id: "all", t: "Everything else", m: "the style panel", go: () => borrow(() => { selectSubtitleTab("Style", 2); openPlayerModal("subtitles"); }) },
    );
    return rows;
  };
  const matchRows = () => normalizeItems(state.subtitleAutoSyncCues).map(cue => ({
    id: `q${cue.index}`, t: String(cue.text || "").replace(/\s+/g, " ").slice(0, 60), m: cue.timeLabel, go: () => { send("subtitleAutoSyncCue", Number(cue.index) || 0); F.sub = ""; },
  }));

  const ROWS = { subtitles: subtitleRows, audio: audioRows, speed: speedRows, picture: pictureRows, episodes: episodeRows, sources: sourceRows, channels: channelRows, groups: groupRows, playlist: playlistRows, more: moreRows };
  const SUBS = { look: lookRows, match: matchRows };
  const listId = () => (F.s === "about" ? "about" : F.sub || toolId());
  const cast = () => (Array.isArray(state.pauseOverlayCast) ? state.pauseOverlayCast : []).filter(person => String(person?.name || "").trim());
  const rowsNow = () => {
    if (F.s === "about") return cast().map((person, index) => ({ id: `${index}${person.name}`, t: person.name, foot: person.role || "", go: () => play() }));
    if (F.sub === "timing" || F.sub === "volume") return [];
    if (F.sub === "streams") return streamRows();
    return (F.sub ? SUBS[F.sub] : ROWS[toolId()])();
  };
  const emptyWords = () => {
    const id = listId();
    if (id === "sources") return state.sourceIsLoading || sentFor !== "sources" ? "Looking for sources" : state.noStreamsLabel || "No sources found";
    if (id === "streams") return state.episodeStreamsIsLoading ? "Looking for sources" : state.noStreamsLabel || "No sources found";
    if (id === "episodes") return state.noEpisodesLabel || "No episodes";
    if (id === "match") return state.subtitleAutoSyncErrorMessage || "Reading the lines";
    if (id === "channels") return (iptv() || {}).channelsNote || "Reading the channels";
    if (id === "audio") return "No sound tracks";
    return "";
  };

  // ---- Going from place to place -----------------------------------------------------------------
  const openSub = name => { F.sub = name; F.at[name] = 0; if (name === "match") placeOnLine(); };
  let placeMatch = false;
  const placeOnLine = () => { placeMatch = true; };
  // Kotlin is asked for a list only when it is rested on, so passing by Sources does not start a search.
  const enterTool = () => {
    const id = toolId();
    window.clearTimeout(sentTimer);
    if (sentFor === id || (id === "groups" && sentFor === "channels") || (id === "channels" && sentFor === "groups")) { sentFor = id; return; }
    leaveTool();
    if (F.at[id] === undefined) {
      const chosen = rowsNow().findIndex(row => row.on);
      F.at[id] = Math.max(0, chosen);
    }
    if (id === "channels" || id === "groups") {
      sentFor = id;
      channelsPlaced = false;
      send("iptvPanelOpen", 1);
    } else if (id === "sources" || id === "episodes") {
      sentTimer = window.setTimeout(() => { sentFor = id; send(id, 0); render(); }, 250);
    }
  };
  const leaveTool = () => {
    window.clearTimeout(sentTimer);
    if (sentFor === "sources") send("sourcesPanelClosed", 0);
    if (sentFor === "channels" || sentFor === "groups") { resetIptvSearch(); send("iptvPanelOpen", 0); }
    sentFor = "";
  };
  const openTool = id => {
    const index = toolIndex(id);
    if (index < 0) return false;
    if (state.isYouTubeVideo && (id === "sources" || id === "episodes")) {
      borrow(() => window.nuvioOpenKeyboardPanel(id));
      return true;
    }
    F.tool = index;
    F.s = "list";
    F.sub = "";
    if (id !== "sources") delete F.at[id];
    enterTool();
    return true;
  };
  const play = () => {
    leaveTool();
    F.s = "play";
    F.sub = "";
    F.resume = false;
  };
  const setPlaying = wanted => { if (displayedIsPlaying() !== wanted) send("toggle", 0); };
  const openAbout = () => {
    if (!cast().length) return false;
    F.resume = displayedIsPlaying();
    F.s = "about";
    setPlaying(false);
    return true;
  };
  const closeAbout = () => { const resume = F.resume; play(); if (resume) setPlaying(true); };

  const skipShown = () => Boolean(state.skipPromptVisible && !state.skipPromptDismissed);
  /** For its first seconds the offer takes OK and Back; after that it stays, small, and OK pauses again. */
  const skipOwns = () => skipShown() && F.s === "play" && !paused() && Date.now() - skipSince < SKIP_OWNS_OK_MS;
  const nextShown = () => Boolean(state.nextEpisodeVisible && state.nextEpisodePlayable && F.s === "play" && !paused());

  const back = () => {
    if (F.s === "seek") { const from = seekFrom; endSeek(); if (from !== seekAt) sendScrubFinish(from); }
    else if (F.s === "about") closeAbout();
    else if (F.s === "list") {
      if (F.sub === "streams") { send("backToEpisodes", 0); F.sub = ""; }
      else if (F.sub) F.sub = "";
      else { leaveTool(); F.s = "tools"; }
    } else if (F.s === "tools") F.s = "play";
    else if (nextShown() && !state.playlistPeekTitle) send("dismissNextEpisode", 0);
    else if (skipOwns()) send("dismissSkipInterval", 0);
    else send("escapeBack", 0);
  };
  const ok = () => {
    if (F.s === "seek") { endSeek(); send("toggle", 0); return; }
    if (F.s === "tools") { openTool(toolId()); return; }
    if (F.s === "list" || F.s === "about") {
      if (F.sub === "timing" || F.sub === "volume") { F.sub = ""; return; }
      const rows = rowsNow();
      const row = rows[clampTo(F.at[listId()] || 0, 0, rows.length - 1)];
      if (F.s === "about") closeAbout();
      else if (row) row.go();
      return;
    }
    if (nextShown()) send("playNextEpisode", 0);
    else if (skipOwns()) send("skipInterval", 0);
    else send("toggle", 0);
  };
  const volumeBy = by => {
    adjustLocalVolume(by);
    send("volumeDelta", by / 100);
  };
  const seekBy = by => {
    if (isLiveNow()) {
      send(by < 0 ? "keyboardSeekBack" : "keyboardSeekForward", 0);
      revealChromeForPlaybackInteraction();
      return;
    }
    if (F.s !== "seek") { seekFrom = Math.max(0, Number(state.positionMs) || 0); seekAt = seekFrom; }
    F.s = "seek";
    seekAt = clampTo(seekAt + by * seekStepSeconds() * 1000, 0, Math.max(0, Number(state.durationMs) || 0) || Number.MAX_SAFE_INTEGER);
    send(by < 0 ? "keyboardSeekBack" : "keyboardSeekForward", 0);
    holdSeek();
  };
  const holdSeek = () => {
    window.clearTimeout(seekTimer);
    seekTimer = window.setTimeout(() => { if (F.s === "seek" && !dragging) { endSeek(); render(); } }, SEEK_VIEW_MS);
  };
  const endSeek = () => { window.clearTimeout(seekTimer); F.s = "play"; };

  const walk = by => {
    const rows = rowsNow();
    if (!rows.length) return;
    const id = listId();
    F.at[id] = wrap(clampTo(F.at[id] || 0, 0, rows.length - 1) + by, rows.length);
  };
  const move = (dx, dy) => {
    if (F.sub === "timing") { send("subtitleDelayDelta", dy ? -dy * 100 : dx * 500); state = { ...state, subtitleDelayMs: (Number(state.subtitleDelayMs) || 0) + (dy ? -dy * 100 : dx * 500) }; return; }
    if (F.sub === "volume") { volumeBy(dy ? -dy * 2 : dx * 10); return; }
    if (F.s === "play" || F.s === "seek") {
      if (dx) seekBy(dx);
      else if (dy > 0) { endSeek(); F.s = "tools"; F.tool = 0; }
      else { endSeek(); if (!openAbout()) { if (iptv()) openTool("channels"); else { F.s = "tools"; F.tool = 0; } } }
    } else if (F.s === "tools") {
      if (dx) F.tool = wrap(F.tool + dx, tools().length);
      else if (dy < 0) F.s = "play";
    } else if (dy) walk(dy);
    else if (F.s === "about") { if (dx < 0) closeAbout(); }
    else if (F.sub) {
      const row = rowsNow()[F.at[F.sub] || 0];
      if (row && dx < 0 && row.less) row.less();
      else if (row && dx > 0 && row.more) row.more();
      else if (dx < 0) back();
    } else {
      const next = F.tool + dx;
      if (next < 0) back();
      else if (next < tools().length) {
        const id = tools()[next][0];
        if (state.isYouTubeVideo && (id === "sources" || id === "episodes")) return;
        F.tool = next;
        if (id !== "sources") delete F.at[id];
        enterTool();
      }
    }
  };
  /** One key, from wherever it came: the page itself, or Kotlin when the app's window has the keyboard. */
  const key = code => {
    if (code === "ArrowLeft") move(-1, 0);
    else if (code === "ArrowRight") move(1, 0);
    else if (code === "ArrowUp") move(0, -1);
    else if (code === "ArrowDown") move(0, 1);
    else if (code === "Enter") ok();
    else if (code === "Escape") back();
    // Left alone on the row of words while the film runs: it goes, as controls do.
    window.clearTimeout(idleTimer);
    if (F.s === "tools") idleTimer = window.setTimeout(() => { if (F.s === "tools" && displayedIsPlaying()) { F.s = "play"; render(); } }, TOOLS_IDLE_MS);
    renderChrome();
  };

  // ---- Drawing -----------------------------------------------------------------------------------
  let titleKey = "";
  /** The size and the place it has while the film loads (setWay), so that it does not jump when the film is there. */
  const fitTitle = text => {
    if (titleKey === text) return;
    titleKey = text;
    hudTitle.textContent = text;
    hudTitle.style.fontSize = `${waySize(text)}px`;
    on(hudTitle, "two", false);
    on(hudTitle, "two", hudTitle.scrollWidth > hudTitle.clientWidth);
  };
  const words = (box, list, current, onPick) => {
    const keyNow = JSON.stringify(list);
    if (box.dataset.key !== keyNow) {
      box.dataset.key = keyNow;
      box.replaceChildren(...list.map(([, label], index) => {
        const button = make("button", "fan-word");
        if (index) { const slash = make("span", "fan-slash", button); slash.textContent = "/"; }
        const text = make("span", "fan-word-text", button);
        text.textContent = label;
        button.addEventListener("click", event => { event.stopPropagation(); onPick(index); });
        return button;
      }));
    }
    Array.from(box.children).forEach((child, index) => on(child, "on", index === current));
  };
  const drawClock = () => {
    const [hour, minute] = clockParts(new Date());
    put(clockHour, hour);
    put(clockMinute, minute);
    put(wayHour, hour);
    put(wayMinute, minute);
  };
  const footWords = el => {
    const live = iptv();
    if (live && !iptvRecording()) {
      const behind = iptvBehindLiveMs();
      slashed(el.querySelector(".l") || make("div", "l", el), [[live.nowTimeLabel, "h"], [live.nextLabel, ""]]);
      slashed(el.querySelector(".r") || make("div", "r", el), [[behind > IPTV_LIVE_SLACK_MS ? `${minutes(behind)} behind live` : "Live", "s"]]);
      return;
    }
    const left = Math.max(0, duration() - position()) / (speedNow() || 1);
    slashed(el.querySelector(".l") || make("div", "l", el), [[`${minutes(left)} left`, "h"], [`Ends at ${clockParts(new Date(Date.now() + left)).join(":")}`, ""]]);
    slashed(el.querySelector(".r") || make("div", "r", el), [[formatTime(position()), "s"], [formatTime(duration()), ""]]);
  };
  let cutsKey = "";
  const drawLine = () => {
    const live = isLiveNow() ? iptv() : null;
    const total = duration();
    let part = total > 0 ? position() / total : 0;
    if (live) {
      const window_ = iptvLiveWindow();
      part = Number(live.nowProgress) >= 0 && live.nowTitle ? Number(live.nowProgress) : window_ ? (Number(state.positionMs) - window_.start) / (window_.end - window_.start) : 1;
    }
    const played = `${(clampTo(part, 0, 1) * 100).toFixed(3)}%`;
    css(lineFill, "width", played);
    css(lineMark, "left", played);
    drawNotes(live ? 0 : total);
    const starts = live || iptvRecording() || total <= 0 ? [] : [
      ...displayChapters().map(chapter => chapter.startTime * 1000),
      ...normalizeItems(state.seekSegments).flatMap(segment => [Number(segment.start) * 1000, Number(segment.end) * 1000]),
    ].filter(at => at > 1000 && at < total - 1000).map(at => Number((at / total * 100).toFixed(2)));
    const gaps = Array.from(new Set(starts)).sort((a, b) => a - b);
    const keyNow = gaps.join();
    if (keyNow === cutsKey) return;
    cutsKey = keyNow;
    // Real gaps, so that they are seen on a black bar beside the film as well as over it. Every stop is hard: nothing is blended.
    const mask = gaps.length ? `linear-gradient(90deg, #000 0, ${gaps.map(at => `#000 calc(${at}% - 3px), transparent calc(${at}% - 3px), transparent calc(${at}% + 3px), #000 calc(${at}% + 3px)`).join(", ")}, #000 100%)` : "none";
    lineTrack.style.webkitMaskImage = mask;
    lineTrack.style.maskImage = mask;
  };
  // fork:watch-along - where its notes come, in ms.
  let notes = [];
  let notesKey = "";
  const drawNotes = total => {
    const keyNow = total > 0 ? `${total}|${notes.join()}` : "";
    if (keyNow === notesKey) return;
    notesKey = keyNow;
    lineNotes.replaceChildren(...(total > 0 ? notes : []).filter(at => at > 0 && at < total).map(at => {
      const point = make("i", "fan-line-note");
      point.style.left = `${(at / total * 100).toFixed(3)}%`;
      return point;
    }));
  };
  window.nuvioSetAlongPoints = list => { notes = (Array.isArray(list) ? list : []).map(Number).filter(Number.isFinite); renderChrome(); };
  const chapterAt = ms => {
    let found = "";
    displayChapters().forEach(chapter => { if (chapter.startTime * 1000 <= ms) found = chapter.title; });
    return found;
  };

  const drawHud = isPaused => {
    const live = iptv();
    const code = episodeCode(state.pauseOverlayEpisodeInfo) || episodeCode(state.episodeText);
    const episodeName = String(state.pauseOverlayEpisodeTitle || "").trim() || withoutCode(normalizeEpisodeDisplayText(state.episodeText));
    const show = String(state.title || "").trim();
    if (live) slashed(hudHead, [[isPaused ? "Paused" : iptvRecording() ? "From the start" : "Live", "h"], [state.title, ""]]);
    else if (code) slashed(hudHead, [[isPaused ? "Paused" : show, "h"], isPaused ? [show, ""] : null, [code, ""]]);
    else slashed(hudHead, [[isPaused ? "Paused" : "Playing", "h"], [state.isYouTubeVideo ? state.providerName : "", ""]]);
    fitTitle(live ? live.nowTitle || show : code ? episodeName || show : show);
    footWords(hudFoot);
    const list = tools();
    words(hudWords, list, F.s === "tools" ? clampTo(F.tool, 0, list.length - 1) : -1, index => { F.s = "tools"; F.tool = index; openTool(list[index][0]); renderChrome(); });
  };

  // Rows are kept by name, so a row that grows or shrinks does it in place. Only the ones in sight exist.
  const rowEls = new Map();
  let rowsFor = "";
  const drawList = () => {
    const about = F.s === "about";
    const id = listId();
    const heads = { timing: "Timing of the subtitles", look: "Look of the subtitles", match: "Which line did you hear?", volume: "Volume", streams: state.selectedEpisodeLabel || "Sources", about: "Who is this" };
    if (heads[id]) words(listTabs, [[id, heads[id]]], 0, () => { back(); renderChrome(); });
    else {
      const list = tools();
      words(listTabs, list, clampTo(F.tool, 0, list.length - 1), index => { openTool(list[index][0]); renderChrome(); });
    }
    const rows = rowsNow();
    if (id === "channels" && !channelsPlaced && rows.length) {
      channelsPlaced = true;
      F.at.channels = Math.max(0, rows.findIndex(row => row.on));
    }
    if (id === "episodes" && F.at.episodesFor !== rows.length && rows.length) {
      F.at.episodesFor = rows.length;
      F.at.episodes = Math.max(0, rows.findIndex(row => row.on));
    }
    if (id === "match" && placeMatch && rows.length && !state.subtitleAutoSyncIsLoading) {
      placeMatch = false;
      const heard = Number(state.subtitleAutoSyncCapturedPositionMs);
      let best = 0;
      normalizeItems(state.subtitleAutoSyncCues).forEach((cue, index, all) => { if (Math.abs(cue.timeMs - heard) < Math.abs(all[best].timeMs - heard)) best = index; });
      F.at.match = best;
    }
    const at = clampTo(F.at[id] || 0, 0, Math.max(0, rows.length - 1));
    if (rowsFor !== id) { rowsFor = id; rowEls.forEach(el => el.remove()); rowEls.clear(); on(listRows, "still", true); void listRows.offsetWidth; }
    css(listRows, "transform", `translateY(${-at * ROW}px)`);
    const seen = new Set();
    for (let index = Math.max(0, at - 6); index < Math.min(rows.length, at + 9); index += 1) {
      const row = rows[index];
      seen.add(row.id);
      let el = rowEls.get(row.id);
      if (!el) {
        el = make("button", "fan-row", listRows);
        make("i", "", el);
        make("span", "t", el);
        const more = make("span", "m", el);
        make("span", "fan-slash", more).textContent = "/";
        make("span", "dot", more);
        make("span", "w", more);
        el.addEventListener("click", event => {
          event.stopPropagation();
          const now = rowsNow();
          const mine = now.findIndex(item => item.id === el.dataset.id);
          if (mine < 0) return;
          const listNow = listId();
          if (F.at[listNow] === mine) ok(); else F.at[listNow] = mine;
          renderChrome();
        });
        el.dataset.id = row.id;
        rowEls.set(row.id, el);
      }
      const current = index === at;
      css(el, "top", `${index * ROW}px`);
      on(el, "on", current);
      on(el, "chosen", row.on);
      on(el, "faint", row.faint && !current);
      on(el, "away", at - index > 3 || index - at > (about ? 4 : 5));
      put(el.children[1], row.t);
      const more = el.children[2];
      on(more, "shown", (row.m || row.dot) && (current || !["speed", "episodes", "channels"].includes(id)));
      on(more, "dotted", row.dot);
      if (row.dot) css(more.children[1], "background", row.dot);
      put(more.children[2], row.m || "");
    }
    rowEls.forEach((el, name) => { if (!seen.has(name)) { el.remove(); rowEls.delete(name); } });
    if (listRows.classList.contains("still")) window.requestAnimationFrame(() => on(listRows, "still", false));
    const row = rows[at];
    const hints = {
      timing: "Up and Down move them by a tenth of a second. Left and Right by half a second.",
      volume: "Up and Down change it a little. Left and Right change it a lot.",
      look: "Left and Right change it.",
    };
    put(listFoot, hints[id] || (rows.length ? row?.foot || (id === "sources" ? "" : "") : emptyWords()));
    on(views.list, "narrow", about);
    return row;
  };

  // The strip of moments: only where the film has its pictures ready (Seekr, a YouTube storyboard), as each one from the
  // stream itself would open it again. Without them the film behind is the picture.
  const cells = new Map();
  const PLACES = { "-3": [-520, 300, 0], "-2": [-110, 330, 0.7], "-1": [232, 338, 0.85], 0: [592, 736, 1], 1: [1344, 338, 0.85], 2: [1692, 330, 0.7], 3: [2120, 300, 0] };
  const paintCell = (canvas, cue) => {
    let sheet = seekrSheets.get(cue.src);
    const drawNow = () => {
      canvas.width = Math.max(1, cue.w);
      canvas.height = Math.max(1, cue.h);
      canvas.getContext("2d").drawImage(sheet, cue.x, cue.y, cue.w, cue.h, 0, 0, canvas.width, canvas.height);
    };
    if (!sheet) {
      sheet = new Image();
      sheet.decoding = "async";
      sheet.src = cue.src;
      seekrSheets.set(cue.src, sheet);
      while (seekrSheets.size > Math.max(8, SEEKR_SHEET_CACHE)) seekrSheets.delete(seekrSheets.keys().next().value);
    }
    if (sheet.complete && sheet.naturalWidth) drawNow();
    else sheet.addEventListener("load", drawNow, { once: true });
  };
  const hasStrip = () => Boolean(!iptv() && seekrCueAt(Math.max(1, seekAt)));
  const drawSeek = () => {
    put(seekTime, formatTime(position()));
    const by = Math.round((seekAt - seekFrom) / 1000);
    const far = Math.abs(by);
    const jump = !by ? "here" : `${far >= 60 ? `${Math.floor(far / 60)} min ` : ""}${far % 60 || far < 60 ? `${far % 60} s ` : ""}${by > 0 ? "on" : "back"}`;
    const chapter = chapterAt(position());
    put(seekJump, chapter ? `${jump}, ${chapter}` : jump);
    footWords(seekFoot);
    const strip = hasStrip();
    on(views.seek, "strip", strip);
    if (!strip) { cells.forEach(cell => cell.remove()); cells.clear(); return; }
    const middle = Math.round(seekAt / CELL_MS);
    const total = Math.max(1, Number(state.durationMs) || 1);
    const stretch = page.clientWidth / 1920;
    const seen = new Set();
    for (let d = -3; d <= 3; d += 1) {
      const index = middle + d;
      if (index < 0 || index * CELL_MS > total + CELL_MS) continue;
      seen.add(index);
      let cell = cells.get(index);
      if (!cell) {
        cell = make("div", "fan-cell", seekStrip);
        make("canvas", "", make("div", "", cell));
        cells.set(index, cell);
      }
      const cue = seekrCueAt(clampTo(d ? index * CELL_MS : seekAt, 1, total - 1));
      const cueKey = cue ? `${cue.src}:${cue.x}:${cue.y}` : "";
      if (cue && cell.dataset.cue !== cueKey) { cell.dataset.cue = cueKey; paintCell(cell.querySelector("canvas"), cue); }
      const [x, w, o] = PLACES[d];
      css(cell, "left", `${x * stretch}px`);
      css(cell, "width", `${w * stretch}px`);
      css(cell, "opacity", String(o));
    }
    cells.forEach((cell, index) => { if (!seen.has(index)) { cell.remove(); cells.delete(index); } });
  };

  // The cast as slices of faces, the one named wide and in colour, as on the details page.
  let facesKey = "";
  let seenKey = "";
  // fork:seen-people - "You saw him in Keepers and Low Water Mark.", over who they play.
  const drawSeen = person => {
    const titles = (Array.isArray(person?.seenTitles) ? person.seenTitles : []).map(title => String(title || "").trim()).filter(Boolean);
    const key = titles.length ? JSON.stringify([person.seenLead, titles]) : "";
    if (key === seenKey) return;
    seenKey = key;
    on(seenLine, "shown", Boolean(key));
    if (!key) { seenLine.replaceChildren(); return; }
    const write = names => {
      const parts = [`${String(person.seenLead || "").trim()} `];
      names.forEach((title, index) => {
        if (index) parts.push(index === names.length - 1 ? " and " : ", ");
        const name = document.createElement("b");
        name.textContent = title;
        parts.push(name);
      });
      seenLine.replaceChildren(...parts);
    };
    write(titles);
    // Two long titles are more than the two lines hold: the best of them, whole, rather than both cut.
    if (seenLine.scrollHeight > seenLine.clientHeight + 4) write(titles.slice(0, 1));
  };
  const drawAbout = () => {
    const people = cast();
    const keyNow = JSON.stringify(people.map(person => [person.name, person.photo]));
    if (keyNow !== facesKey) {
      facesKey = keyNow;
      faces.replaceChildren(...people.map(person => {
        const slice = make("div", "fan-face");
        const letters = make("span", "", slice);
        letters.textContent = castInitials(person.name);
        const photo = String(person.photo || "").trim();
        if (photo) {
          const image = make("img", "", slice);
          image.alt = "";
          image.decoding = "async";
          image.addEventListener("error", () => image.remove(), { once: true });
          // TMDB's small portraits are for a small circle; this one is as tall as the screen.
          image.src = photo.replace(/(\/t\/p\/)w\d+(?=\/)/, "$1h632");
        }
        return slice;
      }));
    }
    const at = clampTo(F.at.about || 0, 0, Math.max(0, people.length - 1));
    drawSeen(people[at]);
    const edge = page.clientWidth - 1920;
    Array.from(faces.children).forEach((slice, index) => {
      const d = wrap(index - at, people.length);
      const place = d && d === people.length - 1 && people.length > 4 ? [900, 160, 0]
        : [[1080, people.length === 1 ? 1000 : 490, 1], [1580, people.length === 2 ? 500 : 150, 1], [1740, people.length === 3 ? 400 : 105, 1], [1855, 260, 1]][d] || [2110, 200, 0];
      css(slice, "left", `${place[0] + edge}px`);
      css(slice, "width", `${place[1]}px`);
      css(slice, "opacity", String(place[2]));
      on(slice, "on", d === 0);
    });
  };

  let nextUrl = "";
  const drawNext = () => {
    const url = String(state.nextEpisodeThumbnail || "").trim() || String(state.episodeFallbackThumbnail || "").trim();
    if (url !== nextUrl) { nextUrl = url; if (url) nextImage.src = url; else nextImage.removeAttribute("src"); }
    const code = episodeCode(state.nextEpisodeTitle);
    slashed(nextFacts, [["Next", ""], [code, ""], [state.nextEpisodeSearching || state.nextEpisodeStatus ? state.nextEpisodeStatus : "", ""]]);
    const name = code ? withoutCode(state.nextEpisodeTitle) || state.nextEpisodeTitle : state.nextEpisodeTitle;
    put(nextTitle, name);
    css(nextTitle, "fontSize", String(name || "").length > 34 ? "72px" : String(name || "").length > 18 ? "92px" : "116px");
    const left = Math.max(0, Math.round((Number(state.durationMs) - Number(state.positionMs)) / 1000 / (speedNow() || 1)));
    put(nextCount, left < 100 ? left : `${Math.floor(left / 60)}:${two(left % 60)}`);
    put(nextHint, state.playlistPeekTitle ? "OK plays it now." : "OK plays it now. Back stays with the credits.");
    css(nextFill, "width", `${clampTo(Number(state.nextEpisodeProgress) || 0, 0, 1) * 100}%`);
  };

  /** Takes the keys while something is open, so Kotlin sends Back and OK here instead of leaving or pausing. */
  const syncKeys = () => {
    const ready = usable();
    if (reported !== ready) { reported = ready; send("fanartReady", ready ? 1 : 0); }
    const want = ready && !oldOpen() && (F.s !== "play" || nextShown() || skipOwns());
    if (want && keyboardPanelMode !== "fanart") {
      if (!keyboardPanelMode || !oldOpen()) { keyboardPanelMode = "fanart"; owning = true; send("keyboardPanelOpened", 0); }
    } else if (!want && keyboardPanelMode === "fanart") {
      keyboardPanelMode = "";
      owning = false;
      send("keyboardPanelClosed", 0);
    }
  };

  // ---- The way in --------------------------------------------------------------------------------
  // fork:way-in - a film opens through its own title (Nick, Dec 24). While it loads the page of Sources stays: the picture,
  // the title and three slashes. When the film is there, the camera goes through a letter of the title and the film itself
  // is what is inside the letters. One canvas draws both, so nothing jumps between them. The numbers are PremiereLetters.kt's.
  const WAY_MS = 1500;
  /** The title stands at least this long, also when the film is there at once. */
  const WAY_STANDS_MS = 700;
  const WAY_REACH = 2250;
  const way = document.createElement("canvas");
  way.className = "fan-way";
  way.setAttribute("aria-hidden", "true");
  openingOverlay.before(way);
  const wayWait = make("div", "fan-waywait");
  openingOverlay.before(wayWait);
  const wayClock = make("div", "fan-wayclock");
  openingOverlay.before(wayClock);
  const wayHour = make("b", "", wayClock);
  const wayMinute = make("span", "", wayClock);
  const wayWords = make("span", "", wayWait);
  for (let i = 0; i < 3; i++) make("span", "fan-slash", wayWait).textContent = "/";
  const W = { s: "", title: "", since: 0, start: 0, frame: 0, timer: 0, set: null, key: "" };

  const wayFont = size => `900 ${size}px "Nuvio Inter", Inter, "Segoe UI", sans-serif`;
  const wayType = (ctx, size) => { ctx.font = wayFont(size); ctx.letterSpacing = `${size * -0.022}px`; ctx.textBaseline = "alphabetic"; };
  /** FanartRules.titleSize at 150, so that the title stands where the page before this one had it. */
  const waySize = title => {
    const longest = Math.max(0, ...title.split(" ").map(word => word.length));
    const n = title.length;
    const byLength = n <= 14 ? 1 : n <= 24 ? 0.78 : n <= 40 ? 0.6 : 0.48;
    return Math.max(51, Math.floor(150 * Math.min(byLength, longest > 8 ? 8.6 / longest : 1)));
  };
  /** The title in at most two lines, and the largest page-shaped piece of ink in it (PremiereRules.deepest). */
  const setWay = title => {
    const size = waySize(title);
    const probe = document.createElement("canvas");
    probe.width = 1700;
    probe.height = size * 2 + 60;
    const ctx = probe.getContext("2d", { willReadFrequently: true });
    wayType(ctx, size);
    const lines = [""];
    for (const word of title.split(/\s+/)) {
      const at = lines.length - 1;
      const longer = lines[at] ? `${lines[at]} ${word}` : word;
      if (!lines[at] || ctx.measureText(longer).width <= 1700) lines[at] = longer; else lines.push(word);
    }
    if (lines.length > 2) {
      lines.length = 2;
      while (lines[1].length > 1 && ctx.measureText(`${lines[1]}\u2026`).width > 1700) lines[1] = lines[1].slice(0, -1).trimEnd();
      lines[1] += "\u2026";
    }
    const base = i => i * size + size * 0.864;
    lines.forEach((text, i) => ctx.fillText(text, 0, base(i)));
    const wide = Math.max(1, Math.min(1700, Math.ceil(Math.max(...lines.map(text => ctx.measureText(text).width)))));
    const high = probe.height;
    const pixels = ctx.getImageData(0, 0, wide, high).data;
    const ink = (x, y) => pixels[(y * wide + x) * 4 + 3] > 199;
    const fits = (x, y, half) => {
      const up = Math.floor(half * 9 / 16);
      if (x - half < 0 || x + half >= wide || y - up < 0 || y + up >= high) return false;
      for (let k = -4; k <= 4; k++) {
        const dx = Math.trunc(half * k / 4);
        const dy = Math.trunc(up * k / 4);
        if (!ink(x + dx, y - up) || !ink(x + dx, y + up) || !ink(x - half, y + dy) || !ink(x + half, y + dy)) return false;
      }
      return true;
    };
    let best = { x: wide / 2, y: size / 2, reach: 12 };
    let most = 0;
    for (let y = 0; y < high; y += 3) for (let x = 0; x < wide; x += 3) {
      if (!ink(x, y)) continue;
      let half = 1;
      while (fits(x, y, half + 1)) half++;
      const worth = half - Math.abs(x - wide / 2) / wide * 2;
      if (worth > most) { most = worth; best = { x, y, reach: Math.max(4, half * 2) }; }
    }
    return { size, lines, base, high: lines.length * size, ink: best };
  };

  /** The page at [q]: 0 is the title at rest, 1 the film alone. */
  const drawWay = q => {
    const box = root.getBoundingClientRect();
    if (box.width <= 0 || box.height <= 0 || !W.set) return;
    // Sharp enough for a television, and never more to fill than it needs.
    const dense = Math.min(window.devicePixelRatio || 1, Math.max(1, 2560 / box.width));
    const width = Math.round(box.width * dense);
    const height = Math.round(box.height * dense);
    if (way.width !== width || way.height !== height) { way.width = width; way.height = height; }
    const ctx = way.getContext("2d");
    const { size, lines, base, high, ink } = W.set;
    const unit = width / 1920;
    const pageHigh = height / unit;
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.globalCompositeOperation = "source-over";
    ctx.globalAlpha = 1;
    ctx.fillStyle = "#000";
    ctx.fillRect(0, 0, width, height);
    const dark = 0.55 + 0.45 * clampTo(q * 2.2, 0, 1);
    if (dark < 1 && openingArtwork.getAttribute("src") && openingArtwork.complete && openingArtwork.naturalWidth > 0) {
      const cover = Math.max(width / openingArtwork.naturalWidth, height / openingArtwork.naturalHeight);
      const w = openingArtwork.naturalWidth * cover;
      const h = openingArtwork.naturalHeight * cover;
      ctx.globalAlpha = 1 - dark;
      ctx.drawImage(openingArtwork, (width - w) / 2, (height - h) / 2, w, h);
    }
    // Slow at first, then ever faster; the piece of ink it goes through comes to the middle of the page on the way.
    const s = Math.exp(Math.log(WAY_REACH / ink.reach) * Math.pow(q, 1.7));
    const e = q * q * (3 - 2 * q);
    const x = 60 + ink.x;
    const y = pageHigh - 284 - high + ink.y;
    ctx.setTransform(unit * s, 0, 0, unit * s, unit * (x + (960 - x) * e - ink.x * s), unit * (y + (pageHigh / 2 - y) * e - ink.y * s));
    wayType(ctx, size);
    const write = () => lines.forEach((text, i) => ctx.fillText(text, 0, base(i)));
    const open = clampTo(q * 5, 0, 1);
    if (open > 0) {
      ctx.globalCompositeOperation = "destination-out";
      ctx.globalAlpha = 1;
      write();
      ctx.globalCompositeOperation = "source-over";
    }
    if (open < 1) {
      ctx.globalAlpha = 1 - open;
      ctx.fillStyle = "#EBEDEE";
      write();
    }
    css(way, "opacity", String(1 - clampTo((q - 0.93) / 0.07, 0, 1)));
  };

  const endWay = () => {
    window.cancelAnimationFrame(W.frame);
    window.clearTimeout(W.timer);
    const flew = W.s === "fly";
    W.s = "";
    on(way, "shown", false);
    on(wayWait, "shown", false);
    on(wayClock, "shown", false);
    if (flew) render();
  };
  const flyStep = now => {
    if (W.s !== "fly") return;
    if (!W.start) W.start = now;
    const q = (now - W.start) / WAY_MS;
    if (q >= 1) { endWay(); return; }
    drawWay(Math.max(0, q));
    W.frame = window.requestAnimationFrame(flyStep);
  };
  const fly = () => {
    W.s = "fly";
    W.start = 0;
    on(wayWait, "shown", false);
    on(wayClock, "shown", false);
    W.frame = window.requestAnimationFrame(flyStep);
    // No frames come while the page is not drawn: the film must never stay behind the title.
    W.timer = window.setTimeout(endWay, WAY_MS + 900);
  };
  /** From controls.js, each time it draws its opening cover: [shown] while the film loads. */
  const opening = shown => {
    const mine = Boolean(state.fanartHudEnabled && hasReceivedPlayerControls && !state.heroTrailerMode && !isCompactPlayerUi() && !state.watchPage);
    // A channel has the same page (Nick, Dec 25: it had the old one, with a green bar): its name without its number.
    const channel = state.iptv ? String(state.iptv.channelLabel || "").replace(/^\d+\s+/, "") : "";
    const title = String(channel || state.openingTitle || state.title || "").trim();
    on(root, "fanart-way", mine && Boolean(title));
    if (!mine || !title || playbackErrorText()) { if (W.s) endWay(); return; }
    if (shown) {
      // Kotlin's word on loading can be half a second old: it never pulls the camera back out.
      if (W.s === "fly" && W.title === title) return;
      if (W.s === "last" && W.title === title) { window.clearTimeout(W.timer); W.s = "stand"; }
      if (W.s !== "stand" || W.title !== title) {
        endWay();
        W.s = "stand";
        W.title = title;
        W.since = Date.now();
        W.set = setWay(title);
        W.key = "";
        on(way, "shown", true);
        on(wayWait, "shown", true);
        on(wayClock, "shown", true);
        drawClock();
        // The face may still be on its way: set the title again when it is there.
        document.fonts?.load(wayFont(100), title).then(() => {
          if ((W.s === "stand" || W.s === "last") && W.title === title) { W.set = setWay(title); drawWay(0); }
        }).catch(() => {});
      }
      put(wayWords, String(state.openingMessage || "").trim() || document.getElementById("iptvLoadingEyebrow")?.textContent || "");
      const key = `${openingArtwork.getAttribute("src")}|${root.clientWidth}|${root.clientHeight}`;
      if (key !== W.key) { W.key = key; drawWay(0); }
    } else if (W.s === "stand") {
      // After a premiere the hall has already been through the title: the page only goes.
      // A channel is changed often: no way through its name either.
      if (state.openingFlight === false || state.iptv) { endWay(); return; }
      W.s = "last";
      W.timer = window.setTimeout(fly, Math.max(0, WAY_STANDS_MS - (Date.now() - W.since)));
    }
  };
  // The X that closes a loading film is for the mouse only: it comes when the mouse moves, and Back does the same.
  let mouseAt = null;
  let mouseTimer = 0;
  window.addEventListener("mousemove", event => {
    const before = mouseAt;
    mouseAt = [event.screenX, event.screenY];
    if (!W.s || !before || Math.abs(before[0] - mouseAt[0]) + Math.abs(before[1] - mouseAt[1]) < 3) return;
    on(root, "fanart-mouse", true);
    window.clearTimeout(mouseTimer);
    mouseTimer = window.setTimeout(() => on(root, "fanart-mouse", false), 2500);
  });
  openingArtwork.addEventListener("load", () => { if (W.s === "stand" || W.s === "last") drawWay(0); });

  let skipTimer = 0;
  const render = () => {
    const ready = usable();
    on(root, "fanart-hud", Boolean(state.fanartHudEnabled) && (ready || isOpeningOverlayActive() || state.isLocked));
    on(root, "fanart-look", Boolean(state.fanartHudEnabled));
    on(document.documentElement, "fanart", Boolean(state.fanartHudEnabled)); // the cards beside the player
    enabled = ready;
    // The key navigation of a panel that was borrowed: it ends with the panel.
    old = oldOpen();
    if (ready && !old && keyboardPanelMode === "controls") { exitBarNav(); return; }
    if (!ready && F.s !== "play") play();
    syncKeys();
    on(layer, "ready", ready && !old);
    if (!ready) return;

    const list = tools();
    if (F.tool >= list.length) F.tool = list.length - 1;
    if (toolId() === "episodes" && F.s === "list") {
      if (state.episodeStreamsVisible && F.sub !== "streams") { F.sub = "streams"; F.at.streams = 0; }
      if (!state.episodeStreamsVisible && F.sub === "streams") F.sub = "";
    }
    const isPaused = paused();
    const chrome = !root.classList.contains("chrome-hidden");
    const view = F.s === "play" ? (nextShown() ? "next" : W.s || openingOverlay.classList.contains("visible") ? "none" : isPaused || chrome ? "hud" : "none") : F.s === "tools" ? "hud" : F.s === "about" ? "about" : F.s;
    Object.entries(views).forEach(([name, el]) => on(el, "shown", name === view || (name === "list" && view === "about")));
    const strip = view === "seek" && hasStrip();
    const tuning = F.s === "list" && ["timing", "look", "volume", "match"].includes(F.sub);
    css(dim, "opacity", String(view === "none" ? 0 : view === "next" ? 0.2 : view === "seek" ? (strip ? 0.72 : 0.42) : view === "about" ? 0.7 : tuning ? 0.36 : view === "list" ? 0.64 : 0.55));
    css(dim, "pointerEvents", view === "list" || view === "about" ? "auto" : "none");
    on(line, "shown", view === "hud" || view === "seek");
    // One of the two has the keys, and looks it: the line (Left and Right seek), or a word under it.
    on(line, "focus", F.s === "play" || F.s === "seek");
    on(clock, "shown", view !== "none" || state.alwaysShowClock);
    drawClock();
    // A note of the watch-along would lie over the large number, or a face, of a list: it waits behind it.
    on(document.body, "fan-list-open", view === "list" || view === "about");
    on(guide, "away", Boolean(W.s) || (view !== "none" && view !== "hud"));
    if (view === "hud") drawHud(isPaused);
    if (view === "hud" || view === "seek") drawLine();
    if (view === "seek") drawSeek();
    if (view === "about") drawAbout();
    if (view === "next") drawNext();
    let row = null;
    if (view === "list" || view === "about") row = drawList();

    const number = F.sub === "timing" ? delayText() : F.sub === "volume" ? (localMuted ? "Muted" : String(Math.round(localVolume))) : bigVolume || (view === "list" && row && row.big) || "";
    if (number) { put(big, number); css(big, "fontSize", `${number.length > 4 ? 300 : number.length > 3 ? 400 : 560}px`); }
    on(big, "shown", number);

    // The offer to skip: heavy while it has OK, then small until the part is over.
    const keyNow = skipShown() ? `${state.skipPromptStartMs}:${state.skipPromptEndMs}` : "";
    if (keyNow !== skipKey) {
      skipKey = keyNow;
      skipSince = Date.now();
      window.clearTimeout(skipTimer);
      if (keyNow) skipTimer = window.setTimeout(() => renderChrome(), SKIP_OWNS_OK_MS + 60);
      syncKeys();
    }
    put(skip, state.skipPromptLabel || "Skip");
    on(skip, "shown", skipShown() && (view === "none" || (view === "hud" && F.s === "play")) && !bigVolume);
    on(skip, "quiet", !skipOwns());
    on(skip, "high", view === "hud");

    // An episode on its way that cannot be started by hand yet: one line, not half of the picture.
    const coming = Boolean(state.nextEpisodeVisible && !state.nextEpisodePlayable);
    if (coming) slashed(note, [[state.nextEpisodeStatus || state.nextEpisodeActionLabel, "h"], [withoutCode(state.nextEpisodeTitle), ""]]);
    on(note, "shown", coming && (view === "none" || view === "hud"));
    on(note, "high", view === "hud");
  };

  // ---- Mouse -------------------------------------------------------------------------------------
  const act = run => event => { event.preventDefault(); event.stopPropagation(); run(); renderChrome(); };
  dim.addEventListener("click", act(() => { if (F.s === "about") closeAbout(); else play(); }));
  skip.addEventListener("click", act(() => send("skipInterval", 0)));
  skip.addEventListener("contextmenu", act(() => send("dismissSkipInterval", 0)));
  nextWords.addEventListener("click", act(() => send("playNextEpisode", 0)));
  layer.addEventListener("wheel", event => {
    if (F.s !== "list" && F.s !== "about") return;
    event.preventDefault();
    event.stopPropagation();
    if (F.sub === "volume" || F.sub === "timing") move(0, Math.sign(event.deltaY)); else walk(Math.sign(event.deltaY));
    renderChrome();
  }, { passive: false });
  const lineAt = event => {
    const rect = line.getBoundingClientRect();
    return clampTo((event.clientX - rect.left) / Math.max(1, rect.width), 0, 1) * duration();
  };
  line.addEventListener("pointerdown", event => {
    if (event.button !== 0 || isLiveNow() || duration() <= 0) return;
    event.preventDefault();
    event.stopPropagation();
    dragging = true;
    line.setPointerCapture(event.pointerId);
    seekFrom = Math.max(0, Number(state.positionMs) || 0);
    seekAt = lineAt(event) - (iptvRecording() ? iptvRecording().offset : 0);
    F.s = "seek";
    renderChrome();
  });
  line.addEventListener("pointermove", event => {
    if (!dragging) return;
    seekAt = lineAt(event) - (iptvRecording() ? iptvRecording().offset : 0);
    renderChrome();
  });
  const drop = event => {
    if (!dragging) return;
    dragging = false;
    if (event.type === "pointerup") { sendScrubFinish(seekAt); state.positionMs = seekAt; holdSeek(); } else endSeek();
    renderChrome();
    focusShortcutRoot();
  };
  line.addEventListener("pointerup", drop);
  line.addEventListener("pointercancel", drop);
  line.addEventListener("click", event => event.stopPropagation());

  // ---- Keys --------------------------------------------------------------------------------------
  window.addEventListener("keydown", event => {
    if (!usable() || oldOpen() || event.metaKey || event.ctrlKey || event.altKey || event.shiftKey || isTextEntryTarget(event.target)) return;
    const code = event.code || event.key;
    const mine = { ArrowLeft: 1, ArrowRight: 1, ArrowUp: 1, ArrowDown: 1, Enter: 1, NumpadEnter: 1 }[code];
    const owned = keyboardPanelMode === "fanart";
    if (!mine && !(owned && (code === "Escape" || code === "Space"))) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    if (event.repeat && (code === "Enter" || code === "NumpadEnter" || code === "Space" || code === "Escape")) return;
    key(code === "NumpadEnter" || code === "Space" ? "Enter" : code);
  }, true);

  const before = window.nuvioHandleKeyboardPanelKey;
  window.nuvioHandleKeyboardPanelKey = code => {
    if (keyboardPanelMode === "fanart" && usable() && !oldOpen()) key(code); else before(code);
  };
  // Kotlin's window has the keyboard: an arrow or OK that no panel owns.
  window.nuvioFanartKey = code => {
    if (choiceCardEl) document.dispatchEvent(new KeyboardEvent("keydown", { key: code, code, bubbles: true, cancelable: true }));
    else if (usable() && !oldOpen()) key(code);
    else before(code);
  };

  window.setInterval(() => { if ((enabled || W.s) && !document.hidden) drawClock(); }, 5000);
  window.addEventListener("resize", () => { layout(); if (W.s === "stand" || W.s === "last") drawWay(0); titleKey = ""; if (enabled) window.requestAnimationFrame(() => render()); });

  return {
    render,
    opening,
    /** A panel of the old player asked for by a key, the phone or Kotlin: the look's own list instead, when it has one. */
    takeModal: modal => {
      if (!usable() || state.isYouTubeVideo) return false;
      const id = { sources: "sources", episodes: "episodes", audio: "audio", subtitles: "subtitles", iptvChannels: "channels" }[modal];
      if (!id || (id === "subtitles" && state.subtitleActiveTab === "Style")) return false;
      const index = toolIndex(id);
      if (index < 0) return false;
      if (keyboardPanelMode && keyboardPanelMode !== "fanart") keyboardPanelMode = "";
      F.tool = index;
      F.s = "list";
      F.sub = "";
      if (id !== "sources") delete F.at[id];
      // Its opener tells Kotlin itself, right after this.
      window.clearTimeout(sentTimer);
      sentFor = id;
      channelsPlaced = false;
      renderChrome();
      return true;
    },
    /** Kotlin closes every panel (an episode was picked), or a new source took this page over. */
    closed: () => { if (F.s === "list" || F.s === "tools") play(); },
    reset: () => { play(); F.at = {}; endSeek(); titleKey = ""; },
    volume: (percent, muted) => {
      if (!usable() || oldOpen()) return false;
      bigVolume = muted ? "Muted" : String(Math.round(percent));
      window.clearTimeout(bigTimer);
      bigTimer = window.setTimeout(() => { bigVolume = ""; render(); }, 1300);
      render();
      return true;
    },
    /** "Profanity / severe", a line each. When they come and go is the old guide's: .parental-visible on the root. */
    guide: warnings => guide.replaceChildren(...warnings.map(warning => {
      const row = document.createElement("p");
      slashed(row, [[warning.label.replace(/\s*\/\s*/g, ", ").replace(/, (\p{Lu})/gu, (all, letter) => `, ${letter.toLowerCase()}`), "s"], [warning.severity.toLowerCase(), ""]]);
      return row;
    })),
    /** A pill for something the open list already shows. */
    pill: () => enabled && F.s === "list",
    /** How far down the subtitles may come, in percent of the height; 0: where they are set; -1: not at all, the title and the tools have their place. */
    clearance: () => (views.hud.classList.contains("shown") ? -1 : 0),
    active: () => enabled,
    way: () => W.s,
    debug: () => ({ ...F, tool: toolId(), owning, mode: keyboardPanelMode }),
  };
})();
if (window.fanartHud) renderChrome();
