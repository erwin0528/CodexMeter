package com.kmnexus.codexmeter.domain.cat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayToysTest {
    private val bounds = RoamBounds(0f, 300f, 0f, 600f)

    @Test
    fun `feather falls much slower than yarn`() {
        var feather = YarnState(x = 150f, y = 0f)
        var yarn = YarnState(x = 150f, y = 0f)
        repeat(60) { i ->
            feather = ToyKind.FEATHER.step(feather, 1f / 60, i / 60f, bounds)
            yarn = ToyKind.YARN.step(yarn, 1f / 60, i / 60f, bounds)
        }
        assertTrue("feather ${feather.y} yarn ${yarn.y}", feather.y < yarn.y / 3)
        assertTrue(feather.vy <= 70f)
    }

    @Test
    fun `feather sways sideways while airborne and comes to rest on the floor`() {
        var s = YarnState(x = 150f, y = 100f)
        var minX = s.x
        var maxX = s.x
        var t = 0f
        repeat(60 * 20) {
            s = ToyKind.FEATHER.step(s, 1f / 60, t, bounds)
            t += 1f / 60
            minX = minOf(minX, s.x)
            maxX = maxOf(maxX, s.x)
        }
        assertTrue("sway ${maxX - minX}", maxX - minX > 5f)
        assertTrue(YarnBall.resting(s, bounds))
    }

    @Test
    fun `feather stays in bounds and survives garbage input`() {
        val weird = listOf(
            YarnState(Float.NaN, Float.NaN, Float.NaN, Float.NaN),
            YarnState(-50f, -50f, -5_000f, -5_000f),
            YarnState(900f, 900f, 5_000f, 5_000f),
        )
        weird.forEach { start ->
            var s = start
            repeat(200) { s = FeatherFloat.step(s, 1f / 60, Float.NaN, bounds) }
            assertTrue(s.x in bounds.minX..bounds.maxX)
            assertTrue(s.y in bounds.topY..bounds.floorY)
        }
    }

    @Test
    fun `fish toy bounces like the yarn ball`() {
        val start = YarnState(x = 100f, y = 0f, vx = 200f)
        assertEquals(YarnBall.step(start, 0.016f, bounds), ToyKind.FISH.step(start, 0.016f, 3f, bounds))
    }
}
