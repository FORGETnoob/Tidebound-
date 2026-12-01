package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public class OxygenTankItem extends TooltipItem {
    public static final int CAPACITY = 7200;
    private static final String AIR_KEY = "TideboundOxygen";
    private static final String TANK_KEY = "TideboundTank";

    public OxygenTankItem(Properties properties) {
        super(properties, "item.tidebound.oxygen_tank.tooltip");
    }

    public static boolean isTank(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.OXYGEN_TANK.get());
    }

    public static int remaining(ItemStack stack) {
        if (!isTank(stack)) return 0;
        if (!stack.hasTag() || !stack.getTag().contains(AIR_KEY, Tag.TAG_ANY_NUMERIC)) return CAPACITY;
        return Math.max(0, Math.min(CAPACITY, stack.getTag().getInt(AIR_KEY)));
    }

    public static ItemStack installedTank(ItemStack suit) {
        if (!suit.is(ModItems.DIVING_SUIT.get()) || !suit.hasTag()
                || !suit.getTag().contains(TANK_KEY, Tag.TAG_COMPOUND)) return ItemStack.EMPTY;
        CompoundTag saved = suit.getTag().getCompound(TANK_KEY);
        if (cn.blockforge.generated.tidebound.data.LegacyRegistryMigration.isLegacyId(saved.getString("id"), "oxygen_tank")) {
            saved = saved.copy();
            saved.putString("id", "tidebound:oxygen_tank");
        }
        ItemStack tank = ItemStack.of(saved);
        if (!isTank(tank)) return ItemStack.EMPTY;
        tank.setCount(1);
        return tank;
    }

    private static void writeTank(ItemStack suit, ItemStack tank) {
        suit.getOrCreateTag().put(TANK_KEY, tank.copyWithCount(1).save(new CompoundTag()));
    }

    public static boolean installOne(ItemStack suit, ItemStack source) {
        if (!suit.is(ModItems.DIVING_SUIT.get()) || suit.getCount() != 1 || !isTank(source)
                || !installedTank(suit).isEmpty()) return false;
        writeTank(suit, source);
        source.shrink(1);
        return true;
    }

    public static boolean changeInstalledAir(ItemStack suit, int delta) {
        ItemStack tank = installedTank(suit);
        if (tank.isEmpty()) return false;
        int previous = remaining(tank);
        int next = Math.max(0, Math.min(CAPACITY, previous + delta));
        if (next == previous) return false;
        tank.getOrCreateTag().putInt(AIR_KEY, next);
        writeTank(suit, tank);
        return true;
    }

    public static ItemStack remove(ItemStack suit) {
        if (suit.getCount() != 1) return ItemStack.EMPTY;
        ItemStack tank = installedTank(suit);
        if (!tank.isEmpty()) suit.removeTagKey(TANK_KEY);
        return tank;
    }

    public static void returnToInventoryOrDrop(Player player, ItemStack tank) {
        if (tank.isEmpty()) return;
        // Inventory.add can discard leftovers in creative mode.
        int free = player.getInventory().getFreeSlot();
        if (free >= 0) player.getInventory().setItem(free, tank);
        else player.spawnAtLocation(tank);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        ItemStack suit = DivingArmorItem.suit(player);
        if (!suit.isEmpty()) {
            if (!level.isClientSide) {
                if (!installOne(suit, held)) {
                    player.displayClientMessage(Component.translatable("item.tidebound.oxygen_tank.occupied"), true);
                    return InteractionResultHolder.fail(held);
                }
                player.displayClientMessage(Component.translatable("item.tidebound.oxygen_tank.installed"), true);
                level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 0.8F, 1.1F);
            }
            return InteractionResultHolder.sidedSuccess(held.isEmpty() ? ItemStack.EMPTY : held, level.isClientSide);
        }
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("item.tidebound.oxygen_tank.need_suit"), true);
        }
        return InteractionResultHolder.fail(held);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("item.tidebound.oxygen_tank.capacity", remaining(stack), CAPACITY)
                .withStyle(ChatFormatting.AQUA));
    }
}
