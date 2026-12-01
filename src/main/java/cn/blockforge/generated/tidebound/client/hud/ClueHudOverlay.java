package cn.blockforge.generated.tidebound.client.hud;

import cn.blockforge.generated.tidebound.client.ClueTrackerClient;
import cn.blockforge.generated.tidebound.journal.JournalClue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * 屏幕顶部那行「正在追踪的线索」（r49 新增）。
 *
 * <pre>
 *   SHIPWRECK · NORTH-EAST · 186 BLOCKS
 * </pre>
 *
 * <p>几条硬要求：</p>
 * <ul>
 *   <li>只有一条线索时才有，玩家同时只能追踪一条，所以永远不会叠；</li>
 *   <li>只画一片很淡的底，不挡视野、不进准星范围；</li>
 *   <li>方向和距离是<b>每帧</b>拿玩家位置现算的，所以走一步就变，不需要服务端每 tick 发包；</li>
 *   <li>换维度时只显示类型，不显示方向（不会指着一个到不了的地方）。</li>
 * </ul>
 */
public final class ClueHudOverlay implements IGuiOverlay {
    private static final int C_TEXT = 0xFF9FD6E8;
    private static final int C_BACKDROP = 0x66000000;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth,
                       int screenHeight) {
        JournalClue clue = ClueTrackerClient.tracked();
        if (clue == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null || minecraft.screen != null) {
            return;
        }
        Component line = ClueTrackerClient.line(minecraft.player);
        if (line.getString().isEmpty()) {
            return;
        }
        int width = minecraft.font.width(line);
        int x = (screenWidth - width) / 2;
        int y = 6;
        graphics.fill(x - 5, y - 3, x + width + 5, y + 10, C_BACKDROP);
        graphics.drawString(minecraft.font, line, x, y, C_TEXT, true);
    }
}
