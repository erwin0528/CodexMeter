package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteFrameTest {
    @Test
    fun `bowl looks follow the quota`() {
        assertEquals(BowlLook.EMPTY, bowlLook(0f))
        assertEquals(BowlLook.EMPTY, bowlLook(Float.NaN))
        assertEquals(BowlLook.SCRAPS, bowlLook(0.1f))
        assertEquals(BowlLook.LOW, bowlLook(0.3f))
        assertEquals(BowlLook.HALF, bowlLook(0.5f))
        assertEquals(BowlLook.FULL, bowlLook(0.8f))
        assertEquals(BowlLook.HEAPING, bowlLook(0.95f))
    }

    @Test
    fun `retired styles fall back to the round cat`() {
        // 手機裡還存著已經刪掉的畫風：回到預設貓，不能閃退
        listOf("ink", "sleek", "real_2d", "", null).forEach { assertEquals(CatStyle.ROUND, CatStyle.fromStorage(it)) }
        CatStyle.entries.forEach { assertEquals(it, CatStyle.fromStorage(it.storageValue)) }
    }

    @Test
    fun `drawn cats never pick a frame outside their sheet`() {
        val rnd = Random(5)
        val weird = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -5.3f, 0f, 1e9f)
        repeat(20_000) {
            val t = if (rnd.nextInt(10) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 1_000f
            val stride = if (rnd.nextInt(10) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 3f
            val activity = CatActivity.entries.random(rnd)
            val purring = rnd.nextBoolean()
            assertTrue(ChubbyFrame.pick(activity, stride, t, purring) in 0 until ChubbyFrame.COUNT)
            assertTrue(MaineCoonFrame.pick(activity, stride, t, purring) in 0 until MaineCoonFrame.COUNT)
        }
    }

    @Test
    fun `chubby walk goes through the four walk frames in order`() {
        val frames = (0 until 8).map { ChubbyFrame.pick(CatActivity.Walk, it / 8f + 0.01f, 0f, false) }
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3), frames)
        // 負的相位也要轉得回 0～3
        assertEquals(3, ChubbyFrame.pick(CatActivity.Walk, -0.05f, 0f, false))
    }

    @Test
    fun `maine coon walk goes through all eight frames in order`() {
        val frames = (0 until 8).map { MaineCoonFrame.pick(CatActivity.Walk, it / 8f + 0.01f, 0f, false) }
        assertEquals((0 until 8).toList(), frames)
    }

    @Test
    fun `every action looks different`() {
        // 阿蝕的要求：每個動作要分得出來，不能好幾個動作共用一張圖
        val actions = CatActivity.entries - CatActivity.Trot
        assertEquals(actions.size, actions.map { ChubbyFrame.pick(it, 0f, 0f, false) }.toSet().size)
        // 緬因貓少兩張：伸懶腰先用站姿、被拎借騰空
        val borrowed = setOf(CatActivity.Stretch, CatActivity.Dragged)
        val drawn = actions - borrowed
        assertEquals(drawn.size, drawn.map { MaineCoonFrame.pick(it, 0f, 0f, false) }.toSet().size)
    }

    @Test
    fun `petting only changes the face of a standing cat`() {
        // 開心表情畫的都是站姿：坐著、趴著、睡著被摸要維持原本的身形，不能突然站起來
        assertEquals(MaineCoonFrame.PET, MaineCoonFrame.pick(CatActivity.Stand, 0f, 0f, true))
        assertEquals(ChubbyFrame.HAPPY, ChubbyFrame.pick(CatActivity.Stand, 0f, 0f, true))
        (CatActivity.entries - CatActivity.Stand).forEach {
            assertEquals(MaineCoonFrame.pick(it, 0f, 0f, false), MaineCoonFrame.pick(it, 0f, 0f, true))
            assertEquals(ChubbyFrame.pick(it, 0f, 0f, false), ChubbyFrame.pick(it, 0f, 0f, true))
        }
    }

    @Test
    fun `maine coon stretch keeps its hind feet on the ground`() {
        // 落地那格後腳懸空，伸懶腰停 1.6 秒會像倒立
        assertEquals(MaineCoonFrame.STAND, MaineCoonFrame.pick(CatActivity.Stretch, 0f, 0f, false))
    }

    @Test
    fun `chubby cat poses`() {
        assertEquals(ChubbyFrame.SLEEP, ChubbyFrame.pick(CatActivity.Sleep, 0f, 0f, false))
        assertEquals(ChubbyFrame.EAT, ChubbyFrame.pick(CatActivity.Eat, 0f, 0f, false))
        assertEquals(ChubbyFrame.STAND, ChubbyFrame.pick(CatActivity.Stand, 0f, 0f, false))
        assertEquals(ChubbyFrame.SIT, ChubbyFrame.pick(CatActivity.Sit, 0f, 1f, false))
        // 站著偶爾笑一下；坐著不笑，因為笑臉那張是站姿
        assertEquals(ChubbyFrame.HAPPY, ChubbyFrame.pick(CatActivity.Stand, 0f, 5.5f, false))
        assertEquals(ChubbyFrame.SIT, ChubbyFrame.pick(CatActivity.Sit, 0f, 5.5f, false))
    }

    @Test
    fun `each sprite style picks its own sheet and dark black cat glows`() {
        assertEquals(SpriteSheet.CHUBBY_ORANGE, spriteSheetFor(CatStyle.CHUBBY, black = false, dark = true))
        assertEquals(SpriteSheet.CHUBBY_BLACK, spriteSheetFor(CatStyle.CHUBBY, black = true, dark = false))
        assertEquals(SpriteSheet.CHUBBY_OUTLINE_DARK, spriteSheetFor(CatStyle.CHUBBY, black = true, dark = true))
        assertEquals(SpriteSheet.MAINE_COON_BROWN, spriteSheetFor(CatStyle.MAINE_COON, black = false, dark = true))
        assertEquals(SpriteSheet.MAINE_COON_SILVER, spriteSheetFor(CatStyle.MAINE_COON, black = true, dark = true))
        assertEquals(null, spriteSheetFor(CatStyle.ROUND, black = false, dark = false))
        assertEquals(CatStyle.CHUBBY, CatStyle.fromStorage("chubby"))
    }

    @Test
    fun `alt poses only replace still poses of the chubby sheet`() {
        assertEquals(ChubbyFrame.COUNT, ChubbyFrame.alt(ChubbyFrame.STAND))
        assertEquals(ChubbyFrame.COUNT_WITH_ALT - 1, ChubbyFrame.alt(ChubbyFrame.TAP))
        // 走路格沒有備用版
        (0 until ChubbyFrame.WALK_FRAMES).forEach { assertEquals(it, ChubbyFrame.alt(it)) }
        (0 until ChubbyFrame.COUNT).forEach { assertTrue(ChubbyFrame.alt(it) in 0 until ChubbyFrame.COUNT_WITH_ALT) }
        assertTrue(SpriteSheet.CHUBBY_OUTLINE_DARK.altPoses)
        assertFalse(SpriteSheet.CHUBBY_ORANGE.altPoses)
    }

    @Test
    fun `pose change fades the old frame out`() {
        val blend = PoseBlend(Random(1))
        assertNull(blend.show(ChubbyFrame.SIT, CatActivity.Sit, 0f))
        assertEquals(ChubbyFrame.SIT to 1f, blend.show(ChubbyFrame.HAPPY, CatActivity.Sit, 1f))
        val mid = blend.show(ChubbyFrame.HAPPY, CatActivity.Sit, 1.07f)
        assertEquals(ChubbyFrame.SIT, mid?.first)
        assertEquals(0.5f, mid!!.second, 0.01f)
        assertNull(blend.show(ChubbyFrame.HAPPY, CatActivity.Sit, 1.2f))
    }

    @Test
    fun `walk frames swap instantly and nothing fades with animations off`() {
        val walking = PoseBlend(Random(1))
        walking.show(0, CatActivity.Walk, 0f)
        assertNull(walking.show(1, CatActivity.Walk, 0.1f))
        val still = PoseBlend(Random(1))
        still.show(ChubbyFrame.SIT, CatActivity.Sit, 0f, animated = false)
        assertNull(still.show(ChubbyFrame.HAPPY, CatActivity.Sit, 0f, animated = false))
    }

    @Test
    fun `stopping after a walk sometimes picks the alt set`() {
        val blend = PoseBlend(Random(7))
        val seen = mutableSetOf<Boolean>()
        repeat(40) {
            blend.update(CatActivity.Walk, hasAlt = true)
            blend.update(CatActivity.Sit, hasAlt = true)
            seen += blend.useAlt
        }
        assertEquals(setOf(true, false), seen)
        blend.update(CatActivity.Sit, hasAlt = false)
        assertFalse(blend.useAlt)
    }
}
