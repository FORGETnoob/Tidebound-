package cn.blockforge.generated.tidebound.fish;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishRarity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 鱼相关文本的唯一出口。
 *
 * <p>为什么要有这一层：鱼的稀有度、品级、变种、钓法、水域都是<b>运行时拼出来的翻译键</b>
 * （{@code rarity.tidebound.} + id 这种）。拼错一个字母、或者某天加了新枚举却没加语言条目，
 * 游戏里就会把 {@code rarity.tidebound.rare} 这种内部键名原样显示出来 ——
 * 玩家看到的就是一屏「乱码」，而且只有拼到那一条时才会出现，很难复现。</p>
 *
 * <p>这里做两件事：</p>
 * <ol>
 *   <li>所有键都只在这个类里拼，别处不许再写 {@code "xxx.tidebound." + id}；</li>
 *   <li>发出去之前先问一句 {@link Language#has}。有就用 {@link Component#translatable}，
 *       没有就<b>退回一句能读的中文</b>，并把缺失的键写进日志（每个键只写一次）。</li>
 * </ol>
 *
 * <p>{@link Language#getInstance()} 在客户端是当前语言包，在服务端是 en_us，
 * 所以这个检查在两边都有意义：服务端缺 en_us 条目时会退回到中文兜底，客户端缺
 * 当前语言条目时会退回到兜底文本，两种情况都不会把内部键名显示给玩家。</p>
 */
public final class FishText {
    /** 已经报过的缺失键，避免刷屏。 */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    /** 连兜底文本都没有时用这个，绝不返回空串。 */
    private static final String UNKNOWN = "未知";

    private FishText() {
    }

    /** 这个键在当前语言里存不存在。 */
    public static boolean exists(String key) {
        return key != null && !key.isEmpty() && Language.getInstance().has(key);
    }

    /**
     * 安全翻译：键存在就用翻译，不存在就用中文兜底，并记一条日志。
     *
     * @param fallback 键缺失时显示的文字，不能是内部键名
     */
    public static MutableComponent safe(String key, String fallback) {
        if (exists(key)) {
            return Component.translatable(key);
        }
        if (REPORTED.add(key)) {
            TideboundMod.LOGGER.warn("[潮汐纪行] 缺少翻译键 {}（当前语言包里没有），已退回兜底文本「{}」",
                    key, fallback);
        }
        return Component.literal(fallback == null || fallback.isBlank() ? UNKNOWN : fallback);
    }

    /** 安全翻译 + 颜色。 */
    public static MutableComponent safe(String key, String fallback, @Nullable ChatFormatting color) {
        MutableComponent component = safe(key, fallback);
        return color == null ? component : component.withStyle(color);
    }

    // ------------------------------------------------------------------
    // 鱼本身
    // ------------------------------------------------------------------

    /** 鱼种名（物品名同一条键）。 */
    public static MutableComponent item(FishSpecies species) {
        if (species == null) {
            return Component.literal(UNKNOWN);
        }
        return safe(species.getTranslationKey(), pretty(species.getId()));
    }

    /** 鱼种名 + 稀有度颜色。 */
    public static MutableComponent itemColored(FishSpecies species) {
        if (species == null) {
            return Component.literal(UNKNOWN);
        }
        return item(species).withStyle(species.getRarity().getColor());
    }

    /**
     * 物品显示名：普通鱼就是鱼名；稀有变种前面加一个变种词（金色金枪鱼）。
     *
     * <p>变种词和鱼名之间要不要空格是<b>语言相关</b>的（中文不加、英文要加），
     * 所以用一个翻译键 {@code fish.tidebound.variant_name} 把两段拼起来，
     * 而不是在代码里直接字符串相加。</p>
     */
    public static Component itemName(FishSpecies species, FishVariant variant) {
        MutableComponent base = item(species);
        if (variant == null || variant == FishVariant.NORMAL) {
            return base;
        }
        MutableComponent prefix = variant(variant);
        if (!exists("fish.tidebound.variant_name")) {
            return prefix.append(base);
        }
        return Component.translatable("fish.tidebound.variant_name", prefix, base);
    }

    /** 物品显示名（从 ItemStack 读变种）。 */
    public static Component itemName(net.minecraft.world.item.ItemStack stack) {
        if (!(stack.getItem() instanceof FishItem)) {
            return stack.getHoverName();
        }
        return itemName(FishItem.speciesOf(stack), FishItem.getVariant(stack));
    }

    // ------------------------------------------------------------------
    // 各种枚举值
    // ------------------------------------------------------------------

    public static MutableComponent rarity(FishRarity rarity) {
        if (rarity == null) {
            return Component.literal(UNKNOWN);
        }
        return safe("rarity.tidebound." + rarity.getId(), "未知稀有度", rarity.getColor());
    }

    public static MutableComponent grade(FishGrade grade) {
        if (grade == null) {
            return Component.literal(UNKNOWN);
        }
        return safe("grade.tidebound." + grade.getId(), "未知品级", grade.getColor());
    }

    public static MutableComponent variant(FishVariant variant) {
        if (variant == null) {
            return Component.literal(UNKNOWN);
        }
        return safe("variant.tidebound." + variant.getId(), "未知变种", variant.getColor());
    }

    public static MutableComponent ecology(FishSpecies.Ecology ecology) {
        if (ecology == null) {
            return Component.literal(UNKNOWN);
        }
        return safe(ecology.getTranslationKey(), "未知水域");
    }

    public static MutableComponent method(FishingMethod method) {
        if (method == null) {
            return Component.literal(UNKNOWN);
        }
        return safe(method.getTranslationKey(), "未知钓法");
    }

    /** 饵名。{@code bait.tidebound.*} 在 r34.1 之前是缺失的，图鉴里会直接显示原始键名。 */
    public static MutableComponent bait(cn.blockforge.generated.tidebound.item.Bait bait) {
        if (bait == null) {
            return Component.literal(UNKNOWN);
        }
        return safe(bait.getTranslationKey(), pretty(bait.getId()));
    }

    /** 鱼竿档次名（原版竿用的是 vanilla 自己的键）。 */
    public static MutableComponent rodTier(cn.blockforge.generated.tidebound.item.RodTier tier) {
        if (tier == null) {
            return Component.literal(UNKNOWN);
        }
        return safe(tier.getTranslationKey(), pretty(tier.getId()));
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    /** 内部 id → 能看的兜底文字：river_bass → River Bass。只在翻译键缺失时用。 */
    public static String pretty(String id) {
        if (id == null || id.isBlank()) {
            return UNKNOWN;
        }
        StringBuilder out = new StringBuilder(id.length());
        boolean upper = true;
        for (char c : id.toCharArray()) {
            if (c == '_' || c == '-' || c == '.') {
                out.append(' ');
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }

    /** 只给调试用：把组件拍平成字符串（服务端拍平会拍成 en_us）。 */
    public static String flatten(Component component) {
        return component == null ? "null" : component.getString();
    }

    /** 清空缺失键的记录（热重载语言包后用）。 */
    public static void resetReported() {
        REPORTED.clear();
    }
}
