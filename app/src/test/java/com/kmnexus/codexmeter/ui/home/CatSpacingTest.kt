package com.kmnexus.codexmeter.ui.home

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatSpacingTest {
    private val maxX = 200f

    @Test
    fun `ginger stops short of the black cat's position or target, whichever is nearer`() {
        assertEquals(maxX, CatSpacing.gingerLimit(maxX, null, null))
        assertEquals(150f - CatSpacing.MIN_GAP, CatSpacing.gingerLimit(maxX, 150f, 180f))
        assertEquals(100f - CatSpacing.MIN_GAP, CatSpacing.gingerLimit(maxX, 150f, 100f))
        // 黑貓貼在最左邊：橘貓只能待在家
        assertEquals(0f, CatSpacing.gingerLimit(maxX, 10f, 10f))
    }

    @Test
    fun `black cat (mirrored) keeps its distance from ginger's position or target`() {
        assertEquals(maxX - (50f + CatSpacing.MIN_GAP), CatSpacing.blackLimit(maxX, 20f, 50f))
        assertEquals(0f, CatSpacing.blackLimit(maxX, maxX, maxX))
    }

    @Test
    fun `random walks planned with these limits never overlap`() {
        // 模擬兩隻貓輪流排路線：每次出發都尊重對方的「位置＋目標」，就不會穿過去
        val random = Random(7)
        var ginger = 0f
        var blackMirror = 0f
        repeat(2_000) { turn ->
            if (turn % 2 == 0) {
                val limit = CatSpacing.gingerLimit(maxX, maxX - blackMirror, maxX - blackMirror)
                ginger = minOf(CatWalkPlanner.next(random, ginger, minOf(maxX, limit)).targetX, limit)
            } else {
                val limit = CatSpacing.blackLimit(maxX, ginger, ginger)
                blackMirror = minOf(CatWalkPlanner.next(random, blackMirror, minOf(maxX, limit)).targetX, limit)
            }
            val gap = (maxX - blackMirror) - ginger
            assertTrue("gap $gap at turn $turn", gap >= CatSpacing.MIN_GAP - 0.01f)
        }
    }

    @Test
    fun `close enough to groom`() {
        assertTrue(CatSpacing.closeEnough(10f, 10f + CatSpacing.MIN_GAP + 5f))
        assertFalse(CatSpacing.closeEnough(10f, 100f))
    }
}
