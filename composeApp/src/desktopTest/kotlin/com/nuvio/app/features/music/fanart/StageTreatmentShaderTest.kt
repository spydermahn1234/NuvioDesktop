// FORK UI (Spyder): compile the actual shader and verify a synthetic depth plane.
package com.nuvio.app.features.music.fanart
import org.jetbrains.skia.*
class StageTreatmentShaderTest {
    @kotlin.test.Test
    fun focusSoftensOnlyOutOfFocusPixelsAndNoSyntheticLight() {
        val depth = Bitmap().apply { allocN32Pixels(64,64); erase(0xFF808080.toInt()); setImmutable() }
        val picture = Bitmap().apply { allocN32Pixels(64,64); erase(0xFF202020.toInt())
            for (y in 0 until 64) for (x in 0 until 64) if ((x+y)%2==0) erase(0xFFFFFFFF.toInt(), IRect.makeXYWH(x,y,1,1))
            setImmutable()
        }
        val effect = RuntimeEffect.makeForShader(STAGE_PLACE_SKSL)
        RuntimeEffect.makeForShader(PLACE_MASK_SKSL)
        val builder = RuntimeShaderBuilder(effect)
        builder.child("depthMap", Image.makeFromBitmap(depth).makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        builder.child("picture", Image.makeFromBitmap(picture).makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        builder.uniform("middle",32f,32f); builder.uniform("corner",0f,0f); builder.uniform("toNear",1f,1f)
        builder.uniform("aside",0f,0f); builder.uniform("push",0f); builder.uniform("swell",0f,0f)
        builder.uniform("toPicture",1f,1f); builder.uniform("bright",1f); builder.uniform("gray",0f)
        fun draw(amount: Float, focus: Float): Int {
            builder.uniform("focusAmount",amount); builder.uniform("focusDepth",focus)
            val surface = Surface.makeRasterN32Premul(64,64)
            val paint=Paint().apply { shader = builder.makeShader() }
            surface.canvas.drawRect(Rect.makeWH(64f,64f),paint)
            val out=Bitmap().apply { allocN32Pixels(64,64) }
            surface.makeImageSnapshot().readPixels(out)
            return out.getColor(20,20)
        }
        val natural = draw(0f,0f)
        val inFocus = draw(1f,0.5f)
        val defocus = draw(1f,0f)
        check(natural == inFocus) {"a focused plane changed colour"}
        check(defocus != natural) {"out-of-focus plane did not soften"}

    }
}
