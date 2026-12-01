package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.journal.JournalClue;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * 客户端缓存的「我正在追踪哪条线索」。
 *
 * <p>服务端在追踪 / 取消 / 登录 / 换维度时都会发一份过来，平时完全不通信。
 * HUD 只拿这份坐标和自己的位置相减算方向距离，<b>不碰世界、不加载区块</b>。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class ClueTrackerClient {
    @Nullable
    private static JournalClue tracked;

    private ClueTrackerClient() {
    }

    public static void receive(@Nullable JournalClue clue) {
        tracked = clue != null && clue.hasTarget() ? clue : null;
    }

    @Nullable
    public static JournalClue tracked() {
        return tracked;
    }

    /** 退出世界时清空：不会把上一个世界的坐标带到下一个世界。 */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        tracked = null;
    }

    /** HUD 上那一行：类型 · 方向 · 距离。 */
    public static Component line(net.minecraft.world.entity.player.Player player) {
        JournalClue clue = tracked;
        if (clue == null) {
            return Component.empty();
        }
        Component type = Component.translatable(clue.trackKey());
        String dimension = player.level().dimension().location().toString();
        if (!dimension.equals(clue.dimension())) {
            // 换维度了：只报类型，不报方向，免得玩家往错的方向走
            return Component.translatable("journal.tidebound.hud.other_dimension", type);
        }
        var from = player.blockPosition();
        Component dir = cn.blockforge.generated.tidebound.fishing.FishingWorldEventManager
                .directionText(from, clue.target());
        int distance = cn.blockforge.generated.tidebound.fishing.FishingWorldEventManager
                .blocksAway(from, clue.target());
        return Component.translatable("journal.tidebound.hud", type, dir, distance);
    }

    /** 调试 / 命令用：当前 HUD 行（没有就空）。 */
    public static Component debugLine() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? Component.empty() : line(minecraft.player);
    }
}
