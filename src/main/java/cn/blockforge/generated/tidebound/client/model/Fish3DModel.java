package cn.blockforge.generated.tidebound.client.model;

import cn.blockforge.generated.tidebound.fish.FishModels;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 把 {@link FishModels} 里的方块数据拼成原版 {@link ModelPart} 层级，并按游速做动画。
 *
 * <p>每种鱼的模型只在第一次画到的时候烘焙一次，之后所有同种鱼共用同一套 ModelPart
 * （和原版生物模型一样）。每次渲染都把各部件转角按当前速度和相位重新算一遍，
 * 所以两条同种的鱼同时游不会互相串动作。</p>
 *
 * <p>坐标：模型空间 1 格 = 16 像素、Y 向下、鱼头朝 -Z；渲染时先用
 * {@code scale(-1, -1, 1)} 翻到世界的 Y 向上，再按实体朝向旋转 —— 和原版
 * {@code LivingEntityRenderer} 的做法一致，所以法线和面朝向都是对的。</p>
 */
public final class Fish3DModel {
    private static final Map<FishSpecies, Fish3DModel> CACHE = new EnumMap<>(FishSpecies.class);

    private final ResourceLocation texture;
    private final List<ModelPart> roots;
    private final List<Bound> animated;
    /** 根身体和头：r49 的「身体轻微摆动 / 头保持朝向」加在这两个部件上。 */
    private final ModelPart body;
    private final ModelPart head;
    /** 这条鱼的动画风格（来自模型的 template 名）。 */
    private final Style style;
    private final float length;
    private final float height;

    /** 不同体型的鱼游起来该有不同节奏（r49）。 */
    private enum Style {
        /** 普通鱼：尾鳍摆、身体轻扭。 */
        STANDARD(1.0F, 1.0F),
        /** 鲨鱼：身体和尾部一起发力，摆幅大、频率低。 */
        SHARK(1.18F, 0.82F),
        /** 鳗鱼：连续波浪，摆幅更大。 */
        LONG(1.35F, 0.9F),
        /** 海马：身体稳定，全靠小鳍。 */
        SEAHORSE(0.45F, 1.15F),
        /** 河豚 / 圆胖鱼：慢慢晃。 */
        ROUND(0.7F, 0.75F),
        /** 比目鱼：贴着底轻轻摆。 */
        FLAT(0.8F, 0.85F),
        /** 深海软塌鱼：缓慢。 */
        DEEP(0.65F, 0.6F);

        private final float amplitude;
        private final float rate;

        Style(float amplitude, float rate) {
            this.amplitude = amplitude;
            this.rate = rate;
        }
    }

    private Fish3DModel(ResourceLocation texture, List<ModelPart> roots, List<Bound> animated,
                        ModelPart body, ModelPart head, Style style, float length, float height) {
        this.texture = texture;
        this.roots = roots;
        this.animated = animated;
        this.body = body;
        this.head = head;
        this.style = style;
        this.length = length;
        this.height = height;
    }

    /** 一根带若干段动画的部件。 */
    private record Bound(ModelPart part, List<FishModels.Anim> anim) {
    }

    public static Fish3DModel of(FishSpecies species) {
        Fish3DModel cached = CACHE.get(species);
        if (cached != null) {
            return cached;
        }
        Fish3DModel baked = bake(species);
        CACHE.put(species, baked);
        return baked;
    }

    /** 渲染器取贴图用（不要为空，空 ResourceLocation 会让渲染直接崩）。 */
    public static ResourceLocation textureOf(FishSpecies species) {
        return of(species).texture;
    }

    /** 模型在水里的实际长度（方块），剔除盒用。 */
    public float length() {
        return this.length;
    }

    /** 模型的实际高度（方块），决定鱼该摆在碰撞箱的什么位置。 */
    public float height() {
        return this.height;
    }

    private static Fish3DModel bake(FishSpecies species) {
        FishModels.Model model = FishModels.get(species);
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition rootDef = mesh.getRoot();
        Map<String, PartDefinition> defs = new HashMap<>();
        for (FishModels.Part part : model.parts()) {
            PartDefinition parent = part.parent() == null ? rootDef : defs.get(part.parent());
            if (parent == null) {
                // 父部件没写或顺序不对：挂到根上，至少还能画出来
                parent = rootDef;
            }
            CubeListBuilder cubes = CubeListBuilder.create();
            for (FishModels.Cube cube : part.cubes()) {
                cubes.texOffs(cube.u(), cube.v())
                        .addBox(cube.x(), cube.y(), cube.z(), cube.width(), cube.height(), cube.depth());
            }
            defs.put(part.name(), parent.addOrReplaceChild(part.name(), cubes,
                    PartPose.offset(part.pivotX(), part.pivotY(), part.pivotZ())));
        }
        ModelPart bakedRoot = LayerDefinition.create(mesh, model.texWidth(), model.texHeight()).bakeRoot();

        // 根部件直接画；子部件跟着父部件一起画，不用单独列出来
        List<ModelPart> roots = new ArrayList<>();
        Map<String, ModelPart> parts = new HashMap<>();
        for (FishModels.Part part : model.parts()) {
            ModelPart parentPart = part.parent() == null ? null : parts.get(part.parent());
            ModelPart bakedPart = parentPart == null ? bakedRoot.getChild(part.name())
                    : parentPart.getChild(part.name());
            if (bakedPart == null) {
                continue;
            }
            parts.put(part.name(), bakedPart);
            if (part.parent() == null) {
                roots.add(bakedPart);
            }
        }

        List<Bound> animated = new ArrayList<>();
        for (FishModels.Part part : model.parts()) {
            ModelPart bakedPart = parts.get(part.name());
            if (bakedPart != null && !part.anim().isEmpty()) {
                animated.add(new Bound(bakedPart, part.anim()));
            }
        }
        ResourceLocation texture = ResourceLocation.tryParse(model.texture());
        if (texture == null) {
            texture = new ResourceLocation(FishModels.FALLBACK_TEXTURE);
        }
        return new Fish3DModel(texture, List.copyOf(roots), List.copyOf(animated),
                parts.get("body"), parts.get("head"), styleOf(model.template()),
                model.length(), model.height());
    }

    /** 模型数据里的 template 名 → 动画风格。 */
    private static Style styleOf(String template) {
        if (template == null) {
            return Style.STANDARD;
        }
        return switch (template) {
            case "shark" -> Style.SHARK;
            case "long" -> Style.LONG;
            case "seahorse" -> Style.SEAHORSE;
            case "round" -> Style.ROUND;
            case "flat" -> Style.FLAT;
            case "deep" -> Style.DEEP;
            default -> Style.STANDARD;
        };
    }

    /**
     * 水里的鱼和食人鱼共用的画法。
     *
     * @param yaw 实体朝向（度）
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, Entity entity,
                              FishSpecies species, float yaw, float partialTick, int packedLight) {
        render(poseStack, buffer, entity, species, yaw, partialTick, packedLight, 1.0F);
    }

    /**
     * 同上，但整体缩放一次（r48：河豚膨胀时把模型放大，不动碰撞箱）。
     *
     * @param scale 1.0 = 原大小
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, Entity entity,
                              FishSpecies species, float yaw, float partialTick, int packedLight,
                              float scale) {
        Fish3DModel model = of(species);
        // r49：摆尾相位由实体自己按真实速度推进（LiveFishEntity 在客户端每 tick 累加），
        // 这样慢游 / 冲刺 / 停下来的节奏变化是连续的，不会因为速度抖动而突然跳相位。
        float phase;
        float power;
        if (entity instanceof cn.blockforge.generated.tidebound.entity.LiveFishEntity fish) {
            phase = fish.swimPhase(partialTick);
            power = fish.swimPower();
        } else {
            float speed = (float) entity.getDeltaMovement().length();
            power = Mth.clamp(speed * 9.0F, 0.0F, 1.0F);
            phase = (entity.tickCount + partialTick) * (0.16F + 0.66F * power);
        }
        float age = entity.tickCount + partialTick;
        Vec3 move = entity.getDeltaMovement();

        // 上浮下潜时抬头低头；横向几乎不动时不加俯仰，免得抖
        float pitch = 0.0F;
        double horizontal = Math.sqrt(move.x * move.x + move.z * move.z);
        if (move.lengthSqr() > 1.0E-6D) {
            pitch = Mth.clamp((float) Math.toDegrees(Math.atan2(move.y, horizontal + 0.30D)),
                    -34.0F, 34.0F);
        }
        // 转弯侧倾：一帧里朝向变了多少
        float turn = Mth.wrapDegrees(entity.getYRot() - entity.yRotO);
        float roll = Mth.clamp(-turn * 0.9F, -14.0F, 14.0F);
        // 整体轻微左右摆：游得越快越明显，但始终不夸张
        float sway = Mth.sin(phase * 0.45F) * 5.0F * (0.3F + 0.7F * power);

        // 垂直摆位：一般放在碰撞箱中线上；体高比碰撞箱还高的大鱼往上抬一点，
        // 免得半个身子埋进海底。
        double centerY = Math.max(entity.getBbHeight() * 0.5D, model.height * 0.5D);

        poseStack.pushPose();
        poseStack.translate(0.0D, centerY, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw + sway));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        if (scale != 1.0F) {
            poseStack.scale(scale, scale, scale);
        }
        model.animate(phase, power, age);
        VertexConsumer vertexConsumer = buffer.getBuffer(RenderType.entityCutoutNoCull(model.texture));
        for (ModelPart root : model.roots) {
            root.render(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY);
        }
        poseStack.popPose();
    }

    /**
     * 按游速重新算每个部件的转角。
     *
     * @param phase 摆尾相位（弧度，已按速度推进）
     * @param power 游速权重 0~1
     * @param age   实体存活 tick（给不依赖游速的轻微晃动用）
     */
    private void animate(float phase, float power, float age) {
        float amplitude = this.style.amplitude;
        float rate = this.style.rate;
        float swimWeight = (0.22F + 0.78F * power) * amplitude;
        float finWeight = 0.45F + 0.55F * power;
        float idleWeight = 0.75F + 0.25F * power;
        for (Bound bound : this.animated) {
            ModelPart part = bound.part();
            float xRot = 0.0F;
            float yRot = 0.0F;
            float zRot = 0.0F;
            for (FishModels.Anim anim : bound.anim()) {
                float weight = switch (anim.mode()) {
                    case SWIM -> swimWeight;
                    case FIN -> finWeight;
                    case IDLE -> idleWeight;
                };
                // 频率跟着相位走：冲刺时尾鳍明显加快，慢慢游时舒缓
                float radians = anim.amplitude()
                        * Mth.sin(phase * anim.rate() * rate + anim.phase()) * weight
                        * Mth.DEG_TO_RAD;
                switch (anim.axis()) {
                    case X -> xRot += radians;
                    case Y -> yRot += radians;
                    case Z -> zRot += radians;
                }
            }
            part.xRot = xRot;
            part.yRot = yRot;
            part.zRot = zRot;
        }
        // 身体轻微扭动、头保持朝前：这两下是程序化的，模型数据里没有
        float bodySway = Mth.sin(phase * 0.5F) * 2.6F * power * amplitude * Mth.DEG_TO_RAD;
        float breathe = Mth.sin(age * 0.08F) * 1.1F * Mth.DEG_TO_RAD;
        if (this.body != null) {
            if (isAnimated(this.body)) {
                this.body.yRot += bodySway;
            } else {
                this.body.xRot = 0.0F;
                this.body.yRot = bodySway;
                this.body.zRot = breathe;
            }
        }
        if (this.head != null) {
            // 头反着摆一点：身体扭、头还朝着游动方向，才不会像一条「扭动的棍子」
            if (isAnimated(this.head)) {
                this.head.yRot -= bodySway * 0.8F;
            } else {
                this.head.xRot = 0.0F;
                this.head.yRot = -bodySway * 0.8F;
                this.head.zRot = 0.0F;
            }
        }
    }

    private boolean isAnimated(ModelPart part) {
        for (Bound bound : this.animated) {
            if (bound.part() == part) {
                return true;
            }
        }
        return false;
    }
}
