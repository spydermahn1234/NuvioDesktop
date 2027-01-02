// FORK UI (Spyder): freely licensed, identity-bound artist artwork.
package com.nuvio.app.features.music.fanart

import kotlin.math.abs
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class OpenArtistPhoto(
    val url: String, val preview: String, val page: String, val author: String,
    val license: String, val licenseUrl: String, val title: String, val source: String,
    val width: Int, val height: Int, val digest: String = "", val editorial: Boolean = false,
) {
    fun json() = buildJsonObject {
        put("url", url); put("preview", preview); put("page", page); put("author", author)
        put("license", license); put("licenseUrl", licenseUrl); put("title", title); put("source", source)
        put("width", width); put("height", height); put("digest", digest); put("editorial", editorial)
    }
}

internal data class OpenArtVisual(val score: Float, val hash: Long)
internal data class OpenArtResult(val photos: List<OpenArtistPhoto>, val complete: Boolean)
internal data class OpenArtCache(val until: Long, val photos: List<OpenArtistPhoto>)

/** Pure identity, licence, metadata and visual rules. The network and decoder are injected into discovery. */
internal object ArtistOpenArtRules {
    private val MBID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private val QID = Regex("Q[1-9][0-9]*")
    private val WIKI = Regex("https://(?:www\\.)?wikidata\\.org/(?:wiki|entity)/(Q[1-9][0-9]*)/?")
    private val YOUTUBE = Regex("https://(?:www\\.|music\\.)?youtube\\.com/channel/(UC[A-Za-z0-9_-]+)/?")
    private val HTTPS = Regex("https://([A-Za-z0-9.-]+)(/[^\\s]*)?")
    private val QUALIFIED = Regex("(?i)\\b(concert|music|musician|band|singer|vocalist|rapper|festival|performing|performance|stage|tour|portrait|promo|press photo|publicity)\\b")
    private val NOT_PHOTO = Regex("(?i)\\b(tribute|lookalike|impersonator|cover band|logo|poster|watermark|watermarked|fan art|illustration|screenshot|marina|lighthouse|crowd shot|audience shot|ticket|album cover)\\b")
    private val EDITORIAL = Regex("(?i)\\b(portrait|promo|promotional|publicity|press photo|photoshoot|photo shoot|studio|editorial)\\b")
    private val TAGS = Regex("<[^>]*>")
    private val WORD = Regex("[^\\p{L}\\p{N}]+")
    private const val LIMIT = 24
    private const val WANTED = 8
    private const val ANALYSE = 20
    private const val DAY = 86_400_000L

    fun mbid(value: String?) = value?.takeIf(MBID::matches)?.lowercase()
    fun wikidata(url: String) = WIKI.matchEntire(url)?.groupValues?.get(1)
    fun youtube(url: String) = YOUTUBE.matchEntire(url)?.groupValues?.get(1)
    /** A saved exact YouTube association or a MusicBrainz channel link, never a name alone. */
    fun verified(id: String?, savedId: String?, browseId: String?, channels: Set<String>, rejected: Boolean): Boolean {
        val found = mbid(id) ?: return false
        return !rejected && !browseId.isNullOrBlank() && (found == mbid(savedId) || browseId in channels)
    }
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    private fun JsonObject.obj(k: String) = this[k] as? JsonObject
    private fun JsonObject.arr(k: String) = (this[k] as? JsonArray).orEmpty()
    private fun JsonObject.objects(k: String) = arr(k).mapNotNull { it as? JsonObject }
    private fun root(raw: String?): JsonObject? = raw?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }?.takeIf { "error" !in it }
    private fun clean(raw: String) = raw.replace(TAGS, " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim().take(300)
    private fun normal(s: String) = s.lowercase().replace(WORD, " ").trim()
    private fun containsName(text: String, names: List<String>): Boolean {
        val hay = " ${normal(text)} "
        return names.any { n -> normal(n).takeIf { it.length >= 3 }?.let { " $it " in hay } == true }
    }
    /** Prefer whole names, e.g. Ren Gill rather than Ren; never broad one-letter/short aliases. */
    fun queryNames(names: List<String>): List<String> {
        val clean = names.map { it.trim() }.filter { normal(it).length >= 5 }.distinctBy(::normal)
        val full = clean.filter { ' ' in normal(it) }
        return (full.ifEmpty { clean.filter { normal(it).length >= 6 } }).take(3)
    }
    private fun host(url: String) = HTTPS.matchEntire(url)?.groupValues?.get(1)?.lowercase().orEmpty()
    private fun commonsImage(url: String) = host(url) == "upload.wikimedia.org" && "/wikipedia/commons/" in url
    private fun commonsPage(url: String) = host(url) == "commons.wikimedia.org" && ("/wiki/File:" in url || "/wiki/File%3A" in url || "/w/index.php?title=File" in url)
    private fun flickrImage(url: String) = host(url).let { it == "live.staticflickr.com" || it.matches(Regex("farm[0-9]+\\.staticflickr\\.com")) }
    private fun flickrPage(url: String) = host(url) in setOf("www.flickr.com", "flickr.com") && "/photos/" in url
    private fun licenseTag(url: String): String? {
        if (host(url) !in setOf("creativecommons.org", "www.creativecommons.org")) return null
        val path = HTTPS.matchEntire(url)?.groupValues?.get(2).orEmpty()
        return when {
            Regex("^/licenses/by-sa/[0-9.]+(?:/|$)").containsMatchIn(path) -> "by-sa"
            Regex("^/licenses/by/[0-9.]+(?:/|$)").containsMatchIn(path) -> "by"
            path.startsWith("/publicdomain/zero/") -> "cc0"
            path.startsWith("/publicdomain/mark/") -> "pdm"
            else -> null
        }
    }
    private fun licenseUrl(url: String) = licenseTag(url) != null
    private fun tallPortrait(w: Int, h: Int) = w >= 1600 && h >= 2000 && w.toFloat() / h in .65f..0.9f
    fun highRes(w: Int, h: Int) = (w >= 1920 && h >= 1080 && w.toFloat() / h in 1.30f..2.45f) || tallPortrait(w,h)
    private fun acceptable(text: String) = !NOT_PHOTO.containsMatchIn(text)
    fun ranked(photos: List<OpenArtistPhoto>): List<OpenArtistPhoto> =
        photos.sortedByDescending { p -> (if (p.editorial) 2f else 0f) + minOf(1.3f, p.width / 3000f) - abs(p.width.toFloat() / p.height - 16f / 9f) }
            .let { list ->
                val seen = HashSet<String>()
                list.filter { p ->
                    val key = p.digest.ifBlank { p.page }
                    if (p.url in seen || p.page in seen || key in seen) false else { seen += p.url; seen += p.page; seen += key; true }
                }
            }

    data class Wiki(val category: String?, val primary: String?, val mismatch: Boolean)
    fun wiki(raw: String?, qid: String, artistMbid: String): Wiki? {
        if (!QID.matches(qid)) return null
        val entity = root(raw)?.obj("entities")?.obj(qid) ?: return null
        if ("missing" in entity) return null
        val claims = entity.obj("claims") ?: return null
        fun values(k: String) = claims.objects(k).filter { it.str("rank") != "deprecated" }.mapNotNull { it.obj("mainsnak")?.obj("datavalue")?.str("value")?.takeIf(String::isNotBlank) }
        val linked = values("P434").mapNotNull(::mbid)
        val category = (values("P373").firstOrNull() ?: entity.obj("sitelinks")?.obj("commonswiki")?.str("title"))
            ?.takeIf(String::isNotBlank)?.let { "Category:" + it.removePrefix("Category:") }
        val primary = values("P18").firstOrNull()?.let { "File:" + it.removePrefix("File:") }
        return Wiki(category, primary, linked.isNotEmpty() && artistMbid.lowercase() !in linked)
    }

    /** [exact] is true for Wikidata's own picture or a Commons structured depicts match, not a loose category. */
    fun commons(raw: String?, names: List<String>, exact: Boolean): List<OpenArtistPhoto>? {
        val r = root(raw) ?: return null
        val query = r.obj("query") ?: return if ("batchcomplete" in r) emptyList() else null
        return query.objects("pages").mapNotNull { p ->
            val i = p.objects("imageinfo").firstOrNull() ?: return@mapNotNull null
            val x = i.obj("extmetadata") ?: return@mapNotNull null
            fun meta(k: String) = clean(x.obj(k)?.str("value").orEmpty())
            val title = p.str("title").removePrefix("File:")
            val description = meta("ImageDescription")
            val text = "$title $description"
            val url = i.str("url")
            val page = i.str("descriptionurl")
            val preview = i.str("thumburl").takeIf(::commonsImage) ?: url
            val w = i.str("width").toIntOrNull() ?: 0
            val h = i.str("height").toIntOrNull() ?: 0
            val licence = meta("LicenseShortName")
            val link = meta("LicenseUrl").let { if (it.startsWith("http://creativecommons.org/")) it.replaceFirst("http://", "https://") else it }
            val author = meta("Artist").takeIf { it.isNotBlank() && !it.equals("unknown", true) }.orEmpty()
            if (!highRes(w, h) || !commonsImage(url) || !commonsPage(page) || !licenseUrl(link) || author.isBlank() ||
                i.str("mime") !in setOf("image/jpeg", "image/png", "image/webp") ||
                (i.str("size").toLongOrNull() ?: 0L) > 20L * 1024 * 1024 || !acceptable(text) ||
                (!exact && (!containsName(text, names) || !QUALIFIED.containsMatchIn(text)))) return@mapNotNull null
            OpenArtistPhoto(url, preview, page, author, licence.ifBlank { "Creative Commons" }, link, clean(title), "Wikimedia Commons", w, h, i.str("sha1"), EDITORIAL.containsMatchIn(text))
        }
    }

    /** Narrow artist event subcategories, not arbitrary recursive browsing. */
    fun subcategories(raw: String?): List<String>? {
        val r = root(raw) ?: return null
        val query = r.obj("query") ?: return if ("batchcomplete" in r) emptyList() else null
        return query.objects("categorymembers").map { it.str("title") }
            .filter { it.startsWith("Category:") && QUALIFIED.containsMatchIn(it) && acceptable(it) }.distinct().take(2)
    }

    /** Openverse is a discovery index: accept only named, clearly musical, licensed, high-resolution photos
     * with a known safe original host and source page. For Flickr, keep the licence explicitly as indexed. */
    fun openverse(raw: String?, names: List<String>): List<OpenArtistPhoto>? {
        val r = root(raw) ?: return null
        if (r["results"] !is JsonArray) return null
        val qualified = queryNames(names)
        if (qualified.isEmpty()) return emptyList()
        return r.objects("results").mapNotNull { p ->
            val title = clean(p.str("title"))
            val tags = p.objects("tags").joinToString(" ") { it.str("name") }
            val text = "$title $tags"
            val url = p.str("url")
            val page = p.str("foreign_landing_url")
            val source = p.str("source")
            val license = p.str("license")
            val licenseUri = p.str("license_url").replaceFirst("http://creativecommons.org/", "https://creativecommons.org/")
            val author = clean(p.str("creator"))
            val w = p.str("width").toIntOrNull() ?: 0
            val h = p.str("height").toIntOrNull() ?: 0
            // Flickr's image URL is supplied by the free index, never rewritten to request a restricted size.
            val viaFlickr = source == "flickr" && flickrImage(url) && flickrPage(page)
            val viaCommons = source in setOf("wikimedia", "wikimedia_commons") && commonsImage(url) && commonsPage(page)
            if ((!viaFlickr && !viaCommons) || !highRes(w, h) ||
                license !in setOf("by", "by-sa", "cc0", "pdm") || licenseTag(licenseUri) != license || author.isBlank() ||
                !containsName(text, qualified) || !QUALIFIED.containsMatchIn(text) || !acceptable(text) || p.str("mature") == "true" ||
                p.str("category").let { it.isNotBlank() && it != "photograph" }) return@mapNotNull null
            OpenArtistPhoto(url, url, page, author, license.uppercase() + " (indexed)", licenseUri, title, if (viaFlickr) "Openverse / Flickr" else "Openverse / Commons", w, h, page, EDITORIAL.containsMatchIn(text))
        }
    }

    /** The original file title, decoded without guessing from the index's display title. */
    fun commonsTitle(page: String): String? {
        if (!commonsPage(page) || "/wiki/" !in page) return null
        val part = page.substringAfter("/wiki/").substringBefore('#').substringBefore('?')
        val bytes = ArrayList<Byte>()
        var i = 0
        while (i < part.length) {
            if (part[i] == '%') {
                val value = part.substring(i + 1, minOf(i + 3, part.length)).takeIf { it.length == 2 }?.toIntOrNull(16) ?: return null
                bytes += value.toByte(); i += 3
            } else {
                val n = if (part[i].isHighSurrogate() && i + 1 < part.length && part[i + 1].isLowSurrogate()) 2 else 1
                bytes.addAll(part.substring(i, i + n).encodeToByteArray().toList()); i += n
            }
        }
        val title = bytes.toByteArray().decodeToString().replace('_', ' ')
        return title.takeIf { it.startsWith("File:") && it.length <= 512 && '|' !in it && it.none { ch -> ch.isISOControl() } }
    }

    /** Local thumbnail analysis. A visible, sizeable performer and usable range/detail are necessary;
     * moody dark photos can pass, completely black, blown-out and flat/blurred images cannot. */
    fun visual(face: Boolean, luma: FloatArray): OpenArtVisual? {
        if (!face || luma.size != 64 * 36 || luma.any { !it.isFinite() || it !in 0f..1f }) return null
        val sorted = luma.sortedArray()
        val low = sorted[sorted.size / 10]
        val high = sorted[sorted.size * 9 / 10]
        val contrast = high - low
        if (high < 0.25f || low > 0.82f || contrast < 0.16f) return null
        // Use the stronger local edges, so an intentionally soft background doesn't penalise a sharp portrait.
        val edges = FloatArray(63 * 35 * 2)
        var n = 0
        for (y in 0 until 35) for (x in 0 until 63) {
            val i = y * 64 + x
            edges[n++] = abs(luma[i] - luma[i + 1])
            edges[n++] = abs(luma[i] - luma[i + 64])
        }
        edges.sort()
        val detail = edges.takeLast(edges.size / 4).average().toFloat()
        if (detail < 0.045f) return null
        val hash = ArtistGalleryRules.fingerprint(luma) ?: return null
        return OpenArtVisual(contrast + minOf(detail, 0.2f), hash)
    }

    private fun photo(p: JsonObject): OpenArtistPhoto? {
        val source = p.str("source")
        val url = p.str("url")
        val page = p.str("page")
        val preview = p.str("preview")
        val width = p.str("width").toIntOrNull() ?: 0
        val height = p.str("height").toIntOrNull() ?: 0
        val allowed = if (source == "Wikimedia Commons") commonsImage(url) && commonsImage(preview) && commonsPage(page)
            else source == "Openverse / Flickr" && flickrImage(url) && flickrImage(preview) && flickrPage(page)
        if (!allowed || !highRes(width, height) || !licenseUrl(p.str("licenseUrl")) || p.str("author").isBlank()) return null
        return OpenArtistPhoto(url, preview, page, p.str("author"), p.str("license"), p.str("licenseUrl"), p.str("title"), source, width, height, p.str("digest"), p.str("editorial") == "true")
    }
    fun credit(raw: String?): OpenArtistPhoto? = root(raw)?.let(::photo)
    fun cache(raw: String?): OpenArtCache? = root(raw)?.let { r -> OpenArtCache(r.str("until").toLongOrNull() ?: 0L, r.objects("photos").mapNotNull(::photo).distinctBy { it.page }.take(LIMIT)) }
    fun encodeCache(cache: OpenArtCache) = buildJsonObject { put("until", cache.until); put("photos", JsonArray(cache.photos.map(OpenArtistPhoto::json))) }.toString()
    fun expiry(now: Long, result: OpenArtResult): Long = now + when {
        !result.complete -> 6 * 3_600_000L
        result.photos.isEmpty() -> DAY
        else -> 30 * DAY
    }

    internal const val WIKIDATA = "https://www.wikidata.org/w/api.php"
    internal const val COMMONS = "https://commons.wikimedia.org/w/api.php"
    internal const val OPENVERSE = "https://api.openverse.org/v1/images/"
    private val imageProps = mapOf("action" to "query", "prop" to "imageinfo", "iiprop" to "url|size|mime|sha1|extmetadata",
        "iiextmetadatafilter" to "Artist|LicenseShortName|LicenseUrl|ImageDescription", "iiurlwidth" to "720", "format" to "json", "formatversion" to "2")

    /** Commons first; use Openverse only if the high-quality accepted pool is sparse. All calls are bounded. */
    suspend fun discover(mbid: String, qid: String?, names: List<String>, fetch: suspend (String, Map<String, String>) -> String?,
        inspect: suspend (OpenArtistPhoto) -> OpenArtVisual?): OpenArtResult {
        var complete = true
        val candidates = ArrayList<OpenArtistPhoto>()
        suspend fun get(endpoint: String, args: Map<String, String>): String? = fetch(endpoint, args).also { if (it == null) complete = false }
        fun add(found: List<OpenArtistPhoto>?) { if (found == null) complete = false else candidates += found }
        if (qid != null && QID.matches(qid)) {
            val identity = wiki(get(WIKIDATA, mapOf("action" to "wbgetentities", "ids" to qid, "props" to "claims|sitelinks", "format" to "json", "formatversion" to "2")), qid, mbid)
            if (identity?.mismatch == true) return OpenArtResult(emptyList(), true)
            if (identity == null) complete = false
            else {
                identity.primary?.let { add(commons(get(COMMONS, imageProps + ("titles" to it)), names, true)) }
                add(commons(get(COMMONS, imageProps + mapOf("generator" to "search", "gsrsearch" to "haswbstatement:P180=$qid", "gsrnamespace" to "6", "gsrlimit" to "30")), names, true))
                identity.category?.let { category ->
                    suspend fun categoryPhotos(cat: String) = commons(get(COMMONS, imageProps + mapOf("generator" to "categorymembers", "gcmtitle" to cat, "gcmtype" to "file", "gcmlimit" to "40")), names, false)
                    add(categoryPhotos(category))
                    if (ranked(candidates).size < 12) {
                        val sub = subcategories(get(COMMONS, mapOf("action" to "query", "list" to "categorymembers", "cmtitle" to category, "cmtype" to "subcat", "cmlimit" to "20", "format" to "json", "formatversion" to "2")))
                        if (sub == null) complete = false else for (cat in sub) add(categoryPhotos(cat))
                    }
                }
            }
        }
        val checked = HashSet<String>()
        val selected = ArrayList<Pair<OpenArtistPhoto, OpenArtVisual>>()
        suspend fun assess(photos: List<OpenArtistPhoto>) {
            for (batch in ranked(photos).filter { it.url !in checked }.take(ANALYSE).chunked(3)) {
                val looked = coroutineScope { batch.map { p -> async { p to inspect(p) } }.map { it.await() } }
                for ((p, result) in looked) {
                    checked += p.url
                    if (result == null) continue
                    if (selected.any { (old, visual) -> old.page == p.page || (old.digest.isNotBlank() && old.digest == p.digest) ||
                            (visual.hash xor result.hash).countOneBits() <= 4 }) continue
                    selected += p to result
                    if (selected.size >= LIMIT) return
                }
            }
        }
        assess(candidates.filterNot { tallPortrait(it.width,it.height) })
        if (selected.size < WANTED) {
            val query = queryNames(names).firstOrNull()
            if (query != null) {
                val body = get(OPENVERSE, mapOf("q" to "\"$query\"", "category" to "photograph", "size" to "large",
                    "license" to "by,by-sa,cc0,pdm", "page_size" to "20"))
                val results = openverse(body, names)
                if (results == null) complete = false
                else {
                    // Recheck Commons-indexed results against the file's original licence and artwork metadata.
                    val titles = results.filter { it.source == "Openverse / Commons" }.mapNotNull { commonsTitle(it.page) }.distinct().take(12)
                    if (titles.isNotEmpty()) {
                        val verified = commons(get(COMMONS, imageProps + ("titles" to titles.joinToString("|"))), names, false)
                        if (verified == null) complete = false else {
                            assess(verified.filterNot { tallPortrait(it.width,it.height) })
                            candidates += verified.filter { tallPortrait(it.width,it.height) }
                        }
                    }
                    val flickr = results.filter { it.source == "Openverse / Flickr" }
                    assess(flickr.filterNot { tallPortrait(it.width,it.height) })
                    candidates += flickr.filter { tallPortrait(it.width,it.height) }
                }
            }
        }
        if (selected.size < WANTED) assess(candidates.filter { tallPortrait(it.width,it.height) }.take(WANTED - selected.size))
        // Failed decodes or a not-yet-available local face detector must not pin an empty result for a month.
        if (selected.isEmpty() && checked.isNotEmpty()) complete = false
        return OpenArtResult(selected.sortedByDescending { (p, v) -> v.score + if (p.editorial) 2f else 0f }.take(LIMIT).map { it.first }, complete)
    }
}
