package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.graphics.Color
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.home.extractHeroAccentColor
import com.nuvio.app.features.home.extractHeroPaletteColors
import com.nuvio.app.features.home.shelves.ShelfAccentRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * fork:goal-lights - loads and keeps the settings (store `nuvio_goal_lights`, key `settings`), gives the team colours a
 * badge sampler (a small Coil decode), then starts the engine. Started in Main.kt. Off by default: nothing is sent.
 */
object GoalLightsDesktop {
    private val badgeSampler: suspend (String) -> Color? = { url ->
        withContext(Dispatchers.Default) {
            val context = PlatformContext.INSTANCE
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(url).size(ShelfAccentRules.SAMPLE_PX, ShelfAccentRules.SAMPLE_PX).build(),
            )
            val image = (result as? SuccessResult)?.image ?: return@withContext null
            extractHeroAccentColor(image) ?: extractHeroPaletteColors(image, 1).firstOrNull()
        }
    }

    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_goal_lights")
            GoalLightSettingsRepository.load(store.getString("settings"))
            GoalLightSettingsRepository.persist = { store.putString("settings", it) }
            GoalTeamColours.badgeSampler = badgeSampler
            GoalLights.start()
        }, "goal-lights-settings").apply { isDaemon = true }.start()
    }
}
