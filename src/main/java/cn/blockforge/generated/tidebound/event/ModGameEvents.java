package cn.blockforge.generated.tidebound.event;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.data.PlayerFishingData;
import cn.blockforge.generated.tidebound.fish.FishCatchFactory;
import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.fishing.FishingDebug;
import cn.blockforge.generated.tidebound.fishing.FishingFight;
import cn.blockforge.generated.tidebound.fishing.FishingRewardManager;
import cn.blockforge.generated.tidebound.fishing.ReelFlight;
import cn.blockforge.generated.tidebound.item.Bait;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishingLoot;
import cn.blockforge.generated.tidebound.item.RodItem;
import cn.blockforge.generated.tidebound.item.RodTier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 原版鱼竿的收竿处理。
 *
 * <p>原版那一整套战利品（马鞍、绊线钩、破靴子、河豚……）整份不要：事件直接取消，
 * 改成发我们自己的鱼和杂货。鱼获<b>不会</b>掉进水里 —— 它们和模组鱼竿一样，
 * 由 {@link ReelFlight} 从鱼漂位置甩回玩家身边，走原版拾取。</p>
 *
 * （注意不能只改 {@link ItemFishedEvent#getDrops()}：原版收竿用的是事件里那份被复制的列表，
 * 改它没用，必须取消事件自己发东西。）
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class ModGameEvents {
    private ModGameEvents() {
    }

    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        FishingHook hook = event.getHookEntity();
        Player player = hook.getPlayerOwner();
        if (player == null || player.level().isClientSide) {
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        // r59：这一竿还在 Tidebound 手里（抛出去了、还没提竿）说明原版 retrieve() 抢在
        // 自定义搏鱼前面执行了。此时绝不能发奖励：取消事件、按「玩家收竿」把这一竿收掉，
        // 让自定义系统保持唯一权威 —— 否则会同时走两条奖励路径，还顺手跳过整场搏鱼。
        if (FishingFight.ownsCast(serverPlayer)) {
            event.setCanceled(true);
            FishingFight.yank(serverPlayer);
            FishingDebug.log("[fishing]",
                    "vanilla retrieve blocked: Tidebound still owns this cast (no reward given)");
            return;
        }

        RandomSource random = player.level().getRandom();
        ServerLevel level = (ServerLevel) player.level();
        RodTier tier = rodTier(player);
        if (tier == null) {
            tier = RodTier.VANILLA;
        }
        FishSpecies.Habitat habitat = FishDrops.habitatAt(level, hook.blockPosition());
        // r48：原版鱼竿这条兜底路线也走同一套环境判定
        WaterEnvironment env = WaterEnvironment.sample(level, hook.blockPosition());
        FishSpecies.Ecology zone = env.zone();
        boolean night = FishingFight.isNight(level);
        Bait bait = FishingFight.finishVanillaBite(serverPlayer, hook);
        String baitId = bait == null ? null : bait.getItemId();
        FishingDebug.log("[fishing]", "vanilla item-fished fallback: rod=" + tier
                + " bait=" + (baitId == null ? "none" : baitId) + " hook#" + hook.getId());

        List<ItemStack> drops;
        if (tier != RodTier.VANILLA) {
            // 我们的鱼竿正常情况下走 fishing.FishingFight 那条拉扯路线，
            // 这里是兜底：万一真走了原版收竿，也照样按竿子的档次出鱼。
            drops = FishingLoot.rollForRod(random, habitat, night, tier, bait, zone, env);
        } else if (bait != null) {
            drops = FishingLoot.rollWithBait(random, habitat, night, zone, env, bait);
        } else {
            drops = FishingLoot.rollVanillaRod(random, zone, env);
        }
        // 这一竿把这片水捞了一次
        AquaticEcologyManager.onHarvest(level, hook.blockPosition());

        // 取消原版那一套，鱼竿的耐久照样会掉（返回值就是事件里的 rodDamage）
        event.setCanceled(true);

        // 鱼和杂货分开走：鱼要记图鉴、弹卡片、从鱼漂那里甩回来；
        // 杂货（海草、贝壳、鱼饵）不是「钓上来的活物」，直接掉在脚边。
        BlockPos hookPos = hook.blockPosition();
        Vec3 hookVec = hook.position();
        List<ItemStack> flying = new ArrayList<>();
        List<ItemStack> junk = new ArrayList<>();
        float heaviest = 0.0F;
        for (ItemStack stack : drops) {
            if (stack.getItem() instanceof FishItem) {
                FishCatchFactory.enrich(stack, level, hookPos, FishingMethod.VANILLA_ROD, baitId);
                ItemStack prepared = FishingRewardManager.prepare(serverPlayer, null, stack, hookPos, tier);
                if (!prepared.isEmpty()) {
                    flying.add(prepared);
                    heaviest = Math.max(heaviest, FishItem.getWeight(prepared));
                }
            } else {
                junk.add(stack);
            }
        }

        if (!flying.isEmpty()) {
            // 原版在事件返回之后会立刻删掉这只鱼漂，鱼线会「啪」一下消失。
            // 换一只同样位置的鱼漂接过来，收杆那一下才有一条从头到尾跟着鱼的线可看。
            FishingHook reelHook = replaceHook(serverPlayer, level, hook);
            if (!ReelFlight.start(serverPlayer, reelHook, hookVec, flying, tier, heaviest)) {
                // 连物品实体都生成不了（极少见）：退回脚边掉落，东西不能丢
                for (ItemStack fish : flying) {
                    FishingRewardManager.fallback(serverPlayer, fish);
                }
                if (reelHook != null && reelHook.isAlive()) {
                    reelHook.discard();
                }
            }
        }
        if (!junk.isEmpty()) {
            FishingRewardManager.deliverJunk(serverPlayer, junk);
        }

        // 原版的「钓到鱼」进度是取消事件后才触发的，这里自己补一下，进度不会断
        net.minecraft.advancements.CriteriaTriggers.FISHING_ROD_HOOKED.trigger(serverPlayer,
                player.getMainHandItem(), hook, drops);

        announceCatch(player, junk);
    }

    /**
     * 接手鱼漂：原版收竿会把自己那只删掉，这里放一只新的在同一点上，
     * 让 {@link ReelFlight} 有一根能跟着鱼获往回飞的鱼漂（鱼线是画在这只鱼漂上的）。
     */
    private static FishingHook replaceHook(ServerPlayer player, ServerLevel level, FishingHook old) {
        FishingHook hook = new FishingHook(player, level, 0, 0);
        hook.setPos(old.getX(), old.getY(), old.getZ());
        if (!level.addFreshEntity(hook)) {
            return null;
        }
        player.fishing = hook;
        return hook;
    }

    /** 水面上的小提示：钓到了什么、多重、什么品级。 */
    private static void announceCatch(Player player, List<ItemStack> drops) {
        if (drops.isEmpty()) {
            return;
        }
        ItemStack fish = FishingLoot.firstFish(drops);
        if (fish == null) {
            player.displayClientMessage(Component.translatable("message.tidebound.caught_other",
                    drops.get(0).getHoverName()), false);
            return;
        }
        FishGrade grade = FishItem.getGrade(fish);
        Component gradeName = FishText.grade(grade);
        // r61：成功钓到鱼不额外刷底部文字；这条记录只进聊天栏。
        player.displayClientMessage(Component.translatable("message.tidebound.caught",
                FishText.itemName(fish),
                String.format(Locale.ROOT, "%.2f", FishItem.getWeight(fish)),
                gradeName), false);
    }

    /**
     * 老存档迁移：进游戏时把旧货币、旧任务道具、旧仓库数据清一次。
     * 只跑一次，什么也没清到就什么也不做。
     */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerFishingData.migrateLegacy(player);
            // r49：把「正在追踪的线索」重新同步给客户端，重进世界后 HUD 上还是那条
            cn.blockforge.generated.tidebound.journal.ClueTracker.sync(player);
        }
    }

    /**
     * 收竿那一刻鱼竿就在手上，所以判断主手 + 副手就够了。
     * 原版鱼竿返回 {@link RodTier#VANILLA}，没拿竿子就是 null。
     */
    private static RodTier rodTier(Player player) {
        RodTier main = RodItem.tierOf(player.getMainHandItem());
        if (main != null) {
            return main;
        }
        return RodItem.tierOf(player.getOffhandItem());
    }
}
