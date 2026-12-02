package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.graphics.Color
import com.nuvio.app.features.home.shelves.ShelfArtLightsRules
import com.nuvio.app.features.home.shelves.ShelfBulbColour
import com.nuvio.app.features.iptv.IptvSportPictures
import com.nuvio.app.features.iptv.IptvSportTitle
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.isFavouriteTeam
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

/*
 * fork:goal-lights - a team's two flash colours: ESPN's team colours, else its badge's colour, else white.
 */

internal object GoalLightColours {
    val WHITE = ShelfBulbColour(255, 255, 255)
    val WARM_WHITE = ShelfBulbColour(255, 180, 107, kelvin = ShelfArtLightsRules.WARM_WHITE_K)

    /** Below this on every channel a colour is black, which a bulb cannot show. */
    const val MIN_CHANNEL = 40

    /** ESPN's "da291c" (a leading '#' is fine); null when blank, not 6-digit hex, or near black. */
    fun fromHex(hex: String?): ShelfBulbColour? {
        val text = hex?.trim()?.removePrefix("#") ?: return null
        if (text.length != 6 || text.any { it.digitToIntOrNull(16) == null }) return null
        val value = text.toInt(16)
        val colour = ShelfBulbColour((value shr 16) and 0xFF, (value shr 8) and 0xFF, value and 0xFF)
        return colour.takeIf { maxOf(it.r, it.g, it.b) >= MIN_CHANNEL }
    }

    /**
     * The flash's two colours: first the feed's colour, else the badge's, else white; second the alternate colour
     * when it differs from the first, else white (warm white when the first is already white).
     */
    fun pair(primary: ShelfBulbColour?, alt: ShelfBulbColour?, badge: ShelfBulbColour?): Pair<ShelfBulbColour, ShelfBulbColour> {
        val first = primary ?: badge ?: WHITE
        val second = alt?.takeUnless { ShelfArtLightsRules.close(it, first) }
            ?: if (ShelfArtLightsRules.close(first, WHITE)) WARM_WHITE else WHITE
        return first to second
    }
}

internal object GoalTeamColours {
    /** Decodes a badge and returns its accent colour; set by the desktop. Null until then (white is used). */
    @Volatile
    var badgeSampler: (suspend (url: String) -> Color?)? = null

    private val cache = ConcurrentHashMap<String, Pair<ShelfBulbColour, ShelfBulbColour>>()

    /** [team]'s two colours for [match]: the feed's, else the stored favourite's, else the badge's, else white. */
    suspend fun of(team: LiveTeam, match: LiveMatch, favourites: List<LiveTeam>): Pair<ShelfBulbColour, ShelfBulbColour> {
        val key = "${team.sport}|${team.id}"
        cache[key]?.let { return it }
        val favourite = favourites.firstOrNull { isFavouriteTeam(team, listOf(it)) }
        val primary = GoalLightColours.fromHex(team.color) ?: GoalLightColours.fromHex(favourite?.color)
        val alt = if (GoalLightColours.fromHex(team.color) != null) {
            GoalLightColours.fromHex(team.altColor)
        } else {
            GoalLightColours.fromHex(favourite?.altColor)
        }
        if (primary != null) return GoalLightColours.pair(primary, alt, null).also { cache[key] = it }
        val sampler = badgeSampler ?: return GoalLightColours.pair(null, alt, null)
        val badge = try {
            val info = IptvSportTitle.ofMatch(match)
            IptvSportPictures.picture(team.name, info.sport, person = false, women = info.women)
                ?.let { url -> sampler(url) }
                ?.let(ShelfArtLightsRules::bulbColour)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            null
        }
        // A badge that could not be found or read is white for the rest of the session, not asked again.
        return GoalLightColours.pair(null, alt, badge).also { cache[key] = it }
    }
}
