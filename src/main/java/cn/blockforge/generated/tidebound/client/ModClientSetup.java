package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.client.render.FishRenderer;
import cn.blockforge.generated.tidebound.client.render.HarpoonRenderer;
import cn.blockforge.generated.tidebound.client.render.PiranhaRenderer;
import cn.blockforge.generated.tidebound.client.render.ShipRenderer;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端初始化：实体渲染器。
 *
 * <p>r43 起鱼是立体模型：几何数据在 {@code fish_models.json} 里，客户端由
 * {@code Fish3DModel} 照着拼 {@code ModelPart}，所以这里依旧不需要注册任何
 * {@code LayerDefinition}（模型是第一次画到时按物种自己烘焙的）。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModClientSetup {
    private ModClientSetup() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.LIVE_FISH.get(), FishRenderer::new);
        event.registerEntityRenderer(ModEntities.PIRANHA.get(), PiranhaRenderer::new);
        event.registerEntityRenderer(ModEntities.HARPOON.get(), HarpoonRenderer::new);
        event.registerEntityRenderer(ModEntities.SHIP.get(), ShipRenderer::new);
    }
}
