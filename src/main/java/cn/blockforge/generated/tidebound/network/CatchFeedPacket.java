package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.fish.FishCatchData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：刚钓上来一条鱼，屏幕上弹一张捕获卡片。
 *
 * <p>只发显示用的几个数（物种、重量、体长、品质、变种、是不是新图鉴记录），
 * 客户端按物种自己的模型画卡片，不传物品 NBT。</p>
 */
public final class CatchFeedPacket {
    private final int species;
    private final float weight;
    private final float length;
    private final int grade;
    private final int variant;
    private final boolean newRecord;

    public CatchFeedPacket(int species, float weight, float length, int grade, int variant,
                           boolean newRecord) {
        this.species = species;
        this.weight = weight;
        this.length = length;
        this.grade = grade;
        this.variant = variant;
        this.newRecord = newRecord;
    }

    /** 从一条鱼物品上打包。 */
    public static CatchFeedPacket of(net.minecraft.world.item.ItemStack fish, FishCatchData data,
                                     boolean newRecord) {
        return new CatchFeedPacket(data.getSpecies().ordinal(), data.getWeight(), data.getLengthCm(),
                data.getGrade().ordinal(), data.getVariant().ordinal(), newRecord);
    }

    public int getSpecies() {
        return this.species;
    }

    public float getWeight() {
        return this.weight;
    }

    public float getLength() {
        return this.length;
    }

    public int getGrade() {
        return this.grade;
    }

    public int getVariant() {
        return this.variant;
    }

    public boolean isNewRecord() {
        return this.newRecord;
    }

    public static void encode(CatchFeedPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.species);
        buffer.writeFloat(packet.weight);
        buffer.writeFloat(packet.length);
        buffer.writeVarInt(packet.grade);
        buffer.writeVarInt(packet.variant);
        buffer.writeBoolean(packet.newRecord);
    }

    public static CatchFeedPacket decode(FriendlyByteBuf buffer) {
        return new CatchFeedPacket(buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
    }

    public static void handle(CatchFeedPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> cn.blockforge.generated.tidebound.client.hud.CatchFeedOverlay.push(packet)));
        ctx.setPacketHandled(true);
    }
}
