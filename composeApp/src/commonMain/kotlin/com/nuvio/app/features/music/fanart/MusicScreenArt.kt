// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.httpGetTextWithHeaders
import com.nuvio.app.features.music.library.sameArtistName
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.tmdb.buildTmdbUrl
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * fork:more-pictures - an artist's pictures from where there are most of them (Nick, Dec 24 2026: "there must be thousands"):
 * TMDB has up to twenty clean 4K pictures of every concert film and music documentary. And Wallhaven has photographs, without
 * a key. Only what is surely about the artist: a wrong picture is worse than none.
 */

/** A film or a series that may be about an artist. */
internal class ScreenTitle(val id: Int, val show: Boolean, val title: String, val votes: Int, val genres: List<Int>, val part: String? = null, val order: Int = 0)

internal object MusicScreenRules {
    const val MUSIC = 10402
    private const val TITLES = 14
    /** Of one title; twice as many of one that has the artist in its name. */
    private const val EACH = 5
    const val MOST = 300
    private val SELF = Regex("""\b(self|himself|herself|themselves)\b""", RegexOption.IGNORE_CASE)
    /** Somebody else plays the artist, or sings the songs. */
    private val OTHERS = Regex("""\b(story|tribute|unauthori[sz]ed|biopic|karaoke|impersonator)\b""", RegexOption.IGNORE_CASE)

    private fun words(text: String): String = " " + text.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ") + " "

    /** Whether [title] says one of [names]. A name of one word has to begin it: "Queen: Live at Wembley", not "Dancing Queen". */
    fun says(title: String, names: List<String>): Boolean = names.any { n ->
        val name = words(n).trim().removePrefix("the ")
        val t = words(title).let { if (it.startsWith(" the ")) it.drop(4) else it }
        name.isNotEmpty() && if (' ' in name) t.contains(" $name ") else t.startsWith(" $name ")
    }

    /** Films found by the artist's name: about them only when it is music and says their name. */
    fun byName(found: List<ScreenTitle>, names: List<String>): List<ScreenTitle> = found.filter { MUSIC in it.genres && says(it.title, names) && !OTHERS.containsMatchIn(it.title) }

    /** What somebody was in: music, as themselves and among the first. */
    fun byPart(roles: List<ScreenTitle>, names: List<String>): List<ScreenTitle> =
        roles.filter { MUSIC in it.genres && !OTHERS.containsMatchIn(it.title) && (says(it.title, names) || (!it.show && it.order <= 1 && SELF.containsMatchIn(it.part.orEmpty()))) }

    /**
     * Whether the person called [name] and known for [department], who was in [roles], is the artist: many share a name. A
     * musician, or somebody with a music film that says their name.
     */
    fun isArtist(name: String, department: String?, roles: List<ScreenTitle>, names: List<String>): Boolean =
        names.any { sameArtistName(it, name) } && (department == "Sound" || roles.any { MUSIC in it.genres && says(it.title, names) })

    fun best(titles: List<ScreenTitle>, names: List<String>): List<ScreenTitle> =
        titles.distinctBy { it.show to it.id }.sortedWith(compareByDescending<ScreenTitle> { says(it.title, names) }.thenByDescending { it.votes }).take(TITLES)

    fun share(title: ScreenTitle, names: List<String>): Int = if (says(title.title, names)) EACH * 2 else EACH

    /** One from each in turn, so that the pictures of one night do not come in a row. */
    fun mixed(lists: List<List<String>>): List<String> {
        val most = lists.maxOfOrNull { it.size } ?: return emptyList()
        return (0 until most).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinct().take(MOST)
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    private fun JsonObject.int(key: String) = text(key)?.toDoubleOrNull()?.toInt()
    private fun root(body: String?): JsonObject? = body?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
    private fun JsonObject.list(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    private fun title(o: JsonObject, show: Boolean): ScreenTitle? {
        if (o.text("adult") == "true" || o.text("backdrop_path") == null) return null
        return ScreenTitle(
            o.int("id") ?: return null, show, o.text(if (show) "name" else "title") ?: return null, o.int("vote_count") ?: 0,
            (o["genre_ids"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }, o.text("character"), o.int("order") ?: 0,
        )
    }

    fun parseFilms(body: String?): List<ScreenTitle> = root(body)?.list("results").orEmpty().mapNotNull { title(it, false) }

    fun parseCredits(body: String?): List<ScreenTitle> = root(body)?.list("cast").orEmpty().mapNotNull { title(it, it.text("media_type") == "tv") }

    /** fork:promo-pictures - the pictures of films and series somebody is marked in: wide ones without words. */
    fun parseTagged(body: String?): List<String> = root(body)?.list("results").orEmpty().filter {
        it.text("image_type") == "backdrop" && it.text("iso_639_1") == null && (it.int("width") ?: 0) >= 1280 && (it.text("aspect_ratio")?.toFloatOrNull() ?: 0f) in 1.5f..2.4f
    }.mapNotNull { it.text("file_path") }.map { "https://image.tmdb.org/t/p/original$it" }.distinct()

    fun pages(body: String?): Int = (root(body)?.get("meta") as? JsonObject)?.int("last_page") ?: 1

    /** Wallhaven's tag for one of [names] in the details of a picture: its id, when it is one of a person or a band. */
    fun parseTag(body: String?, names: List<String>): Int? = (root(body)?.get("data") as? JsonObject)?.list("tags").orEmpty()
        .firstOrNull { t -> t.text("name")?.substringBefore(" (")?.let { n -> names.any { sameArtistName(it, n) } } == true && t.text("category").orEmpty().let { c -> PEOPLE.any { it in c } } }?.int("id")

    private val PEOPLE = listOf("Musician", "Music", "Band", "Singer", "People", "Celebrit", "Artist", "Model", "Actress")

    fun parseIds(body: String?): List<String> = root(body)?.list("data").orEmpty().mapNotNull { it.text("id") }

    /** Wide photographs of at least 1920, best liked first. */
    fun parsePhotos(body: String?): List<String> = root(body)?.list("data").orEmpty().filter {
        it.text("purity") == "sfw" && it.text("category") == "people" && (it.int("dimension_x") ?: 0) >= 1920 && (it.text("ratio")?.toFloatOrNull() ?: 0f) in 1.45f..2.4f
    }.mapNotNull { it.text("path") }
}

/** Each asked for once a session and artist, by [com.nuvio.app.features.music.ArtistFanartRepository.more]. */
internal object MusicScreenArt {
    private val log = Logger.withTag("MusicScreenArt")

    private suspend fun get(url: String): String? = try {
        httpGetTextWithHeaders(url, mapOf("Accept" to "application/json")).takeIf { body ->
            runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull()?.let { "error" !in it && "status_code" !in it } == true
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        log.i { "No answer: ${url.substringBefore('?')}: ${error.message?.take(120)}" }
        null
    }

    /** From TMDB, with the person's own key. [names]: the artist's, the one that is shown first. */
    suspend fun fromFilms(names: List<String>, onPartial: () -> Unit = {}, confirmEmpty: Boolean = false): List<String> = coroutineScope {
        TmdbSettingsRepository.ensureLoaded()
        val key = TmdbSettingsRepository.snapshot().apiKey.trim().ifEmpty { return@coroutineScope emptyList() }
        suspend fun ask(endpoint: String, query: Map<String, String> = emptyMap()) =
            get(buildTmdbUrl(endpoint, key, query.mapValues { it.value.encodeURLParameter() })).also { if (it == null) onPartial() }
        val asked = names.take(3)
        val films = asked.map { n -> async { MusicScreenRules.byName(MusicScreenRules.parseFilms(ask("search/movie", mapOf("query" to n, "include_adult" to "false"))), names) } }
        val parts = async {
            for (n in asked) {
                val people = try { TmdbService.searchPeople(n) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Throwable) { onPartial(); emptyList() }
                // This older service collapses provider failure and a genuine empty response. Be conservative in refresh receipts.
                if (confirmEmpty && people.isEmpty()) onPartial()
                for (p in people.filter { p -> names.any { sameArtistName(it, p.name) } }.take(2)) {
                    val roles = MusicScreenRules.parseCredits(ask("person/${p.id}/combined_credits"))
                    if (MusicScreenRules.isArtist(p.name, p.knownForDepartment, roles, names)) {
                        return@async MusicScreenRules.byPart(roles, names) to MusicScreenRules.parseTagged(ask("person/${p.id}/tagged_images"))
                    }
                }
            }
            emptyList<ScreenTitle>() to emptyList<String>()
        }
        val titles = MusicScreenRules.best(films.flatMap { it.await() } + parts.await().first, names)
        val art = titles.map { t -> async {
            val result = try { TmdbService.fetchBackdropUrls(t.id, if (t.show) "tv" else "movie", "original", MusicScreenRules.share(t, names), textlessOnly = true) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Throwable) { onPartial(); emptyList() }
            if (confirmEmpty && result.isEmpty()) onPartial()
            result
        } }.map { it.await() }
        val tagged = parts.await().second
        log.i { "TMDB: ${names.first()}: ${titles.size} titles, ${art.sumOf { it.size }} pictures, ${tagged.size} marked with them" }
        MusicScreenRules.mixed(art + listOf(tagged))
    }

    /** From Wallhaven, which needs no key: the photographs it has tagged with one of the artist's names ("2Pac" there, "Tupac Shakur" elsewhere). */
    suspend fun photos(names: List<String>, onPartial: () -> Unit = {}): List<String> {
        val base = "https://wallhaven.cc/api/v1"
        /** No answer is not "nothing there": it is asked again another time. */
        suspend fun ask(url: String): String = get(url) ?: error("no answer")
        for (name in names.filter { it.length >= 3 }.take(3)) {
            // A word can mean anything ("oasis" is a desert): the tag of the band is looked up first, on a picture that has it.
            val first = MusicScreenRules.parseIds(ask("$base/search?q=${"\"$name\"".encodeURLParameter()}&categories=001&purity=100&sorting=relevance"))
            val tag = first.take(3).firstNotNullOfOrNull { id -> MusicScreenRules.parseTag(get("$base/w/$id").also { if (it == null) onPartial() }, names) } ?: continue
            val found = ArrayList<String>()
            var page = 1
            while (page <= WALL_PAGES) {
                val body = ask("$base/search?q=${"id:$tag".encodeURLParameter()}&categories=001&purity=100&atleast=1920x1080&sorting=favorites&page=$page")
                found += MusicScreenRules.parsePhotos(body)
                if (page++ >= MusicScreenRules.pages(body)) break
            }
            log.i { "Wallhaven: $name: ${found.size} pictures" }
            return found
        }
        return emptyList()
    }

    /** Of 24 each. */
    private const val WALL_PAGES = 4
}
