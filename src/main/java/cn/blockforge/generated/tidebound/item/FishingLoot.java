package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 一竿能钓上什么。
 *
 * <p>原版那张钓鱼战利品表（马鞍、绊线钩、破靴子）整个不要了：收竿只会见到
 * 模组自己的鱼、杂货和鱼饵。鱼种按水域类型、深浅、昼夜和鱼竿档次摇。</p>
 */
public final class FishingLoot {
    private FishingLoot() {
    }

    /** 钓上来的杂货。海草和破渔网是鱼饵的原料，贝壳能磨骨粉。 */
    public static ItemStack randomJunk(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll < 40) {
            return new ItemStack(ModItems.SEAWEED.get(), 1 + random.nextInt(3));
        }
        if (roll < 65) {
            return new ItemStack(ModItems.TORN_NET.get(), 1 + random.nextInt(2));
        }
        if (roll < 88) {
            return new ItemStack(ModItems.SHELL.get(), 1 + random.nextInt(2));
        }
        return new ItemStack(ModItems.RUSTY_HOOK.get(), 1 + random.nextInt(2));
    }

    /**
     * 造一条钓上来的鱼。
     *
     * @param habitat 钩子下面是浅水还是深水
     * @param night   是不是夜里
     * @param rod     用的哪一档鱼竿
     * @param bait    这一竿有没有吃鱼饵
     * @param zone    水域类型
     */
    public static ItemStack createCatch(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                        RodTier rod, boolean bait, FishSpecies.Ecology zone) {
        FishSpecies species = FishDrops.roll(random, habitat, night, rod, zone);
        int gradeBonus = rod.getGradeBonus() + (bait ? 1 : 0);
        float luck = rod.getLuck() + (bait ? 0.3F : 0.0F);
        return FishItem.create(species, random, gradeBonus, luck);
    }

    /**
     * 原版鱼竿的一竿：六成鱼、两成半杂货、剩下的是鱼饵和珍珠。
     */
    public static List<ItemStack> rollVanillaRod(RandomSource random, FishSpecies.Ecology zone) {
        return rollVanillaRod(random, zone, null);
    }

    /** r48：带环境快照的版本 —— 天气、时段、水深都会影响这一竿出什么。 */
    public static List<ItemStack> rollVanillaRod(RandomSource random, FishSpecies.Ecology zone,
                                                 WaterEnvironment env) {
        List<ItemStack> drops = new ArrayList<>();
        int roll = random.nextInt(1000);
        boolean night = env != null && env.time().isDark();
        if (roll < 600) {
            drops.add(FishItem.create(FishDrops.roll(random, FishingSelection.compatHabitat(env),
                    night, RodTier.VANILLA, zone, env), random));
        } else if (roll < 850) {
            drops.add(randomJunk(random));
            if (random.nextInt(4) == 0) {
                drops.add(randomJunk(random));
            }
        } else if (roll < 960) {
            // 偶尔会从海底勾上来一颗珍珠，做精密鱼钩要用
            drops.add(new ItemStack(ModItems.PEARL.get()));
        } else {
            drops.add(new ItemStack(ModItems.BAIT.get(), 1 + random.nextInt(3)));
        }
        return drops;
    }

    /** 原版有效收竿兜底：用了鱼饵必定上鱼，偏好和品质与搏鱼共用同一份配置。 */
    public static List<ItemStack> rollWithBait(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                               FishSpecies.Ecology zone, WaterEnvironment env, Bait bait) {
        var species = FishDrops.roll(random, habitat, night, RodTier.VANILLA, zone, env, bait);
        return List.of(FishItem.create(species, random, bait.gradeBonus(), bait.catchLuck()));
    }

    /** 模组鱼竿的一竿：一条鱼，偶尔再搭点杂货。 */
    public static List<ItemStack> rollForRod(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                             RodTier rod, boolean bait, FishSpecies.Ecology zone) {
        return rollForRod(random, habitat, night, rod, bait ? Bait.BASIC : null, zone, null);
    }

    public static List<ItemStack> rollForRod(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                             RodTier rod, Bait bait, FishSpecies.Ecology zone,
                                             WaterEnvironment env) {
        List<ItemStack> drops = new ArrayList<>();
        FishSpecies species = FishDrops.roll(random, habitat, night, rod, zone, env, bait);
        drops.add(FishItem.create(species, random,
                rod.getGradeBonus() + (bait == null ? 0 : bait.gradeBonus()),
                rod.getLuck() + (bait == null ? 0.0F : bait.catchLuck())));
        if (random.nextInt(3) == 0) {
            drops.add(randomJunk(random));
        }
        return drops;
    }

    /** 这堆东西里第一条鱼（没有就是 null）。 */
    public static ItemStack firstFish(List<ItemStack> drops) {
        for (ItemStack stack : drops) {
            if (stack.getItem() instanceof FishItem) {
                return stack;
            }
        }
        return null;
    }
}
