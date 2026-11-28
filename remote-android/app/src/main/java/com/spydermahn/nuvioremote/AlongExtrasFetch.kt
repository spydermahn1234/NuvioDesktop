package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's watch-along companion, phone-side extras. See CLAUDE.md.

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * fork:watch-along extras - the phone's own lookups for the Along tab (rules in AlongExtrasRules): Wikipedia's article
 * for the film, its Wikidata IMDb ID, then IMDb's trivia page. Blocking; call off the main thread. Every step fails
 * quietly: no article means no Wikipedia facts, and a blocked or changed IMDb page means Wikipedia carries on alone.
 */
object AlongExtrasFetch {
    private const val WIKI_API = "https://en.wikipedia.org/w/api.php"
    private const val WIKIDATA_API = "https://www.wikidata.org/w/api.php"
    // Wikimedia asks for a User-Agent that says who is calling.
    private const val WIKI_AGENT = "NuvioRemote/1.0 (https://github.com/spydermahn1234/NuvioDesktop; watch-along)"
    private const val BROWSER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    fun fetch(title: String, year: String?): List<AlongExtra> {
        val article = findArticle(title, year) ?: return emptyList()
        val page = runCatching { articlePage(article) }.getOrNull() ?: return emptyList()
        val wiki = AlongExtrasRules.wikipediaFacts(page.extract)
        val imdb = page.wikidataId
            ?.let { id -> runCatching { get("$WIKIDATA_API?action=wbgetclaims&format=json&property=P345&entity=${enc(id)}", WIKI_AGENT) }.getOrNull() }
            ?.let { AlongExtrasRules.imdbIdIn(it) }
            ?.let { tt -> runCatching { get("https://www.imdb.com/title/$tt/trivia/", BROWSER_AGENT) }.getOrNull() }
            ?.let { AlongExtrasRules.imdbTrivia(it) }
            .orEmpty()
        return wiki + imdb
    }

    private fun findArticle(title: String, year: String?): String? = runCatching {
        val body = get(
            "$WIKI_API?action=query&format=json&list=search&srlimit=8&srsearch=${enc(AlongExtrasRules.searchQuery(title, year))}",
            WIKI_AGENT,
        ) ?: return null
        val hits = JSONObject(body).optJSONObject("query")?.optJSONArray("search") ?: return null
        val titles = (0 until hits.length()).mapNotNull { hits.optJSONObject(it)?.optString("title") }
        AlongExtrasRules.pickArticle(titles, title, year)
    }.getOrNull()

    private class Page(val extract: String, val wikidataId: String?)

    private fun articlePage(article: String): Page? {
        val body = get(
            "$WIKI_API?action=query&format=json&redirects=1&prop=extracts%7Cpageprops&explaintext=1" +
                "&exsectionformat=wiki&ppprop=wikibase_item&titles=${enc(article)}",
            WIKI_AGENT,
        ) ?: return null
        val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val page = pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }.firstOrNull() ?: return null
        val extract = page.optString("extract").takeIf { it.isNotBlank() } ?: return null
        val wikidata = page.optJSONObject("pageprops")?.optString("wikibase_item")?.takeIf { it.startsWith("Q") }
        return Page(extract, wikidata)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String, agent: String): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", agent)
        connection.setRequestProperty("Accept-Language", "en-GB,en;q=0.9")
        return try {
            if (connection.responseCode !in 200..299) null else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
