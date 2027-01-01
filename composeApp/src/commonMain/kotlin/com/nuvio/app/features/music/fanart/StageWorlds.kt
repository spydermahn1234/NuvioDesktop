package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import kotlin.math.max
import kotlin.math.min

/** Three photographic acts. Only measured artwork geometry may move; the sung line is fitted once. */
internal object StageWorlds {
    val acts = setOf(Act.Gallery, Act.TypeArchitecture, Act.DoubleExposure)
    /** Type can reveal one photograph through the glyphs; the other worlds need real distinct shots. */
    fun required(act: Act) = when (act) {
        Act.TypeArchitecture -> 1
        Act.DoubleExposure -> 2
        else -> 3
    }

    /** Reserve a few readable musical phrases, independently of the old portrait-effect round.
     * Do not overwrite an intentional lyric, a rap page, or a loved line. Each world gets at most
     * one slot, and a song with one photograph is still eligible for photographic type. */
    fun reserve(scenes: List<Scene>, acts: MutableList<Act>, from: Int = 0,
                already: Map<Act, Long> = emptyMap(), permits: (Act, Int) -> Boolean) {
        val pending = mutableListOf(Act.Gallery, Act.TypeArchitecture, Act.DoubleExposure).apply { removeAll(already.keys) }
        var last: Long? = already.values.maxOrNull()
        for (i in from.coerceIn(0, scenes.size) until scenes.size) {
            if (pending.isEmpty()) break
            val s = scenes[i]
            if (acts[i] != Act.Poster && acts[i] != Act.Force) continue
            if (s.inMs < 6_000L || last?.let { s.inMs - it < 24_000L } == true) continue
            val chosen = pending.firstOrNull { eligible(it, s) && permits(it, i) } ?: continue
            acts[i] = chosen
            pending.remove(chosen)
            last = s.inMs
        }
    }

    fun eligible(act: Act, s: Scene): Boolean {
        if (act !in acts || s.kind != FanartShowRules.Kind.Line || s.words.size !in 2..8 ||
            s.words.last().toMs - s.words.first().fromMs < (if (act == Act.TypeArchitecture) 2000L else 2600L) || StageReview.fast(s)) return false
        return act != Act.TypeArchitecture || keyword(s) != null
    }

    private val connective=setOf("the","and","then","this","that","with","from","through","because","without","there","here","into","your","ours","their")
    fun keyword(s: Scene): Int? = s.words.indices.filter { i ->
        val w = s.words[i]
        w.text.count(Char::isLetter) in 3..8 && w.text.all { it.isLetter() } &&
            w.text.lowercase() !in connective && w.toMs - w.fromMs >= 220L
    }.maxByOrNull { i ->
        val w=s.words[i]
        // A shorter, sustained content word leaves room for a genuinely monumental aperture.
        (w.toMs-w.fromMs).coerceAtMost(1600L)-kotlin.math.abs(w.text.length-4)*100L
    }

    data class Photo(val width: Float, val height: Float, val faces: List<Box>)
    data class Fit(val image: Box, val heads: List<Box>)
    data class Plane(val box: Box, val tilt: Float, val alpha: Float)
    data class GalleryFrame(val left: Plane, val right: Plane, val hero: Plane)

    private fun Box.valid() = listOf(left,top,right,bottom).all(Float::isFinite) && area > 0f
    fun inside(b: Box, room: Box) = b.valid() && room.valid() &&
        b.left >= room.left-.02f && b.right <= room.right+.02f && b.top >= room.top-.02f && b.bottom <= room.bottom+.02f
    private fun expand(b: Box, d: Float) = Box(b.left-d,b.top-d,b.right+d,b.bottom+d)
    private fun dx(b:Box) = b.right-b.left
    private fun dy(b:Box) = b.bottom-b.top
    private fun blend(a:Float,b:Float,t:Float)=a+(b-a)*t
    private fun mix(a:Box,b:Box,t:Float)=Box(blend(a.left,b.left,t),blend(a.top,b.top,t),blend(a.right,b.right,t),blend(a.bottom,b.bottom,t))
    fun page(tall:Float)=Box(0f,0f,PAGE,tall)

    /** Cover crop: only real surplus pixels permit a face-safe pan. No edge stretching or bars. */
    fun fit(photo: Photo, box: Box, inset: Float=0f, wanted: PictureFrame = PictureFrame.NONE, requireFaces:Boolean=true): Fit? {
        if (!box.valid() || !photo.width.isFinite() || !photo.height.isFinite() || photo.width<=0f || photo.height<=0f ||
            (requireFaces && photo.faces.isEmpty()) || photo.faces.any { !inside(it,Box(0f,0f,1f,1f)) }) return null
        val scale = max(dx(box)/photo.width,dy(box)/photo.height) * wanted.scale.coerceAtLeast(1f)
        val w=photo.width*scale; val h=photo.height*scale
        val safe=Box(box.left+inset,box.top+inset,box.right-inset,box.bottom-inset)
        if (!safe.valid()) return null
        var x0=box.right-w; var x1=box.left; var y0=box.bottom-h; var y1=box.top
        for(f in photo.faces) {
            x0=max(x0,safe.left-f.left*w); x1=min(x1,safe.right-f.right*w)
            y0=max(y0,safe.top-f.top*h); y1=min(y1,safe.bottom-f.bottom*h)
        }
        if(x0>x1+.01f || y0>y1+.01f) return null
        val x=((box.left+box.right-w)/2+wanted.x).coerceIn(x0,max(x0,x1))
        val y=((box.top+box.bottom-h)/2+wanted.y).coerceIn(y0,max(y0,y1))
        val heads=photo.faces.map { f->Box(x+f.left*w,y+f.top*h,x+f.right*w,y+f.bottom*h) }
        return Fit(Box(x,y,x+w,y+h),heads).takeIf { inside(box,it.image) && heads.all { f -> inside(f,safe) } }
    }

    /** Check the actual four sloped edges of a photographic wing, not a wasteful full-height
     *  inset. A face near the shallow end can safely remain a little closer to its top. */
    fun planeFit(photo:Photo, plane:Plane):Fit? {
        val f=fit(photo,plane.box,18f) ?: return null
        val r=plane.box; val tilt=plane.tilt
        fun edge(x:Float):Float {
            val p=((x-r.left)/dx(r)).coerceIn(0f,1f)
            return blend((-tilt).coerceAtLeast(0f),tilt.coerceAtLeast(0f),p)
        }
        return f.takeIf { fit->fit.heads.all { h->
            val margin=max(edge(h.left),edge(h.right))+14f
            h.top>=r.top+margin && h.bottom<=r.bottom-margin
        } }
    }

    /** Look only at metadata first. Gallery wings prefer a complete face in a narrow plane;
     *  exposure prefers scene context. A failed score never triggers an image download. */
    fun assetScore(act:Act, photo:Photo, tall:Float):Float? {
        if(act==Act.Gallery) {
            val f=gallery(tall,.4f).left
            val fit=planeFit(photo,f) ?: return null
            return 10f-fit.heads.sumOf { (it.area/f.box.area).toDouble() }.toFloat()
        }
        val fit=fit(photo,page(tall),0f,requireFaces=false) ?: return null
        if(act==Act.DoubleExposure) return 10f-fit.heads.sumOf { (it.area/page(tall).area).toDouble() }.toFloat()*10f
        return 5f+fit.heads.count().coerceAtMost(3)
    }

    /** For the final full-screen frame, retain the same cover and pan as the normal Stage art. */
    fun heroFit(photo:Photo,tall:Float,frame:PictureFrame):Fit? {
        val screen=page(tall)
        val fitted=fit(photo,screen,30f,frame) ?: return null
        val scale=max(PAGE/photo.width,tall/photo.height)*frame.scale.coerceAtLeast(1f)
        val w=photo.width*scale; val h=photo.height*scale
        val x=((PAGE-w)/2+frame.x).coerceIn(PAGE-w,0f)
        val y=((tall-h)/2+frame.y).coerceIn(tall-h,0f)
        // If a pan would be needed, declining the effect is better than jumping at the end.
        if(kotlin.math.abs(x-fitted.image.left)>1f || kotlin.math.abs(y-fitted.image.top)>1f) return null
        return fitted
    }

    fun gallery(tall:Float, progress:Float):GalleryFrame {
        val p=progress.coerceIn(0f,1f)
        val open=FanartDirector.smooth(p/.22f)
        val resolve=FanartDirector.smooth((p-.58f)/.42f)
        val rightOpen=FanartDirector.smooth(p/.32f)
        val sideShift=(1f-open)*55f
        val rightShift=(1f-rightOpen)*76f
        val w=455f; val y=tall*.16f; val bottom=tall*.65f
        val left=Box(70f+sideShift,y,70f+w+sideShift,bottom)
        val right=Box(PAGE-70f-w-rightShift,y+(1f-rightOpen)*22f,PAGE-70f-rightShift,bottom+(1f-rightOpen)*22f)
        val core=Box(565f,tall*.10f,PAGE-565f,tall*.69f)
        val centre=mix(mix(page(tall),core,open),page(tall),resolve)
        val wings=open*(1f-resolve)
        return GalleryFrame(Plane(left,dy(left)*.085f,wings),Plane(right,-dy(right)*.085f,rightOpen*(1f-resolve)),Plane(centre,0f,1f))
    }

    /** Fit the complete line; measured ascent and descent plus existing slash margins. */
    fun lyricCells(glyphs:List<MonumentRules.Glyph>, faces:List<Box>, tall:Float, side:Boolean=false,
                   occupied:((Box)->Float)?=null):List<Cell>? {
        if (glyphs.isEmpty() || glyphs.any { it.width<=0f || !it.width.isFinite() } || tall<640f) return null
        val safe=Box(78f,tall*.13f,PAGE-78f,tall*.85f)
        val protected=faces.map { expand(it,48f) }
        val bottomStrip=safe.copy(top=tall*.68f)
        val rooms=if(!side) listOf(bottomStrip) else {
            val left=safe.copy(right=protected.minOfOrNull { it.left } ?: PAGE*.5f)
            val right=safe.copy(left=protected.maxOfOrNull { it.right } ?: PAGE*.5f)
            // A shoulder may be broader than its head. Rehearse progressively narrower
            // actual negative-space lanes rather than give up on a safe side too early.
            listOf(1f,.84f,.70f,.56f).flatMap { f ->
                listOf(left.copy(right=left.left+dx(left)*f),right.copy(left=right.right-dx(right)*f))
            }
        }
        val asc=glyphs.maxOf { it.ascent }; val desc=glyphs.maxOf { it.descent }; val lead=asc+desc+.10f
        var best:Pair<List<Cell>,Float>?=null
        for(r in rooms) {
            if(dx(r)<330f || dy(r)<130f) continue
            // At most eight words; all contiguous splits into up to four rows can be
            // measured exactly. The old row fitter's cap-height estimate is not enough
            // for a narrow portrait-side lane with real ascent and descent.
            for(mask in 0 until (1 shl (glyphs.size-1))) {
                if(mask.countOneBits()>3) continue
                val rows=buildList {
                    var first=0
                    for(i in 0 until glyphs.lastIndex) if(mask and (1 shl i)!=0) { add(first..i);first=i+1 }
                    add(first..glyphs.lastIndex)
                }
                val widest=rows.maxOf { row->row.sumOf { glyphs[it].width.toDouble() }.toFloat()+FanartShowRules.GAP*(row.last-row.first) }
                val size=minOf((dx(r)-52f)/widest,(dy(r)-44f)/(lead*rows.size),165f)
                if(size<72f) continue
                val baseline=(r.top+r.bottom-lead*rows.size*size)/2+size*asc
                val cells=rows.flatMapIndexed { n,row ->
                    val width=(row.sumOf { glyphs[it].width.toDouble() }.toFloat()+FanartShowRules.GAP*(row.last-row.first))*size
                    var x=(r.left+r.right-width)/2
                    row.map { i->Cell(x,baseline+n*lead*size,size,glyphs[i].width*size,n,true).also { x+=(glyphs[i].width+FanartShowRules.GAP)*size } }
                }
                val bounds=cells.mapIndexed { i,c->expand(Box(c.x,c.base-c.size*glyphs[i].ascent,c.x+c.width,c.base+c.size*glyphs[i].descent),20f) }
                if(bounds.any { b->!inside(b,safe) || protected.any { f->b.shared(f)>0f } || (occupied?.invoke(b) ?: 0f)>.10f }) continue
                val score=size-(occupied?.let { f->bounds.sumOf { f(it).toDouble() }.toFloat() } ?: 0f)*18f
                if(score>(best?.second ?: 0f)) best=cells to score
            }
        }
        return best?.first
    }

    /** Fixed upright typography: width and height use the actual full measured glyph metrics. */
    fun aperture(glyph:MonumentRules.Glyph,tall:Float,foreground:List<Cell>):Cell? {
        if(foreground.isEmpty() || glyph.width<=0f || glyph.ascent+glyph.descent<=0f) return null
        val ceiling=foreground.minOf { it.base-it.size*1.15f }-45f
        val box=Box(90f,tall*.12f,PAGE-90f,min(ceiling,tall*.65f))
        if(!box.valid()) return null
        val size=minOf(dx(box)/glyph.width,dy(box)/(glyph.ascent+glyph.descent),680f)*.95f
        if(size<240f) return null
        val w=glyph.width*size
        val y=(box.top+box.bottom-(glyph.ascent+glyph.descent)*size)/2
        return Cell((box.left+box.right-w)/2,y+glyph.ascent*size,size,w,0,false)
    }

    /** Exposure starts below every primary face, with a soft image-only gradient. */
    fun exposureBand(faces:List<Box>, tall:Float, occupied:(Box)->Float):Box? {
        if(faces.isEmpty() || faces.any { !inside(it,page(tall)) }) return null
        val top=faces.maxOf { it.bottom }+36f
        if(tall-top<230f) return null
        val b=Box(0f,top,PAGE,tall)
        return b.takeIf { occupied(it)>.12f }
    }
}

