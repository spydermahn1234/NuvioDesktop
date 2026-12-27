package com.nuvio.app.features.preroll
// FORK (Spyder): fork:film-guide, not in UmbraProjects. See CLAUDE.md.

enum class GuidePage { Ending, Notebook }

/** What the words at the foot of a guide page do. The order is the order on the screen. */
enum class GuideAction { AnotherReading, ShowClue, BackToReading, ReplayShot, LookFor, HideCue, Sound, NextDetail, Notebook, RewatchEnding, BackToCredits, WhatNext, Done }

/** What the page is drawn from besides itself; none of it is kept in the page. */
data class GuideContext(
    val guide: FilmGuide,
    /** The credits are over: the film has nothing more to show. */
    val ended: Boolean = false,
    /** Something follows the film by itself (Premiere's What next). */
    val whatNext: Boolean = false,
    /** Whether the shown entry has a clip that may be played. */
    val replay: (itemId: String) -> Boolean = { false },
)

/** An open page of the guide. The card it was opened from stays as it was under it ([PostShowView.stage] and its cursor). */
data class GuideView(
    val page: GuidePage,
    val itemId: String,
    /** Null: the first word there is. */
    val focus: GuideAction? = null,
    /** The clue of a long reading, or the cue of a detail, is shown. */
    val open: Boolean = false,
    val previewing: Boolean = false,
    /** The page this one was opened from. */
    val parent: GuideView? = null,
)

sealed interface GuideStep {
    data class Stay(val view: GuideView) : GuideStep

    /** One place up: the page before, or the card. */
    data object Up : GuideStep

    /** Away from the cards altogether; the player goes on as it does after them. */
    data object Leave : GuideStep
    data class Replay(val itemId: String) : GuideStep
    data object StopReplay : GuideStep
}

internal object GuideViewRules {
    /** As much as the claim and what it rests on may be together to stand on one page (four short lines). */
    const val TOGETHER = 190

    fun reading(view: GuideView, guide: FilmGuide): FilmReading? = guide.readings.firstOrNull { it.id == view.itemId } ?: guide.readings.firstOrNull()
    fun detail(view: GuideView, guide: FilmGuide): FilmCraft? = guide.craft.firstOrNull { it.id == view.itemId } ?: guide.craft.firstOrNull()

    fun fitsTogether(reading: FilmReading): Boolean = reading.claim.length + reading.evidence.length <= TOGETHER

    /** The next observation of a sound, going round; null when there is no other. */
    fun nextSound(detail: FilmCraft, guide: FilmGuide): FilmCraft? {
        val at = guide.craft.indexOf(detail)
        return (guide.craft.drop(at + 1) + guide.craft.take(at.coerceAtLeast(0))).firstOrNull { it.topic == CraftTopic.Sound }
    }

    /** Never empty: every page has a way out among its words. */
    fun actions(view: GuideView, context: GuideContext): List<GuideAction> = buildList {
        val guide = context.guide
        when (view.page) {
            GuidePage.Ending -> {
                val reading = reading(view, guide)
                if (guide.readings.size > 1) add(GuideAction.AnotherReading)
                if (reading != null && !fitsTogether(reading)) add(if (view.open) GuideAction.BackToReading else GuideAction.ShowClue)
                if (guide.craft.isNotEmpty()) add(GuideAction.Notebook)
                if (reading != null && context.replay(reading.id)) add(GuideAction.RewatchEnding)
                add(if (!context.ended) GuideAction.BackToCredits else if (context.whatNext) GuideAction.WhatNext else GuideAction.Done)
            }
            GuidePage.Notebook -> {
                val detail = detail(view, guide)
                if (detail != null) {
                    if (context.replay(detail.id)) add(GuideAction.ReplayShot)
                    else if (detail.cue != null) add(if (view.open) GuideAction.HideCue else GuideAction.LookFor)
                    if (nextSound(detail, guide) != null) add(GuideAction.Sound)
                }
                add(if (detail != null && detail != guide.craft.last()) GuideAction.NextDetail else GuideAction.Done)
            }
        }
    }

    /** The word in focus: the one that was, while it is still there. */
    fun focus(view: GuideView, actions: List<GuideAction>): GuideAction = view.focus?.takeIf { it in actions } ?: twin(view.focus)?.takeIf { it in actions } ?: actions.first()

    /** The two names of one place in the line. */
    private fun twin(action: GuideAction?): GuideAction? = when (action) {
        GuideAction.ShowClue -> GuideAction.BackToReading
        GuideAction.BackToReading -> GuideAction.ShowClue
        GuideAction.LookFor -> GuideAction.HideCue
        GuideAction.HideCue -> GuideAction.LookFor
        GuideAction.NextDetail -> GuideAction.Done
        GuideAction.BackToCredits -> GuideAction.Done
        else -> null
    }

    fun press(view: GuideView, key: PostShowKey, context: GuideContext): GuideStep {
        if (view.previewing) return if (key == PostShowKey.Back) GuideStep.StopReplay else GuideStep.Stay(view)
        val actions = actions(view, context)
        val focus = focus(view, actions)
        return when (key) {
            PostShowKey.Back -> GuideStep.Up
            PostShowKey.Left, PostShowKey.Right -> {
                val to = actions.indexOf(focus) + if (key == PostShowKey.Left) -1 else 1
                GuideStep.Stay(view.copy(focus = actions[to.coerceIn(actions.indices)]))
            }
            PostShowKey.Select -> act(view.copy(focus = focus), focus, context)
            // The numbers answer questions, and there is none here; there is one line, so up and down have nowhere to go.
            else -> GuideStep.Stay(view.copy(focus = focus))
        }
    }

    fun act(view: GuideView, action: GuideAction, context: GuideContext): GuideStep {
        val guide = context.guide
        if (action !in actions(view, context)) return GuideStep.Stay(view)
        return when (action) {
            GuideAction.AnotherReading -> {
                val at = guide.readings.indexOf(reading(view, guide))
                GuideStep.Stay(view.copy(itemId = guide.readings[(at + 1) % guide.readings.size].id, focus = action, open = false))
            }
            GuideAction.ShowClue, GuideAction.LookFor -> GuideStep.Stay(view.copy(open = true, focus = twin(action)))
            GuideAction.BackToReading, GuideAction.HideCue -> GuideStep.Stay(view.copy(open = false, focus = twin(action)))
            GuideAction.Notebook -> GuideStep.Stay(GuideView(GuidePage.Notebook, guide.craft.first().id, parent = view.copy(focus = action)))
            GuideAction.Sound -> detail(view, guide)?.let { nextSound(it, guide) }.let { GuideStep.Stay(if (it == null) view else view.copy(itemId = it.id, focus = action, open = false)) }
            GuideAction.NextDetail -> {
                val at = guide.craft.indexOf(detail(view, guide))
                GuideStep.Stay(view.copy(itemId = guide.craft[(at + 1).coerceAtMost(guide.craft.lastIndex)].id, focus = action, open = false))
            }
            GuideAction.ReplayShot, GuideAction.RewatchEnding -> GuideStep.Replay(view.itemId)
            GuideAction.BackToCredits, GuideAction.WhatNext -> GuideStep.Leave
            // In the notebook it is the way back to where it was opened; after the film a reading ends the cards.
            GuideAction.Done -> if (view.page == GuidePage.Notebook) GuideStep.Up else GuideStep.Leave
        }
    }
}
