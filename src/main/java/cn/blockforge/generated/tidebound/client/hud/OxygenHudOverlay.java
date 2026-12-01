package cn.blockforge.generated.tidebound.client.hud;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.DivingArmorItem;
import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import cn.blockforge.generated.tidebound.registry.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** 潜水服氧气条，只在水下或安装了氧气瓶时显示。 */
public final class OxygenHudOverlay implements IGuiOverlay {
    private static final ResourceLocation ICON = TideboundMod.id("textures/gui/oxygen_hud.png");

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        ItemStack suit = mc.player.getItemBySlot(EquipmentSlot.CHEST);
        if (!DivingArmorItem.hasFullSet(mc.player) || suit.getItem() != ModItems.DIVING_SUIT.get()) return;
        ItemStack tank = OxygenTankItem.installedTank(suit);
        if (tank.isEmpty() && !mc.player.isUnderWater()) return;
        int remaining = OxygenTankItem.remaining(tank);
        float ratio = remaining / (float) OxygenTankItem.CAPACITY;
        int x = width / 2 + 92;
        int y = height - 48;
        RenderSystem.enableBlend();
        graphics.blit(ICON, x, y - 1, 0, 0, 16, 16, 16, 16);
        graphics.fill(x + 19, y + 3, x + 87, y + 11, 0xAA101820);
        int color = ratio <= 0.15F ? 0xFFE05A5A : ratio <= 0.35F ? 0xFFE0B84E : 0xFF59D8E8;
        graphics.fill(x + 20, y + 4, x + 20 + Math.round(66 * ratio), y + 10, color);
        graphics.drawString(mc.font, Math.round(ratio * 100.0F) + "%", x + 91, y + 2, color, true);
        RenderSystem.disableBlend();
    }
}
