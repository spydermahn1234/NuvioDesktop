package com.nuvio.app.features.tonight

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.TimeUnit

internal class ByteProblem(val reason: String) : Exception()
internal interface ByteInbox {
    fun comments(since: Instant): List<JsonObject>
    fun post(marker: String, data: JsonObject)
    fun wakeStudio(target: String, requestId: String, active: () -> Boolean): Boolean = false
}

// Only Nick's existing opt-in private bridge has the configured wake endpoint.
internal object ByteStudioWake {
    const val MARKER = "byte-studio-wake-v1"
    const val OWNER = 75015413L
    const val ISSUE = "18"
    const val TITLE = "Byte Studio wake signal (private endpoint, do not merge)"
    private val uuid = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    fun paired(repo: String, issue: String) =
        repo.equals("spydermahn1234/Spyder-s-Brain", ignoreCase = true) && issue == "15"

    fun payload(target: String, requestId: String): JsonObject? {
        if (!uuid.matches(target) || !uuid.matches(requestId)) return null
        return buildJsonObject { put("target", target); put("request", requestId) }
    }

    fun endpoint(queue: JsonObject) = queue.str("state") == "open" &&
        queue.str("number") == ISSUE && queue.str("title") == TITLE &&
        queue["user"]?.jsonObject?.str("id") == OWNER.toString() &&
        queue["pull_request"] is JsonObject
}

internal class ByteGithub private constructor(private val repo: String, private val issue: String, private val token: String) : ByteInbox {
    companion object {
        fun connect(): ByteGithub {
            val file = Path.of(System.getProperty("user.home"), ".nuvio-byte")
            if (!Files.isRegularFile(file)) throw ByteProblem("Run tools/Connect-Byte.ps1 on this PC")
            val url = Files.newBufferedReader(file).use { it.readLine() }.orEmpty()
            val parts = Regex("""https://github\.com/([a-zA-Z0-9-]+/[a-zA-Z0-9_.-]+)/issues/([1-9][0-9]*)""")
                .matchEntire(url) ?: throw ByteProblem("Check the private issue URL")
            val shell = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
            val command = """
                ${'$'}ErrorActionPreference = 'Stop'
                ${'$'}s = (Get-Content -LiteralPath (Join-Path ${'$'}HOME '.nuvio-byte'))[1] | ConvertTo-SecureString
                [Console]::Write([Net.NetworkCredential]::new('',${'$'}s).Password)
            """.trimIndent()
            val process = ProcessBuilder(shell.toString(), "-NoProfile", "-NonInteractive", "-Command", command)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start()
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw ByteProblem("Windows credential timed out")
            }
            val key = process.inputStream.bufferedReader().use { it.readText() }
            if (!key.matches(Regex("github_pat_[A-Za-z0-9_]{20,255}"))) throw ByteProblem("Re-run Connect-Byte.ps1 with a fine-grained token")
            return ByteGithub(parts.groupValues[1], parts.groupValues[2], key)
        }
    }

    private fun request(path: String, body: String? = null): JsonElement {
        val http = URI("https://api.github.com$path").toURL().openConnection() as HttpURLConnection
        try {
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 8000
            http.readTimeout = 12000
            http.setRequestProperty("Authorization", "Bearer $token")
            http.setRequestProperty("User-Agent", "Nuvio-Byte")
            http.setRequestProperty("Accept", "application/vnd.github+json")
            if (body != null) {
                http.requestMethod = "POST"
                http.doOutput = true
                http.setRequestProperty("Content-Type", "application/json")
                val bytes = body.toByteArray()
                http.setFixedLengthStreamingMode(bytes.size)
                http.outputStream.use { it.write(bytes) }
            }
            if (http.responseCode !in 200..299) throw ByteProblem("GitHub ${http.responseCode} · check token and issue")
            val data = http.inputStream.use { it.readNBytes(10_000_001) }
            require(data.size <= 10_000_000)
            return Json.parseToJsonElement(String(data, Charsets.UTF_8))
        } finally { http.disconnect() }
    }

    private val root = "/repos/$repo"
    private val thread = "$root/issues/$issue"
    fun verify(): Long {
        val user = request("/user").jsonObject.str("id").toLong()
        val info = request(root).jsonObject
        val queue = request(thread).jsonObject
        if (info.str("private") != "true" || info["owner"]?.jsonObject?.str("id") != user.toString() ||
            queue["user"]?.jsonObject?.str("id") != user.toString() || queue.str("state") != "open" ||
            queue.str("title") != "Brain action bridge" || "pull_request" in queue)
            throw ByteProblem("Expected your own private Brain action bridge issue")
        return user
    }

    override fun comments(since: Instant): List<JsonObject> {
        val result = mutableListOf<JsonObject>()
        for (page in 1..10) {
            val batch = request("$thread/comments?since=${since.truncatedTo(java.time.temporal.ChronoUnit.SECONDS)}&per_page=100&page=$page").jsonArray
            batch.map { it.jsonObject }.filterTo(result) { it.str("body").startsWith(ByteWire.COMMAND) }
            if (batch.size < 100) return result
        }
        throw ByteProblem("Too many recent comments to sync safely")
    }

    override fun wakeStudio(target: String, requestId: String, active: () -> Boolean): Boolean {
        if (!ByteStudioWake.paired(repo, issue) || !active()) return false
        val signal = ByteStudioWake.payload(target, requestId) ?: return false
        if (verify() != ByteStudioWake.OWNER) return false
        val endpoint = "$root/issues/${ByteStudioWake.ISSUE}"
        if (!ByteStudioWake.endpoint(request(endpoint).jsonObject) || !active()) return false
        request("$endpoint/comments", buildJsonObject { put("body", "${ByteStudioWake.MARKER}\n$signal") }.toString())
        return true
    }

    override fun post(marker: String, data: JsonObject) {
        check(verify() > 0)
        request("$thread/comments", buildJsonObject { put("body", "$marker\n$data") }.toString())
    }
}
