package cn.blockforge.generated.tidebound.codex;

import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishRarity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * 鱼类图鉴（纯收集系统）。
 *
 * <p>每钓上来一条鱼就记一笔：这种鱼钓过几条、最大重量、最长体长、最好品级、见过哪些变种。
 * 记录存在玩家自己的持久化数据里，跟着人走，换世界也带着。</p>
 *
 * <p>图鉴里<b>没有</b>任务、任务发布人、卖价、下一座岛这类字段 —— 它只是一本收集册。
 * 每种鱼喜欢用什么饵由 {@code Bait.forSpecies} 现算，钓到过或杀过之后才显示名字。</p>
 */
public final class Codex {
    private static final String ROOT = "TideboundCodex";

    private Codex() {
    }

    private static CompoundTag root(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(ROOT)) {
            data.put(ROOT, new CompoundTag());
        }
        return data.getCompound(ROOT);
    }

    private static void save(Player player, CompoundTag root) {
        player.getPersistentData().put(ROOT, root);
    }

    /** 记一条渔获。 */
    public static void record(Player player, ItemStack stack) {
        if (!(stack.getItem() instanceof FishItem)) {
            return;
        }
        FishSpecies species = FishItem.speciesOf(stack);
        CompoundTag root = root(player);
        CompoundTag entry = root.contains(species.getId())
                ? root.getCompound(species.getId())
                : new CompoundTag();

        int count = entry.getInt("Count") + 1;
        float weight = FishItem.getWeight(stack);
        float length = FishItem.getLength(stack);
        int variants = entry.getInt("Variants") | (1 << FishItem.getVariant(stack).ordinal());
        int bestGrade = Math.max(entry.getInt("BestGrade"), FishItem.getGrade(stack).ordinal());

        entry.putInt("Count", count);
        entry.putFloat("MaxWeight", Math.max(entry.getFloat("MaxWeight"), weight));
        entry.putFloat("MaxLength", Math.max(entry.getFloat("MaxLength"), length));
        entry.putInt("Variants", variants);
        entry.putInt("BestGrade", bestGrade);
        if (!entry.contains("FirstCaught")) {
            entry.putLong("FirstCaught", player.level().getGameTime());
        }
        // r48：捕获也算解锁了一项生态资料；顺便记下第一次是在哪种水域见到的
        entry.putInt("EcoMask", entry.getInt("EcoMask") | ECO_CAUGHT);
        if (!entry.contains("FirstBiome")) {
            FishCatchData data = FishCatchData.read(stack);
            if (data != null && !data.getBiome().isEmpty()) {
                entry.putString("FirstBiome", data.getBiome());
            }
        }
        root.put(species.getId(), entry);
        save(player, root);
    }

    /** 这种鱼钓到过几条。 */
    public static int count(Player player, FishSpecies species) {
        CompoundTag root = root(player);
        return root.contains(species.getId()) ? root.getCompound(species.getId()).getInt("Count") : 0;
    }

    private static CompoundTag entry(Player player, FishSpecies species) {
        CompoundTag root = root(player);
        return root.contains(species.getId()) ? root.getCompound(species.getId()) : new CompoundTag();
    }

    /** 这种鱼最重钓到多少公斤。 */
    public static float maxWeight(Player player, FishSpecies species) {
        return entry(player, species).getFloat("MaxWeight");
    }

    /** 这种鱼最长钓到多少厘米。 */
    public static float maxLength(Player player, FishSpecies species) {
        return entry(player, species).getFloat("MaxLength");
    }

    /** 这种鱼最好钓到过什么品级。 */
    public static FishGrade bestGrade(Player player, FishSpecies species) {
        return FishGrade.byIndex(entry(player, species).getInt("BestGrade"));
    }

    /** 见过哪些变种（位掩码）。 */
    public static int variantMask(Player player, FishSpecies species) {
        return entry(player, species).getInt("Variants");
    }

    /** 第一次钓到它是什么时候（世界时间），没钓到过返回 0。 */
    public static long firstCaught(Player player, FishSpecies species) {
        return entry(player, species).getLong("FirstCaught");
    }

    /**
     * 记一次击杀。
     *
     * <p>活鱼被打死也算「见过」：击杀之后图鉴才会写出它喜欢用什么饵。</p>
     */
    public static void recordKill(Player player, FishSpecies species) {
        if (species == null) {
            return;
        }
        CompoundTag root = root(player);
        CompoundTag entry = root.contains(species.getId())
                ? root.getCompound(species.getId())
                : new CompoundTag();
        entry.putBoolean("Killed", true);
        root.put(species.getId(), entry);
        save(player, root);
    }

    /** 这种生物杀过没有。 */
    public static boolean killed(Player player, FishSpecies species) {
        return entry(player, species).getBoolean("Killed");
    }

    /** 图鉴里这一条现在能不能显示饵的名字（钓到过或杀过）。 */
    public static boolean baitKnown(Player player, FishSpecies species) {
        return count(player, species) > 0 || killed(player, species);
    }

    /** 已经见过多少种。 */
    public static int discovered(Player player) {
        CompoundTag root = root(player);
        int found = 0;
        for (FishSpecies species : FishSpecies.values()) {
            if (root.contains(species.getId()) && root.getCompound(species.getId()).getInt("Count") > 0) {
                found++;
            }
        }
        return found;
    }

    /** 已完成的比例，0~1。 */
    public static float progress(Player player) {
        return (float) discovered(player) / FishSpecies.values().length;
    }

    /** 在聊天栏里把图鉴打出来（界面之外的兜底）。 */
    public static void show(ServerPlayer player) {
        CompoundTag root = root(player);
        int found = discovered(player);
        int total = FishSpecies.values().length;

        player.displayClientMessage(Component.translatable("codex.tidebound.title", found, total)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

        for (FishRarity rarity : FishRarity.values()) {
            boolean headerShown = false;
            for (FishSpecies species : FishSpecies.values()) {
                if (species.getRarity() != rarity) {
                    continue;
                }
                if (!headerShown) {
                    player.displayClientMessage(FishText.rarity(rarity), false);
                    headerShown = true;
                }
                CompoundTag entry = root.contains(species.getId())
                        ? root.getCompound(species.getId())
                        : new CompoundTag();
                int count = entry.getInt("Count");
                Component name = FishText.itemColored(species);
                if (count <= 0) {
                    player.displayClientMessage(Component.translatable("codex.tidebound.unknown")
                            .withStyle(ChatFormatting.DARK_GRAY), false);
                    continue;
                }
                FishGrade grade = FishGrade.byIndex(entry.getInt("BestGrade"));
                player.displayClientMessage(Component.translatable("codex.tidebound.entry",
                        name,
                        count,
                        String.format(Locale.ROOT, "%.2f", entry.getFloat("MaxWeight")),
                        String.format(Locale.ROOT, "%.1f", entry.getFloat("MaxLength")),
                        FishText.grade(grade),
                        variantCount(entry.getInt("Variants"))), false);
            }
        }
        player.displayClientMessage(Component.translatable("codex.tidebound.hint")
                .withStyle(ChatFormatting.DARK_GRAY), false);
    }

    // ------------------------------------------------------------------
    // r48：生态研究解锁
    // ------------------------------------------------------------------

    /** 捕获过（图鉴里已经算「发现」）。 */
    public static final int ECO_CAUGHT = 1;
    /** 亲眼看到过它的特殊行为（膨胀、跃出、捕食、放电……）。 */
    public static final int ECO_OBSERVED = 1 << 1;
    /** 从沉船线索 / 遗迹记录里确认过它在这一带出没（r71：位值和旧存档里的「声呐」一致）。 */
    public static final int ECO_CLUE = 1 << 2;
    /** 成功养殖过（放进水族箱并且活着）。 */
    public static final int ECO_KEPT = 1 << 3;
    /** 在水族箱里展示过（和养殖一起解锁，分开记是为了以后扩展）。 */
    public static final int ECO_DISPLAYED = 1 << 4;

    private static void setFlag(Player player, FishSpecies species, int flag) {
        if (player == null || species == null) {
            return;
        }
        CompoundTag root = root(player);
        CompoundTag entry = root.contains(species.getId())
                ? root.getCompound(species.getId()) : new CompoundTag();
        entry.putInt("EcoMask", entry.getInt("EcoMask") | flag);
        root.put(species.getId(), entry);
        save(player, root);
    }

    /** 玩家看到了一次它的招牌动作。 */
    public static void observeBehavior(Player player, FishSpecies species) {
        setFlag(player, species, ECO_OBSERVED);
    }

    /** 从沉船线索里读到了它。 */
    public static void observeClue(Player player, FishSpecies species) {
        setFlag(player, species, ECO_CLUE);
    }

    /** 玩家把它养进了水族箱。 */
    public static void recordKept(Player player, FishSpecies species) {
        setFlag(player, species, ECO_KEPT | ECO_DISPLAYED);
    }

    /** 这种鱼解锁了哪些生态资料（位掩码）。 */
    public static int ecoMask(Player player, FishSpecies species) {
        return entry(player, species).getInt("EcoMask");
    }

    /** 生态资料解锁了没有：捕获、观察、声呐任意一项就算。 */
    public static boolean ecoKnown(Player player, FishSpecies species) {
        return (ecoMask(player, species) & (ECO_CAUGHT | ECO_OBSERVED | ECO_CLUE)) != 0;
    }

    /** 第一次是在哪个生物群系见到的（没有就空串）。 */
    public static String firstBiome(Player player, FishSpecies species) {
        return entry(player, species).getString("FirstBiome");
    }

    /** 养殖过没有。 */
    public static boolean kept(Player player, FishSpecies species) {
        return (ecoMask(player, species) & ECO_KEPT) != 0;
    }

    /** 已解锁生态资料的鱼种数（图鉴底部显示用）。 */
    public static int ecoResearched(Player player) {
        int found = 0;
        for (FishSpecies species : FishSpecies.values()) {
            if (ecoKnown(player, species)) {
                found++;
            }
        }
        return found;
    }

    private static int variantCount(int mask) {
        int count = 0;
        for (FishVariant variant : FishVariant.values()) {
            if (variant != FishVariant.NORMAL && (mask & (1 << variant.ordinal())) != 0) {
                count++;
            }
        }
        return count;
    }
}
