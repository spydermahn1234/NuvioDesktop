// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.home.shelves.shelfLiveClock

/**
 * fork:fanart-look - what Live TV's pages in the look can do with a channel and a programme: the same words and the same
 * results on a channel's page and in Pick for me. Made again whenever [settings] change.
 */
internal class FanartTvDeeds(
    private val playlist: IptvPlaylist,
    private val content: IptvPlaylistContent,
    private val settings: IptvSettings,
    private val alternates: Map<Int, List<IptvChannel>>,
    private val guide: (IptvMergedChannel) -> List<IptvEpgEntry>,
) {
    fun say(text: String) = NuvioToastController.show(message = text, durationMillis = 3_000L)
    fun nameOf(ch: IptvMergedChannel) = FanartTvRules.cleanName(ch.primary.name, ch.primary.num)

    fun watch(ch: IptvMergedChannel, list: List<IptvMergedChannel>) {
        val at = System.currentTimeMillis()
        // fork:live-tv-brakes - a programme picked here gets the end card.
        guide(ch).firstOrNull { it.startMs <= at && it.endMs > at }?.let { IptvBrakeEngine.chose(it.title, it.endMs) }
        IptvPlaybackRequests.play(playlist, ch.primary, zapList = list.map { it.primary }, alternates = alternates)
    }

    fun fromTheStart(ch: IptvMergedChannel, entry: IptvEpgEntry, list: List<IptvMergedChannel>) {
        if (!IptvPlaybackRequests.playCatchup(playlist, ch, entry, list.map { it.primary }, alternates = alternates, resume = false)) watch(ch, list)
    }

    fun remind(ch: IptvMergedChannel, entry: IptvEpgEntry, switch: Boolean, quiet: Boolean = false) {
        IptvRepository.addReminder(
            IptvReminder(
                playlistId = playlist.id, channelKey = ch.primary.key, channelName = nameOf(ch),
                title = entry.title, startMs = entry.startMs, endMs = entry.endMs, autoSwitch = switch,
            ),
        )
        if (!quiet) say(if (switch) "Nuvio changes to ${nameOf(ch)} at ${shelfLiveClock(entry.startMs)}" else "Reminder set for ${entry.title}")
    }

    fun follow(title: String) {
        IptvRepository.follow(title)
        say("Following $title")
    }

    /** Everything a programme's page offers, the likeliest first. [target]: where the add-ons have it. */
    fun of(ch: IptvMergedChannel, entry: IptvEpgEntry?, on: Boolean, target: IptvOnDemandTarget?, list: List<IptvMergedChannel>): List<FanartTvAction> = buildList {
        val at = System.currentTimeMillis()
        if (on) add(FanartTvAction("Watch") { watch(ch, list) })
        if (entry != null && on) when {
            IptvCatchup.available(playlist, ch, entry, at) -> add(FanartTvAction("From the start") { fromTheStart(ch, entry, list) })
            target != null -> add(FanartTvAction(if (target.playable) "From the start" else "Episodes") { IptvOnDemand.play(target) })
        }
        if (entry != null && !on && entry.endMs <= at) {
            add(FanartTvAction("Play from the start") { fromTheStart(ch, entry, list) })
        } else if (entry != null && !on && entry.startMs > at) {
            val set = IptvReminderRules.find(settings.reminders, playlist.id, ch, entry.startMs)
            if (set != null) {
                add(FanartTvAction("Cancel the reminder") { IptvRepository.removeReminder(set.id); say("Reminder cancelled") })
            } else {
                add(FanartTvAction("Change to it at ${shelfLiveClock(entry.startMs)}") { remind(ch, entry, switch = true) })
                add(FanartTvAction("Remind me") { remind(ch, entry, switch = false) })
            }
            add(FanartTvAction("Watch the channel now") { watch(ch, list) })
        }
        if (entry != null) {
            val follows = IptvDecide.followsOf(settings.follows, entry.title)
            if (follows.isEmpty()) add(FanartTvAction("Follow") { follow(IptvProgrammeMenu.followName(entry.title)) })
            else add(FanartTvAction("Stop following") { follows.forEach(IptvRepository::unfollow); say("No longer following ${follows.first()}") })
        }
        val starred = ch.sources.any { IptvRepository.channelRef(playlist.id, it.key) in settings.favourites }
        add(FanartTvAction(if (starred) "Remove from favourites" else "Add to favourites") {
            IptvRepository.toggleFavourite(playlist.id, ch)
            say(if (starred) "${nameOf(ch)} is no longer a favourite" else "${nameOf(ch)} is a favourite")
        })
        addAll(channel(ch))
    }

    /** Your 40 and hiding, as the old channel menu had them. */
    private fun channel(ch: IptvMergedChannel): List<FanartTvAction> {
        val lineup = settings.lineup[playlist.id].orEmpty()
        val shown = IptvLineupAction.forChannel(IptvLineupRules.position(lineup, ch), lineup.size).filter { it != IptvLineupAction.Never } + IptvLineupAction.HIDING
        // Without a list of one's own there is nothing to move or add to.
        return shown.filter { lineup.isNotEmpty() || it in IptvLineupAction.HIDING }.map { does ->
            FanartTvAction(
                when (does) {
                    IptvLineupAction.MoveUp -> "Move it up in Your 40"
                    IptvLineupAction.MoveDown -> "Move it down in Your 40"
                    else -> does.label
                },
            ) {
                when (does) {
                    IptvLineupAction.MoveUp -> IptvRepository.setLineup(playlist.id, IptvLineupRules.move(lineup, ch, -1))
                    IptvLineupAction.MoveDown -> IptvRepository.setLineup(playlist.id, IptvLineupRules.move(lineup, ch, 1))
                    IptvLineupAction.Add -> IptvLineupRules.add(lineup, ch)?.let { IptvRepository.setLineup(playlist.id, it); say("${nameOf(ch)} is in Your 40") }
                    IptvLineupAction.Remove -> { IptvRepository.setLineup(playlist.id, IptvLineupRules.remove(lineup, ch)); say("${nameOf(ch)} is out of Your 40") }
                    IptvLineupAction.Never -> Unit
                    IptvLineupAction.HideChannel -> { IptvRepository.hideChannel(playlist.id, ch); say("${nameOf(ch)} is hidden. Settings, Live TV shows it again") }
                    IptvLineupAction.HideGroup -> ch.primary.categoryId.let { id ->
                        val name = content.categoryNames[id] ?: id
                        IptvRepository.hideGroup(playlist.id, id, name)
                        say("${FanartTvRules.cleanGroup(name)} is hidden. Settings, Live TV shows it again")
                    }
                }
            }
        }
    }
}
