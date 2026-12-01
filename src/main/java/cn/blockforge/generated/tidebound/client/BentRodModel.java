package cn.blockforge.generated.tidebound.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 包住鱼竿原版烘焙模型的壳子，只在「手持」的显示场合换成弯曲版本。
 *
 * <p>为什么不用 {@code BlockEntityWithoutLevelRenderer}：那条路要整个物品模型改成
 * {@code builtin/entity}，之后 GUI 图标、物品展示框、掉落物、三视角全都得自己重画一遍，
 * 一旦漏一个场合鱼竿就直接隐身，资源包换了贴图也没有回退。走 {@link BakedModelWrapper}
 * 则只改几何：GUI、掉落物、展示框、第三人称全都还是原版那套，只是手持时顶点被掰弯。</p>
 *
 * <p>关键钩子是 Forge 的 {@code applyTransform(ItemDisplayContext, ...)}：原版
 * {@code ItemRenderer} 每画一次物品都会带着「这一帧是第几人称、哪只手」来问一句，
 * 我们正好在这个时刻判断要不要弯、弯多少。手臂完全没被碰，
 * 所以不会再出现 r52 那种「抬手看不见手」的问题。</p>
 */
final class BentRodModel extends BakedModelWrapper<BakedModel> {
    /** 烘焙时就取好贴图，渲染时不再碰模型；取不到说明不是平铺贴图模型。 */
    @Nullable
    private final TextureAtlasSprite sprite;
    /** 烘焙时就判断一次能不能掰：立体模型、自定义渲染器都不参与。 */
    private final boolean flat;

    BentRodModel(BakedModel originalModel) {
        super(originalModel);
        this.sprite = RodBendingRenderer.spriteOf(originalModel);
        this.flat = isFlat(originalModel);
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        // 先把原版的显示变换照常套到 pose 上（GUI、掉落物的缩放和旋转都在这里）
        BakedModel plain = this.originalModel.applyTransform(context, pose, leftHand);
        if (!isHand(context) || this.sprite == null || !this.flat) {
            return plain;
        }
        // 弯曲量每帧从实际钓鱼状态算，不是循环播放的固定动画
        float bend = RodPoseClient.bend();
        return new BentPass(this.originalModel, this.sprite, bend);
    }

    /**
     * 只有「16×16 平铺贴图」的模型能逐像素掰弯。
     *
     * <p>资源包把鱼竿换成真正的立体模型时，四边形按六个方向分布、贴图也不止一张，
     * 硬掰会画错，所以这种情况直接返回原模型，让它按原版正常渲染 —— 这就是回退。</p>
     */
    private static boolean isFlat(BakedModel model) {
        if (model.isCustomRenderer()) {
            return false;
        }
        RandomSource random = RandomSource.create(42L);
        if (model.getQuads(null, null, random).isEmpty()) {
            return false;
        }
        for (Direction direction : Direction.values()) {
            if (!model.getQuads(null, direction, RandomSource.create(42L)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** 第一人称和第三人称都算「手持」：两种视角都要能看见竿身弯。 */
    private static boolean isHand(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }

    /** 真正交出弯曲四边形的那一层：除了几何，其它全部交回原模型。 */
    private static final class BentPass extends BakedModelWrapper<BakedModel> {
        private final TextureAtlasSprite sprite;
        private final float bend;
        @Nullable
        private List<BakedQuad> quads;

        BentPass(BakedModel originalModel, TextureAtlasSprite sprite, float bend) {
            super(originalModel);
            this.sprite = sprite;
            this.bend = bend;
        }

        @Override
        @NotNull
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand) {
            if (side != null) {
                // 平铺的物品模型所有面都在「无人向」那一组里
                return List.of();
            }
            if (this.quads == null) {
                this.quads = RodBendingRenderer.bentQuads(this.sprite, this.bend);
            }
            return this.quads;
        }

        @Override
        @NotNull
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                        @NotNull net.minecraftforge.client.model.data.ModelData data,
                                        @Nullable RenderType renderType) {
            return getQuads(state, side, rand);
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            // 别把原模型的 pass 递出去，否则原版那张不弯的平面会被再画一遍
            return List.of(this);
        }

        /** 万一有人再问一次变换，套完还返回自己，别把弯曲几何弄丢。 */
        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            this.originalModel.applyTransform(context, pose, leftHand);
            return this;
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return List.of(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        }
    }
}
