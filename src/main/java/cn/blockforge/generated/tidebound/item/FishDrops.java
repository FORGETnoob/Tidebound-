package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 摇一条鱼：按水域类型、深浅、昼夜、鱼竿运气抽。
 *
 * <p>r32 起不再按「剧情岛」分池子了，而是按自然水域（{@link FishSpecies.Ecology}）：
 * 在河里钓到的是淡水鱼，沙滩边是甲壳类和沙丁鱼，珊瑚礁有色鱼，
 * 外海有金枪鱼和鲨鱼，往深水里抛才有深海怪鱼。同一条河里白天和夜里也不一样。</p>
 */
public final class FishDrops {
    private FishDrops() {
    }

    // ------------------------------------------------------------------
    // 水域判定
    // ------------------------------------------------------------------

    /** 往下数多深还是水；超过 {@code limit} 就停。 */
    public static int waterDepth(ServerLevel level, BlockPos pos, int limit) {
        int depth = 0;
        for (int i = 0; i < limit; i++) {
            if (!level.getFluidState(pos.below(i)).is(FluidTags.WATER)) {
                break;
            }
            depth++;
        }
        return depth;
    }

    /**
     * 从这一格往上有多少格连续的水 —— 也就是这条鱼出生时头顶有多少游动空间。
     *
     * <p>大鱼不能在小水洼里刷出来：刷出来只会卡在水底方块里或者半个身子露在外面。</p>
     */
    public static int waterRoom(ServerLevel level, BlockPos pos, int limit) {
        int room = 0;
        for (int i = 0; i < limit; i++) {
            if (!level.getFluidState(pos.above(i)).is(FluidTags.WATER)) {
                break;
            }
            room++;
        }
        return room;
    }

    /**
     * 这一格水属于哪类水域。
     *
     * <p>判定顺序：先看生物群系名，再看水深。生物群系 id 里带 river / swamp → 淡水；
     * 带 coral / warm_ocean / lukewarm_ocean / jungle → 珊瑚礁；带 beach / shore → 海岸；
     * 剩下的按水深分：浅的是海岸，十几格以上的就是深海。</p>
     */
    public static FishSpecies.Ecology zoneAt(ServerLevel level, BlockPos pos) {
        int depth = waterDepth(level, pos, 48);
        String biome = biomePath(level, pos);
        if (biome.contains("river") || biome.contains("swamp")) {
            return FishSpecies.Ecology.FRESHWATER;
        }
        if (biome.contains("lush_caves") || biome.contains("dripstone")) {
            return depth >= 10 ? FishSpecies.Ecology.DEEP : FishSpecies.Ecology.FRESHWATER;
        }
        if (biome.contains("coral") || biome.contains("warm_ocean") || biome.contains("lukewarm_ocean")
                || biome.contains("jungle")) {
            return FishSpecies.Ecology.REEF;
        }
        if (biome.contains("beach") || biome.contains("shore") || biome.contains("stony")) {
            return depth >= 12 ? FishSpecies.Ecology.OCEAN : FishSpecies.Ecology.COAST;
        }
        if (depth >= 14) {
            return FishSpecies.Ecology.DEEP;
        }
        if (depth >= 5) {
            return FishSpecies.Ecology.OCEAN;
        }
        if (biome.contains("ocean") || biome.contains("frozen") || biome.contains("cold")) {
            return FishSpecies.Ecology.COAST;
        }
        return FishSpecies.Ecology.FRESHWATER;
    }

    private static String biomePath(ServerLevel level, BlockPos pos) {
        ResourceLocation id = level.getBiome(pos).unwrapKey().map(key -> key.location()).orElse(null);
        return id == null ? "" : id.getPath();
    }

    /**
     * 深浅：往下数 24 格，10 格以上算深。
     *
     * <p>r64.1：先把位置落到真正的水里再数 —— 浮漂停在水面时它的 {@code blockPosition()}
     * 经常是水面上方那一格空气，直接从空气往下数就是 0 格，深海会被判成浅水。
     * 判定规则本身（10 格）没有变，见 {@link FishingSelection#rodHabitat}。</p>
     */
    public static FishSpecies.Habitat habitatAt(ServerLevel level, BlockPos pos) {
        return FishingSelection.rodHabitat(
                waterDepth(level, FishingSelection.waterPosition(level, pos), 24));
    }

    // ------------------------------------------------------------------
    // 摇鱼
    // ------------------------------------------------------------------

    /**
     * r64：利维坦的固定捕获概率 —— 0.8%。
     *
     * <p>这是<b>唯一</b>一个决定利维坦出现率的数字。它不乘鱼竿幸运、不乘鱼竿档次、
     * 不乘鱼饵系数、不乘天气/时段/水层/捕捞压力：只要环境够格，七档鱼竿、
     * 任何鱼饵拿到的都是同一个 0.8%。r63 那套「基础值 + 竿位加成、再夹一个上限」
     * 的加法链已经整条删掉，随机判定点也从两处收拢到 {@link #roll} 一处。</p>
     *
     * <p>环境不够格（浅水、水域类型不是深海、钩下连续水柱不足 {@link #LEVIATHAN_MIN_DEPTH} 格）
     * 时为 0 —— 由 {@link #leviathanWater} 判断，它只做布尔筛选，不碰概率值。</p>
     */
    public static final float LEVIATHAN_CHANCE = 0.008F;

    /**
     * 自然刷鱼（{@code rollForSpawn}，{@link FishSpecies.Habitat#ANY}）用的野生刷新率。
     *
     * <p>野生活鱼实体不是「玩家捕获」，不适用 r64 的固定 0.8%；这一步沿用 r63 的稀有度，
     * 免得深海里活体利维坦刷屏。</p>
     */
    public static final float LEVIATHAN_WILD_CHANCE = 0.0008F;

    /** 利维坦只认至少这么深的水（钩子下方连续水柱）。 */
    public static final int LEVIATHAN_MIN_DEPTH = 20;

    /** 这一竿的环境够不够格让利维坦出现。只做布尔判断，不改概率。 */
    public static boolean leviathanWater(FishSpecies.Habitat habitat, WaterEnvironment env) {
        if (env == null || habitat == FishSpecies.Habitat.SHALLOW) {
            return false;
        }
        // 注意：浮漂停在水面时 env.room() 只有 1（头顶就是空气），那是给活鱼用的
        // 「游动空间」，不能拿来当钓点条件。这里只看钩子下方的连续水深。
        return env.zone() == FishSpecies.Ecology.DEEP
                && env.depth() >= LEVIATHAN_MIN_DEPTH;
    }

    /**
     * 这一竿的利维坦概率。
     *
     * <p>玩家捕获：环境够格就是固定 0.8%，不够格是 0。注意签名里<b>没有</b>鱼竿参数 ——
     * 每个档次拿到的是同一个数字，从签名上就不可能再漏进「传说竿 +0.2%」这种加成。
     * 自然刷鱼（{@code Habitat.ANY}）走另一条固定值，见 {@link #LEVIATHAN_WILD_CHANCE}。</p>
     */
    public static float leviathanChance(FishSpecies.Habitat habitat, WaterEnvironment env) {
        if (!leviathanWater(habitat, env)) {
            return 0.0F;
        }
        return habitat == FishSpecies.Habitat.ANY ? LEVIATHAN_WILD_CHANCE : LEVIATHAN_CHANCE;
    }

    /**
     * 按水域、深浅、昼夜、鱼竿摇一条鱼。
     *
     * @param habitat 浅水还是深水
     * @param night   是不是夜里
     * @param rod     手上的鱼竿档次
     * @param zone    当前水域类型
     */
    public static FishSpecies roll(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                   RodTier rod, FishSpecies.Ecology zone) {
        return roll(random, habitat, night, rod, zone, null);
    }

    /**
     * 带环境快照的摇鱼（r48）。
     *
     * <p>除了原来那几道筛子（水域、深浅、昼夜、稀有度），还会乘上这条鱼的
     * <b>作息 / 天气 / 水层偏好</b>，以及这片水的<b>捕捞压力</b>。所以同一个海湾，
     * 下雨的黄昏和晴朗的正午能钓到的东西不一样；被捞狠了的水域，稀有鱼也会变少。</p>
     *
     * @param env 环境快照；{@code null} 时退化成 r47 的老行为
     */
    public static FishSpecies roll(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                   RodTier rod, FishSpecies.Ecology zone,
                                   cn.blockforge.generated.tidebound.ecology.WaterEnvironment env) {
        return roll(random, habitat, night, rod, zone, env, null);
    }

    public static FishSpecies roll(RandomSource random, FishSpecies.Habitat habitat, boolean night,
                                   RodTier rod, FishSpecies.Ecology zone,
                                   cn.blockforge.generated.tidebound.ecology.WaterEnvironment env, Bait bait) {
        // r64：整场钓鱼<b>只有这里</b>摇一次利维坦。摇中就直接返回，不再走下面的普通权重表；
        // 没摇中就一次性进入普通鱼种摇号。等待、咬钩、搏鱼、结算都用已经存下的鱼种，
        // 不会在别的环节再判一次。
        float leviathan = leviathanChance(habitat, env);
        if (leviathan > 0.0F && random.nextFloat() < leviathan) {
            return FishSpecies.LEVIATHAN;
        }
        float[] weights = weights(habitat, night, rod, zone, env);
        float total = 0.0F;
        for (FishSpecies species : FishSpecies.values()) {
            int index = species.ordinal();
            if (bait != null) weights[index] *= bait.speciesMultiplier(species);
            total += weights[index];
        }
        if (total <= 0.0F) return fallback(zone);
        float roll = random.nextFloat() * total;
        float cursor = 0.0F;
        for (FishSpecies species : FishSpecies.values()) {
            cursor += weights[species.ordinal()];
            if (roll < cursor) return species;
        }
        return fallback(zone);
    }

    /** Select deterministically by expected attraction in the existing pool; use wait time to break ties. */
    public static Bait selectBait(java.util.EnumSet<Bait> available, FishSpecies.Habitat habitat, boolean night,
                                  RodTier rod, cn.blockforge.generated.tidebound.ecology.WaterEnvironment env) {
        if (available.isEmpty()) return null;
        float[] weights = weights(habitat, night, rod, env.zone(), env);
        Bait best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (Bait bait : available) {
            double score = 0;
            for (FishSpecies species : FishSpecies.values()) {
                score += weights[species.ordinal()] * (bait.speciesMultiplier(species) - 1.0F);
            }
            if (score > bestScore || score == bestScore && bait.waitMultiplier() < best.waitMultiplier()) {
                best = bait;
                bestScore = score;
            }
        }
        return best;
    }

    private static float[] weights(FishSpecies.Habitat habitat, boolean night, RodTier rod, FishSpecies.Ecology zone,
                                   cn.blockforge.generated.tidebound.ecology.WaterEnvironment env) {
        float luck = rod.getLuck();
        float[] weights = new float[FishSpecies.values().length];
        for (FishSpecies species : FishSpecies.values()) {
            if (!inPool(species, zone)) {
                weights[species.ordinal()] = 0.0F;
                continue;
            }
            if (species.isNightOnly() && !night) {
                weights[species.ordinal()] = 0.0F;
                continue;
            }
            // r63：利维坦不进普通权重池 —— 它只走上面的独立特殊捕获闸门。
            // 这样鱼饵的 speciesMultiplier、幸运加成和环境倍率都不会再把它一起放大。
            if (species == FishSpecies.LEVIATHAN) {
                weights[species.ordinal()] = 0.0F;
                continue;
            }
            if (habitat == FishSpecies.Habitat.SHALLOW && species.getHabitat() == FishSpecies.Habitat.DEEP) {
                weights[species.ordinal()] = 0.0F;
                continue;
            }
            if (habitat == FishSpecies.Habitat.DEEP && species.getHabitat() == FishSpecies.Habitat.SHALLOW) {
                weights[species.ordinal()] = 0.0F;
                continue;
            }
            // 越稀有的鱼，好竿子的加成越明显
            float boost = 1.0F + luck * (1.0F + species.getRarity().ordinal() * 0.9F);
            float weight = species.getRarity().getBaseWeight() * boost;
            if (env != null) {
                cn.blockforge.generated.tidebound.ecology.FishTraits traits =
                        cn.blockforge.generated.tidebound.ecology.FishTraits.of(species);
                weight *= env.factorFor(traits);
                weight *= flowFactor(species, env.flow());
                // 捞得太狠的水域：鱼还在，但明显更少。r71 起稀有鱼掉得更狠 ——
                // 常见鱼只是变少，稀有鱼几乎被捞干净，这才是「过度捕捞」该有的样子。
                weight *= pressureFactor(species.getRarity(), env.pressure());
                // 鱼太大、这片水装不下：几乎不会在这钓到
                if (env.room() < traits.tankMinDepth()) {
                    weight *= 0.3F;
                }
            }
            weights[species.ordinal()] = weight;
        }
        return weights;
    }

    /**
     * 捕捞压力对一条鱼的压制系数（r71）。
     *
     * <p>r48 的做法是「所有鱼按同一比例变少」—— 结果是被捞狠的水域只是整体更难钓，
     * 稀有鱼和沙丁鱼掉的幅度一模一样，玩家感觉不到「好鱼被捞没了」。现在分两层：</p>
     *
     * <ul>
     *   <li>基础层：压力满格时所有鱼一起 −55%，水域整体变稀；</li>
     *   <li>稀有层：越稀有的鱼额外损失越多，压力满格时传说鱼只剩三分之一不到。</li>
     * </ul>
     *
     * <p>压力为 0 时两层都是 1.0，所以新水域、老存档、以及利维坦那 0.8%（它根本不在
     * 这张权重表里）都不受影响。</p>
     */
    public static float pressureFactor(FishRarity rarity, float pressure) {
        float exhaustion = Mth.clamp(
                pressure / cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager.MAX_PRESSURE,
                0.0F, 1.0F);
        float extra = switch (rarity) {
            case COMMON -> 0.0F;
            case UNCOMMON -> 0.15F;
            case RARE -> 0.30F;
            case EPIC -> 0.45F;
            case LEGENDARY, MYTHICAL, BOSS -> 0.60F;
        };
        return (1.0F - 0.55F * exhaustion) * (1.0F - extra * exhaustion);
    }

    /**
     * 水流偏好。
     *
     * <p>Minecraft 没有真的流体物理，这里只按「这一格水在不在流、流得急不急」做一个轻量偏好：
     * 鲑鱼、河流鲈喜欢急流和瀑布下面，鲤鱼、鲶鱼、鳗鱼更喜欢静水潭，礁石鱼偏爱缓流。
     * 别的鱼一律 1.0，不受影响。</p>
     */
    public static float flowFactor(FishSpecies species, cn.blockforge.generated.tidebound.ecology.WaterEnvironment.FlowKind flow) {
        if (flow == null) {
            return 1.0F;
        }
        boolean fast = flow == cn.blockforge.generated.tidebound.ecology.WaterEnvironment.FlowKind.RAPIDS
                || flow == cn.blockforge.generated.tidebound.ecology.WaterEnvironment.FlowKind.FALLS;
        boolean calm = flow == cn.blockforge.generated.tidebound.ecology.WaterEnvironment.FlowKind.STILL;
        return switch (species) {
            case SALMON, RIVER_BASS, TIGERFISH, NEEDLEFISH, GAR -> fast ? 1.35F : calm ? 0.8F : 1.0F;
            case CARP, GIANT_CARP, CATFISH, EEL, BLOBFISH, CRYSTAL_FISH, OLD_PIKE -> calm ? 1.3F
                    : fast ? 0.55F : 0.95F;
            default -> 1.0F;
        };
    }

    /** 旧签名：不限水域。 */
    public static FishSpecies roll(RandomSource random, FishSpecies.Habitat habitat, boolean night, RodTier rod) {
        return roll(random, habitat, night, rod, FishSpecies.Ecology.COAST);
    }

    private static boolean inPool(FishSpecies species, FishSpecies.Ecology zone) {
        if (zone == null || zone == FishSpecies.Ecology.ANY) {
            return true;
        }
        return species.getEcology() == zone || species.getEcology() == FishSpecies.Ecology.ANY;
    }

    private static FishSpecies fallback(FishSpecies.Ecology zone) {
        // r64.1：兜底鱼也要排除利维坦，否则它会在概率表为空时绕过那 0.8%
        return FishingSelection.fallback(zone);
    }

    /** 活鱼实体自然刷新时用：水里随机挑一条能在这儿活的鱼。 */
    public static FishSpecies rollForSpawn(RandomSource random, FishSpecies.Ecology zone) {
        return rollForSpawn(random, zone, false);
    }

    /**
     * 活鱼实体自然刷新：除了水域还要看昼夜 —— 夜行鱼只在夜里出现。
     *
     * @param night 当地现在是不是夜里
     */
    public static FishSpecies rollForSpawn(RandomSource random, FishSpecies.Ecology zone, boolean night) {
        return roll(random, FishSpecies.Habitat.ANY, night, RodTier.VANILLA, zone);
    }

    /** r48：带环境快照的自然刷新（天气 / 水层 / 捕捞压力都会影响出什么鱼）。 */
    public static FishSpecies rollForSpawn(RandomSource random, FishSpecies.Ecology zone, boolean night,
                                           cn.blockforge.generated.tidebound.ecology.WaterEnvironment env) {
        return roll(random, FishSpecies.Habitat.ANY, night, RodTier.VANILLA, zone, env);
    }

    /** 任意浅水。 */
    public static FishSpecies randomSpecies(RandomSource random) {
        return roll(random, FishSpecies.Habitat.SHALLOW, false, RodTier.VANILLA, FishSpecies.Ecology.COAST);
    }

    /** 食人鱼、大鱼掉落：至少是鳗鱼级别。 */
    public static FishSpecies randomBigSpecies(RandomSource random) {
        FishSpecies species = roll(random, FishSpecies.Habitat.DEEP, false, RodTier.MASTER,
                FishSpecies.Ecology.DEEP);
        if (species.getRarity().ordinal() < FishRarity.UNCOMMON.ordinal()) {
            return FishSpecies.EEL;
        }
        return species;
    }

    /** 强化鱼竿及以上的收获：小鱼明显变少，值钱的鱼变多。 */
    public static FishSpecies randomPremiumSpecies(RandomSource random) {
        return roll(random, FishSpecies.Habitat.ANY, false, RodTier.REINFORCED, FishSpecies.Ecology.OCEAN);
    }

    /** 新手鱼竿/鱼饵上来的鱼：体型偏小，不至于一竿就毕业。 */
    public static FishSpecies randomStarterSpecies(RandomSource random) {
        return roll(random, FishSpecies.Habitat.SHALLOW, false, RodTier.VANILLA, FishSpecies.Ecology.COAST);
    }
}
