package cn.blockforge.generated.tidebound.fish;

import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.tags.FluidTags;

/**
 * 造一条「钓上来」的鱼。
 *
 * <p>整个模组只有这里会新建鱼获物品，别处一律从这里拿 —— 这样重量、体长、品质、
 * 变种、时间、水域、水深、鱼饵、钓法就永远不会漏存某一项。</p>
 *
 * <p>重量不是随便摇的：下限和上限来自 {@link FishSpecies} 的数据库，巨型变种再乘 1.6，
 * 所以「3 两的鲱鱼」不会有，「两米长的小虾」也不会有。</p>
 */
public final class FishCatchFactory {
    private FishCatchFactory() {
    }

    /** 造一条鱼，环境信息留空（之后再 {@link #enrich} 补）。 */
    public static ItemStack create(FishSpecies species, RandomSource random, int gradeBonus, float luck) {
        FishVariant variant = FishVariant.roll(random, luck);
        float weight = Mth.lerp(random.nextFloat(), species.getMinWeight(), species.getMaxWeight());
        if (variant == FishVariant.GIANT) {
            weight *= 1.6F;
        }
        float roundedWeight = Math.round(weight * 100.0F) / 100.0F;
        FishGrade grade = FishGrade.roll(random);
        for (int i = 0; i < gradeBonus; i++) {
            FishGrade another = FishGrade.roll(random);
            if (another.ordinal() > grade.ordinal()) {
                grade = another;
            }
        }
        FishCatchData data = new FishCatchData(species, roundedWeight,
                FishCatchData.lengthFor(species, roundedWeight), grade, variant,
                0L, "", FishCatchData.UNKNOWN_DEPTH, FishCatchData.NO_BAIT,
                FishingMethod.HAND, "");
        return toStack(data);
    }

    /** 按一份已经算好的数据造物品。 */
    public static ItemStack toStack(FishCatchData data) {
        ItemStack stack = new ItemStack(ModItems.FISHES.get(data.getSpecies()).get());
        data.applyTo(stack);
        return stack;
    }

    /**
     * 补上「在哪儿、多深、用什么饵、怎么弄上来的」。
     *
     * <p>不是鱼、或者已经记过捕获地点的物品会原样返回，所以可以放心多处调用。</p>
     */
    public static ItemStack enrich(ItemStack stack, ServerLevel level, BlockPos pos,
                                   FishingMethod method, String baitUsed) {
        if (stack.isEmpty() || !(stack.getItem() instanceof FishItem) || level == null) {
            return stack;
        }
        CompoundTag tag = stack.getOrCreateTag();
        tag.putLong(FishCatchData.TAG_CATCH_TIME, level.getGameTime());
        tag.putString(FishCatchData.TAG_METHOD, method.getId());
        if (baitUsed != null && !baitUsed.isEmpty()) {
            tag.putString(FishCatchData.TAG_BAIT_USED, baitUsed);
        }
        if (!tag.contains(FishCatchData.TAG_CATCH_BIOME)) {
            tag.putString(FishCatchData.TAG_CATCH_BIOME, biomeId(level, pos));
        }
        tag.putInt(FishCatchData.TAG_WATER_DEPTH, waterDepth(level, pos));
        return stack;
    }

    /** 这个位置是什么生物群系，例如 {@code minecraft:deep_cold_ocean}。 */
    public static String biomeId(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return "";
        }
        Holder<Biome> biome = level.getBiome(pos);
        return biome.unwrapKey().map(ResourceKey::location).map(ResourceLocation::toString).orElse("");
    }

    /** 从这一格往下数有多少格水（最多数 64 格）。 */
    public static int waterDepth(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return FishCatchData.UNKNOWN_DEPTH;
        }
        int depth = 0;
        for (int i = 0; i < 64; i++) {
            FluidState fluid = level.getFluidState(pos.below(i));
            if (!fluid.is(FluidTags.WATER)) {
                break;
            }
            depth++;
        }
        return depth;
    }
}
