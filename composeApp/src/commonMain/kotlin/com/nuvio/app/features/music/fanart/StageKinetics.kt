package com.nuvio.app.features.music.fanart

import kotlin.math.sin

/** A gesture lives inside a word's vocal time. Scale around its own centre so line breaking stays fixed. */
internal object StageKinetics {
    enum class Gesture { Still, Breath, Pressure, Elastic, Magnet, Domino, Echo, Liquid, Fracture, Gravity, Tunnel, Orbit, Shadow }
    data class Pose(val x: Float = 0f, val y: Float = 0f, val sx: Float = 1f, val sy: Float = 1f,
                    val angle: Float = 0f, val echo: Float = 0f, val split: Float = 0f)
    val rest = Pose()

    fun choose(c: StageStory.Cue?, held: Boolean, duration: Long): Gesture = when {
        c == null || duration < 155L -> Gesture.Still
        c.theme == StageStory.Theme.Water && duration >= 320L -> Gesture.Liquid
        c.theme == StageStory.Theme.Distance -> Gesture.Tunnel
        c.mark == StageStory.Mark.Quiet || c.mark == StageStory.Mark.Breath -> Gesture.Breath
        c.mood == StageStory.Mood.Anger && c.mark == StageStory.Mark.Strong -> Gesture.Fracture
        held || c.mark == StageStory.Mark.Sustain -> Gesture.Elastic
        c.mark == StageStory.Mark.Repeat -> when (c.motif % 3) {
            1 -> Gesture.Magnet
            2 -> Gesture.Echo
            else -> Gesture.Orbit
        }
        c.mark == StageStory.Mark.Strong -> Gesture.Pressure
        c.mood == StageStory.Mood.Release -> Gesture.Gravity
        c.mood == StageStory.Mood.Tension -> Gesture.Domino
        c.theme == StageStory.Theme.Light -> Gesture.Shadow
        else -> Gesture.Still
    }

    fun neighbour(kind: Gesture, side: Int, sung: Float): Pose {
        if (sung <= 0f || sung >= 1f) return rest
        val e = 4f*sung*(1f-sung)
        return when (kind) {
            Gesture.Magnet -> Pose(x=-side*.026f*e,sx=1f-.018f*e)
            Gesture.Domino -> if (side == 1) Pose(angle=2.2f*e*sung,y=.016f*e) else rest
            else -> rest
        }
    }

    fun pose(kind: Gesture, sung: Float, voice: Float, index: Int): Pose {
        if (sung <= 0f || sung >= 1f || kind == Gesture.Still) return rest
        val e = 4f*sung*(1f-sung)
        val phase = 6.2831853f*sung
        val v = e*(.48f+.52f*voice.coerceIn(0f,1f))
        val swing = sin(phase)*v
        val side = if (index%2 == 0) 1f else -1f
        return when (kind) {
            Gesture.Breath -> Pose(sx=1f-.018f*e,sy=1f+.026f*e)
            Gesture.Pressure -> Pose(y=.036f*swing,sx=1f-.025f*v,sy=1f-.115f*swing)
            Gesture.Elastic -> Pose(sx=1f-.034f*v,sy=1f+.08f*v+.042f*swing)
            Gesture.Magnet -> Pose(x=side*.047f*swing,sy=1f+.035f*v)
            Gesture.Domino -> Pose(y=.025f*v,angle=2.6f*swing)
            Gesture.Echo -> Pose(echo=.17f*v)
            Gesture.Liquid -> Pose(y=-.045f*swing,sy=1f+.048f*swing,angle=side*1.4f*swing)
            Gesture.Fracture -> Pose(split=.05f*swing)
            Gesture.Gravity -> Pose(y=-.08f*v,sy=1f-.04f*swing)
            Gesture.Tunnel -> Pose(sx=1f-.07f*v,sy=1f-.07f*v,echo=.13f*v)
            Gesture.Orbit -> Pose(x=.042f*swing,y=.04f*v*kotlin.math.cos(phase))
            Gesture.Shadow -> Pose(x=.026f*v,echo=.22f*v)
            Gesture.Still -> rest
        }
    }
}
