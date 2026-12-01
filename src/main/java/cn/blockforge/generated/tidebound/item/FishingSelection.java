package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;

/**
 * 「这一竿算在哪一层水」的统一判定（r64.1 抽出来的）。
 *
 * <p>抽出来是因为同一段逻辑原来在三个地方各写了一遍，而三处的写法还不完全一样：
 * {@code FishDrops.habitatAt}、{@code WaterEnvironment.sample}、{@code FishingLoot}
 * 各扫各的，结果同一个浮漂在不同系统里被算成不同深度 —— 最典型的症状是
 * <b>浮漂明明停在深海上，栖息层却判成浅水</b>，利维坦因此永远不出现。</p>
 *
 * <p>根因：浮漂浮在水面时，它的 {@code blockPosition()} 常常是水面<b>上方那一格空气</b>，
 * 从空气往下数水深得到 0。{@link #waterPosition} 于是先往下探三格把位置落到真正的水里，
 * 之后所有判定都从这个位置出发。</p>
 */
public final class FishingSelection {
    /** 往下探几格找水（浮漂在水面上时最多差两格）。 */
    private static final int SNAP_DOWN = 3;
    /** 多少格以下算深水（和 {@code FishDrops.habitatAt} 的老规则一致）。 */
    private static final int DEEP_DEPTH = 10;

    private FishingSelection() {
    }

    /**
     * 把「可能悬在水面上方」的位置落到真正的水里。
     *
     * <p>本身就是水就直接用；否则往下探最多 {@value #SNAP_DOWN} 格，找到第一格水就用它。
     * 三格都没水（比如鱼竿挂在半空）就原样返回 —— 调用方拿到的深度会是 0，
     * 自然退回浅水，不会抛异常。</p>
     */
    public static BlockPos waterPosition(ServerLevel level, BlockPos pos) {
        if (level.getFluidState(pos).is(FluidTags.WATER)) {
            return pos;
        }
        for (int i = 1; i <= SNAP_DOWN; i++) {
            BlockPos probe = pos.below(i);
            if (level.getFluidState(probe).is(FluidTags.WATER)) {
                return probe;
            }
        }
        return pos;
    }

    /** 水深 → 栖息层。10 格及以上算深海。 */
    public static FishSpecies.Habitat rodHabitat(int depth) {
        return depth >= DEEP_DEPTH ? FishSpecies.Habitat.DEEP : FishSpecies.Habitat.SHALLOW;
    }

    /**
     * 环境快照 → 栖息层。没有快照（原版鱼竿、命令、测试调用）时按浅水算，
     * 和 r64 之前的默认行为一致。
     */
    public static FishSpecies.Habitat compatHabitat(WaterEnvironment env) {
        return env == null ? FishSpecies.Habitat.SHALLOW : rodHabitat(env.depth());
    }

    /**
     * 「这个水域类型里随便来一条能白天钓的鱼」。
     *
     * <p>比 r64 多的那条 {@code != LEVIATHAN}：利维坦是深海的固定 0.8% 特殊判定，
     * 如果不排除，它就会成为某些水域类型的兜底鱼 —— 一旦掉进兜底分支，
     * 概率表里那个 0.8% 就白算了。其它鱼的行为完全不变。</p>
     */
    public static FishSpecies fallback(FishSpecies.Ecology zone) {
        for (FishSpecies species : FishSpecies.values()) {
            if (species != FishSpecies.LEVIATHAN
                    && species.getEcology() == zone
                    && !species.isNightOnly()) {
                return species;
            }
        }
        return FishSpecies.SARDINE;
    }
}
