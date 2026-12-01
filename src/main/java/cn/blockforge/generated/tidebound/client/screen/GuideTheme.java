package cn.blockforge.generated.tidebound.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 教程书的画法（颜色、边框、物品图标、箭头、小标签）。
 *
 * <p>整本书不使用任何 GUI 大图：背景、书页、合成格、箭头、按键帽全部是
 * {@link GuiGraphics#fill} 画出来的色块，物品图标直接用游戏里真实的
 * {@link ItemStack} 渲染 —— 所以书里的鱼、鱼竿、船永远和玩家背包里长得一模一样，
 * 也不会有「贴图拉伸变形」「9 宫格拼接错位」这类问题。</p>
 *
 * <p>所有坐标都是<b>虚拟画布</b>坐标（360 × 244），屏幕大小不同由
 * {@link GuideBookScreen} 整体缩放，这里的数字可以当成固定排版来读。</p>
 */
final class GuideTheme {
    /** 虚拟画布：书的「设计稿尺寸」。 */
    static final int CANVAS_W = 360;
    static final int CANVAS_H = 244;

    // ---- 海洋蓝配色 ----
    static final int INK = 0xFFE9F4F8;
    static final int INK_DIM = 0xFF8FB0BF;
    static final int INK_FAINT = 0xFF5E7E8D;
    static final int GOLD = 0xFFF2C14E;
    static final int PANEL = 0xFF0A1F2B;
    static final int PANEL_EDGE = 0xFF2F6B83;
    static final int PAGE = 0xFF0E2A38;
    static final int PAGE_EDGE = 0xFF1D4B60;
    static final int COLUMN = 0xFF0B2431;
    static final int SLOT = 0xFF13313F;
    static final int SLOT_EDGE = 0xFF2A5A6C;
    static final int ACCENT = 0xFF3FA7C4;
    static final int TAB_ON = 0xFF17455C;
    static final int BAD = 0xFFD8654B;
    /** 合成格 / 物品格统一的半透明黑底上的高光。 */
    static final int GLOW = 0x22FFFFFF;

    private GuideTheme() {
    }

    /** 一块带 1 像素边框的矩形。 */
    static void panel(GuiGraphics gg, int x, int y, int w, int h, int fill, int edge) {
        gg.fill(x, y, x + w, y + h, fill);
        gg.renderOutline(x, y, w, h, edge);
    }

    /** 物品格：底色 + 边框。 */
    static void slot(GuiGraphics gg, int x, int y, int size) {
        gg.fill(x, y, x + size, y + size, SLOT);
        gg.renderOutline(x, y, size, size, SLOT_EDGE);
    }

    /**
     * 画一个物品图标。
     *
     * @param scale 1.0 = 原版 16 像素
     */
    static void item(GuiGraphics gg, ItemStack stack, int x, int y, float scale) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        gg.pose().pushPose();
        gg.pose().translate(x, y, 100.0F);
        gg.pose().scale(scale, scale, 1.0F);
        gg.renderItem(stack, 0, 0);
        gg.pose().popPose();
    }

    /** 图标 + 数量（数量 > 1 时才画数字）。 */
    static void itemWithCount(GuiGraphics gg, Font font, ItemStack stack, int x, int y, float scale) {
        item(gg, stack, x, y, scale);
        if (stack != null && stack.getCount() > 1) {
            gg.pose().pushPose();
            gg.pose().translate(x, y, 160.0F);
            gg.pose().scale(scale, scale, 1.0F);
            gg.renderItemDecorations(font, stack, 0, 0);
            gg.pose().popPose();
        }
    }

    /** 向右的箭头：一根横杠 + 一个三角。 */
    static void arrowRight(GuiGraphics gg, int x, int y, int length, int color) {
        int barY = y - 1;
        gg.fill(x, barY, x + length - 4, barY + 2, color);
        for (int i = 0; i < 5; i++) {
            gg.fill(x + length - 5 + i, y - 4 + i, x + length - 3 + i, y + 5 - i, color);
        }
    }

    /** 向下的小箭头（流程页换行用）。 */
    static void arrowDown(GuiGraphics gg, int x, int y, int length, int color) {
        gg.fill(x - 1, y, x + 1, y + length - 4, color);
        for (int i = 0; i < 5; i++) {
            gg.fill(x - 4 + i, y + length - 5 + i, x + 5 - i, y + length - 3 + i, color);
        }
    }

    /** 小标签（稀有度、水域）。返回实际宽度。 */
    static int chip(GuiGraphics gg, Font font, Component label, int x, int y, int color, int maxWidth) {
        String text = trim(font, label.getString(), maxWidth - 8);
        int width = Math.min(maxWidth, font.width(text) + 8);
        gg.fill(x, y, x + width, y + 12, 0x40000000 | (color & 0xFFFFFF));
        gg.renderOutline(x, y, width, 12, 0x90000000 | (color & 0xFFFFFF));
        gg.drawString(font, text, x + 4, y + 2, color, false);
        return width;
    }

    /** 把小字画成 0.75 倍（画在格子角上的「+N」用）。 */
    static void tinyText(GuiGraphics gg, Font font, String text, int x, int y, int color) {
        gg.pose().pushPose();
        gg.pose().translate(x, y, 170.0F);
        gg.pose().scale(0.75F, 0.75F, 1.0F);
        gg.drawString(font, text, 0, 0, color, false);
        gg.pose().popPose();
    }

    /** 按像素宽度截断，放不下就加省略号。 */
    static String trim(Font font, String text, int maxWidth) {
        if (text == null || maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisWidth = font.width(ellipsis);
        StringBuilder builder = new StringBuilder();
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int charWidth = font.width(String.valueOf(c));
            if (width + charWidth + ellipsisWidth > maxWidth) {
                break;
            }
            builder.append(c);
            width += charWidth;
        }
        return builder.append(ellipsis).toString();
    }

    /** 居中画一段被截断的文字。 */
    static void centered(GuiGraphics gg, Font font, String text, int centerX, int y, int color, int maxWidth) {
        String trimmed = trim(font, text, maxWidth);
        gg.drawString(font, trimmed, centerX - font.width(trimmed) / 2, y, color, false);
    }

    /** 在方块图标上打一个红叉，表示「这个拿不到 / 不能合成」。 */
    static void crossOut(GuiGraphics gg, int x, int y, int size) {
        for (int i = 0; i < size; i++) {
            gg.fill(x + i, y + i, x + i + 1, y + i + 2, BAD);
            gg.fill(x + size - 1 - i, y + i, x + size - i, y + i + 2, BAD);
        }
    }

    /** 「无序合成」小角标：三个小点，表示摆放位置无所谓。 */
    static void shapelessDots(GuiGraphics gg, int x, int y) {
        gg.fill(x, y, x + 2, y + 2, ACCENT);
        gg.fill(x + 4, y, x + 6, y + 2, ACCENT);
        gg.fill(x + 8, y, x + 10, y + 2, ACCENT);
    }

    /** 按键帽：一个深色方块 + 中间一个字。 */
    static void keyCap(GuiGraphics gg, Font font, String label, int x, int y, int width, int height) {
        gg.fill(x, y, x + width, y + height, 0xFF1B3D4E);
        gg.renderOutline(x, y, width, height, 0xFF5E93A8);
        gg.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, 0xFF0B2431);
        String text = trim(font, label, width - 4);
        gg.drawString(font, text, x + (width - font.width(text)) / 2, y + (height - 8) / 2, INK, false);
    }

    /** 小圆点（「已收集」标记）。 */
    static void dot(GuiGraphics gg, int x, int y, int size, int color) {
        int half = size / 2;
        for (int i = 0; i < size; i++) {
            int inset = Math.abs(i - half) * 2 / 3;
            gg.fill(x + inset, y + i, x + size - inset, y + i + 1, color);
        }
    }
}
