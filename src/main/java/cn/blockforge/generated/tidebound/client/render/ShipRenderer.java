package cn.blockforge.generated.tidebound.client.render;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.client.model.ShipModel;
import cn.blockforge.generated.tidebound.client.model.ShipModelData;
import cn.blockforge.generated.tidebound.entity.ShipEntity;
import cn.blockforge.generated.tidebound.entity.ShipGeometry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 钓鱼艇的渲染。
 *
 * <p>船体贴图只有一张（{@code textures/entity/ship.png}），木头、金属、玻璃、绳索、
 * 灯光都在这一张图上分区画好，所以船体只需一批四边形，跑起来不费。</p>
 *
 * <p>船身姿态（上下起伏、转向外倾、船头抬起）由模型自己按速度和转向算，
 * 这里只负责把它摆到世界里的正确位置和朝向。</p>
 */
public class ShipRenderer extends EntityRenderer<ShipEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TideboundMod.MOD_ID, "textures/entity/ship.png");

    private final ShipModel model;

    public ShipRenderer(EntityRendererProvider.Context context) {
        super(context);
        // 网格直接从资源包里读：它是一整张闭合曲面，没法走 bakeLayer 那套方块烘焙
        this.model = new ShipModel(ShipModelData.load(context.getResourceManager()));
        this.shadowRadius = 1.6F;
    }

    @Override
    public ResourceLocation getTextureLocation(ShipEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(ShipEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // 模型朝 -Z（和原版实体模型一样的朝向约定），偏航角和原版一致

        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        // 模型原点在船体水线上，而实体原点（AABB 底面）静浮时在水面下方
        // MODEL_RENDER_OFFSET_Y 那么深 —— 所以先把模型整体抬高这么多，水线才落在水面上。
        // 只有这一处抬高：模型数据里不许再翻一次轴，ShipModel 里也不许再偏移一次。
        poseStack.translate(0.0D, ShipGeometry.MODEL_RENDER_OFFSET_Y, 0.0D);
        // 实体模型空间 Y 向下，翻一次
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        // 贴图只有一张，木头/金属/玻璃/绳索/灯都在上面分区画好，所以一批四边形就够
        this.model.setupAnim(entity, partialTick, entity.tickCount + partialTick);
        this.model.render(poseStack,
                buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),
                packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
