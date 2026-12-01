package cn.blockforge.generated.tidebound.client.render;

import cn.blockforge.generated.tidebound.client.model.Fish3DModel;
import cn.blockforge.generated.tidebound.entity.PiranhaEntity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 食人鱼的渲染。它固定用「食人鱼」这个物种的立体模型和贴图，
 * 和玩家钓上来的那条长得一模一样 —— 水里看见什么，钓上来就是什么。
 */
public class PiranhaRenderer extends EntityRenderer<PiranhaEntity> {
    public PiranhaRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.20F;
    }

    @Override
    public ResourceLocation getTextureLocation(PiranhaEntity entity) {
        return Fish3DModel.textureOf(FishSpecies.PIRANHA_FISH);
    }

    @Override
    public void render(PiranhaEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Fish3DModel.render(poseStack, buffer, entity, FishSpecies.PIRANHA_FISH, entityYaw,
                partialTick, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
