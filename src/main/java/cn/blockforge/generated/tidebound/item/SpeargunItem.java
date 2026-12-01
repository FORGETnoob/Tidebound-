package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.entity.HarpoonEntity;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 鱼叉枪。手里拿着右键，消耗背包里的一把鱼叉射出去，水下几乎不减速。
 * 轻型和重型只是数值不同，所以干脆做成同一套逻辑 + 构造参数。
 */
public class SpeargunItem extends TooltipItem {
    private final float damage;
    private final float velocity;
    private final int cooldownTicks;
    private final float inaccuracy;

    public SpeargunItem(Properties properties) {
        this(properties, "item.tidebound.speargun.tooltip", 8.0F, 3.4F, 12, 0.5F);
    }

    public SpeargunItem(Properties properties, String tooltipKey, float damage,
                        float velocity, int cooldownTicks, float inaccuracy) {
        super(properties, tooltipKey);
        this.damage = damage;
        this.velocity = velocity;
        this.cooldownTicks = cooldownTicks;
        this.inaccuracy = inaccuracy;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }

        if (!player.getAbilities().instabuild && countHarpoons(player) <= 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("item.tidebound.speargun.no_ammo"), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide) {
            player.swing(hand, true);
            if (!player.getAbilities().instabuild) {
                consumeHarpoon(player);
            }

            HarpoonEntity harpoon = new HarpoonEntity(level, player);
            harpoon.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                    this.velocity, this.inaccuracy);
            harpoon.setBaseDamage(this.damage);
            level.addFreshEntity(harpoon);

            EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            stack.hurtAndBreak(1, player, broken -> broken.broadcastBreakEvent(slot));
            player.getCooldowns().addCooldown(this, this.cooldownTicks);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.9F, 1.15F);
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static int countHarpoons(Player player) {
        Inventory inventory = player.getInventory();
        int found = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack slot = inventory.getItem(i);
            if (slot.is(ModItems.HARPOON.get())) {
                found += slot.getCount();
            }
        }
        ItemStack offhand = player.getOffhandItem();
        if (offhand.is(ModItems.HARPOON.get())) {
            found += offhand.getCount();
        }
        return found;
    }

    private static void consumeHarpoon(Player player) {
        ItemStack offhand = player.getOffhandItem();
        if (offhand.is(ModItems.HARPOON.get())) {
            offhand.shrink(1);
            return;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack slot = inventory.getItem(i);
            if (slot.is(ModItems.HARPOON.get())) {
                slot.shrink(1);
                return;
            }
        }
    }
}
