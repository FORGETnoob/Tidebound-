package cn.blockforge.generated.tidebound.client.render;

import cn.blockforge.generated.tidebound.client.model.Fish3DModel;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 活鱼的渲染器（r43 起是立体模型）。
 *
 * <p>水里的鱼不再是纸片，而是由身体、头、尾、背鳍、胸鳍拼出来的方块模型。
 * 几何数据来自 {@code assets/tidebound/fish_models.json}，每个物种一张 UV 贴图；
 * 渲染时按游速摆尾、按上下浮动抬头低头、按转弯侧倾，具体在
 * {@link Fish3DModel} 里。</p>
 */
public class FishRenderer extends EntityRenderer<LiveFishEntity> {
    public FishRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.16F;
    }

    @Override
    public ResourceLocation getTextureLocation(LiveFishEntity entity) {
        return Fish3DModel.textureOf(entity.getFishSpecies());
    }

    @Override
    public void render(LiveFishEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        // 河豚鼓起来的时候整条放大一圈（碰撞箱不动，只是看起来膨胀了）
        float scale = 1.0F + 0.85F * entity.inflate();
        Fish3DModel.render(poseStack, buffer, entity, entity.getFishSpecies(), entityYaw,
                partialTick, packedLight, scale);
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
