package cn.blockforge.generated.tidebound.guide;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * 第一次进世界发一本 Tidebound Guide。
 *
 * <p>规则（也就是验收标准里那几条）：</p>
 * <ol>
 *   <li><b>每人只发一次</b>：标记存在 {@link TideboundGuideData} 里，跟着存档走；</li>
 *   <li><b>背包满也不丢</b>：{@link Inventory#add} 放不进去就把书掉在脚边，
 *       而不是「算了」—— 东西必须出现在世界里，玩家能捡回来；</li>
 *   <li><b>死亡不重发</b>：发书只看存档标记，不看背包；</li>
 *   <li><b>换维度不重发</b>：换维度根本不触发这个逻辑（只在登录时调用）；</li>
 *   <li><b>多人各发各的</b>：UUID → 已领取，一个人一本。</li>
 * </ol>
 *
 * <p>创造模式不自动发：创造栏里本来就能直接拿一本，而且创造玩家切回生存时
 * 应该还能正常收到这本「新手书」，所以这里提前返回、不写标记。</p>
 */
public final class GuideGrant {
    private GuideGrant() {
    }

    /** 登录 / 手动补发时调一次。 */
    public static void ensure(ServerPlayer player) {
        if (player == null || player.level().isClientSide || player.isSpectator()) {
            return;
        }
        if (player.getAbilities().instabuild) {
            return;
        }
        UUID id = player.getUUID();
        TideboundGuideData data = TideboundGuideData.get(player.server);
        if (data.isGranted(id)) {
            return;
        }
        if (!hasBook(player)) {
            give(player);
        }
        data.grant(id);
        TideboundMod.LOGGER.debug("[Tidebound Guide] 已给 {} 发放教程书（本存档第 {} 人）",
                player.getGameProfile().getName(), data.grantedCount());
    }

    /** 不管标记，直接给一本（命令用）。 */
    public static boolean forceGive(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        give(player);
        TideboundGuideData.get(player.server).grant(player.getUUID());
        return true;
    }

    private static void give(ServerPlayer player) {
        ItemStack book = new ItemStack(ModItems.GUIDE_BOOK.get());
        if (player.getInventory().add(book) && book.isEmpty()) {
            player.inventoryMenu.broadcastChanges();
            announce(player);
            return;
        }
        // add() 放不进去时手里还剩下书（或者干脆没动）—— 掉在脚边，别弄丢
        if (!book.isEmpty()) {
            dropAtFeet(player, book);
        }
        announce(player);
    }

    private static void dropAtFeet(ServerPlayer player, ItemStack stack) {
        ServerLevel level = player.serverLevel();
        ItemEntity entity = new ItemEntity(level, player.getX(), player.getY() + 0.4D, player.getZ(), stack);
        entity.setPickUpDelay(10);
        // 别让刚掉下来的书顺着水流漂走：给一点点朝向玩家的初速度
        entity.setDeltaMovement(0.0D, 0.05D, 0.0D);
        if (!level.addFreshEntity(entity)) {
            // 连物品实体都放不下（极端情况）：直接塞进玩家背包的最后一个空位之外的办法没有了，
            // 至少把书交给玩家自己（丢背包末尾），保证不会凭空消失
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    private static void announce(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("message.tidebound.guide_granted"), false);
    }

    private static boolean hasBook(ServerPlayer player) {
        Item book = ModItems.GUIDE_BOOK.get();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(book)) {
                return true;
            }
        }
        return false;
    }
}
