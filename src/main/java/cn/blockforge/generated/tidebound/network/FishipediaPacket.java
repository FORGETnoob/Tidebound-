package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.codex.Codex;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：一个人的完整图鉴快照。
 *
 * <p>按 {@link FishSpecies#values()} 的顺序逐条发，所以客户端不需要再带物种 id，
 * 两边顺序一致就行（枚举顺序是存档兼容锚点，不能乱动）。</p>
 *
 * <p>带的是图鉴上真正会显示的那几项：钓到几条、最大重量、最长体长、最好品级、
 * 见过哪些稀有变种、有没有击杀过活的、用哪种鱼饵钓到过、第一次钓到的时间。</p>
 */
public final class FishipediaPacket {
    private final int found;
    private final int[] counts;
    private final float[] weights;
    private final float[] lengths;
    private final int[] grades;
    private final int[] variants;
    private final boolean[] killed;
    private final boolean[] baits;
    private final long[] firstCaught;
    /** r48：生态研究解锁位（捕获 / 观察 / 声呐 / 养殖 / 展示）。 */
    private final int[] ecoMasks;
    /** r48：有没有养过。 */
    private final boolean[] kept;
    /** r48：第一次见到的生物群系。 */
    private final String[] biomes;

    public FishipediaPacket(int found, int[] counts, float[] weights, float[] lengths, int[] grades,
                            int[] variants, boolean[] killed, boolean[] baits, long[] firstCaught,
                            int[] ecoMasks, boolean[] kept, String[] biomes) {
        this.found = found;
        this.counts = counts;
        this.weights = weights;
        this.lengths = lengths;
        this.grades = grades;
        this.variants = variants;
        this.killed = killed;
        this.baits = baits;
        this.firstCaught = firstCaught;
        this.ecoMasks = ecoMasks;
        this.kept = kept;
        this.biomes = biomes;
    }

    /** 从玩家存档里现算一份。 */
    public static FishipediaPacket of(ServerPlayer player) {
        FishSpecies[] all = FishSpecies.values();
        int[] counts = new int[all.length];
        float[] weights = new float[all.length];
        float[] lengths = new float[all.length];
        int[] grades = new int[all.length];
        int[] variants = new int[all.length];
        boolean[] killed = new boolean[all.length];
        boolean[] baits = new boolean[all.length];
        long[] firstCaught = new long[all.length];
        int[] ecoMasks = new int[all.length];
        boolean[] kept = new boolean[all.length];
        String[] biomes = new String[all.length];
        int found = 0;
        for (int i = 0; i < all.length; i++) {
            FishSpecies species = all[i];
            counts[i] = Codex.count(player, species);
            weights[i] = Codex.maxWeight(player, species);
            lengths[i] = Codex.maxLength(player, species);
            grades[i] = Codex.bestGrade(player, species).ordinal();
            variants[i] = Codex.variantMask(player, species);
            killed[i] = Codex.killed(player, species);
            baits[i] = Codex.baitKnown(player, species);
            firstCaught[i] = Codex.firstCaught(player, species);
            ecoMasks[i] = Codex.ecoMask(player, species);
            kept[i] = Codex.kept(player, species);
            biomes[i] = Codex.firstBiome(player, species);
            // r71：图鉴只认「真的钓上来过」。杀过活鱼只算野外目睹，不推进已发现数。
            if (counts[i] > 0) {
                found++;
            }
        }
        return new FishipediaPacket(found, counts, weights, lengths, grades, variants, killed, baits,
                firstCaught, ecoMasks, kept, biomes);
    }

    public int getFound() {
        return this.found;
    }

    public int[] getCounts() {
        return this.counts;
    }

    public float[] getWeights() {
        return this.weights;
    }

    public float[] getLengths() {
        return this.lengths;
    }

    public int[] getGrades() {
        return this.grades;
    }

    public int[] getVariants() {
        return this.variants;
    }

    public boolean[] getKilled() {
        return this.killed;
    }

    public boolean[] getBaits() {
        return this.baits;
    }

    public long[] getFirstCaught() {
        return this.firstCaught;
    }

    public int[] getEcoMasks() {
        return this.ecoMasks;
    }

    public boolean[] getKept() {
        return this.kept;
    }

    public String[] getBiomes() {
        return this.biomes;
    }

    public static void encode(FishipediaPacket packet, FriendlyByteBuf buffer) {
        int n = packet.counts.length;
        buffer.writeVarInt(packet.found);
        buffer.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            buffer.writeVarInt(packet.counts[i]);
            buffer.writeFloat(packet.weights[i]);
            buffer.writeFloat(packet.lengths[i]);
            buffer.writeVarInt(packet.grades[i]);
            buffer.writeVarInt(packet.variants[i]);
            buffer.writeBoolean(packet.killed[i]);
            buffer.writeBoolean(packet.baits[i]);
            buffer.writeLong(packet.firstCaught[i]);
            buffer.writeVarInt(packet.ecoMasks[i]);
            buffer.writeBoolean(packet.kept[i]);
            buffer.writeUtf(packet.biomes[i] == null ? "" : packet.biomes[i], 96);
        }
    }

    public static FishipediaPacket decode(FriendlyByteBuf buffer) {
        int found = buffer.readVarInt();
        int n = buffer.readVarInt();
        int[] counts = new int[n];
        float[] weights = new float[n];
        float[] lengths = new float[n];
        int[] grades = new int[n];
        int[] variants = new int[n];
        boolean[] killed = new boolean[n];
        boolean[] baits = new boolean[n];
        long[] firstCaught = new long[n];
        int[] ecoMasks = new int[n];
        boolean[] kept = new boolean[n];
        String[] biomes = new String[n];
        for (int i = 0; i < n; i++) {
            counts[i] = buffer.readVarInt();
            weights[i] = buffer.readFloat();
            lengths[i] = buffer.readFloat();
            grades[i] = buffer.readVarInt();
            variants[i] = buffer.readVarInt();
            killed[i] = buffer.readBoolean();
            baits[i] = buffer.readBoolean();
            firstCaught[i] = buffer.readLong();
        }
        return new FishipediaPacket(found, counts, weights, lengths, grades, variants, killed, baits,
                firstCaught, ecoMasks, kept, biomes);
    }

    public static void handle(FishipediaPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> cn.blockforge.generated.tidebound.client.FishipediaClient.open(packet)));
        ctx.setPacketHandled(true);
    }
}
