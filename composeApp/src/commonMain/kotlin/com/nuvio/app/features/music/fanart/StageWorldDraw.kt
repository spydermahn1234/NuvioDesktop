package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene

internal class WorldAsset(val url:String,val painter:Painter,val facts:PictureFacts) {
    val photo:StageWorlds.Photo get()=StageWorlds.Photo(painter.intrinsicSize.width,painter.intrinsicSize.height,facts.faces)
}

internal data class WorldReady(val scene:Int,val hero:String,val images:List<WorldAsset>)
internal class WorldVisual(val act:Act,val foreground:List<Cell>,val hero:WorldAsset,
    val heroFit:StageWorlds.Fit,val alternatives:List<WorldAsset>,val frame:PictureFrame,val tall:Float,
    val aperture:Cell?=null,val glyph:TextLayoutResult?=null,val band:Box?=null,val alternateFit:StageWorlds.Fit?=null)

/** Rehearse the actual cached photos and actual font. Missing or unsuitable assets do not produce an imitation. */
internal fun worldVisual(act:Act, s:Scene, ready:WorldReady, glyphs:List<MonumentRules.Glyph>, frame:PictureFrame,
                         tall:Float, word:TextLayoutResult?, occupied:((Box)->Float)?, veto:(String)->Unit = {}):WorldVisual? {
    fun decline(reason:String):WorldVisual? { veto(reason); return null }
    if(!StageWorlds.eligible(act,s)) return decline("line no longer eligible")
    val hero=ready.images.firstOrNull { it.url==ready.hero } ?: return decline("primary photo absent")
    val alt=ready.images.filter { it.url!=hero.url }.distinctBy { it.url }
    val cover=StageWorlds.heroFit(hero.photo,tall,frame) ?: return decline("primary cover cannot keep every face inside")
    val body=if(act==Act.DoubleExposure) occupied ?: return decline("real body mask absent") else null
    val foreground=StageWorlds.lyricCells(glyphs,cover.heads,tall,side=body!=null,occupied=body) ?: return decline("no complete face-safe lyric lane")
    if(act==Act.Gallery) {
        // Each plane's face-safe crop must survive its entire journey, including the resolved shot.
        val start=StageWorlds.gallery(tall,.35f)
        // The first two individually suitable photos need not be a suitable pair.
        // Try the small prepared set before declining, with the same full-motion checks.
        for (left in alt.take(4)) {
            if(StageWorlds.planeFit(left.photo,start.left)==null) continue
            for (right in alt.take(4)) {
                if(right.url==left.url || StageWorlds.planeFit(right.photo,start.right)==null) continue
                if((0..12).all { n->galleryFits(hero,left,right,frame,tall,n/12f)!=null })
                    return WorldVisual(act,foreground,hero,cover,listOf(left,right),frame,tall)
            }
        }
        return decline("no pair of gallery planes passes all motion frames")
    }
    if(act==Act.TypeArchitecture) {
        val g=word ?: return decline("no measured keyword")
        val metric=MonumentRules.Glyph(g.size.width/SET,g.firstBaseline/SET,(g.size.height-g.firstBaseline)/SET)
        val aperture=StageWorlds.aperture(metric,tall,foreground) ?: return decline("bounded glyph aperture has no room")
        // Letter apertures are intentional image cuts, not full-face portrait frames.
        // The full primary portrait remains safely framed underneath.
        val other=alt.filter { StageWorlds.fit(it.photo,StageWorlds.page(tall),0f,requireFaces=false)!=null }.take(2)
        // A single genuine source is a deliberate single-photograph reveal, not a
        // fabricated match cut. Two or three photos retain the photographic edit.
        val images=if(other.size>=2) other else if(other.size==1) listOf(other.first(),hero) else listOf(hero)
        return WorldVisual(act,foreground,hero,cover,images,frame,tall,aperture,g)
    }
    if(act==Act.DoubleExposure && body!=null) {
        val band=StageWorlds.exposureBand(cover.heads,tall,body) ?: return decline("no silhouette exposure band below primary face")
        // Look for an authentic secondary shot whose recognizable faces sit inside the actual body mask.
        // A wide scene with no detected face is also safe: the primary artist remains recognizable.
        val option=alt.firstNotNullOfOrNull { a ->
            val fit=StageWorlds.fit(a.photo,band,44f,requireFaces=false) ?: return@firstNotNullOfOrNull null
            // The subtle secondary-photo zoom must stay inside the true body mask too.
            val clear=(0..3).all { n->
                StageWorlds.fit(a.photo,band,44f,PictureFrame(1f+.015f*n/3f),requireFaces=false)
                    ?.heads?.all { body(it)>.92f && it.top>band.top+36f }==true
            }
            if(clear) a to fit else null
        } ?: return decline("secondary photo cannot keep its faces inside the silhouette")
        return WorldVisual(act,foreground,hero,cover,listOf(option.first),frame,tall,band=band,alternateFit=option.second)
    }
    return null
}

private data class GalleryFits(val frame:StageWorlds.GalleryFrame,val left:StageWorlds.Fit,val right:StageWorlds.Fit,val hero:StageWorlds.Fit)
private fun galleryFits(hero:WorldAsset,left:WorldAsset,right:WorldAsset,frame:PictureFrame,tall:Float,p:Float):GalleryFits? {
    val f=StageWorlds.gallery(tall,p)
    val resolve=FanartDirector.smooth((p-.58f)/.42f)
    val open=FanartDirector.smooth(p/.22f)
    val keep=1f-open*(1f-resolve)
    val coreFrame=PictureFrame(1f+(frame.scale-1f)*keep,frame.x*keep,frame.y*keep)
    val a=StageWorlds.planeFit(left.photo,f.left) ?: return null
    val b=StageWorlds.planeFit(right.photo,f.right) ?: return null
    val c=if(p>=.999f || p<=.001f) StageWorlds.heroFit(hero.photo,tall,frame)
        else StageWorlds.fit(hero.photo,f.hero.box,28f,coreFrame)
    return c?.let { GalleryFits(f,a,b,it) }
}

private fun DrawScope.photo(a:WorldAsset, fit:StageWorlds.Fit, alpha:Float=1f, light:Float=1f, monochrome:Boolean=false) {
    if(alpha<=.002f) return
    val rect=fit.image
    val filter=ColorFilter.colorMatrix(ColorMatrix().apply {
        if(monochrome) setToSaturation(.18f) else setToScale(light,light,light,1f)
    })
    withTransform({ translate(rect.left,rect.top) }) {
        with(a.painter) { draw(Size(rect.right-rect.left,rect.bottom-rect.top),alpha.coerceIn(0f,1f),filter) }
    }
}

private fun DrawScope.plane(a:WorldAsset, f:StageWorlds.Plane, fit:StageWorlds.Fit, alpha:Float, light:Float) {
    val b=f.box; val tilt=f.tilt
    // The photograph itself is the plane. Its perspective edge does not cut any measured face.
    val path=Path().apply {
        moveTo(b.left,b.top+(-tilt).coerceAtLeast(0f))
        lineTo(b.right,b.top+tilt.coerceAtLeast(0f))
        lineTo(b.right,b.bottom-tilt.coerceAtLeast(0f))
        lineTo(b.left,b.bottom-(-tilt).coerceAtLeast(0f));close()
    }
    clipPath(path) { photo(a,fit,alpha*f.alpha,light) }
}

/** The exact committed cover crop, not a new camera shot, survives a renderer veto. */
internal fun DrawScope.drawWorldPoster(w:WorldVisual,brightness:Float,portrait:(DrawScope.(Float)->Unit)?=null) {
    photo(w.hero,w.heroFit,1f,brightness.coerceIn(0f,1f))
    portrait?.invoke(this,1f)
}

/** Returns false before any drawing if the frame is no longer safe. The caller retains native Poster. */
internal fun DrawScope.drawWorld(w:WorldVisual, s:Scene, now:Long, kick:Float, brightness:Float,
                                primaryPortrait:(DrawScope.(Float)->Unit)?=null,
                                cutout:(DrawScope.()->Unit)?=null):Boolean {
    val p=((now-s.inMs)/(s.outMs-s.inMs).coerceAtLeast(1L).toFloat()).coerceIn(0f,1f)
    val enter=FanartDirector.smooth(p/.16f)
    val release=FanartDirector.smooth((p-.78f)/.22f)
    val alpha=enter*(1f-release)
    val light=brightness.coerceIn(0f,1f)
    if(w.act==Act.Gallery) {
        val a=w.alternatives.getOrNull(0) ?: return false
        val b=w.alternatives.getOrNull(1) ?: return false
        val g=galleryFits(w.hero,a,b,w.frame,w.tall,p) ?: return false
        // The full-screen hero is always present from the first frame. Real wings move at
        // distinct depths and rates while the central shot resolves to its original crop.
        // The set has no duplicate background portrait. It fades to OLED while the
        // separate real planes establish, and the original full-screen photo returns.
        photo(w.hero,w.heroFit,1f,light*(1f-maxOf(g.frame.left.alpha,g.frame.right.alpha)))
        plane(a,g.frame.left,g.left,1f,.76f)
        plane(b,g.frame.right,g.right,1f,.82f)
        plane(w.hero,g.frame.hero,g.hero,1f,light+(1f-light)*g.frame.left.alpha*.65f)
        // At the exact full-screen endpoints reproduce the normal bright artist cutout.
        // Never superimpose a duplicate head on the middle gallery panels.
        val edge=1f-maxOf(g.frame.left.alpha,g.frame.right.alpha)
        if(edge>.96f) primaryPortrait?.invoke(this,((edge-.96f)/.04f).coerceIn(0f,1f))
        return true
    }
    if(w.act==Act.TypeArchitecture) {
        val g=w.glyph ?: return false; val c=w.aperture ?: return false
        val a=w.alternatives.firstOrNull() ?: return false
        val b=w.alternatives.getOrNull(1)
        val full=StageWorlds.page(w.tall)
        // A single photo follows its original crop; the glyph mask reveals it in
        // a new way. Multiple sources use the existing true match cut.
        val travel=FanartDirector.smooth(p)*.025f
        val fa=if(b==null) w.heroFit else StageWorlds.fit(a.photo,full,0f,PictureFrame(1f+travel),requireFaces=false) ?: return false
        val baseB=b?.let { StageWorlds.fit(it.photo,full,0f,PictureFrame(1.025f-travel),requireFaces=false) }
        if(b!=null && baseB==null) return false
        fun anchor(asset:WorldAsset,fit:StageWorlds.Fit):Pair<Float,Float>? {
            val eyes=asset.facts.eyes
            if(eyes!=null) return (fit.image.left+(fit.image.right-fit.image.left)*eyes.x) to
                (fit.image.top+(fit.image.bottom-fit.image.top)*eyes.y)
            return fit.heads.firstOrNull()?.let { (it.left+it.right)/2 to (it.top+it.bottom)/2 }
        }
        val target=anchor(a,fa); val source=if(b!=null && baseB!=null) anchor(b,baseB) else null
        val fb=if(b!=null && target!=null && source!=null)
            StageWorlds.fit(b.photo,full,0f,PictureFrame(1.025f-travel,target.first-source.first,target.second-source.second),requireFaces=false) ?: baseB
        else baseB
        photo(w.hero,w.heroFit,1f,light+(minOf(light,.30f)-light)*alpha)
        val canvas=drawContext.canvas
        val bounds=Rect(0f,0f,PAGE,w.tall)
        val k=c.size/SET
        fun DrawScope.type(ink:Color,scale:Float=1f) {
            withTransform({translate(c.x+c.width/2,c.base);scale(k*scale,k*scale,Offset.Zero);translate(-g.size.width/2f,-g.firstBaseline)}) {
                drawText(g,ink,Offset.Zero)
            }
        }
        // A fine accent edge, then the genuine font alpha mask. No visible rectangle is drawn.
        canvas.saveLayer(bounds,Paint().apply { this.alpha=alpha })
        type(FanartInk.Accent,1.014f)
        canvas.saveLayer(bounds,Paint())
        type(Color.White)
        canvas.saveLayer(bounds,Paint().apply { blendMode=BlendMode.SrcIn })
        // Snap the edit to the middle of the measured word, never through an arbitrary
        // outer rectangle: the clip only separates the photos inside the glyph mask.
        val splitChar=(g.layoutInput.text.length/2).coerceAtLeast(1)
        val split=c.x+g.getBoundingBox(splitChar).left*k
        val cut=FanartDirector.smooth((p-.40f)/.15f)
        photo(a,fa,1f,.95f)
        if(b!=null && fb!=null) {
            clipRect(0f,0f,split,w.tall) { photo(b,fb,cut,.95f) }
            clipRect(split,0f,PAGE,w.tall) { photo(b,fb,1f,.95f); photo(a,fa,cut,.95f) }
        }
        canvas.restore()
        canvas.restore()
        canvas.restore()
        if(alpha<.04f) primaryPortrait?.invoke(this,1f-alpha/.04f)
        return true
    }
    if(w.act==Act.DoubleExposure) {
        val a=w.alternatives.firstOrNull() ?: return false
        val base=w.alternateFit ?: return false
        val band=w.band ?: return false
        val mask=cutout ?: return false
        // Keep the actual photograph full screen and its face unchanged; only the secondary
        // photograph is exposed through the real silhouette, softly opening below the face.
        photo(w.hero,w.heroFit,1f,light)
        primaryPortrait?.invoke(this,1f)
        val canvas=drawContext.canvas
        val bounds=Rect(0f,0f,PAGE,w.tall)
        canvas.saveLayer(bounds,Paint().apply { this.alpha=alpha*(.78f+.08f*kick.coerceIn(0f,1f)) })
        val f=StageWorlds.fit(a.photo,band,44f,PictureFrame(1f+.015f*FanartDirector.smooth(p)),requireFaces=false) ?: base
        clipRect(band.left,band.top,band.right,band.bottom) { photo(a,f,1f,monochrome=true) }
        // Full layer masks: the first is the true artist alpha, the second protects every primary face.
        mask()
        // Explicit feather at the lower-face boundary, independent of viewport ratio.
        drawRect(Brush.verticalGradient(0f to Color.Transparent,(band.top/w.tall).coerceIn(0f,.85f) to Color.Transparent,
            ((band.top+95f)/w.tall).coerceAtMost(.98f) to Color.White,1f to Color.White,
            startY=0f,endY=w.tall),Offset.Zero,Size(PAGE,w.tall),blendMode=BlendMode.DstIn)
        canvas.restore()
        return true
    }
    return false
}

