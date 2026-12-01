package cn.blockforge.generated.tidebound.item;

import net.minecraft.ChatFormatting;
import net.minecraft.util.RandomSource;

/**
 * 渔获品级。品级越高越少见，图鉴里颜色也不一样；它不再影响价钱。
 */
public enum FishGrade {
    COMMON("common", 0.50F, ChatFormatting.GRAY),
    GOOD("good", 0.28F, ChatFormatting.GREEN),
    RARE("rare", 0.15F, ChatFormatting.AQUA),
    EPIC("epic", 0.05F, ChatFormatting.LIGHT_PURPLE),
    LEGENDARY("legendary", 0.02F, ChatFormatting.GOLD);

    private final String id;
    private final float chance;
    private final ChatFormatting color;

    FishGrade(String id, float chance, ChatFormatting color) {
        this.id = id;
        this.chance = chance;
        this.color = color;
    }

    public String getId() {
        return this.id;
    }

    public float getChance() {
        return this.chance;
    }

    public ChatFormatting getColor() {
        return this.color;
    }

    public static FishGrade byIndex(int index) {
        FishGrade[] all = values();
        if (index < 0 || index >= all.length) {
            return COMMON;
        }
        return all[index];
    }

    public static FishGrade roll(RandomSource random) {
        float roll = random.nextFloat();
        float cursor = 0.0F;
        for (FishGrade grade : values()) {
            cursor += grade.chance;
            if (roll < cursor) {
                return grade;
            }
        }
        return COMMON;
    }
}
