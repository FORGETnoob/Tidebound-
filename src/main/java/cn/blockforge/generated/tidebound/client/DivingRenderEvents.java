package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import cn.blockforge.generated.tidebound.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class DivingRenderEvents {
    private static final ResourceLocation ARMOR = TideboundMod.id("textures/models/armor/tidebound_diving_layer_1.png");
    private static final ResourceLocation PACK = TideboundMod.id("textures/models/armor/tidebound_tank_pack.png");
    private static final ModelPart PARTS = bakeParts();

    private DivingRenderEvents() {}

    @Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Layers {
        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new TankLayer(renderer));
            }
        }
    }

    @SubscribeEvent
    public static void renderSleeve(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        if (player.isSpectator() || player.isInvisible()
                || !player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.DIVING_SUIT.get())) return;
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        boolean slim = "slim".equals(player.getModelName());
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate((right ? -5 : 5) / 16F, (slim ? 2.5F : 2F) / 16F, 0);
        if (slim) {
            float inner = (right ? 1 : -1) / 16F;
            pose.translate(inner, 0, 0);
            pose.scale(0.75F, 1, 1);
            pose.translate(-inner, 0, 0);
        }
        PARTS.getChild(right ? "right_sleeve" : "left_sleeve").render(pose,
                event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(ARMOR)),
                event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static ModelPart bakeParts() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("rack", CubeListBuilder.create()
                .texOffs(38, 0).addBox(-3, 1, 2.97F, 6, 8, 1)
                .texOffs(38, 10).addBox(-2, 2, 3.96F, 4, 2, 1), PartPose.ZERO);
        root.addOrReplaceChild("cylinder", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2, 2, 4, 4, 8, 3)
                .texOffs(16, 0).addBox(-1.5F, 1, 4.5F, 3, 1, 2)
                .texOffs(16, 4).addBox(-1.5F, 10, 4.5F, 3, 1, 2)
                .texOffs(28, 0).addBox(-1, 0, 5, 2, 1, 1)
                .texOffs(0, 14).addBox(-2.5F, 3, 3.6F, 5, 1, 4)
                .texOffs(0, 21).addBox(-2.5F, 8, 3.6F, 5, 1, 4), PartPose.ZERO);
        root.addOrReplaceChild("hose", CubeListBuilder.create().texOffs(54, 0)
                .addBox(-0.5F, 0, -0.5F, 1, 1, 1), PartPose.ZERO);
        root.addOrReplaceChild("right_sleeve", CubeListBuilder.create().texOffs(40, 16)
                .addBox(-3, -2, -2, 4, 12, 4, new CubeDeformation(0.8F)), PartPose.ZERO);
        root.addOrReplaceChild("left_sleeve", CubeListBuilder.create().texOffs(40, 16).mirror()
                .addBox(-1, -2, -2, 4, 12, 4, new CubeDeformation(0.8F)), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    private static final class TankLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private TankLayer(PlayerRenderer renderer) { super(renderer); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
            var suit = player.getItemBySlot(EquipmentSlot.CHEST);
            if (!suit.is(ModItems.DIVING_SUIT.get()) || player.isInvisible()) return;
            var parent = getParentModel();
            if (!parent.body.visible) return;
            boolean installed = !OxygenTankItem.installedTank(suit).isEmpty();
            VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(PACK));
            pose.pushPose();
            parent.body.translateAndRotate(pose);
            PARTS.getChild("rack").render(pose, vertices, light, OverlayTexture.NO_OVERLAY);
            if (installed) PARTS.getChild("cylinder").render(pose, vertices, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            if (!installed || !parent.head.visible
                    || !player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.DIVING_HELMET.get())) return;

            // The fixed sections are transformed by their own bones. The flexible middle joins them.
            Vector3f valve = transform(parent.body, 0, 0.1F, 5.5F);
            Vector3f rail = transform(parent.body, 2.7F, -2.3F, 6.2F);
            Vector3f back = transform(parent.head, 5.1F, -2.4F, 5.25F);
            Vector3f side = transform(parent.head, 5.1F, -2.4F, 1.1F);
            Vector3f intake = transform(parent.head, 4.9F, -2.4F, 1.1F);
            hose(pose, vertices, light, valve, rail);
            hose(pose, vertices, light, rail, back);
            hose(pose, vertices, light, back, side);
            hose(pose, vertices, light, side, intake);
        }
    }

    private static Vector3f transform(ModelPart part, float x, float y, float z) {
        PoseStack local = new PoseStack();
        part.translateAndRotate(local);
        return local.last().pose().transformPosition(new Vector3f(x / 16F, y / 16F, z / 16F));
    }

    private static void hose(PoseStack pose, VertexConsumer vertices, int light, Vector3f start, Vector3f end) {
        Vector3f delta = new Vector3f(end).sub(start);
        float length = delta.length();
        if (length < 0.001F) return;
        pose.pushPose();
        pose.translate(start.x, start.y, start.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, delta.x / length, delta.y / length, delta.z / length));
        pose.translate(0, -0.008, 0);
        pose.scale(0.75F, length * 16 + 0.256F, 0.75F);
        PARTS.getChild("hose").render(pose, vertices, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
