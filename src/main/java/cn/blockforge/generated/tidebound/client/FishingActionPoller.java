package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.network.FishingActionPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端每 tick 看一眼「钓鱼操作键」是按下还是松开，把这个状态报给服务端。
 *
 * <p>三件事要照顾到：</p>
 * <ol>
 *   <li><b>按住不是连点</b>：只在「从松到按」和「从按到松」这两个边上发包，
 *       按住期间每 {@value #KEEP_ALIVE_TICKS} tick 补一发保活，防止丢包或客户端卡住后
 *       服务端一直以为玩家在泄力；</li>
 *   <li><b>不抢原版键位</b>：这里只读 {@code KeyMapping.isDown()}，
 *       不对 Shift、潜行、疾跑做任何手脚；</li>
 *   <li><b>界面一开就松手</b>：打开背包、聊天框、Esc 时立刻补发一个 RELEASE，
 *       免得玩家在菜单里松手、回到游戏发现自己还在放线。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class FishingActionPoller {
    /** 按住期间多久补一次保活（tick）。服务端 25 tick 收不到就自动松开。 */
    private static final int KEEP_ALIVE_TICKS = 10;

    private static boolean wasDown;
    private static int keepAlive;
    /** 上一帧在哪个世界：换了世界（重生、换维度、进出存档）就把 HUD 清干净。 */
    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

    private FishingActionPoller() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != lastLevel) {
            // 换世界时服务端那边会把这一竿收掉，但不会专门给我们发包
            lastLevel = minecraft.level;
            cn.blockforge.generated.tidebound.client.hud.FishingHudClient.clear();
            cn.blockforge.generated.tidebound.client.hud.CatchFeedOverlay.clear();
        }
        if (minecraft.player == null || minecraft.level == null) {
            if (wasDown) {
                reset();
            }
            return;
        }
        // 只有「正在搏鱼」的时候才发包：等咬钩、已经收竿、压根没抛竿都什么也不发。
        // 开着任何界面（聊天/背包/暂停）都当作松手 —— 原版 KeyMapping 这时也已经把键态清掉了。
        boolean fighting = cn.blockforge.generated.tidebound.client.hud.FishingHudClient.getStage()
                == cn.blockforge.generated.tidebound.network.FightStatePacket.STAGE_FIGHTING;
        boolean down = fighting && minecraft.screen == null && FishingKeyMappings.FISHING_ACTION.isDown();
        if (down) {
            if (!wasDown) {
                // 刚按下：立刻告诉服务端，再安排保活
                ModNetwork.sendFishingAction(FishingActionPacket.HOLD);
                keepAlive = KEEP_ALIVE_TICKS;
            } else if (--keepAlive <= 0) {
                ModNetwork.sendFishingAction(FishingActionPacket.HOLD);
                keepAlive = KEEP_ALIVE_TICKS;
            }
        } else if (wasDown) {
            ModNetwork.sendFishingAction(FishingActionPacket.RELEASE);
        }
        wasDown = down;
    }

    /** 退出世界/断线时清掉本地状态（服务端那边也会在玩家下线时一起清）。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
        cn.blockforge.generated.tidebound.client.hud.FishingHudClient.clear();
        cn.blockforge.generated.tidebound.client.hud.CatchFeedOverlay.clear();
    }

    private static void reset() {
        if (wasDown) {
            ModNetwork.sendFishingAction(FishingActionPacket.RELEASE);
        }
        wasDown = false;
        keepAlive = 0;
    }
}
