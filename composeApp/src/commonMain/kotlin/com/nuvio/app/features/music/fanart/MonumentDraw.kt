package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk

internal class MonumentVisual(val plan: MonumentRules.Plan, val layout: TextLayoutResult)

/** The huge word is scenery, behind the normal artist cutout. The existing Stage ease, pulse and
 *  song-clock sweep drive a quiet rise into the shot; never rotate, skew, fly, or crop a glyph. */
internal fun DrawScope.monumentScenery(m: MonumentVisual, now: Long, s: FanartShowRules.Scene, alpha: Float, kick: Float) {
    val c = m.plan.scenery
    val w = s.words[m.plan.word]
    val enter = FanartDirector.smooth((now-s.inMs)/550f)
    val sung = FanartShowRules.sung(w,now)
    val scale = c.size/SET * (.965f + .025f*enter + .01f*kick.coerceIn(0f,1f))
    val x = c.x + (c.width-m.layout.size.width*scale)/2f
    val y = c.base - m.layout.firstBaseline*scale
    val ink = androidx.compose.ui.graphics.lerp(FanartInk.Light, FanartInk.Accent, .45f + .55f*sung)
    withTransform({ translate(x,y); scale(scale,scale,Offset.Zero) }) {
        drawText(m.layout,ink,Offset.Zero,alpha = alpha*(.70f+.23f*sung))
    }
}

/** The native Stage word sweep: keep the whole bar legible, disable only freeform transforms
 *  and sound stretch here, so the measured placement cannot be invalidated at playback. */
internal fun DrawScope.monumentForeground(words: List<ShowWord>, now: Long, alpha: Float) {
    for (w in words) word(w,now,alpha,FanartInk.Light,false,true,0f,null,true,0f,waitOverride=.82f,shadowEnabled=false)
}
