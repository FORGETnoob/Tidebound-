package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 鱼在搏鱼阶段会怎么挣扎。
 *
 * <p>r46 以前每一 tick 的鱼力都是同一个公式摇一个 0.75–1.25 的随机数，
 * 55 种鱼的「手感」完全一样，只有总量级不同 —— 一条沙丁鱼和一条利维坦的节奏是一模一样的。
 * 现在把这个随机数换成一串<b>有脾气</b>的片段：</p>
 *
 * <ul>
 *   <li>{@link #NORMAL} 普通拉扯：稳稳地往回拽，张力平缓；</li>
 *   <li>{@link #DASH} 突然冲刺：短、猛，张力一下顶上去，要马上泄力；</li>
 *   <li>{@link #WEAVE} 左右摆动：拉力在正负之间来回摆，收线时机更难掐；</li>
 *   <li>{@link #DIVE} 深水下潜：持续偏大的拉力，进度涨得慢，适合底层大鱼。</li>
 * </ul>
 *
 * <p>权重不是给 55 种鱼逐个写表，而是从<b>现成的数据</b>推出来的：力量（{@code pull}）、
 * 体型（最大重量）、栖息水深、稀有度、是不是掠食性（力量高）。
 * 再乘一个只跟「物种序号 + 风格」有关的固定小扰动，所以同一条鱼每局的手感稳定，
 * 但 55 种鱼两两都不完全一样。</p>
 *
 * <p><b>难度不变</b>：每段风格都有自己的拉力系数，进战斗时先按权重算出这局的平均系数
 * （{@link #expectedPullFactor}），实战里再除掉它。冲刺激烈、下潜沉重，
 * 但整场下来的平均拉力和 r46 的随机数是同一个量级。</p>
 */
public enum StruggleStyle {
    /** 普通拉扯：平稳地往回拽。 */
    NORMAL("normal", 1.00F, 45, 90, 75),
    /** 突然冲刺：短而猛。 */
    DASH("dash", 1.75F, 14, 28, 40),
    /** 左右摆动：拉力来回摆。 */
    WEAVE("weave", 0.90F, 40, 75, 70),
    /** 深水下潜：持续偏大的拉力。 */
    DIVE("dive", 1.30F, 35, 65, 65);

    private final String id;
    /** 这一段的基础拉力系数（相对「标准 1.0」）。 */
    private final float basePull;
    private final int minTicks;
    private final int maxTicks;
    /** 这一段里「猛拽一下」的期望间隔（越小越频繁）。 */
    private final int lurchChance;

    StruggleStyle(String id, float basePull, int minTicks, int maxTicks, int lurchChance) {
        this.id = id;
        this.basePull = basePull;
        this.minTicks = minTicks;
        this.maxTicks = maxTicks;
        this.lurchChance = lurchChance;
    }

    public String getId() {
        return this.id;
    }

    public int getLurchChance() {
        return this.lurchChance;
    }

    /**
     * 这一刻的拉力系数。{@link #WEAVE} 会随相位在 0.25–1.55 之间来回摆，
     * 其它三种是常数 —— 摆动的平均值正好是 {@link #basePull}。
     *
     * @param phase 摆动相位（弧度）
     */
    public float pullFactor(float phase) {
        if (this == WEAVE) {
            return this.basePull + 0.65F * Mth.sin(phase);
        }
        return this.basePull;
    }

    /** 这段风格的平均拉力系数（做归一化用）。 */
    public float averagePull() {
        return this.basePull;
    }

    /** 这一段持续多少 tick。稀有鱼和高体力鱼的单段更长，看起来更「沉稳」。 */
    public int duration(RandomSource random, FishSpecies species, float staminaRatio) {
        int span = this.maxTicks - this.minTicks;
        int base = this.minTicks + (span <= 0 ? 0 : random.nextInt(span + 1));
        if (species != null) {
            // 0.85–1.2：越稀有的鱼单段越持久
            base = Math.round(base * (0.85F + species.getRarity().ordinal() * 0.05F));
        }
        if (staminaRatio < 0.25F) {
            // 快没力气了：挣扎时间缩短，喘得更勤
            base = Math.round(base * 0.75F);
        }
        return Math.max(this.minTicks, base);
    }

    // ------------------------------------------------------------------
    // 权重：从鱼类现成数据推出来，不给 55 种鱼写表
    // ------------------------------------------------------------------

    /**
     * 这条鱼抽到这种挣扎风格的基础权重。
     *
     * <p>每一项都对应一句话手感：大鱼爱冲刺，小鱼爱乱窜，深水鱼爱往下潜，
     * 掠食性（力量 ≥ 1.2）的鱼更容易突然改方向。</p>
     */
    public static float weight(FishSpecies species, StruggleStyle style) {
        if (species == null) {
            return style == NORMAL ? 3.0F : 1.0F;
        }
        float power = Mth.clamp((species.getPull() - 0.2F) / 3.1F, 0.0F, 1.0F);
        // 体型：最大重量开对数，2 g 的虾和 260 kg 的利维坦都能落到 0–1
        float bulk = Mth.clamp((float) (Math.log10(1.0D + species.getMaxWeight()) / Math.log10(261.0D)),
                0.0F, 1.0F);
        float small = 1.0F - bulk;
        float deep = species.getHabitat() == FishSpecies.Habitat.DEEP ? 1.0F : 0.0F;
        float rank = species.getRarity().ordinal() / 6.0F;
        float predator = species.getPull() >= 1.2F ? 1.0F : 0.0F;

        return switch (style) {
            // 越稀有的鱼越少「闲着」
            case NORMAL -> 3.2F - rank * 0.9F;
            case DASH -> 0.8F + power * 2.2F + bulk * 1.2F + rank * 0.6F;
            case WEAVE -> 0.8F + small * 1.2F + rank * 1.1F + predator * 1.4F;
            case DIVE -> 0.6F + deep * 2.8F + bulk * 1.6F;
        };
    }

    /**
     * 抽下一段挣扎风格。
     *
     * @param staminaRatio 鱼还剩多少体力（0–1）。低于 0.35 时明显更常回到普通拉扯 ——
     *                     这就是「疲惫状态：挣扎逐渐减弱」，体力上限高的鱼撑得久，
     *                     所以各鱼种的疲惫速度天然不一样
     */
    public static StruggleStyle roll(FishSpecies species, RandomSource random, float staminaRatio) {
        float tiredBoost = staminaRatio < 0.35F ? 1.0F + (0.35F - staminaRatio) * 4.5F : 1.0F;
        float total = 0.0F;
        float[] weights = new float[values().length];
        for (StruggleStyle style : values()) {
            float weight = weight(species, style) * jitter(species, style);
            if (style == NORMAL) {
                weight *= tiredBoost;
            }
            weights[style.ordinal()] = weight;
            total += weight;
        }
        float pick = random.nextFloat() * total;
        for (StruggleStyle style : values()) {
            pick -= weights[style.ordinal()];
            if (pick <= 0.0F) {
                return style;
            }
        }
        return NORMAL;
    }

    /** 这场搏鱼的平均拉力系数（按权重加权），用来把难度归一化到 r46 的水平。 */
    public static float expectedPullFactor(FishSpecies species) {
        float total = 0.0F;
        float sum = 0.0F;
        for (StruggleStyle style : values()) {
            float weight = weight(species, style) * jitter(species, style);
            total += weight;
            sum += weight * style.averagePull();
        }
        return total <= 0.0F ? 1.0F : sum / total;
    }

    /**
     * 只跟「物种序号 + 风格」有关的小扰动，范围 0.8–1.2。
     *
     * <p>它的作用不是随机，而是让用同一套公式算出来的两种鱼不会手感和表格一模一样：
     * 同一条鱼每局都保持一致（玩家能记住「这条鱼爱往下潜」），不同鱼之间又互相错开。</p>
     */
    private static float jitter(FishSpecies species, StruggleStyle style) {
        int seed = (species == null ? 0 : species.ordinal() * 31) + style.ordinal() * 17;
        seed ^= seed >>> 13;
        seed *= 0x5BD1E995;
        seed ^= seed >>> 15;
        return 0.8F + (Math.abs(seed % 41) / 40.0F) * 0.4F;
    }
}
