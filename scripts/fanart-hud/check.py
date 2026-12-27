"""fork:fanart-look - drives the player's fan-art layout (player-ui/fanart.js) in Chrome, without the app.

    pip install playwright; python scripts/fanart-hud/check.py OUT_DIR

Joins the page the way NativePlayerBridge does, answers its events as Kotlin would, saves a picture of the main screens in
OUT_DIR and then presses 4,000 random keys, half of them the way the app's window sends them. Prints what went wrong, if
anything. CHROME names the browser; ART (a picture) stands in for the film.
"""
import asyncio
import os
import pathlib
import shutil
import sys
import tempfile

from playwright.async_api import async_playwright

ROOT = pathlib.Path(__file__).resolve().parents[2]
UI = ROOT / "composeApp/src/desktopMain/resources/player-ui"
FONTS = ROOT / "composeApp/src/commonMain/composeResources/font"
WEIGHTS = {"extralight": "100 200", "light": "300 500", "semibold": "600", "black": "700 900"}


def page() -> pathlib.Path:
    out = pathlib.Path(tempfile.mkdtemp())
    (out / "fonts").mkdir()
    faces = ""
    for name, weight in WEIGHTS.items():
        shutil.copy(FONTS / f"inter_{name}.ttf", out / "fonts")
        faces += f'@font-face{{font-family:"Nuvio Inter";src:url(fonts/inter_{name}.ttf);font-weight:{weight}}}\n'
    text = lambda name: (UI / name).read_text(encoding="utf-8")
    (out / "controls.css").write_text(faces + text("controls.css") + text("fanart.css"), encoding="utf-8")
    (out / "controls.js").write_text(text("controls.js") + text("fanart.js"), encoding="utf-8")
    import re
    (out / "controls.html").write_text(re.sub(r"\?v=[^\"]*", "", text("controls.html")), encoding="utf-8")
    return out / "controls.html"


SETUP='''()=>{
window.sent=[];window.T=1072000;window.P=false;
document.documentElement.style.background="ART_HERE"; document.body.style.background='none';
const eps=['Cabin Nine','Green Sky','Low Water','The Purser’s Book','Storm Warning','Ice in the Glass','The Long Way Round','Two Horizons'];
window.S={fanartHudEnabled:true,fanartAccent:'#FF5174',title:'The Crossing',episodeText:'S2E4 • The Purser’s Book',pauseOverlayEpisodeInfo:'S2E4',pauseOverlayEpisodeTitle:'The Purser’s Book',controlsVisible:false,isLoading:false,showOpeningOverlay:false,mouseMoveRevealsControlsEnabled:true,showEpisodes:true,showSources:true,showSubmitIntro:true,
 resizeModeLabel:'Fit',seekSegments:[{start:74,end:136,kind:'intro'},{start:2930,end:3040,kind:'outro'}],
 episodeItems:eps.map((t,i)=>({index:i+8,id:'e'+i,title:t,season:2,episode:i+1,isCurrent:i==3,isWatched:i<3})).concat(eps.map((t,i)=>({index:i,id:'f'+i,title:'First '+t,season:1,episode:i+1,isWatched:true}))),
 audioTrackItems:[{index:0,label:'English',languageLabel:'English'}],
 addonSubtitleItems:[{index:0,id:'x',display:'The.Crossing.S02E04.WEB',languageLabel:'English',addonName:'OpenSubtitles'},{index:1,id:'y',display:'NO',languageLabel:'Norwegian',addonName:'OpenSubtitles'}],
 sourceItems:[{index:0,label:'4K DV',subtitle:'The.Crossing.S02E04.2160p.WEB-DL.DV.Atmos.HEVC-GRP 14.2 GB',addonName:'Torrentio',isCurrent:true},{index:1,label:'1080p',subtitle:'The.Crossing.S02E04.1080p.BluRay.DDP5.1 💾 4.1 GB',addonName:'Comet'},{index:2,label:'⚡ RD+ Something',subtitle:'',addonName:'Comet'}],
 subtitleStyle:{textColor:'#FFFFFFFF',outlineColor:'#FF000000',shadowColor:'#66000000',backgroundColor:'#00000000',outlineEnabled:true,fontSizeSp:18,bottomOffset:20},subtitleColorSwatches:['#FFFFFFFF','#FFFFD700','#FF00FFFF'],subtitleFontFamilies:['','Inter'],
 pauseOverlayCast:['Henrik Solvang','Amara Quill','Callum Reeve','Nadia Okoro','Freja Lindqvist','Dario Venn'].map((n,i)=>({name:n,role:'Ida Marsh, the purser',photo:'',...[{seenLead:'You saw him in',seenTitles:['Keepers','Low Water Mark']},{},{seenLead:'You saw him in',seenTitles:['The Unlikely Pilgrimage of the Last Lighthouse Keeper','Harbour Town: The Director\u2019s Memoir']}][i]}))};
window.upd=()=>playerUpdate({duration:3060,position:T/1000,buffered:T/1000+60,paused:P,loading:Boolean(S.isLoading),subtitleTracks:[{index:0,label:'English',language:'eng',selected:true},{index:1,label:'English SDH',language:'eng'}],audioTracks:[{index:0,label:'English',language:'eng',selected:true},{index:1,label:'Director’s commentary',language:'eng'}]});
window.push=(o)=>{Object.assign(S,o||{});playerControls(S);upd()};
push();
}'''
INIT='''window.chrome=window.chrome||{};window.chrome.webview={postMessage(m){(window.sent||(window.sent=[])).push(m.type+':'+m.value);
 if(m.type==='toggle'||m.type==='keyboardToggle'){P=!P;setTimeout(upd,5)}
 if(m.type==='keyboardSeekBack'){T=Math.max(0,T-10000);setTimeout(upd,5)} if(m.type==='keyboardSeekForward'){T=Math.min(3060000,T+10000);setTimeout(upd,5)}
 if(m.type==='scrubFinish'){T=m.value;setTimeout(upd,5)}
 if(m.type==='skipInterval')push({skipPromptVisible:false}); if(m.type==='dismissSkipInterval')push({skipPromptDismissed:true});if(m.type==='dismissNextEpisode')push({nextEpisodeVisible:false});
 if(m.type==='subtitleDelayDelta')push({subtitleDelayMs:(S.subtitleDelayMs||0)+m.value});
 if(m.type==='lock'){push({isLocked:!S.isLocked})}
 if(m.type==='selectEpisode')push({closeModalsToken:(S.closeModalsToken||0)+1});
},addEventListener(){}};'''

async def main(out: pathlib.Path):
    out.mkdir(parents=True, exist_ok=True)
    art = os.environ.get("ART")
    back = f"url({pathlib.Path(art).resolve().as_uri()}) 0 0/cover" if art else "#355064"
    async with async_playwright() as p:
        browser = await p.chromium.launch(executable_path=os.environ.get("CHROME"), args=["--allow-file-access-from-files"])
        g = await browser.new_page(viewport=dict(width=1920, height=1080))
        g.on("pageerror", lambda error: print("ERROR", str(error)[:600]))
        await g.add_init_script(INIT)
        await g.goto(page().as_uri())
        await g.evaluate(SETUP.replace("ART_HERE", back))

        async def shot(name, *keys):
            for key in keys:
                await g.keyboard.press(key)
                await g.wait_for_timeout(60)
            await g.wait_for_timeout(700)
            await g.screenshot(path=out / f"{name}.jpg", type="jpeg", quality=88)

        # fork:way-in - the title while the film loads, then the way through one of its letters
        await g.evaluate("push({openingTitle:'The Crossing',showOpeningOverlay:true,isLoading:true,openingArtwork:'OPENING'})".replace("OPENING", pathlib.Path(art).resolve().as_uri() if art else ""))
        await g.wait_for_timeout(900)
        await g.evaluate("nuvioSetAlongPoints([200000,500000,900000,1500000,1900000,2400000])")
        await shot("way-stands")
        await g.evaluate("push({showOpeningOverlay:false,isLoading:false})")
        for i in range(4):
            await g.wait_for_timeout(120)
            await g.screenshot(path=out / f"way-{i}.jpg", type="jpeg", quality=88)
        await g.evaluate("push({showOpeningOverlay:true,isLoading:true});push({showOpeningOverlay:false,isLoading:false})")
        await g.wait_for_timeout(2600)
        print("the way in ends:", await g.evaluate("fanartHud.way()===''&&getComputedStyle(document.querySelector('.fan-way')).display==='none'"))
        await g.evaluate("push({openingFlight:false,showOpeningOverlay:true,isLoading:true})")
        await g.wait_for_timeout(300)
        await g.evaluate("push({showOpeningOverlay:false,isLoading:false})")
        print("no second way in after a premiere:", await g.evaluate("fanartHud.way()===''"))
        # A channel has the same page, and no way through its name.
        await g.evaluate("push({openingFlight:true,iptv:{channelLabel:'282 ITV1 London',channels:[],groups:[]},showOpeningOverlay:true,isLoading:true,openingArtwork:''})")
        await shot("way-channel")
        print("a channel's page:", await g.evaluate("getComputedStyle(document.querySelector('.fan-way')).display==='block'&&getComputedStyle(document.querySelector('.opening-content')).display==='none'"))
        await g.evaluate("push({iptv:{channelLabel:'282 ITV1 London',channels:[],groups:[],recordingDurationMs:3600000},showOpeningOverlay:false,isLoading:false})")
        await g.wait_for_timeout(300)
        print("and it is gone at once:", await g.evaluate("fanartHud.way()===''"))
        await g.evaluate("push({iptv:null})")
        await g.wait_for_timeout(200)
        await shot("paused", "Enter")
        # What the film is rated for, under "Paused" and alone over the film; a list takes its place.
        await g.evaluate("push({showParentalGuide:true,parentalWarnings:[['Profanity','Severe'],['Violence','Moderate'],['Alcohol/Drugs','Moderate'],['Frightening','Moderate'],['Nudity','Mild']].map(([label,severity])=>({label,severity}))})")
        await g.evaluate("nuvioShowAlongCard({kind:'Watch-along',title:'20 notes, spoiler-free',text:'Each one turns up at its scene. Pause for who\u2019s who, or follow along on your phone.'})")
        await shot("guide-paused")
        await shot("guide-playing", "Enter")
        await shot("guide-list", "ArrowDown", "Enter")
        print("the guide steps aside for a list:", await g.evaluate("getComputedStyle(document.querySelector('.fan-guide')).opacity") == "0")
        # fork:along-pops - one at a time, in the other corner than the last one, and gone when it is told to go.
        await g.evaluate("push({showParentalGuide:false});document.querySelector('.fan-guide').replaceChildren()")
        sides = []
        for kind in ("Trivia", "Making", "Place", "Music"):
            await g.evaluate("icon=>nuvioShowAlongCard({kind:icon,icon,title:'One boat',text:'They only had one boat to sink, so nobody was allowed to sneeze.'})", kind)
            await g.wait_for_timeout(900)
            sides.append(await g.evaluate("[...document.querySelectorAll('.along-card')].map(e=>{const b=e.getBoundingClientRect();return e.classList[1]+(b.left>=0&&b.right<=innerWidth?'':' OUT')}).join()"))
        print("the pop-ups take turns:", sides[0] != sides[1] and sides[:2] == sides[2:] and set(sides) == {"left", "right"}, sides)
        await g.evaluate("nuvioShowAlongCard(null)")
        await g.wait_for_timeout(300)
        print("and leave nothing:", await g.evaluate("document.querySelectorAll('.along-card').length===0"))
        await shot("paused-again", "Escape", "Escape", "Enter")
        head = await g.evaluate("(()=>{const e=document.querySelector('.fan-head');return e.scrollHeight<=e.clientHeight})()")
        print("the head cuts nothing:", head)
        await shot("tools", "ArrowDown")
        await shot("subtitles", "Enter")
        await shot("speed", "ArrowRight", "ArrowRight", "ArrowDown")
        await shot("episodes", "ArrowRight", "ArrowRight")
        await shot("who", "Escape", "Escape", "ArrowUp")
        await shot("who-nothing-seen", "ArrowDown")
        await shot("who-long", "ArrowDown")
        await shot("who-last", "ArrowUp", "ArrowUp")
        await shot("seek", "Escape", "Enter", "ArrowRight", "ArrowRight")
        await g.wait_for_timeout(2600)
        # fork:sleep-check - the question, its keys and its answer
        await g.evaluate("""()=>{sent.length=0;nuvioShowChoice('Asleep?','Three episodes and no key. Your place is kept.',['Carry on','Back to S2 E4','Turn off'],0,0,{kind:'sleep',head:['The Crossing','S2 E6'],note:'The screen goes dark in 2 minutes',runMs:12000})}""")
        await g.wait_for_timeout(3000)
        await shot("sleep")
        await g.evaluate("nuvioSleepRestart()")
        await shot("sleep-back", "ArrowRight")
        await g.keyboard.press("Enter")
        print("sleep check answered", await g.evaluate("sent.filter(x=>x.startsWith('iptvChoice'))"))
        await g.wait_for_timeout(400)
        print(await g.evaluate(FUZZ))
        await browser.close()


FUZZ = """async()=>{const K=['ArrowLeft','ArrowRight','ArrowUp','ArrowDown','Enter','Escape','ArrowDown','Enter'];let bad='';const seen={};
    for(let i=0;i<4000;i++){const c=K[Math.random()*K.length|0];const p=i%3;
      if(p==0)document.dispatchEvent(new KeyboardEvent('keydown',{key:c,code:c,bubbles:true,cancelable:true}));
      else if(keyboardPanelMode||c==='Escape'){if(keyboardPanelMode)nuvioHandleKeyboardPanelKey(c)}else nuvioFanartKey(c);
      if(i%40==0)push({skipPromptVisible:Math.random()<.3,skipPromptDismissed:false,skipPromptEndMs:i,nextEpisodeVisible:Math.random()<.2,nextEpisodePlayable:Math.random()<.7,nextEpisodeTitle:'S2E5 • x',isLocked:false});
      if(i%100==0)await new Promise(r=>setTimeout(r,20));
      const d=fanartHud.debug();seen[d.s+'/'+d.tool+'/'+d.sub]=1;
      if(d.mode==='fanart'&&(activeModal||contextMenuOpen))bad='both '+JSON.stringify(d);
      if(/undefined|NaN|null/.test(document.getElementById('fanartHud').textContent))bad='text '+document.getElementById('fanartHud').textContent.slice(0,300);
    } const op=sent.filter(x=>x.startsWith('keyboardPanel')).map(x=>x[13]);let dbl=0;for(let i=1;i<op.length;i++)if(op[i]===op[i-1])dbl++;
    return [bad,Object.keys(seen).length,'mode '+keyboardPanelMode,'last '+op.at(-1),'dbl '+dbl,op.length]}"""

if __name__ == "__main__":
    asyncio.run(main(pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "hud-shots")))
