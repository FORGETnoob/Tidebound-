package cn.blockforge.generated.tidebound.advancement;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.data.PlayerFishingData;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishingSelection;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 成就系统需要的两件「环境级」事情：玩家自己潜水，和死亡后数据别丢。
 *
 * <h2>「海底来客」怎么判</h2>
 * <p>不是「碰到水」就行 —— 那样站在岸边洗脚也算完成。这里的条件是两个同时成立：</p>
 * <ol>
 *   <li>头（眼睛）真的在水里（{@code isUnderWater()}）；</li>
 *   <li>脚下的水柱至少有 {@value #DEEP_DEPTH} 格深（和模组里「深水」的老规矩一致）。</li>
 * </ol>
 * <p>每 20 tick 查一次，只在人已经泡在水里时才去数深度，平时零开销。
 * 坐潜水艇时眼睛在舱内空气里，所以不会走这条路 —— 那个由「深潜作业」单独负责。</p>
 *
 * <h2>死亡不掉记录</h2>
 * <p>{@code Codex}（图鉴）和 {@code PlayerFishingData}（累计渔获 / 搏鱼场次）本来就写在
 * 玩家的持久化数据里，原版重建玩家时会整体带过去；这里再显式拷一遍，是因为
 * 「换维度 / 死亡重生」是玩家最容易察觉丢档的地方，多一道保险不影响任何玩法
 * （和 {@code journal.RuinDiscoveries} 的做法一致）。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class AdvancementEvents {
    /** 算「深水探索」的最小水柱（格）。 */
    private static final int DEEP_DEPTH = 12;
    /** 多久查一次（tick）。 */
    private static final int CHECK_INTERVAL = 20;

    private static final String CODEX_ROOT = "TideboundCodex";
    private static final String FISHING_ROOT = "TideboundFishing";

    private AdvancementEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (player.isSpectator() || player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        if (!player.isUnderWater()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos water = FishingSelection.waterPosition(level, player.blockPosition());
        if (FishDrops.waterDepth(level, water, 48) < DEEP_DEPTH) {
            return;
        }
        TideboundAdvancements.onDeepWater(player);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        CompoundTag fresh = event.getEntity().getPersistentData();
        copy(old, fresh, CODEX_ROOT);
        copy(old, fresh, FISHING_ROOT);
    }

    private static void copy(CompoundTag old, CompoundTag fresh, String key) {
        if (old.contains(key, 10)) {
            fresh.put(key, old.getCompound(key).copy());
        }
    }
}
