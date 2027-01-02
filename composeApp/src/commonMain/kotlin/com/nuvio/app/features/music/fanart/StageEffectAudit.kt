package com.nuvio.app.features.music.fanart

/** Playback-local evidence. Count each effect once per scene, even after a backward seek. */
internal class StageEffectAudit {
    private val seen = mutableMapOf<String, MutableSet<Int>>()
    private val lines = mutableSetOf<Int>()
    private val changed = mutableSetOf<Int>()

    fun hit(index: Int, name: String, expected: String? = null): Boolean {
        if (!seen.getOrPut(name) { mutableSetOf() }.add(index)) return false
        if (expected != null) {
            lines.add(index)
            if (expected != name) changed.add(index)
        }
        return true
    }

    fun caption(): String = "\nPlayed · " + lines.size + " lines · " + changed.size + " changed\n" +
        seen.entries.sortedByDescending { it.value.size }.take(5).joinToString(" · ") { it.key + " " + it.value.size }

    fun report(): String = seen.entries.joinToString(", ") { it.key + "=" + it.value.size }

    fun plan(report: StageReview.Report, scenes: List<FanartShowRules.Scene>): String {
        val decisions = report.decisions.filterIndexed { i, _ -> scenes.getOrNull(i)?.kind == FanartShowRules.Kind.Line }
        val proposed = decisions.groupingBy { it.proposed }.eachCount()
        val selected = decisions.groupingBy { it.act }.eachCount()
        val skipped = decisions.filter { it.act != it.proposed }.groupingBy { it.reason }.eachCount()
        return FanartDirector.Act.entries.joinToString(", ") {
            it.name + "=" + (proposed[it] ?: 0) + "/" + (selected[it] ?: 0)
        } + " | changes " + skipped
    }
}
