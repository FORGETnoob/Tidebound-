package cn.blockforge.generated.tidebound.event;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 潜水服上的氧气瓶拆卸与补充，不增加复杂 GUI。 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class DivingInteractionEvents {
    private DivingInteractionEvents() {
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack held = event.getItemStack();
        ItemStack suit = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (suit.getItem() != ModItems.DIVING_SUIT.get() || held.getItem() == ModItems.OXYGEN_TANK.get()) return;
        if (held.is(Items.IRON_INGOT) && OxygenTankItem.changeInstalledAir(suit, 1800)) {
            if (!player.getAbilities().instabuild) held.shrink(1);
            player.displayClientMessage(Component.translatable("item.tidebound.oxygen_tank.refilled"), true);
            player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.25F, 1.8F);
            event.setCanceled(true);
        } else if (player.isSecondaryUseActive()) {
            ItemStack removed = OxygenTankItem.remove(suit);
            if (removed.isEmpty()) return;
            OxygenTankItem.returnToInventoryOrDrop(player, removed);
            event.setCanceled(true);
        }
    }
}
