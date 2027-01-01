package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene

/**
 * Playback-local delivery ledger. A plan is a proposal, not a successful world.
 * Geometry/ownership is rehearsed by the real renderer before the first sung word.
 * At most three actual attempts per act; only a meaningful rendered frame spends its quota.
 */
internal object StageWorldDelivery {
    const val LOOK_AHEAD = 12_000L
    const val HOLD_LEAD = 2_000L
    const val MIN_LEAD = 4_000L
    const val RETRY_GAP = 4_000L
    const val WORLD_GAP = 24_000L
    const val MAX_TRIES = 3
    enum class Phase { Reserved, Assets, Composed, Rendered }
    enum class Reason(val label:String,val counts:Boolean=true) {
        PlanSuperseded("plan superseded",false),
        SeekPassed("seek passed scene",false),
        ManualArt("explicit picture choice",false),
        AssetsMissed("assets not ready"),
        UnsafeArt("unsafe primary face/crop"),
        UnsafeGeometry("geometry safety veto"),
        MaskMissing("real cutout unavailable"),
        Ownership("competing scene owner",false),
        Deadline("composition not ready before singing"),
        RenderVeto("renderer safety veto"),
        NoVisibleFrame("no meaningful rendered frame"),
    }
    data class Slot(val scene:Int,val act:Act,val phase:Phase=Phase.Reserved,val hero:String?=null)
    data class Miss(val slot:Slot,val atMs:Long,val reason:Reason,val owner:String?=null)
    data class Book(val slots:List<Slot> = emptyList(),val misses:List<Miss> = emptyList(),
                    val shown:Map<Act,Long> = emptyMap()) {
        fun slot(scene:Int)=slots.firstOrNull { it.scene==scene }
        fun phase(scene:Int,phase:Phase,hero:String?=null):Book {
            val old=slot(scene) ?: return this
            if(phase.ordinal<old.phase.ordinal || (old.phase.ordinal>=Phase.Composed.ordinal && hero!=null && old.hero!=hero) ||
                (old.phase==phase && (hero==null || old.hero==hero))) return this
            return copy(slots=slots.map { if(it.scene==scene) it.copy(phase=phase,hero=hero ?: it.hero) else it })
        }
        fun rendered(scene:Int,clock:Long,scenes:List<Scene>):Book {
            val s=slot(scene) ?: return this
            if(s.phase!=Phase.Composed || !meaningful(scenes[scene],clock) || s.act in shown) return this
            return phase(scene,Phase.Rendered).copy(shown=shown+(s.act to scenes[scene].inMs))
        }
        fun reject(scene:Int,clock:Long,reason:Reason,keep:Boolean=false,owner:String?=null):Book {
            val s=slot(scene) ?: return this
            if(misses.any { it.slot.scene==scene }) return this
            return copy(slots=if(keep) slots else slots.filterNot { it.scene==scene },misses=misses+Miss(s,clock,reason,owner))
        }
        fun failed(scene:Int)=misses.any { it.slot.scene==scene }
        fun unarm(scene:Int)=copy(slots=slots.map { if(it.scene==scene && it.phase!=Phase.Rendered)
            it.copy(phase=Phase.Reserved,hero=null) else it })
    }
    fun meaningful(s:Scene,clock:Long):Boolean {
        val span=(s.outMs-s.inMs).coerceAtLeast(1L)
        return (clock-s.inMs) in (span*.22f).toLong()..(span*.72f).toLong()
    }
    fun deadline(s:Scene)=s.words.firstOrNull()?.fromMs ?: s.inMs
    fun eligibleBase(act:Act)=act==Act.Poster || act==Act.Force
    fun hold(slot:Slot?,scenes:List<Scene>,clock:Long):Boolean {
        if(slot==null || slot.phase.ordinal<Phase.Composed.ordinal) return false
        val s=scenes.getOrNull(slot.scene) ?: return false
        return clock in s.inMs-HOLD_LEAD until s.outMs
    }
    data class ArtHold(val hero:String,val fromMs:Long,val toMs:Long) {
        fun owns(clock:Long)=clock in fromMs until toMs
    }
    // Normal phrase tails, already-running piles and other named owners cannot be
    // removed just to make a world fit. The world's own reservation isn't a rival.
    fun owner(s:Scene,spans:List<StageChoreography.Span>,piles:List<PileRules.Pile> = emptyList()):String? {
        val span=spans.firstOrNull { !it.world && it.crosses(s.inMs,s.outMs) }
        return span?.let { "${it.lead.name} [${it.start}, ${it.end})" }
            ?: piles.firstOrNull { it.overlaps(s.inMs,s.outMs) }?.let { "Pile [${it.startMs}, ${it.endMs})" }
    }
    /** Keep valid reservations stable across metadata passes; superseded normal directions
     * are recorded separately from real geometry vetoes. Never pick a past or failed line. */
    fun schedule(scenes:List<Scene>,baseActs:List<Act>,clock:Long,book:Book,conflict:(Int)->String?={null}, preference:(Act)->Int={0},permit:(Act,Int)->Boolean):Book {
        var next=book
        for(slot in book.slots) {
            val s=scenes.getOrNull(slot.scene)
            if(s==null || clock>=s.outMs) {
                if(slot.phase!=Phase.Rendered && !next.failed(slot.scene))
                    next=next.reject(slot.scene,clock,if(clock-(s?.outMs ?: clock)>3_000L) Reason.SeekPassed else Reason.NoVisibleFrame)
                else next=next.copy(slots=next.slots.filterNot { it.scene==slot.scene })
                continue
            }
            if(!next.failed(slot.scene) &&
                ((slot.phase.ordinal<Phase.Composed.ordinal && (!eligibleBase(baseActs[slot.scene]) || !StageWorlds.eligible(slot.act,s))) ||
                    (clock<s.inMs && !eligibleBase(baseActs[slot.scene]))))
                next=next.reject(slot.scene,clock,Reason.PlanSuperseded)
            else if(!next.failed(slot.scene) && slot.phase.ordinal<Phase.Composed.ordinal)
                conflict(slot.scene)?.let { next=next.reject(slot.scene,clock,Reason.Ownership,owner=it) }
        }
        val chosen=next.slots.toMutableList()
        val blocked=next.misses.map { it.slot.scene }.toHashSet()
        if(chosen.isEmpty()) {
            // Pick the earliest actual opportunity across all acts. A distant Gallery
            // must not starve an earlier single-photo Type Architecture. Ties retry
            // the declined act first, then the established Gallery/Type/Exposure order.
            val candidates=listOf(Act.Gallery,Act.TypeArchitecture,Act.DoubleExposure).mapNotNull { act ->
                if(act in next.shown) return@mapNotNull null
                val history=next.misses.filter { it.slot.act==act }
                if(history.any { it.reason==Reason.ManualArt } || history.count { it.reason.counts }>=MAX_TRIES) return@mapNotNull null
                val earliest=maxOf(6_000L,clock+MIN_LEAD,(history.maxOfOrNull { it.atMs } ?: -RETRY_GAP)+RETRY_GAP)
                val index=scenes.indices.firstOrNull { i ->
                    val s=scenes[i]
                    s.inMs>=earliest && i !in blocked && eligibleBase(baseActs[i]) &&
                        StageWorlds.eligible(act,s) && conflict(i)==null && permit(act,i) &&
                        next.shown.values.none { kotlin.math.abs(s.inMs-it)<WORLD_GAP }
                } ?: return@mapNotNull null
                Slot(index,act) to history.any { it.reason.counts }
            }
            candidates.minWithOrNull(compareBy<Pair<Slot,Boolean>> { it.first.scene }.thenByDescending { it.second }.thenByDescending { preference(it.first.act) })
                ?.let { chosen+=it.first }
        }
        val sorted=chosen.sortedBy { it.scene }
        return next.copy(slots=sorted)
    }

    fun review(base:StageReview.Report,book:Book):StageReview.Report {
        val acts=base.show.acts.toMutableList()
        val decisions=base.decisions.toMutableList()
        for(s in book.slots) {
            if(s.scene !in acts.indices || (book.failed(s.scene) && s.phase.ordinal<Phase.Composed.ordinal)) continue
            if(!eligibleBase(acts[s.scene]) && s.phase.ordinal<Phase.Composed.ordinal) continue
            acts[s.scene]=s.act
            val reason=if(book.failed(s.scene)) "world vetoed; keep committed cover and lyrics" else when(s.phase) {
                Phase.Reserved -> "world reserved for rehearsal"
                Phase.Assets -> "world assets ready; geometry pending"
                Phase.Composed -> "world composition verified"
                Phase.Rendered -> "world meaningfully rendered"
            }
            decisions[s.scene]=StageReview.Decision(s.act,s.act,if(s.phase.ordinal>=Phase.Composed.ordinal) "high" else "medium",reason)
        }
        return StageReview.Report(FanartDirector.Show(acts,base.show.cuts,base.show.portrait),decisions)
    }
}
