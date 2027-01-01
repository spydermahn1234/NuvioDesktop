// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene

/*
 * fork:word-signs - a word that names a thing brings a picture of it: a heart with "love", a moon with "midnight" (Nick, Dec 28 2026). The plain
 * words are known here, with no AI at all; the AI that reads the song once anyway can add signs for words that only mean one. Pure: which sign, on
 * which word of which line. FanartSigns.kt draws them.
 */

/** How a sign moves once it is there. */
internal enum class SignWay { Beat, Rise, Fall, Twinkle, Turn, Swing, Cross, Flash, Bob }

/** A sign, how it moves and the words that call it. Its shape is in FanartSigns.kt, under the same name. */
internal enum class Sign(val way: SignWay, words: String) {
    Heart(SignWay.Beat, "love loves loved lover lovers loving heart hearts darling valentine adore"),
    BrokenHeart(SignWay.Fall, "heartbreak heartbroken heartbreaker heartache"),
    Kiss(SignWay.Beat, "kiss kisses kissed kissing lips"),
    Star(SignWay.Twinkle, "star stars starlight stardust starry wish galaxy universe superstar"),
    Moon(SignWay.Swing, "moon moonlight midnight night nights tonight lullaby"),
    Sun(SignWay.Turn, "sun sunshine sunlight sunrise sunset summer morning daylight dawn"),
    Rain(SignWay.Fall, "rain rains raining rainy storm storms cloud clouds"),
    Tear(SignWay.Fall, "tear tears cry cries crying cried weep weeping"),
    Snow(SignWay.Fall, "snow snowing snowflake winter ice frozen freeze freezing cold christmas"),
    Flame(SignWay.Rise, "fire flame flames burn burning burns inferno hell"),
    Bolt(SignWay.Flash, "lightning thunder electric electricity power shock"),
    Flower(SignWay.Turn, "flower flowers rose roses bloom blossom daisy garden petals"),
    Leaf(SignWay.Fall, "leaf leaves autumn september october november"),
    Tree(SignWay.Swing, "tree trees forest woods"),
    Eye(SignWay.Beat, "eye eyes see watching vision"),
    Crown(SignWay.Bob, "king queen crown kings queens throne royal kingdom"),
    Diamond(SignWay.Twinkle, "diamond diamonds jewel jewels gem treasure shine shining sparkle"),
    Coin(SignWay.Fall, "money cash dollar dollars gold golden rich coin coins"),
    Key(SignWay.Swing, "key keys unlock lock locked"),
    Clock(SignWay.Bob, "time clock hour hours minute minutes seconds"),
    Bell(SignWay.Swing, "bell bells ringing alarm"),
    Note(SignWay.Rise, "music song songs sing singing sang melody tune radio dance dancing"),
    Bird(SignWay.Cross, "bird birds dove raven sparrow nightingale blackbird"),
    Wings(SignWay.Rise, "angel angels wings heaven heavenly halo"),
    Wave(SignWay.Bob, "sea ocean wave waves river water tide drown drowning"),
    Boat(SignWay.Cross, "boat ship sail sailing sailor captain harbour harbor"),
    Mountain(SignWay.Bob, "mountain mountains hill hills"),
    House(SignWay.Bob, "home house"),
    Door(SignWay.Bob, "door doors"),
    Car(SignWay.Cross, "car cars drive driving highway cadillac"),
    Train(SignWay.Cross, "train trains station railway"),
    Plane(SignWay.Cross, "plane planes airplane aeroplane fly flying flight"),
    World(SignWay.Turn, "world earth planet"),
    Gear(SignWay.Turn, "gear gears machine machines engine clockwork cog wheel wheels"),
    Phone(SignWay.Swing, "phone telephone texting voicemail"),
    Letter(SignWay.Bob, "letter letters postcard mail"),
    Ghost(SignWay.Rise, "ghost ghosts haunted haunting spirit phantom"),
    Smile(SignWay.Bob, "smile smiles smiling happy laugh laughing laughter"),
    Glass(SignWay.Swing, "drink drinking drinks drunk wine whiskey whisky champagne bar"),
    Dice(SignWay.Turn, "dice gamble gambling luck lucky vegas"),
    ;

    val calls: Set<String> = words.split(' ').toSet()

    companion object {
        private val byWord: Map<String, Sign> = entries.flatMap { s -> s.calls.map { it to s } }.reversed().toMap()

        /** The sign of one sung word, as it is written in the line; null for nearly all of them. */
        fun of(word: String): Sign? = byWord[plain(word)]
        fun plain(word: String): String = word.lowercase().replace('\u2019', '\'').trim { !it.isLetterOrDigit() }.removeSuffix("'s")
        fun named(name: String?): Sign? = entries.firstOrNull { it.name.equals(name?.filter { c -> c.isLetter() }, ignoreCase = true) }
    }
}

/** [sign] comes with word [word] of its line. */
internal data class SignAt(val word: Int, val sign: Sign)

internal object SignRules {
    /** Between two signs; and before the same one comes again. */
    private const val APART_MS = 2_200L
    private const val SAME_APART_MS = 7_000L
    /** These lines are a picture themselves, or have the page. */
    private val OWN = setOf(Act.Window, Act.Duel, Act.Loved, Act.Whisper, Act.Band, Act.Turn, Act.Heart, Act.Forever, Act.Rainbow, Act.Spiral,
        Act.Night, Act.Mirror, Act.Count, Act.Mouth, Act.Fill, Act.Rhyme, Act.Rapid, Act.Monument) + StageWorlds.acts

    /** Scene to its sign, one at the most. [asked]: what the AI says, scene to a word of it and the sign: it goes before the plain words. */
    fun plan(scenes: List<Scene>, acts: List<Act>, asked: Map<Int, Pair<String, Sign>> = emptyMap()): Map<Int, SignAt> {
        val out = LinkedHashMap<Int, SignAt>()
        var last = Long.MIN_VALUE / 2
        val lastOf = HashMap<Sign, Long>()
        scenes.forEachIndexed { i, s ->
            if (s.kind != Kind.Line || acts.getOrNull(i) in OWN) return@forEachIndexed
            val named = asked[i]?.let { (word, sign) -> s.words.indexOfFirst { Sign.plain(it.text) == Sign.plain(word) }.takeIf { it >= 0 }?.let { SignAt(it, sign) } }
            val here = listOfNotNull(named) + s.words.indices.mapNotNull { n -> Sign.of(s.words[n].text)?.let { SignAt(n, it) } }
            val at = here.firstOrNull { a ->
                val ms = s.words[a.word].fromMs
                ms - last >= APART_MS && ms - (lastOf[a.sign] ?: (Long.MIN_VALUE / 2)) >= SAME_APART_MS
            } ?: return@forEachIndexed
            val ms = s.words[at.word].fromMs
            last = ms
            lastOf[at.sign] = ms
            out[i] = at
        }
        return out
    }
}
