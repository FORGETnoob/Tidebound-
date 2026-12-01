package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.fishing.FishingFight;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：钓鱼操作键（默认 R）现在是按下还是松开。
 *
 * <p>为什么不能只在客户端处理：泄力直接改变服务端的张力、体力、收线进度，
 * 客户端自己改本地数字既不可能（那些字段在服务端），也会变成作弊入口。
 * 所以客户端只负责「报告按键状态」，判定全在 {@link FishingFight} 里。</p>
 *
 * <p>包很小，只有一字节：</p>
 * <ul>
 *   <li>{@link #HOLD} —— 按住了。按下时发一次，之后每 10 tick 补发一次保活；</li>
 *   <li>{@link #RELEASE} —— 松开了。</li>
 * </ul>
 *
 * <p>服务端收到以后只是把 {@code lineHeld} 这个布尔量设一下，<b>设置几次结果都一样</b>，
 * 所以重复发包（按住时每 10 tick 的保活）不会让一次按键变成多次泄力；
 * 超过 25 tick 没收到保活就自动松开，客户端崩了或者网卡了也不会一直给鱼放线。</p>
 */
public final class FishingActionPacket {
    /** 松开了。 */
    public static final byte RELEASE = 0;
    /** 按住（也用作保活）。 */
    public static final byte HOLD = 1;

    private final byte action;

    public FishingActionPacket(byte action) {
        this.action = action;
    }

    public byte getAction() {
        return this.action;
    }

    public static void encode(FishingActionPacket packet, FriendlyByteBuf buffer) {
        buffer.writeByte(packet.action);
    }

    public static FishingActionPacket decode(FriendlyByteBuf buffer) {
        return new FishingActionPacket(buffer.readByte());
    }

    public static void handle(FishingActionPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        // getSender() 只能在网络线程上调，拿到玩家再切回服务端主线程
        ServerPlayer player = ctx.getSender();
        if (player != null) {
            boolean held = packet.action == HOLD;
            ctx.enqueueWork(() -> FishingFight.setLineHeld(player, held));
        }
        ctx.setPacketHandled(true);
    }
}
