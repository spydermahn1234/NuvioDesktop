package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asSkiaBitmap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** fork:auditorium walk - one figure close up: how they drink, and what the usher and the one with the scarf wear. */
class CrowdBodyTest {
    private fun pose(
        heading: Float = 0f, prop: PatronProp = PatronProp.Drink, act: PatronAct = PatronAct.None, shape: PatronShape = PatronShape.Hat,
        side: Float = -1f, outfit: Outfit = Outfit.Suit, scarf: Boolean = false, standing: Boolean = false, effort: Float = 0f,
    ) = BodyPose(
        shape = shape, outfit = outfit, build = 1f, headScale = 1f, prop = prop, spilt = false, scarf = scarf, side = side, rise = if (standing) 1f else 0f,
        heading = heading, turn = 0f, lean = 0f, bob = 0f, torch = 0f, lift = 0f, act = act, step = 0.5f, effort = effort, seatHip = 0.6f,
        left = if (standing) FootAt(-0.12f, 0f, 0f, 0f, heading) else null, right = if (standing) FootAt(0.12f, 0f, 0f, 0f, heading) else null, duck = 0f, time = 0f,
    )

    private fun elbowOverShoulder(p: BodyPose, side: Float): Float {
        val f = frameOf(p, 0f)
        val body = CrowdBody()
        val shoulder = f.hips + f.spine * 0.81f + f.right * (side * 0.315f)
        val hand = body.handOf(p, f, shoulder, side, 0f)
        return body.elbowOf(p, f, shoulder, hand, side).y - shoulder.y
    }

    @Test
    fun theElbowStaysLowWhenTheHandGoesToTheMouth() {
        for (side in listOf(-1f, 1f)) for (heading in 0..315 step 45) for (step in 0..20) {
            val bite = PatronAct(bite = step / 20f)
            val drinks = elbowOverShoulder(pose(heading.toFloat(), PatronProp.Drink, bite, side = side), side)
            assertTrue(drinks < -0.05f, "drink, side $side, $heading, bite ${bite.bite}: elbow $drinks over the shoulder")
            val eats = elbowOverShoulder(pose(heading.toFloat(), PatronProp.Popcorn, bite, side = side), -side)
            assertTrue(eats < -0.05f, "popcorn, side $side, $heading, bite ${bite.bite}: elbow $eats over the shoulder")
        }
    }

    @Test
    fun theElbowNeverJumps() {
        val body = CrowdBody()
        for (prop in listOf(PatronProp.Drink, PatronProp.Popcorn)) for (acts in listOf<(Float) -> PatronAct>({ PatronAct(bite = it) }, { PatronAct(hatOff = it) })) for (side in listOf(-1f, 1f)) {
            var before: V3? = null
            for (i in 0..200) {
                val p = pose(prop = prop, act = acts(i / 200f))
                val f = frameOf(p, 0f)
                val shoulder = f.hips + f.spine * 0.81f + f.right * (side * 0.315f)
                val elbow = body.elbowOf(p, f, shoulder, body.handOf(p, f, shoulder, side, 0f), side)
                before?.let { assertTrue((elbow - it).length < 0.06f, "$prop, side $side, at $i: ${(elbow - it).length}") }
                before = elbow
            }
        }
    }

    @Test
    fun rendersThemCloseUp() {
        val poses = listOf(
            pose(act = PatronAct(bite = 0f)), pose(act = PatronAct(bite = 0.5f)), pose(act = PatronAct(bite = 1f)),
            pose(prop = PatronProp.Popcorn, act = PatronAct(bite = 1f), side = 1f), pose(prop = PatronProp.None, act = PatronAct(hatOff = 0.3f)),
            pose(heading = 90f, act = PatronAct(bite = 1f), standing = true),
            pose(prop = PatronProp.None, shape = PatronShape.Curly, scarf = true, standing = true, side = 1f),
            pose(heading = 60f, prop = PatronProp.None, shape = PatronShape.Curly, scarf = true, standing = true, effort = 1f, side = 1f),
            pose(heading = 90f, prop = PatronProp.None, shape = PatronShape.Curly, scarf = true, standing = true, effort = 1f, side = 1f),
            pose(heading = 180f, prop = PatronProp.None, shape = PatronShape.Curly, scarf = true, standing = true, side = 1f),
            pose(heading = 180f, prop = PatronProp.None, shape = PatronShape.Short, outfit = Outfit.Usher, standing = true, side = 1f),
            pose(heading = -120f, prop = PatronProp.None, shape = PatronShape.Short, outfit = Outfit.Usher, standing = true, side = 1f),
        )
        val image = ImageBitmap(6 * 320, 2 * 620)
        val canvas = Canvas(image)
        canvas.drawRect(0f, 0f, 1920f, 1240f, Paint().apply { color = Color(0xFF55555C) })
        val inks = mapOf(
            BodyInk.Hair to 0xFF000000, BodyInk.Skin to 0xFF3A2A28, BodyInk.Cloth to 0xFF25262B, BodyInk.Sleeve to 0xFF2E3036, BodyInk.Skirt to 0xFF2A2026,
            BodyInk.Leg to 0xFF101014, BodyInk.Shoe to 0xFF000000, BodyInk.Prop to 0xFF70747C, BodyInk.Corn to 0xFF8A8F98, BodyInk.Accent to 0xFF6B4CA5,
        )
        val body = CrowdBody()
        poses.forEachIndexed { i, p ->
            body.build(p)
            val b = body.bounds()
            val k = minOf(290f / b.width, 590f / b.height, 230f)
            canvas.save()
            canvas.translate(i % 6 * 320f + 160f - (b.left + b.right) / 2f * k, i / 6 * 620f + 310f - (b.top + b.bottom) / 2f * k)
            canvas.scale(k, k)
            for (n in 0 until body.count) body.part(n).let { canvas.drawPath(it.path, Paint().apply { color = Color(inks.getValue(it.ink)); isAntiAlias = true }) }
            canvas.restore()
        }
        val out = File("build/test-screenshots").apply { mkdirs() }
        File(out, "auditorium_people.png").writeBytes(Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}
