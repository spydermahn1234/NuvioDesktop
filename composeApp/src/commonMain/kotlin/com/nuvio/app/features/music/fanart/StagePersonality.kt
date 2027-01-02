package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.StageTreatments.KindOf

/** Stable direction for one playback. Only explicit saves and a bounded play counter go to disk. */
internal object StagePersonality {
    enum class Signature(val ink: Long, val motion: Float, val pulse: Float, val tracking: Float) {
        Theatre(0xFFFFAC99, .75f, .84f, .012f),
        Grunge(0xFFFFD58A, .88f, 1.16f, -.006f),
        Noir(0xFFA4C7E4, .62f, .46f, .024f),
        Abstract(0xFFB8D9FF, .86f, .69f, .018f),
        Geometry(0xFF76F1D2, .96f, 1.08f, .006f),
        Industrial(0xFFFF977E, .70f, .88f, .02f),
        Monument(0xFFE8EBFF, .8f, 1.18f, .004f)
    }

    fun signature(artist: String): Signature {
        val name = artist.trim().lowercase().filter { it.isLetterOrDigit() }
        return when (name) {
            "ren" -> Signature.Theatre
            "nirvana" -> Signature.Grunge
            "portishead" -> Signature.Noir
            "radiohead" -> Signature.Abstract
            "jamiroquai" -> Signature.Geometry
            "massiveattack" -> Signature.Industrial
            "metallica" -> Signature.Monument
            else -> Signature.entries[name.hashCode().mod(Signature.entries.size)]
        }
    }

    const val BURST = 8
    fun flag(kind: KindOf) = 1 shl kind.ordinal
    private val inks = listOf(0xFFCCACFFL, 0xFFFFB594L, 0xFF88DDF9L, 0xFFFFAECBL, 0xFF98E6C0L, 0xFFFCE49EL)
    data class Production(val signature: Signature, val album: Int, val chapter: Int, val code: Int,
        val profile: StageTreatmentProfile? = null,
    ) {
        val edition = code and 3
        val recent = (code shr 2) and 15
        val familiar = code and 64 != 0
        val accent = profile?.light ?: inks[album.mod(inks.size)]
        val motif = (album ushr 4) % 3
        val quietStart = recent and BURST != 0 || profile?.quiet == true
        val camera = signature.motion * (profile?.camera ?: 1f) * when (edition) { 1 -> .76f; 2 -> .92f; else -> 1f }
        val tracking = signature.tracking + (profile?.tracking ?: 0f) + when (edition) { 1 -> .012f; 2 -> -.004f; else -> 0f }
        val caption = "\n" + signature.name + " · " + listOf("Original","Intimate","Rhythmic","Reprise")[edition] +
            (if (chapter > 0) " · Ch $chapter" else "") + (if (quietStart) " · reset" else "") +
            profile?.let { " · " + it.label }.orEmpty()

        fun gallery(arts: List<String>): List<String> {
            if (arts.size < 2 || edition == 0) return arts
            val start = 1 + (edition - 1).mod(arts.lastIndex)
            return arts.drop(start) + arts.take(start)
        }

        fun priority(taste: StageTaste): List<KindOf> {
            val order = when (edition) {
                1 -> listOf(KindOf.RackFocus, KindOf.Letters, KindOf.ContactSheet)
                2 -> listOf(KindOf.ContactSheet, KindOf.Letters, KindOf.RackFocus)
                else -> KindOf.entries.toList()
            }
            return order.sortedByDescending { kind ->
                val key = when (kind) {
                    KindOf.Letters -> StageTaste.LETTER_MATCH
                    KindOf.ContactSheet -> StageTaste.CONTACT_SHEET
                    KindOf.RackFocus -> StageTaste.RACK_FOCUS
                }
                taste.score(key) * 4 - if (recent and flag(kind) != 0) 1 else 0
            }
        }
    }

    fun choose(artist: String, album: String?, chapter: Int, plays: Int, liked: Boolean, saved: Int?, recent: Int): Production {
        val edition = when {
            plays <= 0 -> 0
            liked && plays % 3 == 0 -> 0
            else -> 1 + (plays - 1).mod(3)
        }
        val code = saved?.takeIf { it in 0..127 } ?: (edition + ((recent and 15) shl 2) + if (liked) 64 else 0)
        return Production(signature(artist), (album?.takeIf { it.isNotBlank() } ?: artist).trim().lowercase().hashCode(),
            chapter.coerceAtLeast(0), code)
    }

    fun increment(counts: Map<String,Int>, key: String): Map<String,Int> {
        val next = (counts[key] ?: 0).coerceIn(0, 999998) + 1
        return (counts.entries.filterNot { it.key == key }.takeLast(511).associate { it.key to it.value }) + (key to next)
    }

    // Observations are recorded only while the Stage is actually visible. Reopening the
    // same playback or seeking within it must not create another listen.
    class Run(val id: Long, val key: String, val production: Production) {
        var elapsed = 0L
        var counted = false
        var visible = 0
        var seen = 0
        fun observe(delta: Long, flags: Int): Boolean {
            if (delta !in 1L..1500L) return false
            elapsed += delta
            seen = seen or flags
            if (counted || elapsed < 12000L) return false
            counted = true
            return true
        }
    }

    class History {
        private var active: Run? = null
        private val recent = mutableListOf<Int>()
        fun begin(id: Long, key: String, make: (Int) -> Production): Run {
            active?.let {
                if (it.id == id && it.key == key) return it
                if (it.counted) {
                    recent.add(it.seen)
                    if (recent.size > 3) recent.removeAt(0)
                }
            }
            val mask = recent.fold(0) { a, b -> a or (b and 7) } or ((recent.lastOrNull() ?: 0) and BURST)
            return Run(id, key, make(mask)).also { active = it }
        }
    }
}
