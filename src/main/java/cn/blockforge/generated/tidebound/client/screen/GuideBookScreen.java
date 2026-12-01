package cn.blockforge.generated.tidebound.client.screen;

import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.guide.GuideContent;
import cn.blockforge.generated.tidebound.guide.GuideIngredient;
import cn.blockforge.generated.tidebound.guide.GuideRecipe;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tidebound Guide 的界面：一本左边有分类、右边能翻页的钓鱼手册。
 *
 * <h2>一、整本书按「虚拟画布」排版</h2>
 * <p>所有坐标写死在 360 × 244 的画布里，实际渲染时整块按窗口大小等比缩放
 * （{@link #scale()}）。这样做的原因很实际：以前做过「按面板宽度切三档布局」的界面，
 * 档位一多，测试组合就变成十几套，总有一套会重叠。固定画布只有一套排版，
 * 窗口再小也只是整体缩小，不会出现文字压文字。</p>
 *
 * <h2>二、信息以图为主</h2>
 * <ul>
 *   <li>列表页是物品图标格子（4 × 3），下面一行名字；</li>
 *   <li>详情页把配方画成真的工作台九宫格（有序）或材料列（无序），熔炉/烟熏炉/营火
 *       画成一排「材料 → 设备 → 产物」；</li>
 *   <li>没有配方的物品画「鱼竿 → 水域 → 物品」这样的获取流程；</li>
 *   <li>文字只出现在名字、稀有度、水域、时间这类短标签上。</li>
 * </ul>
 *
 * <h2>三、数据来源</h2>
 * <p>配方全部来自服务端实时发来的 {@link GuideRecipe}
 * （见 {@code GuideRecipeBook}），界面只负责画，不知道任何一条配方的内容。</p>
 */
public final class GuideBookScreen extends Screen {
    // ---- 书页几何 ----
    private static final int LEFT_X = 8;
    private static final int LEFT_W = 108;
    private static final int RIGHT_X = 120;
    private static final int RIGHT_W = 232;
    private static final int TITLE_Y = 10;
    private static final int TITLE_H = 18;
    private static final int CONTENT_X = RIGHT_X;
    private static final int CONTENT_Y = 32;
    private static final int CONTENT_W = RIGHT_W;
    private static final int CONTENT_H = 172;
    private static final int CONTENT_BOTTOM = CONTENT_Y + CONTENT_H;
    private static final int NAV_Y = 210;
    private static final int NAV_SIZE = 16;
    private static final int TAB_X = 10;
    private static final int TAB_W = 104;
    private static final int TAB_H = 27;
    private static final int TAB_GAP = 4;
    private static final int TAB_TOP = 32;

    // ---- 列表格 ----
    private static final int CARD_W = 53;
    private static final int CARD_H = 52;
    private static final int CARD_GAP_X = 6;
    private static final int CARD_GAP_Y = 6;
    private static final int CARD_COLS = 4;
    private static final int CARD_ROWS = 3;
    private static final int GRID_TOP = CONTENT_Y + 4;

    // ---- 详情页 ----
    private static final int BODY_X = CONTENT_X + 2;
    private static final int BODY_W = CONTENT_W - 4;
    private static final int BODY_TOP = 72;
    private static final int BODY_BOTTOM = CONTENT_BOTTOM - 2;

    private final List<Rect> tabRects = new ArrayList<>();
    private final List<Rect> cardRects = new ArrayList<>();

    private GuideContent content;
    private GuideContent.Category category = GuideContent.Category.GEAR;
    private int pageIndex;
    /** 正在看某个条目的详情；null 表示列表页。 */
    private GuideContent.Entry detail;

    /** 画布缩放比例（窗口太小就整体缩小，而不是重新排版）。 */
    private float scale = 1.0F;
    private int originX;
    private int originY;

    // 本帧的鼠标提示（画完、退出缩放之后再画）
    private ItemStack hoverStack;
    private Component hoverText;

    public GuideBookScreen(GuideContent content) {
        super(Component.translatable("guide.tidebound.title"));
        this.content = content;
    }

    /** 服务端刷新了数据：留在原来那一页，只换内容。 */
    public void refresh(GuideContent refreshed) {
        if (refreshed == null) {
            return;
        }
        this.content = refreshed;
        int pages = refreshed.pages(this.category).size();
        if (this.pageIndex >= pages) {
            this.pageIndex = Math.max(0, pages - 1);
        }
    }

    // ------------------------------------------------------------------
    // 布局
    // ------------------------------------------------------------------

    @Override
    protected void init() {
        float fitX = (this.width - 8.0F) / GuideTheme.CANVAS_W;
        float fitY = (this.height - 8.0F) / GuideTheme.CANVAS_H;
        this.scale = Math.max(0.35F, Math.min(1.0F, Math.min(fitX, fitY)));
        this.originX = Math.round((this.width - GuideTheme.CANVAS_W * this.scale) / 2.0F);
        this.originY = Math.round((this.height - GuideTheme.CANVAS_H * this.scale) / 2.0F);
        rebuildHitBoxes();
    }

    /** 侧栏按钮和列表格的位置是固定的，只在 init / 换分类时重算一次。 */
    private void rebuildHitBoxes() {
        this.tabRects.clear();
        for (int i = 0; i < GuideContent.Category.values().length; i++) {
            int y = TAB_TOP + i * (TAB_H + TAB_GAP);
            this.tabRects.add(new Rect(TAB_X, y, TAB_W, TAB_H));
        }
        this.cardRects.clear();
        List<GuideContent.Entry> entries = currentPageEntries();
        for (int i = 0; i < entries.size(); i++) {
            int col = i % CARD_COLS;
            int row = i / CARD_COLS;
            int x = CONTENT_X + 1 + col * (CARD_W + CARD_GAP_X);
            int y = GRID_TOP + row * (CARD_H + CARD_GAP_Y);
            this.cardRects.add(new Rect(x, y, CARD_W, CARD_H));
        }
    }

    private List<GuideContent.Entry> currentPageEntries() {
        List<GuideContent.ListPage> pages = this.content.pages(this.category);
        if (pages.isEmpty()) {
            return List.of();
        }
        int index = Math.max(0, Math.min(pages.size() - 1, this.pageIndex));
        return pages.get(index).entries();
    }

    private int pageCount() {
        return Math.max(1, this.content.pages(this.category).size());
    }

    // ------------------------------------------------------------------
    // 渲染
    // ------------------------------------------------------------------

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        this.hoverStack = null;
        this.hoverText = null;
        this.renderBackground(gg);

        float virtualMouseX = toVirtualX(mouseX);
        float virtualMouseY = toVirtualY(mouseY);

        gg.pose().pushPose();
        gg.pose().translate(this.originX, this.originY, 0);
        gg.pose().scale(this.scale, this.scale, 1.0F);

        drawFrame(gg);
        drawSidebar(gg, virtualMouseX, virtualMouseY);
        drawTitleBar(gg);
        if (this.detail == null) {
            drawList(gg, virtualMouseX, virtualMouseY);
        } else {
            drawDetail(gg, virtualMouseX, virtualMouseY);
        }
        drawNavBar(gg, virtualMouseX, virtualMouseY);

        gg.pose().popPose();

        if (this.hoverStack != null && !this.hoverStack.isEmpty()) {
            gg.renderTooltip(this.font, this.hoverStack, mouseX, mouseY);
        } else if (this.hoverText != null) {
            gg.renderTooltip(this.font, this.hoverText, mouseX, mouseY);
        }
    }

    /** 书壳：深色封面 + 左侧分类栏 + 右侧书页。 */
    private void drawFrame(GuiGraphics gg) {
        gg.fill(3, 5, GuideTheme.CANVAS_W + 3, GuideTheme.CANVAS_H + 5, 0x55000000);
        GuideTheme.panel(gg, 0, 0, GuideTheme.CANVAS_W, GuideTheme.CANVAS_H,
                GuideTheme.PANEL, GuideTheme.PANEL_EDGE);
        // 书脊
        gg.fill(LEFT_X + LEFT_W, 4, RIGHT_X - 2, GuideTheme.CANVAS_H - 4, 0xFF071822);
        gg.fill(RIGHT_X - 3, 4, RIGHT_X - 2, GuideTheme.CANVAS_H - 4, GuideTheme.PAGE_EDGE);
        // 左栏
        gg.fill(LEFT_X - 2, 4, LEFT_X + LEFT_W, GuideTheme.CANVAS_H - 4, GuideTheme.COLUMN);
        // 右页
        gg.fill(RIGHT_X, 4, RIGHT_X + RIGHT_W, GuideTheme.CANVAS_H - 4, GuideTheme.PAGE);
        // 页边装饰：顶部和底部各一条釉色细线
        gg.fill(RIGHT_X, TITLE_Y + TITLE_H + 2, RIGHT_X + RIGHT_W, TITLE_Y + TITLE_H + 3, GuideTheme.PAGE_EDGE);
        gg.fill(RIGHT_X, NAV_Y - 3, RIGHT_X + RIGHT_W, NAV_Y - 2, GuideTheme.PAGE_EDGE);
    }

    /** 左侧：书名、六个分类、鱼类收集进度。 */
    private void drawSidebar(GuiGraphics gg, float mouseX, float mouseY) {
        String title = Component.translatable("guide.tidebound.title").getString();
        GuideTheme.centered(gg, this.font, title, LEFT_X + LEFT_W / 2, 12, GuideTheme.GOLD, LEFT_W);
        gg.fill(LEFT_X + 4, 25, LEFT_X + LEFT_W - 4, 26, GuideTheme.PAGE_EDGE);

        GuideContent.Category[] categories = GuideContent.Category.values();
        for (int i = 0; i < categories.length; i++) {
            Rect rect = this.tabRects.get(i);
            GuideContent.Category tab = categories[i];
            boolean selected = tab == this.category;
            boolean hovered = rect.contains(mouseX, mouseY);
            int fill = selected ? GuideTheme.TAB_ON : hovered ? 0xFF123544 : 0xFF0E2B39;
            gg.fill(rect.x, rect.y, rect.x + rect.w, rect.y + rect.h, fill);
            if (selected) {
                gg.fill(rect.x, rect.y, rect.x + 3, rect.y + rect.h, GuideTheme.GOLD);
            }
            gg.renderOutline(rect.x, rect.y, rect.w, rect.h, selected ? GuideTheme.PAGE_EDGE : 0xFF17404F);
            GuideTheme.item(gg, tab.icon(), rect.x + 6, rect.y + 5, 1.0F);
            String label = Component.translatable(tab.getTranslationKey()).getString();
            drawSidebarLabel(gg, label, rect.x + 28, rect.y + 4, rect.w - 32,
                    selected ? GuideTheme.INK : GuideTheme.INK_DIM);
            if (hovered) {
                this.hoverText = Component.translatable(tab.getTranslationKey());
                this.hoverStack = null;
            }
        }

        // 鱼的收集进度
        int found = this.content.getFishFound();
        int total = Math.max(1, this.content.getFishTotal());
        String progress = Component.translatable("guide.tidebound.progress",
                String.valueOf(found), String.valueOf(total)).getString();
        GuideTheme.centered(gg, this.font, progress, LEFT_X + LEFT_W / 2, 214, GuideTheme.INK_DIM, LEFT_W);
        int barX = LEFT_X + 4;
        int barW = LEFT_W - 8;
        gg.fill(barX, 226, barX + barW, 232, 0xFF0A202C);
        gg.renderOutline(barX, 226, barW, 6, GuideTheme.PAGE_EDGE);
        int filled = Math.round(barW * Math.min(1.0F, (float) found / total));
        if (filled > 0) {
            gg.fill(barX + 1, 227, barX + 1 + filled, 231, GuideTheme.ACCENT);
        }
    }

    /**
     * 侧栏标签：太长就折成两行，两行还放不下就截断。
     * 中英文长度差得很多（「钓鱼船」3 个字 / "Fishing Boat" 12 个字符），所以必须折行。
     */
    private void drawSidebarLabel(GuiGraphics gg, String label, int x, int y, int maxWidth, int color) {
        if (this.font.width(label) <= maxWidth) {
            gg.drawString(this.font, label, x, y + 9, color, false);
            return;
        }
        List<String> lines = wrap(this.font, label, maxWidth, 2);
        int totalHeight = lines.size() * 9;
        int startY = y + (TAB_H - totalHeight) / 2 - 2;
        for (int i = 0; i < lines.size(); i++) {
            gg.drawString(this.font, lines.get(i), x, startY + i * 9, color, false);
        }
    }

    /** 按像素宽度折行，最多 maxLines 行，最后一行超出就截断。 */
    private static List<String> wrap(Font font, String text, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (font.width(current.toString() + c) > maxWidth && current.length() > 0) {
                lines.add(current.toString());
                current.setLength(0);
                if (lines.size() == maxLines) {
                    break;
                }
            }
            current.append(c);
        }
        if (lines.size() < maxLines && current.length() > 0) {
            lines.add(current.toString());
        }
        if (lines.size() == maxLines && font.width(lines.get(maxLines - 1)) > maxWidth) {
            lines.set(maxLines - 1, GuideTheme.trim(font, lines.get(maxLines - 1), maxWidth));
        }
        if (lines.isEmpty()) {
            lines.add("");
        }
        return lines;
    }

    /** 右侧标题条：分类名 / 条目名 + 关闭按钮。 */
    private void drawTitleBar(GuiGraphics gg) {
        gg.fill(RIGHT_X, TITLE_Y, RIGHT_X + RIGHT_W, TITLE_Y + TITLE_H, 0xFF123243);
        int textX = CONTENT_X + 4;
        int maxWidth = RIGHT_W - 26;
        if (this.detail != null) {
            Rect back = backRect();
            gg.fill(back.x, back.y, back.x + back.w, back.y + back.h, 0xFF1B4558);
            gg.renderOutline(back.x, back.y, back.w, back.h, GuideTheme.PAGE_EDGE);
            // 左箭头
            for (int i = 0; i < 4; i++) {
                gg.fill(back.x + 5 + i, back.y + 4 + i, back.x + 7 + i, back.y + 12 - i, GuideTheme.INK);
            }
            GuideTheme.item(gg, this.detail.getIcon(), back.x + back.w + 2, TITLE_Y + 1, 1.0F);
            textX = back.x + back.w + 20;
            maxWidth = RIGHT_X + RIGHT_W - 22 - textX;
            String name = this.detail.getTitle().getString();
            gg.drawString(this.font, GuideTheme.trim(this.font, name, maxWidth), textX, TITLE_Y + 5,
                    GuideTheme.INK, false);
        } else {
            Component pageTitle = currentPageTitle();
            String text = GuideTheme.trim(this.font, pageTitle.getString(), maxWidth);
            gg.drawString(this.font, text, textX, TITLE_Y + 5, GuideTheme.INK, false);
        }
        drawCloseButton(gg);
    }

    private void drawCloseButton(GuiGraphics gg) {
        Rect close = closeRect();
        gg.fill(close.x, close.y, close.x + close.w, close.y + close.h, 0xFF1B4558);
        gg.renderOutline(close.x, close.y, close.w, close.h, GuideTheme.PAGE_EDGE);
        for (int i = 0; i < 8; i++) {
            gg.fill(close.x + 4 + i, close.y + 3 + i, close.x + 5 + i, close.y + 4 + i, GuideTheme.INK_DIM);
            gg.fill(close.x + 11 - i, close.y + 3 + i, close.x + 12 - i, close.y + 4 + i, GuideTheme.INK_DIM);
        }
    }

    private Component currentPageTitle() {
        List<GuideContent.ListPage> pages = this.content.pages(this.category);
        if (pages.isEmpty()) {
            return Component.translatable(this.category.getTranslationKey());
        }
        int index = Math.max(0, Math.min(pages.size() - 1, this.pageIndex));
        return pages.get(index).title();
    }

    // ------------------------------------------------------------------
    // 列表页
    // ------------------------------------------------------------------

    private void drawList(GuiGraphics gg, float mouseX, float mouseY) {
        List<GuideContent.Entry> entries = currentPageEntries();
        if (entries.isEmpty()) {
            GuideTheme.centered(gg, this.font,
                    Component.translatable("guide.tidebound.empty").getString(),
                    CONTENT_X + CONTENT_W / 2, CONTENT_Y + 70, GuideTheme.INK_FAINT, CONTENT_W - 16);
            return;
        }
        for (int i = 0; i < entries.size() && i < this.cardRects.size(); i++) {
            drawCard(gg, entries.get(i), this.cardRects.get(i), mouseX, mouseY);
        }
    }

    private void drawCard(GuiGraphics gg, GuideContent.Entry entry, Rect rect, float mouseX, float mouseY) {
        boolean hovered = rect.contains(mouseX, mouseY);
        gg.fill(rect.x, rect.y, rect.x + rect.w, rect.y + rect.h, hovered ? 0xFF1A4A5E : 0xFF12323F);
        gg.renderOutline(rect.x, rect.y, rect.w, rect.h, hovered ? GuideTheme.GOLD : 0xFF22505F);

        int slotSize = 22;
        int slotX = rect.x + (rect.w - slotSize) / 2;
        int slotY = rect.y + 5;
        GuideTheme.slot(gg, slotX, slotY, slotSize);
        GuideTheme.item(gg, entry.getIcon(), slotX + 3, slotY + 3, 1.0F);

        String name = entry.getTitle().getString();
        GuideTheme.centered(gg, this.font, name, rect.x + rect.w / 2, rect.y + 31, GuideTheme.INK,
                rect.w - 4);

        // 鱼类：右上角标水域；已收集的左上角点一个绿点
        if (entry.getKind() == GuideContent.Kind.FISH && entry.getSpecies() != null) {
            GuideTheme.item(gg, ecologyIcon(entry.getSpecies().getEcology()), rect.x + rect.w - 13, rect.y + 3, 0.6F);
            if (entry.getCaught() > 0) {
                GuideTheme.dot(gg, rect.x + 3, rect.y + 3, 6, 0xFF5FD48A);
            }
        } else if (entry.getKind() == GuideContent.Kind.ITEM) {
            if (entry.hasRecipe()) {
                GuideTheme.dot(gg, rect.x + 3, rect.y + 3, 5, GuideTheme.ACCENT);
            } else if (entry.getObtain() == GuideContent.Obtain.CREATIVE) {
                GuideTheme.dot(gg, rect.x + 3, rect.y + 3, 5, GuideTheme.BAD);
            }
        }

        // 配方条数（多条配方的物品在角上标个小数字）
        if (entry.getRecipes().size() > 1) {
            GuideTheme.tinyText(gg, this.font, "×" + entry.getRecipes().size(),
                    rect.x + rect.w - 14, rect.y + 30, GuideTheme.INK_DIM);
        }

        if (hovered) {
            this.hoverStack = entry.getIcon();
            this.hoverText = entry.getTitle();
        }
    }

    // ------------------------------------------------------------------
    // 详情页
    // ------------------------------------------------------------------

    private void drawDetail(GuiGraphics gg, float mouseX, float mouseY) {
        GuideContent.Entry entry = this.detail;
        if (entry == null) {
            return;
        }
        // 表头：大图标 + 标签
        int iconX = CONTENT_X + 4;
        int iconY = CONTENT_Y + 4;
        GuideTheme.slot(gg, iconX, iconY, 28);
        GuideTheme.item(gg, entry.getIcon(), iconX + 4, iconY + 4, 1.25F);
        if (entry.getIcon().getCount() > 1) {
            GuideTheme.tinyText(gg, this.font, String.valueOf(entry.getIcon().getCount()),
                    iconX + 19, iconY + 18, GuideTheme.INK);
        }

        int chipX = iconX + 34;
        int chipY = iconY + 2;
        if (entry.getSpecies() != null) {
            FishSpecies species = entry.getSpecies();
            int color = GuideContent.rarityColor(species.getRarity());
            chipX += GuideTheme.chip(gg, this.font, FishText.rarity(species.getRarity()), chipX, chipY,
                    color, 96) + 4;
            if (species.isNightOnly()) {
                GuideTheme.chip(gg, this.font, Component.translatable("guide.tidebound.field.night"),
                        chipX, chipY, 0xFFB8C7E8, 90);
            }
        } else {
            guideTagChips(gg, entry, chipX, chipY);
        }

        // 正文
        gg.enableScissor(scissorX(BODY_X), scissorY(BODY_TOP), scissorX(BODY_X + BODY_W),
                scissorY(BODY_BOTTOM));
        switch (entry.getKind()) {
            case FISH -> drawFishBody(gg, entry);
            case PROCESS -> drawProcessBody(gg);
            case BOAT_CONTROLS -> drawBoatBody(gg);
            case ITEM -> drawItemBody(gg, entry);
            default -> {
            }
        }
        gg.disableScissor();
    }

    /** 非鱼条目：在表头画「有配方 / 钓上来 / 仅创造」的提示标签。 */
    private void guideTagChips(GuiGraphics gg, GuideContent.Entry entry, int x, int y) {
        if (entry.getKind() == GuideContent.Kind.PROCESS) {
            GuideTheme.chip(gg, this.font, Component.translatable("guide.tidebound.step.count", "6"),
                    x, y, GuideTheme.ACCENT, 140);
            return;
        }
        if (entry.getKind() == GuideContent.Kind.BOAT_CONTROLS) {
            GuideTheme.chip(gg, this.font, Component.translatable("guide.tidebound.field.keys"),
                    x, y, GuideTheme.ACCENT, 140);
            return;
        }
        if (entry.hasRecipe()) {
            String text = entry.getRecipes().size() > 1
                    ? Component.translatable("guide.tidebound.recipes",
                    String.valueOf(entry.getRecipes().size())).getString()
                    : Component.translatable("guide.tidebound.device."
                    + deviceKey(entry.getRecipe())).getString();
            GuideTheme.chip(gg, this.font, Component.literal(text), x, y, GuideTheme.ACCENT, 140);
            return;
        }
        if (entry.getObtain() == GuideContent.Obtain.FISHING) {
            GuideTheme.chip(gg, this.font, Component.translatable("guide.tidebound.obtain.fishing"),
                    x, y, GuideTheme.ACCENT, 140);
        } else {
            GuideTheme.chip(gg, this.font, Component.translatable("guide.tidebound.obtain.creative"),
                    x, y, GuideTheme.BAD, 140);
        }
    }

    private void drawFishBody(GuiGraphics gg, GuideContent.Entry entry) {
        FishSpecies species = entry.getSpecies();
        if (species == null) {
            return;
        }
        int iconX = CONTENT_X + 6;
        int iconY = BODY_TOP + 2;
        GuideTheme.slot(gg, iconX, iconY, 48);
        GuideTheme.item(gg, entry.getIcon(), iconX + 4, iconY + 4, 2.5F);

        int infoX = iconX + 56;
        int infoW = CONTENT_X + CONTENT_W - 6 - infoX;
        // 重量区间
        String weight = String.format(Locale.ROOT, "%.2f - %.2f kg",
                species.getMinWeight(), species.getMaxWeight());
        gg.drawString(this.font, weight, infoX, iconY + 2, GuideTheme.INK_DIM, false);
        // 水域
        GuideTheme.item(gg, ecologyIcon(species.getEcology()), infoX, iconY + 16, 0.75F);
        gg.drawString(this.font, GuideTheme.trim(this.font, FishText.ecology(species.getEcology()).getString(),
                infoW - 14), infoX + 14, iconY + 18, GuideTheme.INK, false);
        // 偏好饵
        ItemStack bait = baitIcon(species);
        GuideTheme.item(gg, bait, infoX, iconY + 30, 0.75F);
        gg.drawString(this.font, GuideTheme.trim(this.font, bait.getHoverName().getString(), infoW - 14),
                infoX + 14, iconY + 32, GuideTheme.INK_DIM, false);
        // 收集
        if (entry.getCaught() > 0) {
            GuideTheme.dot(gg, infoX, iconY + 46, 6, 0xFF5FD48A);
            GuideTheme.tinyText(gg, this.font, "x" + entry.getCaught(), infoX + 9, iconY + 44,
                    GuideTheme.INK_DIM);
        } else {
            gg.drawString(this.font,
                    GuideTheme.trim(this.font, Component.translatable("guide.tidebound.field.not_caught").getString(),
                            infoW), infoX, iconY + 44, GuideTheme.INK_FAINT, false);
        }

        // 怎么得到：鱼竿 → 水域 → 这条鱼
        int flowY = BODY_TOP + 58;
        int x = CONTENT_X + 8;
        GuideTheme.slot(gg, x, flowY, 22);
        GuideTheme.item(gg, new ItemStack(Items.FISHING_ROD), x + 3, flowY + 3, 1.0F);
        x += 22;
        GuideTheme.arrowRight(gg, x + 3, flowY + 11, 14, GuideTheme.INK_FAINT);
        x += 22;
        GuideTheme.slot(gg, x, flowY, 22);
        GuideTheme.item(gg, ecologyIcon(species.getEcology()), x + 3, flowY + 3, 1.0F);
        x += 22;
        GuideTheme.arrowRight(gg, x + 3, flowY + 11, 14, GuideTheme.INK_FAINT);
        x += 22;
        GuideTheme.slot(gg, x, flowY, 22);
        GuideTheme.item(gg, entry.getIcon(), x + 3, flowY + 3, 1.0F);
        x += 24;
        if (species.isNightOnly()) {
            GuideTheme.item(gg, new ItemStack(Items.CLOCK), x + 2, flowY + 3, 1.0F);
        }
        // 钓法
        gg.drawString(this.font,
                GuideTheme.trim(this.font,
                        FishText.method(FishingMethod.ROD_FIGHT).getString(),
                        BODY_W - 12),
                CONTENT_X + 8, flowY + 28, GuideTheme.INK_FAINT, false);
    }

    /** 「从抛竿到上鱼」六步。 */
    private void drawProcessBody(GuiGraphics gg) {
        ItemStack[] icons = {
                new ItemStack(ModItems.WOODEN_FISHING_ROD.get()),
                new ItemStack(ModItems.BAIT.get()),
                new ItemStack(Items.FISHING_ROD),
                new ItemStack(Items.WATER_BUCKET),
                new ItemStack(Items.STRING),
                new ItemStack(ModItems.FISHES.get(FishSpecies.SWORDFISH).get())
        };
        String[] labels = {
                "guide.tidebound.step.rod",
                "guide.tidebound.step.bait",
                "guide.tidebound.step.cast",
                "guide.tidebound.step.bite",
                "guide.tidebound.step.reel",
                "guide.tidebound.step.catch"
        };
        int cellW = 74;
        int cellH = 62;
        int startX = CONTENT_X + 4;
        int startY = BODY_TOP;
        for (int i = 0; i < icons.length; i++) {
            int col = i % 3;
            int row = i / 3;
            int x = startX + col * (cellW + 2);
            int y = startY + row * (cellH + 4);
            GuideTheme.slot(gg, x + 6, y, 26);
            GuideTheme.item(gg, icons[i], x + 9, y + 3, 1.25F);
            // 步骤序号
            GuideTheme.tinyText(gg, this.font, String.valueOf(i + 1), x + 1, y - 1, GuideTheme.GOLD);
            GuideTheme.centered(gg, this.font, Component.translatable(labels[i]).getString(),
                    x + 19, y + 30, GuideTheme.INK, cellW - 4);
            if (col < 2) {
                GuideTheme.arrowRight(gg, x + 34, y + 13, 30, GuideTheme.INK_FAINT);
            }
        }
    }

    /** 船的操作：按键帽 + 一句短词。 */
    private void drawBoatBody(GuiGraphics gg) {
        int x = CONTENT_X + 8;
        int y = BODY_TOP;
        GuideTheme.slot(gg, x, y, 40);
        GuideTheme.item(gg, new ItemStack(ModItems.BOAT.get()),
                x + 4, y + 4, 2.0F);
        GuideTheme.arrowRight(gg, x + 44, y + 20, 14, GuideTheme.INK_FAINT);
        GuideTheme.item(gg, new ItemStack(Items.WATER_BUCKET), x + 62, y + 12, 1.0F);
        GuideTheme.centered(gg, this.font,
                Component.translatable("guide.tidebound.key.place").getString(),
                x + 70, y + 32, GuideTheme.INK_DIM, 90);

        String[][] keys = {
                {"W", "guide.tidebound.key.forward"},
                {"S", "guide.tidebound.key.back"},
                {"A", "guide.tidebound.key.left"},
                {"D", "guide.tidebound.key.right"},
                {"Shift", "guide.tidebound.key.dismount"},
                {"RMB", "guide.tidebound.key.board"}
        };
        int keyX = CONTENT_X + 116;
        int keyY = BODY_TOP;
        for (String[] row : keys) {
            int width = Math.max(20, this.font.width(row[0]) + 8);
            GuideTheme.keyCap(gg, this.font, row[0], keyX, keyY, width, 14);
            gg.drawString(this.font, Component.translatable(row[1]).getString(),
                    keyX + width + 8, keyY + 4, GuideTheme.INK, false);
            keyY += 20;
        }
    }

    /** 普通物品：有配方画配方，没配方画获取方式。 */
    private void drawItemBody(GuiGraphics gg, GuideContent.Entry entry) {
        if (entry.hasRecipe()) {
            drawRecipes(gg, entry.getRecipes());
        } else {
            drawObtain(gg, entry);
        }
    }

    /** 没有配方的物品：画它真实的来源。 */
    private void drawObtain(GuiGraphics gg, GuideContent.Entry entry) {
        int y = BODY_TOP + 16;
        int x = CONTENT_X + 20;
        if (entry.getObtain() == GuideContent.Obtain.FISHING) {
            GuideTheme.slot(gg, x, y, 28);
            GuideTheme.item(gg, new ItemStack(Items.FISHING_ROD), x + 6, y + 6, 1.0F);
            GuideTheme.arrowRight(gg, x + 34, y + 14, 20, GuideTheme.INK_FAINT);
            GuideTheme.slot(gg, x + 60, y, 28);
            GuideTheme.item(gg, new ItemStack(Items.WATER_BUCKET), x + 66, y + 6, 1.0F);
            GuideTheme.arrowRight(gg, x + 94, y + 14, 20, GuideTheme.INK_FAINT);
            GuideTheme.slot(gg, x + 120, y, 28);
            GuideTheme.item(gg, entry.getIcon(), x + 126, y + 6, 1.0F);
            GuideTheme.centered(gg, this.font,
                    Component.translatable("guide.tidebound.obtain.fishing").getString(),
                    CONTENT_X + CONTENT_W / 2, y + 40, GuideTheme.INK_DIM, CONTENT_W - 16);
        } else {
            GuideTheme.slot(gg, x + 10, y, 28);
            GuideTheme.item(gg, new ItemStack(Items.CRAFTING_TABLE), x + 16, y + 6, 1.0F);
            GuideTheme.crossOut(gg, x + 16, y + 6, 16);
            GuideTheme.arrowRight(gg, x + 44, y + 14, 20, GuideTheme.INK_FAINT);
            GuideTheme.slot(gg, x + 70, y, 28);
            GuideTheme.item(gg, entry.getIcon(), x + 76, y + 6, 1.0F);
            GuideTheme.centered(gg, this.font,
                    Component.translatable("guide.tidebound.obtain.creative").getString(),
                    CONTENT_X + CONTENT_W / 2, y + 40, GuideTheme.BAD, CONTENT_W - 16);
        }
    }

    /**
     * 画配方。
     *
     * <p>只有一条、而且是工作台配方时画大九宫格（一格 20 像素，摆位一眼能看清）；
     * 多条（比如熏鱼有熔炉 / 烟熏炉 / 营火三种）就一行一条，全部列出来 ——
     * 不能只画其中一种，那样玩家会以为另一种做法不存在。</p>
     */
    private void drawRecipes(GuiGraphics gg, List<GuideRecipe> recipes) {
        if (recipes.size() == 1 && !recipes.get(0).isCooking()) {
            drawBigCrafting(gg, recipes.get(0));
            drawAlternatives(gg, recipes, CONTENT_X + 6, BODY_BOTTOM - 16);
            return;
        }
        int y = BODY_TOP + 2;
        for (GuideRecipe recipe : recipes) {
            if (recipe.isCooking()) {
                drawCookingRow(gg, recipe, y);
                y += 34;
            } else {
                drawCompactCraftingRow(gg, recipe, y);
                y += 34;
            }
        }
        drawAlternatives(gg, recipes, CONTENT_X + 6, Math.min(BODY_BOTTOM - 14, y + 2));
    }

    /** 大九宫格：有序配方按真实长宽摆，空格也画出来（位置才看得懂）。 */
    private void drawBigCrafting(GuiGraphics gg, GuideRecipe recipe) {
        int cell = 20;
        int outSize = 26;
        int total = cell * 3 + 10 + 16 + 10 + outSize;
        int gridX = CONTENT_X + (CONTENT_W - total) / 2;
        // 无序配方要在格子上方点三个小点；正文有裁剪区，所以整块往下让一行，别让点被裁掉
        int gridY = BODY_TOP + (recipe.getKind() == GuideRecipe.Kind.SHAPELESS ? 12 : 4);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                GuideTheme.slot(gg, gridX + col * cell, gridY + row * cell, cell);
            }
        }
        int width = Math.max(1, recipe.getWidth());
        int height = Math.max(1, recipe.getHeight());
        if (recipe.getKind() == GuideRecipe.Kind.SHAPED) {
            for (int row = 0; row < Math.min(3, height); row++) {
                for (int col = 0; col < Math.min(3, width); col++) {
                    int index = row * width + col;
                    if (index >= recipe.getGrid().size()) {
                        continue;
                    }
                    drawIngredient(gg, recipe.getGrid().get(index),
                            gridX + col * cell + 2, gridY + row * cell + 2, 1.0F);
                }
            }
        } else {
            // 无序：按顺序填，位置不代表任何东西（旁边有「无序」小点）
            List<GuideIngredient> materials = recipe.getGrid();
            for (int i = 0; i < materials.size() && i < 9; i++) {
                drawIngredient(gg, materials.get(i),
                        gridX + (i % 3) * cell + 2, gridY + (i / 3) * cell + 2, 1.0F);
            }
            GuideTheme.shapelessDots(gg, gridX, gridY - 7);
        }

        int arrowX = gridX + cell * 3 + 10;
        GuideTheme.arrowRight(gg, arrowX, gridY + cell * 3 / 2, 16, GuideTheme.INK_FAINT);
        int outX = arrowX + 26;
        int outY = gridY + (cell * 3 - outSize) / 2;
        GuideTheme.slot(gg, outX, outY, outSize);
        GuideTheme.itemWithCount(gg, this.font, recipe.outputStack(), outX + 5, outY + 5, 1.0F);

        int deviceY = gridY + cell * 3 + 4;
        drawDeviceLabel(gg, recipe, gridX, deviceY);
    }

    /** 材料格 + 角上的「+N」（这一格接受多种物品）。 */
    private void drawIngredient(GuiGraphics gg, GuideIngredient ingredient, int x, int y, float scale) {
        if (ingredient == null || ingredient.isEmpty()) {
            return;
        }
        GuideTheme.item(gg, ingredient.icon(), x, y, scale);
        if (ingredient.isMultiple()) {
            GuideTheme.tinyText(gg, this.font, "+" + ingredient.getOptionCount(),
                    x + 9, y + 9, GuideTheme.GOLD);
        }
    }

    /** 「工作台 / 熔炉 / 烟熏炉 / 营火 / 其它设备」+ 无序标记。 */
    private void drawDeviceLabel(GuiGraphics gg, GuideRecipe recipe, int x, int y) {
        ItemStack device = deviceIcon(recipe);
        GuideTheme.item(gg, device, x, y, 0.75F);
        String key = "guide.tidebound.device." + deviceKey(recipe);
        gg.drawString(this.font, GuideTheme.trim(this.font, Component.translatable(key).getString(), 110),
                x + 14, y + 4, GuideTheme.INK_DIM, false);
        if (recipe.getKind() == GuideRecipe.Kind.SHAPELESS) {
            GuideTheme.tinyText(gg, this.font,
                    Component.translatable("guide.tidebound.device.shapeless").getString(),
                    x + 74, y + 2, GuideTheme.INK_FAINT);
        }
    }

    /** 加工配方一行：材料 → 设备 → 产物 + 时间。 */
    private void drawCookingRow(GuiGraphics gg, GuideRecipe recipe, int y) {
        int rowW = 20 + 8 + 20 + 8 + 16 + 8 + 24 + 6 + 40;
        int x = CONTENT_X + (CONTENT_W - rowW) / 2;

        GuideTheme.slot(gg, x, y, 20);
        GuideIngredient input = recipe.getGrid().isEmpty() ? GuideIngredient.EMPTY : recipe.getGrid().get(0);
        drawIngredient(gg, input, x + 2, y + 2, 1.0F);
        x += 28;

        GuideTheme.slot(gg, x, y, 20);
        GuideTheme.item(gg, deviceIcon(recipe), x + 2, y + 2, 1.0F);
        x += 28;

        GuideTheme.arrowRight(gg, x, y + 10, 16, GuideTheme.INK_FAINT);
        x += 24;

        GuideTheme.slot(gg, x, y - 2, 24);
        GuideTheme.itemWithCount(gg, this.font, recipe.outputStack(), x + 4, y + 2, 1.0F);
        x += 30;

        int seconds = Math.max(1, recipe.getCookingTime() / 20);
        String time = seconds + "s";
        gg.drawString(this.font, time, x, y + 6, GuideTheme.INK_FAINT, false);
    }

    /** 多条工作台配方（少见）：缩小版九宫格。 */
    private void drawCompactCraftingRow(GuiGraphics gg, GuideRecipe recipe, int y) {
        int cell = 14;
        int rowW = cell * 3 + 8 + 14 + 8 + 22;
        int x = CONTENT_X + (CONTENT_W - rowW) / 2;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                GuideTheme.slot(gg, x + col * cell, y + row * cell, cell);
            }
        }
        int width = Math.max(1, recipe.getWidth());
        for (int i = 0; i < recipe.getGrid().size() && i < 9; i++) {
            int col = i % width;
            int row = i / width;
            if (col >= 3 || row >= 3) {
                continue;
            }
            drawIngredient(gg, recipe.getGrid().get(i), x + col * cell + 1, y + row * cell + 1, 0.75F);
        }
        GuideTheme.arrowRight(gg, x + cell * 3 + 8, y + cell * 3 / 2, 14, GuideTheme.INK_FAINT);
        GuideTheme.itemWithCount(gg, this.font, recipe.outputStack(), x + cell * 3 + 30, y + 8, 1.0F);
    }

    /** 「这一格还能放这些」：把所有多选材料的前几个图标列出来。 */
    private void drawAlternatives(GuiGraphics gg, List<GuideRecipe> recipes, int x, int y) {
        int limitX = CONTENT_X + CONTENT_W - 8;
        List<GuideIngredient> multi = new ArrayList<>();
        for (GuideRecipe recipe : recipes) {
            for (GuideIngredient ingredient : recipe.getGrid()) {
                if (ingredient.isMultiple() && !multi.contains(ingredient)) {
                    multi.add(ingredient);
                }
            }
        }
        int shown = 0;
        for (GuideIngredient ingredient : multi) {
            if (shown >= 3 || x > limitX) {
                break;
            }
            int count = Math.min(4, ingredient.getOptions().size());
            for (int i = 0; i < count; i++) {
                GuideTheme.item(gg, ingredient.icon(i), x + i * 11, y, 0.6F);
            }
            int groupW = count * 11;
            if (ingredient.getOptionCount() > count) {
                String more = "+" + (ingredient.getOptionCount() - count);
                GuideTheme.tinyText(gg, this.font, more, x + groupW, y + 4, GuideTheme.GOLD);
                groupW += this.font.width(more) * 3 / 4 + 4;
            }
            x += groupW + 8;
            shown++;
        }
    }

    // ------------------------------------------------------------------
    // 底部导航
    // ------------------------------------------------------------------

    private void drawNavBar(GuiGraphics gg, float mouseX, float mouseY) {
        Rect prev = prevRect();
        Rect next = nextRect();
        boolean hasPrev = this.pageIndex > 0;
        boolean hasNext = this.pageIndex < pageCount() - 1;
        drawNavButton(gg, prev, false, hasPrev, prev.contains(mouseX, mouseY));
        drawNavButton(gg, next, true, hasNext, next.contains(mouseX, mouseY));

        String page = Component.translatable("guide.tidebound.page",
                String.valueOf(this.pageIndex + 1), String.valueOf(pageCount())).getString();
        GuideTheme.centered(gg, this.font, page, RIGHT_X + RIGHT_W / 2, NAV_Y + 4, GuideTheme.INK_DIM, 80);
        if (this.detail != null) {
            GuideTheme.centered(gg, this.font,
                    Component.translatable("guide.tidebound.hint.back").getString(),
                    RIGHT_X + RIGHT_W / 2, NAV_Y + 14, GuideTheme.INK_FAINT, 120);
        }
    }

    private void drawNavButton(GuiGraphics gg, Rect rect, boolean right, boolean enabled, boolean hovered) {
        int fill = !enabled ? 0xFF0D2531 : hovered ? 0xFF1B4A5E : 0xFF12323F;
        gg.fill(rect.x, rect.y, rect.x + rect.w, rect.y + rect.h, fill);
        gg.renderOutline(rect.x, rect.y, rect.w, rect.h,
                enabled ? GuideTheme.PAGE_EDGE : 0xFF15323D);
        int color = enabled ? GuideTheme.INK : GuideTheme.INK_FAINT;
        int cx = rect.x + rect.w / 2;
        int cy = rect.y + rect.h / 2;
        for (int i = 0; i < 4; i++) {
            if (right) {
                gg.fill(cx - 3 + i, cy - 4 + i, cx - 2 + i, cy + 5 - i, color);
            } else {
                gg.fill(cx + 2 - i, cy - 4 + i, cx + 3 - i, cy + 5 - i, color);
            }
        }
    }

    // ------------------------------------------------------------------
    // 输入
    // ------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        float vx = toVirtualX(mouseX);
        float vy = toVirtualY(mouseY);

        if (closeRect().contains(vx, vy)) {
            onClose();
            return true;
        }
        if (prevRect().contains(vx, vy) && this.pageIndex > 0) {
            this.pageIndex--;
            rebuildHitBoxes();
            return true;
        }
        if (nextRect().contains(vx, vy) && this.pageIndex < pageCount() - 1) {
            this.pageIndex++;
            rebuildHitBoxes();
            return true;
        }
        if (this.detail != null) {
            if (backRect().contains(vx, vy)) {
                this.detail = null;
                rebuildHitBoxes();
                return true;
            }
        } else {
            for (int i = 0; i < this.cardRects.size(); i++) {
                if (this.cardRects.get(i).contains(vx, vy)) {
                    List<GuideContent.Entry> entries = currentPageEntries();
                    if (i < entries.size()) {
                        this.detail = entries.get(i);
                    }
                    return true;
                }
            }
        }
        GuideContent.Category[] categories = GuideContent.Category.values();
        for (int i = 0; i < this.tabRects.size() && i < categories.length; i++) {
            if (this.tabRects.get(i).contains(vx, vy)) {
                this.category = categories[i];
                this.pageIndex = 0;
                this.detail = null;
                rebuildHitBoxes();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> {
                if (this.pageIndex > 0) {
                    this.pageIndex--;
                    rebuildHitBoxes();
                }
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> {
                if (this.pageIndex < pageCount() - 1) {
                    this.pageIndex++;
                    rebuildHitBoxes();
                }
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (this.detail != null) {
                    this.detail = null;
                    rebuildHitBoxes();
                    return true;
                }
            }
            default -> {
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.detail == null && delta != 0.0D) {
            if (delta < 0 && this.pageIndex < pageCount() - 1) {
                this.pageIndex++;
                rebuildHitBoxes();
            } else if (delta > 0 && this.pageIndex > 0) {
                this.pageIndex--;
                rebuildHitBoxes();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    // ------------------------------------------------------------------
    // 坐标换算 + 命中框
    // ------------------------------------------------------------------

    private float scale() {
        return this.scale <= 0.0F ? 1.0F : this.scale;
    }

    private float toVirtualX(double screenX) {
        return (float) ((screenX - this.originX) / scale());
    }

    private float toVirtualY(double screenY) {
        return (float) ((screenY - this.originY) / scale());
    }

    private int scissorX(float virtualX) {
        return this.originX + Math.round(virtualX * scale());
    }

    private int scissorY(float virtualY) {
        return this.originY + Math.round(virtualY * scale());
    }

    private Rect closeRect() {
        return new Rect(RIGHT_X + RIGHT_W - NAV_SIZE - 4, TITLE_Y + 1, 14, 14);
    }

    private Rect backRect() {
        return new Rect(CONTENT_X + 2, TITLE_Y + 2, 14, 14);
    }

    private Rect prevRect() {
        return new Rect(CONTENT_X + 2, NAV_Y, NAV_SIZE, NAV_SIZE);
    }

    private Rect nextRect() {
        return new Rect(CONTENT_X + CONTENT_W - NAV_SIZE - 2, NAV_Y, NAV_SIZE, NAV_SIZE);
    }

    // ------------------------------------------------------------------
    // 图标 / 文案
    // ------------------------------------------------------------------

    /** 水域 → 一个能一眼看懂的原版方块图标。 */
    private static ItemStack ecologyIcon(FishSpecies.Ecology ecology) {
        return switch (ecology) {
            case FRESHWATER -> new ItemStack(Items.LILY_PAD);
            case COAST -> new ItemStack(Items.SAND);
            case REEF -> new ItemStack(Items.TUBE_CORAL_BLOCK);
            case OCEAN -> new ItemStack(Items.WATER_BUCKET);
            case DEEP -> new ItemStack(Items.PRISMARINE);
            default -> new ItemStack(Items.WATER_BUCKET);
        };
    }

    /** 这条鱼偏好的饵（来自真实的 {@code Bait.forSpecies} 表）。 */
    private static ItemStack baitIcon(FishSpecies species) {
        ResourceLocation id = new ResourceLocation(GuideContent.baitOf(species).getItemId());
        ItemStack stack = GuideIngredient.stackOf(id);
        return stack.isEmpty() ? new ItemStack(Items.STRING) : stack;
    }

    private static ItemStack deviceIcon(GuideRecipe recipe) {
        if (recipe == null) {
            return new ItemStack(Items.CRAFTING_TABLE);
        }
        return switch (recipe.getKind()) {
            case SMELTING -> new ItemStack(Items.FURNACE);
            case SMOKING -> new ItemStack(Items.SMOKER);
            case CAMPFIRE -> new ItemStack(Items.CAMPFIRE);
            default -> new ItemStack(Items.CRAFTING_TABLE);
        };
    }

    private static String deviceKey(GuideRecipe recipe) {
        if (recipe == null) {
            return "other";
        }
        return switch (recipe.getKind()) {
            case SMELTING -> "furnace";
            case SMOKING -> "smoker";
            case CAMPFIRE -> "campfire";
            case SHAPED, SHAPELESS -> "table";
            default -> "other";
        };
    }

    /** 虚拟坐标里的矩形。 */
    private record Rect(int x, int y, int w, int h) {
        boolean contains(float px, float py) {
            return px >= this.x && py >= this.y && px < this.x + this.w && py < this.y + this.h;
        }
    }
}
