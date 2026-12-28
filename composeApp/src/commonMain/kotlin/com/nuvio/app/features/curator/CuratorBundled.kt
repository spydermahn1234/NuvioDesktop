// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import com.nuvio.app.features.curator.CuratorKind.Album
import com.nuvio.app.features.curator.CuratorKind.Film

/**
 * The two issues that come with Nuvio, so that there is something to read with no network, no sign-in and no request. The works are
 * known by name and year only: they are looked up in the profile's own catalogues, and never by an id written down here.
 */
internal object CuratorBundled {
    /** Noon on 28 December 2026, UTC: the same day nearly everywhere. */
    private const val PUBLISHED = 1_798_459_200_000L


    val FILM = CuratorIssue(
        id = "bundled-unreliable-mind", number = 1, createdAtMs = PUBLISHED, source = CuratorSource.Bundled,
        catalogue = listOf(
            CuratorRef("p1", "The Conversation", 1974, Film),
            CuratorRef("p2", "Memento", 2000, Film),
            CuratorRef("p3", "The Machinist", 2004, Film),
            CuratorRef("p4", "Shutter Island", 2010, Film),
            CuratorRef("p5", "Enemy", 2013, Film),
            CuratorRef("p6", "Mulholland Drive", 2001, Film),
        ),
        text = CuratorText(
            title = "The unreliable mind",
            deck = "Six films that make you question who’s telling the story.",
            heading = "Who do you trust?",
            introduction = "A recording. A photograph. A handwritten note. Each film in this issue gives you a piece of evidence, then asks you to decide what it proves.",
            coverKey = "p2",
            picks = listOf(
                CuratorPick("p1", "How much can a single stressed word change?", "Listen to the same sentence each time Harry plays it. A shift in emphasis can turn a mundane remark into a threat."),
                CuratorPick("p2", "You have to trust his notes. He wrote them.", "Leonard keeps facts in photographs and tattoos. Look closely at the gap between what a picture shows and what he writes beneath it."),
                CuratorPick("p3", "What does exhaustion do to a room?", "Notice the washed-out colours of Trevor’s surroundings. How quickly do you start sharing his unease?"),
                CuratorPick("p4", "An island makes a convincing locked room.", "Watch how gates and doorways divide a scene. Who gets to move freely through them?"),
                CuratorPick("p5", "What would you ask your double?", "Watch the way the city repeats itself in rows of windows. The buildings make a strange setting for a man looking for a unique identity."),
                CuratorPick("p6", "Which version of Hollywood are you watching?", "Pay attention to how the camera treats an audition. A change in the distance between two people can make familiar lines feel entirely different."),
            ),
            links = listOf(
                CuratorLink("p1", "p2", "Harry replays a tape. Leonard studies a photograph. Both trust a record more than their own memory."),
                CuratorLink("p3", "p5", "Look at the colours of the two cities. Each turns an ordinary street into a measure of someone’s unease."),
                CuratorLink("p4", "p6", "Both stories begin with a mystery. Notice how quickly the setting shapes the questions you ask."),
            ),
        ),
    )

    val MIXED = CuratorIssue(
        id = "bundled-bristol", number = 2, createdAtMs = PUBLISHED, source = CuratorSource.Bundled,
        catalogue = listOf(
            CuratorRef("p1", "Dummy", 1994, Album, "Portishead"),
            CuratorRef("p2", "Mezzanine", 1998, Album, "Massive Attack"),
            CuratorRef("p3", "The Third Man", 1949, Film),
            CuratorRef("p4", "Maxinquaye", 1995, Album, "Tricky"),
        ),
        text = CuratorText(
            title = "Bristol after midnight",
            deck = "Three Bristol records and a film to watch with the lights down.",
            heading = "What does a city sound like?",
            introduction = "Follow the space between the beats, then take a detour into film noir. The film is here for its shadows and empty streets.",
            coverKey = "p2",
            picks = listOf(
                CuratorPick("p1", "A voice at the front of a very deep room.", "Listen for the distance between Beth Gibbons and the percussion. Even a quiet sound feels enormous when the arrangement gives it room."),
                CuratorPick("p2", "Bass that seems to change the size of the room.", "Follow the lowest sound as the textures build above it. Notice how long a rhythm can hold still while the atmosphere changes."),
                CuratorPick("p3", "A midnight detour through Vienna.", "Look for the pools of light on the wet streets. A footstep in the dark can make an empty space feel crowded."),
                CuratorPick("p4", "Two voices pull you closer.", "Follow the changes in vocal texture. A close whisper can command your attention as easily as the loudest beat."),
            ),
            links = listOf(
                CuratorLink("p1", "p2", "On Dummy, listen to the gaps around the voice. On Mezzanine, listen to what moves into that space."),
                CuratorLink("p2", "p3", "The heavy bass and the long shadows give each work a sense of weight. Try moving from one to the other after dark."),
                CuratorLink("p1", "p4", "Both records reward close listening to the way a voice sits against a beat."),
            ),
        ),
    )

    val ALL = listOf(FILM, MIXED)
}
