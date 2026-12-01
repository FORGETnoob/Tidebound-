package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.guide.GuideRecipeBook;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：我要看教程书，把真实配方发我一份。
 *
 * <p>书里的配方不是在客户端硬编码的，而是每次打开书现问服务端要。
 * 包是空的 —— 服务端自己知道该发给谁（{@code ctx.getSender()}）。</p>
 */
public final class GuideRequestPacket {
    public static void encode(GuideRequestPacket packet, FriendlyByteBuf buffer) {
        // 空包
    }

    public static GuideRequestPacket decode(FriendlyByteBuf buffer) {
        return new GuideRequestPacket();
    }

    public static void handle(GuideRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ServerPlayer player = ctx.getSender();
        if (player != null) {
            ModNetwork.sendGuide(player, GuideRecipeBook.collect(
                    player.server.getRecipeManager(), player.server.registryAccess()));
        }
        ctx.setPacketHandled(true);
    }
}
