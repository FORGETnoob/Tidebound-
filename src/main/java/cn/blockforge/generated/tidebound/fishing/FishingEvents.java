package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.item.RodItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 钓鱼小游戏的服务器节拍器。
 *
 * 每个服务端 tick 把所有在线玩家的钓鱼状态推一格：等咬钩的继续等，拉扯的继续算张力。
 * 玩家退出、死亡、换维度时把状态收干净，免得留下没人管的鱼钩。
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class FishingEvents {
    private FishingEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            // 先推进「鱼获正在飞回来」的那些，再判咬钩：新收上来的那一竿从下一 tick 开始数
            ReelFlight.tick(player);
            FishingFight.tick(player, player.level().getGameTime());
        }
        // r48：每 200 tick（10 秒）推进一次局部生态和世界事件。
        // 不是每 tick 扫区块 —— 生态数据是 O(1) 的格子查询，衰减和事件检查都在这里统一做。
        if (event.getServer().getTickCount() % 200 == 0) {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                AquaticEcologyManager.get(level).tick(level);
                FishingWorldEventManager.tick(level);
            }
        }
    }

    /**
     * 原版鱼竿只有抛竿/收竿两种右键，不能像 {@link RodItem} 那样重写 use，
     * 所以在这里补一刀：先看是不是在拉扯，再决定要不要让原版收竿。
     * （自己那几档鱼竿在 {@link RodItem#use} 里就处理了，不需要这条兜底。）
     */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || stack.getItem() instanceof RodItem || !stack.is(Items.FISHING_ROD)) {
            return;
        }
        if (ReelFlight.isReeling(player)) {
            // 鱼还在飞：这一下右键什么也别做，别让原版把鱼漂收掉
            event.setCanceled(true);
        } else if (FishingFight.isFighting(player)) {
            event.setCanceled(true);
            FishingFight.reel(player, event.getHand());
        } else if (FishingFight.isBiting(player)) {
            event.setCanceled(true);
            FishingFight.start(player, event.getHand());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FishingFight.clear(player);
            ReelFlight.clear(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FishingFight.clear(player);
            ReelFlight.clear(player);
            // r49：清掉「刚给他看过的线索」这条临时记录（存档里的追踪状态不动）
            cn.blockforge.generated.tidebound.journal.ClueTracker.forget(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FishingFight.clear(player);
            ReelFlight.clear(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FishingFight.clear(player);
            ReelFlight.clear(player);
            // r49：换维度后 HUD 要知道目标在别的维度，不能继续指方向
            cn.blockforge.generated.tidebound.journal.ClueTracker.sync(player);
        }
    }
}
