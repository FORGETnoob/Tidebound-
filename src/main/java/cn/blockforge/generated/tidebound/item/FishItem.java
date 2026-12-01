package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.fish.FishCatchFactory;
import cn.blockforge.generated.tidebound.fish.FishText;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * 一条鱼。重量、体长、品级、变种都存在物品 NBT 里，所以每条鱼都是独一无二的。
 *
 * <p>r32 起鱼<b>没有价钱</b>：不能卖，也没有鱼市。它值钱的地方在于图鉴记录、
 * 食用、熏制和摆在水族箱里。</p>
 *
 * <p>物品图标是一张 16×16 的平面像素贴图（{@code textures/item/fish/<id>.png}），
 * r63 起换成统一的原版风格 16×16 美术；实体在水里游动用的仍是
 * {@code textures/entity/fish_sheet.png} 里的 32×32 帧，两者不是同一张文件。
 * 背包、掉落物和图鉴显示的是物品图标，水中实体显示的是实体贴图。</p>
 */
public class FishItem extends Item {
    public static final String TAG_WEIGHT = "FishWeight";
    public static final String TAG_GRADE = "FishGrade";
    public static final String TAG_VARIANT = "FishVariant";

    private final FishSpecies species;

    public FishItem(FishSpecies species, Properties properties) {
        super(properties);
        this.species = species;
    }

    public FishSpecies getSpecies() {
        return this.species;
    }

    public static boolean isFish(ItemStack stack) {
        return stack.getItem() instanceof FishItem;
    }

    /** 随机重量 + 随机品级 + 随机变种的一条新鱼。 */
    public static ItemStack create(FishSpecies species, net.minecraft.util.RandomSource random) {
        return FishCatchFactory.create(species, random, 0, 0.0F);
    }

    /** 同上，但品级可以多摇几次取最好的那一次。 */
    public static ItemStack create(FishSpecies species, net.minecraft.util.RandomSource random, int gradeBonus) {
        return FishCatchFactory.create(species, random, gradeBonus, 0.0F);
    }

    /**
     * 造一条鱼。
     *
     * @param gradeBonus 额外摇品级的次数，0 就是普通概率
     * @param luck       稀有变种的概率加成，好竿子给得多
     */
    public static ItemStack create(FishSpecies species, net.minecraft.util.RandomSource random,
                                   int gradeBonus, float luck) {
        return FishCatchFactory.create(species, random, gradeBonus, luck);
    }

    /** 这条鱼有多长（厘米）。 */
    public static float getLength(ItemStack stack) {
        FishCatchData data = FishCatchData.read(stack);
        return data == null ? 0.0F : data.getLengthCm();
    }

    public static FishSpecies speciesOf(ItemStack stack) {
        if (stack.getItem() instanceof FishItem fish) {
            return fish.getSpecies();
        }
        return FishSpecies.SARDINE;
    }

    public static float getWeight(ItemStack stack) {
        if (stack.hasTag() && stack.getTag() != null && stack.getTag().contains(TAG_WEIGHT)) {
            return stack.getTag().getFloat(TAG_WEIGHT);
        }
        return speciesOf(stack).getMinWeight();
    }

    public static FishGrade getGrade(ItemStack stack) {
        if (stack.hasTag() && stack.getTag() != null) {
            return FishGrade.byIndex(stack.getTag().getInt(TAG_GRADE));
        }
        return FishGrade.COMMON;
    }

    public static FishVariant getVariant(ItemStack stack) {
        if (stack.hasTag() && stack.getTag() != null) {
            return FishVariant.byIndex(stack.getTag().getInt(TAG_VARIANT));
        }
        return FishVariant.NORMAL;
    }

    /**
     * 物品名。普通鱼就是语言文件里的鱼名，稀有变种前面加变种词。
     *
     * <p>两段之间要不要空格是语言相关的，所以走
     * {@code fish.tidebound.variant_name} 这条翻译键拼，不在代码里做字符串相加；
     * 键缺失时会退回「变种词 + 鱼名」，绝不会显示成 {@code variant.tidebound.golden}。</p>
     */
    @Override
    public Component getName(ItemStack stack) {
        return FishText.itemName(this.species, getVariant(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        FishSpecies species = speciesOf(stack);
        FishGrade grade = getGrade(stack);
        FishVariant variant = getVariant(stack);
        // 所有动态键都走 FishText：键缺失时退回中文，不会把内部键名显示给玩家
        tooltip.add(Component.translatable("tooltip.tidebound.rarity",
                FishText.rarity(species.getRarity())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.weight",
                String.format(Locale.ROOT, "%.2f", getWeight(stack))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.length",
                String.format(Locale.ROOT, "%.1f", getLength(stack))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.grade",
                FishText.grade(grade)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.ecology",
                FishText.ecology(species.getEcology()).withStyle(ChatFormatting.AQUA))
                .withStyle(ChatFormatting.GRAY));
        if (variant != FishVariant.NORMAL) {
            tooltip.add(Component.translatable("tooltip.tidebound.variant",
                    FishText.variant(variant)).withStyle(ChatFormatting.GRAY));
        }
        FishCatchData data = FishCatchData.read(stack);
        if (data != null && data.getMethod() != null) {
            tooltip.add(Component.translatable("tooltip.tidebound.method",
                    FishText.method(data.getMethod()).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.tidebound.codex_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getGrade(stack) == FishGrade.LEGENDARY
                || getVariant(stack) == FishVariant.GLOWING;
    }
}
