package com.nuvio.app.features.preroll

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:premiere-trivia - with somebody signed in, what every Play and every page calls asks the plan for nothing. */
class PremiereTriviaPlayTest {
    private val store = DesktopStorage.store("nuvio_chatgpt_plan")
    private val email = "email" + ProfileScopedKey.of("")

    @BeforeTest
    fun signedIn() {
        store.putString(email, "nobody@example.com")
        DiscoverAiSettingsRepository.onChatGptAccountChanged()
        DiscoverAiSettingsRepository.setProvider(DiscoverAiProvider.ChatGpt)
        DiscoverAiSettingsRepository.setConsentGiven(true)
        DiscoverAiSettingsRepository.setTriviaEnabled(true)
    }

    @AfterTest
    fun signedOut() {
        store.putString(email, null)
        DiscoverAiSettingsRepository.onChatGptAccountChanged()
        DiscoverAiSettingsRepository.setProvider(DiscoverAiProvider.OpenAiCompat)
        DiscoverAiSettingsRepository.setConsentGiven(false)
        DiscoverAiSettingsRepository.setTriviaEnabled(false)
    }

    @Test
    fun playPagesAndTheSourcesAskNothing() = runBlocking {
        assertTrue(DiscoverAiSettingsRepository.snapshot().isTriviaReady, "this would prove nothing")
        val film = MetaDetails(id = "tt0107290", type = "movie", name = "Jurassic Park", releaseInfo = "1993")
        // Not a sign-in or network error: it is not even tried.
        assertEquals(TriviaUnavailable.NotEnabled, (TriviaRepository.trivia(film).exceptionOrNull() as? TriviaUnavailableException)?.reason)
        assertEquals(TriviaUnavailable.NotEnabled, (TriviaRepository.trivia(film, forceRefresh = true).exceptionOrNull() as? TriviaUnavailableException)?.reason)
        assertNull(TriviaRepository.peek(film))
        TriviaRepository.prefetch(film)
        TriviaRepository.prefetchFor("movie", film.id)
        delay(200)
        assertEquals(PremiereCounts(), TriviaRepository.premiere.counts)
    }
}
