// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import com.nuvio.app.features.iptv.IptvWallProgramme
import kotlinx.serialization.Serializable

/*
 * fork:smart-guide - the Intelligent EPG: Pick for me as a few pages that say why. Everything is worked out here from the guide that is
 * loaded; nothing is tuned, asked for or remembered until the viewer says so.
 */

/**
 * One programme at one time on one channel. [programme] is what the rest of Live TV knows it by; the rules never read it, so a test can
 * leave it out.
 */
internal data class Airing(
    val title: String,
    val channelKey: String,
    val channel: String,
    val startMs: Long,
    val endMs: Long,
    /** A documentary, a film, sport; null when nobody says. */
    val kind: EpgKind? = null,
    val desc: String? = null,
    val episode: String? = null,
    /**
     * The same thing at another time has the same one: a film by its name and year, a series by its name and episode. Null: it cannot be
     * told, and then nothing is said about repeats or the watchlist.
     */
    val contentId: String? = null,
    /** The interests it is about, by their ids. */
    val topics: Set<String> = emptySet(),
    val favourite: Boolean = false,
    val usual: Boolean = false,
    /** A series or a team that is followed, exactly. */
    val followed: Boolean = false,
    /** The provider says that it is the first showing, or live. */
    val fresh: Boolean = false,
    /** Its channel has a recording of it that can be asked for now; checked again before it is. */
    val replay: Boolean = false,
    /** Days the provider says that it keeps. */
    val keptDays: Int = 0,
    val programme: IptvWallProgramme? = null,
) {
    /** This showing and no other: another time or another channel is another key. */
    val key: String get() = "$channelKey@$startMs"
    /** Its title as it is compared. */
    val name: String by lazy(LazyThreadSafetyMode.NONE) { EpgRules.name(title) }
    val minutes: Int get() = ((endMs - startMs) / MIN).toInt()
    /** From its start up to, and not including, its end. */
    fun on(now: Long): Boolean = now in startMs until endMs
}

internal enum class EpgKind(val label: String) { Film("Film"), Documentary("Documentary"), Sport("Sport"), News("News"), Kids("Children") }

/** Which channels count. */
@Serializable
enum class EpgScope(val label: String) { First("Favourites first"), Only("Favourites only"), Every("Every channel") }

/** What the viewer chose, for one playlist of one profile. Nothing is chosen at first. */
@Serializable
data class EpgPrefs(
    val interests: Set<String> = emptySet(),
    val scope: EpgScope = EpgScope.First,
    val hideScores: Boolean = false,
    val notes: Boolean = false,
    /** The most minutes between two programmes of My channel. */
    val gap: Int = 10,
)

/** A showing in a saved line-up. [ours]: its reminder was made by the line-up, so the line-up may take it away. */
@Serializable
data class EpgSlot(
    val channelKey: String, val channel: String, val title: String, val startMs: Long, val endMs: Long,
    val contentId: String? = null, val episode: String? = null, val ours: Boolean = false,
) {
    val key: String get() = "$channelKey@$startMs"
}

@Serializable
data class EpgPlan(val id: Long, val untilMs: Long, val gap: Int, val slots: List<EpgSlot>)

internal const val MIN = 60_000L

/** Something to be interested in, and the words that say that a programme is about it. */
internal enum class EpgTopic(val id: String, val label: String, words: String) {
    Space("space", "Space", "space|astronomy|astronauts?|nasa|planets?|cosmos|galax(y|ies)|telescopes?|moon landing|solar system|universe|orbit"),
    Music("music", "Music", "music|concerts?|glastonbury|top of the pops|orchestra|album|singers?|songwriters?|dj|hip hop|jazz|opera|rock band"),
    Sport("sport", "Sport", "sports?|football|rugby|cricket|tennis|golf|boxing|formula 1|cycling|athletics|darts|snooker"),
    Nature("nature", "Nature", "nature|wildlife|animals?|attenborough|planet earth|birds?|forests?|safari|countryside"),
    Sea("sea", "Deep-sea exploration", "deep[- ]sea|oceans?|underwater|divers?|submarines?|shipwrecks?|marine|coral|reef"),
    History("history", "History", "history|historian|ancient|medieval|world war|tudors?|victorian|romans?|archaeolog(y|ist|ists|ical)"),
    Science("science", "Science", "science|scientists?|physics|chemistry|biology|laboratory|experiments?|medicine"),
    Engineering("engineering", "Engineering", "engineering|engineers?|machines?|engines?|bridges?|railways?|trains?|aircraft|megastructures?|factory"),
    Food("food", "Food", "food|cook(s|ing|ery)?|chefs?|bake|baking|bakers?|kitchen|recipes?|restaurants?|masterchef"),
    Travel("travel", "Travel", "travel(s|ling|ler)?|journeys?|islands?|expedition|holidays?|voyage"),
    Homes("homes", "Homes and gardens", "homes?|houses?|property|gardens?|gardening|gardeners|antiques?|auction|architecture"),
    Crime("crime", "Crime and mystery", "crime|detectives?|murders?|police|mystery|investigat(es|ion|ions|or|ors)"),
    Comedy("comedy", "Comedy", "comedy|comedian|sitcom|stand[- ]up|funny|panel show"),
    Art("art", "Art and design", "art|artists?|paint(ing|ings|er|ers)|galler(y|ies)|museums?|design|sculpture|photograph(y|er|ers)"),
    ;

    private val match = Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE)

    fun isAbout(text: String): Boolean = match.containsMatchIn(text)

    companion object {
        fun of(text: String): Set<String> = entries.mapNotNullTo(HashSet()) { t -> t.id.takeIf { t.isAbout(text) } }
        fun label(id: String): String = entries.firstOrNull { it.id == id }?.label ?: id
    }
}
