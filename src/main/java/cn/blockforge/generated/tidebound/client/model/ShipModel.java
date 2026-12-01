package cn.blockforge.generated.tidebound.client.model;

import cn.blockforge.generated.tidebound.entity.ShipEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 钓鱼艇的模型：把 {@link ShipModelData} 里的网格一张张四边形画出来。
 *
 * <p>为什么不用原版的 {@code ModelPart}：那套只能摆轴对齐的长方体，而这条船的船壳
 * 是一整张闭合曲面（船头的 V 型、倾斜的舷侧、收窄的艉板都是斜的），用方块拼必然有缝。
 * 这里直接读顶点，一个面一个面地画，UV 是逐顶点的，所以船壳上不会出现「贴图一块块
 * 对不齐」的问题。</p>
 *
 * <p>坐标约定（和网格文件一致）：<b>X 向右、Y 向下、Z 朝船尾</b>，单位是方块
 * （网格里是像素，画之前除以 16）。所以：</p>
 * <ul>
 *   <li>整船抬高 = {@code translate(0, -bobUp, 0)}（Y 向下，负数才是往上）</li>
 *   <li>船头抬起 = 绕 X 轴转 <b>负</b>角度（正角度会把船头压下去）</li>
 *   <li>往右倾 = 绕 Z 轴转正角度（右舷 +X 往下沉）</li>
 * </ul>
 *
 * <p>动画分两层：整条船一起动（随浪起伏、转向外倾、船头抬起），部件各自的小动作
 * （发动机抖、螺旋桨转、方向盘微调、船灯呼吸）。整条船共用一套姿态，所以不会出现
 * 「只晃船体、甲板和驾驶台不跟着走」的错位。</p>
 */
public class ShipModel {

    /** 网格是像素单位，1 方块 = 16 像素 */
    private static final float PIXEL = 1.0F / 16.0F;

    /**
     * 方向盘自己的轴（模型空间，Y 朝下）。
     *
     * <p>r71：以前方向盘是绕世界 Z 轴转的，可轮盘本身沿轴向后倾 30°，绕 Z 转会让轮圈
     * 一边转一边来回摆。现在绕它<b>真正的轴</b>转：轴向后倾 30°，模型空间 Y 朝下，
     * 所以轴 = (0, -sin30°, cos30°)。这个数字必须和 {@code tools/gen_ship_model.py}
     * 里的 {@code WHEEL_TILT} 一致，改倾角的时候两边一起改。</p>
     */
    private static final org.joml.Vector3f WHEEL_AXIS =
            new org.joml.Vector3f(0.0F, -0.5F, 0.8660254F).normalize();

    private final ShipModelData.Mesh mesh;

    // ---- 每帧算出来的姿态 ----
    private float bobUp;
    private float pitchUp;
    private float rollDeg;
    private float engineShakeX;
    private float engineShakeZ;
    private float propAngle;
    private float wheelAngle;
    private float lampScale = 1.0F;
    private float rodSway;
    private float ropeSway;
    private float storagePitch;

    public ShipModel(ShipModelData.Mesh mesh) {
        this.mesh = mesh;
    }

    /** 总面数，调试命令会报出来 */
    public int quadCount() {
        return this.mesh.totalQuads;
    }

    /**
     * 算这一帧的姿态。
     *
     * @param entity      船（可以是 null，那样就静态浮着）
     * @param partialTick 两个 tick 之间的插值，这里只用来算时间
     * @param ageInTicks  累计 tick 数（渲染时传 {@code tickCount + partialTick}）
     */
    public void setupAnim(ShipEntity entity, float partialTick, float ageInTicks) {
        float speed = entity == null ? 0.0F : entity.speedRatio();
        float t = ageInTicks * 0.06F;

        // 随浪起伏：停下时晃得明显，跑起来被水压住一些
        this.bobUp = Mth.sin(t * 1.9F) * 0.020F * (1.0F - 0.5F * speed);
        float waveRoll = Mth.sin(t * 1.3F + 1.1F) * 1.6F * (1.0F - 0.4F * speed);
        float wavePitch = Mth.sin(t * 1.7F + 0.4F) * 1.2F;

        // 船头抬起：越快抬得越高
        this.pitchUp = wavePitch + speed * 4.0F;
        this.rollDeg = waveRoll;

        // 转向外倾：用这一 tick 的偏航变化量，和原版小船一个思路
        if (entity != null) {
            float yawDelta = Mth.wrapDegrees(entity.getYRot() - entity.yRotO);
            this.rollDeg += Mth.clamp(yawDelta, -6.0F, 6.0F) * 0.6F * (0.3F + speed);
            this.wheelAngle = Mth.clamp(yawDelta * 1.6F, -22.0F, 22.0F);
        } else {
            this.wheelAngle = 0.0F;
        }

        // 部件小动作
        float shake = 0.10F + 0.35F * speed;
        this.engineShakeX = Mth.sin(ageInTicks * 3.1F) * shake;
        this.engineShakeZ = Mth.sin(ageInTicks * 2.3F + 0.7F) * shake * 0.6F;
        // 螺旋桨转速跟船速走；用累计时间算，帧率高低都不影响转速
        this.propAngle = (ageInTicks * (30.0F + 620.0F * speed)) % 360.0F;
        this.lampScale = 0.97F + Mth.sin(ageInTicks * 0.22F) * 0.03F;
        this.rodSway = Mth.sin(t * 2.3F) * 0.5F;
        this.ropeSway = Mth.sin(t * 1.1F + 2.0F) * 0.4F;
        this.storagePitch = Mth.sin(t * 1.4F) * 0.2F;
    }

    /** 画整条船。调用前渲染器已经把模型摆进世界里了（朝向、水线抬高、Y 翻转）。 */
    public void render(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.0F, -this.bobUp, 0.0F);
        // 绕 X 轴：正角度会把船头压下去，所以抬高要取负
        poseStack.mulPose(Axis.XP.rotationDegrees(-this.pitchUp));
        poseStack.mulPose(Axis.ZP.rotationDegrees(this.rollDeg));

        for (int i = 0; i < this.mesh.parts.length; i++) {
            if (this.mesh.quadCount[i] <= 0) {
                continue;
            }
            ShipModelData.Part part = this.mesh.parts[i];
            poseStack.pushPose();
            poseStack.translate(part.pivotX() * PIXEL, part.pivotY() * PIXEL, part.pivotZ() * PIXEL);
            applyPartPose(part.name(), poseStack);
            drawQuads(i, poseStack, buffer, packedLight, packedOverlay);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** 部件自己的小动作，都绕自己的轴心做。 */
    private void applyPartPose(String name, PoseStack poseStack) {
        switch (name) {
            case "engine" -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(this.engineShakeX));
                poseStack.mulPose(Axis.ZP.rotationDegrees(this.engineShakeZ));
            }
            // 螺旋桨的轴沿船身方向（Z），所以绕 Z 转
            case "prop" -> poseStack.mulPose(Axis.ZP.rotationDegrees(this.propAngle));
            // 方向盘：绕轮盘自己的轴转（见 WHEEL_AXIS），转向打多少它就转多少
            case "wheel" -> poseStack.mulPose(new org.joml.Quaternionf()
                    .rotationAxis(this.wheelAngle * Mth.DEG_TO_RAD, WHEEL_AXIS));
            case "lamp" -> poseStack.scale(this.lampScale, this.lampScale, this.lampScale);
            case "fitting" -> poseStack.mulPose(Axis.ZP.rotationDegrees(this.rodSway));
            case "rope" -> poseStack.mulPose(Axis.ZP.rotationDegrees(this.ropeSway));
            case "storage" -> poseStack.mulPose(Axis.XP.rotationDegrees(this.storagePitch));
            default -> {
                // 船体、前甲板、驾驶台、挡风玻璃、座椅：跟着整船动就行
            }
        }
    }

    private void drawQuads(int partIndex, PoseStack poseStack, VertexConsumer buffer,
                           int packedLight, int packedOverlay) {
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        int first = this.mesh.firstQuad[partIndex];
        int count = this.mesh.quadCount[partIndex];
        for (int q = first; q < first + count; q++) {
            int vBase = q * ShipModelData.FLOATS_PER_QUAD;
            int nBase = q * 12;
            float nx = this.mesh.normals[nBase];
            float ny = this.mesh.normals[nBase + 1];
            float nz = this.mesh.normals[nBase + 2];
            for (int k = 0; k < 4; k++) {
                int v = vBase + k * ShipModelData.FLOATS_PER_VERTEX;
                buffer.vertex(matrix,
                                this.mesh.vertices[v] * PIXEL,
                                this.mesh.vertices[v + 1] * PIXEL,
                                this.mesh.vertices[v + 2] * PIXEL)
                        .color(255, 255, 255, 255)
                        .uv(this.mesh.vertices[v + 3], this.mesh.vertices[v + 4])
                        .overlayCoords(packedOverlay)
                        .uv2(packedLight)
                        .normal(normalMatrix, nx, ny, nz)
                        .endVertex();
            }
        }
    }
}
