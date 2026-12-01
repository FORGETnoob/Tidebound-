package cn.blockforge.generated.tidebound.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：这一竿现在到哪一步了。
 *
 * <p>r47 之前搏鱼的数值是塞在物品栏上方那行动作栏文字里的（{@code 张力 ███░░ 62%}），
 * 有两个绕不过去的毛病：</p>
 * <ol>
 *   <li>动作栏的文字是<b>服务端</b>拼的，服务端不知道玩家客户端把「泄力」键改成了什么，
 *       所以提示只能写死方向鍵或者干脆不写；</li>
 *   <li>文字条再怎么做也只有 8 个字符，看不出「安全区在哪」，玩家只能猜。</li>
 * </ol>
 *
 * <p>现在服务端只发状态数字（阶段、张力、安全区上下沿、体力、进度、鱼种），
 * 客户端拿自己的 {@code KeyMapping} 名字和这些数字画一块 HUD，键位永远和玩家设置一致。</p>
 *
 * <p>包很小（约 30 字节），搏鱼时每 2 tick 发一次，阶段切换时立刻补一发。</p>
 *
 * <p><b>r59</b>：带上这一竿的 {@link #getSessionId() session id} 和 {@link #isDebug() debug 标记}。
 * id 让客户端日志和服务端日志能对上号；debug 标记由服务端在调试开关打开时置位，
 * 客户端照着它决定要不要打「收到包 / HUD 阶段」的日志 —— 专用服务器上客户端本来
 * 拿不到服务端那个开关。</p>
 */
public final class FightStatePacket {
    /** 没在钓鱼，HUD 收起来。 */
    public static final byte STAGE_NONE = 0;
    /** 浮漂在水里等咬钩。 */
    public static final byte STAGE_WAITING = 1;
    /** 咬钩了，等提竿。 */
    public static final byte STAGE_BITING = 2;
    /** 正在搏鱼。 */
    public static final byte STAGE_FIGHTING = 3;
    /** 上鱼了（详细数据走捕获卡片）。 */
    public static final byte STAGE_CAUGHT = 4;
    /** 线断了。 */
    public static final byte STAGE_SNAP = 5;
    /** 鱼脱钩游走了。 */
    public static final byte STAGE_ESCAPE = 6;
    /** 拖太久超时。 */
    public static final byte STAGE_TIMEOUT = 7;
    /** 咬着钩的鱼等太久自己吐钩了。 */
    public static final byte STAGE_LOST_BITE = 8;
    /** r59：鱼快咬钩了（「有东西在靠近」），只在水下等待的最后几秒出现一次。 */
    public static final byte STAGE_APPROACH = 9;

    private static final byte FLAG_EXHAUSTED = 1;
    private static final byte FLAG_HELD = 2;
    private static final byte FLAG_DEBUG = 4;
    /** r71：这一竿是利维坦（0.8% 的传奇遭遇）。HUD 据此画专属提示、鱼竿据此加大受力。 */
    private static final byte FLAG_LEGENDARY = 8;

    private final byte stage;
    private final int species;
    /** 这一竿的会话 id（{@link cn.blockforge.generated.tidebound.fishing.FishingDebug#shortId}）。 */
    private final int sessionId;
    /** 服务端调试开关是否打开。 */
    private final boolean debug;
    private final float tension;
    private final float bandLow;
    private final float bandHigh;
    private final float stamina;
    private final float progress;
    private final boolean exhausted;
    private final boolean held;
    private final boolean legendary;

    public FightStatePacket(byte stage, int species, int sessionId, boolean debug, float tension,
                            float bandLow, float bandHigh, float stamina, float progress,
                            boolean exhausted, boolean held, boolean legendary) {
        this.stage = stage;
        this.species = species;
        this.sessionId = sessionId;
        this.debug = debug;
        this.tension = tension;
        this.bandLow = bandLow;
        this.bandHigh = bandHigh;
        this.stamina = stamina;
        this.progress = progress;
        this.exhausted = exhausted;
        this.held = held;
        this.legendary = legendary;
    }

    /** 只带阶段、不带数值的包（等待、开打、各种结束）。 */
    public static FightStatePacket stage(byte stage, int species) {
        return stage(stage, species, 0, false);
    }

    /** r59：带会话 id 的阶段包。 */
    public static FightStatePacket stage(byte stage, int species, int sessionId, boolean debug) {
        return stage(stage, species, sessionId, debug, false);
    }

    /** r71：阶段包也带「是不是利维坦」—— 咬钩、靠近这几段就要开始给提示。 */
    public static FightStatePacket stage(byte stage, int species, int sessionId, boolean debug,
                                         boolean legendary) {
        return new FightStatePacket(stage, species, sessionId, debug, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F,
                false, false, legendary);
    }

    public byte getStage() {
        return this.stage;
    }

    public int getSpecies() {
        return this.species;
    }

    /** 这一竿的会话 id；{@code 0} 表示没有（HUD 收起、或者不是钓鱼状态包）。 */
    public int getSessionId() {
        return this.sessionId;
    }

    /** 服务端要求客户端把收到的包写进日志。 */
    public boolean isDebug() {
        return this.debug;
    }

    /** 0–100。 */
    public float getTension() {
        return this.tension;
    }

    public float getBandLow() {
        return this.bandLow;
    }

    public float getBandHigh() {
        return this.bandHigh;
    }

    /** 0–1。 */
    public float getStamina() {
        return this.stamina;
    }

    /** 0–100。 */
    public float getProgress() {
        return this.progress;
    }

    public boolean isExhausted() {
        return this.exhausted;
    }

    /** 服务端记录的「玩家正按住泄力键」。HUD 用它给按键提示加高亮。 */
    public boolean isHeld() {
        return this.held;
    }

    /**
     * r71：这一竿是利维坦。
     *
     * <p>服务端判定、服务端下发，客户端只读这一位来决定「画的字」和「竿子弯多少」，
     * 不做任何抽取 —— 概率始终只有服务端 {@code FishDrops.roll} 那一次。</p>
     */
    public boolean isLegendary() {
        return this.legendary;
    }

    public static void encode(FightStatePacket packet, FriendlyByteBuf buffer) {
        buffer.writeByte(packet.stage);
        buffer.writeVarInt(packet.species);
        // r59：会话 id + debug 标记
        buffer.writeInt(packet.sessionId);
        buffer.writeFloat(packet.tension);
        buffer.writeFloat(packet.bandLow);
        buffer.writeFloat(packet.bandHigh);
        buffer.writeFloat(packet.stamina);
        buffer.writeFloat(packet.progress);
        byte flags = 0;
        if (packet.exhausted) {
            flags |= FLAG_EXHAUSTED;
        }
        if (packet.held) {
            flags |= FLAG_HELD;
        }
        if (packet.debug) {
            flags |= FLAG_DEBUG;
        }
        if (packet.legendary) {
            flags |= FLAG_LEGENDARY;
        }
        buffer.writeByte(flags);
    }

    public static FightStatePacket decode(FriendlyByteBuf buffer) {
        byte stage = buffer.readByte();
        int species = buffer.readVarInt();
        int sessionId = buffer.readInt();
        float tension = buffer.readFloat();
        float bandLow = buffer.readFloat();
        float bandHigh = buffer.readFloat();
        float stamina = buffer.readFloat();
        float progress = buffer.readFloat();
        byte flags = buffer.readByte();
        return new FightStatePacket(stage, species, sessionId, (flags & FLAG_DEBUG) != 0, tension,
                bandLow, bandHigh, stamina, progress,
                (flags & FLAG_EXHAUSTED) != 0, (flags & FLAG_HELD) != 0,
                (flags & FLAG_LEGENDARY) != 0);
    }

    public static void handle(FightStatePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> cn.blockforge.generated.tidebound.client.hud.FishingHudClient.receive(packet)));
        ctx.setPacketHandled(true);
    }
}
