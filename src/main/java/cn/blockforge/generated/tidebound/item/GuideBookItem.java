package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.client.GuideBookClient;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Tidebound Guide：一本右键就能翻的图鉴书。
 *
 * <p>书里没有一句「合成方法见上文」之类的长文字：配方格是服务端实时发来的真实配方，
 * 画出来就是工作台摆法；鱼、船、装备全部用游戏里的物品图标当插图。</p>
 *
 * <p>点书之后客户端先向服务端要数据（{@code GuideRequestPacket}），
 * 数据到了才开界面 —— 所以不会出现「打开是空的、过一秒才填上」。</p>
 */
public class GuideBookItem extends Item {
    public GuideBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> GuideBookClient::requestOpen);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.tidebound.guide_open").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.guide_recipes").withStyle(ChatFormatting.DARK_AQUA));
    }
}
