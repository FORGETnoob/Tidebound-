package cn.blockforge.generated.tidebound.item;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 鱼竿档次。钓鱼小游戏的数值全部从这里取：
 * <ul>
 *   <li>{@code reelSpeed} —— 收线速度，决定进度条涨得多快；</li>
 *   <li>{@code bandWidth} —— 安全张力区有多宽，越好的竿越好控；</li>
 *   <li>{@code pullResist} —— 卸力，把鱼的力气打折，大鱼不容易把线绷断；</li>
 *   <li>{@code gradeBonus} —— 品级多摇几次取最好；</li>
 *   <li>{@code luck} —— 稀有鱼和变种的概率加成。</li>
 * </ul>
 *
 * <p>r32 起没有商店，也没有价钱：竿子只能靠合成配方一步步做上去。</p>
 */
public enum RodTier {
    // r63：七档不再是「同一组数一起往上加」，每一档有自己的强项：
    //   木质   —— 收线最慢、安全区最窄，钓大鱼时张力很容易顶到上沿；
    //   铁质   —— 回到基准线，比木质全面好一截；
    //   强化   —— 重点加宽安全区（33→40），张力控制明显更稳；
    //   高级   —— 重点加收线速度（1.18→1.44），面对大鱼收得更快；
    //   大师   —— 重点加卸力（1.34→1.54）和安全区，大型鱼更从容；
    //   传说   —— 三项都高，但不是「无脑赢」：断线仍会断，只是多一次传说韧性兜底。
    // 原版鱼竿（VANILLA）保持原样，不参与成长曲线，兼容原版钓鱼习惯。
    VANILLA("vanilla", "item.minecraft.fishing_rod", ChatFormatting.GRAY,
            1.00F, 30.0F, 1.00F, 0, 0.00F, 64),
    WOOD("wooden", "item.tidebound.wooden_fishing_rod", ChatFormatting.GOLD,
            0.82F, 26.0F, 0.90F, 0, 0.00F, 96),
    IRON("iron", "item.tidebound.iron_fishing_rod", ChatFormatting.WHITE,
            1.02F, 33.0F, 1.02F, 0, 0.05F, 192),
    REINFORCED("reinforced", "item.tidebound.reinforced_fishing_rod", ChatFormatting.GREEN,
            1.18F, 40.0F, 1.18F, 1, 0.10F, 384),
    ADVANCED("advanced", "item.tidebound.advanced_fishing_rod", ChatFormatting.AQUA,
            1.44F, 45.0F, 1.34F, 2, 0.20F, 512),
    MASTER("master", "item.tidebound.master_fishing_rod", ChatFormatting.LIGHT_PURPLE,
            1.60F, 52.0F, 1.54F, 3, 0.35F, 720),
    LEGENDARY("legendary", "item.tidebound.legendary_fishing_rod", ChatFormatting.GOLD,
            1.86F, 62.0F, 1.70F, 4, 0.60F, 1024);

    private final String id;
    private final String translationKey;
    private final ChatFormatting color;
    private final float reelSpeed;
    private final float bandWidth;
    private final float pullResist;
    private final int gradeBonus;
    private final float luck;
    private final int durability;

    RodTier(String id, String translationKey, ChatFormatting color, float reelSpeed, float bandWidth,
            float pullResist, int gradeBonus, float luck, int durability) {
        this.id = id;
        this.translationKey = translationKey;
        this.color = color;
        this.reelSpeed = reelSpeed;
        this.bandWidth = bandWidth;
        this.pullResist = pullResist;
        this.gradeBonus = gradeBonus;
        this.luck = luck;
        this.durability = durability;
    }

    public String getId() {
        return this.id;
    }

    public String getTranslationKey() {
        return this.translationKey;
    }

    public ChatFormatting getColor() {
        return this.color;
    }

    public float getReelSpeed() {
        return this.reelSpeed;
    }

    public float getBandWidth() {
        return this.bandWidth;
    }

    public float getPullResist() {
        return this.pullResist;
    }

    public int getGradeBonus() {
        return this.gradeBonus;
    }

    public float getLuck() {
        return this.luck;
    }

    /** 抛竿力度：用于原版/模组鱼漂的初速度修正。 */
    public float getCastPower() {
        return switch (this) {
            case VANILLA -> 1.0F;
            case WOOD -> 0.90F;
            case IRON -> 1.05F;
            case REINFORCED -> 1.18F;
            case ADVANCED -> 1.32F;
            case MASTER -> 1.48F;
            case LEGENDARY -> 1.62F;
        };
    }

    /** 控制力：用于降低搏鱼中张力增长和鱼体力回升。 */
    public float getControl() {
        return Math.max(0.0F, this.pullResist - 0.85F);
    }

    /** 钩稳：用于降低咬钩后的脱钩风险。 */
    public float getHookStability() {
        return Math.min(0.35F, Math.max(0.0F, (this.bandWidth - 28.0F) / 100.0F));
    }

    /** 这把竿适合的鱼种范围（tooltip 用）。显式写全键，不做字符串拼接，免得拼错又显示原始键名。 */
    public String getRangeKey() {
        return switch (this) {
            case VANILLA -> "tooltip.tidebound.rod_range.vanilla";
            case WOOD -> "tooltip.tidebound.rod_range.wooden";
            case IRON -> "tooltip.tidebound.rod_range.iron";
            case REINFORCED -> "tooltip.tidebound.rod_range.reinforced";
            case ADVANCED -> "tooltip.tidebound.rod_range.advanced";
            case MASTER -> "tooltip.tidebound.rod_range.master";
            case LEGENDARY -> "tooltip.tidebound.rod_range.legendary";
        };
    }

    public int getDurability() {
        return this.durability;
    }

    /** 修竿用的材料。 */
    public Ingredient getRepairMaterial() {
        return switch (this) {
            case WOOD, VANILLA -> Ingredient.of(Items.STRING);
            case IRON -> Ingredient.of(Items.IRON_INGOT);
            case REINFORCED -> Ingredient.of(Items.IRON_NUGGET);
            case ADVANCED -> Ingredient.of(Items.DIAMOND);
            case MASTER -> Ingredient.of(Items.PRISMARINE_SHARD);
            case LEGENDARY -> Ingredient.of(Items.NAUTILUS_SHELL);
        };
    }

    /** 按 id 找档次，找不到就是原版鱼竿。 */
    public static RodTier byId(String id) {
        for (RodTier tier : values()) {
            if (tier.id.equals(id)) {
                return tier;
            }
        }
        return VANILLA;
    }
}
