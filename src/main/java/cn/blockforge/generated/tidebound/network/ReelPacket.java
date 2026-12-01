package cn.blockforge.generated.tidebound.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：这条鱼漂现在被鱼获拖着往回飞了，你跟着那只物品实体走。
 *
 * <p>为什么需要这个包：原版 {@code FishingHook} 的位置在客户端是<b>自己模拟</b>出来的，
 * 服务端发的传送包到了客户端会被它自己的 {@code lerpTo} 直接丢掉。所以光在服务端
 * 挪鱼漂，玩家那边看到的鱼漂还在水面上 —— 鱼线也就不会缩短。</p>
 *
 * <p>这里只告诉客户端「哪只鱼漂跟着哪只物品实体」，客户端每 tick 把鱼漂摆到鱼获身上，
 * 原版的鱼线渲染就会自然地越来越短，鱼漂也跟着飞回来。</p>
 */
public final class ReelPacket {
    /** 表示「不再跟着谁了」。 */
    public static final int NONE = -1;

    private final int hookId;
    private final int itemId;

    public ReelPacket(int hookId, int itemId) {
        this.hookId = hookId;
        this.itemId = itemId;
    }

    public int getHookId() {
        return this.hookId;
    }

    public int getItemId() {
        return this.itemId;
    }

    public static void encode(ReelPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.hookId);
        buffer.writeVarInt(packet.itemId);
    }

    public static ReelPacket decode(FriendlyByteBuf buffer) {
        return new ReelPacket(buffer.readVarInt(), buffer.readVarInt());
    }

    public static void handle(ReelPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> cn.blockforge.generated.tidebound.client.ReelClient.receive(packet)));
        ctx.setPacketHandled(true);
    }
}
