package com.kmnexus.codexmeter.domain.cat

import kotlin.math.abs
import kotlin.math.sqrt

/** 帳號、設定頁上那些小遊戲的規則（搖手機、毛線球、鬼抓人、一起呼嚕）。都是純計算，好測。 */
object CatPlay {
    const val SHAKE_COOLDOWN_MS = 15_000L
    const val POUNCE_COOLDOWN_MS = 600L
    const val SYNC_PURR_WINDOW_MS = 1_500L

    /** 超過約 2.6 倍重力才算「搖」，走路、放口袋晃一下都不會觸發。 */
    private const val SHAKE_G = 2.6f
    private const val EARTH_G = 9.81f

    /**
     * 冷卻是否結束。last 是 null（從沒發生過）時一定可以：第一次搖手機一定有反應。
     * 時鐘倒退（last 在未來）也當作可以，免得改時間後永遠卡住。
     */
    fun cooldownOver(lastMs: Long?, nowMs: Long, windowMs: Long): Boolean =
        lastMs == null || nowMs < lastMs || nowMs - lastMs >= windowMs

    fun isShake(x: Float, y: Float, z: Float): Boolean {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return false
        return sqrt(x * x + y * y + z * z) / EARTH_G > SHAKE_G
    }

    /** 兩隻貓的呼嚕前後差不到 1.5 秒＝同步呼嚕。 */
    fun isSyncPurr(otherPurrMs: Long?, nowMs: Long): Boolean =
        otherPurrMs != null && abs(nowMs - otherPurrMs) <= SYNC_PURR_WINDOW_MS

    /** 鬼抓人要先當上「好朋友」才會玩；剛認識的室友不會追著對方跑。 */
    fun canPlayTag(bond: CatBond): Boolean = bond.allowsGrooming
}

/** 地上的毛線球：可以甩、會彈、會滾到停。座標規則跟 [FreeRoam] 一樣（左上角、dp）。 */
data class YarnState(val x: Float = 0f, val y: Float = 0f, val vx: Float = 0f, val vy: Float = 0f)

object YarnBall {
    private const val GRAVITY = 1400f
    private const val BOUNCE = 0.5f
    private const val ROLL_FRICTION = 2.2f
    private const val STOP_SPEED = 8f
    private const val MAX_SPEED = 1200f
    private const val STOP_BOUNCE = 120f

    fun step(s: YarnState, dtSec: Float, b: RoamBounds): YarnState {
        val dt = FreeRoam.safeDt(dtSec)
        var vx = s.vx.finiteOr(0f).coerceIn(-MAX_SPEED, MAX_SPEED)
        var vy = (s.vy.finiteOr(0f) + GRAVITY * dt).coerceIn(-MAX_SPEED, MAX_SPEED)
        var x = s.x.finiteOr(b.minX) + vx * dt
        var y = s.y.finiteOr(b.floorY) + vy * dt
        if (x <= b.minX || x >= b.maxX) {
            x = x.coerceIn(b.minX, b.maxX)
            vx = -vx * BOUNCE
        }
        if (y <= b.topY) {
            y = b.topY
            vy = abs(vy) * BOUNCE
        }
        if (y >= b.floorY) {
            y = b.floorY
            // 落地速度太小就不再彈：不然每幀的重力會讓它在地上永遠抖
            vy = if (abs(vy) > STOP_BOUNCE) -abs(vy) * BOUNCE else 0f
            // 在地上滾：慢慢停下來
            vx *= (1f - ROLL_FRICTION * dt).coerceIn(0f, 1f)
            if (abs(vx) < STOP_SPEED) vx = 0f
        }
        return YarnState(x.coerceIn(b.minX, b.maxX), y.coerceIn(b.topY, b.floorY), vx, vy)
    }

    /** 停在地上不動了：可以不用每幀計算。 */
    fun resting(s: YarnState, b: RoamBounds): Boolean = s.vx == 0f && s.vy == 0f && s.y >= b.floorY

    fun flick(s: YarnState, vx: Float, vy: Float): YarnState =
        s.copy(
            vx = vx.finiteOr(0f).coerceIn(-MAX_SPEED, MAX_SPEED),
            vy = vy.finiteOr(0f).coerceIn(-MAX_SPEED, MAX_SPEED),
        )

    private fun Float.finiteOr(fallback: Float) = if (isFinite()) this else fallback
}
