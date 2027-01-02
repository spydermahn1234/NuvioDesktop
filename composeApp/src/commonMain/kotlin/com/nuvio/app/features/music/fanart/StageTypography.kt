// FORK UI (Spyder)
package com.nuvio.app.features.music.fanart

/** One decision per phrase. Never change the layout as the playback clock advances. */
internal object StageTypography {
    private val links = setOf("a", "an", "the", "to", "and", "or", "of", "for", "in", "on", "with", "my", "your")

    data class Plan(
        val focus: Int?,
        val body: Int,
        val accent: Int,
        val tracking: Float,
        val breakCost: List<Float>,
        val tall: Float,
    ) {
        fun weight(index: Int) = if (index == focus) accent else body
    }

    fun plan(words: List<FanartShowRules.Word>, mark: StageStory.Mark, weight: Int, fast: Boolean, tall: Float): Plan {
        val quiet = mark == StageStory.Mark.Quiet || mark == StageStory.Mark.Breath
        val keys = words.map { w -> w.text.trim { !it.isLetterOrDigit() }.lowercase() }
        val breaks = words.mapIndexed { i, w ->
            val next = words.getOrNull(i + 1)
            when {
                next == null -> 0f
                next.fromMs - w.toMs >= 180L || w.text.lastOrNull()?.let { it in ",.!?;:…—" } == true -> -.12f
                keys[i] in links -> .32f
                else -> 0f
            }
        }
        val focus = if (fast || words.size < 2) null else words.indices
            .filter { keys[it].isNotEmpty() && (words[it].held || keys[it].length >= 3 && keys[it] !in links) }
            .maxByOrNull { i ->
                val w = words[i]
                (if (w.held) 2000L else 0L) + (w.toMs - w.fromMs).coerceIn(0L, 1200L) +
                    (if (w.text.endsWith("!")) 240L else 0L) + keys[i].length.coerceAtMost(10) * 20L
            }
        val body = when {
            fast -> weight.coerceIn(600, 800)
            quiet -> 500
            focus != null -> weight.coerceIn(500, 700)
            else -> weight
        }
        val accent = if (quiet) 600 else if (mark == StageStory.Mark.Strong || mark == StageStory.Mark.Sustain) 900
            else (body + 200).coerceAtMost(900)
        return Plan(focus, body, accent, when {
            fast -> .008f
            quiet -> .018f
            else -> 0f
        }, breaks, tall)
    }
}
