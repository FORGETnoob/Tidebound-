package cn.blockforge.generated.tidebound.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

/**
 * 读水面的真实高度。
 *
 * <p>放船时不能再写死「方块 Y + 0.4」了 —— 那个数字对一格深的水坑和十格深的海沟
 * 一视同仁，结果就是船要么卡在水里、要么悬在水面上。这里统一按
 * {@link FluidState} 算：水源方块的表面在 {@code y + 8/9}，水面以上没有水时这就是真实水面。</p>
 *
 * <p><b>为什么一定要「先找到这一列最上面那格水」：</b>水面以下的每一格水算出来的
 * {@code y + getHeight} 都是它自己那一格的高度，站得越低算出来的「水面」也越低。
 * 船身有一半泡在水里，实体所在的那一格本来就在水面以下，直接取会低整整一格。
 * 所以 {@link #surfaceY} 会先顺着水柱往上走到顶，再读顶端那一格。</p>
 */
public final class ShipWaterline {
    /** 往下最多找几格水，用来给调试命令报水深。 */
    private static final int MAX_DEPTH = 24;
    /** 往上最多爬几格找水面，防止在异常数据里死循环。 */
    private static final int MAX_RISE = 40;
    /** 从某个点往下探几格找水（船在浪尖上、实体原点浮在水面上方时需要往下找）。 */
    private static final int SCAN_DOWN = 4;

    private ShipWaterline() {
    }

    /** 这一格是不是水。 */
    public static boolean isWater(Level level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    /**
     * 这一列水的真实水面高度（船就应该浮在这个高度上）。
     *
     * @param pos 这一列中的任意一格水；不是水就直接返回方块顶面，调用方要自己判断
     */
    public static double surfaceY(Level level, BlockPos pos) {
        BlockPos cursor = pos;
        for (int i = 0; i < MAX_RISE && isWater(level, cursor.above()); i++) {
            cursor = cursor.above();
        }
        FluidState fluid = level.getFluidState(cursor);
        if (fluid.isEmpty()) {
            return cursor.getY() + 1.0D;
        }
        return cursor.getY() + fluid.getHeight(level, cursor);
    }

    /**
     * 从某个世界坐标往下找最近的一格水，返回那一列的水面高度；附近没有水返回
     * {@link Double#NaN}。船搁浅在岸边时实体所在的格子可能不是水，所以往下探几格。
     */
    public static double surfaceUnder(Level level, double x, double y, double z, int maxDown) {
        BlockPos start = BlockPos.containing(x, y, z);
        int limit = Math.max(0, Math.min(MAX_DEPTH, maxDown));
        for (int i = 0; i <= limit; i++) {
            BlockPos probe = start.below(i);
            if (isWater(level, probe)) {
                return surfaceY(level, probe);
            }
            if (!level.getBlockState(probe).isAir()) {
                // 撞到实心方块了：船搁浅在岸上，脚下那块沙子下面的水跟船没关系，
                // 继续往下找只会报出一个低很多的水面，把水线误差算成「浮得很高」。
                return Double.NaN;
            }
        }
        return Double.NaN;
    }

    /** 船身所在位置的最近水面（默认往下探 {@value #SCAN_DOWN} 格）。 */
    public static double surfaceUnder(Level level, double x, double y, double z) {
        return surfaceUnder(level, x, y, z, SCAN_DOWN);
    }

    /** 这一格往下有几格水（到池底为止）。 */
    public static int depthBelow(Level level, BlockPos pos) {
        int depth = 0;
        BlockPos cursor = pos;
        while (depth < MAX_DEPTH && isWater(level, cursor)) {
            depth++;
            cursor = cursor.below();
        }
        return depth;
    }

    /** 世界坐标上这一个点（所在方块）是不是水。 */
    public static boolean isWaterAt(Level level, double x, double y, double z) {
        return isWater(level, BlockPos.containing(x, y, z));
    }
}
