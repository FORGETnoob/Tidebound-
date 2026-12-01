package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import cn.blockforge.generated.tidebound.network.DivingTankPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import cn.blockforge.generated.tidebound.registry.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class DivingTankSlotClient {
    private static final int SIZE = 18;
    private static final ResourceLocation EMPTY_TANK = TideboundMod.id("textures/gui/empty_oxygen_slot.png");
    private static Screen previousScreen;
    private static Slot anchor;
    private static Rect popup;
    private static int suppressedButtons;
    private static boolean pickingUpTank;

    private DivingTankSlotClient() {}

    private record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }

        boolean overlaps(Rect other) {
            return x < other.x + other.w && x + w > other.x && y < other.y + other.h && y + h > other.y;
        }

        Rect bridge(Rect other) {
            int left = Math.min(x, other.x);
            int top = Math.min(y, other.y);
            return new Rect(left, top, Math.max(x + w, other.x + other.w) - left,
                    Math.max(y + h, other.y + other.h) - top);
        }
    }

    private static AbstractContainerScreen<?> inventory(Screen screen) {
        if (screen != previousScreen) {
            previousScreen = screen;
            anchor = null;
            popup = null;
            suppressedButtons = 0;
            pickingUpTank = false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator() || mc.getConnection() == null
                || !ModNetwork.CHANNEL.isRemotePresent(mc.getConnection().getConnection())) return null;
        if (screen instanceof InventoryScreen survival) {
            if (survival.getRecipeBookComponent().isVisible() && screen.width < 379) return null;
            return survival;
        }
        return screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen() ? creative : null;
    }

    private static Rect bounds(AbstractContainerScreen<?> screen, Slot slot) {
        return new Rect(screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, SIZE, SIZE);
    }

    private static boolean isSuit(Slot slot) {
        Minecraft mc = Minecraft.getInstance();
        return slot.isActive() && slot.container == mc.player.getInventory() && slot.getSlotIndex() >= 0
                && slot.getItem().is(ModItems.DIVING_SUIT.get()) && slot.getItem().getCount() == 1;
    }

    private static void update(AbstractContainerScreen<?> screen, double x, double y) {
        for (Slot slot : screen.getMenu().slots) {
            Rect source = bounds(screen, slot);
            if (source.contains(x, y) && isSuit(slot)) {
                anchor = slot;
                popup = place(screen, source);
                return;
            }
        }
        if (anchor != null && popup != null && screen.getMenu().slots.contains(anchor) && isSuit(anchor)) {
            Rect source = bounds(screen, anchor);
            Rect next = place(screen, source);
            if (next != null && source.bridge(next).contains(x, y)) {
                popup = next;
                return;
            }
        }
        anchor = null;
        popup = null;
    }

    private static Rect place(AbstractContainerScreen<?> screen, Rect source) {
        int left = screen.getGuiLeft(), top = screen.getGuiTop();
        int right = left + screen.getXSize(), bottom = top + screen.getYSize();
        // First try the nearest edge. The bridge only keeps the popup open; it never intercepts input.
        Rect[] candidates = {
                new Rect(source.x, bottom + 2, SIZE, SIZE),
                new Rect(left - SIZE - 2, source.y, SIZE, SIZE),
                new Rect(right + 2, source.y, SIZE, SIZE),
                new Rect(source.x, top - SIZE - 2, SIZE, SIZE)
        };
        Rect best = null;
        int distance = Integer.MAX_VALUE;
        for (Rect candidate : candidates) {
            if (candidate.x < 1 || candidate.y < 1 || candidate.x + SIZE >= screen.width
                    || candidate.y + SIZE >= screen.height) continue;
            if (screen instanceof InventoryScreen survival && survival.getRecipeBookComponent().isVisible()
                    && candidate.x < left) continue;
            if (screen instanceof CreativeModeInventoryScreen && candidate.y != source.y) continue;
            int d = Math.abs(source.x - candidate.x) + Math.abs(source.y - candidate.y);
            if (d < distance) {
                best = candidate;
                distance = d;
            }
        }
        if (best != null) return best;
        // Squeezed GUIs: prefer a nearby idle patch over covering a normal item slot.
        for (int step = SIZE + 1; step <= 72; step += 3) {
            Rect candidate = new Rect(source.x + step, source.y, SIZE, SIZE);
            if (candidate.x + SIZE >= right) continue;
            if (screen.getMenu().slots.stream().filter(Slot::isActive).noneMatch(s -> bounds(screen, s).overlaps(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post event) {
        AbstractContainerScreen<?> screen = inventory(event.getScreen());
        if (screen == null) return;
        int mx = event.getMouseX(), my = event.getMouseY();
        update(screen, mx, my);
        if (popup == null) return;
        ItemStack tank = OxygenTankItem.installedTank(anchor.getItem());
        GuiGraphics g = event.getGuiGraphics();
        int x = popup.x, y = popup.y;
        g.pose().pushPose();
        g.pose().translate(0, 0, 220);
        g.fill(x - 1, y - 1, x + 19, y + 19, 0xFF292929);
        g.fill(x, y, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x, y, x + 17, y + 17, 0xFF373737);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        if (tank.isEmpty()) {
            RenderSystem.enableBlend();
            g.blit(EMPTY_TANK, x + 1, y + 1, 0, 0, 16, 16, 16, 16);
            RenderSystem.disableBlend();
        } else g.renderItem(tank, x + 1, y + 1);
        boolean hovered = popup.contains(mx, my);
        if (hovered) g.fill(x + 1, y + 1, x + 17, y + 17, 0x36FFFFFF);
        g.pose().popPose();
        if (hovered && screen.getMenu().getCarried().isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            if (tank.isEmpty()) g.renderTooltip(mc.font, Component.translatable("gui.tidebound.tank.empty"), mx, my);
            else g.renderComponentTooltip(mc.font, List.of(tank.getHoverName(),
                    Component.translatable("item.tidebound.oxygen_tank.capacity", OxygenTankItem.remaining(tank),
                            OxygenTankItem.CAPACITY).withStyle(ChatFormatting.AQUA),
                    Component.translatable(screen instanceof CreativeModeInventoryScreen
                            ? "gui.tidebound.tank.creative_remove" : "gui.tidebound.tank.remove")
                            .withStyle(ChatFormatting.GRAY)), mx, my);
        }
    }

    @SubscribeEvent
    public static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        AbstractContainerScreen<?> screen = inventory(event.getScreen());
        if (screen == null || event.getButton() >= Integer.SIZE) return;
        int button = event.getButton();
        suppressedButtons &= ~(1 << button);
        if (button == 0) pickingUpTank = false;
        update(screen, event.getMouseX(), event.getMouseY());
        if (popup != null && popup.contains(event.getMouseX(), event.getMouseY())) {
            if (button == 0) activate(screen);
            suppressedButtons |= 1 << button;
            event.setCanceled(true);
            return;
        }
        if (button != 0) return;
        // Let vanilla pick up the tank. A held-button drag can then finish on the popup.
        pickingUpTank = !Screen.hasShiftDown() && screen.getMenu().getCarried().isEmpty()
                && screen.getMenu().slots.stream().anyMatch(slot -> slot.isActive()
                && OxygenTankItem.isTank(slot.getItem()) && bounds(screen, slot).contains(event.getMouseX(), event.getMouseY()));
    }

    @SubscribeEvent
    public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        AbstractContainerScreen<?> screen = inventory(event.getScreen());
        if (screen == null || event.getButton() >= Integer.SIZE) return;
        int button = event.getButton();
        if ((suppressedButtons & (1 << button)) != 0) {
            suppressedButtons &= ~(1 << button);
            event.setCanceled(true);
            return;
        }
        if (button != 0) return;
        boolean dragged = pickingUpTank;
        pickingUpTank = false;
        if (!dragged || !OxygenTankItem.isTank(screen.getMenu().getCarried())) return;
        update(screen, event.getMouseX(), event.getMouseY());
        if (popup != null && popup.contains(event.getMouseX(), event.getMouseY())) {
            activate(screen);
            screen.clearDraggingState();
            event.setCanceled(true);
        }
    }

    private static void activate(AbstractContainerScreen<?> screen) {
        ItemStack carried = screen.getMenu().getCarried();
        boolean occupied = !OxygenTankItem.installedTank(anchor.getItem()).isEmpty();
        boolean creative = screen instanceof CreativeModeInventoryScreen;
        int source = DivingTankPacket.CARRIED;
        int action;
        if (carried.isEmpty() && occupied) {
            action = creative || Screen.hasShiftDown() ? DivingTankPacket.REMOVE_TO_INVENTORY : DivingTankPacket.REMOVE_TO_CURSOR;
        } else if (!occupied && OxygenTankItem.isTank(carried)) {
            action = DivingTankPacket.INSTALL;
            if (creative) {
                Minecraft mc = Minecraft.getInstance();
                Inventory inventory = mc.player.getInventory();
                source = inventory.getFreeSlot();
                if (source < 0 || mc.gameMode == null) {
                    mc.player.displayClientMessage(Component.translatable("gui.tidebound.tank.creative_space"), true);
                    return;
                }
                // The creative cursor is client-only. Put its item into a real slot using vanilla first.
                int menuSlot = source < 9 ? InventoryMenu.USE_ROW_SLOT_START + source : source;
                mc.gameMode.handleCreativeModeItemAdd(carried.copy(), menuSlot);
                screen.getMenu().setCarried(ItemStack.EMPTY);
            }
        } else return;
        ModNetwork.CHANNEL.sendToServer(new DivingTankPacket(anchor.getSlotIndex(), source, action));
    }
}
