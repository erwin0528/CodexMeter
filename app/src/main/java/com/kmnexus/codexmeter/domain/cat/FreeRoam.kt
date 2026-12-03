package com.kmnexus.codexmeter.domain.cat

import kotlin.math.abs
import kotlin.random.Random

/** 貓可以活動的範圍（左上角座標，單位 dp）。建構時就把「右邊界 < 左邊界」這種壞值修掉。 */
class RoamBounds(val minX: Float, maxX: Float, val topY: Float, floorY: Float) {
    val maxX: Float = maxX.coerceAtLeast(minX)
    val floorY: Float = floorY.coerceAtLeast(topY)
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (floorY - topY).coerceAtLeast(1f)
}

/** 貓在做什麼。決定怎麼動、也決定畫的時候怎麼轉、怎麼壓扁。 */
enum class RoamMotion {
    Idle, Walk, Sprint, JumpPrep, Air, Land,
    ClimbLeft, ClimbRight, PeekLeft, PeekRight, Ceiling,
    Dragged, Sleep,
    ;

    /** 這些狀態下貓是靜止的，可以不用每幀計算，等計時器到了再醒來。 */
    val isResting: Boolean get() = this == Idle || this == Sleep || this == PeekLeft || this == PeekRight
}

data class RoamState(
    val x: Float = 0f,
    val y: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facingRight: Boolean = true,
    val motion: RoamMotion = RoamMotion.Idle,
    /** 這個動作還要持續多久（秒）。 */
    val timer: Float = 2f,
) {
    fun clamped(b: RoamBounds): RoamState = copy(x = x.coerceIn(b.minX, b.maxX), y = y.coerceIn(b.topY, b.floorY))
}

/**
 * 全畫面自由活動的貓：地板散步、衝刺、跳、撞牆可能爬牆、爬到頂走天花板、掉下來。
 * 純計算、不碰畫面，所以能拿上千組隨機輸入檢查「位置永遠有限、永遠在範圍內」。
 *
 * 不變量：輸入的 dt 不管是 NaN、無限大還是負的，都當成 0～0.05 秒處理；
 * 輸出的位置一律夾回範圍內、速度一律是有限數。
 */
@Suppress("TooManyFunctions") // 狀態機每個狀態一個小函式；拆到兩個檔反而要跳著看才懂誰接誰
object FreeRoam {
    private const val GRAVITY = 1550f
    private const val WALK = 70f
    private const val SPRINT = 160f
    private const val CLIMB = 90f
    private const val CEILING = 55f
    private const val MAX_DT = 0.05f
    private const val WALL_GRAB_CHANCE = 0.45f
    private const val CLIMB_CHANCE = 0.5f
    private const val PEEK_CHANCE = 0.55f
    private const val HIGH_FRACTION = 0.18f
    private const val BOUNCE = 0.55f
    private const val LAND_SECONDS = 0.15f
    private const val PREP_SECONDS = 0.15f

    fun safeDt(dtSec: Float): Float = if (dtSec.isFinite()) dtSec.coerceIn(0f, MAX_DT) else 0f

    /**
     * 往前算一小步。
     * @param otherX 另一隻貓的 x（同一層地板才會互相讓路）；沒有就 null。
     * @param sleeping 該睡了：在空中先掉下來，落地就趴著不動。
     */
    @Suppress("LongParameterList") // 一步模擬需要的環境都在這，包成物件只是多一層
    fun step(
        state: RoamState,
        dtSec: Float,
        bounds: RoamBounds,
        random: Random,
        otherX: Float? = null,
        minGap: Float = 0f,
        sleeping: Boolean = false,
        restX: Float? = null,
    ): RoamState {
        val dt = safeDt(dtSec)
        val s = state.clamped(bounds)
        val next = when {
            s.motion == RoamMotion.Dragged -> s
            sleeping -> settleToSleep(s, dt, bounds, restX)
            else -> move(s, dt, bounds, random, otherX, minGap)
        }
        return next.finite().clamped(bounds)
    }

    @Suppress("LongParameterList") // 同 step
    private fun move(s: RoamState, dt: Float, b: RoamBounds, random: Random, otherX: Float?, minGap: Float): RoamState {
        val timer = s.timer - dt
        return when (s.motion) {
            RoamMotion.Idle, RoamMotion.Sleep, RoamMotion.Dragged ->
                if (timer <= 0f) pickFloorAction(s, b, random) else s.copy(y = b.floorY, timer = timer)
            RoamMotion.Walk, RoamMotion.Sprint -> walk(s, dt, timer, b, random, otherX, minGap)
            RoamMotion.JumpPrep -> if (timer <= 0f) leap(s, random) else s.copy(timer = timer)
            RoamMotion.Air -> air(s, dt, b, random, allowWallGrab = true)
            RoamMotion.Land ->
                if (timer <= 0f) settle(s, b, random) else s.copy(timer = timer)
            RoamMotion.ClimbLeft, RoamMotion.ClimbRight -> climb(s, dt, timer, b, random)
            RoamMotion.PeekLeft, RoamMotion.PeekRight ->
                if (timer <= 0f) leapOffWall(s, s.motion == RoamMotion.PeekLeft, random) else s.copy(timer = timer)
            RoamMotion.Ceiling -> ceiling(s, dt, timer, b)
        }
    }

    @Suppress("LongParameterList") // 同 step
    private fun walk(
        s: RoamState,
        dt: Float,
        timer: Float,
        b: RoamBounds,
        random: Random,
        otherX: Float?,
        minGap: Float,
    ): RoamState {
        val nx = s.x + s.vx * dt
        // 快撞到另一隻：停下來（或偶爾跳過去）
        val closing = otherX != null && abs(nx - otherX) < minGap && abs(nx - otherX) < abs(s.x - otherX)
        return when {
            closing && random.nextFloat() < JUMP_OVER_CHANCE ->
                s.copy(vx = 0f, motion = RoamMotion.JumpPrep, timer = PREP_SECONDS)
            closing -> s.copy(vx = 0f, motion = RoamMotion.Idle, timer = idleSeconds(random))
            nx <= b.minX -> wallHit(s.copy(x = b.minX), left = true, random, b)
            nx >= b.maxX -> wallHit(s.copy(x = b.maxX), left = false, random, b)
            timer <= 0f -> s.copy(x = nx, vx = 0f, motion = RoamMotion.Idle, timer = idleSeconds(random))
            else -> s.copy(x = nx, y = b.floorY, timer = timer)
        }
    }

    /**
     * 走到牆邊：一半機率開始爬，否則轉頭往回走。
     * 爬多久照牆高算：大約一半的時候會爬到頂、轉去走天花板，其他時候爬到一半停下來探頭。
     */
    private fun wallHit(s: RoamState, left: Boolean, random: Random, b: RoamBounds): RoamState =
        if (random.nextFloat() < CLIMB_CHANCE) {
            s.copy(
                vx = 0f,
                vy = -CLIMB,
                facingRight = left,
                motion = if (left) RoamMotion.ClimbLeft else RoamMotion.ClimbRight,
                timer = b.height / CLIMB * (CLIMB_MIN_FRACTION + random.nextFloat() * CLIMB_EXTRA_FRACTION),
            )
        } else {
            s.copy(vx = if (left) abs(s.vx) else -abs(s.vx), facingRight = left)
        }

    private fun climb(s: RoamState, dt: Float, timer: Float, b: RoamBounds, random: Random): RoamState {
        val left = s.motion == RoamMotion.ClimbLeft
        val ny = s.y + s.vy * dt
        return when {
            ny <= b.topY -> s.copy(
                y = b.topY,
                vx = if (left) CEILING else -CEILING,
                vy = 0f,
                facingRight = left,
                motion = RoamMotion.Ceiling,
                timer = CEILING_MIN_SECONDS + random.nextFloat() * CEILING_EXTRA_SECONDS,
            )
            ny >= b.floorY -> s.copy(y = b.floorY, vy = 0f, motion = RoamMotion.Land, timer = LAND_SECONDS)
            timer <= 0f && random.nextFloat() < PEEK_CHANCE -> s.copy(
                y = ny,
                vy = 0f,
                motion = if (left) RoamMotion.PeekLeft else RoamMotion.PeekRight,
                timer = PEEK_MIN_SECONDS + random.nextFloat() * PEEK_EXTRA_SECONDS,
            )
            timer <= 0f -> leapOffWall(s.copy(y = ny), left, random)
            else -> s.copy(y = ny, timer = timer)
        }
    }

    /**
     * 天花板倒著走。只有「朝牆走、而且到了牆」才掉下來：剛從左牆爬上來時 x 就在左端、
     * 但正往右走，不能一上來就因為 x 在端點而掉下去。
     */
    private fun ceiling(s: RoamState, dt: Float, timer: Float, b: RoamBounds): RoamState {
        val nx = (s.x + s.vx * dt).coerceIn(b.minX, b.maxX)
        val reachedEnd = (s.vx < 0f && nx <= b.minX) || (s.vx > 0f && nx >= b.maxX)
        return if (timer <= 0f || reachedEnd) {
            s.copy(x = nx, vx = s.vx * BOUNCE, vy = DROP_SPEED, motion = RoamMotion.Air)
        } else {
            s.copy(x = nx, y = b.topY, timer = timer)
        }
    }

    private fun air(s: RoamState, dt: Float, b: RoamBounds, random: Random, allowWallGrab: Boolean): RoamState {
        var vx = s.vx
        var vy = s.vy + GRAVITY * dt
        var x = s.x + vx * dt
        var y = s.y + vy * dt
        if (y < b.topY) {
            y = b.topY
            vy = vy.coerceAtLeast(0f)
        }
        val high = y < b.floorY - b.height * HIGH_FRACTION
        val hitLeft = x <= b.minX
        val hitRight = x >= b.maxX
        if (hitLeft || hitRight) {
            x = if (hitLeft) b.minX else b.maxX
            if (allowWallGrab && high && random.nextFloat() < WALL_GRAB_CHANCE) {
                return wallHit(s.copy(x = x, y = y), left = hitLeft, random = alwaysClimb, b = b)
            }
            vx = (if (hitLeft) abs(vx) else -abs(vx)) * BOUNCE
        }
        return if (y >= b.floorY) {
            s.copy(x = x, y = b.floorY, vx = 0f, vy = 0f, motion = RoamMotion.Land, timer = LAND_SECONDS)
        } else {
            s.copy(x = x, y = y, vx = vx, vy = vy, facingRight = if (abs(vx) > FACING_SPEED) vx > 0f else s.facingRight)
        }
    }

    private fun settleToSleep(s: RoamState, dt: Float, b: RoamBounds, restX: Float?): RoamState =
        if (s.y >= b.floorY - SNAP && s.motion != RoamMotion.Air) {
            s.copy(x = restX ?: s.x, y = b.floorY, vx = 0f, vy = 0f, motion = RoamMotion.Sleep)
        } else {
            // 睡前不抓牆，直接掉回地板
            air(s.copy(motion = RoamMotion.Air, vx = 0f), dt, b, Random(0), allowWallGrab = false)
        }

    private fun leap(s: RoamState, random: Random): RoamState {
        val dir = if (s.facingRight) 1f else -1f
        val big = random.nextFloat() < BIG_JUMP_CHANCE
        return s.copy(
            vx = dir * ((if (big) BIG_JUMP_VX else SMALL_JUMP_VX) + random.nextFloat() * JUMP_VX_EXTRA),
            vy = -(if (big) BIG_JUMP_VY else SMALL_JUMP_VY) - random.nextFloat() * JUMP_VY_EXTRA,
            motion = RoamMotion.Air,
        )
    }

    private fun leapOffWall(s: RoamState, left: Boolean, random: Random): RoamState = s.copy(
        vx = (if (left) 1f else -1f) * (WALL_LEAP_VX + random.nextFloat() * JUMP_VX_EXTRA),
        vy = -(WALL_LEAP_VY + random.nextFloat() * JUMP_VY_EXTRA),
        facingRight = left,
        motion = RoamMotion.Air,
    )

    private fun pickFloorAction(s: RoamState, b: RoamBounds, random: Random): RoamState {
        val right = when {
            s.x < b.minX + b.width * EDGE_FRACTION -> true
            s.x > b.maxX - b.width * EDGE_FRACTION -> false
            else -> random.nextBoolean()
        }
        val dir = if (right) 1f else -1f
        val roll = random.nextFloat()
        return when {
            roll < WALK_CHANCE ->
                s.copy(vx = dir * WALK, facingRight = right, motion = RoamMotion.Walk, timer = walkSeconds(random))
            roll < SPRINT_CHANCE -> s.copy(
                vx = dir * SPRINT,
                facingRight = right,
                motion = RoamMotion.Sprint,
                timer = 1f + random.nextFloat(),
            )
            roll < JUMP_CHANCE -> s.copy(facingRight = right, motion = RoamMotion.JumpPrep, timer = PREP_SECONDS)
            else -> s.copy(vx = 0f, motion = RoamMotion.Idle, timer = idleSeconds(random))
        }
    }

    /** 點貓：在地上就原地跳一下；在牆上就跳離牆；在空中、被拎著就不理。 */
    fun hop(s: RoamState, random: Random): RoamState = when (s.motion) {
        RoamMotion.Air, RoamMotion.Dragged -> s
        RoamMotion.ClimbLeft, RoamMotion.PeekLeft -> leapOffWall(s, left = true, random)
        RoamMotion.ClimbRight, RoamMotion.PeekRight -> leapOffWall(s, left = false, random)
        else -> s.copy(vx = 0f, motion = RoamMotion.JumpPrep, timer = PREP_SECONDS)
    }

    /**
     * 叫貓往某個點衝（追毛線球、鬼抓人）。只有在地上、沒被拎著、沒睡覺時才聽話；
     * 已經到了就原地坐著。
     */
    fun chase(s: RoamState, targetX: Float, b: RoamBounds): RoamState {
        val onFloor = s.y >= b.floorY - SNAP && s.motion in CHASEABLE
        if (!onFloor || !targetX.isFinite()) return s
        val right = targetX > s.x
        return s.copy(
            vx = if (right) SPRINT else -SPRINT,
            facingRight = right,
            motion = RoamMotion.Sprint,
            timer = (abs(targetX - s.x) / SPRINT).coerceIn(0f, MAX_CHASE_SECONDS),
        )
    }

    fun dragTo(s: RoamState, x: Float, y: Float, b: RoamBounds): RoamState =
        s.copy(x = x, y = y, vx = 0f, vy = 0f, motion = RoamMotion.Dragged).finite().clamped(b)

    /** 放手：照手指甩的速度飛出去（有上限，免得甩出畫面外再夾回來很怪）。 */
    fun release(s: RoamState, vx: Float, vy: Float): RoamState = s.copy(
        vx = (if (vx.isFinite()) vx else 0f).coerceIn(-MAX_THROW, MAX_THROW),
        vy = (if (vy.isFinite()) vy else 0f).coerceIn(-MAX_THROW, MAX_THROW_DOWN),
        facingRight = if (abs(vx) > FACING_SPEED) vx > 0f else s.facingRight,
        motion = RoamMotion.Air,
        timer = 0f,
    ).finite()

    private fun RoamState.finite(): RoamState = copy(
        x = if (x.isFinite()) x else 0f,
        y = if (y.isFinite()) y else 0f,
        vx = if (vx.isFinite()) vx else 0f,
        vy = if (vy.isFinite()) vy else 0f,
        timer = if (timer.isFinite()) timer else 0f,
    )

    private fun settle(s: RoamState, b: RoamBounds, random: Random) =
        s.copy(y = b.floorY, motion = RoamMotion.Idle, timer = idleSeconds(random))

    private fun idleSeconds(random: Random) = IDLE_MIN_SECONDS + random.nextFloat() * IDLE_EXTRA_SECONDS
    private fun walkSeconds(random: Random) = WALK_MIN_SECONDS + random.nextFloat() * WALK_EXTRA_SECONDS

    /** 空中抓牆時一定爬（已經抽過一次機率了）。 */
    private val alwaysClimb = object : Random() {
        override fun nextBits(bitCount: Int): Int = 0
    }

    private val CHASEABLE = setOf(RoamMotion.Idle, RoamMotion.Walk, RoamMotion.Sprint, RoamMotion.Land)
    private const val MAX_CHASE_SECONDS = 2.5f
    private const val JUMP_OVER_CHANCE = 0.35f
    private const val WALK_CHANCE = 0.4f
    private const val SPRINT_CHANCE = 0.6f
    private const val JUMP_CHANCE = 0.85f
    private const val BIG_JUMP_CHANCE = 0.4f
    private const val EDGE_FRACTION = 0.12f
    private const val BIG_JUMP_VX = 170f
    private const val SMALL_JUMP_VX = 90f
    private const val JUMP_VX_EXTRA = 90f
    private const val BIG_JUMP_VY = 620f
    private const val SMALL_JUMP_VY = 420f
    private const val JUMP_VY_EXTRA = 150f
    private const val WALL_LEAP_VX = 150f
    private const val WALL_LEAP_VY = 260f
    private const val DROP_SPEED = 40f
    private const val FACING_SPEED = 15f
    private const val MAX_THROW = 900f

    /** 往下甩的上限小一點：往地上砸太快看起來像在摔貓。 */
    private const val MAX_THROW_DOWN = 225f
    private const val SNAP = 2f
    private const val IDLE_MIN_SECONDS = 1.5f
    private const val IDLE_EXTRA_SECONDS = 3f
    private const val WALK_MIN_SECONDS = 1.8f
    private const val WALK_EXTRA_SECONDS = 2.5f
    private const val CLIMB_MIN_FRACTION = 0.35f
    private const val CLIMB_EXTRA_FRACTION = 1.1f
    private const val CEILING_MIN_SECONDS = 2f
    private const val CEILING_EXTRA_SECONDS = 2f
    private const val PEEK_MIN_SECONDS = 1.8f
    private const val PEEK_EXTRA_SECONDS = 1.5f
}
