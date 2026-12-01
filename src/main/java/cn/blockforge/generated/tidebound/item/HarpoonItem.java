package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.entity.HarpoonEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 鱼叉。手里拿着右键就直接投出去，也能当鱼叉枪的弹药。
 */
public class HarpoonItem extends TooltipItem {
    private static final int COOLDOWN_TICKS = 8;

    public HarpoonItem(Properties properties) {
        super(properties, "item.tidebound.harpoon.tooltip");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide) {
            player.swing(hand, true);
            HarpoonEntity harpoon = new HarpoonEntity(level, player);
            harpoon.shootFromRotation(player, player.getXRot() - 3.0F, player.getYRot(), 0.0F, 3.0F, 0.35F);
            harpoon.setBaseDamage(4.0D);
            level.addFreshEntity(harpoon);

            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.8F, 1.1F);
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
