package cn.blockforge.generated.tidebound.event;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.DivingArmorItem;
import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import net.minecraft.server.level.ServerPlayer;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 服务端维护潜水服氧气，氧气值写在潜水服 NBT 里的氧气瓶物品上。 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class DivingEvents {
    /** 水下水平速度的上限：超过就不再加成，防止逐 tick 叠乘把玩家推飞。 */
    private static final double MAX_SWIM_SPEED = 0.32D;
    /** 上浮速度上限。 */
    private static final double MAX_RISE_SPEED = 0.14D;

    private DivingEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide
                || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ItemStack suit = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(suit.getItem() instanceof cn.blockforge.generated.tidebound.item.DivingArmorItem)
                || suit.getItem() != cn.blockforge.generated.tidebound.registry.ModItems.DIVING_SUIT.get()) {
            return;
        }
        ItemStack tank = OxygenTankItem.installedTank(suit);
        if (DivingArmorItem.hasFullSet(player) && player.isUnderWater()) {
            // 整套潜水装备让水下划水更省力：水平方向小幅提速，
            // 潜水靴再让上浮快一点。速度到上限就停手，不会变成水下飞行器。
            net.minecraft.world.phys.Vec3 motion = player.getDeltaMovement();
            double horizontal = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
            boolean boots = player.getItemBySlot(EquipmentSlot.FEET).getItem() == ModItems.DIVING_BOOTS.get();
            if (horizontal > 1.0E-4D && horizontal < MAX_SWIM_SPEED) {
                double factor = boots ? 1.10D : 1.06D;
                player.setDeltaMovement(motion.x * factor, motion.y, motion.z * factor);
            }
            if (boots && motion.y > 1.0E-4D && motion.y < MAX_RISE_SPEED) {
                player.setDeltaMovement(player.getDeltaMovement().x, motion.y * 1.12D,
                        player.getDeltaMovement().z);
            }
        }
        if (tank.isEmpty() || !player.isUnderWater()) {
            return;
        }
        int air = OxygenTankItem.remaining(tank);
        if (air <= 0) {
            return;
        }
        player.setAirSupply(player.getMaxAirSupply());
        if (player.tickCount % 2 == 0) {
            OxygenTankItem.changeInstalledAir(suit, -1);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            ItemStack oldSuit = event.getOriginal().getItemBySlot(EquipmentSlot.CHEST);
            ItemStack newSuit = event.getEntity().getItemBySlot(EquipmentSlot.CHEST);
            if (!oldSuit.isEmpty() && !newSuit.isEmpty() && oldSuit.hasTag()) {
                newSuit.setTag(oldSuit.getTag().copy());
            }
        }
    }
}
