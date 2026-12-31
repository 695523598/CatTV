package com.github.avbox.osc.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.util.HomeSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 海报入场特效。id 为持久化值（HomeSettings.posterEntranceEffect 存 id），
 * label 为界面显示名。AUTO 按 playKey 哈希在五种真特效里轮换，同批（同 playKey）一致。
 */
enum class PosterEntranceEffect(val id: String, val label: String, val desc: String) {
    AUTO("auto", "自动", "每批自动换一种特效"),
    STAR_RING("star_ring", "星环汇聚", "海报沿螺旋轨道旋转汇聚落位"),
    DROP_CARD("drop_card", "落卡展开", "卡片从上方翻落，落地轻弹"),
    WAVE_FLIP("wave_flip", "波浪翻牌", "逐列翻牌浮起，像波浪推过来"),
    FAN("fan", "扇形展开", "以底部为轴，扇面一样打开"),
    SIDE_SLIDE("side_slide", "两侧滑入", "左右交替滑进，落位带回弹"),
    OFF("off", "关闭", "不播入场动画，直接显示"),
    ;

    companion object {
        /** 未知/空 id 回默认 AUTO，老存档或存坏不崩。 */
        fun fromId(id: String?): PosterEntranceEffect =
            entries.firstOrNull { it.id == id } ?: AUTO

        /** AUTO 轮换池：五种真特效（不含 AUTO/OFF）。 */
        val REAL_EFFECTS: List<PosterEntranceEffect> =
            listOf(STAR_RING, DROP_CARD, WAVE_FLIP, FAN, SIDE_SLIDE)
    }
}

/** 本进程内已播过的 (playKey,index) 哈希集，防滚动回收重组重播；超上限整表清空。 */
private object PosterEntrancePlayed {
    val keys = HashSet<Int>()

    fun mark(key: Int) {
        if (keys.size > 1024) keys.clear()
        keys.add(key)
    }
}

/** 入场特效当前设置（读 HomeSettings/KV，默认 AUTO、900ms）。 */
object PosterEntranceSettings {
    fun effect(): PosterEntranceEffect =
        PosterEntranceEffect.fromId(HomeSettings.posterEntranceEffect)

    fun durationMs(): Int = HomeSettings.posterEntranceDurationMs
}

/**
 * 海报入场动画（用当前设置）：只动 graphicsLayer 的 transform/alpha，不改布局不挡点击。
 *
 * @param index 卡片在本批中的序号（决定错峰延迟与环绕/扇形角度）
 * @param columns 本批列数（横滑分区传可见列数近似值即可）
 * @param playKey 同批标识：同 playKey 的卡片 AUTO 选同一种特效；playKey 变化才重播。
 *                滚动回收重组（同 playKey+index）不重播；index>30 直接落位防滚动卡顿。
 *                列表页每次打开应传带本次会话的 playKey（如 "chart_xx_" + session），
 *                否则进程内已播记录命中、第二次点进不播。
 * @param batchSize 列表页分页批大小（如 20）：>0 时按批内序号播，
 *                加载更多的新一批（index 20/40/…）也播，不被 index>30 跳过；
 *                0 为首页横滑旧行为。
 */
@Composable
fun Modifier.posterEntrance(
    index: Int,
    columns: Int = 3,
    playKey: Any? = Unit,
    batchSize: Int = 0,
): Modifier = posterEntrance(
    index = index,
    columns = columns,
    effect = PosterEntranceSettings.effect(),
    durationMs = PosterEntranceSettings.durationMs(),
    playKey = playKey,
    batchSize = batchSize,
)

/** 海报入场动画（显式特效/时长，设置页预览用临时选中值走这里）。 */
@Composable
fun Modifier.posterEntrance(
    index: Int,
    columns: Int,
    effect: PosterEntranceEffect,
    durationMs: Int,
    playKey: Any?,
    batchSize: Int = 0,
): Modifier {
    val resolved = if (effect == PosterEntranceEffect.AUTO) {
        val pool = PosterEntranceEffect.REAL_EFFECTS
        pool[(playKey.hashCode() and Int.MAX_VALUE) % pool.size]
    } else {
        effect
    }
    // 列表页分页：按批内序号播，加载更多新一批也播；
    // 首页横滑（batchSize=0）首屏之外的卡片直接落位防滚动卡顿
    val batchIndex = if (batchSize > 0) index % batchSize else index
    if (resolved == PosterEntranceEffect.OFF ||
        (batchSize <= 0 && index > 30)
    ) {
        return this
    }

    val cols = columns.coerceAtLeast(1)
    val row = batchIndex / cols
    val col = batchIndex % cols
    val totalMs = durationMs.coerceIn(300, 2000)
    // 错峰延迟封顶总时长 25%，单卡动画占 75%，整批总时长约等于 durationMs
    val delayUnits = when (resolved) {
        // 波浪：逐列延迟为主，行间轻微错开
        PosterEntranceEffect.WAVE_FLIP -> col * 2f + row * 0.5f
        // 扇形：中心列先展开，向两侧扩散
        PosterEntranceEffect.FAN -> abs(col - (cols - 1) / 2f) * 2f + row * 0.5f
        // 两侧滑入：左右成对进场
        PosterEntranceEffect.SIDE_SLIDE -> (batchIndex / 2).toFloat()
        // 星环/落卡：逐张错峰
        else -> batchIndex.toFloat()
    }
    val delayMs = min(delayUnits * totalMs * 0.05f, totalMs * 0.25f).toInt()
    val animMs = (totalMs * 0.75f).toInt().coerceAtLeast(1)

    // 已播记录：横滑滚出回收再滚回时组合重建，按 (playKey,index) 命中直接落位不重播
    val playedKey = remember(playKey, index) { 31 * playKey.hashCode() + index }
    val alreadyPlayed = remember(playKey, index) { playedKey in PosterEntrancePlayed.keys }
    val progress = remember(playKey, index) { Animatable(if (alreadyPlayed) 1f else 0f) }
    LaunchedEffect(playKey, index) {
        if (!alreadyPlayed && progress.value < 1f) {
            PosterEntrancePlayed.mark(playedKey)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = animMs,
                    delayMillis = delayMs,
                    // 先快后慢的长尾曲线，落位更柔和（配合下方过冲/回弹）
                    easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                ),
            )
        }
    }

    val density = LocalDensity.current
    val unitPx = with(density) { 1.dp.toPx() }
    return this.graphicsLayer {
        val p = progress.value
        val remain = 1f - p
        // 中段峰值（0→1→0）：做浮起/过冲/回弹，起止都为 0 不跳变
        val bell = sin(p * PI).toFloat()
        // 落位过冲：后半程轻微越过目标再收回
        val overshoot = if (p > 0.72f) sin((p - 0.72f) / 0.28f * PI).toFloat() else 0f
        // 翻牌透视距离，避免 rotationX/Y 过度变形
        cameraDistance = 14f * density.density
        alpha = min(1f, p * 2.2f)
        when (resolved) {
            PosterEntranceEffect.STAR_RING -> {
                // 星环汇聚：沿螺旋轨道从环上旋转汇聚落位，带轻微放大过冲
                val angleRad = Math.toRadians(batchIndex * 137.5 + remain * 160f)
                val radiusPx = 150f * unitPx * remain * remain
                translationX = (cos(angleRad) * radiusPx).toFloat()
                translationY = (sin(angleRad) * radiusPx * 0.68f).toFloat() -
                    10f * unitPx * bell
                rotationZ = remain * if (batchIndex % 2 == 0) 42f else -42f
                rotationY = remain * if (batchIndex % 2 == 0) 24f else -24f
                val scale = 0.5f + 0.5f * p + 0.05f * overshoot
                scaleX = scale
                scaleY = scale
            }
            PosterEntranceEffect.DROP_CARD -> {
                // 落卡展开：上方翻落，落地轻弹一下再稳住
                transformOrigin = TransformOrigin(0.5f, 0f)
                translationY = -110f * unitPx * remain * remain +
                    7f * unitPx * overshoot
                rotationX = -64f * remain + 5f * overshoot
                val scale = 0.84f + 0.16f * p + 0.02f * overshoot
                scaleX = scale
                scaleY = scale
            }
            PosterEntranceEffect.WAVE_FLIP -> {
                // 波浪翻牌：逐列翻入同时浮起，翻正时轻微过冲
                translationY = -20f * unitPx * bell
                rotationY = -96f * remain + 7f * overshoot
                val scale = 0.88f + 0.12f * p + 0.04f * bell
                scaleX = scale
                scaleY = scale
            }
            PosterEntranceEffect.FAN -> {
                // 扇形展开：以底部为轴沿弧线打开，中心卡先落位
                transformOrigin = TransformOrigin(0.5f, 1f)
                val centerOffset = col - (cols - 1) / 2f
                rotationZ = centerOffset * 18f * remain -
                    centerOffset * 2.5f * overshoot
                translationX = centerOffset * 16f * unitPx * remain
                translationY = abs(centerOffset) * 16f * unitPx * remain -
                    8f * unitPx * bell
                val scale = 0.78f + 0.22f * p + 0.03f * overshoot
                scaleX = scale
                scaleY = scale
            }
            PosterEntranceEffect.SIDE_SLIDE -> {
                // 两侧滑入：左右交替滑进，冲过一点再退回落位
                val fromLeft = col % 2 == 0
                val dir = if (fromLeft) -1f else 1f
                translationX = dir * (96f * remain * remain - 9f * overshoot) * unitPx
                translationY = -6f * unitPx * bell
                rotationZ = dir * (6f * remain - 1.6f * overshoot)
                val scale = 0.9f + 0.1f * p + 0.02f * overshoot
                scaleX = scale
                scaleY = scale
            }
            // AUTO 已解析、OFF 已提前返回，不会走到这里
            PosterEntranceEffect.AUTO, PosterEntranceEffect.OFF -> Unit
        }
    }
}
