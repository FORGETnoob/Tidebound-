package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.journal.JournalClue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：把这封日记的内容送到客户端，让他翻开看。
 *
 * <p>只发「线索数据」不发拼好的文字：标题、正文、方向、距离都由客户端按玩家自己的
 * 语言和位置现算（{@code JournalScreen}），所以切语言、走两步再看都还是对的。</p>
 *
 * <p>玩家右键日记 → 服务端读物品 NBT → 发这个包。客户端收到就开界面，
 * 不需要额外的「请求」包（r48 的图鉴是请求式的，这里没必要绕一圈）。</p>
 */
public final class JournalPacket {
    private final CompoundTag clue;
    private final boolean tracked;

    public JournalPacket(JournalClue clue, boolean tracked) {
        this.clue = new CompoundTag();
        clue.writeTo(this.clue);
        this.tracked = tracked;
    }

    private JournalPacket(CompoundTag clue, boolean tracked) {
        this.clue = clue == null ? new CompoundTag() : clue;
        this.tracked = tracked;
    }

    public JournalClue clue() {
        return JournalClue.readFrom(this.clue);
    }

    /** 这条线索现在是不是正在被追踪。 */
    public boolean tracked() {
        return this.tracked;
    }

    public static void encode(JournalPacket packet, FriendlyByteBuf buffer) {
        buffer.writeNbt(packet.clue);
        buffer.writeBoolean(packet.tracked);
    }

    public static JournalPacket decode(FriendlyByteBuf buffer) {
        return new JournalPacket(buffer.readNbt(), buffer.readBoolean());
    }

    public static void handle(JournalPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> cn.blockforge.generated.tidebound.client.JournalClient.open(packet)));
        ctx.setPacketHandled(true);
    }
}
