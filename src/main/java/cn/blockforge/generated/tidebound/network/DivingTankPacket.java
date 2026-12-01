package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** The client supplies positions and intent, never a serialized tank or oxygen value. */
public record DivingTankPacket(int suitIndex, int creativeSource, int action) {
    public static final int CARRIED = -1;
    public static final int INSTALL = 0;
    public static final int REMOVE_TO_CURSOR = 1;
    public static final int REMOVE_TO_INVENTORY = 2;

    public static void encode(DivingTankPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.suitIndex);
        buffer.writeVarInt(packet.creativeSource);
        buffer.writeByte(packet.action);
    }

    public static DivingTankPacket decode(FriendlyByteBuf buffer) {
        return new DivingTankPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readUnsignedByte());
    }

    public static void handle(DivingTankPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        ServerPlayer player = context.getSender();
        if (player != null) context.enqueueWork(() -> packet.apply(player));
        context.setPacketHandled(true);
    }

    private void apply(ServerPlayer player) {
        InventoryMenu menu = player.inventoryMenu;
        Inventory inv = player.getInventory();
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != menu || !menu.stillValid(player)
                || suitIndex < 0 || suitIndex >= inv.getContainerSize()) return;
        boolean creative = player.getAbilities().instabuild;
        boolean staged = creativeSource != CARRIED;
        if (staged && (!creative || action != INSTALL || creativeSource < 0
                || creativeSource >= Inventory.INVENTORY_SIZE || creativeSource == suitIndex)) return;
        ItemStack suit = inv.getItem(suitIndex);
        if (suit.is(ModItems.DIVING_SUIT.get()) && suit.getCount() == 1) {
            switch (action) {
                case INSTALL -> {
                    // The creative picker uses a local cursor. Its vanilla placement packet arrives first.
                    if (creative == staged) {
                        ItemStack source = staged ? inv.getItem(creativeSource) : menu.getCarried();
                        if (OxygenTankItem.installOne(suit, source)) {
                            if (staged && source.isEmpty()) inv.setItem(creativeSource, ItemStack.EMPTY);
                            if (!staged && source.isEmpty()) menu.setCarried(ItemStack.EMPTY);
                        }
                    }
                }
                case REMOVE_TO_CURSOR -> {
                    if (!creative && menu.getCarried().isEmpty()) {
                        ItemStack tank = OxygenTankItem.remove(suit);
                        if (!tank.isEmpty()) menu.setCarried(tank);
                    }
                }
                case REMOVE_TO_INVENTORY -> {
                    if (creative || menu.getCarried().isEmpty()) {
                        OxygenTankItem.returnToInventoryOrDrop(player, OxygenTankItem.remove(suit));
                    }
                }
                default -> { return; }
            }
        }
        inv.setChanged();
        menu.broadcastChanges();
        if (creative) {
            // Other creative tabs ignore normal updates to non-hotbar inventory slots.
            player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, suitIndex, inv.getItem(suitIndex)));
        }
        if (staged) {
            // Reconcile even when an install was rejected; the staged tank stays in the inventory.
            player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, creativeSource, inv.getItem(creativeSource)));
        }
    }
}
