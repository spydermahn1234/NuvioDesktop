// FORK UI (Spyder): Nick's pop-ups on the Stage, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.genius

import com.nuvio.app.features.music.coreTrackTitle
import com.nuvio.app.features.music.library.artistNameRank
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/*
 * fork:pop-ups - what Genius knows about a song (Nick, Dec 27 2026): what people say its lines mean, who made it, and which
 * songs it is made of. All of it comes from Genius's own API with the person's own key; the API gives no lyrics, and none
 * are taken from its pages.
 */

/** What a piece of the lyrics means. [byArtist]: the artist wrote it. */
@Serializable
data class GeniusNote(val fragment: String, val text: String, val byArtist: Boolean = false, val votes: Int = 0)

/** Another song this one is tied to. */
@Serializable
data class GeniusLink(val how: Tie, val title: String, val artist: String) {
    /** [said] is how a sentence about this song goes on; [word] stands beside the other song's name. */
    enum class Tie(val type: String, val said: String, val word: String) {
        Samples("samples", "Samples", "sampled here"),
        SampledIn("sampled_in", "Sampled in", "samples this song"),
        Interpolates("interpolates", "Borrows from", "borrowed from here"),
        InterpolatedBy("interpolated_by", "Borrowed by", "borrows from this song"),
        CoverOf("cover_of", "A cover of", "the first version"),
        CoveredBy("covered_by", "Covered as", "a cover of this song"),
        RemixOf("remix_of", "A remix of", "remixed here"),
        RemixedBy("remixed_by", "Remixed as", "a remix of this song"),
    }
}

@Serializable
data class GeniusSong(
    val id: Long,
    val title: String,
    val artist: String,
    val released: String = "",
    val recordedAt: String = "",
    val writers: List<String> = emptyList(),
    val producers: List<String> = emptyList(),
    val about: String = "",
    val links: List<GeniusLink> = emptyList(),
    val notes: List<GeniusNote> = emptyList(),
)

internal object GeniusParse {
    private val json = Json { ignoreUnknownKeys = true }

    private fun tree(body: String): JsonObject? = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()?.obj("response")
    private fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject
    private fun JsonObject.list(name: String): List<JsonObject> = (this[name] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun JsonElement?.text(): String = (this as? JsonPrimitive)?.contentOrNull?.let(::tidy).orEmpty()
    /** A text asked for as plain comes as {"plain": "..."}; an empty one is a question mark. */
    private fun JsonObject.plain(name: String): String = (obj(name)?.get("plain") ?: this[name]).text().takeIf { it != "?" }.orEmpty()
    private fun tidy(s: String): String = s.replace('\u00A0', ' ').replace(Regex("[\u200B-\u200D\uFEFF]"), "").trim()

    fun squash(s: String): String = s.lowercase().replace("&", "and").filter { it.isLetterOrDigit() }

    /** The id of the song a search has found: the same title by the same artist, never a translation or somebody's cover. */
    fun pick(body: String, title: String, artist: String): Long? {
        val wanted = squash(coreTrackTitle(title)).ifEmpty { return null }
        return tree(body)?.list("hits").orEmpty().mapIndexedNotNull { i, hit ->
            val r = hit.takeIf { it["type"].text() == "song" }?.obj("result") ?: return@mapIndexedNotNull null
            val by = r.obj("primary_artist")?.get("name").text()
            val all = r["artist_names"].text()
            val named = artistNameRank(by, null, artist) ?: 4.takeIf { squash(artist).length > 2 && squash(artist) in squash(all) } ?: return@mapIndexedNotNull null
            val called = r["title"].text()
            val same = when {
                squash(called) == squash(title) -> 0
                squash(called) == wanted -> 1
                // "(Live)", "(Remix)": only when there is nothing else.
                squash(coreTrackTitle(called)) == wanted -> 2
                else -> return@mapIndexedNotNull null
            }
            val id = (r["id"] as? JsonPrimitive)?.longOrNull ?: return@mapIndexedNotNull null
            Triple(same * 10 + named, i, id)
        }.minWithOrNull(compareBy({ it.first }, { it.second }))?.third
    }

    fun song(body: String): GeniusSong? {
        val s = tree(body)?.obj("song") ?: return null
        val id = (s["id"] as? JsonPrimitive)?.longOrNull ?: return null
        fun names(list: String) = s.list(list).map { it["name"].text() }.filter { it.isNotEmpty() }.distinct()
        val links = s.list("song_relationships").flatMap { r ->
            val type = r["relationship_type"].text().ifEmpty { r["type"].text() }
            val how = GeniusLink.Tie.entries.firstOrNull { it.type == type } ?: return@flatMap emptyList()
            r.list("songs").map { GeniusLink(how, it["title"].text(), it.obj("primary_artist")?.get("name").text()) }.filter { it.title.isNotEmpty() && it.artist.isNotEmpty() }
        }
        return GeniusSong(
            id, s["title"].text(), s.obj("primary_artist")?.get("name").text(), s["release_date_for_display"].text(), s["recording_location"].text(),
            names("writer_artists"), names("producer_artists"), s.plain("description"), links,
        )
    }

    /** The explained pieces on one page of them, and how many there were, whether they are of use or not. */
    fun notes(body: String): Pair<List<GeniusNote>, Int> {
        val all = tree(body)?.list("referents").orEmpty()
        return all.filter { (it["is_description"] as? JsonPrimitive)?.booleanOrNull != true }.mapNotNull { r ->
            val fragment = r["fragment"].text().takeIf { it.isNotEmpty() && !HEADING.matches(it) } ?: return@mapNotNull null
            val note = r.list("annotations").maxByOrNull { if (it.byArtist()) Int.MAX_VALUE else it.votes() } ?: return@mapNotNull null
            val text = note.plain("body").replace(Regex("https?://\\S+"), "").replace(Regex("\\s+"), " ").trim()
            // Below nought the readers say that it is wrong.
            if (text.length < 20 || note.votes() < 0) null else GeniusNote(fragment, text, note.byArtist(), note.votes())
        } to all.size
    }

    private fun JsonObject.votes(): Int = (this["votes_total"] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.byArtist(): Boolean = (this["verified"] as? JsonPrimitive)?.booleanOrNull == true

    /** "[Chorus]" */
    private val HEADING = Regex("\\[[^\\]]*]")

    fun encode(song: GeniusSong): String = json.encodeToString(GeniusSong.serializer(), song)
    fun decode(kept: String): GeniusSong? = runCatching { json.decodeFromString(GeniusSong.serializer(), kept) }.getOrNull()
}

/** Which sung line an explained piece belongs to. */
internal object GeniusLines {
    private fun words(s: String): List<String> = s.lowercase().replace(Regex("['’`]"), "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** The number of the line in [lines] at which [fragment] is sung for the first time; null when it is not to be found. */
    fun lineOf(fragment: String, lines: List<String>): Int? {
        val set = lines.map(::words)
        for (part in fragment.lines().map(::words).filter { it.isNotEmpty() }) {
            // One word is only sure as a line of its own.
            val at = set.withIndex().map { (i, l) -> i to fits(part, l) }.maxWithOrNull(compareBy<Pair<Int, Float>> { it.second }.thenByDescending { it.first }) ?: continue
            if (at.second >= SURE) return at.first
        }
        return null
    }

    private fun fits(part: List<String>, line: List<String>): Float {
        if (line.isEmpty()) return 0f
        if (part == line) return 2f
        val (small, large) = if (part.size <= line.size) part to line else line to part
        if (small.size < 2) return 0f
        if (large.windowed(small.size).any { it == small }) return 1f + small.size / large.size.toFloat() / 2f
        val left = large.toMutableList()
        return small.count { left.remove(it) } / small.size.toFloat() - if (small.size < 4) 0.3f else 0f
    }

    private const val SURE = 0.75f

    /** The explained lines of a song, each line once, the first to last. */
    fun explained(song: GeniusSong, lines: List<String>): List<Pair<Int, GeniusNote>> =
        song.notes.mapNotNull { n -> lineOf(n.fragment, lines)?.let { it to n } }
            .groupBy { it.first }.map { (line, all) -> line to all.maxWith(compareBy({ it.second.byArtist }, { it.second.votes })).second }.sortedBy { it.first }
}
