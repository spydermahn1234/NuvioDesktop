// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import kotlinx.serialization.Serializable

/** One stop of a journey. */
@Serializable
internal data class UgNode(
    val id: String,
    val parent: String? = null,
    val children: List<String> = emptyList(),
    val ref: UgRef,
    val target: Int,
    /** Where it stood in [cohort], when that could be measured. */
    val depth: Double? = null,
    val cohort: String? = null,
    val measuredBy: String? = null,
    val reason: String = "",
    val atMs: Long = 0,
    val filters: UgSettings = UgSettings(),
)

/** A tree of stops. The way that is on the screen is the one from the root to [active]. */
@Serializable
internal data class UgJourney(
    val id: String,
    val name: String,
    val type: UgType,
    val nodes: List<UgNode>,
    val active: String,
    val saved: Boolean = false,
    val atMs: Long = 0,
) {
    private val byId: Map<String, UgNode> by lazy { nodes.associateBy { it.id } }

    fun node(id: String?): UgNode? = byId[id]
    val here: UgNode get() = byId.getValue(active)

    /** From the root to [id]. */
    fun path(id: String = active): List<UgNode> = generateSequence(byId[id]) { byId[it.parent] }.take(nodes.size).toList().asReversed()

    /** Where else it went from the stop before [id]. */
    fun beside(id: String): List<UgNode> = byId[byId[id]?.parent]?.children.orEmpty().filter { it != id }.mapNotNull(byId::get)

    /** The last stop of the newest way through [id]. */
    fun tip(id: String): String {
        var at = byId[id] ?: return active
        repeat(nodes.size) { at = at.children.mapNotNull(byId::get).maxByOrNull { it.atMs } ?: return at.id }
        return at.id
    }
}

/** fork:underground - the pure rules of a journey. */
internal object UgJourneys {
    /** Stops of journeys that were not saved, all together. */
    const val KEPT = 100

    fun start(id: String, name: String, type: UgType, root: UgNode): UgJourney = UgJourney(id, name, type, listOf(root.copy(parent = null, children = emptyList())), root.id, atMs = root.atMs)

    /**
     * [next] after [from]. Somewhere that was gone to from there before is gone to again, and is no new stop. Null: it would go
     * round in a circle, or there is no such stop.
     */
    fun follow(j: UgJourney, from: String, next: UgNode): UgJourney? {
        val parent = j.node(from) ?: return null
        if (j.path(from).any { it.ref.key == next.ref.key }) return null
        parent.children.mapNotNull(j::node).firstOrNull { it.ref.key == next.ref.key }?.let { return j.copy(active = it.id, atMs = maxOf(j.atMs, next.atMs)) }
        if (j.node(next.id) != null) return null
        return j.copy(
            nodes = j.nodes.map { if (it.id == from) it.copy(children = it.children + next.id) else it } + next.copy(parent = from, children = emptyList()),
            active = next.id, atMs = maxOf(j.atMs, next.atMs),
        )
    }

    /** One root, every link right on both sides, nothing out of reach and no circle. */
    fun sound(j: UgJourney): Boolean {
        val byId = j.nodes.associateBy { it.id }
        if (byId.size != j.nodes.size || j.active !in byId) return false
        val root = j.nodes.singleOrNull { it.parent == null } ?: return false
        for (n in j.nodes) {
            if (n.target !in 0..100 || n.depth?.let { it.isFinite() && it in 0.0..100.0 } == false || n.ref.id.isBlank()) return false
            if (n.children.distinct().size != n.children.size || n.children.any { byId[it]?.parent != n.id }) return false
            if (n.parent != null && byId[n.parent]?.children?.contains(n.id) != true) return false
            val kids = n.children.mapNotNull(byId::get)
            if (kids.distinctBy { it.ref.key }.size != kids.size) return false
        }
        val seen = HashSet<String>()
        val open = ArrayDeque(listOf(root.id))
        while (open.isNotEmpty()) {
            val at = open.removeFirst()
            if (!seen.add(at)) return false
            open += byId.getValue(at).children
        }
        if (seen.size != j.nodes.size) return false
        return j.nodes.all { n -> j.path(n.id).let { p -> p.distinctBy { it.ref.key }.size == p.size } }
    }

    /** All that were saved, and of the others the newest: whole ones, up to [KEPT] stops. The one that is [open] always stays. */
    fun kept(all: List<UgJourney>, open: String?): List<UgJourney> {
        var stops = 0
        val stay = all.filter { !it.saved }.sortedWith(compareByDescending<UgJourney> { it.id == open }.thenByDescending { it.atMs })
            .takeWhile { j -> (j.id == open || stops + j.nodes.size <= KEPT).also { if (it) stops += j.nodes.size } }.mapTo(HashSet()) { it.id }
        return all.filter { it.saved || it.id in stay }
    }
}
