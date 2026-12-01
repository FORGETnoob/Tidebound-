package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.journal.JournalClue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：你现在追踪的是哪条线索（或者没有）。
 *
 * <p>包里只有一个 NBT（和物品上那份线索数据完全一样），所以：
 * 追踪、取消追踪、重新登录、换维度都用同一个包，客户端不需要猜。
 * HUD 只拿这个坐标和玩家自己的位置算方向和距离，<b>不加载任何区块</b>。</p>
 */
public final class ClueTrackerPacket {
    private final CompoundTag clue;

    public ClueTrackerPacket(JournalClue clue) {
        this.clue = new CompoundTag();
        clue.writeTo(this.clue);
    }

    private ClueTrackerPacket(CompoundTag tag) {
        this.clue = tag == null ? new CompoundTag() : tag;
    }

    /** 停止追踪。 */
    public static ClueTrackerPacket inactive() {
        return new ClueTrackerPacket(new CompoundTag());
    }

    /** 追踪的线索；没在追踪返回 null。 */
    public JournalClue clue() {
        return JournalClue.readFrom(this.clue);
    }

    public static void encode(ClueTrackerPacket packet, FriendlyByteBuf buffer) {
        buffer.writeNbt(packet.clue);
    }

    public static ClueTrackerPacket decode(FriendlyByteBuf buffer) {
        return new ClueTrackerPacket(buffer.readNbt());
    }

    public static void handle(ClueTrackerPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> cn.blockforge.generated.tidebound.client.ClueTrackerClient.receive(packet.clue())));
        ctx.setPacketHandled(true);
    }
}
