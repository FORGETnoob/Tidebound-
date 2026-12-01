package cn.blockforge.generated.tidebound.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

import java.util.Locale;

/**
 * r62：浮漂「还算在水里吗」的判断 —— 整个钓鱼状态机只认这一把尺子。
 *
 * <p><b>为什么不能只用 {@code Entity#isInWater()}</b>：原版 {@link FishingHook} 在
 * {@code BOBBING} 状态下会把浮漂的 Y 坐标<b>贴着水面来回抖</b>（见原版 tick 里那段
 * {@code d0 = y + vy - blockY - fluidHeight} 的浮力回弹）。浮漂的碰撞箱底部会周期性地
 * 高出水面几个毫米，那一刻实体自己的「碰水标记」就是 {@code false}。
 * r61 的状态机在 {@code !hook.isInWater()} 时直接把鱼种和等待计时清空重来，
 * 于是<b>每次浮漂抖出水面都会把倒计时重置</b> —— 玩家等再久也等不到咬钩，
 * 屏幕上也不会有任何提示。这就是 r61「抛竿正常、浮漂在、永远不咬钩」的直接原因。</p>
 *
 * <p>所以这里综合四个信号判断，任意一个成立就算「浮漂在水里」：</p>
 * <ol>
 *   <li>实体自己的 {@code isInWater()}（浮漂沉在水下时最准）；</li>
 *   <li>浮漂<b>所在方块</b>的 {@link FluidState} 是水（漂在水面上时最常用）；</li>
 *   <li>浮漂<b>碰撞箱</b>（略微外扩）扫过的方块里有水，且水面落在箱子底部的容差范围内
 *       —— 处理「半浸在水里 / 刚好漂在水面之上一点点」；</li>
 *   <li>浮漂<b>正下方</b>的方块是水 —— 处理水面高度算得偏低、浮漂悬在水面正上方的情况。</li>
 * </ol>
 *
 * <p>反过来，浮漂被收回、实体失效、或者<b>真的</b>离开了水域（挂到岸上、被拉上岸），
 * 这四个信号会同时为假。宽限时间由调用方（{@link FishingFight}）负责，这样
 * 「浪尖上抖一下」不会把一整竿判死。</p>
 *
 * <p>只查浮漂周围最多 3×3×3 个方块，一次 tick 几十次 {@code getFluidState}，
 * 开销可以忽略；而且只在会话存在时才调用。</p>
 */
final class FishingWater {
    /** 水面最多可以比浮漂碰撞箱底部低这么多格，仍然算「漂在水面上」。 */
    private static final double SURFACE_TOLERANCE = 0.45D;
    /** 水面最多可以比碰撞箱底部高这么多格（也就是浮漂压进水里多深），仍然算有效接触。 */
    private static final double SUBMERGE_TOLERANCE = 0.75D;
    /** 碰撞箱往外扩一点，避免水面正好切在箱子边上时漏判。 */
    private static final double BOX_INFLATE = 0.10D;

    private FishingWater() {
    }

    /**
     * 一次水面检测的结果。字段全是给人看的：调试日志会把它们原样打出来，
     * 玩家反馈「不咬钩」时照着日志就能看出到底是哪一步判错了。
     *
     * @param valid      最终结论：这一 tick 浮漂算不算在水里
     * @param pos        浮漂所在的方块坐标
     * @param hookY      浮漂实体的实际 Y 坐标
     * @param fluid      该方块的水体描述（none / water / other，带高度和是否水源）
     * @param hookInWater 实体自己的 {@code isInWater()}
     * @param posWater   浮漂所在方块是不是水
     * @param boxWater   碰撞箱有没有和水面接触
     * @param belowWater 正下方方块是不是水
     * @param gap        水面相对碰撞箱底部的高度差（正 = 压进水里，负 = 浮在水面上方）
     */
    record Contact(boolean valid, BlockPos pos, double hookY, String fluid, boolean hookInWater,
                   boolean posWater, boolean boxWater, boolean belowWater, double gap) {

        /** 一行日志用的描述。 */
        String describe() {
            return "pos=" + this.pos.toShortString()
                    + " y=" + String.format(Locale.ROOT, "%.3f", this.hookY)
                    + " fluid=" + this.fluid
                    + " entityInWater=" + this.hookInWater
                    + " posWater=" + this.posWater
                    + " boxWater=" + this.boxWater
                    + " belowWater=" + this.belowWater
                    + " surfaceGap=" + (Double.isNaN(this.gap)
                    ? "?"
                    : String.format(Locale.ROOT, "%.3f", this.gap));
        }
    }

    /** 现在判断一次。调用方保证 {@code level} 和 {@code hook} 不为空。 */
    static Contact sample(ServerLevel level, FishingHook hook) {
        BlockPos pos = hook.blockPosition();
        FluidState here = level.getFluidState(pos);
        boolean posWater = here.is(FluidTags.WATER);
        boolean hookInWater = hook.isInWater();
        String fluid = here.isEmpty() ? "none"
                : (posWater ? "water" : "other")
                + "(amount=" + here.getAmount() + ",source=" + here.isSource() + ")";

        AABB box = hook.getBoundingBox();
        AABB scan = box.inflate(BOX_INFLATE);
        int minX = Mth.floor(scan.minX);
        int maxX = Mth.floor(scan.maxX);
        // 往下多扫一格：水面高度是拿方块底 + 流体高度算的，正下方那一格最可靠
        int minY = Mth.floor(scan.minY) - 1;
        int maxY = Mth.floor(scan.maxY);
        int minZ = Mth.floor(scan.minZ);
        int maxZ = Mth.floor(scan.maxZ);

        boolean boxWater = false;
        double gap = Double.NaN;
        for (BlockPos cursor : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            FluidState state = level.getFluidState(cursor);
            if (!state.is(FluidTags.WATER)) {
                continue;
            }
            // 水面高度：方块底 + 流体高度（水源满格时就是 0.875 左右）
            double surface = (double) cursor.getY() + (double) state.getHeight(level, cursor);
            double delta = surface - box.minY;
            if (delta >= -SURFACE_TOLERANCE && delta <= SUBMERGE_TOLERANCE) {
                boxWater = true;
                if (Double.isNaN(gap) || Math.abs(delta) < Math.abs(gap)) {
                    gap = delta;
                }
            }
        }
        // 正下方那一格：只有「水面就在浮漂底下不远」才算，别把飞在水面上方一格的鱼钩也算进去
        BlockPos belowPos = pos.below();
        FluidState belowState = level.getFluidState(belowPos);
        boolean belowWater = belowState.is(FluidTags.WATER)
                && (double) belowPos.getY() + (double) belowState.getHeight(level, belowPos) - box.minY >= -SURFACE_TOLERANCE;
        boolean valid = hookInWater || posWater || boxWater || belowWater;
        return new Contact(valid, pos, hook.getY(), fluid, hookInWater, posWater, boxWater, belowWater, gap);
    }

    /** 只要结论的判断。 */
    static boolean isValid(ServerLevel level, FishingHook hook) {
        return sample(level, hook).valid();
    }
}
