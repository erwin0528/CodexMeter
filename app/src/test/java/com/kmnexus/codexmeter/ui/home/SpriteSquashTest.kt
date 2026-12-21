package com.kmnexus.codexmeter.ui.home

import androidx.compose.ui.layout.ScaleFactor
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteSquashTest {
    @Test
    fun `drawn cats are never squashed more than five percent`() {
        for (activity in CatActivity.entries) {
            for (i in 0..100) {
                val s = spriteSquash(activity, i / 100f)
                assertTrue("$activity 高 ${s.scaleY}", abs(s.scaleY - 1f) <= LIMIT)
                assertTrue("$activity 寬 ${s.scaleX}", abs(s.scaleX - 1f) <= LIMIT)
            }
        }
    }

    @Test
    fun `take off stretches over several frames instead of one jump`() {
        val ease = SquashEase()
        val crouch = ScaleFactor(1f, 0.9f)
        val air = ScaleFactor(1f, 1.1f)
        repeat(60) { ease.advance(crouch, FRAME) }
        assertEquals(0.9f, ease.current.scaleY, 0.001f)
        ease.advance(air, FRAME)
        assertTrue("第一幀就跳過去了：${ease.current.scaleY}", ease.current.scaleY < 1f)
        repeat(12) { ease.advance(air, FRAME) }
        assertEquals(1.1f, ease.current.scaleY, 0.01f)
    }

    @Test
    fun `weird frame times never break the scale`() {
        val ease = SquashEase()
        for (dt in floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, -1f, 0f)) ease.advance(ScaleFactor(2f, 2f), dt)
        assertEquals(1f, ease.current.scaleY, 0f)
    }

    @Test
    fun `drawn cats keep only the ceiling flip from the outer layer`() {
        assertEquals(1f, CatStyle.CHUBBY.outerScaleY(0.86f), 0f)
        assertEquals(-1f, CatStyle.CHUBBY.outerScaleY(-1f), 0f)
        assertEquals(0.86f, CatStyle.ROUND.outerScaleY(0.86f), 0f)
    }

    private companion object {
        const val LIMIT = 0.0501f
        const val FRAME = 1f / 60f
    }
}
