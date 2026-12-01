package cn.blockforge.generated.tidebound.client.audio;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 船舶音效的客户端入口。
 *
 * <p>挂在 Forge 事件总线上，不碰游戏逻辑：每 tick 滴一下 {@link ShipAudioManager}，
 * 换世界/退到主菜单时把循环声全停掉（否则引擎声会一直跟着主菜单响）。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ShipAudioEvents {
    private ShipAudioEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ShipAudioManager.tickAll();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        ShipAudioManager.clear();
    }
}
