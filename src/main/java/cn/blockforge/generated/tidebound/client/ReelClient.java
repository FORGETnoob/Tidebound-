package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.network.ReelPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 收杆时让<b>客户端自己的那只鱼漂</b>跟着鱼获飞回来。
 *
 * <p>原版鱼漂的位置在客户端是本地模拟的（服务端的传送包会被它自己的 {@code lerpTo}
 * 忽略），所以服务端挪不动它。这里收到 {@link ReelPacket} 之后，每个客户端 tick
 * 把鱼漂摆到对应的物品实体身上 —— 原版鱼线是从玩家手里画到鱼漂的，
 * 鱼漂往回飞，线就自然缩短了。</p>
 *
 * <p>实体没了（鱼漂被收掉、鱼被捡走）就自动把记录删掉，不需要额外的收尾包。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class ReelClient {
    /** 鱼漂实体 id → 跟着的物品实体 id。 */
    private static final Map<Integer, Integer> FOLLOW = new HashMap<>();

    private ReelClient() {
    }

    /** 服务端发来的：从这只鱼漂开始，跟着那只鱼获。 */
    public static void receive(ReelPacket packet) {
        if (packet.getItemId() == ReelPacket.NONE) {
            FOLLOW.remove(packet.getHookId());
        } else {
            FOLLOW.put(packet.getHookId(), packet.getItemId());
        }
    }

    /** 断线时清干净，免得重连后拿旧 id 乱认实体。 */
    public static void clear() {
        FOLLOW.clear();
    }

    @SubscribeEvent
    public static void onLoggingOut(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FOLLOW.isEmpty()) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            FOLLOW.clear();
            return;
        }
        Iterator<Map.Entry<Integer, Integer>> iterator = FOLLOW.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Integer> entry = iterator.next();
            Entity hook = level.getEntity(entry.getKey());
            Entity item = level.getEntity(entry.getValue());
            if (hook == null || item == null || !hook.isAlive() || !item.isAlive()) {
                iterator.remove();
                continue;
            }
            hook.setPos(item.getX(), item.getY() + 0.2D, item.getZ());
        }
    }
}
