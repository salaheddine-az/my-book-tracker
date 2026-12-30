package com.family.rawi

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.family.rawi.data.CoverColors
import com.family.rawi.ui.Tone
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class ColorTest {
    private fun contrast(a: Color, b: Color) = ColorUtils.calculateContrast(a.toArgb(), b.toArgb())

    @Test fun `text stays readable whatever the cover looks like`() {
        val r = Random(7)
        val fixed = listOf(emptyList(), listOf(-1 to 10), listOf(0xFF000000.toInt() to 10), listOf(0xFF808080.toInt() to 5, 0xFF0000FF.toInt() to 5), listOf(0xFFFFFF00.toInt() to 10))
        val random = List(400) { List(r.nextInt(1, 16)) { (r.nextInt() or 0xFF000000.toInt()) to r.nextInt(1, 5000) } }
        val titles = List(40) { CoverColors.forTitle("Book $it") }
        for ((field, accent) in (fixed + random).map(CoverColors::pick) + titles) {
            val t = Tone(Color(field), Color(accent))
            assertTrue(contrast(t.ink, t.field) >= 7)
            assertTrue(contrast(t.muted, t.field) >= 4.5)
            assertTrue(contrast(t.muted, t.deep) >= 4.5)
            assertTrue(contrast(t.dim, t.deep) >= 4.5)
            assertTrue(contrast(t.deep, t.accent) >= 4.5)
            assertTrue(contrast(t.accent, t.field) >= 4.5)
            assertTrue(contrast(t.ink, t.raised) >= 4.5)
        }
    }
}
