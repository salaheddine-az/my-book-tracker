package com.family.rawi.data

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.pow

/** The two colours a book lends the app: the field that fills the screen, and the accent for controls. */
object CoverColors {
    const val DEFAULT_FIELD = 0xFF103F41.toInt()
    const val DEFAULT_ACCENT = 0xFFFFB595.toInt()

    fun of(bmp: Bitmap): Pair<Int, Int> {
        val swatches = Palette.from(bmp).maximumColorCount(24).clearFilters().generate().swatches
        return pick(swatches.map { it.rgb to it.population })
    }

    fun pick(swatches: List<Pair<Int, Int>>): Pair<Int, Int> {
        if (swatches.isEmpty()) return DEFAULT_FIELD to DEFAULT_ACCENT
        val all = swatches.sumOf { it.second }.toFloat()
        class S(rgb: Int, pop: Int) {
            val hsl = FloatArray(3).also { ColorUtils.colorToHSL(rgb, it) }
            val share = pop / all
            /** How colourful it looks; HSL saturation alone overrates near-black and near-white. */
            val chroma = hsl[1] * (1 - abs(2 * hsl[2] - 1))
        }
        val s = swatches.map { S(it.first, it.second) }
        // Dark areas make better fields: they already look like a background on the cover.
        // Yellow turns to mud when darkened, so it is better kept for the accent.
        fun S.fit() = (share + .02f) * (chroma + .06f).pow(.8f) * (if (hsl[2] < .5f) 1.5f else 1f) * if (chroma > .15f && hsl[0] in 40f..75f) .3f else 1f
        val base = s.maxBy { it.fit() }
        val gray = base.chroma < .05f
        val field = hsl(base.hsl[0], if (gray) base.hsl[1].coerceAtMost(.10f) else base.hsl[1].coerceIn(.32f, .62f), .16f)

        fun apart(x: S) = abs(((x.hsl[0] - base.hsl[0] + 540) % 360) - 180) / 180f
        val pop = s.filter { it.chroma > .18f && it.hsl[2] > .25f }
            .maxByOrNull { it.share.pow(.35f) * it.chroma * (.35f + apart(it)) }
        val accent = when {
            pop != null -> lift(pop.hsl, field)
            gray -> hsl(38f, .45f, .84f)
            else -> hsl(base.hsl[0], .55f, .80f)
        }
        return field to accent
    }

    private fun lift(from: FloatArray, field: Int): Int {
        val s = from[1].coerceIn(.55f, 1f)
        var l = from[2].coerceIn(.66f, .82f)
        var c = hsl(from[0], s, l)
        while (l < .92f && ColorUtils.calculateContrast(c, field) < 6.0) { l += .02f; c = hsl(from[0], s, l) }
        return c
    }

    fun hsl(h: Float, s: Float, l: Float) = ColorUtils.HSLToColor(floatArrayOf(h, s, l))

    /** For books with no cover: a steady colour pair chosen from the title. */
    fun forTitle(title: String): Pair<Int, Int> {
        val pairs = listOf(184f to 19f, 262f to 42f, 158f to 42f, 352f to 32f, 216f to 28f, 300f to 48f, 28f to 40f, 200f to 58f)
        val (f, a) = pairs[Math.floorMod(title.hashCode(), pairs.size)]
        return hsl(f, .48f, .19f) to hsl(a, .92f, .78f)
    }

}
