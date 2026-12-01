package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.journal.ClueTracker;
import cn.blockforge.generated.tidebound.journal.JournalClue;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：在日记界面里点了「追踪 / 取消追踪」。
 *
 * <p>客户端<b>不</b>把自己手上的线索发回来 —— 服务端记得自己刚给这个玩家看过哪条
 * （{@link ClueTracker#remember}），只按那条来改。这样客户端就没法凭空造一条假线索，
 * 也不用担心玩家把日记放在箱子里的情况。</p>
 */
public final class JournalActionPacket {
    /** 切换这条线索的追踪状态。 */
    public static final byte ACTION_TOGGLE_TRACK = 0;

    private final byte action;

    public JournalActionPacket(byte action) {
        this.action = action;
    }

    public static void encode(JournalActionPacket packet, FriendlyByteBuf buffer) {
        buffer.writeByte(packet.action);
    }

    public static JournalActionPacket decode(FriendlyByteBuf buffer) {
        return new JournalActionPacket(buffer.readByte());
    }

    public static void handle(JournalActionPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
                return;
            }
            if (packet.action == ACTION_TOGGLE_TRACK) {
                JournalClue clue = ClueTracker.remembered(player);
                ClueTracker.toggle(player, clue);
                // 界面上的按钮文字要跟着变：把最新状态回一份
                ClueTracker.sync(player);
            }
        });
        ctx.setPacketHandled(true);
    }
}
