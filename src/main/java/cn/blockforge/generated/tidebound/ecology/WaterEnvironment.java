package cn.blockforge.generated.tidebound.ecology;

import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishingSelection;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * 一片水的「环境快照」。
 *
 * <p>r48 之前，鱼只知道自己在哪个 {@link FishSpecies.Ecology} 里；现在还要知道
 * 水深、水层、水流、有没有水草、现在几点、什么天气、这片水域被捞得多狠。
 * 这些东西钓鱼、生成、AI、声呐、图鉴、水族箱都要用，所以统一从这里取，
 * 而不是各处各扫一遍方块。</p>
 *
 * <p><b>性能约定</b>：这个类的 {@link #sample} 是「一次算一小块」，不要在实体每 tick
 * 调 —— 实体自己按 40~80 tick 的间隔采样并缓存（见 {@code LiveFishEntity}）。
 * 单次采样只碰几十个方块，不会遍历区块。</p>
 */
public record WaterEnvironment(FishSpecies.Ecology zone, int depth, int room, FlowKind flow,
                               boolean plants, TimePhase time, WeatherKind weather, int chunkX,
                               int chunkZ, float pressure) {

    /** 水流状态。 */
    public enum FlowKind {
        /** 静水：水潭、水族箱、封闭海湾。 */
        STILL("still"),
        /** 缓流：河道、海岸。 */
        FLOWING("flowing"),
        /** 急流：河道收窄、瀑布口。 */
        RAPIDS("rapids"),
        /** 瀑布正下方。 */
        FALLS("falls");

        private final String id;

        FlowKind(String id) {
            this.id = id;
        }

        public String getId() {
            return this.id;
        }

        public String getTranslationKey() {
            return "flow.tidebound." + this.id;
        }
    }

    /** 淡水还是海水 —— Minecraft 没有真盐度，这里按水域类型和群系做一个简化判定。 */
    public enum WaterKind {
        FRESH("fresh"),
        MARINE("marine");

        private final String id;

        WaterKind(String id) {
            this.id = id;
        }

        public String getId() {
            return this.id;
        }

        public String getTranslationKey() {
            return "water.tidebound." + this.id;
        }
    }

    public WaterKind waterKind() {
        return this.zone == FishSpecies.Ecology.FRESHWATER ? WaterKind.FRESH : WaterKind.MARINE;
    }

    /** 这片水能不能容下这条鱼（水柱高度够不够）。 */
    public boolean fits(FishTraits traits) {
        return traits.fitsRoom(Math.max(1, this.room));
    }

    /** 在这片水里钓鱼时，这条鱼的权重系数（时间 × 天气 × 水层）。 */
    public float factorFor(FishTraits traits) {
        return traits.timeFactor(this.time) * traits.weatherFactor(this.weather)
                * traits.depthFactor(this.depth);
    }

    /**
     * 采一次样。
     *
     * @param pos 必须是水里的一格
     */
    public static WaterEnvironment sample(ServerLevel level, BlockPos pos) {
        // r64.1：落点逻辑收拢到 FishingSelection，钓鱼 / 声呐 / 实体采样到处都同一个答案
        BlockPos water = FishingSelection.waterPosition(level, pos);
        int depth = FishDrops.waterDepth(level, water, 48);
        int room = FishDrops.waterRoom(level, water, 48);
        FishSpecies.Ecology zone = FishDrops.zoneAt(level, water);
        return new WaterEnvironment(zone, depth, room, flowAt(level, water), plantsAt(level, water),
                TimePhase.of(level.getDayTime()), weatherAt(level, water), water.getX() >> 4,
                water.getZ() >> 4, AquaticEcologyManager.pressureAt(level, water));
    }

    /** 水在不在流、流得急不急。只看当前这一格的流体状态，不做范围扫描。 */
    public static FlowKind flowAt(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.is(FluidTags.WATER)) {
            return FlowKind.STILL;
        }
        // 瀑布：上面几格是「往下落的水」
        for (int i = 1; i <= 3; i++) {
            BlockPos abovePos = pos.above(i);
            FluidState above = level.getFluidState(abovePos);
            if (!above.is(FluidTags.WATER)) {
                break;
            }
            if (above.getFlow(level, abovePos).y < -0.25D) {
                return FlowKind.FALLS;
            }
        }
        Vec3 flow = fluid.getFlow(level, pos);
        double speed = flow.length();
        if (speed > 0.55D) {
            return FlowKind.RAPIDS;
        }
        if (speed > 0.02D) {
            return FlowKind.FLOWING;
        }
        return FlowKind.STILL;
    }

    /**
     * 附近有没有海草/海带。只检查上下左右 10 格 + 周围 8 格，够判断「这是不是一片海草区」了，
     * 不会去扫整个建筑。
     */
    public static boolean plantsAt(ServerLevel level, BlockPos pos) {
        for (int i = -1; i <= 1; i++) {
            if (isPlant(level.getBlockState(pos.above(i))) || isPlant(level.getBlockState(pos.below(i)))) {
                return true;
            }
        }
        for (int dx = -2; dx <= 2; dx += 2) {
            for (int dz = -2; dz <= 2; dz += 2) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (isPlant(level.getBlockState(pos.offset(dx, dy, dz)))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isPlant(BlockState state) {
        return state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
                || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }

    /** 现在是什么天气（不修改原版天气，只是读）。 */
    public static WeatherKind weatherAt(ServerLevel level, BlockPos pos) {
        if (!level.canSeeSky(pos)) {
            // 水下/洞里：天气影响很小，当成晴天处理，免得洞穴鱼也跟着「下雨更活跃」
            return WeatherKind.CLEAR;
        }
        if (level.isThundering()) {
            return WeatherKind.STORM;
        }
        return level.isRaining() ? WeatherKind.RAIN : WeatherKind.CLEAR;
    }
}
