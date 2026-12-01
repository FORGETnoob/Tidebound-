package cn.blockforge.generated.tidebound.item;

import net.minecraft.ChatFormatting;

/**
 * 鱼的稀有度。稀有度决定它在水里有多难碰上、以及挣扎得多凶。
 * 和 {@link FishGrade}（这一条鱼的品级）不是一回事：稀有度看种类，品级看这一条。
 *
 * <p>r32 起稀有度<b>不再</b>跟价钱挂钩，它只影响出现概率和图鉴里的颜色。</p>
 */
public enum FishRarity {
    COMMON("common", ChatFormatting.GRAY, 1.00F),
    UNCOMMON("uncommon", ChatFormatting.GREEN, 1.02F),
    RARE("rare", ChatFormatting.AQUA, 1.05F),
    EPIC("epic", ChatFormatting.LIGHT_PURPLE, 1.08F),
    LEGENDARY("legendary", ChatFormatting.GOLD, 1.12F),
    MYTHICAL("mythical", ChatFormatting.RED, 1.16F),
    BOSS("boss", ChatFormatting.DARK_RED, 1.20F);

    private final String id;
    private final ChatFormatting color;
    private final float pullMultiplier;

    FishRarity(String id, ChatFormatting color, float pullMultiplier) {
        this.id = id;
        this.color = color;
        this.pullMultiplier = pullMultiplier;
    }

    public String getId() {
        return this.id;
    }

    public ChatFormatting getColor() {
        return this.color;
    }

    public float getPullMultiplier() {
        return this.pullMultiplier;
    }

    /** 这种稀有度的鱼基础出现权重，越小越难碰上。 */
    public float getBaseWeight() {
        return switch (this) {
            case COMMON -> 100.0F;
            case UNCOMMON -> 42.0F;
            case RARE -> 16.0F;
            case EPIC -> 5.0F;
            case LEGENDARY -> 1.6F;
            case MYTHICAL -> 0.45F;
            case BOSS -> 0.12F;
        };
    }
}
