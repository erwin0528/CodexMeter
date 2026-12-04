// 檔名用 SideCatPose 跟 SideCatArt 成對；裡面的型別叫 SidePose 比較短
// 這個檔案是各種姿勢在 64×44 畫布上的骨架座標；取成常數只會變成 POSE_SIT_HIP_X，反而看不出貓長怎樣
@file:Suppress("MagicNumber", "MatchingDeclarationName")

package com.kmnexus.codexmeter.ui.home

import androidx.compose.ui.geometry.Offset
import com.kmnexus.codexmeter.domain.cat.CatActivity

/**
 * 側面 2D 貓的一個姿勢，全部是可以內插的數字：兩個姿勢之間用 [lerp] 慢慢過去，
 * 貓從坐到趴、從走到停，身體是「流」過去的，不會一格一格跳。
 * 座標在 64×44 的畫布上，貓面向右，地面在 y = 42。
 */
internal data class SidePose(
    val hip: Offset,
    val shoulder: Offset,
    val hipR: Float,
    val chestR: Float,
    val waistR: Float,
    val head: Offset,
    /** 頭的傾斜角度（度），正的＝低頭。 */
    val headTilt: Float,
    /** 前腳、後腳的腳掌相對肩膀／屁股的位置（站姿的時候大約在正下方 16 單位）。 */
    val frontFoot: Offset,
    val rearFoot: Offset,
    /** 腳露出來多少：0＝收在肚子下面（母雞蹲、蜷著睡）。 */
    val legShow: Float,
    /** 走路步伐幅度：0＝不走，1＝散步，1.5＝小跑。 */
    val gait: Float,
    /** 尾巴根部的角度（度，0＝水平往後、90＝直直往上、負的＝往下垂）與沿著尾巴累加的彎度。 */
    val tailBase: Float,
    val tailCurl: Float,
    val tailSway: Float,
    val eyesOpen: Float,
    /** 耳朵往後壓（跳、被拎起來的時候）。 */
    val earsBack: Float,
    /** 近側前腳舉到嘴邊（理毛）。 */
    val pawRaise: Float,
    /** 呼吸起伏的幅度。 */
    val breath: Float,
) {
    fun lerp(to: SidePose, f: Float): SidePose {
        fun l(a: Float, b: Float) = a + (b - a) * f
        fun o(a: Offset, b: Offset) = Offset(l(a.x, b.x), l(a.y, b.y))
        return SidePose(
            hip = o(hip, to.hip),
            shoulder = o(shoulder, to.shoulder),
            hipR = l(hipR, to.hipR),
            chestR = l(chestR, to.chestR),
            waistR = l(waistR, to.waistR),
            head = o(head, to.head),
            headTilt = l(headTilt, to.headTilt),
            frontFoot = o(frontFoot, to.frontFoot),
            rearFoot = o(rearFoot, to.rearFoot),
            legShow = l(legShow, to.legShow),
            gait = l(gait, to.gait),
            tailBase = l(tailBase, to.tailBase),
            tailCurl = l(tailCurl, to.tailCurl),
            tailSway = l(tailSway, to.tailSway),
            eyesOpen = l(eyesOpen, to.eyesOpen),
            earsBack = l(earsBack, to.earsBack),
            pawRaise = l(pawRaise, to.pawRaise),
            breath = l(breath, to.breath),
        )
    }

    companion object {
        private val STAND = SidePose(
            hip = Offset(20f, 27.5f), shoulder = Offset(39f, 27f),
            hipR = 8.6f, chestR = 8.4f, waistR = 7.2f,
            head = Offset(47.5f, 17f), headTilt = 0f,
            frontFoot = Offset(0.5f, 14.5f), rearFoot = Offset(-0.5f, 13.8f), legShow = 1f, gait = 0f,
            tailBase = 40f, tailCurl = -35f, tailSway = 8f,
            eyesOpen = 1f, earsBack = 0f, pawRaise = 0f, breath = 0.4f,
        )

        private val WALK = STAND.copy(
            head = Offset(48.5f, 18.5f), headTilt = 4f, gait = 1f,
            tailBase = 62f, tailCurl = -42f, tailSway = 6f, breath = 0f,
        )

        private val TROT = WALK.copy(
            hip = Offset(19f, 28f), shoulder = Offset(40f, 27.5f), head = Offset(49.5f, 19.5f),
            gait = 1.5f, tailBase = 25f, tailCurl = -10f, tailSway = 4f,
        )

        private val SIT = STAND.copy(
            hip = Offset(22f, 32f), shoulder = Offset(33f, 20f),
            hipR = 10.5f, chestR = 7.6f, waistR = 7f,
            head = Offset(37f, 8.5f), headTilt = -2f,
            frontFoot = Offset(2.5f, 22f), rearFoot = Offset(9f, 9f),
            tailBase = -8f, tailCurl = 70f, tailSway = 3f, breath = 0.6f,
        )

        private val LOAF = STAND.copy(
            hip = Offset(20f, 33f), shoulder = Offset(39f, 33f),
            hipR = 9f, chestR = 9f, waistR = 8.6f,
            head = Offset(47f, 24.5f), headTilt = 2f,
            legShow = 0f, tailBase = -12f, tailCurl = 60f, tailSway = 1.5f,
            eyesOpen = 0.55f, breath = 0.8f,
        )

        private val LIE = STAND.copy(
            hip = Offset(17f, 35.5f), shoulder = Offset(41f, 35f),
            hipR = 7.5f, chestR = 7f, waistR = 6.2f,
            head = Offset(51f, 31f), headTilt = 14f,
            frontFoot = Offset(11f, 6f), rearFoot = Offset(-11f, 5f), legShow = 0.85f,
            tailBase = -14f, tailCurl = 15f, tailSway = 4f, eyesOpen = 0.35f, breath = 0.9f,
        )

        private val SLEEP = LOAF.copy(
            hip = Offset(27f, 35f), shoulder = Offset(38f, 35.5f),
            hipR = 9.5f, chestR = 8.6f, waistR = 8.4f,
            head = Offset(42f, 33.5f), headTilt = 32f,
            tailBase = -25f, tailCurl = 150f, tailSway = 0f, eyesOpen = 0f, breath = 1f,
        )

        private val GROOM = SIT.copy(
            head = Offset(39f, 11f), headTilt = 22f, pawRaise = 1f, eyesOpen = 0.3f, tailSway = 5f,
        )

        private val STRETCH = STAND.copy(
            hip = Offset(18f, 21f), shoulder = Offset(41f, 32f),
            hipR = 7.6f, chestR = 7.4f, waistR = 6f,
            head = Offset(51f, 27f), headTilt = -12f,
            frontFoot = Offset(13f, 9f), rearFoot = Offset(0f, 21f),
            tailBase = 75f, tailCurl = -15f, tailSway = 2f, eyesOpen = 0.25f, breath = 0f,
        )

        private val CROUCH = STAND.copy(
            hip = Offset(20f, 30.5f), shoulder = Offset(41f, 31.5f),
            head = Offset(50f, 23f), headTilt = -6f,
            frontFoot = Offset(2f, 10.5f), rearFoot = Offset(3f, 11.5f),
            tailBase = 4f, tailCurl = 6f, tailSway = 10f, earsBack = 0.3f, breath = 0f,
        )

        private val AIR = STAND.copy(
            hip = Offset(17f, 26f), shoulder = Offset(43f, 20f),
            hipR = 7.4f, chestR = 7.4f, waistR = 5.8f,
            head = Offset(52f, 12f), headTilt = -8f,
            frontFoot = Offset(12f, 7f), rearFoot = Offset(-13f, 8f),
            tailBase = 8f, tailCurl = 10f, tailSway = 2f, earsBack = 0.7f, breath = 0f,
        )

        private val FALL = AIR.copy(
            hip = Offset(19f, 22f), shoulder = Offset(42f, 25f),
            head = Offset(51f, 17f), headTilt = 6f,
            frontFoot = Offset(4f, 14f), rearFoot = Offset(-3f, 13f),
            tailBase = 50f, tailCurl = -20f, earsBack = 0.4f,
        )

        private val LAND = CROUCH.copy(head = Offset(50f, 21f), tailBase = 20f, earsBack = 0f)

        /** 被拎著後頸：身體垂下來、四腳晃晃、尾巴下垂，一臉「好啦隨便你」。 */
        private val DRAGGED = STAND.copy(
            hip = Offset(29f, 33f), shoulder = Offset(32f, 16f),
            hipR = 7.6f, chestR = 7.4f, waistR = 6f,
            head = Offset(36f, 6.5f), headTilt = 10f,
            frontFoot = Offset(3f, 10f), rearFoot = Offset(2f, 8f),
            tailBase = -95f, tailCurl = 20f, tailSway = 6f, eyesOpen = 0.45f, earsBack = 0.5f, breath = 0f,
        )

        /** 掉落中（往下的速度夠大）跟往上跳用不同的姿勢：上升時伸展、下降時腳往下準備著地。 */
        // 一個動作對一個姿勢的對照表，分支多是因為動作本來就多
        @Suppress("CyclomaticComplexMethod")
        fun of(activity: CatActivity, falling: Boolean): SidePose = when (activity) {
            CatActivity.Stand -> STAND
            CatActivity.Walk -> WALK
            CatActivity.Trot -> TROT
            CatActivity.Sit -> SIT
            CatActivity.Loaf -> LOAF
            CatActivity.Lie -> LIE
            CatActivity.Sleep -> SLEEP
            CatActivity.Groom -> GROOM
            CatActivity.Stretch -> STRETCH
            CatActivity.Crouch -> CROUCH
            CatActivity.Air -> if (falling) FALL else AIR
            CatActivity.Land -> LAND
            CatActivity.Dragged -> DRAGGED
        }
    }
}
