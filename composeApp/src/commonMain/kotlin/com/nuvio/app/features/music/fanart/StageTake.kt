package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.library.MusicLibrarySettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Save the direction, never the lyrics, raw image addresses or Byte's private reply. */
@Serializable
internal data class StageTake(
    val code: Int, val signature: String, val album: Int, val chapter: Int,
    val unleashed: Boolean, val profiles: Boolean, val living: String, val listening: Boolean,
    val environment: String, val interludes: Boolean, val typography: Boolean, val cues: Boolean,
    val signs: Boolean, val duration: Long, val cuts: List<Cut> = emptyList()
) {
    @Serializable data class Cut(val at: Long, val image: String)

    class Session {
        var timeline: ShotList? = null
    }

    fun encode() = Json.encodeToString(serializer(), this)

    fun settings(base: MusicLibrarySettings) = base.copy(
        stageUnleashed = unleashed, stageDirectorProfiles = profiles, stageLivingArt = living,
        stageListening = listening, stageEnvironment = environment, stageInterludes = interludes,
        stageTypography = typography, stageCueSheets = cues, wordSigns = signs
    )

    fun production() = StagePersonality.Production(StagePersonality.Signature.valueOf(signature), album, chapter, code)

    /** Only match photos the active profile can still see. A partial or mismatched set uses live planning. */
    fun timeline(arts: List<String>, length: Long): ShotList? {
        if (cuts.isEmpty() || duration <= 0 || length <= 0 || kotlin.math.abs(length - duration) > 1500L) return null
        val byKey = arts.distinct().groupBy { token(it) }
        return ShotList(cuts.map { cut ->
            if (cut.at >= length) return null
            Shot(cut.at, byKey[cut.image]?.singleOrNull() ?: return null, "saved")
        })
    }

    companion object {
        val editions = listOf("Original", "Intimate", "Rhythmic", "Reprise")
        private val codec = Json { ignoreUnknownKeys = true }
        fun key(owner: StageCoachOwner?, id: String?): String? =
            if (owner == null || id.isNullOrBlank()) null else owner.key + "|" + id

        fun select(base: StagePersonality.Production, saved: StageTake?, legacy: Int?, artist: Int?, preview: Int?): StagePersonality.Production {
            val oldCode = legacy?.takeIf { it in 0..127 }
            val p = saved?.production() ?: oldCode?.let { base.copy(code = it) } ?: base
            val choice = preview ?: if (saved != null || oldCode != null) p.edition else artist
            return if (choice == null || choice !in 0..3) p else p.copy(code = (p.code and 124) or choice)
        }

        private fun token(url: String) = "${url.length}.${url.hashCode()}.${url.reversed().hashCode()}"

        fun capture(p: StagePersonality.Production, s: MusicLibrarySettings, length: Long, timeline: ShotList?): StageTake {
            val cuts = timeline?.shots.orEmpty().filter { it.fromMs in 0L until length }
                .takeIf { it.size <= 96 && it.firstOrNull()?.fromMs == 0L && it.zipWithNext().all { (a,b) -> a.fromMs < b.fromMs } }
                .orEmpty().map { Cut(it.fromMs, token(it.url)) }
            return StageTake(p.code, p.signature.name, p.album, p.chapter, s.stageUnleashed,
                s.stageDirectorProfiles, s.stageLivingArt, s.stageListening, s.stageEnvironment,
                s.stageInterludes, s.stageTypography, s.stageCueSheets, s.wordSigns, length.coerceAtLeast(0L), cuts)
        }

        fun decode(raw: String?): StageTake? {
            if (raw == null || raw.length > 16000) return null
            return runCatching { codec.decodeFromString(serializer(), raw) }.getOrNull()?.takeIf { t ->
                t.code in 0..127 && t.chapter >= 0 && t.duration >= 0 &&
                    StagePersonality.Signature.entries.any { it.name == t.signature } &&
                    t.cuts.size <= 96 && (t.cuts.isEmpty() || t.cuts.first().at == 0L) &&
                    t.cuts.all { it.at in 0L until t.duration } &&
                    t.cuts.zipWithNext().all { (a,b) -> a.at < b.at }
            }
        }
    }
}
