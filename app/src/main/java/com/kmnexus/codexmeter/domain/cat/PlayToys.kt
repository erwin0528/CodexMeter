package com.kmnexus.codexmeter.domain.cat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 帳號／設定頁地上的玩具。
 * - YARN 毛線球、FISH 小魚玩具：照 [YarnBall] 的重力彈跳、滾到停。
 * - FEATHER 羽毛：用 [FeatherFloat] 輕飄飄左右晃著掉下來，貓會跳起來撲。
 */
enum class ToyKind { YARN, FISH, FEATHER }

/** 這個玩具怎麼往前算一步（t 是玩具自己的計時，羽毛拿來排左右晃）。 */
fun ToyKind.step(s: YarnState, dtSec: Float, t: Float, b: RoamBounds): YarnState = when (this) {
    ToyKind.YARN, ToyKind.FISH -> YarnBall.step(s, dtSec, b)
    ToyKind.FEATHER -> FeatherFloat.step(s, dtSec, t, b)
}

/** 羽毛：重力很小、空氣阻力很大、掉落有速度上限，在空中會左右晃。座標規則跟 [FreeRoam] 一樣（左上角、dp）。 */
object FeatherFloat {
    private const val GRAVITY = 220f
    private const val MAX_FALL = 70f
    private const val AIR_DRAG = 1.6f
    private const val FLOOR_FRICTION = 4f
    private const val SWAY_SPEED = 26f
    private const val SWAY_HZ = 0.9f
    private const val WALL_BOUNCE = 0.5f
    private const val CEILING_BOUNCE = 0.3f
    private const val STOP_SPEED = 6f
    private const val MAX_SPEED = 900f

    fun step(s: YarnState, dtSec: Float, t: Float, b: RoamBounds): YarnState {
        val dt = FreeRoam.safeDt(dtSec)
        val drag = (1f - AIR_DRAG * dt).coerceIn(0f, 1f)
        var vx = s.vx.finiteOr(0f).coerceIn(-MAX_SPEED, MAX_SPEED) * drag
        var vy = (s.vy.finiteOr(0f).coerceIn(-MAX_SPEED, MAX_SPEED) * drag + GRAVITY * dt).coerceAtMost(MAX_FALL)
        val y0 = s.y.finiteOr(b.floorY)
        val sway = if (y0 < b.floorY && t.isFinite()) sin(t * SWAY_HZ * 2f * PI.toFloat()) * SWAY_SPEED else 0f
        var x = s.x.finiteOr(b.minX) + (vx + sway) * dt
        var y = y0 + vy * dt
        if (x <= b.minX || x >= b.maxX) {
            x = x.coerceIn(b.minX, b.maxX)
            vx = -vx * WALL_BOUNCE
        }
        if (y <= b.topY) {
            y = b.topY
            vy = abs(vy) * CEILING_BOUNCE
        }
        if (y >= b.floorY) {
            // 羽毛落地不會彈，在地上滑一下就停
            y = b.floorY
            vy = 0f
            vx *= (1f - FLOOR_FRICTION * dt).coerceIn(0f, 1f)
            if (abs(vx) < STOP_SPEED) vx = 0f
        }
        return YarnState(x.coerceIn(b.minX, b.maxX), y.coerceIn(b.topY, b.floorY), vx, vy)
    }

    private fun Float.finiteOr(fallback: Float) = if (isFinite()) this else fallback
}
