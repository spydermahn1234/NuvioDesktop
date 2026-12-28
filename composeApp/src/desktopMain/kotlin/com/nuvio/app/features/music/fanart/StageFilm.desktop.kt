// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import co.touchlab.kermit.Logger
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.core.build.PackagedResources
import com.nuvio.app.features.cast.Ffmpeg
import com.nuvio.app.features.home.components.OnnxRuntimeNatives
import com.nuvio.app.features.music.parts.GraphicsCard
import com.nuvio.app.features.music.parts.ModelGate
import com.nuvio.app.features.player.ExternalProcessArgs
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode

private val log = Logger.withTag("StageFilm")

internal actual fun openStageFilm(source: TrailerPlaybackSource): StageFilm? {
    val ffmpeg = Ffmpeg.ffmpeg ?: return null.also { log.i { "No ffmpeg beside Nuvio: the video is shown as it is" } }
    if (!GraphicsCard.ready() || !ExternalProcessArgs.isSafe(source.videoUrl)) return null
    return DesktopStageFilm(source, ffmpeg)
}

/** The picture is read at this size, or at [SHARP_W] x [SHARP_H] when it has that much; the people are looked for at [LOOK_W] x [LOOK_H]. */
internal const val FILM_W = 1280
internal const val FILM_H = 720
private const val SHARP_W = 1920
private const val SHARP_H = 1080
/** fork:smooth-film - was 960 x 540: 32 ms on an RTX 3060 Ti, longer than the screen has for two pictures. This is 0.4 of the work for nearly the same shape. */
private const val LOOK_W = 640
private const val LOOK_H = 360
private const val AHEAD_MS = 1_100L
/** Those that were on are kept a moment: one of them may be being drawn. */
private const val BEHIND_MS = 500L

/**
 * fork:inside-the-video - Robust Video Matting (Shanchuan Lin et al., GPL-3.0; scripts/stage-film/make-people.py) says for every
 * frame who is in it, and remembers the frames before. Its answer on this graphics card is held against the processor's once.
 */
internal class PeopleModel private constructor(private val environment: OrtEnvironment, private val session: OrtSession) : AutoCloseable {
    private var kept: OrtSession.Result? = null
    private val input: FloatBuffer = ByteBuffer.allocateDirect(3 * LOOK_W * LOOK_H * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    fun forget() { ModelGate.card.free { kept?.close() }; kept = null }

    /** [rgba]: one frame of [w] x [h]. How much of each point of [LOOK_W] x [LOOK_H] is somebody. */
    fun look(rgba: ByteArray, w: Int = FILM_W, h: Int = FILM_H): FloatArray = ModelGate.card.run("people") {
        val plane = LOOK_W * LOOK_H
        for (y in 0 until LOOK_H) {
            val row = y * h / LOOK_H * w
            for (x in 0 until LOOK_W) {
                val from = (row + x * w / LOOK_W) * 4
                val at = y * LOOK_W + x
                input.put(at, (rgba[from].toInt() and 0xFF) / 255f)
                input.put(plane + at, (rgba[from + 1].toInt() and 0xFF) / 255f)
                input.put(2 * plane + at, (rgba[from + 2].toInt() and 0xFF) / 255f)
            }
        }
        val first = ArrayList<OnnxTensor>()
        fun make(b: FloatBuffer, vararg shape: Long) = OnnxTensor.createTensor(environment, b, shape).also { first += it }
        try {
            val before = kept
            val takes = HashMap<String, OnnxTensor>()
            takes["src"] = make(input.duplicate().apply { rewind() }, 1, 3, LOOK_H.toLong(), LOOK_W.toLong())
            takes["downsample_ratio"] = make(FloatBuffer.wrap(floatArrayOf(0.5f)), 1)
            for (i in 1..4) takes["r${i}i"] = before?.let { it.get("r${i}o").get() as OnnxTensor } ?: make(FloatBuffer.wrap(floatArrayOf(0f)), 1, 1, 1, 1)
            val answer = session.run(takes, setOf("pha", "r1o", "r2o", "r3o", "r4o"))
            before?.close()
            kept = answer
            val out = (answer.get("pha").get() as OnnxTensor).floatBuffer
            FloatArray(out.remaining()).also(out::get)
        } finally {
            first.forEach { it.close() }
        }
    }

    override fun close() { forget(); ModelGate.card.free { session.close() } }

    companion object {
        private fun bytes() = checkNotNull(PackagedResources.open("stage-film/people.onnx")) { "Missing model resource" }.use { it.readBytes() }

        fun onCard(): PeopleModel {
            OnnxRuntimeNatives.install()
            val environment = OrtEnvironment.getEnvironment()
            return PeopleModel(environment, GraphicsCard.session(environment, bytes()))
        }

        fun onProcessor(): PeopleModel {
            OnnxRuntimeNatives.install()
            val environment = OrtEnvironment.getEnvironment()
            return OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(2); o.setCPUArenaAllocator(false); PeopleModel(environment, environment.createSession(bytes(), o)) }
        }
    }
}

private const val FILM_SKSL = """
uniform shader picture;
uniform shader mask;
uniform float2 corner;
uniform float2 toPicture;
uniform float2 toMask;
uniform float bright;
uniform float people;
uniform float sharp;

half4 main(float2 p) {
    float2 q = p - corner;
    float2 at = q * toPicture;
    half a = 1.0;
    if (people > 0.5) {
        a = half(smoothstep(0.12, 0.92, float(mask.eval(q * toMask).r)));
        // Nobody here, as on most of the page: the picture is not worked out a second time.
        if (a <= 0.0) return half4(0.0);
    }
    half4 c = picture.eval(at);
    if (sharp > 0.0) {
        half3 n = picture.eval(at + float2(0, -1)).rgb;
        half3 s = picture.eval(at + float2(0, 1)).rgb;
        half3 w = picture.eval(at + float2(-1, 0)).rgb;
        half3 e = picture.eval(at + float2(1, 0)).rgb;
        half3 low = min(c.rgb, min(min(n, s), min(w, e)));
        half3 high = max(c.rgb, max(max(n, s), max(w, e)));
        c.rgb = clamp(c.rgb + (4.0 * c.rgb - n - s - w - e) * half(sharp), low, high);
    }
    return people < 0.5 ? half4(c.rgb * half(bright), 1.0) : half4(c.rgb * a, a);
}
"""

private const val SHARPEN = 0.3f

private val filmEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(FILM_SKSL) }

/** One frame, held by Skia outside the app's own memory. */
internal class DesktopFilmFrame(val atMs: Long, rgba: ByteArray, who: FloatArray, whoW: Int, whoH: Int, w: Int = FILM_W, h: Int = FILM_H) : FilmFrame {
    val picture = Image.makeRaster(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), rgba, w * 4)
    val mask = Image.makeRaster(ImageInfo(whoW, whoH, ColorType.GRAY_8, ColorAlphaType.OPAQUE), ByteArray(whoW * whoH) { (who[it].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte() }, whoW)

    /** The same, coarse: where words can stand. */
    val cover = FloatArray(StageFilm.COLS * StageFilm.ROWS) { i -> who[(i / StageFilm.COLS * 2 + 1) * whoH / (StageFilm.ROWS * 2) * whoW + (i % StageFilm.COLS * 2 + 1) * whoW / (StageFilm.COLS * 2)] }

    override fun picture(tall: Float, bright: Float): Brush = FilmBrush(this, tall, bright, people = false)
    override fun people(tall: Float): Brush = FilmBrush(this, tall, 1f, people = true)

    /** It may be let go while a page with it is being drawn: what is drawn already holds it, and nothing else may begin with it. */
    var closed = false
        private set
    @Synchronized fun close() { if (!closed) { closed = true; picture.close(); mask.close() } }
}

/** fork:stage-rehearsal - half grey, half clear, with somebody in the middle. */
internal actual fun rehearsalFilm(): StageFilm? = runCatching {
    val frame = DesktopFilmFrame(0, ByteArray(FILM_W * FILM_H * 4) { 90 }, FloatArray(LOOK_W * LOOK_H) { if (it % LOOK_W in LOOK_W / 3..LOOK_W * 2 / 3) 1f else 0f }, LOOK_W, LOOK_H)
    object : StageFilm {
        override fun at(ms: Long) = frame
        override fun covers(fromMs: Long, toMs: Long) = frame.cover
        override val failed = false
        override fun close() = frame.close()
    }
}.getOrNull()

private data class FilmBrush(val frame: DesktopFilmFrame, val tall: Float, val bright: Float, val people: Boolean) : ShaderBrush() {
    override fun createShader(size: Size): Shader = synchronized(frame) {
        if (frame.closed) return org.jetbrains.skia.Shader.makeColor(0).asComposeShader()
        val picture = frame.picture
        val mask = frame.mask
        val s = max(PAGE / picture.width, tall / picture.height)
        FirstDraws.saw(if (people) "the people in the video" else "the video")
        val b = RuntimeShaderBuilder(filmEffect)
        b.child("picture", picture.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.MITCHELL, null))
        b.child("mask", mask.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        b.uniform("corner", (PAGE - picture.width * s) / 2f, (tall - picture.height * s) / 2f)
        b.uniform("toPicture", 1f / s, 1f / s)
        b.uniform("toMask", mask.width / (picture.width * s), mask.height / (picture.height * s))
        b.uniform("bright", bright)
        b.uniform("people", if (people) 1f else 0f)
        // fork:sharper-video - an edge gets steeper, and never brighter or darker than what is beside it: no rims, no noise.
        b.uniform("sharp", SHARPEN)
        b.makeShader().asComposeShader()
    }
}

/** The last videos, as files: a video is asked for in pieces, as YouTube wants it, and once. */
private object FilmFiles {
    private const val PIECE = 4L * 1024 * 1024
    private const val MOST_BYTES = 700L * 1024 * 1024
    private const val KEEP = 2
    private val files = LinkedHashMap<String, File>()

    @Synchronized private fun kept(url: String): File? = files[url]?.takeIf { it.isFile }

    @Synchronized private fun keep(url: String, file: File) {
        file.deleteOnExit()
        files[url] = file
        while (files.size > KEEP) files.entries.iterator().let { all -> all.next().value.delete(); all.remove() }
    }

    suspend fun of(scope: CoroutineScope, url: String, headers: Map<String, String>): File? {
        kept(url)?.let { return it }
        val file = File.createTempFile("stage-", ".video", File(System.getProperty("java.io.tmpdir"), "nuvio-stage-film").apply { mkdirs() })
        val since = System.currentTimeMillis()
        try {
            var at = 0L
            var all = Long.MAX_VALUE
            var tries = 0
            file.outputStream().use { out ->
                while (at < all) {
                    scope.ensureActive()
                    val c = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 20_000
                        headers.forEach { (name, value) -> setRequestProperty(name, value) }
                        setRequestProperty("Range", "bytes=$at-${at + PIECE - 1}")
                    }
                    try {
                        val code = c.responseCode
                        if (code != 206 && code != 200) error("HTTP $code")
                        all = if (code == 200) (if (at > 0) error("no ranges") else c.contentLengthLong) else c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: error("no length")
                        if (all !in 1..MOST_BYTES) error("${all / 1_048_576} MB")
                        val got = c.inputStream.use { it.copyTo(out) }
                        if (got <= 0) error("nothing came")
                        at += got
                        tries = 0
                    } catch (error: java.io.IOException) {
                        // Whatever had come of this piece is in the file already: begin it again where the file ends.
                        out.flush()
                        at = file.length()
                        if (++tries > 4) throw error
                        delay(1_000L * tries)
                    } finally {
                        c.disconnect()
                    }
                }
            }
            log.i { "The video is here: ${all / 1_048_576} MB in ${(System.currentTimeMillis() - since) / 1_000} s" }
            keep(url, file)
            return file
        } catch (error: Throwable) {
            file.delete()
            if (error is kotlinx.coroutines.CancellationException) throw error
            log.w { "The video did not come for the Stage: ${error.message}" }
            return null
        }
    }
}

internal class DesktopStageFilm(private val source: TrailerPlaybackSource, private val ffmpeg: File, private val people: () -> PeopleModel = PeopleModel::onCard) : StageFilm {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val frames = ArrayDeque<DesktopFilmFrame>()
    @Volatile private var wanted = 0L
    @Volatile private var asked = false
    @Volatile override var failed = false
        private set
    private var process: Process? = null
    private val w = if (source.heightPx >= 780) SHARP_W else FILM_W
    private val h = if (source.heightPx >= 780) SHARP_H else FILM_H

    init {
        scope.launch {
            try {
                read()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Throwable) {
                log.w(error) { "The Stage cannot draw this video" }
                failed = true
            }
        }.invokeOnCompletion { stop(); clear() }
    }

    override fun at(ms: Long): FilmFrame? {
        wanted = ms
        asked = true
        return synchronized(frames) {
            frames.lastOrNull { it.atMs <= ms + 17L }?.takeIf { ms - it.atMs < 400L }?.also { now ->
                // There is a new picture: the one that stood since the jump is not needed any more.
                if (left !== now) { left?.close(); left = null }
                shown = now
            }
        }
    }

    override fun covers(fromMs: Long, toMs: Long): FloatArray? = synchronized(frames) {
        val some = frames.filter { it.atMs in fromMs..toMs }.takeIf { it.size >= 3 } ?: return null
        FloatArray(StageFilm.COLS * StageFilm.ROWS) { i -> some.sumOf { it.cover[i].toDouble() }.toFloat() / some.size }
    }

    override fun close() { stop(); scope.cancel() }

    @Synchronized private fun stop() { process?.destroyForcibly(); process = null }

    /** The picture on the page, and the one that stands there after a jump until the next has come. */
    private var shown: DesktopFilmFrame? = null
    private var left: DesktopFilmFrame? = null

    /**
     * fork:film-memory - every picture is let go here: a second and a half of them are 400 MB, which Java does not see, so left to it
     * they stayed for minutes. Only the one on the page is kept, until [at] has another.
     */
    private fun clear() = synchronized(frames) {
        if (left !== shown) left?.close()
        left = shown
        frames.forEach { if (it !== shown) it.close() }
        frames.clear()
    }

    private suspend fun read() {
        val listed = "/manifest/" in source.videoUrl || ".m3u8" in source.videoUrl
        val from = if (listed) null else FilmFiles.of(scope, source.videoUrl, source.headers)
        if (from == null && !listed) { failed = true; return }
        while (!asked) delay(20)
        people().use { model ->
            log.i { "The video has ${source.heightPx} lines, drawn from ${w}x$h" }
            val rgba = ByteArray(w * h * 4)
            var checked = false
            val rate = from?.let(::rateOf) ?: FPS.toDouble()
            log.i { "The video is drawn with ${"%.2f".format(Locale.ROOT, rate)} pictures a second" }
            val pace = FilmPace(1_000 / rate)
            var who = FloatArray(0)
            while (scope.isActive) {
                val start = wanted.coerceAtLeast(0L)
                model.forget()
                who = FloatArray(0)
                val sound = open(from, start, rate)
                var n = 0
                var spent = 0L
                var onCard = 0L
                var looked = 0
                while (scope.isActive) {
                    val lastAt = start + (n * 1_000L / rate).toLong()
                    val now = wanted
                    // Somebody jumped in the song.
                    if (now < start - 300L || now > lastAt + 1_500L) break
                    if (lastAt - now > AHEAD_MS) { delay(8); continue }
                    try {
                        sound.readFully(rgba)
                    } catch (end: EOFException) {
                        if (n == 0 && start == 0L) error("ffmpeg gave no picture")
                        // The video is over; a jump back opens it again.
                        while (scope.isActive && wanted >= start - 300L) { drop(); delay(100) }
                        break
                    }
                    n++
                    // Too late to be seen: caught up with, not drawn.
                    if (lastAt < wanted - 60L) continue
                    // fork:sharper-video - every picture is shown. Where the card is too slow to look for people in each, the
                    // next one goes with where they were a moment ago.
                    val looks = who.isEmpty() || n % pace.every == 0
                    val since = System.nanoTime()
                    if (looks) { who = model.look(rgba, w, h); onCard += System.nanoTime() - since }
                    if (!checked) {
                        checked = true
                        check(rgba, who)
                    }
                    val frame = DesktopFilmFrame(lastAt, rgba, who, LOOK_W, LOOK_H, w, h)
                    synchronized(frames) { frames.addLast(frame) }
                    drop()
                    if (!looks) continue
                    spent += System.nanoTime() - since
                    if (++looked == 60) {
                        val ms = spent / 60 / 1_000_000
                        val card = onCard / 60 / 1_000_000
                        log.i { "Who is in the video: $ms ms a frame, every ${if (pace.every == 1) "" else "${pace.every}. "}frame; $card ms of it the model" }
                        if (!pace.took(card, ms)) error("$ms ms a frame is too slow")
                        onCard = 0L
                        spent = 0L
                        looked = 0
                    }
                }
                stop()
                clear()
            }
        }
    }

    /** The first answer of the graphics card beside the processor's: a card that counts wrongly would put holes in people. */
    private fun check(rgba: ByteArray, who: FloatArray) {
        val sure = PeopleModel.onProcessor().use { it.look(rgba, w, h) }
        val off = who.indices.sumOf { abs(who[it] - sure[it]).toDouble() } / who.size
        log.i { "The graphics card and the processor are ${"%.5f".format(Locale.ROOT, off)} apart" }
        check(off < 0.03) { "The graphics card counts wrongly ($off)" }
        GraphicsCard.worked()
    }

    private fun drop() = synchronized(frames) {
        while (frames.size > 1 && frames[1].atMs < wanted - BEHIND_MS) frames.removeFirst().close()
    }

    /** The video's own pictures a second: 24 shown as 30 stumble. One of 50 or 60 is shown with half of them. */
    private fun rateOf(file: File): Double? = runCatching {
        val p = ProcessBuilder(ffmpeg.absolutePath, "-hide_banner", "-nostdin", "-i", file.absolutePath).redirectErrorStream(true).start()
        FilmRate.of(p.inputStream.bufferedReader().use { it.readText() })
    }.getOrNull()

    private fun open(file: File?, startMs: Long, rate: Double): DataInputStream {
        val command = buildList {
            add(ffmpeg.absolutePath)
            addAll(listOf("-hide_banner", "-nostdin", "-v", "error", "-hwaccel", "auto"))
            if (file == null) addAll(Ffmpeg.inputHeaderArgs(source.headers))
            if (startMs > 0) addAll(listOf("-ss", "%.3f".format(Locale.ROOT, startMs / 1_000.0)))
            addAll(listOf("-i", file?.absolutePath ?: source.videoUrl, "-map", "0:v:0", "-an", "-sn"))
            addAll(listOf("-vf", "fps=${"%.3f".format(Locale.ROOT, rate)},scale=$w:$h:force_original_aspect_ratio=decrease:flags=lanczos,pad=$w:$h:(ow-iw)/2:(oh-ih)/2", "-pix_fmt", "rgba", "-f", "rawvideo", "pipe:1"))
        }
        val started = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        synchronized(this) { process = started }
        return DataInputStream(started.inputStream.buffered(1 shl 20))
    }

    private companion object { const val FPS = 30 }
}

/**
 * fork:smooth-film - in how many pictures people are looked for. The card draws the page as well, and does not leave a model half
 * way: with 32 of every 40 ms taken by it, the whole of Nuvio went at 37 pictures a second in place of 60. So the model gets [SHARE]
 * of the card at most. The pictures between go with where the people were a moment ago.
 */
internal class FilmPace(private val pictureMs: Double) {
    var every = 2
        private set
    private var easy = 0
    private var tries = 0

    /** [card]: what one look took of the card, [all]: with what is done around it. False: it is too slow for this video. */
    fun took(card: Long, all: Long): Boolean {
        val needed = (1..MOST).firstOrNull { card <= pictureMs * it * SHARE } ?: MOST
        when {
            needed > every -> { every = needed; easy = 0 }
            // The card may only have been busy with taking the song apart: more are tried again, three times at most.
            every > 1 && card <= pictureMs * (every - 1) * EASY -> if (++easy >= 3 && tries < 3) { every--; easy = 0; tries++ }
            else -> easy = 0
        }
        // Every third is still where they are; less than that is not.
        return every < MOST || all <= pictureMs * MOST - 4
    }

    private companion object { const val MOST = 3; const val SHARE = 0.4; const val EASY = 0.33 }
}

internal object FilmRate {
    private val SAID = Regex("Video:.*?, (\\d+(?:\\.\\d+)?) fps")

    /** From what ffmpeg says of a file; null when it says nothing that can be believed. */
    fun of(said: String): Double? = SAID.find(said)?.groupValues?.get(1)?.toDoubleOrNull()?.let { fps ->
        val exact = when (fps) { 23.98 -> 24_000 / 1_001.0; 29.97 -> 30_000 / 1_001.0; 59.94 -> 60_000 / 1_001.0; else -> fps }
        (if (exact > 31) exact / 2 else exact).takeIf { it in 12.0..31.0 }
    }
}
