// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/*
 * fork:fanart-look accent - the look's one colour is the user's (Nick, Dec 24 2026): one of these, or a code of their own.
 * There is still only one at a time. No yellow among them: that is the rating stars'.
 */
enum class FanartAccent(val label: String, val code: String) {
    Pink("Pink", "#FF5174"),
    Red("Red", "#F5432F"),
    Orange("Orange", "#FF8A3D"),
    Green("Green", "#35C274"),
    Teal("Teal", "#22BDB4"),
    Blue("Blue", "#4C9BFF"),
    Purple("Purple", "#A578FF"),
}

object FanartAccentRules {
    val DEFAULT = FanartAccent.Pink.code

    /**
     * [typed] as "#RRGGBB", or null when it is no colour. One that could not be seen is moved only as far as it must be: up
     * from the black page, or down from the light one and from the light words that stand on it in a chorus.
     */
    fun code(typed: String?): String? {
        val hex = typed?.trim()?.removePrefix("#")?.uppercase() ?: return null
        if (hex.any { it !in "0123456789ABCDEF" }) return null
        val six = when (hex.length) {
            3 -> hex.map { "$it$it" }.joinToString("")
            6 -> hex
            else -> return null
        }
        return codeOf(seen(Color(0xFF000000 or six.toLong(16))))
    }

    fun color(code: String): Color = Color(0xFF000000 or code.removePrefix("#").toLong(16))

    /** What the settings call it: "Blue", or the code of one's own. */
    fun name(code: String): String = FanartAccent.entries.firstOrNull { it.code == code }?.label ?: code

    private fun codeOf(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

    private fun seen(color: Color): Color {
        val towards = when {
            color.luminance() < DARKEST -> Color.White
            color.luminance() > LIGHTEST -> Color.Black
            else -> return color
        }
        return (1..100).firstNotNullOf { i -> lerp(color, towards, i / 100f).takeIf { it.luminance() in DARKEST..LIGHTEST } }
    }

    private const val DARKEST = 0.15f
    private const val LIGHTEST = 0.55f
}
