package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/** A cut is armed before its downbeat. Late artwork leaves the ordinary dissolve untouched. */
internal object StagePhotoEdit {
    enum class Cut { Eyes, Rip, Ink, Light, Push, Gallery, Invisible }
    data class Pairing(val before: String, val after: String, val at: Long)
    data class Ready(val pair: Pairing, val old: Painter, val next: Painter)
    data class Plan(val cut: Cut, val anchor: Offset, val target: Offset, val duration: Long)

    fun upcoming(shots: ShotList?, now: Long): Pairing? {
        val list = shots?.shots ?: return null
        val i = list.indexOfFirst { it.fromMs >= now - 900L && it.fromMs > 0L }
        if (i <= 0 || list[i].fromMs > now + 2700L) return null
        val a = list[i-1]
        val b = list[i]
        if (a.url == b.url || b.fromMs - a.fromMs < 1700L) return null
        return Pairing(a.url,b.url,b.fromMs)
    }

    fun plan(a: PictureFacts, b: PictureFacts, from: PictureFrame, to: PictureFrame,
             tall: Float, cue: StageStory.Cue?, seed: Int): Plan {
        val first = StageVision.Projection(a,from,tall).eyes
        val last = StageVision.Projection(b,to,tall).eyes
        val centre = Offset(PAGE/2f,tall/2f)
        val start = first?.let { Offset(it.x,it.y) } ?: centre
        val end = last?.let { Offset(it.x,it.y) } ?: centre
        val single = a.faces.size <= 1 && b.faces.size <= 1
        val kind = when {
            first != null && last != null && single && abs(first.turn-last.turn) < .34f &&
                abs(start.x-end.x) < 160f && abs(start.y-end.y) < tall*.14f -> Cut.Eyes
            cue?.theme == StageStory.Theme.Water -> Cut.Ink
            cue?.mood == StageStory.Mood.Anger -> Cut.Rip
            cue?.theme == StageStory.Theme.Light || b.light-a.light > .32f -> Cut.Light
            cue?.mark == StageStory.Mark.Quiet || cue?.mood == StageStory.Mood.Intimate -> Cut.Invisible
            cue?.theme == StageStory.Theme.Distance && single -> Cut.Push
            else -> when (seed and 7) {
                0,1 -> Cut.Ink
                2 -> Cut.Rip
                3 -> Cut.Gallery
                4 -> if (single) Cut.Push else Cut.Invisible
                5 -> Cut.Light
                else -> Cut.Invisible
            }
        }
        return Plan(kind,start,end,when(kind) {
            Cut.Rip -> 480L
            Cut.Invisible -> 680L
            Cut.Eyes -> 640L
            else -> 820L
        })
    }
}

/** Zoom about an in-frame point. Clamp the translation against actual overscan on both axes. */
internal fun DrawScope.photoEdit(photos: StagePhotoEdit.Ready, plan: StagePhotoEdit.Plan,
    from: PictureFrame, to: PictureFrame, tall: Float, bright: Float, phase: Float) {
    val p = StageDynamics.ease(phase)
    val finish = 1f - StageDynamics.ease((phase-.73f)/.27f)
    fun layer(photo: Painter, frame: PictureFrame, pivot: Offset, push: Float, shift: Offset, alpha: Float) {
        if (alpha <= .001f) return
        val own = photo.intrinsicSize
        if (own == Size.Unspecified || own.width <= 0f || own.height <= 0f) return
        val s = max(PAGE/own.width,tall/own.height) * max(1f,frame.scale)
        val w = max(PAGE,own.width*s)
        val h = max(tall,own.height*s)
        val area = Size(w*(1f+push),h*(1f+push))
        val x = (((PAGE-w)*.5f+frame.x)*(1f+push)-pivot.x*push+shift.x).coerceIn(PAGE-area.width,0f)
        val y = (((tall-h)*.5f+frame.y)*(1f+push)-pivot.y*push+shift.y).coerceIn(tall-area.height,0f)
        withTransform({ translate(x,y) }) { with(photo) { draw(area,alpha=alpha) } }
    }
    val kind = plan.cut
    val eye = kind == StagePhotoEdit.Cut.Eyes
    val zoom = when(kind) {
        StagePhotoEdit.Cut.Eyes -> .13f
        StagePhotoEdit.Cut.Push -> .31f
        StagePhotoEdit.Cut.Gallery -> .16f
        else -> 0f
    }
    val shift = when {
        eye -> plan.target-plan.anchor
        kind == StagePhotoEdit.Cut.Gallery -> Offset(-270f,0f)
        else -> Offset.Zero
    }
    val mix = StageDynamics.ease((phase-.22f)/.48f)
    clipRect(0f,0f,PAGE,tall) {
        layer(photos.old,from,plan.anchor,zoom*p,shift*p,1f-StageDynamics.ease((phase-.65f)/.08f))
        fun reveal(alpha: Float) = layer(photos.next,to,plan.target,zoom*(1f-p),shift*(p-1f),alpha*finish)
        when (kind) {
            StagePhotoEdit.Cut.Rip, StagePhotoEdit.Cut.Gallery -> {
                val edge = -160f + (PAGE+320f)*StageDynamics.ease(phase/.7f)
                val path = Path().apply {
                    moveTo(0f,0f)
                    for (i in 0..64) {
                        val rough = if (kind == StagePhotoEdit.Cut.Rip)
                            68f*(FanartDirector.chance(i+13)-.5f) else 0f
                        lineTo(edge + rough + 120f*(.5f-i/64f),i*tall/64f)
                    }
                    lineTo(0f,tall)
                    close()
                }
                clipPath(path) { reveal(1f) }
            }
            StagePhotoEdit.Cut.Ink -> {
                val radius = (PAGE+tall)*1.18f*StageDynamics.ease(phase/.7f)
                val path = Path().apply {
                    for (i in 0..96) {
                        val a = i * .06544985f
                        val r = radius*(1f+.065f*sin(7f*a+4f*p)+.055f*sin(13f*a-6f*p))
                        val x = plan.target.x + kotlin.math.cos(a)*r
                        val y = plan.target.y + sin(a)*r
                        if (i == 0) moveTo(x,y) else lineTo(x,y)
                    }
                    close()
                }
                clipPath(path) { reveal(1f) }
            }
            else -> reveal(mix)
        }
        drawRect(FanartInk.Dark,Offset.Zero,Size(PAGE,tall),alpha=(1f-bright.coerceIn(0f,1f))*finish)
        if (kind == StagePhotoEdit.Cut.Light) drawRect(Color(0xFFFFE4BF),Offset.Zero,Size(PAGE,tall),
            alpha=.22f*4f*mix*(1f-mix))
    }
}
