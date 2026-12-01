package cn.blockforge.generated.tidebound.advancement;

import cn.blockforge.generated.tidebound.codex.Codex;
import cn.blockforge.generated.tidebound.data.PlayerFishingData;
import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.RodTier;
import cn.blockforge.generated.tidebound.ruin.RuinKind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 成就系统的「发信口」：游戏里发生了一件事，就在这一处告诉成就系统。
 *
 * <p>约定的写法只有一条：<b>这里只做转发，不判断奖励、不改任何游戏数据</b>
 * （唯一例外是 {@link #onFightWon} 里那次搏鱼场次 +1，它本身就是「又打完一场」这件事的记账）。
 * 真正的门槛（钓了几条、哪种鱼、多深）写在 advancement JSON 的条件里，改门槛不用改代码。</p>
 *
 * <p>所有方法都假定调用方已经在服务端、且已经完成了对应的游戏逻辑 —— 也就是说
 * 成就永远晚于事实发生，不会因为成就系统出错而影响钓鱼或遗迹。</p>
 */
public final class TideboundAdvancements {
    private TideboundAdvancements() {
    }

    /**
     * 一条鱼真的交到了玩家手上（{@code FishingRewardManager.prepare} 里，记账之后）。
     *
     * @param totalCaught 含这一条在内的累计渔获
     * @param baitUsed    鱼 NBT 里的鱼饵 id（没用就是 {@code none}）
     * @param rod         这一竿的鱼竿档次，拿不到传 {@code null}
     */
    public static void onFishCaught(ServerPlayer player, FishSpecies species, ItemStack fish,
                                    int totalCaught, RodTier rod) {
        if (player == null || species == null) {
            return;
        }
        TideboundTriggers.register();
        String bait = FishCatchData.NO_BAIT;
        FishCatchData data = fish == null ? null : FishCatchData.read(fish);
        if (data != null && data.getBaitUsed() != null) {
            bait = data.getBaitUsed();
        }
        if (species == FishSpecies.LEVIATHAN) {
            // r71：利维坦是「隐藏终极成就」的子节点，父节点是「深海巨物」。
            // 原版进度的父节点没点亮，子节点就点不亮 —— 而一个 0.8% 的利维坦完全可能
            // 比任何一次「巨物」更早出现。所以在同一次捕获里先补上父节点那一位，
            // 保证「捕获利维坦」这颗隐藏成就真的会亮，而不是被树结构挡住。
            TideboundTriggers.ABYSS.fire(player);
        }
        TideboundTriggers.FISH_CAUGHT.fire(player, species, totalCaught, bait, rod);
        // 图鉴种数同一时刻结算：最后一条鱼是利维坦时，两个终极成就会在同一 tick 一起亮
        TideboundTriggers.SPECIES_COUNT.fire(player, Codex.discovered(player));
    }

    /** 一场自定义搏鱼真的赢了（打上来一条鱼，不是断线、脱钩、超时）。 */
    public static void onFightWon(ServerPlayer player) {
        if (player == null) {
            return;
        }
        TideboundTriggers.register();
        int won = PlayerFishingData.countFightWon(player);
        TideboundTriggers.FIGHTS_WON.fire(player, won);
    }

    /** 遗迹发现进度推进了（走进遗迹 / 打开遗迹箱子）。 */
    public static void onRuinFound(ServerPlayer player, RuinKind kind) {
        if (player == null || kind == null) {
            return;
        }
        TideboundTriggers.register();
        TideboundTriggers.RUIN_FOUND.fire(player, kind);
    }

    /** 玩家本人潜进了深水区（不是普通水域）。 */
    public static void onDeepWater(ServerPlayer player) {
        if (player == null) {
            return;
        }
        TideboundTriggers.register();
        TideboundTriggers.DEEP_WATER.fire(player);
    }

    /** 深海里的巨物被拖上来了。 */
    public static void onAbyssEncounter(ServerPlayer player) {
        if (player == null) {
            return;
        }
        TideboundTriggers.register();
        TideboundTriggers.ABYSS.fire(player);
    }
}
