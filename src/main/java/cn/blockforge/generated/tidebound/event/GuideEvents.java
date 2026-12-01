package cn.blockforge.generated.tidebound.event;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.guide.GuideGrant;
import cn.blockforge.generated.tidebound.guide.GuideRecipeBook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 教程书的两件「世界级」的事：
 *
 * <ol>
 *   <li>玩家登录时补发（每个存档每人只发一次，判断在 {@link GuideGrant} 里）；</li>
 *   <li>服务端启动时，把读到的配方条数写进日志，方便以后核对书里有没有漏东西。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class GuideEvents {
    private GuideEvents() {
    }

    /** 第一次进世界（含第一次进服务器）发一本。换维度不会走这里。 */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GuideGrant.ensure(player);
        }
    }

    /** 配方加载完之后打一行清单：书里的配方就是从这份数据来的。 */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        GuideRecipeBook.logSummary(server.getRecipeManager(), server.registryAccess());
    }
}
