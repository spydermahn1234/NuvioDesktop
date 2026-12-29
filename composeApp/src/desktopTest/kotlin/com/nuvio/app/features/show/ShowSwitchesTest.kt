// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Reads the source itself, so that no new switch is forgotten in the show. What was decided for each switch is in `desktopTest/resources/show/switches.txt`. */
class ShowSwitchesTest {
    private class Decided(val before: Set<String>, val small: Map<String, String>, val shown: Map<String, String>) {
        val all = before + small.keys + shown.keys
    }

    private fun decided(lines: List<String>): Decided {
        val before = LinkedHashSet<String>()
        val small = LinkedHashMap<String, String>()
        val shown = LinkedHashMap<String, String>()
        for (line in lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }) {
            val (kind, rest) = line.split(' ', limit = 2).also { require(it.size == 2) { "not understood: $line" } }
            when (kind) {
                "before" -> before += rest.trim()
                "small" -> rest.split(" | ", limit = 2).let { small[it[0].trim()] = it.getOrElse(1) { "" }.trim() }
                "show" -> rest.split(' ', limit = 2).let { shown[it.getOrElse(1) { "" }.trim()] = it[0] }
                else -> error("not understood: $line")
            }
        }
        return Decided(before, small, shown)
    }

    /** The end of what begins at [from], at a [stop] that is in no bracket and no text. */
    private fun end(s: String, from: Int, stop: Set<Char>): Int {
        var depth = 0
        var text = false
        var i = from
        while (i < s.length) {
            val c = s[i]
            if (text) { if (c == '\\') i++ else if (c == '"') text = false }
            else if (depth == 0 && c in stop) return i
            else when (c) { '"' -> text = true; '(', '{', '[' -> depth++; ')', '}', ']' -> depth-- }
            i++
        }
        return s.length
    }

    /** The name of every switch in [source]: its text, the key of its text, or with the file's name what else stands there. */
    private fun switches(file: String, source: String): List<String> = Regex("""(?<!fun )\bSettingsSwitchRow\(""").findAll(source).map { m ->
        val from = m.range.last + 1
        val args = source.substring(from, end(source, from, setOf(')')))
        val title = Regex("""\btitle\s*=\s*""").find(args)?.let { args.substring(it.range.last + 1) } ?: args
        val said = title.substring(0, end(title, 0, setOf(','))).replace(Regex("""\s+"""), " ").trim()
        Regex("""stringResource\( ?Res\.string\.(\w+) ?\)""").matchEntire(said)?.groupValues?.get(1) ?: Regex("\"([^\"$]*)\"").matchEntire(said)?.groupValues?.get(1) ?: "$file: $said"
    }.toList()

    private val known = decided(File("src/desktopTest/resources/show/switches.txt").readLines())
    private val found = listOf("src/commonMain/kotlin", "src/desktopMain/kotlin").flatMap { dir -> File(dir).walk().filter { it.extension == "kt" }.flatMap { switches(it.name, it.readText()) } }.toSet()

    @Test
    fun everyNewSwitchIsInTheShowOrTooSmallForIt() {
        assertTrue(found.size > 200, "the switches are not found any more: is SettingsSwitchRow called something else now?")
        val missing = (found - known.all).sorted()
        assertTrue(
            missing.isEmpty(),
            "New switches that the new features show does not know:\n" + missing.joinToString("\n") { "  $it" } +
                "\nGive the feature its scene (CLAUDE.md, \"The show\") and write \"show <ShowItem> <switch>\" in desktopTest/resources/show/switches.txt," +
                "\nor \"small <switch> | <why>\" when it is too small for a scene.",
        )
    }

    @Test
    fun theListIsHonest() {
        for ((switch, item) in known.shown) assertTrue(ShowItem.entries.any { it.name == item }, "$switch is said to be in the show as $item, and there is no such scene")
        assertEquals(emptyList(), known.small.filterValues { it.isEmpty() }.keys.toList(), "too small, but it does not say why")
        assertTrue(known.before.size <= BEFORE, "\"before\" is for the switches that were there before the show. A new one is \"show\" or \"small\".")
    }

    @Test
    fun aForgottenSwitchIsSeen() {
        val source = """
            SettingsSwitchRow(title = "Brand new", description = "a, b)", checked = on) { }
            SettingsSwitchRow(
                stringResource(Res.string.settings_brand_new), checked = on)
            SettingsSwitchRow(checked = on, title = if (a) names(1, 2) else other, isTablet = true)
            internal fun SettingsSwitchRow(title: String)
        """
        val seen = switches("A.kt", source)
        assertEquals(listOf("Brand new", "settings_brand_new", "A.kt: if (a) names(1, 2) else other"), seen)
        val d = decided(listOf("# a remark", "before Old", "small settings_brand_new | a detail of Music", "show Room Brand new"))
        assertEquals(listOf("A.kt: if (a) names(1, 2) else other"), seen - d.all)
    }

    private companion object {
        /** How many there were on the day of the show. It only ever gets smaller. */
        const val BEFORE = 258
    }
}
