package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.fanart.StageKinetics.Gesture
import kotlin.math.abs

/** Evaluate candidate gestures against the actual typesetting and the local model's subject map.
 * Done when composing the measured line. The renderer only samples the selected gesture. */
internal object StageGestureAssessment {
    data class Choice(val gesture: Gesture, val gain: Float, val risk: Float)
    fun choose(preferred: Gesture, index: Int, cells: List<Cell>, faces: List<Box>,
               vision: StageVision.Projection?, tall: Float, held: Boolean, seed: Int): Choice {
        val c = cells[index]
        val ink = Box(c.x,c.base-c.size*FanartShowRules.CAP,c.x+c.width,c.base+c.size*.15f)
        val busy = vision?.attention(ink) ?: 0f
        val neighbours = cells.mapIndexedNotNull { i, cell ->
            if (i == index) null else Box(cell.x,cell.base-cell.size*FanartShowRules.CAP,
                cell.x+cell.width,cell.base+cell.size*.15f)
        }
        fun grade(g: Gesture, gain: Float): Choice {
            var risk = 0f
            for (tick in 0..8) {
                val t = tick/8f
                val p = StageKinetics.pose(g,t,1f,seed)
                val tilt = abs(p.angle)*.01746f
                val dx = c.size*p.x*gain
                val dy = c.size*p.y*gain
                val margin = c.size*(abs(p.split)+tilt*.5f)*gain
                val pad = c.width*.5f*(p.sx-1f).coerceAtLeast(0f)*gain + margin
                val lift = ((p.sy-1f).coerceAtLeast(0f)*c.size*.5f +
                    minOf(c.width,2f*c.size)*tilt*.5f + c.size*(if (held) .245f else .052f))*gain
                val area = Box(ink.left+dx-pad-c.size*p.echo*1.7f*gain,ink.top+dy-lift,
                    ink.right+dx+pad,ink.bottom+dy+lift*.35f)
                val edge = maxOf(0f,10f-area.left,area.right-PAGE+10f,10f-area.top,area.bottom-tall+10f)
                val face = faces.maxOfOrNull { area.shared(it)/minOf(it.area,ink.area).coerceAtLeast(1f) } ?: 0f
                val collision = neighbours.maxOfOrNull {
                    (area.shared(it)-ink.shared(it)).coerceAtLeast(0f)/minOf(it.area,ink.area).coerceAtLeast(1f)
                } ?: 0f
                risk = maxOf(risk,edge/16f + 6f*face + 9f*collision +
                    busy*gain*(.35f + p.echo*3f + abs(p.split)*4f))
            }
            return Choice(g,gain,risk)
        }
        val desired = grade(preferred,1f)
        if (desired.risk < .29f) return desired
        val restrained = grade(preferred,.48f)
        val quiet = grade(Gesture.Breath,.32f)
        return when {
            restrained.risk < .35f -> restrained
            quiet.risk < .4f -> quiet
            else -> Choice(Gesture.Still,0f,desired.risk)
        }
    }

    fun amount(p: StageKinetics.Pose, gain: Float): StageKinetics.Pose = when {
        gain <= 0f -> StageKinetics.rest
        gain >= 1f || p === StageKinetics.rest -> p
        else -> StageKinetics.Pose(p.x*gain,p.y*gain,1f+(p.sx-1f)*gain,1f+(p.sy-1f)*gain,
            p.angle*gain,p.echo*gain,p.split*gain)
    }
}
