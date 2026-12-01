package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.client.GuideBookClient;
import cn.blockforge.generated.tidebound.guide.GuideRecipe;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：一整份教程书数据。
 *
 * <p>两样东西：</p>
 * <ol>
 *   <li><b>配方</b>——从服务端 {@code RecipeManager} 现读的真实配方（见
 *       {@link cn.blockforge.generated.tidebound.guide.GuideRecipeBook}）；</li>
 *   <li><b>收集进度</b>——每种鱼钓到过几条，给鱼类图鉴页画小勾和进度条用。
 *       按 {@link cn.blockforge.generated.tidebound.item.FishSpecies#values()} 的枚举顺序发，
 *       和 {@link FishipediaPacket} 一样不带物种 id。</li>
 * </ol>
 */
public final class GuideDataPacket {
    private final List<GuideRecipe> recipes;
    private final int[] caught;

    public GuideDataPacket(List<GuideRecipe> recipes, int[] caught) {
        this.recipes = recipes;
        this.caught = caught;
    }

    public List<GuideRecipe> getRecipes() {
        return this.recipes;
    }

    public int[] getCaught() {
        return this.caught;
    }

    public static void encode(GuideDataPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.recipes.size());
        for (GuideRecipe recipe : packet.recipes) {
            recipe.encode(buffer);
        }
        buffer.writeVarInt(packet.caught.length);
        for (int value : packet.caught) {
            buffer.writeVarInt(Math.max(0, value));
        }
    }

    public static GuideDataPacket decode(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        List<GuideRecipe> recipes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            recipes.add(GuideRecipe.decode(buffer));
        }
        int species = buffer.readVarInt();
        int[] caught = new int[species];
        for (int i = 0; i < species; i++) {
            caught[i] = buffer.readVarInt();
        }
        return new GuideDataPacket(recipes, caught);
    }

    public static void handle(GuideDataPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> GuideBookClient.receive(packet)));
        ctx.setPacketHandled(true);
    }
}
