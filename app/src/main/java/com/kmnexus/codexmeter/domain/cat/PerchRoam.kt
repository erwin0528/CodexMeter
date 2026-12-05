package com.kmnexus.codexmeter.domain.cat

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 可以站上去的平台：首頁每張卡片的上緣、陽台地板、畫面最底下。
 * y 是平台表面（貓腳踩的地方），left/right 是可以站的左右範圍。座標單位 dp，左上角為原點。
 */
data class Perch(val id: String, val left: Float, val right: Float, val y: Float) {
    val width: Float get() = right - left
}

/** 貓在做什麼。決定怎麼動，也決定畫成什麼姿勢。 */
enum class CatActivity {
    Stand, Walk, Trot, Sit, Loaf, Lie, Sleep, Groom, Stretch, Crouch, Air, Land, Dragged,

    /** 低頭吃碗裡的東西。 */
    Eat,
    ;

    /** 靜態的休息姿勢：不用移動，只等計時器。 */
    val resting: Boolean get() = this in RESTING

    private companion object {
        val RESTING = setOf(Stand, Sit, Loaf, Lie, Sleep, Groom, Stretch, Eat)
    }
}

/**
 * 一隻在首頁卡片間跑來跑去的貓。
 * perchId 不是 null 時貓站在那個平台上，y 會每一步重新對齊平台（卡片捲動時貓跟著卡片走）；
 * 是 null 就是在空中（跳躍、掉落、被拎著）。x 是貓的左邊界，y 是腳底。
 */
data class PerchCat(
    val perchId: String? = null,
    val x: Float = 0f,
    val y: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facingRight: Boolean = true,
    val activity: CatActivity = CatActivity.Air,
    val timer: Float = 1f,
    /** 正要跳去的平台；落地時優先認它（跳到一半卡片捲走了就照物理掉到別的地方）。 */
    val targetPerch: String? = null,
    /** 跟人有約（去吃飯、去找另一隻貓）：走到那裡就做約好的事。 */
    val goal: CatGoal? = null,
)

/**
 * 一個「走過去做某件事」的約定：走到 x（貓的左邊界），轉身面向 faceX，然後 then 這個動作做 seconds 秒。
 * 吃飯、兩隻貓並排坐、互蹭、幫對方理毛都是靠這個。
 */
data class CatGoal(val x: Float, val then: CatActivity, val seconds: Float, val faceX: Float? = null)

/** 一步模擬需要的環境：平台、畫面範圍、貓的寬度、是不是該睡了。 */
class PerchWorld(
    val perches: List<Perch>,
    val minX: Float,
    val maxX: Float,
    val topY: Float,
    val floorY: Float,
    val catWidth: Float,
    val sleeping: Boolean = false,
    /** 另一隻貓（同一個平台上會互相讓路）。 */
    val mate: PerchCat? = null,
    /**
     * 畫面上看得到的上下範圍。首頁會捲動：站在捲出畫面的卡片上的貓要跟著卡片走（所以 topY/floorY 可以很寬），
     * 但只會選看得到的平台當跳躍目標。
     */
    val viewTop: Float = topY,
    val viewBottom: Float = floorY,
)

/**
 * 首頁「貓在卡片上跑跳趴睡」的物理與行為。純計算，可以拿亂數大量測：
 * 不管 dt 多怪、平台怎麼變（捲動、消失、寬度小於貓），位置永遠是有限數、永遠在畫面範圍內。
 */
@Suppress("TooManyFunctions") // 每種行為一個小函式；拆檔反而看不出誰接誰
object PerchRoam {
    /** 畫面最底下那條「地板」：一定存在，就算外面沒有傳進來也一樣，貓掉下去總有地方站。 */
    const val FLOOR_ID = "floor"

    private const val GRAVITY = 1500f
    private const val WALK = 42f
    private const val TROT = 95f
    private const val MAX_FALL = 1400f
    private const val JUMP_RANGE_X = 240f
    private const val JUMP_UP_MAX = 230f
    private const val JUMP_DOWN_MAX = 420f
    private const val LAND_SECONDS = 0.22f
    private const val CROUCH_SECONDS = 0.28f
    private const val EDGE_SLACK = 2f

    fun step(cat: PerchCat, dtSec: Float, world: PerchWorld, random: Random): PerchCat {
        val dt = FreeRoam.safeDt(dtSec)
        val c = cat.finite(world)
        val next = when {
            c.activity == CatActivity.Dragged -> c
            c.perchId == null -> air(c, dt, world)
            else -> onPerch(c, dt, world, random)
        }
        return next.finite(world)
    }

    // ---- 在平台上 ----

    private fun onPerch(c: PerchCat, dt: Float, w: PerchWorld, random: Random): PerchCat {
        // 平台不見了（卡片被移掉、版面變了）：直接掉下去
        val perch = perchOf(c.perchId, w) ?: return c.copy(perchId = null, activity = CatActivity.Air, vx = 0f, vy = 0f)
        val (lo, hi) = standRange(perch, w)
        val pinned = c.copy(y = perch.y, x = c.x.coerceIn(lo, hi))
        return if (w.sleeping) {
            settleSleep(pinned, dt)
        } else {
            awake(pinned.copy(timer = pinned.timer - dt), dt, perch, w, random)
        }
    }

    /** 醒著站在平台上；c.timer 已經扣過這一步的時間。 */
    private fun awake(c: PerchCat, dt: Float, perch: Perch, w: PerchWorld, random: Random): PerchCat {
        val done = c.timer <= 0f
        // 有約就先赴約（跳躍、落地中的那一下做完再說）
        if (c.goal != null && c.activity !in BUSY) return pursue(c, c.goal, dt, perch, w)
        return when (c.activity) {
            CatActivity.Walk, CatActivity.Trot -> walk(c, dt, perch, w, random)
            CatActivity.Crouch -> if (done) launch(c, w) else c
            CatActivity.Land -> if (done) idle(c, random) else c
            CatActivity.Air, CatActivity.Dragged -> idle(c, random)
            else -> if (done) decide(c, perch, w, random) else c
        }
    }

    /** 往約定的地方走（遠就小跑），到了就轉身做約好的事。 */
    private fun pursue(c: PerchCat, goal: CatGoal, dt: Float, perch: Perch, w: PerchWorld): PerchCat {
        val (lo, hi) = standRange(perch, w)
        val gx = goal.x.coerceIn(lo, hi)
        val dx = gx - c.x
        if (abs(dx) <= ARRIVE) {
            val face = goal.faceX?.let { it > gx } ?: c.facingRight
            return c.copy(x = gx, vx = 0f, activity = goal.then, timer = goal.seconds, facingRight = face, goal = null)
        }
        val speed = if (abs(dx) > TROT_DISTANCE) TROT else WALK
        val step = (speed * dt).coerceAtMost(abs(dx))
        return c.copy(
            x = c.x + step * kotlin.math.sign(dx),
            vx = speed * kotlin.math.sign(dx),
            facingRight = dx > 0f,
            activity = if (speed == TROT) CatActivity.Trot else CatActivity.Walk,
            timer = 1f,
        )
    }

    /** 睡覺：在地上就先趴、再蜷起來睡，不再亂跑。 */
    private fun settleSleep(c: PerchCat, dt: Float): PerchCat = when (c.activity) {
        CatActivity.Sleep -> c.copy(vx = 0f)
        CatActivity.Loaf -> {
            val left = c.timer - dt
            if (left <= 0f) c.copy(activity = CatActivity.Sleep, vx = 0f) else c.copy(timer = left, vx = 0f)
        }
        else -> c.copy(activity = CatActivity.Loaf, vx = 0f, timer = SLEEP_LOAF_SECONDS)
    }

    private fun perchOf(id: String?, w: PerchWorld): Perch? =
        w.perches.firstOrNull { it.id == id } ?: if (id == FLOOR_ID) floor(w) else null

    private fun floor(w: PerchWorld) = Perch(FLOOR_ID, w.minX, w.maxX + w.catWidth, w.floorY)

    private fun standRange(perch: Perch, w: PerchWorld): Pair<Float, Float> {
        // 平台比貓窄：貓就置中站（尾巴、屁股超出去沒關係，跟真貓一樣）
        if (perch.width <= w.catWidth) {
            val mid = (perch.left + perch.right - w.catWidth) / 2f
            val clamped = mid.coerceIn(w.minX, w.maxX)
            return clamped to clamped
        }
        val lo = perch.left.coerceIn(w.minX, w.maxX)
        val hi = (perch.right - w.catWidth).coerceIn(lo, w.maxX)
        return lo to hi
    }

    /** 走路／小跑一小步；c.timer 已經扣過這一步的時間。 */
    private fun walk(c: PerchCat, dt: Float, perch: Perch, w: PerchWorld, random: Random): PerchCat {
        val (lo, hi) = standRange(perch, w)
        val nx = c.x + c.vx * dt
        val atEdge = nx <= lo + EDGE_SLACK || nx >= hi - EDGE_SLACK
        val blocked = w.mate?.let { m ->
            m.perchId == c.perchId && abs(nx - m.x) < w.catWidth * MATE_GAP && abs(nx - m.x) < abs(c.x - m.x)
        } == true
        return when {
            blocked -> c.copy(vx = 0f, activity = CatActivity.Sit, timer = restSeconds(random))
            atEdge -> edge(c.copy(x = nx.coerceIn(lo, hi)), perch, w, random)
            c.timer <= 0f -> idle(c.copy(x = nx), random)
            else -> c.copy(x = nx)
        }
    }

    /** 走到平台邊：常常順勢跳到旁邊的卡片；不然就跳下去，或轉頭走回來。 */
    private fun edge(c: PerchCat, perch: Perch, w: PerchWorld, random: Random): PerchCat {
        val ahead = pickJumpTarget(c, perch, w, random, preferAhead = true)
        return when {
            ahead != null && random.nextFloat() < EDGE_JUMP_CHANCE -> crouchFor(c, ahead, w)
            random.nextFloat() < EDGE_DROP_CHANCE && perch.y < w.floorY - 1f ->
                c.copy(perchId = null, activity = CatActivity.Air, vx = c.vx * DROP_CARRY, vy = 0f)
            else -> c.copy(vx = -c.vx, facingRight = c.vx < 0f)
        }
    }

    /** 休息完決定下一件事：散步、小跑、坐、趴、側躺、理毛、伸懶腰，或跳去別張卡片。 */
    private fun decide(c: PerchCat, perch: Perch, w: PerchWorld, random: Random): PerchCat {
        val roll = random.nextFloat()
        val right = if (perch.width <= w.catWidth) random.nextBoolean() else pickDirection(c, perch, w, random)
        val dir = if (right) 1f else -1f
        return when {
            roll < WALK_P -> moving(c, CatActivity.Walk, dir * WALK, walkSeconds(random))
            roll < TROT_P -> moving(c, CatActivity.Trot, dir * TROT, walkSeconds(random) / 2)
            roll < JUMP_P ->
                pickJumpTarget(c, perch, w, random, preferAhead = false)?.let { crouchFor(c, it, w) } ?: idle(c, random)
            roll < SIT_P -> rest(c, CatActivity.Sit, random)
            roll < LOAF_P -> rest(c, CatActivity.Loaf, random, LONG_REST)
            roll < LIE_P -> rest(c, CatActivity.Lie, random, LONG_REST)
            roll < GROOM_P -> rest(c, CatActivity.Groom, random)
            roll < STRETCH_P -> c.copy(activity = CatActivity.Stretch, vx = 0f, timer = STRETCH_SECONDS)
            else -> rest(c, CatActivity.Stand, random)
        }
    }

    private fun moving(c: PerchCat, activity: CatActivity, vx: Float, seconds: Float) =
        c.copy(activity = activity, vx = vx, facingRight = vx > 0f, timer = seconds)

    private fun pickDirection(c: PerchCat, perch: Perch, w: PerchWorld, random: Random): Boolean {
        val (lo, hi) = standRange(perch, w)
        val span = (hi - lo).coerceAtLeast(1f)
        val pos = (c.x - lo) / span
        return when {
            pos < EDGE_ZONE -> true
            pos > 1f - EDGE_ZONE -> false
            else -> random.nextBoolean()
        }
    }

    private fun idle(c: PerchCat, random: Random) = rest(c, CatActivity.Stand, random)

    private fun rest(c: PerchCat, activity: CatActivity, random: Random, scale: Float = 1f) =
        c.copy(activity = activity, vx = 0f, vy = 0f, timer = restSeconds(random) * scale, targetPerch = null)

    // ---- 跳 ----

    /** 找一個跳得到的平台：水平不遠、往上不太高；可以要求「在面向的那一邊」。 */
    fun pickJumpTarget(c: PerchCat, from: Perch, w: PerchWorld, random: Random, preferAhead: Boolean): Perch? {
        val center = c.x + w.catWidth / 2
        val candidates = w.perches.filter { p ->
            if (p.id == from.id || p.width < w.catWidth * MIN_PERCH_RATIO) return@filter false
            val dy = c.y - p.y // 正的＝往上跳
            val dx = horizontalGap(center, p)
            val ahead = !preferAhead || (if (c.facingRight) p.right > center else p.left < center)
            ahead && dx <= JUMP_RANGE_X && dy <= JUMP_UP_MAX && -dy <= JUMP_DOWN_MAX && abs(dy) > MIN_LEVEL_CHANGE &&
                p.y in w.viewTop..w.viewBottom
        }
        return if (candidates.isEmpty()) null else candidates[random.nextInt(candidates.size)]
    }

    private fun horizontalGap(x: Float, p: Perch): Float = when {
        x < p.left -> p.left - x
        x > p.right -> x - p.right
        else -> 0f
    }

    /** 先蹲低屁股扭一扭（跟真貓一樣算距離），之後才起跳。 */
    private fun crouchFor(c: PerchCat, target: Perch, w: PerchWorld): PerchCat {
        val landX = landingX(c, target, w)
        return c.copy(
            activity = CatActivity.Crouch,
            vx = 0f,
            timer = CROUCH_SECONDS,
            facingRight = landX >= c.x,
            targetPerch = target.id,
        )
    }

    private fun landingX(c: PerchCat, target: Perch, w: PerchWorld): Float {
        val hi = (target.right - w.catWidth).coerceAtLeast(target.left)
        // 落在平台上靠近自己的那一側，但往裡面多一點，不會剛好踩在邊邊掉下去
        val inset = (target.width * LANDING_INSET).coerceAtMost(LANDING_INSET_MAX)
        return c.x.coerceIn(target.left + inset, (hi - inset).coerceAtLeast(target.left + inset))
    }

    /** 起跳：算一條剛好落在目標平台上的拋物線（目標不見了就原地跳一下）。 */
    private fun launch(c: PerchCat, w: PerchWorld): PerchCat {
        val target = perchOf(c.targetPerch, w)
            ?: return c.copy(perchId = null, activity = CatActivity.Air, vx = 0f, vy = -HOP_VY, targetPerch = null)
        val tx = landingX(c, target, w)
        val rise = (c.y - target.y).coerceAtLeast(0f)
        // 往上跳：先算夠高的頂點（多 30dp），再反推時間；往下跳：小小跳一下就好
        val apex = rise + APEX_EXTRA
        val vy = -sqrt(2f * GRAVITY * apex)
        val tUp = -vy / GRAVITY
        val fall = apex - rise + (target.y - c.y).coerceAtLeast(0f)
        val tDown = sqrt(2f * fall.coerceAtLeast(0f) / GRAVITY)
        val time = (tUp + tDown).coerceAtLeast(MIN_FLIGHT)
        return c.copy(
            perchId = null,
            activity = CatActivity.Air,
            vx = (tx - c.x) / time,
            vy = vy,
            facingRight = tx >= c.x,
        )
    }

    // ---- 空中 ----

    private fun air(c: PerchCat, dt: Float, w: PerchWorld): PerchCat {
        val vy = (c.vy + GRAVITY * dt).coerceAtMost(MAX_FALL)
        var x = c.x + c.vx * dt
        var vx = c.vx
        if (x <= w.minX || x >= w.maxX) {
            x = x.coerceIn(w.minX, w.maxX)
            vx = -vx * WALL_BOUNCE
        }
        val ny = (c.y + vy * dt).coerceAtLeast(w.topY)
        // 只有往下掉、而且這一步「穿過」平台表面才算落地（往上跳經過卡片不會卡住）
        val landed = if (vy > 0f) landingPerch(c, x, ny, w) else null
        return when {
            landed != null -> c.copy(
                perchId = landed.id,
                x = x,
                y = landed.y,
                vx = 0f,
                vy = 0f,
                activity = CatActivity.Land,
                timer = LAND_SECONDS,
                targetPerch = null,
            )
            ny >= w.floorY -> c.copy(
                perchId = FLOOR_ID,
                x = x,
                y = w.floorY,
                vx = 0f,
                vy = 0f,
                activity = CatActivity.Land,
                timer = LAND_SECONDS,
                targetPerch = null,
            )
            else -> {
                val facing = if (abs(vx) > FACING_SPEED) vx > 0f else c.facingRight
                c.copy(x = x, y = ny, vx = vx, vy = vy, facingRight = facing)
            }
        }
    }

    private fun landingPerch(c: PerchCat, x: Float, ny: Float, w: PerchWorld): Perch? {
        val center = x + w.catWidth / 2
        val all = w.perches + floor(w)
        val hits = all.filter { p -> c.y <= p.y + EDGE_SLACK && ny >= p.y && center in p.left..p.right }
        // 有目標時，比目標高的平台（包括起跳的那個）一律穿過去：往下跳不會落回自己腳下
        val target = all.firstOrNull { it.id == c.targetPerch }
        val allowed = if (target == null) hits else hits.filter { it.y >= target.y - EDGE_SLACK }
        return allowed.firstOrNull { it.id == c.targetPerch } ?: allowed.minByOrNull { it.y }
    }

    // ---- 手勢 ----

    /** 點貓：在平台上就輕輕跳一下（原地）；睡著、在空中不理。 */
    fun hop(c: PerchCat): PerchCat =
        if (c.perchId == null || c.activity == CatActivity.Sleep) {
            c
        } else {
            c.copy(
                perchId = null,
                activity = CatActivity.Air,
                vx = 0f,
                vy = -HOP_VY,
                targetPerch = c.perchId,
                goal = null,
            )
        }

    /**
     * 叫貓去某個平台（例如加菜時回陽台），可以順便帶一個約定（到了之後走去碗邊吃）。
     * 睡著、在空中、被拎著不理；已經在那個平台上就直接赴約。
     */
    fun callTo(c: PerchCat, target: Perch, w: PerchWorld, goal: CatGoal? = null): PerchCat = when {
        c.perchId == null || c.activity == CatActivity.Sleep -> c
        c.perchId == target.id -> c.copy(goal = goal ?: c.goal)
        else -> crouchFor(c, target, w).copy(goal = goal)
    }

    /** 直接給一個約定（同一個平台上走過去）。睡著、在空中不理。 */
    fun meet(c: PerchCat, goal: CatGoal): PerchCat =
        if (c.perchId == null || c.activity == CatActivity.Sleep) c else c.copy(goal = goal)

    /** 原地往前撲一下（跟另一隻玩的時候）：小小的跳，落回同一個平台。 */
    fun pounce(c: PerchCat, towardX: Float): PerchCat {
        if (c.perchId == null || c.activity == CatActivity.Sleep) return c
        val dir = if (towardX > c.x) 1f else -1f
        return c.copy(
            perchId = null,
            activity = CatActivity.Air,
            vx = dir * POUNCE_VX,
            vy = -POUNCE_VY,
            facingRight = dir > 0f,
            targetPerch = c.perchId,
            goal = null,
        )
    }

    fun dragTo(c: PerchCat, x: Float, y: Float, w: PerchWorld): PerchCat =
        c.copy(
            perchId = null,
            x = x,
            y = y,
            vx = 0f,
            vy = 0f,
            activity = CatActivity.Dragged,
            targetPerch = null,
            goal = null,
        )
            .finite(w)

    fun release(c: PerchCat, vx: Float, vy: Float): PerchCat = c.copy(
        perchId = null,
        vx = (if (vx.isFinite()) vx else 0f).coerceIn(-MAX_THROW, MAX_THROW),
        vy = (if (vy.isFinite()) vy else 0f).coerceIn(-MAX_THROW, MAX_THROW),
        activity = CatActivity.Air,
    )

    private fun PerchCat.finite(w: PerchWorld): PerchCat {
        val lo = w.minX
        val hi = w.maxX.coerceAtLeast(lo)
        val top = w.topY
        val floor = w.floorY.coerceAtLeast(top)
        return copy(
            x = (if (x.isFinite()) x else lo).coerceIn(lo, hi),
            y = (if (y.isFinite()) y else floor).coerceIn(top, floor),
            vx = if (vx.isFinite()) vx else 0f,
            vy = if (vy.isFinite()) vy else 0f,
            timer = if (timer.isFinite()) timer else 0f,
        )
    }

    private fun restSeconds(random: Random) = REST_MIN + random.nextFloat() * REST_EXTRA
    private fun walkSeconds(random: Random) = WALK_MIN + random.nextFloat() * WALK_EXTRA

    private val BUSY = setOf(CatActivity.Crouch, CatActivity.Land, CatActivity.Air, CatActivity.Dragged)
    private const val ARRIVE = 1.5f
    private const val TROT_DISTANCE = 90f
    private const val POUNCE_VX = 120f
    private const val POUNCE_VY = 280f
    private const val WALK_P = 0.24f
    private const val TROT_P = 0.32f
    private const val JUMP_P = 0.50f
    private const val SIT_P = 0.62f
    private const val LOAF_P = 0.72f
    private const val LIE_P = 0.80f
    private const val GROOM_P = 0.88f
    private const val STRETCH_P = 0.93f
    private const val EDGE_JUMP_CHANCE = 0.55f
    private const val EDGE_DROP_CHANCE = 0.25f
    private const val DROP_CARRY = 0.6f
    private const val EDGE_ZONE = 0.15f
    private const val MATE_GAP = 0.9f
    private const val MIN_PERCH_RATIO = 0.8f
    private const val MIN_LEVEL_CHANGE = 12f
    private const val LANDING_INSET = 0.15f
    private const val LANDING_INSET_MAX = 30f
    private const val APEX_EXTRA = 30f
    private const val MIN_FLIGHT = 0.25f
    private const val HOP_VY = 330f
    private const val WALL_BOUNCE = 0.4f
    private const val FACING_SPEED = 12f
    private const val MAX_THROW = 1100f
    private const val STRETCH_SECONDS = 1.6f
    private const val SLEEP_LOAF_SECONDS = 1.2f
    private const val LONG_REST = 2.5f
    private const val REST_MIN = 1.6f
    private const val REST_EXTRA = 3.4f
    private const val WALK_MIN = 1.5f
    private const val WALK_EXTRA = 2.5f
}
