package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端每 tick 检查一次「K 键有没有被按下」。
 *
 * <p>按键本身不能直接开界面：图鉴数据在服务端玩家身上，
 * 所以按下去先发一个请求包（{@code FishipediaRequestPacket}），
 * 服务端把数据发回来以后才由 {@link FishipediaClient} 开界面。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class FishipediaKeyPoller {
    private FishipediaKeyPoller() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        while (FishipediaKeyMapping.OPEN_FISHIPEDIA.consumeClick()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen == null && minecraft.player != null) {
                ModNetwork.requestFishipedia();
            }
        }
    }
}
