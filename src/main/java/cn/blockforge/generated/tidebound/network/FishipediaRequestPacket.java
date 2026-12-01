package cn.blockforge.generated.tidebound.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：我要看图鉴。
 *
 * <p>只有「请求」两个字，没有参数。服务端收到就按发送者的存档现算一份发回去，
 * 所以客户端不可能自己伪造图鉴数据。</p>
 */
public final class FishipediaRequestPacket {
    public FishipediaRequestPacket() {
    }

    public static void encode(FishipediaRequestPacket packet, FriendlyByteBuf buffer) {
        // 空包
    }

    public static FishipediaRequestPacket decode(FriendlyByteBuf buffer) {
        return new FishipediaRequestPacket();
    }

    public static void handle(FishipediaRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            var sender = ctx.getSender();
            if (sender != null) {
                ModNetwork.replyFishipedia(sender);
            }
        });
        ctx.setPacketHandled(true);
    }
}
