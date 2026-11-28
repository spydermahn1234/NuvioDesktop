/*
 * DEV ONLY - NOT FOR END USERS. Part of Nuvio Remote's Forge tab, Nick's own tool for the Spyder Forge.
 * Do not merge or cherry-pick it into UmbraProjects/NuvioDesktop or any release for other people (see CLAUDE.md).
 */
package com.spydermahn.nuvioremote

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/*
 * Forge (Nov 28): reads the Spyder Forge's report and state from the Brain bridge (Spyder-s-Brain's brain-bridge
 * branch) through GitHub's contents API. Spyder-s-Brain is private, so this needs the tab's GitHub token with
 * Contents: Read on Spyder-s-Brain as well as NuvioDesktop.
 */
object ForgeGitHub {
    private const val BASE = "https://api.github.com/repos/spydermahn1234/Spyder-s-Brain/contents/"
    private const val REF = "?ref=brain-bridge"

    /** The last run, and every plan in forge-state.json (a missing state file is no plans). */
    fun fetch(token: String): Pair<ForgeReport?, List<ForgePlan>> {
        if (token.isBlank()) throw GitHubError(401, NO_TOKEN)
        val report = get("forge-report.json", token, required = true)?.let(::parseReport)
        val plans = get("forge-state.json", token, required = false)?.let(::parsePlans).orEmpty()
        return report to plans
    }

    private fun get(name: String, token: String, required: Boolean): String? {
        val c = (URL(BASE + name + REF).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github.raw")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "NuvioRemote")
            setRequestProperty("Authorization", "Bearer $token")
            useCaches = false
        }
        try {
            return when (val code = c.responseCode) {
                200 -> c.inputStream.bufferedReader().use { it.readText() }
                // A private repo the token can't see answers 404 too, so a missing report is the token's fault.
                404 -> if (required) throw GitHubError(code, NO_ACCESS) else null
                401 -> throw GitHubError(code, "GitHub didn't accept the token. Paste a fresh one under GitHub.")
                403 -> throw GitHubError(code, NO_ACCESS)
                else -> throw GitHubError(code, "Couldn't read the Forge's report: GitHub answered $code.")
            }
        } finally {
            c.disconnect()
        }
    }

    private const val NO_TOKEN = "To see the Forge, add a GitHub token under GitHub that can read Spyder-s-Brain."
    private const val NO_ACCESS = "Couldn't read the Forge's report: the token needs Contents: Read on Spyder-s-Brain."

    private fun parseReport(text: String): ForgeReport {
        val o = JSONObject(text)
        val list = o.optJSONArray("missions") ?: JSONArray()
        val missions = (0 until list.length()).mapNotNull { i ->
            val m = list.optJSONObject(i) ?: return@mapNotNull null
            ForgeMission(
                id = m.optString("id"),
                repo = m.optString("repo"),
                title = m.optString("title"),
                outcome = m.optString("outcome"),
                why = m.optString("why"),
                commit = m.optString("commit"),
                url = m.optString("url"),
            )
        }
        return ForgeReport(o.optString("run"), o.optString("finished"), o.optString("headline"), missions)
    }

    private fun parsePlans(text: String): List<ForgePlan> {
        val list = JSONObject(text).optJSONArray("plans") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val p = list.optJSONObject(i) ?: return@mapNotNull null
            val phases = p.optJSONArray("phases") ?: JSONArray()
            val done = (0 until phases.length()).count { phases.optJSONObject(it)?.optString("state") == "done" }
            ForgePlan(p.optString("title"), p.optString("repo"), p.optString("status"), done, phases.length())
        }
    }
}
