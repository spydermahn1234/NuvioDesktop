package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * fork:auditorium crowd - the sound of a cinema full of people waiting for the film, made from nothing but maths.
 *
 * Pure Kotlin with no platform audio, so it can be tested; the desktop feeds [render]'s samples to the sound card.
 *
 * How it is built, from the inside out:
 * - **Talkers.** Up to [TALKERS] people talking quietly. Each one is a soft buzz (a voice's pitch, 90-220 Hz) mixed with
 *   breath noise, sent through three resonant filters tuned to a vowel's formants. Every syllable (120-300 ms) the
 *   formants glide to a new random vowel and the loudness swells and dips, and the talker speaks in phrases
 *   (1-4 s) with pauses (0.5-3 s) between them. Each sits at a fixed place left to right and at a distance: far ones are
 *   quieter, duller and mostly heard through the room. How many are talking follows the murmur: at 0.2 a few voices
 *   close by, at 1.0 the whole hall.
 * - **The room.** A small stereo reverb (Freeverb-style combs and allpasses, about 1.5 s, with the highs damped) blurs
 *   the voices into a murmur, the whole mix is gently low-passed (~3.5 kHz) so no word is ever clear, and a very quiet
 *   pink-noise air-conditioning hum sits underneath.
 * - **Activity.** Seat creaks, the soft thump of someone sitting down, footsteps on carpet, the odd cough and, rarely,
 *   someone laughing - sparse random events whose rate follows the activity.
 *
 * With `babble = false` ([render]) only the activity sounds play, for when a real recording carries the murmur.
 *
 * The murmur's loudness is `murmur^1.3 * 0.22` (smoothed over about a quarter of a second, so the hush as the house
 * lights go down is a smooth fade), the activity sounds add on top, and the mix is soft-clipped. The setup (who talks,
 * where they sit, their voices) and every random choice after it come from the seed, so a seed always sounds the same.
 *
 * [render] allocates nothing and is cheap: a few hundred multiply-adds per stereo frame.
 */
internal class CrowdSynth(
    seed: Int,
    private val sampleRate: Int,
    /**
     * fork:auditorium surround - when set, [render]'s `spatial` buffer gets the seat events (creaks, thumps, steps,
     * coughs) panned around you on these speakers, mostly beside and behind; the stereo output keeps their room.
     */
    private val speakers: CrowdSpeakers? = null,
) {

    // ---- the random numbers the audio loop uses (xorshift: no allocation, deterministic) ----

    private var rng: Int = (seed * -0x61c88647 + 0x2545F491).let { if (it == 0) 1 else it }

    /** White noise in -1..1. */
    private fun white(): Float {
        var x = rng
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rng = x
        return x.toFloat() * (1f / 2147483648f)
    }

    /** Uniform in 0..1. */
    private fun uni(): Float = white() * 0.5f + 0.5f

    private fun between(low: Float, high: Float): Float = low + (high - low) * uni()

    private fun secondsToSamples(seconds: Float): Int = (seconds * sampleRate).toInt().coerceAtLeast(1)

    private val sr = sampleRate.toFloat()

    // ---- overall smoothing (control rate: every CTRL samples) ----

    private var controlLeft = 0
    private var murmur = 0f
    private var activity = 0f
    private val smoothK = 1f - exp(-CTRL / (0.25f * sr))
    private var babbleGain = 0f
    private var babbleGainStep = 0f
    private var airGain = 0f
    private var airGainStep = 0f
    /** A slow random swell of the whole crowd, about +-1.5 dB over several seconds. */
    private var swell = 1f
    private var swellTarget = 1f
    private var swellLeft = 0

    // ---- talkers ----

    private val tPanL = FloatArray(TALKERS)
    private val tPanR = FloatArray(TALKERS)
    private val tDry = FloatArray(TALKERS)
    private val tSend = FloatArray(TALKERS)
    private val tLpA = FloatArray(TALKERS)
    private val tLp = FloatArray(TALKERS)
    private val tLevel = FloatArray(TALKERS)
    private val tF0Base = FloatArray(TALKERS)
    private val tF0 = FloatArray(TALKERS)
    private val tF0Target = FloatArray(TALKERS)
    private val tF0Inc = FloatArray(TALKERS)
    private val tPhase = FloatArray(TALKERS)
    private val tOpen = FloatArray(TALKERS)
    private val tVoiced = FloatArray(TALKERS)
    private val tFormantScale = FloatArray(TALKERS)
    private val tSylP = FloatArray(TALKERS)
    private val tSylInc = FloatArray(TALKERS)
    private val tTalking = BooleanArray(TALKERS)
    private val tPhraseLeft = IntArray(TALKERS)
    private val tGate = FloatArray(TALKERS)
    private val tPresence = FloatArray(TALKERS)
    private val tActive = BooleanArray(TALKERS)
    private val tLaugh = IntArray(TALKERS)
    private val tBoost = FloatArray(TALKERS)

    // Three formants per talker, at [t * 3 + k].
    private val fCur = FloatArray(TALKERS * 3)
    private val fTarget = FloatArray(TALKERS * 3)
    private val fCoef = FloatArray(TALKERS * 3)
    private val fQ = FloatArray(TALKERS * 3)
    private val fLow = FloatArray(TALKERS * 3)
    private val fBand = FloatArray(TALKERS * 3)

    private val gateK = 1f - exp(-1f / (0.04f * sr))
    private val formantGlideK = 1f - exp(-CTRL / (0.035f * sr))
    private val f0GlideK = 1f - exp(-CTRL / (0.07f * sr))
    private val presenceK = 1f - exp(-CTRL / (0.6f * sr))

    // ---- activity events (creaks, thumps, steps, coughs) ----

    private val eType = IntArray(EVENTS)
    private val eDelay = IntArray(EVENTS)
    private val eAge = IntArray(EVENTS)
    private val eLen = IntArray(EVENTS)
    private val eExcLen = IntArray(EVENTS)
    private val eGL = FloatArray(EVENTS)
    private val eGR = FloatArray(EVENTS)
    private val eSend = FloatArray(EVENTS)
    private val ePan = FloatArray(EVENTS)
    private val ePanStep = FloatArray(EVENTS)
    private val eAmp = FloatArray(EVENTS)
    private val eEnv = FloatArray(EVENTS)
    private val eAtkEnv = FloatArray(EVENTS)
    private val eDecay = FloatArray(EVENTS)
    private val eAtkDecay = FloatArray(EVENTS)
    private val eTimer = IntArray(EVENTS)
    private val eInterval = IntArray(EVENTS)
    private val eCount = IntArray(EVENTS)
    private val eClick = FloatArray(EVENTS)
    private val eClickDrift = FloatArray(EVENTS)
    private val eModes = IntArray(EVENTS)
    private val eDirect = FloatArray(EVENTS)
    private val eLpA = FloatArray(EVENTS)
    private val eLp1 = FloatArray(EVENTS)
    private val eLp2 = FloatArray(EVENTS)
    private val mC1 = FloatArray(EVENTS * 3)
    private val mC2 = FloatArray(EVENTS * 3)
    private val mNorm = FloatArray(EVENTS * 3)
    private val mY1 = FloatArray(EVENTS * 3)
    private val mY2 = FloatArray(EVENTS * 3)
    // fork:auditorium surround - each event's place around you and its speaker gains (with [speakers] only).
    private val spatialChannels = speakers?.channels ?: 0
    private val eBehind = BooleanArray(EVENTS)
    private val eSpk = FloatArray(EVENTS * spatialChannels)

    // ---- the room ----

    private val ratio = sr / 44100f
    private val combL = Array(COMB_LENGTHS.size) { FloatArray((COMB_LENGTHS[it] * ratio).toInt()) }
    private val combR = Array(COMB_LENGTHS.size) { FloatArray(((COMB_LENGTHS[it] + STEREO_SPREAD) * ratio).toInt()) }
    private val combIdxL = IntArray(COMB_LENGTHS.size)
    private val combIdxR = IntArray(COMB_LENGTHS.size)
    private val combFiltL = FloatArray(COMB_LENGTHS.size)
    private val combFiltR = FloatArray(COMB_LENGTHS.size)
    private val apL = Array(ALLPASS_LENGTHS.size) { FloatArray((ALLPASS_LENGTHS[it] * ratio).toInt()) }
    private val apR = Array(ALLPASS_LENGTHS.size) { FloatArray(((ALLPASS_LENGTHS[it] + STEREO_SPREAD) * ratio).toInt()) }
    private val apIdxL = IntArray(ALLPASS_LENGTHS.size)
    private val apIdxR = IntArray(ALLPASS_LENGTHS.size)

    // Master low-pass (two one-poles per side) and the air-conditioning bed (pink noise, low-passed).
    private val masterA = 1f - exp(-2f * PI.toFloat() * MASTER_CUTOFF / sr)
    private var mL1 = 0f
    private var mL2 = 0f
    private var mR1 = 0f
    private var mR2 = 0f
    private val airA = 1f - exp(-2f * PI.toFloat() * 700f / sr)
    private var pL0 = 0f
    private var pL1 = 0f
    private var pL2 = 0f
    private var pR0 = 0f
    private var pR1 = 0f
    private var pR2 = 0f
    private var airL = 0f
    private var airR = 0f

    init {
        val setup = Random(seed)
        // Nearest first, so a low murmur is a few voices close by.
        val distances = FloatArray(TALKERS) { setup.nextFloat() }.also { it.sort() }
        for (t in 0 until TALKERS) {
            val d = (0.08f + 0.92f * distances[t]).coerceIn(0f, 1f)
            val spread = 0.95f - 0.3f * d
            val pan = (setup.nextFloat() * 2f - 1f) * spread
            val angle = (pan + 1f) * (PI.toFloat() / 4f)
            tPanL[t] = cos(angle)
            tPanR[t] = sin(angle)
            tLevel[t] = (0.65f + 0.35f * setup.nextFloat()) / (1f + 2.2f * d)
            tDry[t] = 0.05f + 0.8f * (1f - d) * (1f - d)
            tSend[t] = 0.55f + 0.45f * d
            val cutoff = 4200f - 2700f * d
            tLpA[t] = 1f - exp(-2f * PI.toFloat() * cutoff / sr)
            val female = setup.nextBoolean()
            tF0Base[t] = if (female) 165f + 55f * setup.nextFloat() else 90f + 50f * setup.nextFloat()
            tFormantScale[t] = (if (female) 1.12f else 1f) * (0.96f + 0.08f * setup.nextFloat())
            tOpen[t] = 0.55f + 0.15f * setup.nextFloat()
            tVoiced[t] = 0.45f + 0.35f * setup.nextFloat()
            tF0[t] = tF0Base[t]
            tF0Target[t] = tF0Base[t]
            tF0Inc[t] = tF0Base[t] / sr
            tPhase[t] = setup.nextFloat()
            tSylP[t] = setup.nextFloat()
            tSylInc[t] = 1f / (0.2f * sr)
            tTalking[t] = setup.nextFloat() < 0.5f
            tPhraseLeft[t] = (setup.nextFloat() * 2.5f * sr).toInt() + 1
            tBoost[t] = 1f
            val vowel = setup.nextInt(VOWEL_F1.size)
            for (k in 0 until 3) {
                val f = vowelFormant(vowel, k) * tFormantScale[t]
                fCur[t * 3 + k] = f
                fTarget[t * 3 + k] = f
            }
            updateFormantCoefs(t)
        }
        rng = rng xor setup.nextInt().let { if (it == 0) 0x1234567 else it }
        if (rng == 0) rng = 1
    }

    /** Whether the talkers and the air are on (false when a real recording plays the murmur instead). */
    private var babbleOn = true

    /**
     * Renders [frames] stereo frames into [out] (interleaved left/right, so `2 * frames` floats), each within -1..1.
     * [murmur] and [activity] are targets in 0..1; the synth eases towards them. With [babble] false only the
     * activity sounds play (seats, steps, coughs and their room): no talkers, no laughs, no air - a recording of a
     * real crowd (CrowdLoop) carries the murmur then. [murmur] still eases, so switching back is smooth.
     */
    fun render(
        out: FloatArray,
        frames: Int,
        murmur: Float,
        activity: Float,
        babble: Boolean = true,
        /** fork:auditorium surround - with [speakers]: the events' dry sound, added in, `frames * channels` floats. */
        spatial: FloatArray? = null,
    ) {
        babbleOn = babble
        val space = if (speakers != null) spatial else null
        val murmurTarget = if (murmur.isNaN()) 0f else murmur.coerceIn(0f, 1f)
        val activityTarget = if (activity.isNaN()) 0f else activity.coerceIn(0f, 1f)
        for (i in 0 until frames) {
            if (controlLeft <= 0) {
                control(murmurTarget, activityTarget)
                controlLeft = CTRL
            }
            controlLeft--
            babbleGain += babbleGainStep
            airGain += airGainStep

            // Talkers.
            var dryL = 0f
            var dryR = 0f
            var send = 0f
            for (t in 0 until TALKERS) {
                if (!tActive[t]) continue
                tGate[t] += ((if (tTalking[t]) 1f else 0f) - tGate[t]) * gateK
                var p = tSylP[t] + tSylInc[t]
                if (p >= 1f) {
                    p -= 1f
                    newSyllable(t)
                }
                tSylP[t] = p
                val env = 0.12f + 0.88f * 4f * p * (1f - p)
                var phase = tPhase[t] + tF0Inc[t]
                if (phase >= 1f) phase -= 1f
                tPhase[t] = phase
                val x = phase / tOpen[t]
                val glottal = if (x < 1f) (2f * x - 3f * x * x) * 1.6875f else 0f
                val voiced = if (tLaugh[t] > 0) (if (p < 0.3f) 0.15f else 0.9f) else tVoiced[t]
                val source = glottal * voiced + white() * (1f - voiced) * 0.7f
                val s = source * env * tGate[t] * tPresence[t] * tLevel[t] * tBoost[t]
                var voice = 0f
                val base = t * 3
                for (k in 0 until 3) {
                    val j = base + k
                    val f = fCoef[j]
                    val q = fQ[j]
                    val low = fLow[j] + f * fBand[j]
                    val high = s - low - q * fBand[j]
                    val band = fBand[j] + f * high
                    fLow[j] = low
                    fBand[j] = band
                    voice += band * q * FORMANT_GAIN[k]
                }
                val lp = tLp[t] + tLpA[t] * (voice - tLp[t])
                tLp[t] = lp
                dryL += lp * tPanL[t] * tDry[t]
                dryR += lp * tPanR[t] * tDry[t]
                send += lp * tSend[t]
            }
            val g = babbleGain * BABBLE_NORM * swell
            var left = dryL * g
            var right = dryR * g
            var reverbIn = send * g * BABBLE_SEND

            // Activity events.
            for (v in 0 until EVENTS) {
                if (eType[v] == NONE) continue
                if (eDelay[v] > 0) {
                    eDelay[v]--
                    continue
                }
                val y = eventSample(v)
                if (space != null) {
                    val base = i * spatialChannels
                    val g = v * spatialChannels
                    for (c in 0 until spatialChannels) space[base + c] += y * eSpk[g + c]
                } else {
                    left += y * eGL[v]
                    right += y * eGR[v]
                }
                reverbIn += y * eSend[v]
                eAge[v]++
                if (eAge[v] >= eLen[v]) freeEvent(v)
            }

            // The room.
            reverbIn += 1e-15f // keeps the reverb's state out of slow denormal numbers when silent
            var wetL = 0f
            var wetR = 0f
            for (c in combL.indices) {
                val bufL = combL[c]
                val il = combIdxL[c]
                val outL = bufL[il]
                combFiltL[c] = outL * (1f - DAMP) + combFiltL[c] * DAMP
                bufL[il] = reverbIn + combFiltL[c] * FEEDBACK
                combIdxL[c] = if (il + 1 >= bufL.size) 0 else il + 1
                wetL += outL

                val bufR = combR[c]
                val ir = combIdxR[c]
                val outR = bufR[ir]
                combFiltR[c] = outR * (1f - DAMP) + combFiltR[c] * DAMP
                bufR[ir] = reverbIn + combFiltR[c] * FEEDBACK
                combIdxR[c] = if (ir + 1 >= bufR.size) 0 else ir + 1
                wetR += outR
            }
            for (a in apL.indices) {
                val bufL = apL[a]
                val il = apIdxL[a]
                val bl = bufL[il]
                bufL[il] = wetL + bl * 0.5f
                wetL = bl - wetL
                apIdxL[a] = if (il + 1 >= bufL.size) 0 else il + 1

                val bufR = apR[a]
                val ir = apIdxR[a]
                val br = bufR[ir]
                bufR[ir] = wetR + br * 0.5f
                wetR = br - wetR
                apIdxR[a] = if (ir + 1 >= bufR.size) 0 else ir + 1
            }
            left += wetL * WET
            right += wetR * WET

            // Gentle low-pass so nothing is ever word-clear.
            mL1 += masterA * (left - mL1)
            mL2 += masterA * (mL1 - mL2)
            mR1 += masterA * (right - mR1)
            mR2 += masterA * (mR1 - mR2)

            // Air conditioning: pink noise (Paul Kellet's economy filter), dulled.
            val wl = white()
            pL0 = 0.99765f * pL0 + wl * 0.0990460f
            pL1 = 0.96300f * pL1 + wl * 0.2965164f
            pL2 = 0.57000f * pL2 + wl * 1.0526913f
            airL += airA * ((pL0 + pL1 + pL2 + wl * 0.1848f) - airL)
            val wr = white()
            pR0 = 0.99765f * pR0 + wr * 0.0990460f
            pR1 = 0.96300f * pR1 + wr * 0.2965164f
            pR2 = 0.57000f * pR2 + wr * 1.0526913f
            airR += airA * ((pR0 + pR1 + pR2 + wr * 0.1848f) - airR)

            out[2 * i] = tanh(mL2 + airL * airGain)
            out[2 * i + 1] = tanh(mR2 + airR * airGain)
        }
    }

    /** Every [CTRL] samples: ease the levels, bring talkers in and out, move formants and pitch, start events. */
    private fun control(murmurTarget: Float, activityTarget: Float) {
        murmur += (murmurTarget - murmur) * smoothK
        activity += (activityTarget - activity) * smoothK
        if (murmur < 1e-6f) murmur = 0f
        if (activity < 1e-6f) activity = 0f

        val gainTarget = if (murmur == 0f || !babbleOn) 0f else murmur.pow(1.3f) * MURMUR_GAIN
        babbleGainStep = (gainTarget - babbleGain) / CTRL
        val airTarget = if (babbleOn) murmur * AIR else 0f
        airGainStep = (airTarget - airGain) / CTRL

        swellLeft -= CTRL
        if (swellLeft <= 0) {
            swellTarget = between(0.84f, 1.16f)
            swellLeft = secondsToSamples(between(2.5f, 6f))
        }
        swell += (swellTarget - swell) * (CTRL / (2f * sr))

        // How many talk: none at 0, a few close by at 0.2, everyone at 1.
        val count = if (murmur <= 0.002f || !babbleOn) 0f else 1.5f + murmur * (TALKERS - 1.5f)
        for (t in 0 until TALKERS) {
            val presenceTarget = (count - t).coerceIn(0f, 1f)
            tPresence[t] += (presenceTarget - tPresence[t]) * presenceK
            if (tPresence[t] < 1e-4f && presenceTarget == 0f) tPresence[t] = 0f

            tPhraseLeft[t] -= CTRL
            if (tPhraseLeft[t] <= 0 && tLaugh[t] == 0) {
                tTalking[t] = !tTalking[t]
                tPhraseLeft[t] = secondsToSamples(if (tTalking[t]) between(1f, 4f) else between(0.5f, 3f))
            }

            val active = tPresence[t] > 0f && (tTalking[t] || tGate[t] > 1e-4f)
            if (!active && tActive[t]) {
                tGate[t] = 0f
                tLp[t] = 0f
                for (k in 0 until 3) {
                    fLow[t * 3 + k] = 0f
                    fBand[t * 3 + k] = 0f
                }
            }
            tActive[t] = active
            if (!active) continue

            tF0[t] += (tF0Target[t] - tF0[t]) * f0GlideK
            tF0Inc[t] = tF0[t] / sr
            for (k in 0 until 3) {
                val j = t * 3 + k
                fCur[j] += (fTarget[j] - fCur[j]) * formantGlideK
            }
            updateFormantCoefs(t)
        }

        // Events, as random arrivals at rates that follow the activity.
        if (activity > 0f) {
            val perStep = activity * CTRL / sr
            if (uni() < CREAK_RATE * perStep) startCreak(0)
            if (uni() < THUMP_RATE * perStep) startThump()
            if (uni() < STEPS_RATE * perStep) startSteps()
            if (uni() < COUGH_RATE * perStep) startCough()
            if (babbleOn && murmur > 0.25f && uni() < LAUGH_RATE * perStep) startLaugh(count)
        }
    }

    private fun updateFormantCoefs(t: Int) {
        for (k in 0 until 3) {
            val j = t * 3 + k
            val fc = fCur[j].coerceIn(80f, sr * 0.2f)
            fCoef[j] = 2f * sin(PI.toFloat() * fc / sr)
            fQ[j] = (FORMANT_BANDWIDTH[k] / fc).coerceIn(0.03f, 1.2f)
        }
    }

    private fun newSyllable(t: Int) {
        val laughing = tLaugh[t] > 0
        val vowel: Int
        val seconds: Float
        if (laughing) {
            tLaugh[t]--
            vowel = LAUGH_VOWELS[(uni() * LAUGH_VOWELS.size).toInt().coerceAtMost(LAUGH_VOWELS.size - 1)]
            seconds = between(0.10f, 0.15f)
            tF0Target[t] = tF0Target[t] * 0.96f
            if (tLaugh[t] == 0) {
                tBoost[t] = 1f
                tTalking[t] = false
                tPhraseLeft[t] = secondsToSamples(between(0.6f, 1.6f))
            }
        } else {
            vowel = (uni() * VOWEL_F1.size).toInt().coerceAtMost(VOWEL_F1.size - 1)
            seconds = between(0.12f, 0.30f)
            tF0Target[t] = tF0Base[t] * between(0.88f, 1.18f)
        }
        tSylInc[t] = 1f / (seconds * sr)
        for (k in 0 until 3) fTarget[t * 3 + k] = vowelFormant(vowel, k) * tFormantScale[t] * between(0.95f, 1.05f)
    }

    private fun vowelFormant(vowel: Int, k: Int): Float = when (k) {
        0 -> VOWEL_F1[vowel]
        1 -> VOWEL_F2[vowel]
        else -> VOWEL_F3[vowel]
    }

    // ---- events ----

    private fun freeSlot(): Int {
        for (v in 0 until EVENTS) if (eType[v] == NONE) return v
        return -1
    }

    private fun freeEvent(v: Int) {
        eType[v] = NONE
        eLp1[v] = 0f
        eLp2[v] = 0f
        for (k in 0 until 3) {
            mY1[v * 3 + k] = 0f
            mY2[v * 3 + k] = 0f
        }
    }

    private fun placeEvent(v: Int, pan: Float, amp: Float) {
        ePan[v] = pan.coerceIn(-1f, 1f)
        // fork:auditorium surround - most seat sounds come from beside and behind you (a draw only with speakers).
        if (speakers != null) eBehind[v] = uni() < BEHIND_SHARE
        setPan(v)
        eAmp[v] = amp
        eSend[v] = 0.35f + 0.3f * uni()
        eAge[v] = 0
        eDelay[v] = 0
        eEnv[v] = 0f
        eAtkEnv[v] = 0f
        eModes[v] = 0
        eDirect[v] = 0f
        ePanStep[v] = 0f
    }

    private fun setPan(v: Int) {
        val angle = (ePan[v] + 1f) * (PI.toFloat() / 4f)
        eGL[v] = cos(angle)
        eGR[v] = sin(angle)
        speakers?.gains(CrowdSpeakers.eventAzimuth(ePan[v], eBehind[v]), eSpk, v * spatialChannels)
    }

    /** A two-pole resonator for mode [k] of event [v]; [norm] scales an impulse to about [gain] peak. */
    private fun setMode(v: Int, k: Int, freq: Float, tau: Float, gain: Float) {
        val w = 2f * PI.toFloat() * freq / sr
        val r = exp(-1f / (tau * sr))
        mC1[v * 3 + k] = 2f * r * cos(w)
        mC2[v * 3 + k] = r * r
        mNorm[v * 3 + k] = gain * sin(w)
        mY1[v * 3 + k] = 0f
        mY2[v * 3 + k] = 0f
    }

    private fun startCreak(delay: Int) {
        val v = freeSlot()
        if (v < 0) return
        placeEvent(v, between(-0.9f, 0.9f), between(0.25f, 1f))
        eType[v] = CREAK
        eDelay[v] = delay
        eExcLen[v] = secondsToSamples(between(0.08f, 0.25f))
        eLen[v] = eExcLen[v] + secondsToSamples(0.45f)
        val base = between(200f, 900f)
        eModes[v] = 3
        setMode(v, 0, base, between(0.05f, 0.11f), 1f)
        setMode(v, 1, (base * between(1.5f, 2.3f)).coerceAtMost(3000f), between(0.03f, 0.07f), 0.5f)
        setMode(v, 2, (base * between(2.7f, 3.6f)).coerceAtMost(3500f), between(0.02f, 0.05f), 0.25f)
        eClick[v] = sr / between(35f, 110f)
        eClickDrift[v] = between(0.995f, 1.005f)
        eTimer[v] = 1
    }

    private fun startThump() {
        val v = freeSlot()
        if (v < 0) return
        val pan = between(-0.9f, 0.9f)
        placeEvent(v, pan, between(0.4f, 1f))
        eType[v] = THUMP
        eExcLen[v] = secondsToSamples(0.012f)
        eLen[v] = secondsToSamples(0.5f)
        eModes[v] = 2
        setMode(v, 0, between(70f, 110f), between(0.06f, 0.09f), 1f)
        setMode(v, 1, between(160f, 260f), between(0.025f, 0.04f), 0.4f)
        eDirect[v] = 0.25f
        eLpA[v] = 1f - exp(-2f * PI.toFloat() * 400f / sr)
        // The seat often creaks as it takes the weight.
        if (uni() < 0.6f) {
            val c = freeSlot()
            if (c >= 0) {
                startCreak(secondsToSamples(between(0.03f, 0.15f)))
                if (eType[c] == CREAK) {
                    ePan[c] = pan
                    eBehind[c] = eBehind[v]
                    setPan(c)
                }
            }
        }
    }

    private fun startSteps() {
        val v = freeSlot()
        if (v < 0) return
        val fromLeft = uni() < 0.5f
        placeEvent(v, if (fromLeft) between(-1f, -0.4f) else between(0.4f, 1f), between(0.4f, 1f))
        eType[v] = STEPS
        eCount[v] = 3 + (uni() * 6f).toInt()
        eInterval[v] = secondsToSamples(between(0.42f, 0.62f))
        eTimer[v] = 1
        eLen[v] = eCount[v] * eInterval[v] + secondsToSamples(0.3f)
        ePanStep[v] = (if (fromLeft) 1f else -1f) * between(0.05f, 0.15f)
        eDecay[v] = exp(-1f / (between(0.025f, 0.04f) * sr))
        eAtkDecay[v] = exp(-1f / (0.004f * sr))
        eDirect[v] = 1f
        eLpA[v] = 1f - exp(-2f * PI.toFloat() * between(700f, 1200f) / sr)
        eSend[v] = 0.25f
    }

    private fun startCough() {
        val v = freeSlot()
        if (v < 0) return
        placeEvent(v, between(-0.9f, 0.9f), between(0.4f, 1f))
        eType[v] = COUGH
        eCount[v] = 1 + (uni() * 3f).toInt()
        eInterval[v] = secondsToSamples(between(0.22f, 0.32f))
        eTimer[v] = 1
        eLen[v] = eCount[v] * eInterval[v] + secondsToSamples(0.4f)
        eDecay[v] = exp(-1f / (between(0.06f, 0.09f) * sr))
        eAtkDecay[v] = exp(-1f / (0.008f * sr))
        eModes[v] = 2
        setMode(v, 0, between(350f, 700f), 0.003f, 1f)
        setMode(v, 1, between(1400f, 2200f), 0.002f, 0.45f)
        eDirect[v] = 0.2f
        eLpA[v] = 1f - exp(-2f * PI.toFloat() * 1500f / sr)
    }

    /** One of the talkers close enough to hear laughs a few voiced syllables, louder. */
    private fun startLaugh(count: Float) {
        val reach = count.toInt().coerceIn(1, TALKERS)
        val t = (uni() * reach).toInt().coerceAtMost(reach - 1)
        if (tPresence[t] < 0.5f || tLaugh[t] > 0) return
        tLaugh[t] = 4 + (uni() * 4f).toInt()
        tTalking[t] = true
        tActive[t] = true
        tBoost[t] = 2.2f
        tF0Target[t] = tF0Base[t] * 1.45f
        tPhraseLeft[t] = secondsToSamples(2f)
        tSylP[t] = 0.999f
    }

    /** The next sample of event [v] (its envelope, excitation and resonances). */
    private fun eventSample(v: Int): Float {
        val age = eAge[v]
        var exc = 0f
        when (eType[v]) {
            CREAK -> if (age < eExcLen[v]) {
                val tt = age.toFloat() / eExcLen[v]
                val env = 4f * tt * (1f - tt)
                eTimer[v]--
                if (eTimer[v] <= 0) {
                    exc += env * (0.6f + 0.4f * uni()) * (if (uni() < 0.5f) 1f else -1f)
                    eClick[v] *= eClickDrift[v]
                    eTimer[v] = (eClick[v] * between(0.75f, 1.25f)).toInt().coerceAtLeast(1)
                }
                exc += white() * 0.08f * env
            }
            THUMP -> {
                if (age == 0) exc += 1f
                if (age < eExcLen[v]) exc += white() * 0.5f * (1f - age.toFloat() / eExcLen[v])
            }
            STEPS, COUGH -> {
                eTimer[v]--
                if (eTimer[v] <= 0 && eCount[v] > 0) {
                    eCount[v]--
                    eTimer[v] = (eInterval[v] * between(0.85f, 1.15f)).toInt()
                    val strength = if (eType[v] == COUGH) 0.6f + 0.4f * uni() else 0.5f + 0.5f * uni()
                    eEnv[v] = strength
                    eAtkEnv[v] = strength
                    if (ePanStep[v] != 0f) {
                        ePan[v] = (ePan[v] + ePanStep[v]).coerceIn(-1f, 1f)
                        setPan(v)
                    }
                }
                eEnv[v] *= eDecay[v]
                eAtkEnv[v] *= eAtkDecay[v]
                exc = white() * (eEnv[v] - eAtkEnv[v])
            }
        }
        var y = 0f
        for (k in 0 until eModes[v]) {
            val j = v * 3 + k
            val m = mC1[j] * mY1[j] - mC2[j] * mY2[j] + exc * mNorm[j]
            mY2[j] = mY1[j]
            mY1[j] = m
            y += m
        }
        if (eDirect[v] > 0f) {
            eLp1[v] += eLpA[v] * (exc - eLp1[v])
            eLp2[v] += eLpA[v] * (eLp1[v] - eLp2[v])
            y += eLp2[v] * eDirect[v]
        }
        return y * eAmp[v] * EVENT_GAIN[eType[v]]
    }

    internal companion object {
        const val TALKERS = 14
        private const val EVENTS = 10
        private const val CTRL = 32

        private const val MURMUR_GAIN = 0.22f
        private const val BABBLE_NORM = 3.2f
        private const val BABBLE_SEND = 0.06f
        private const val WET = 1f
        private const val AIR = 0.004f
        private const val MASTER_CUTOFF = 3500f
        private const val FEEDBACK = 0.87f
        private const val DAMP = 0.35f

        private const val CREAK_RATE = 0.9f
        private const val THUMP_RATE = 0.25f
        private const val STEPS_RATE = 0.22f
        private const val COUGH_RATE = 0.035f
        private const val LAUGH_RATE = 0.025f
        /** fork:auditorium surround - the share of seat events behind you (the rest in front, left to right). */
        private const val BEHIND_SHARE = 0.75f

        private const val NONE = 0
        private const val CREAK = 1
        private const val THUMP = 2
        private const val STEPS = 3
        private const val COUGH = 4

        /** How loud each kind of event is, by its type number. */
        private val EVENT_GAIN = floatArrayOf(0f, 0.0032f, 0.0065f, 0.065f, 0.0048f)

        private val COMB_LENGTHS = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491)
        private val ALLPASS_LENGTHS = intArrayOf(556, 441, 341)
        private const val STEREO_SPREAD = 23

        private val FORMANT_GAIN = floatArrayOf(1f, 0.9f, 0.45f)
        private val FORMANT_BANDWIDTH = floatArrayOf(90f, 130f, 220f)

        // Vowels as formant frequencies (Hz), roughly an adult male's: i, I, e, E, ae, a, o, U, u, ^, schwa.
        private val VOWEL_F1 = floatArrayOf(280f, 400f, 420f, 550f, 690f, 710f, 590f, 450f, 310f, 620f, 500f)
        private val VOWEL_F2 = floatArrayOf(2250f, 1900f, 2050f, 1770f, 1660f, 1100f, 880f, 1030f, 900f, 1200f, 1500f)
        private val VOWEL_F3 = floatArrayOf(2900f, 2550f, 2650f, 2490f, 2490f, 2540f, 2540f, 2380f, 2250f, 2550f, 2500f)
        /** "ha", "hae", "huh". */
        private val LAUGH_VOWELS = intArrayOf(5, 4, 9)
    }
}
