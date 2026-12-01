package cn.blockforge.generated.tidebound.data;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 一个玩家跟钓鱼有关的长期数据。
 *
 * <p>r32 起这里<b>只有统计</b>：一共钓上来多少条。渔获暂存仓库整个删掉了 ——
 * 钓上来的鱼要么被捡进背包，要么落在玩家脚边，中间不存在任何隐藏仓库。</p>
 *
 * <p>数据存在玩家自己的持久化数据（{@code ForgeData}）里，跟着人物走，
 * 退出游戏、重进、换维度都不会丢。</p>
 */
public final class PlayerFishingData {
    private static final String ROOT = "TideboundFishing";
    private static final String TOTAL_CAUGHT = "TotalCaught";
    /** r68：打完（真的把鱼拖上来）的自定义搏鱼场次，成就「百发百中」用。 */
    private static final String FIGHTS_WON = "FightsWon";

    /** 旧版本留在存档里的仓库字段名；迁移时删掉。 */
    private static final String LEGACY_STASH = "CatchStash";
    private static final String LEGACY_TOTAL_STASHED = "TotalStashed";

    private PlayerFishingData() {
    }

    private static CompoundTag root(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(ROOT, 10)) {
            data.put(ROOT, new CompoundTag());
        }
        return data.getCompound(ROOT);
    }

    private static void save(Player player, CompoundTag root) {
        player.getPersistentData().put(ROOT, root);
    }

    /** 累计捞了多少条。 */
    public static int totalCaught(Player player) {
        return root(player).getInt(TOTAL_CAUGHT);
    }

    /** 记一条渔获。 */
    public static void countCaught(Player player, int amount) {
        if (amount <= 0) {
            return;
        }
        CompoundTag root = root(player);
        root.putInt(TOTAL_CAUGHT, root.getInt(TOTAL_CAUGHT) + amount);
        save(player, root);
    }

    /** 打赢过多少场自定义搏鱼（断线、脱钩、超时都不算）。 */
    public static int fightsWon(Player player) {
        return root(player).getInt(FIGHTS_WON);
    }

    /**
     * 记一场打赢的搏鱼。
     *
     * <p>只由 {@code FishingFight} 的 CAUGHT 结算调用，所以「收竿取消」「鱼跑了」「超时」
     * 都不会加数字。</p>
     *
     * @return 记完之后的总场次
     */
    public static int countFightWon(Player player) {
        CompoundTag root = root(player);
        int total = root.getInt(FIGHTS_WON) + 1;
        root.putInt(FIGHTS_WON, total);
        save(player, root);
        return total;
    }

    // ------------------------------------------------------------------
    // 旧存档迁移
    // ------------------------------------------------------------------

    /** 旧版本里已经被删掉的物品 id（货币、任务道具、鱼市、雷达、枪械）。 */
    private static final String[] RETIRED_ITEMS = {
            "fish_coin", "beer_can", "empty_beer_can", "crab_shell", "boat_keys",
            "leech", "leech_bait", "piranha_skeleton", "puffer_fin", "tuna_corpse",
            "albatross_head", "fish_bucket", "bowhead_corpse", "whale_fin", "black_boat_keys",
            "radar_green", "radar_yellow", "radar_red", "radar_magenta", "boat_radar",
            "market_stall", "clam", "crab_rod",
            "beginner_boss_lure", "standard_boss_lure", "professional_boss_lure", "scientific_boss_lure",
            "knife", "knife_upgrade", "pistol", "shotgun", "smg", "sniper", "assault_rifle",
            "bullet", "dynamite",
            "captain_spawn_egg", "lighthouse_keeper_spawn_egg", "forest_woman_spawn_egg",
            "desert_tourist_spawn_egg", "rocks_islander_spawn_egg", "volcano_scientist_spawn_egg"
    };

    /**
     * 一次性把旧存档里跟旧系统有关的东西清出去。
     *
     * <p>做两件事，任何一步失败都不影响别的：</p>
     * <ol>
     *   <li>删掉旧版暂存仓库的存档字段；</li>
     *   <li>把背包里已经删掉的物品（渔币、任务道具、鱼市摊位、雷达、枪械）清出来。</li>
     * </ol>
     * <p>有效的鱼竿、鱼、鱼饵、鱼叉、氧气瓶<b>不会</b>被动到，捕获记录本来就在图鉴里。</p>
     */
    public static void migrateLegacy(ServerPlayer player) {
        if (player == null) {
            return;
        }
        CompoundTag root = root(player);
        boolean dirty = false;
        if (root.contains(LEGACY_STASH)) {
            root.remove(LEGACY_STASH);
            dirty = true;
        }
        if (root.contains(LEGACY_TOTAL_STASHED)) {
            root.remove(LEGACY_TOTAL_STASHED);
            dirty = true;
        }
        if (dirty) {
            save(player, root);
        }
        scrubRetiredItems(player);
    }

    private static void scrubRetiredItems(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        boolean changed = false;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (id == null || !TideboundMod.MOD_ID.equals(id.getNamespace())) {
                continue;
            }
            if (isRetired(id.getPath())) {
                inventory.setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
    }

    private static boolean isRetired(String path) {
        for (String retired : RETIRED_ITEMS) {
            if (retired.equals(path)) {
                return true;
            }
        }
        return false;
    }
}
