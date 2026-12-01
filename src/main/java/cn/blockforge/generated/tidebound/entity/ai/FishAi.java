package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水里那几条 AI 共用的几个小工具：把目标点夹回水里、找水底、找一格能游过去的位置、
 * 以及「这个点鱼能不能整个身子舒舒服服待在里面」。
 *
 * <p>为什么单独拿一个类：鱼群、逃跑、捕食、特殊动作四个 Goal 都要做同一件事 ——
 * 「别把鱼指挥到岸上去、别指挥到墙里」。写在每个类里会抄四份，以后改一次要改四处。</p>
 *
 * <p>r49 加了两件事：</p>
 * <ol>
 *   <li>{@link #hasSpace} 会按<b>鱼自己的碰撞箱</b>检查目标点，大鱼进不去小洞；</li>
 *   <li>{@link #swimTo} 除了下目标，还会顺手让鱼朝那边看 —— 之前只有群游会转头，
 *       现在所有移动都带朝向。</li>
 * </ol>
 */
public final class FishAi {
    /** 一次目标搜索最多试几格（找不到就这轮放弃，等一会儿再来）。 */
    public static final int SEARCH_ATTEMPTS = 14;

    private FishAi() {
    }

    /** 从 {@code pos} 往下找水体最底下一格（最多 12 格），找不到就返回原位置。 */
    public static BlockPos bottomOf(Level level, BlockPos pos) {
        BlockPos cursor = pos;
        for (int i = 0; i < 12; i++) {
            BlockPos below = cursor.below();
            if (!level.getFluidState(below).is(FluidTags.WATER)) {
                return cursor;
            }
            cursor = below;
        }
        return cursor;
    }

    /** 从 {@code pos} 往上找水面（最多 12 格），返回最上面那一格水。 */
    public static BlockPos surfaceOf(Level level, BlockPos pos) {
        BlockPos cursor = pos;
        for (int i = 0; i < 12; i++) {
            BlockPos above = cursor.above();
            if (!level.getFluidState(above).is(FluidTags.WATER)) {
                return cursor;
            }
            cursor = above;
        }
        return cursor;
    }

    /** 这一格是不是水。 */
    public static boolean water(Level level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    /**
     * 目标点对这条鱼来说「能不能整个身子待住」。
     *
     * <p>检查三件事：脚下那几格都是水、按碰撞箱算不会被方块挡住、头顶留了一格水
     * （不然鱼会贴着水面露出一半）。</p>
     */
    public static boolean hasSpace(Level level, Vec3 point, double width, double height) {
        double half = Math.max(0.15D, width * 0.5D);
        double h = Math.max(0.3D, height);
        AABB box = new AABB(point.x - half, point.y, point.z - half,
                point.x + half, point.y + h, point.z + half);
        if (!level.noCollision(box)) {
            return false;
        }
        // 四个角 + 中心，底部和顶部都必须是水
        double[] offsets = {-half, half};
        for (double ox : offsets) {
            for (double oz : offsets) {
                if (!water(level, BlockPos.containing(point.x + ox, point.y + 0.05D, point.z + oz))
                        || !water(level, BlockPos.containing(point.x + ox, point.y + h - 0.05D,
                        point.z + oz))) {
                    return false;
                }
            }
        }
        return water(level, BlockPos.containing(point.x, point.y + 0.05D, point.z))
                && water(level, BlockPos.containing(point.x, point.y + h + 0.05D, point.z));
    }

    /**
     * 让鱼游向一个点，但目标必须在水里。
     *
     * <p>目标点不在水里时，沿「鱼 → 目标」这条线往回退，退到最后一格水里为止。
     * 这样鱼最多游到水边，不会擦着水面冲上岸。</p>
     */
    public static void moveToWater(PathfinderMob fish, Vec3 target, double speed) {
        Level level = fish.level();
        Vec3 from = fish.position();
        Vec3 clamped = clampToWater(level, from, target);
        if (clamped == null) {
            // 完全找不到水：原地小范围换一个方向，别卡死
            clamped = from.add(fish.getRandom().nextDouble() - 0.5D, 0.0D,
                    fish.getRandom().nextDouble() - 0.5D);
        }
        fish.getMoveControl().setWantedPosition(clamped.x, clamped.y, clamped.z, speed);
        // 群游、贴底这些动作不需要寻路，但要让朝向跟着走
        fish.getLookControl().setLookAt(clamped.x, clamped.y, clamped.z, 10.0F, 10.0F);
    }

    /** 把目标点夹到最后一格水里；整条线都不在水里就返回 {@code null}。 */
    public static Vec3 clampToWater(Level level, Vec3 from, Vec3 target) {
        if (water(level, BlockPos.containing(target))) {
            return target;
        }
        for (int step = 10; step >= 1; step--) {
            Vec3 point = from.add(target.subtract(from).scale(step / 10.0D));
            BlockPos pos = BlockPos.containing(point);
            if (water(level, pos)) {
                return new Vec3(pos.getX() + 0.5D, Math.min(point.y, pos.getY() + 0.85D),
                        pos.getZ() + 0.5D);
            }
        }
        return null;
    }

    /**
     * 找一个「有遮挡」的水格：上方两格之内有实心方块，鱼会觉得那是可以躲的暗处。
     * 鲶鱼用这个。
     */
    public static BlockPos shadySpotNear(Level level, BlockPos origin, int radius) {
        BlockPos best = null;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < 12; attempt++) {
            int dx = level.getRandom().nextInt(radius * 2 + 1) - radius;
            int dy = level.getRandom().nextInt(3) - 1;
            int dz = level.getRandom().nextInt(radius * 2 + 1) - radius;
            cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
            if (!water(level, cursor)) {
                continue;
            }
            boolean covered = !water(level, cursor.above()) || !water(level, cursor.above(2));
            if (covered) {
                best = cursor.immutable();
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // r49：挑一个「真的能游过去」的目标点
    // ------------------------------------------------------------------

    /**
     * 在鱼周围挑一个能游到的水点。
     *
     * <p>不是「随机一个坐标然后指望它」：每个候选点都要过三关 —— 是不是水、
     * 按鱼的碰撞箱算放不放得下、连线和鱼当前位置之间有没有中断（不会穿陆地）。</p>
     *
     * @param fish     要游的鱼（活鱼 / 食人鱼都行）
     * @param range    水平搜索半径（格）
     * @param vertical 上下浮动范围（格）
     * @param band     这种鱼喜欢待在水体的哪一层
     * @return 合格的目标点；试了 {@link #SEARCH_ATTEMPTS} 次都不行就返回 {@code null}
     */
    public static Vec3 pickSwimTarget(PathfinderMob fish, double range, int vertical,
                                      FishTraits.DepthBand band) {
        double[] size = bodySize(fish);
        return pickSwimTarget(fish, size[0], size[1], range, vertical, band);
    }

    /** 同上，但显式指定体型（活鱼按物种模型，其它水生生物按碰撞箱）。 */
    public static Vec3 pickSwimTarget(PathfinderMob fish, double width, double height, double range,
                                      int vertical, FishTraits.DepthBand band) {
        Level level = fish.level();
        Vec3 origin = fish.position();
        BlockPos originPos = fish.blockPosition();
        BlockPos bottom = bottomOf(level, originPos);
        BlockPos surface = surfaceOf(level, originPos);
        int waterDepth = Math.max(1, surface.getY() - bottom.getY() + 1);

        Vec3 best = null;
        double bestScore = -1.0E9D;
        for (int attempt = 0; attempt < SEARCH_ATTEMPTS; attempt++) {
            double angle = fish.getRandom().nextDouble() * Math.PI * 2.0D;
            double distance = range * (0.35D + 0.65D * fish.getRandom().nextDouble());
            double x = origin.x + Math.cos(angle) * distance;
            double z = origin.z + Math.sin(angle) * distance;
            double y = desiredY(fish, band, bottom, surface, waterDepth, vertical);
            if (y < bottom.getY() + 0.1D) {
                y = bottom.getY() + 0.1D;
            }
            Vec3 candidate = new Vec3(x, y, z);
            if (!water(level, BlockPos.containing(candidate))) {
                continue;
            }
            if (!hasSpace(level, candidate, width, height)) {
                continue;
            }
            if (!clearWaterLine(level, origin, candidate)) {
                continue;
            }
            // 稍微偏好「和现在朝向差不多」的方向：游起来更连贯，也不会原地掉头。
            // Minecraft 的 yaw 是度，0 = +Z（南），和数学角差 90 度，这里换算一次再比。
            float candidateYaw = (float) Math.toDegrees(angle) - 90.0F;
            double yawPenalty = Math.abs(net.minecraft.util.Mth.wrapDegrees(
                    candidateYaw - fish.getYRot()));
            double score = 1.0D - yawPenalty / 360.0D;
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    /** 按鱼的水层偏好算目标高度。 */
    private static double desiredY(PathfinderMob fish, FishTraits.DepthBand band, BlockPos bottom,
                                   BlockPos surface, int waterDepth, int vertical) {
        var random = fish.getRandom();
        double base;
        switch (band == null ? FishTraits.DepthBand.ANY : band) {
            case SURFACE -> base = surface.getY() + 0.15D - random.nextDouble() * 1.2D;
            case BOTTOM -> base = bottom.getY() + 0.12D + random.nextDouble() * 0.6D;
            case MID -> base = bottom.getY() + waterDepth * (0.35D + random.nextDouble() * 0.4D);
            default -> base = fish.getY() + (random.nextDouble() * 2.0D - 1.0D) * vertical;
        }
        // 至少留出上下各一格的活动余量
        double low = bottom.getY() + 0.15D;
        double high = surface.getY() + 0.75D;
        return Math.max(low, Math.min(high, base));
    }

    /** 一条水生物的体型（宽、高），活鱼按物种模型算，别的按碰撞箱。 */
    public static double[] bodySize(PathfinderMob fish) {
        if (fish instanceof LiveFishEntity live) {
            var model = cn.blockforge.generated.tidebound.fish.FishModels.get(live.getFishSpecies());
            return new double[]{Math.max(model.hitWidth(), 0.25D),
                    Math.max(model.hitHeight(), 0.25D)};
        }
        return new double[]{Math.max(fish.getBbWidth(), 0.25D), Math.max(fish.getBbHeight(), 0.25D)};
    }

    /**
     * 把「想去的那个点」修正成一个鱼真能站住的水点（鱼群、逃跑、捕食都用它）。
     *
     * <p>先试原目标：不在水里就沿连线夹回来，再检查空间和连线。都不行就在附近抖几格
     * 再试，最后才放弃 —— 放弃时调用方保持原来的目标，不会让鱼原地打转。</p>
     */
    public static Vec3 pickSwimTargetTowards(PathfinderMob fish, Vec3 wanted) {
        if (wanted == null) {
            return null;
        }
        Level level = fish.level();
        double[] size = bodySize(fish);
        double width = size[0];
        double height = size[1];
        Vec3 from = fish.position();
        Vec3 clamped = clampToWater(level, from, wanted);
        if (clamped != null && hasSpace(level, clamped, width, height)
                && clearWaterLine(level, from, clamped)) {
            return clamped;
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            double jitterX = (fish.getRandom().nextDouble() - 0.5D) * 2.0D;
            double jitterY = (fish.getRandom().nextDouble() - 0.5D) * 1.4D;
            double jitterZ = (fish.getRandom().nextDouble() - 0.5D) * 2.0D;
            Vec3 candidate = wanted.add(jitterX, jitterY, jitterZ);
            if (!water(level, BlockPos.containing(candidate))) {
                continue;
            }
            if (!hasSpace(level, candidate, width, height)) {
                continue;
            }
            if (!clearWaterLine(level, from, candidate)) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    /** 「鱼 → 目标」这条线是不是一路都有水（防止挑到墙另一边的水）。 */
    public static boolean clearWaterLine(Level level, Vec3 from, Vec3 to) {
        double distance = from.distanceTo(to);
        int steps = Math.max(2, (int) Math.ceil(distance * 2.0D));
        if (steps > 24) {
            steps = 24;
        }
        for (int i = 1; i <= steps; i++) {
            Vec3 point = from.add(to.subtract(from).scale(i / (double) steps));
            if (!water(level, BlockPos.containing(point))) {
                return false;
            }
        }
        return true;
    }

    /** 附近最近的一格水（跃出水面落错地方时用）。 */
    public static BlockPos nearestWater(Level level, BlockPos origin, int radius) {
        for (int r = 1; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = 1; dy >= -2; dy--) {
                        BlockPos candidate = origin.offset(dx, dy, dz);
                        if (water(level, candidate) && water(level, candidate.above())) {
                            return candidate;
                        }
                    }
                }
            }
        }
        return null;
    }
}
