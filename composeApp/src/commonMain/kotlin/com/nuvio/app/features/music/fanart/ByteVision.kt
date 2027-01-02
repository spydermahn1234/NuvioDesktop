package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import com.nuvio.app.core.ui.NuvioToastController
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import kotlin.math.roundToInt

internal data class VisionOffer(val nonce: String, val motion: Boolean, val until: Long) {
    companion object {
        fun parse(text: String, now: Long): VisionOffer? {
            val fields = text.split('|')
            if (fields.size != 3 || !fields[0].matches(Regex("[0-9a-f]{32}")) ||
                fields[1] !in listOf("motion", "still")) return null
            val end = fields[2].toLongOrNull() ?: return null
            if (end <= now || end > now + 600000L) return null
            return VisionOffer(fields[0], fields[1] == "motion", end)
        }

        fun read(): VisionOffer? = runCatching {
            val folder = System.getenv("APPDATA") ?: return null
            val file = File(folder, "SpyderDesktop/vision-offer.txt")
            if (file.length() !in 1L..128L) return null
            parse(file.readText(), System.currentTimeMillis())
        }.getOrNull()
    }
}

internal class VisionTiming {
    private var first = -1L
    private var last = -1L
    var intervals = 0
    var missed60 = 0
    var longestMs = 0
    val fps: Int get() = if (last <= first) 0 else (intervals * 1e9 / (last - first)).roundToInt()

    fun frame(ns: Long) {
        if (last < 0) first = ns
        else if (ns > last) {
            val ms = (ns - last) / 1e6
            missed60 += (ms * .06).roundToInt().minus(1).coerceAtLeast(0)
            longestMs = maxOf(longestMs, ms.roundToInt())
            intervals++
        }
        last = ns
    }
}

internal class ByteVision {
    var offer by mutableStateOf<VisionOffer?>(null)
    var approved by mutableStateOf<VisionOffer?>(null)
    var used: String? = null
    fun local(motion: Boolean) {
        approved = VisionOffer("local", motion, Long.MAX_VALUE)
    }
    var sample by mutableIntStateOf(0)
    var drawn = 0
    var drawnAt = 0L
    var stageMs = 0L
    var playerMs = 0L
    var scene = -1
    var decision = ""
    var actual = ""
    fun approve(request: VisionOffer) {
        if (offer != request || used == request.nonce || System.currentTimeMillis() >= request.until) return
        used = request.nonce
        offer = null
        approved = request
    }
}

@Composable
internal fun rememberByteVision(): ByteVision {
    val vision = remember { ByteVision() }
    LaunchedEffect(vision) {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return@LaunchedEffect
        while (isActive) {
            val request = withContext(Dispatchers.IO) { VisionOffer.read() }
            vision.offer = request?.takeUnless { it.nonce == vision.used }
            delay(1500)
        }
    }
    return vision
}

// Copy only the Stage layer. Never fall back to desktop pixels or a native video surface.
private fun scaledFrame(source: ImageBitmap, width: Int): ImageBitmap {
    val scale = minOf(1f, width.toFloat() / source.width, width * .75f / source.height)
    val size = IntSize(maxOf(1, (source.width * scale).roundToInt()), maxOf(1, (source.height * scale).roundToInt()))
    val out = ImageBitmap(size.width, size.height)
    Canvas(out).drawImageRect(source, androidx.compose.ui.unit.IntOffset.Zero, IntSize(source.width, source.height),
        androidx.compose.ui.unit.IntOffset.Zero, size, Paint().apply { filterQuality = FilterQuality.Low })
    return out
}

private fun jpeg(frame: ImageBitmap, quality: Int): ByteArray =
    Image.makeFromBitmap(frame.asSkiaBitmap()).use { image ->
        requireNotNull(image.encodeToData(EncodedImageFormat.JPEG, quality)).use {
            it.bytes
        }
    }

@Composable
internal fun visionLayer(vision: ByteVision, allowed: Boolean, view: String, clock: State<Long>,
                        playerMs: () -> Long, playing: Boolean, beat: (Long) -> String): Modifier {
    val request = vision.approved ?: return Modifier
    val focused = LocalWindowInfo.current.isWindowFocused
    val valid = rememberUpdatedState(allowed && focused)
    val readPlayer = rememberUpdatedState(playerMs)
    val running = rememberUpdatedState(playing)
    val section = rememberUpdatedState(beat)
    val layer = rememberGraphicsLayer()
    LaunchedEffect(request, allowed, focused, view) {
        if (!allowed || !focused) {
            vision.approved = null
            return@LaunchedEffect
        }
        try {
            delay(850) // let the menu and its outgoing fade leave the Stage
            check(request.until > System.currentTimeMillis())
            vision.scene = -1
            vision.decision = ""
            vision.actual = ""
            val timing = VisionTiming()
            val frames = mutableListOf<JsonObject>()
            val photos = mutableListOf<ByteArray>()
            val start = System.nanoTime()
            val ticker = launch {
                while (isActive) withFrameNanos { timing.frame(it) }
            }
            try {
                withTimeout(6000L) {
                    while (frames.size < (if (request.motion) 48 else 1)) {
                        val elapsed = (System.nanoTime() - start) / 1000000
                        if (request.motion && elapsed >= 4000) break
                        check(valid.value && System.currentTimeMillis() < request.until)
                        vision.sample++
                        do { withFrameNanos { } } while (vision.drawn != vision.sample)
                        val at = vision.stageMs
                        val raw = vision.playerMs
                        val scene = vision.scene
                        val decision = vision.decision
                        val observed = vision.actual
                        val time = (vision.drawnAt - start) / 1000000
                        val image = scaledFrame(layer.toImageBitmap(), if (request.motion) 720 else 1920)
                        val encoded = withContext(Dispatchers.Default) { jpeg(image, if (request.motion) 76 else 92) }
                        photos.add(encoded)
                        frames.add(buildJsonObject {
                            put("t", time); put("stageMs", at); put("playerMs", raw); put("playing", running.value)
                            put("beat", section.value(at)); put("scene", scene); put("clockDeltaMs", at - raw)
                            put("direction", decision); put("observed", observed); put("file", "frame" + photos.size + ".jpg")
                        })
                        if (!request.motion) break
                        delay((time + 83L - (System.nanoTime() - start) / 1000000).coerceAtLeast(0L))
                    }
                }
            } finally { ticker.cancel() }
            check(frames.isNotEmpty() && valid.value)
            val bytes = buildJsonObject {
                put("view", view); put("fps", if (request.motion) timing.fps else 0); put("intervals", timing.intervals)
                put("sampling", "Compose frame callbacks during capture. missed60 estimates missed 60 Hz intervals.")
                put("sync", "Stage clock minus latest player position in ms. Includes player reporting delay.")
                put("missed60", timing.missed60); put("longestMs", timing.longestMs)
                put("frames", JsonArray(frames))
            }.toString().encodeToByteArray()
            withContext(Dispatchers.IO) {
                ensureActive()
                check(valid.value)
                saveReview(bytes, photos)
            }
            NuvioToastController.show("Saved in Downloads / Byte Vision · local only")
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            NuvioToastController.show("Byte Vision timed out")
        } catch (_: Exception) {
            NuvioToastController.show("Byte Vision · capture or save failed")
        } finally {
            if (vision.approved == request) vision.approved = null
        }
    }
    return Modifier.drawWithContent {
        if (vision.sample != vision.drawn && allowed && focused) {
            vision.stageMs = clock.value
            vision.playerMs = readPlayer.value()
            vision.drawnAt = System.nanoTime()
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
            vision.drawn = vision.sample
        } else drawContent()
    }
}

private fun saveReview(report: ByteArray, photos: List<ByteArray>) {
    val folder = File(System.getProperty("user.home"), "Downloads/Byte Vision")
    Files.createDirectories(folder.toPath())
    val tmp = Files.createTempFile(folder.toPath(), "Stage-", ".tmp")
    val file = File(folder, "Stage-" + java.time.LocalDateTime.now().format(
        java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + ".zip")
    try {
        FileOutputStream(tmp.toFile()).use { writeReview(it, report, photos) }
        Files.move(tmp, file.toPath())
    } finally { Files.deleteIfExists(tmp) }
}

internal fun writeReview(out: java.io.OutputStream, report: ByteArray, photos: List<ByteArray>) {
    val data = Json.parseToJsonElement(report.decodeToString()).jsonObject
    val frames = data.getValue("frames").jsonArray
    require(photos.size == frames.size && photos.size in 1..48)
    val times = frames.joinToString(",") { it.jsonObject.getValue("t").jsonPrimitive.long.toString() }
    val player = """<!doctype html><meta charset="utf-8"><title>Byte Vision · Stage</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>body{background:#0e0d13;color:#faf8ff;max-width:1100px;margin:4vh auto;padding:0 4%;font:16px system-ui}
h1{font-size:22px} img{display:block;width:100%;max-height:70vh;object-fit:contain;background:#000}
nav{display:flex;align-items:center;gap:16px;margin:16px 0}button{padding:10px 20px;background:#dac2ff;color:#181120;border:0;border-radius:6px}
input{flex:1;min-width:0;accent-color:#dac2ff}p{color:#cabeda}</style>
<h1>Byte Vision / Stage</h1><img id="shot" src="frame1.jpg" alt="Captured Stage frame">
<nav><button id="play">Play</button><input id="seek" aria-label="Frame" type="range" min="0" value="0"><span id="time"></span></nav>
<p>Silent local capture · See report.json for playback timing and Director decisions.</p>
<script>
const times=[$times], button=document.querySelector('#play'), slider=document.querySelector('#seek');
let timer, i=0, start;
function draw(n){i=n;slider.value=n;document.querySelector('#shot').src='frame'+(n+1)+'.jpg';
document.querySelector('#time').textContent=(n+1)+' / '+times.length+' · '+times[n]+' ms'}
function stop(){cancelAnimationFrame(timer);timer=null;button.textContent='Play'}
function tick(){let n=i;while(n+1<times.length && times[n+1]<=performance.now()-start)n++;
if(n!==i)draw(n);if(i===times.length-1)stop();else timer=requestAnimationFrame(tick)}
slider.max=times.length-1;slider.oninput=()=>{stop();draw(+slider.value)};
button.disabled=times.length===1;button.onclick=()=>{if(timer)return stop();if(i===times.length-1)draw(0);
start=performance.now()-times[i];button.textContent='Pause';tick()};draw(0);
</script>"""
    ZipOutputStream(out).use { zip ->
        fun entry(name: String, bytes: ByteArray) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
        entry("review.html", player.encodeToByteArray())
        entry("report.json", report)
        photos.forEachIndexed { i, bytes -> entry("frame" + (i + 1) + ".jpg", bytes) }
    }
}
