// FORK UI (Spyder): optional, explicitly requested, descriptor-only creative review of one Stage shot.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/** Pure geometry. Only these numbers and fixed vocabulary reach the model. No titles, IDs, URLs, pixels, voices, or words. */
internal object StageAiReviewRules {
    private const val MAX_BOXES = 32
    private const val MAX_CANDIDATES = 8
    const val VERSION = 1

    data class Choice(
        val id: String,
        val frame: PictureFrame,
        val popup: StageQuality.Placement?,
        val grade: StageQuality.Grade,
        val faceAreas: List<Box>,
    )

    data class Shot(
        // These two identifiers are deliberately never serialized in prompt().
        val song: String,
        val asset: String,
        val time: Long,
        val tall: Float,
        val viewport: StageQuality.Occupancy,
        val current: PictureFrame,
        val currentGrade: StageQuality.Grade,
        val beat: StageCinema.Beat,
        val lead: StageChoreography.Lead?,
        val treatment: String?,
        val reserved: Boolean,
        val popupAllowed: Boolean,
        val choices: List<Choice>,
    ) {
    }

    enum class Reason(val label: String) {
        Balanced("Balances the composition"),
        FaceSpace("Gives the artist breathing room"),
        NegativeSpace("Makes better use of negative space"),
        Readability("Protects the lyric and trivia reading areas"),
        Continuity("Keeps the shot coherent"),
    }

    data class Advice(val winner: Choice, val reason: Reason, val rating: Int)

    fun capture(
        song: String, asset: String, time: Long, tall: Float, occupancy: StageQuality.Occupancy,
        fact: PictureFacts?, current: PictureFrame, beat: StageCinema.Beat, lead: StageChoreography.Lead?,
        reserved: Boolean, chrome: Boolean, activeEffect: String? = null, popupAllowed: Boolean = true,
    ): Shot? {
        if (song.isBlank() || asset.isBlank() || !tall.isFinite() || tall !in 320f..2160f) return null
        // Do not discard an occupied area simply because it exceeded the descriptor limit.
        fun bounded(boxes: List<Box>): List<Box>? =
            if (boxes.size > MAX_BOXES || boxes.any { b -> listOf(b.left,b.top,b.right,b.bottom).any { !it.isFinite() } || b.area <= 0f }) null else boxes
        val faces = bounded(occupancy.faces) ?: return null
        val lyrics = bounded(occupancy.lyrics) ?: return null
        if (fact == null || fact.width <= 0 || fact.height <= 0 || !current.scale.isFinite() ||
            !current.x.isFinite() || !current.y.isFinite()) return null
        val grade = StageQuality.framingGrade(fact, current, tall)
        // Reframing a locked choreography window or a future shot is not an offered choice.
        val frames = if (reserved || lead != null) listOf(current) else listOf(
            current, StageQuality.frame(fact, PictureFrame.NONE, tall),
            StageQuality.frame(fact, PictureFrame(current.scale + .035f, current.x - 48f, current.y), tall),
            StageQuality.frame(fact, PictureFrame(current.scale + .035f, current.x + 48f, current.y), tall),
        ).distinct()
        val choices = mutableListOf<Choice>()
        val framingOnly = mutableListOf<Choice>()
        for (frame in frames) {
            val localGrade = StageQuality.framingGrade(fact, frame, tall)
            if (!localGrade.clear || StageQuality.cover(fact.width, fact.height, tall, frame) != frame) continue
            // Existing measured areas remain reserved, and proposed face positions are added. Never replace
            // the monitor's complete occupancy with a less conservative version for a nicer recommendation.
            val proposedFaces = bounded(StageQuality.faces(fact, frame, tall)) ?: continue
            val both = occupancy.copy(faces = (faces + proposedFaces).distinct())
            if (frame != current && proposedFaces.any { f ->
                    lyrics.any { words -> f.shared(words) > 0f }
                }) continue
            // Each possible perimeter placement has already been checked by the actual Stage safety rules.
            val placements = if (popupAllowed) (0..3).map { StageQuality.placement(both, it, tall, chrome) }
                .filter { it.grade.clear }.distinct() else emptyList()
            // In an exclusive motion window the existing Director forbids trivia. Only a framing
            // choice may be offered, and even outside one, a blocked placement is not invented.
            if (placements.isEmpty()) {
                framingOnly += Choice("C${framingOnly.size + 1}", frame, null, localGrade, proposedFaces)
            } else for (placement in placements) {
                if (choices.size >= MAX_CANDIDATES) break
                choices += Choice("C${choices.size + 1}", frame, placement, localGrade, proposedFaces)
            }
        }
        // If no frame has a completely clear perimeter location, review framing alone. This isn't
        // advice to suppress trivia; its real placement remains entirely under the local Director.
        if (choices.isEmpty()) choices += framingOnly.take(MAX_CANDIDATES)
        // Only the engine's fixed vocabulary, never the monitor's free-form commentary.
        val effect = activeEffect?.takeIf { it in setOf("LetterMatch", "ContactSheet", "RackFocus", "Moment", "Solo", "Idea") ||
            FanartDirector.Act.entries.any { act -> act.name == it } }
        return Shot(song, asset, time / 500L * 500L, tall, StageQuality.Occupancy(faces, lyrics), current,
            grade, beat, lead, effect, reserved, popupAllowed, choices)
    }

    private fun Float.rounded() = (this * 1000f).roundToInt() / 1000f
    private fun rect(box: Box, tall: Float): JsonArray = buildJsonArray {
        listOf(box.left / StageQuality.WIDTH, box.top / tall, box.right / StageQuality.WIDTH, box.bottom / tall)
            .forEach { add(JsonPrimitive(it.rounded())) }
    }

    fun prompt(shot: Shot): DiscoverAiPromptText {
        fun frame(f: PictureFrame) = buildJsonArray {
            add(JsonPrimitive(f.scale.rounded())); add(JsonPrimitive((f.x / StageQuality.WIDTH).rounded()))
            add(JsonPrimitive((f.y / shot.tall).rounded()))
        }
        val input = buildJsonObject {
            put("schema", VERSION)
            put("beat", shot.beat.name)
            put("active_treatment", shot.lead?.name ?: "None")
            put("planned_effect", shot.treatment ?: "Plain")
            put("reserved", shot.reserved)
            put("trivia_allowed", shot.popupAllowed)
            put("faces", buildJsonArray { shot.viewport.faces.forEach { add(rect(it, shot.tall)) } })
            put("lyric_boxes", buildJsonArray { shot.viewport.lyrics.forEach { add(rect(it, shot.tall)) } })
            put("current_frame", frame(shot.current))
            put("current_framing_grade", shot.currentGrade.score.roundToInt())
            put("choices", buildJsonArray {
                shot.choices.forEach { c ->
                    add(buildJsonObject {
                        put("id", c.id)
                        put("frame", frame(c.frame))
                        put("framing_grade", c.grade.score.roundToInt())
                        put("candidate_face_boxes", buildJsonArray { c.faceAreas.forEach { add(rect(it, shot.tall)) } })
                        c.popup?.let { p -> put("trivia_box", rect(Box(p.x, p.y, p.x + p.width, p.y + p.height), shot.tall)) }
                    })
                }
            })
        }.toString()
        return DiscoverAiPromptText(
            system = """You are reviewing a music-video stage's layout geometry, not its visuals or lyrics. Rectangles are normalized [left,top,right,bottom], frame is [zoom,horizontal offset,vertical offset]. Choose ONE offered locally safe candidate as a creative advisory: respect artist faces, lyric readability, negative space, section mood and restrained camera continuity. Do not invent a pose, scene, image, interpretation or new coordinates. Missing trivia coordinates mean the local Director keeps trivia unchanged, not that trivia should be suppressed. Give current composition a rating from 1 (poor) to 5 (excellent). Respond only with JSON {"winner":"C1","reason":"Balanced","rating":3}. Reason must be one of Balanced, FaceSpace, NegativeSpace, Readability, Continuity. Never ask for other data.""",
            user = input,
        )
    }

    /** Unknown fields, noninteger ratings, arbitrary instructions, unoffered choices and prose are all rejected. */
    fun answer(shot: Shot, text: String): Advice? {
        if (text.length > 512) return null
        val obj = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        if (obj.keys != setOf("winner", "reason", "rating")) return null
        fun string(k: String) = (obj[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        val id = string("winner") ?: return null
        val choice = shot.choices.singleOrNull {
            it.id == id && it.grade.clear && (it.popup?.grade?.clear == true && shot.popupAllowed ||
                it.popup == null && shot.choices.none { candidate -> candidate.popup != null })
        } ?: return null
        val why = Reason.entries.firstOrNull { it.name == string("reason") } ?: return null
        val rating = (obj["rating"] as? JsonPrimitive)?.takeUnless { it.isString }?.contentOrNull?.toIntOrNull()?.takeIf { it in 1..5 } ?: return null
        return Advice(choice, why, rating)
    }
}
