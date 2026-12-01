package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** 潜水装备部件；潜水服本身承载氧气瓶 NBT。 */
public class DivingArmorItem extends ArmorItem {
    public DivingArmorItem(Type type, Properties properties) {
        super(DivingArmorMaterial.INSTANCE, type, properties);
    }

    public static boolean hasFullSet(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof DivingArmorItem
                && player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof DivingArmorItem
                && player.getItemBySlot(EquipmentSlot.LEGS).getItem() instanceof DivingArmorItem
                && player.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof DivingArmorItem;
    }

    public static ItemStack suit(Player player) {
        ItemStack stack = player.getItemBySlot(EquipmentSlot.CHEST);
        return stack.getItem() instanceof DivingArmorItem && stack.getItem() == ModItems.DIVING_SUIT.get()
                ? stack : ItemStack.EMPTY;
    }

    @Override
    public String getArmorTexture(ItemStack stack, net.minecraft.world.entity.Entity entity,
                                  EquipmentSlot slot, String type) {
        return "tidebound:textures/models/armor/tidebound_diving_layer_"
                + (slot == EquipmentSlot.LEGS ? "2" : "1") + ".png";
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        if (stack.getItem() == ModItems.DIVING_SUIT.get()) {
            ItemStack tank = OxygenTankItem.installedTank(stack);
            if (tank.isEmpty()) {
                tooltip.add(Component.translatable("item.tidebound.diving_suit.no_tank").withStyle(ChatFormatting.GRAY));
            } else {
                tooltip.add(Component.translatable("item.tidebound.diving_suit.tank", OxygenTankItem.remaining(tank), OxygenTankItem.CAPACITY)
                        .withStyle(ChatFormatting.AQUA));
            }
        }
    }
}
