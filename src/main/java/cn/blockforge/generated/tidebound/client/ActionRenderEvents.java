package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.HarpoonItem;
import cn.blockforge.generated.tidebound.item.RodItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 第一人称的持竿/投叉动作：只改客户端姿势，不改服务端判定。
 *
 * <p>鱼竿现在走两套表现叠加：</p>
 * <ul>
 *   <li>整体姿态 —— 等待时轻轻呼吸、泄力往回拉、上鱼/断线的短促回弹，
 *       数据来自 {@link RodPoseClient}；不再有抛竿后仰前甩的动作；</li>
 *   <li>竿身弯曲 —— 交给 {@link BentRodModel}：它在物品模型那一层把像素四边形掰弯。</li>
 * </ul>
 * 两者都只读客户端已同步的显示状态，不影响咬钩、张力和断线判定。
 *
 * <p><b>r53 修复</b>：r52 在这里 {@code event.setCanceled(true)} 来隐藏原版那张平面鱼竿。
 * Forge 的 {@code RenderHandEvent} 盖住的是整个 {@code renderArmWithItem}
 * （手臂 + 物品），取消它等于连右手一起抹掉，这就是「拿起鱼竿右手消失」的原因。
 * 现在这里只调姿势、从不取消；藏原版平面鱼竿改由 {@link BentRodModel#applyTransform}
 * 在物品渲染阶段完成，手臂交给原版正常画。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class ActionRenderEvents {
    private ActionRenderEvents() {
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        ItemStack stack = event.getItemStack();
        boolean rod = stack.getItem() instanceof RodItem || stack.is(Items.FISHING_ROD);
        boolean harpoon = stack.getItem() instanceof HarpoonItem
                || stack.is(cn.blockforge.generated.tidebound.registry.ModItems.SPEARGUN.get())
                || stack.is(cn.blockforge.generated.tidebound.registry.ModItems.HEAVY_SPEARGUN.get());
        if (!rod && !harpoon) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        boolean leftHand = event.getHand() == InteractionHand.OFF_HAND;
        float side = leftHand ? -1.0F : 1.0F;

        if (rod) {
            applyRodPose(pose, side);
            // 注意：这里不再 cancel。手臂由原版照常渲染，鱼竿的弯曲在物品模型阶段做
            return;
        }

        // 鱼叉：保留原来的蓄力/前挥表现
        float swing = minecraft.player.getAttackAnim(event.getPartialTick());
        float eased = (float) Math.sin(Math.sqrt(Math.max(0.0F, swing)) * Math.PI);
        // 待机时略微朝前，挥动时先后收再向前，避免“竖着贴在手背上”。
        pose.translate(side * 0.035F * eased, -0.035F * eased, -0.055F * eased);
        pose.mulPose(Axis.XP.rotationDegrees(-8.0F - 28.0F * eased));
        pose.mulPose(Axis.YP.rotationDegrees(side * (8.0F + 16.0F * eased)));
        pose.mulPose(Axis.ZP.rotationDegrees(side * (5.0F + 12.0F * eased)));
    }

    /**
     * 鱼竿的整套钓鱼姿态。
     *
     * <p>r61：抛竿/收线的自定义手臂动画已经删掉，这里只保留「静止持握 + 等待呼吸 +
     * 泄力回拉 + 上鱼/断线回弹」。不再叠加 {@code getAttackAnim}，所以右键不会让鱼竿
     * 额外甩一下；原版自己的手臂动作照常由原版渲染，不受影响。</p>
     */
    private static void applyRodPose(PoseStack pose, float side) {
        float sway = RodPoseClient.idleSway();
        float lift = RodPoseClient.landLift();
        float kick = RodPoseClient.endKick();
        // 泄力（放线）：鱼竿往后收一点，和 HUD 的「泄力中」对应
        float hold = cn.blockforge.generated.tidebound.client.hud.FishingHudClient.isHeld() ? 1.0F : 0.0F;

        pose.translate(side * (-0.012F * hold), 0.045F * lift, 0.030F * lift);
        pose.mulPose(Axis.XP.rotationDegrees(-8.0F + 6.0F * hold - 14.0F * lift
                - 16.0F * kick + 2.5F * sway));
        pose.mulPose(Axis.YP.rotationDegrees(side * (8.0F - 3.0F * hold + 5.0F * kick)));
        pose.mulPose(Axis.ZP.rotationDegrees(side * (4.0F + 3.0F * lift + 4.0F * kick)));
    }
}
