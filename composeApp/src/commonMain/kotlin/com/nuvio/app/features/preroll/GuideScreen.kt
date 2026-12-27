package com.nuvio.app.features.preroll
// FORK (Spyder): fork:film-guide, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.premiere.StoryActions
import com.nuvio.app.features.premiere.StoryRules
import com.nuvio.app.features.premiere.StoryText
import com.nuvio.app.features.premiere.StoryWords
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.guide_another_reading
import nuvio.composeapp.generated.resources.guide_back_to_credits
import nuvio.composeapp.generated.resources.guide_back_to_reading
import nuvio.composeapp.generated.resources.guide_count
import nuvio.composeapp.generated.resources.guide_done
import nuvio.composeapp.generated.resources.guide_ending_explained
import nuvio.composeapp.generated.resources.guide_explore_ending
import nuvio.composeapp.generated.resources.guide_hide_cue
import nuvio.composeapp.generated.resources.guide_look_for
import nuvio.composeapp.generated.resources.guide_next_detail
import nuvio.composeapp.generated.resources.guide_notebook
import nuvio.composeapp.generated.resources.guide_one_interpretation
import nuvio.composeapp.generated.resources.guide_replay_shot
import nuvio.composeapp.generated.resources.guide_rewatch_ending
import nuvio.composeapp.generated.resources.guide_show_clue
import nuvio.composeapp.generated.resources.guide_topic_camera
import nuvio.composeapp.generated.resources.guide_topic_design
import nuvio.composeapp.generated.resources.guide_topic_editing
import nuvio.composeapp.generated.resources.guide_topic_effects
import nuvio.composeapp.generated.resources.guide_topic_performance
import nuvio.composeapp.generated.resources.guide_topic_sound
import nuvio.composeapp.generated.resources.guide_what_next
import org.jetbrains.compose.resources.stringResource

/** The film plays on in the corner at the right, over this screen: nothing of a page goes further than this. */
internal const val GUIDE_WIDTH = 1_060

/** The words of an open page. They are drawn again when the page changes; the line at the foot is not ([GuideActions]). */
@Composable
internal fun GuideWords(view: GuideView, guide: FilmGuide) {
    when (view.page) {
        GuidePage.Ending -> GuideViewRules.reading(view, guide)?.let { reading ->
            val together = GuideViewRules.fitsTogether(reading)
            val count = guide.readings.size
            StoryWords(
                small = stringResource(Res.string.guide_ending_explained),
                facts = listOfNotNull(
                    stringResource(Res.string.guide_one_interpretation),
                    if (count > 1) stringResource(Res.string.guide_count, guide.readings.indexOf(reading) + 1, count) else null,
                ),
                heading = reading.heading,
                width = GUIDE_WIDTH,
            ) {
                val length = if (together) reading.claim.length + reading.evidence.length else maxOf(reading.claim.length, reading.evidence.length)
                val size = StoryRules.textSize(length, GUIDE_WIDTH)
                if (together || !view.open) StoryText(reading.claim, size)
                if (together || view.open) StoryText(reading.evidence, size, Modifier.padding(top = if (together) 18.dp else 0.dp))
            }
        }
        GuidePage.Notebook -> GuideViewRules.detail(view, guide)?.let { detail ->
            StoryWords(
                small = stringResource(Res.string.guide_notebook),
                facts = listOf(stringResource(Res.string.guide_count, guide.craft.indexOf(detail) + 1, guide.craft.size), topicName(detail.topic)),
                heading = detail.heading,
                width = GUIDE_WIDTH,
            ) {
                val size = StoryRules.textSize(detail.observation.length + detail.effect.length, GUIDE_WIDTH)
                val cue = detail.cue
                if (view.open && cue != null) {
                    FanartText(stringResource(Res.string.guide_look_for), 34, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                    StoryText(cue, StoryRules.textSize(cue.length, GUIDE_WIDTH))
                } else {
                    StoryText(detail.observation, size, maxLines = 3)
                    // What it does to who watches is a reading too, and says so.
                    Row(Modifier.padding(top = 22.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                        FanartText(stringResource(Res.string.guide_one_interpretation), 34, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                    }
                    StoryText(detail.effect, size, maxLines = 3)
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.GuideActions(view: GuideView, context: GuideContext) {
    val actions = GuideViewRules.actions(view, context)
    val focus = GuideViewRules.focus(view, actions)
    StoryActions(
        words = actions.map { actionName(it) },
        focus = actions.indexOf(focus),
        onWord = { PostShowController.act(actions[it]) },
        width = GUIDE_WIDTH,
        modifier = Modifier.offset(60.dp, GUIDE_ACTIONS_TOP.dp),
    )
}

/** A card's own words, under it: Down goes to them. */
@Composable
internal fun BoxScope.GuideDoors(doors: List<GuideDoor>, focus: Int?) {
    StoryActions(
        words = doors.map { stringResource(if (it is GuideDoor.Ending) Res.string.guide_explore_ending else Res.string.guide_notebook) },
        focus = focus,
        onWord = { PostShowController.open(doors[it]) },
        width = GUIDE_WIDTH,
        modifier = Modifier.offset(60.dp, GUIDE_ACTIONS_TOP.dp),
        most = 50,
        lead = "↓",
    )
}

/** Over the skip prompt's line, whether there is one or not. */
private const val GUIDE_ACTIONS_TOP = 848

@Composable
private fun topicName(topic: CraftTopic): String = stringResource(
    when (topic) {
        CraftTopic.Camera -> Res.string.guide_topic_camera
        CraftTopic.Sound -> Res.string.guide_topic_sound
        CraftTopic.Editing -> Res.string.guide_topic_editing
        CraftTopic.Design -> Res.string.guide_topic_design
        CraftTopic.Effects -> Res.string.guide_topic_effects
        CraftTopic.Performance -> Res.string.guide_topic_performance
    },
)

@Composable
private fun actionName(action: GuideAction): String = stringResource(
    when (action) {
        GuideAction.AnotherReading -> Res.string.guide_another_reading
        GuideAction.ShowClue -> Res.string.guide_show_clue
        GuideAction.BackToReading -> Res.string.guide_back_to_reading
        GuideAction.ReplayShot -> Res.string.guide_replay_shot
        GuideAction.LookFor -> Res.string.guide_look_for
        GuideAction.HideCue -> Res.string.guide_hide_cue
        GuideAction.Sound -> Res.string.guide_topic_sound
        GuideAction.NextDetail -> Res.string.guide_next_detail
        GuideAction.Notebook -> Res.string.guide_notebook
        GuideAction.RewatchEnding -> Res.string.guide_rewatch_ending
        GuideAction.BackToCredits -> Res.string.guide_back_to_credits
        GuideAction.WhatNext -> Res.string.guide_what_next
        GuideAction.Done -> Res.string.guide_done
    },
)
