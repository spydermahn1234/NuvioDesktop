// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

/** A disk in memory. [broken]: nothing can be written to it. */
internal class FakeDisk : CuratorDisk {
    val files = HashMap<String, String>()
    var broken = false
    override fun load(profile: Int, key: String): String? = files["$profile/$key"]
    override fun save(profile: Int, key: String, value: String?) {
        if (broken) error("the disk is full")
        if (value == null) files.remove("$profile/$key") else files["$profile/$key"] = value
    }
    override fun saveNow(profile: Int, key: String, value: String): Boolean {
        if (broken) return false
        save(profile, key, value)
        return true
    }
}

internal object CuratorFixtures {
    /** Made-up works, none of them anybody's library. */
    fun works(n: Int, kind: CuratorKind = CuratorKind.Film, about: String = "a heist"): List<CuratorCandidate> = (1..n).map { i ->
        CuratorCandidate(
            CuratorRef("", "$kind work $i", 1980 + i, kind, artist = "Artist $i".takeIf { kind == CuratorKind.Album }, provider = "meta", mediaId = "$kind-$i", type = when (kind) { CuratorKind.Album -> "album"; CuratorKind.Series -> "series"; else -> "movie" }),
            premise = "It is $about. Then much more happens.",
        )
    }

    fun pick(key: String) = """{"key":"$key","hook":"A question about $key?","note":"Look at the door in $key."}"""

    fun answer(keys: List<String>, links: String = """[{"from":"${keys[0]}","to":"${keys[1]}","text":"Both have a door."}]""", title: String = "Doors", extra: String = "", picks: String = keys.joinToString(",", "[", "]") { pick(it) }) =
        """{"version":1,"title":"$title","deck":"Works with doors.","heading":"Who opens it?","introduction":"A door is a question.","coverKey":"${keys[1]}","picks":$picks,"links":$links$extra}"""
}
