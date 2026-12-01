package cn.blockforge.generated.tidebound.ecology;

import cn.blockforge.generated.tidebound.item.FishSpecies;

/**
 * 每种鱼的「生态性格」—— r48 新增的一层数据。
 *
 * <p>这里只放<b>描述</b>，不放行为代码：鱼群规模、会不会捕食、什么时间活跃、
 * 喜欢什么天气、待在水体的哪一层、有没有招牌动作、养在水族箱里需要什么。
 * 真正常跑的逻辑在 {@code entity/ai} 的 Goal 和 {@code LiveFishEntity} 里，
 * 钓鱼概率、自然生成、图鉴文案、水族箱判定也都回来查这一张表，
 * 所以同一种鱼在所有系统里的性格永远是同一套。</p>
 *
 * <p>数据是手工分配的，按现有的 {@link FishSpecies} 设定来：沙丁鱼和鲱鱼是典型的
 * 大群小鱼，鲨鱼类独来独往，鲶鱼贴着水底，海马只在海草附近晃。不要给所有鱼
 * 套同一份模板 —— 那样五个系统就白做了。</p>
 */
public record FishTraits(Schooling school, Prey prey, TimePattern time, WeatherPref weather,
                         DepthBand depth, Special special, int tankMinDepth, int tankMaxSame,
                         boolean tankPlants) {

    /** 群体规模。{@code size()} 是一次最多一起出现的条数。 */
    public enum Schooling {
        /** 独居：只在繁殖期或偶然相遇时才靠近同类。 */
        SOLITARY(0),
        PAIR(2),
        SMALL(4),
        MEDIUM(6),
        /** 大群：沙丁鱼、鲱鱼这种「一整片水都在动」的鱼。 */
        LARGE(9);

        private final int size;

        Schooling(int size) {
            this.size = size;
        }

        public int size() {
            return this.size;
        }

        public boolean schools() {
            return this.size > 0;
        }

        public String getTranslationKey() {
            return "school.tidebound." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 捕食倾向。数值是「能吞下多长的猎物」，和 {@code FishModels.length()} 比较。
     * 捕食者自己必须比猎物大一截（见 {@code FishPredatorGoal}），不然小鱼会去追比自己大的鱼。
     */
    public enum Prey {
        /** 不吃鱼：滤食、吃草、吃虫。 */
        NONE(0.0F),
        /** 只吃很小的鱼苗和小虾。 */
        TINY(0.55F),
        /** 吃小型鱼。 */
        SMALL(0.90F),
        /** 什么比自己小一半的都吃。 */
        ANY(1.60F);

        private final float maxPreyLength;

        Prey(float maxPreyLength) {
            this.maxPreyLength = maxPreyLength;
        }

        public float maxPreyLength() {
            return this.maxPreyLength;
        }

        public boolean hunts() {
            return this != NONE;
        }

        public String getTranslationKey() {
            return "diet.tidebound." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 活跃时间。 */
    public enum TimePattern {
        /** 全天都差不多。 */
        ANY,
        DAY,
        NIGHT,
        /** 黎明和黄昏最活跃。 */
        DAWN_DUSK,
        /** 深海鱼：昼夜变化对它几乎没影响。 */
        DEEP_TIMELESS;

        public String getTranslationKey() {
            return "activity.tidebound." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 天气偏好。 */
    public enum WeatherPref {
        ANY,
        CLEAR,
        RAIN,
        STORM;

        public String getTranslationKey() {
            return "weatherpref.tidebound." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 待在水体的哪一层。 */
    public enum DepthBand {
        /** 表层：贴着水面。 */
        SURFACE,
        /** 中层。 */
        MID,
        /** 水底：贴着方块游。 */
        BOTTOM,
        ANY;

        public String getTranslationKey() {
            return "depth.tidebound." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 招牌动作。渲染和 Goal 都按这个分派。 */
    public enum Special {
        NONE,
        /** 鲨鱼/大型掠食者：锁定猎物、加速冲刺。 */
        SHARK,
        /** 食人鱼：成群、受威胁才咬人。 */
        PIRANHA,
        /** 河豚：受威胁膨胀。 */
        PUFFER,
        /** 飞鱼：会跃出水面滑翔。 */
        FLYING,
        /** 电鳗：受击放电。 */
        ELECTRIC,
        /** 鲶鱼：贴底、往暗处躲。 */
        CATFISH,
        /** 海马：只在小范围漂浮。 */
        SEAHORSE,
        /** 鲽鱼、蟹、海胆这类贴底移动的。 */
        FLATFISH,
        /** 会发光的深海鱼（灯笼鱼、碗鱼）。 */
        ANGLER;

        public String getTranslationKey() {
            return "behavior.tidebound." + name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 能不能被玩家「看见」并解锁图鉴里的一条行为记录。 */
        public boolean observable() {
            return this != NONE;
        }
    }

    // ------------------------------------------------------------------
    // 数据表
    // ------------------------------------------------------------------

    private static FishTraits t(Schooling school, Prey prey, TimePattern time, WeatherPref weather,
                                DepthBand depth, Special special, int tankMinDepth, int tankMaxSame,
                                boolean tankPlants) {
        return new FishTraits(school, prey, time, weather, depth, special, tankMinDepth, tankMaxSame,
                tankPlants);
    }

    /** 兜底：什么都不特长的普通小鱼。 */
    private static final FishTraits PLAIN = t(Schooling.SOLITARY, Prey.NONE, TimePattern.ANY,
            WeatherPref.ANY, DepthBand.MID, Special.NONE, 1, 1, false);

    /** 查一种鱼的生态性格。 */
    public static FishTraits of(FishSpecies species) {
        if (species == null) {
            return PLAIN;
        }
        return switch (species) {
            // ---- 远洋 / 近岸 ----
            case SARDINE -> t(Schooling.LARGE, Prey.NONE, TimePattern.ANY, WeatherPref.CLEAR,
                    DepthBand.SURFACE, Special.NONE, 1, 8, false);
            case HERRING -> t(Schooling.LARGE, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.SURFACE, Special.NONE, 1, 8, false);
            case MACKEREL -> t(Schooling.MEDIUM, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 5, false);
            case COD -> t(Schooling.MEDIUM, Prey.TINY, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 5, false);
            case TUNA -> t(Schooling.SMALL, Prey.SMALL, TimePattern.DAY, WeatherPref.ANY,
                    DepthBand.MID, Special.NONE, 2, 2, false);
            case SWORDFISH -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.DAWN_DUSK, WeatherPref.ANY,
                    DepthBand.MID, Special.SHARK, 2, 1, false);
            case HAMMERHEAD -> t(Schooling.SOLITARY, Prey.ANY, TimePattern.DAY, WeatherPref.ANY,
                    DepthBand.MID, Special.SHARK, 2, 1, false);
            case LEVIATHAN -> t(Schooling.SOLITARY, Prey.ANY, TimePattern.DEEP_TIMELESS, WeatherPref.STORM,
                    DepthBand.BOTTOM, Special.SHARK, 3, 1, false);
            case ANCIENT_FISH -> t(Schooling.SOLITARY, Prey.ANY, TimePattern.DEEP_TIMELESS, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.SHARK, 3, 1, false);
            case GOBLIN_SHARK -> t(Schooling.SOLITARY, Prey.ANY, TimePattern.DEEP_TIMELESS, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.SHARK, 2, 1, false);
            case OARFISH -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.DEEP_TIMELESS, WeatherPref.STORM,
                    DepthBand.MID, Special.NONE, 3, 1, false);
            case LOBSTER -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.FLATFISH, 1, 2, false);
            case BROWN_CRAB, ROCK_CRAB -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.NIGHT,
                    WeatherPref.ANY, DepthBand.BOTTOM, Special.FLATFISH, 1, 2, false);
            case SHRIMP -> t(Schooling.LARGE, Prey.NONE, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.FLATFISH, 1, 6, false);
            case GOBY -> t(Schooling.SMALL, Prey.NONE, TimePattern.ANY, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.FLATFISH, 1, 4, false);
            case SEA_URCHIN -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.FLATFISH, 1, 2, true);
            case FLYING_FISH -> t(Schooling.MEDIUM, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.SURFACE, Special.FLYING, 1, 5, false);
            case NEEDLEFISH -> t(Schooling.MEDIUM, Prey.TINY, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.SURFACE, Special.NONE, 1, 5, false);
            case SUNFISH -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.SURFACE, Special.NONE, 2, 1, false);

            // ---- 淡水 ----
            case RIVER_BASS -> t(Schooling.PAIR, Prey.TINY, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.MID, Special.NONE, 1, 2, false);
            case EEL -> t(Schooling.SOLITARY, Prey.TINY, TimePattern.NIGHT, WeatherPref.RAIN,
                    DepthBand.BOTTOM, Special.NONE, 1, 1, false);
            case CARP -> t(Schooling.SMALL, Prey.NONE, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.BOTTOM, Special.NONE, 2, 4, false);
            case GIANT_CARP -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.BOTTOM, Special.NONE, 3, 1, false);
            case SALMON -> t(Schooling.SMALL, Prey.TINY, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.MID, Special.NONE, 2, 4, false);
            case CATFISH -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.NIGHT, WeatherPref.RAIN,
                    DepthBand.BOTTOM, Special.CATFISH, 2, 1, false);
            case PIKE -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.MID, Special.SHARK, 2, 1, false);
            case OLD_PIKE -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.MID, Special.SHARK, 2, 1, false);
            case GAR -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.DAY, WeatherPref.ANY,
                    DepthBand.SURFACE, Special.NONE, 2, 1, false);
            case PIRANHA_FISH -> t(Schooling.SMALL, Prey.SMALL, TimePattern.DAWN_DUSK, WeatherPref.RAIN,
                    DepthBand.MID, Special.PIRANHA, 1, 4, false);
            case TIGERFISH -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.DAY, WeatherPref.ANY,
                    DepthBand.MID, Special.SHARK, 2, 1, false);
            case SENGARAT -> t(Schooling.PAIR, Prey.TINY, TimePattern.NIGHT, WeatherPref.RAIN,
                    DepthBand.MID, Special.NONE, 1, 2, false);
            case PERCH -> t(Schooling.SMALL, Prey.TINY, TimePattern.DAY, WeatherPref.RAIN,
                    DepthBand.MID, Special.NONE, 1, 4, false);
            case GOLDEN_FISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.ANY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 2, false);
            case GOLDFISH -> t(Schooling.SMALL, Prey.NONE, TimePattern.ANY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 4, false);
            case BLUEGILL -> t(Schooling.SMALL, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 4, false);

            // ---- 珊瑚礁 / 温暖海域 ----
            case PUFFER -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.DAY, WeatherPref.ANY,
                    DepthBand.MID, Special.PUFFER, 1, 1, true);
            case SNAPPER -> t(Schooling.PAIR, Prey.SMALL, TimePattern.DAWN_DUSK, WeatherPref.ANY,
                    DepthBand.MID, Special.NONE, 2, 2, false);
            case TRIGGERFISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 2, true);
            case YELLOW_BOXFISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 2, true);
            case ANGELFISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 2, true);
            case CLOWNFISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 2, true);
            case PARROTFISH -> t(Schooling.SMALL, Prey.NONE, TimePattern.DAY, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 1, 4, true);
            case VOXEL_FISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.ANY, WeatherPref.ANY,
                    DepthBand.MID, Special.NONE, 1, 2, false);
            case BOWLFISH -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.MID, Special.ANGLER, 2, 1, false);
            case SEAHORSE -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.ANY, WeatherPref.ANY,
                    DepthBand.MID, Special.SEAHORSE, 1, 2, true);
            case STONEFISH -> t(Schooling.SOLITARY, Prey.TINY, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.FLATFISH, 1, 1, false);
            case HALIBUT -> t(Schooling.SOLITARY, Prey.TINY, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.FLATFISH, 2, 1, false);

            // ---- 深海 ----
            case ELECTRIC_EEL -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.NIGHT, WeatherPref.STORM,
                    DepthBand.BOTTOM, Special.ELECTRIC, 2, 1, false);
            case SHADOW_FISH -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.NIGHT, WeatherPref.STORM,
                    DepthBand.MID, Special.NONE, 2, 1, false);
            case CRYSTAL_FISH -> t(Schooling.PAIR, Prey.NONE, TimePattern.DEEP_TIMELESS, WeatherPref.CLEAR,
                    DepthBand.MID, Special.NONE, 2, 2, false);
            case ANGLERFISH -> t(Schooling.SOLITARY, Prey.SMALL, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.MID, Special.ANGLER, 2, 1, false);
            case BLOBFISH -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.DEEP_TIMELESS, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.NONE, 2, 1, false);
            case DRIPPER -> t(Schooling.SOLITARY, Prey.NONE, TimePattern.NIGHT, WeatherPref.ANY,
                    DepthBand.BOTTOM, Special.NONE, 2, 1, false);
            case SUPERDWARF_FISH -> t(Schooling.SMALL, Prey.NONE, TimePattern.DEEP_TIMELESS, WeatherPref.ANY,
                    DepthBand.MID, Special.NONE, 1, 4, false);
        };
    }

    // ------------------------------------------------------------------
    // 各种「合不合适」的判断：钓鱼权重、生成、音效、图鉴都用这里的同一份
    // ------------------------------------------------------------------

    /** 现在这个时间段活不活跃：返回 0.4 ~ 1.7 的权重系数，而不是硬开关。 */
    public float timeFactor(TimePhase phase) {
        if (phase == null) {
            return 1.0F;
        }
        return switch (this.time) {
            case ANY, DEEP_TIMELESS -> 1.0F;
            case DAY -> phase == TimePhase.DAY ? 1.6F
                    : phase == TimePhase.DAWN || phase == TimePhase.DUSK ? 1.05F : 0.45F;
            case NIGHT -> phase == TimePhase.NIGHT ? 1.7F
                    : phase == TimePhase.DUSK ? 1.1F : 0.4F;
            case DAWN_DUSK -> phase.isTwilight() ? 1.65F
                    : phase == TimePhase.DAY ? 0.85F : 0.55F;
        };
    }

    /** 这种鱼会不会在雷暴里更常见（不是所有稀有鱼都吃雷暴）。 */
    public boolean stormLover() {
        return this.weather == WeatherPref.STORM;
    }

    /** 天气系数 0.4 ~ 1.6。 */
    public float weatherFactor(WeatherKind kind) {
        if (kind == null) {
            return 1.0F;
        }
        return switch (this.weather) {
            case ANY -> 1.0F;
            case CLEAR -> kind == WeatherKind.CLEAR ? 1.4F
                    : kind == WeatherKind.RAIN ? 0.7F : 0.5F;
            case RAIN -> kind == WeatherKind.RAIN ? 1.6F
                    : kind == WeatherKind.STORM ? 1.2F : 0.65F;
            case STORM -> kind == WeatherKind.STORM ? 1.8F
                    : kind == WeatherKind.RAIN ? 1.05F : 0.55F;
        };
    }

    /** 水层系数。{@code depth} 是这一格底下有多少格水。 */
    public float depthFactor(int depth) {
        int d = Math.max(0, depth);
        return switch (this.depth) {
            case ANY -> 1.0F;
            case SURFACE -> d <= 4 ? 1.5F : d <= 8 ? 1.0F : 0.4F;
            case MID -> d >= 3 && d <= 24 ? 1.3F : d < 3 ? 0.7F : 0.85F;
            case BOTTOM -> d >= 1 ? 1.15F : 0.5F;
        };
    }

    /** 这种鱼能不能在这么深的水里活动（大鱼需要更高的水柱）。 */
    public boolean fitsRoom(int room) {
        return room >= this.tankMinDepth;
    }

    /** 会不会成群。 */
    public boolean schools() {
        return this.school.schools();
    }

    /** 图鉴里「鱼群习性」那一栏说的话。 */
    public Schooling school() {
        return this.school;
    }

    /** 独居鱼在水族箱里同种多了会应激。 */
    public int tankMaxSame() {
        return this.tankMaxSame;
    }
}
