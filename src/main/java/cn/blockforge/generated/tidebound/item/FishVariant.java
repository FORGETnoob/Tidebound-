package cn.blockforge.generated.tidebound.item;

import net.minecraft.ChatFormatting;

/**
 * 稀有变种。同一种鱼偶尔会出现变种，个头和力气都不一样，
 * 图鉴里也要分别记一笔。变种不卖钱，它是收藏价值。
 */
public enum FishVariant {
    NORMAL("normal", ChatFormatting.WHITE, 1.0F, 0.0F),
    GOLDEN("golden", ChatFormatting.GOLD, 1.15F, 0.012F),
    GIANT("giant", ChatFormatting.DARK_GREEN, 1.5F, 0.02F),
    ALBINO("albino", ChatFormatting.WHITE, 1.1F, 0.012F),
    GLOWING("glowing", ChatFormatting.AQUA, 1.35F, 0.004F);

    private final String id;
    private final ChatFormatting color;
    private final float pullMultiplier;
    private final float chance;

    FishVariant(String id, ChatFormatting color, float pullMultiplier, float chance) {
        this.id = id;
        this.color = color;
        this.pullMultiplier = pullMultiplier;
        this.chance = chance;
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

    public float getChance() {
        return this.chance;
    }

    public static FishVariant byIndex(int index) {
        FishVariant[] all = values();
        if (index < 0 || index >= all.length) {
            return NORMAL;
        }
        return all[index];
    }

    /** 按概率摇一个变种，绝大多数时候是普通。 */
    public static FishVariant roll(net.minecraft.util.RandomSource random, float luck) {
        float roll = random.nextFloat();
        float cursor = 0.0F;
        for (FishVariant variant : values()) {
            if (variant == NORMAL) {
                continue;
            }
            cursor += variant.chance * (1.0F + luck);
            if (roll < cursor) {
                return variant;
            }
        }
        return NORMAL;
    }
}
