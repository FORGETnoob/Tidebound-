package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.RodTier;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.pipeline.QuadBakingVertexConsumer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 「会弯的鱼竿」的几何部分：把鱼竿贴图拆成一个个像素，按当前张力把竿尖掰下去。
 *
 * <p>r52 的做法是在 {@code RenderHandEvent} 里自己画一片像素、然后取消整个手部渲染。
 * 那样会连玩家的手臂一起取消掉 —— r53 起因右手消失就是这么来的。
 * 现在改走物品模型这条路：{@link BentRodModel} 包住原版烘焙好的鱼竿模型，
 * 只在第一/第三人称手持时换成这里生成的弯曲四边形，手臂交给原版正常画。</p>
 *
 * <p>坐标是物品模型的真实单位：<b>一到十六像素对应 0~1</b>，不是 0~16。
 * r52 写成 0~16，等于把鱼竿画到了十六格长、z 在 7.5 格的前方，
 * 所以玩家眼里鱼竿「不见了」。这里所有数字都已经除以 16。</p>
 *
 * <p>像素表按贴图缓存，换资源包/贴图重载才重新扫一遍；每帧只重算顶点位置。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RodBendingRenderer {
    /** 弯曲 1.0 时竿尖下沉多少（格）。6 像素 = 0.375 格，正好是半根竿的长度。 */
    private static final float BEND_DEPTH = 6.0F / 16.0F;
    /** 原版 item/generated 的前后两个面所在的 z（7.5/16 和 8.5/16）。 */
    private static final float FRONT_Z = 7.5F / 16.0F;
    private static final float BACK_Z = 8.5F / 16.0F;

    private static final Map<ResourceLocation, int[]> PIXEL_CACHE = new HashMap<>();

    private RodBendingRenderer() {
    }

    // ------------------------------------------------------------------
    // 模型包装：把六把鱼竿的烘焙模型换成长弯竿
    // ------------------------------------------------------------------

    /**
     * 每次模型烘焙完成后，把六把鱼竿的物品模型套一层 {@link BentRodModel}。
     *
     * <p>只动我们自己命名空间下的 {@code item/xxx_fishing_rod}，而且套的是
     * <b>烘焙结果</b>：资源包换了鱼竿模型/贴图，弯曲的也是资源包那一份。
     * 找不到模型就跳过、记一条日志，鱼竿退回原版画法，不会崩。</p>
     */
    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, BakedModel> models = event.getModels();
        int wrapped = 0;
        for (RodTier tier : RodTier.values()) {
            if (tier == RodTier.VANILLA) {
                // 原版钓竿在抛竿时会切到 fishing_rod_cast 这个覆盖模型，
                // 逐像素弯曲接不上，保持原版渲染
                continue;
            }
            String path = "item/" + tier.getId() + "_fishing_rod";
            ResourceLocation plain = new ResourceLocation(TideboundMod.MOD_ID, path);
            // 先精确找「物品模型」那一份（xxx#inventory）
            int before = wrapped;
            ModelResourceLocation inventory = new ModelResourceLocation(plain, "inventory");
            BakedModel exact = models.get(inventory);
            if (exact != null) {
                models.put(inventory, new BentRodModel(exact));
                wrapped++;
            } else {
                // 没有的话按路径扫一遍，兼容别的写法（例如只有普通 ResourceLocation 键）
                for (Map.Entry<ResourceLocation, BakedModel> entry : new ArrayList<>(models.entrySet())) {
                    ResourceLocation key = entry.getKey();
                    if (key.getNamespace().equals(TideboundMod.MOD_ID) && key.getPath().equals(path)
                            && entry.getValue() != null) {
                        models.put(key, new BentRodModel(entry.getValue()));
                        wrapped++;
                    }
                }
            }
            if (wrapped == before) {
                TideboundMod.LOGGER.warn("[rod] 找不到 {} 的烘焙模型，这把竿保持原版渲染", path);
            }
        }
        TideboundMod.LOGGER.info("[rod] 已接管 {} 把鱼竿的手持弯曲渲染", wrapped);
    }

    // ------------------------------------------------------------------
    // 像素几何
    // ------------------------------------------------------------------

    /** 把一个贴图里的不透明像素拼成会弯的四边形。拿不到像素就返回空表（调用方回退原版）。 */
    static List<BakedQuad> bentQuads(TextureAtlasSprite sprite, float bend) {
        int[] pixels = pixelsOf(sprite);
        if (pixels.length == 0) {
            return List.of();
        }
        SpriteContents contents = sprite.contents();
        float width = Math.max(1, contents.width());
        float height = Math.max(1, contents.height());
        List<BakedQuad> quads = new ArrayList<>(pixels.length);
        // 一个 builder 复用到底：每凑满四个顶点它自己会把四边形交出去然后清空
        QuadBakingVertexConsumer builder = new QuadBakingVertexConsumer(quads::add);
        builder.setSprite(sprite);
        builder.setTintIndex(-1);
        builder.setShade(true);
        for (int i = 0; i < pixels.length; i += 2) {
            addPixel(builder, sprite, pixels[i], pixels[i + 1], width, height, bend);
        }
        return quads;
    }

    /**
     * 一个像素 = 一张小四边形。四个角各算各的弯曲量，所以整根竿顺着抛物线弯，
     * 而不是整块平移。前后两面都画，侧着看也不会缺一半。
     */
    private static void addPixel(QuadBakingVertexConsumer builder, TextureAtlasSprite sprite, int px, int py,
                                 float width, float height, float bend) {
        float sx = 1.0F / width;
        float sy = 1.0F / height;
        float x0 = px * sx;
        float x1 = (px + 1.0F) * sx;
        // 贴图 y 向下、模型 y 向上：模型 y = 1 - 贴图 y
        float top = 1.0F - py * sy;
        float bottom = 1.0F - (py + 1.0F) * sy;
        float bendA = curve(x0, bend);
        float bendB = curve(x1, bend);
        float aY = top + bendA;
        float bY = top + bendB;
        float cY = bottom + bendB;
        float dY = bottom + bendA;
        float u0 = sprite.getU(px);
        float u1 = sprite.getU(px + 1);
        float v0 = sprite.getV(py);
        float v1 = sprite.getV(py + 1);

        // 正面朝 -z
        quad(builder, Direction.NORTH, FRONT_Z, -1.0F,
                x0, aY, u0, v0, x1, bY, u1, v0, x1, cY, u1, v1, x0, dY, u0, v1);
        // 背面朝 +z（顶点反着绕，法线朝外）
        quad(builder, Direction.SOUTH, BACK_Z, 1.0F,
                x1, bY, u1, v0, x0, aY, u0, v0, x0, dY, u0, v1, x1, cY, u1, v1);
    }

    /** 越靠竿尖（x 越大）弯得越多，二次曲线比线性更像真竿。 */
    private static float curve(float x, float bend) {
        float t = Math.max(0.0F, Math.min(1.0F, x));
        return -bend * BEND_DEPTH * t * t;
    }

    private static void quad(QuadBakingVertexConsumer builder, Direction direction, float z, float nz,
                             float x0, float y0, float u0, float v0,
                             float x1, float y1, float u1, float v1,
                             float x2, float y2, float u2, float v2,
                             float x3, float y3, float u3, float v3) {
        builder.setDirection(direction);
        vertex(builder, x0, y0, z, u0, v0, nz);
        vertex(builder, x1, y1, z, u1, v1, nz);
        vertex(builder, x2, y2, z, u2, v2, nz);
        vertex(builder, x3, y3, z, u3, v3, nz);
    }

    private static void vertex(QuadBakingVertexConsumer builder, float x, float y, float z,
                               float u, float v, float nz) {
        builder.vertex(x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .uv2(0, 0)
                .normal(0.0F, 0.0F, nz)
                .endVertex();
    }

    /**
     * 从物品模型里找贴图。
     *
     * <p>只认「平铺贴图」的模型：找一个四边形取它的 sprite。资源包换成别的模型
     * （比如真正的三维竿）时这里会拿不到 sprite，调用方就退回原版渲染。</p>
     */
    @Nullable
    static TextureAtlasSprite spriteOf(@Nullable BakedModel model) {
        if (model == null || model.isCustomRenderer()) {
            return null;
        }
        RandomSource random = RandomSource.create(42L);
        List<BakedQuad> quads = model.getQuads(null, null, random);
        if (quads.isEmpty() || quads.get(0) == null) {
            for (Direction direction : Direction.values()) {
                quads = model.getQuads(null, direction, random);
                if (!quads.isEmpty() && quads.get(0) != null) {
                    break;
                }
            }
        }
        if (quads.isEmpty() || quads.get(0) == null) {
            return null;
        }
        return quads.get(0).getSprite();
    }

    /** 按贴图缓存不透明像素坐标（x, y 交替存放），换贴图时自动重扫。 */
    private static int[] pixelsOf(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        ResourceLocation key = contents.name();
        int[] cached = PIXEL_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int width = contents.width();
        int height = contents.height();
        List<Integer> found = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!contents.isTransparent(0, x, y)) {
                    found.add(x);
                    found.add(y);
                }
            }
        }
        int[] pixels = new int[found.size()];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = found.get(i);
        }
        PIXEL_CACHE.put(key, pixels);
        return pixels;
    }

    /** 资源包重载/图集重建后清掉缓存，否则会沿用旧贴图的像素表。 */
    @SubscribeEvent
    public static void onStitch(TextureStitchEvent.Post event) {
        if (net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS.equals(event.getAtlas().location())) {
            PIXEL_CACHE.clear();
        }
    }
}
