/*
 * DEV ONLY - NOT FOR END USERS. Part of Nuvio Remote's Forge tab (it was Checks), Nick's own tool for the Spyder Forge
 * and this fork's TESTING.md. Do not merge or cherry-pick it into UmbraProjects/NuvioDesktop or any release for other
 * people (see CLAUDE.md).
 */
package com.spydermahn.nuvioremote

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Forge (Nov 28): what the Spyder Forge (Nick's crew of Claude agents) last did, read from the Brain bridge on
 * Spyder-s-Brain: `forge-report.json` (the last run: a headline and one line per mission) and `forge-state.json` (the
 * feature plans it is working through). This file is the plain rules (no Android), tested by ForgeTest; ForgeStore.kt
 * fetches and reads the files.
 */

/** One mission of a run, as forge-report.json has it. [outcome] is shipped, progress, reverted, needs_you or nothing. */
data class ForgeMission(
    val id: String,
    val repo: String,
    val title: String,
    val outcome: String,
    val why: String,
    val commit: String = "",
    val url: String = "",
)

data class ForgeReport(val run: String, val finished: String, val headline: String, val missions: List<ForgeMission>)

/** A feature the Forge is building in phases, from forge-state.json's plans. [done] of [total] phases are shipped. */
data class ForgePlan(val title: String, val repo: String, val status: String, val done: Int, val total: Int)

enum class ForgeTone { Good, Busy, Bad, Quiet }

object Forge {
    const val NEEDS_YOU = "needs_you"

    /** What needs Nick first (needs you, then reverted), then what shipped, what moved on, and what was fine. */
    fun ordered(missions: List<ForgeMission>): List<ForgeMission> =
        missions.withIndex().sortedWith(compareBy({ rank(it.value.outcome) }, { it.index })).map { it.value }

    private fun rank(outcome: String) = when (outcome) {
        NEEDS_YOU -> 0
        "reverted" -> 1
        "shipped" -> 2
        "progress" -> 3
        else -> 4
    }

    /** The missions Nick has to act on. */
    fun needsYou(missions: List<ForgeMission>): List<ForgeMission> = missions.filter { it.outcome == NEEDS_YOU || it.outcome == "reverted" }

    fun label(outcome: String): String = when (outcome) {
        "shipped" -> "Shipped"
        "progress" -> "In progress"
        "reverted" -> "Reverted"
        NEEDS_YOU -> "Needs you"
        "nothing" -> "Nothing to do"
        else -> outcome.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    fun tone(outcome: String): ForgeTone = when (outcome) {
        "shipped" -> ForgeTone.Good
        "progress" -> ForgeTone.Busy
        "reverted", NEEDS_YOU -> ForgeTone.Bad
        else -> ForgeTone.Quiet
    }

    /** "NuvioDesktop" from "spydermahn1234/NuvioDesktop". */
    fun repoName(repo: String): String = repo.substringAfterLast('/')

    /** Plans still being worked on or waiting for Nick; finished and stopped ones are left out. */
    fun activePlans(plans: List<ForgePlan>): List<ForgePlan> = plans.filter { it.status == "planned" || it.status == NEEDS_YOU }

    /** "Phase 4 of 5 shipped", "Waiting for you", "Not started". */
    fun planLine(plan: ForgePlan): String = when {
        plan.status == NEEDS_YOU -> "Waiting for you"
        plan.done == 0 -> "Not started · ${plan.total} phases"
        else -> "Phase ${plan.done} of ${plan.total} shipped"
    }

    /** When the run finished, for the header: "today 20:28", "yesterday 08:10", "Nov 26 21:05"; blank if unreadable. */
    fun finishedLine(finished: String, now: Instant, zone: ZoneId): String {
        val at = runCatching { Instant.parse(finished) }.getOrNull() ?: return ""
        val local = at.atZone(zone)
        val today = now.atZone(zone).toLocalDate()
        val time = local.format(DateTimeFormatter.ofPattern("HH:mm", Locale.UK))
        return when (local.toLocalDate()) {
            today -> "today $time"
            today.minusDays(1) -> "yesterday $time"
            else -> local.format(DateTimeFormatter.ofPattern("MMM d", Locale.UK)) + " $time"
        }
    }
}
