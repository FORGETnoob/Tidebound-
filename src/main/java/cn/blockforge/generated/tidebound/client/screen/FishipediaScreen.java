package cn.blockforge.generated.tidebound.client.screen;

import cn.blockforge.generated.tidebound.codex.Codex;
import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.Bait;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import cn.blockforge.generated.tidebound.network.FishipediaPacket;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 鱼类图鉴（Fishipedia）界面。
 *
 * <p>从 r36.1 起每条鱼是<b>一张两行卡片</b>，不是一行十列：</p>
 * <pre>
 *   第一行： 图标 | 名称 …………… | 捕获 | 最重 | 最长
 *   第二行： 品质：… | 变种：… | 习性：… | 鱼饵：…
 * </pre>
 *
 * <p>为什么必须改：以前所有字段挤在一条 11 像素高的行里，从 panelX+226 开始画「品级 · 变种 ·
 * 作息」这一串中文，再从 panelX+268 画鱼饵 —— 两栏只隔 42 像素。中文一变长（「良品 · 变种 3 种 ·
 * 白天活动」光汉字就 100 多像素），后面那栏必然被压在下面，这就是玩家看到的「文字重叠」。
 * 只把鱼饵往右挪 20 像素治不了：窗口一窄、GUI 缩放一大，照样重叠。</p>
 *
 * <p>现在每个字段都有自己的一块矩形，宽度是 {@link Font#width} 量出来的，放不下就截断加省略号，
 * 鼠标悬停能看全文；卡片整体画在 {@code enableScissor} 里，绝不画到面板外。</p>
 *
 * <p>三档布局（按面板实际宽度自动选，不是按屏幕猜）：</p>
 * <ul>
 *   <li><b>宽</b>（≥372）：第二行四栏并排 —— 卡片 2 行</li>
 *   <li><b>中</b>（≥296）：第二行两栏，两行排完 —— 卡片 3 行</li>
 *   <li><b>窄</b>（&lt;296）：数量单独一行，四个字段竖排 —— 卡片 6 行</li>
 * </ul>
 *
 * <p>按水域分组（淡水 / 近岸 / 礁石 / 外洋 / 深海 / 通吃），没钓到也没杀过的鱼显示成「？？？」。</p>
 */
public final class FishipediaScreen extends Screen {
    // ---- 面板 ----
    /** 面板最大宽度：比 r36 的 366 宽一些，宽屏才放得下四栏 */
    private static final int MAX_PANEL_W = 430;
    private static final int MAX_PANEL_H = 244;
    /** 标题 + 列名 + 一条分隔线占的高度 */
    private static final int HEADER_H = 34;
    private static final int FOOTER_H = 18;
    private static final int PAD = 8;
    private static final int GAP = 6;
    /** 一行字的行距（字体本身 9 像素高） */
    private static final int LINE_H = 11;
    private static final int FONT_H = 9;
    /** 卡片上下内边距 */
    private static final int CARD_PAD_Y = 3;
    /** 分组标题高度：和卡片拉开差别 */
    private static final int GROUP_H = 15;
    /** 鱼图标画多大（3/4 缩放，正好和一行字对齐） */
    private static final int ICON = 12;
    // ---- 第一行右侧三列的宽度 ----
    private static final int COL_COUNT_W = 30;
    private static final int COL_WEIGHT_W = 52;
    private static final int COL_LENGTH_W = 52;
    /** 第二行字段数（稀有度 / 品质 / 变种 / 活跃 / 生态 / 鱼饵） */
    private static final int FIELD_COUNT = 6;
    /** 「尚未发现」清单里每一行的高度 */
    private static final int MISSING_ROW_H = LINE_H + 3;

    private static final int COLOR_PANEL = 0xF00E1720;
    private static final int COLOR_BORDER = 0xFF2E4250;
    private static final int COLOR_TITLE = 0xFFFFD166;
    private static final int COLOR_TEXT = 0xFFE6EDF3;
    private static final int COLOR_DIM = 0xFF7C8B98;
    private static final int COLOR_UNKNOWN = 0xFF4F5C67;
    private static final int COLOR_HEADER_BG = 0xFF16232D;
    private static final int COLOR_ACCENT = 0xFFFFD166;
    /** r71：描述那一行的颜色（比正文暗一点，不抢卡片的注意力） */
    private static final int COLOR_DESC = 0xFF9FB0BD;

    // 第二行四个字段的标签。写成常量是为了让 tools/lang_check.py 的静态扫描能扫到这些键
    // （它只认第一个参数是纯字符串字面量的翻译调用）。
    private static final Component LABEL_COUNT =
            Component.translatable("fishipedia.tidebound.field.count");
    private static final Component LABEL_GRADE =
            Component.translatable("fishipedia.tidebound.field.grade");
    private static final Component LABEL_VARIANTS =
            Component.translatable("fishipedia.tidebound.field.variants");
    private static final Component LABEL_BAIT =
            Component.translatable("fishipedia.tidebound.field.bait");
    private static final Component LABEL_ACTIVITY =
            Component.translatable("fishipedia.tidebound.field.activity");
    private static final Component LABEL_ECOLOGY =
            Component.translatable("fishipedia.tidebound.field.ecology");
    private static final Component LABEL_RARITY =
            Component.translatable("fishipedia.tidebound.field.rarity");
    private static final Component LABEL_WATER =
            Component.translatable("fishipedia.tidebound.field.water");
    // 第一行三列的列名（列名和窄屏那一行用的是同一份）
    private static final Component COL_NAME =
            Component.translatable("fishipedia.tidebound.col.name");
    private static final Component COL_COUNT =
            Component.translatable("fishipedia.tidebound.col.count");
    private static final Component COL_WEIGHT =
            Component.translatable("fishipedia.tidebound.col.weight");
    private static final Component COL_LENGTH =
            Component.translatable("fishipedia.tidebound.col.length");

    /** 第二行排几栏：宽屏 4，中等 2，窄屏 1 */
    private enum Mode {
        WIDE(4), MID(2), NARROW(1);

        final int columns;

        Mode(int columns) {
            this.columns = columns;
        }
    }

    /** 一行有三种：水域分组标题、一条鱼、未发现清单里的一行。 */
    private enum RowKind {
        GROUP, CARD, MISSING
    }

    /** 一行：分组标题、一条鱼，或者「尚未发现」清单里的一行。 */
    private static final class Row {
        final RowKind kind;
        final Component title;
        final FishSpecies species;
        final int index;
        final int height;
        /** 分组标题右边那个数字（这一组有几条鱼）；卡片行不用 */
        final int groupCount;
        /** 这一行在内容里的绝对 y（不含滚动） */
        int top;

        private Row(RowKind kind, Component title, FishSpecies species, int index, int height,
                    int groupCount) {
            this.kind = kind;
            this.title = title;
            this.species = species;
            this.index = index;
            this.height = height;
            this.groupCount = groupCount;
        }

        static Row group(Component title, int height, int groupCount) {
            return new Row(RowKind.GROUP, title, null, -1, height, groupCount);
        }

        static Row card(FishSpecies species, int index, int height) {
            return new Row(RowKind.CARD, null, species, index, height, 0);
        }

        static Row missing(FishSpecies species, int index, int height) {
            return new Row(RowKind.MISSING, null, species, index, height, 0);
        }
    }

    /** 一个字段：标签（自带冒号）+ 值 + 值的颜色 + 悬停时的补充说明（可空）。 */
    private record Field(Component label, Component value, int color, Component hover) {
        private Field(Component label, Component value, int color) {
            this(label, value, color, null);
        }
    }

    private final FishipediaPacket data;
    private final List<Row> rows = new ArrayList<>();

    private Mode mode = Mode.WIDE;
    private int cardH;
    /** 窄屏时「捕获 / 最重 / 最长」单独占一行，写在数字前面 */
    private boolean inlineNumbers;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int listTop;
    private int listBottom;
    private int contentHeight;
    /** 第一个可见行。滚动以整张卡片为单位，所以记的是行号不是像素 */
    private int scrollRow;

    /** 本帧要画的悬停提示（画完、关掉裁剪之后再画） */
    private Component hoverTooltip;
    private int hoverX;
    private int hoverY;

    public FishipediaScreen(FishipediaPacket data) {
        super(Component.translatable("fishipedia.tidebound.title"));
        this.data = data;
    }

    // ------------------------------------------------------------------
    // 布局
    // ------------------------------------------------------------------

    @Override
    protected void init() {
        // 先夹到屏幕里，再给个下限：窗口缩到很小时也不会算出负的可视区
        this.panelW = Math.min(MAX_PANEL_W, Math.max(160, this.width - 16));
        this.panelH = Math.min(MAX_PANEL_H, Math.max(80, this.height - 16));
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;
        this.listTop = this.panelY + HEADER_H;
        this.listBottom = this.panelY + this.panelH - FOOTER_H;

        // 按面板真实宽度选布局，所以 GUI Scale 变了、窗口变窄了都会重新算
        this.mode = this.panelW >= 372 ? Mode.WIDE
                : this.panelW >= 296 ? Mode.MID : Mode.NARROW;
        this.inlineNumbers = this.mode == Mode.NARROW;
        int fieldRows = (FIELD_COUNT + this.mode.columns - 1) / this.mode.columns;
        // r71：多一行「描述」，所以卡片比 r68 高一行；未发现的鱼不画描述，但行高保持一致
        int lines = 1 + (this.inlineNumbers ? 1 : 0) + fieldRows + 1;
        this.cardH = CARD_PAD_Y * 2 + FONT_H + (lines - 1) * LINE_H;

        this.rows.clear();
        for (FishSpecies.Ecology ecology : FishSpecies.Ecology.values()) {
            buildGroup(ecology);
        }
        appendMissingList();

        // 每行的绝对偏移一次算好：滚动和点击判定都用它，渲染循环里不再累加
        int top = 0;
        for (Row row : this.rows) {
            row.top = top;
            top += row.height;
        }
        this.contentHeight = top;
        this.scrollRow = clampRow(this.scrollRow);
    }

    /** 把同一水域的鱼按枚举顺序排进来。 */
    private void buildGroup(FishSpecies.Ecology ecology) {
        List<Integer> members = new ArrayList<>();
        FishSpecies[] all = FishSpecies.values();
        for (int i = 0; i < all.length; i++) {
            if (all[i].getEcology() == ecology) {
                members.add(i);
            }
        }
        if (members.isEmpty()) {
            return;
        }
        this.rows.add(Row.group(FishText.ecology(ecology), GROUP_H, members.size()));
        for (int index : members) {
            this.rows.add(Row.card(all[index], index, this.cardH));
        }
    }

    /**
     * 列表最后再挂一段「尚未发现」清单（r71）。
     *
     * <p>主列表里没钓到的鱼已经是剪影 + ？？？，但那是一路翻着找；这一段把还剩哪些、
     * 分别在什么水域、什么稀有度，集中摆在一处 —— 玩家合上书之前一眼就知道还差什么。</p>
     */
    private void appendMissingList() {
        List<Integer> missing = new ArrayList<>();
        FishSpecies[] all = FishSpecies.values();
        for (int i = 0; i < all.length; i++) {
            if (this.data.getCounts()[i] <= 0 && !this.data.getKilled()[i]) {
                missing.add(i);
            }
        }
        if (missing.isEmpty()) {
            this.rows.add(Row.group(Component.translatable("fishipedia.tidebound.missing.done"),
                    GROUP_H, 0));
            return;
        }
        this.rows.add(Row.group(Component.translatable("fishipedia.tidebound.missing.title",
                missing.size()), GROUP_H, missing.size()));
        for (int index : missing) {
            this.rows.add(Row.missing(all[index], index, MISSING_ROW_H));
        }
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        this.hoverTooltip = null;

        graphics.fill(this.panelX - 1, this.panelY - 1,
                this.panelX + this.panelW + 1, this.panelY + this.panelH + 1, COLOR_BORDER);
        graphics.fill(this.panelX, this.panelY,
                this.panelX + this.panelW, this.panelY + this.panelH, COLOR_PANEL);

        graphics.drawString(this.font, this.title, this.panelX + PAD, this.panelY + 6, COLOR_TITLE);
        Component progress = Component.translatable("fishipedia.tidebound.progress",
                this.data.getFound(), FishSpecies.values().length);
        graphics.drawString(this.font, progress,
                this.panelX + this.panelW - PAD - this.font.width(progress),
                this.panelY + 6, COLOR_DIM);

        this.drawColumnHeader(graphics);

        int viewHeight = this.listBottom - this.listTop;
        graphics.enableScissor(this.panelX + 1, this.listTop,
                this.panelX + this.panelW - 1, this.listBottom);
        try {
            this.drawRows(graphics, mouseX, mouseY, viewHeight);
        } finally {
            // 不管是正常返回还是半路抛异常，裁剪状态都必须还原
            graphics.disableScissor();
        }

        this.drawScrollbar(graphics, viewHeight);

        Component hint = Component.translatable("fishipedia.tidebound.hint_researched",
                researchedCount(), FishSpecies.values().length);
        graphics.drawString(this.font, hint, this.panelX + PAD, this.listBottom + 4, COLOR_DIM);
        Component close = Component.translatable("fishipedia.tidebound.close");
        graphics.drawString(this.font, close,
                this.panelX + this.panelW - PAD - this.font.width(close),
                this.listBottom + 4, COLOR_UNKNOWN);

        // 提示画在裁剪区外面，否则会被裁掉一半
        if (this.hoverTooltip != null) {
            graphics.renderTooltip(this.font, this.hoverTooltip, this.hoverX, this.hoverY);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /**
     * 列名。只有「数字在第一行」时才需要列名；窄屏把数字换成带标签的一行，就不再画列名，
     * 免得出现「没有对应列」的标题。
     */
    private void drawColumnHeader(GuiGraphics graphics) {
        if (this.inlineNumbers) {
            return;
        }
        int y = this.panelY + 20;
        int rightEdge = this.panelX + this.panelW - PAD;
        int lengthLeft = rightEdge - COL_LENGTH_W;
        int weightRight = lengthLeft - GAP;
        int weightLeft = weightRight - COL_WEIGHT_W;
        int countRight = weightLeft - GAP;
        int countLeft = countRight - COL_COUNT_W;

        graphics.drawString(this.font, COL_NAME, this.panelX + PAD + ICON + GAP, y, COLOR_DIM, false);
        rightAligned(graphics, COL_COUNT, countRight, y, COLOR_DIM);
        rightAligned(graphics, COL_WEIGHT, weightRight, y, COLOR_DIM);
        rightAligned(graphics, COL_LENGTH, rightEdge, y, COLOR_DIM);
        // 一条分隔线，把列名和列表分开
        graphics.fill(this.panelX + PAD, this.panelY + 31,
                this.panelX + this.panelW - PAD, this.panelY + 32, 0x402E4250);
    }

    private void drawRows(GuiGraphics graphics, int mouseX, int mouseY, int viewHeight) {
        int first = this.scrollRow;
        if (first >= this.rows.size()) {
            return;
        }
        int scroll = this.rows.get(first).top;
        for (int i = first; i < this.rows.size(); i++) {
            Row row = this.rows.get(i);
            int y = this.listTop + row.top - scroll;
            if (y >= this.listBottom) {
                break;
            }
            // 只画「整张都在可视区里」的卡片：滚动时不会出现半截文字
            if (y < this.listTop || (y + row.height > this.listBottom
                    && row.height <= viewHeight)) {
                continue;
            }
            switch (row.kind) {
                case GROUP -> this.drawGroupHeader(graphics, row, y);
                case CARD -> this.drawCard(graphics, row, y, mouseX, mouseY);
                case MISSING -> this.drawMissingRow(graphics, row, y, mouseX, mouseY);
                default -> {
                }
            }
        }
    }

    private void drawGroupHeader(GuiGraphics graphics, Row row, int y) {
        int x = this.panelX + 1;
        int w = this.panelW - 2;
        graphics.fill(x, y, x + w, y + row.height - 2, COLOR_HEADER_BG);
        graphics.fill(x, y, x + 2, y + row.height - 2, COLOR_ACCENT);
        Component title = row.title == null
                ? Component.translatable("fishipedia.tidebound.unknown") : row.title;
        graphics.drawString(this.font, title, x + PAD, y + 3, COLOR_DIM);
        String count = Integer.toString(row.groupCount);
        graphics.drawString(this.font, count,
                x + w - PAD - this.font.width(count), y + 3, COLOR_UNKNOWN);
    }

    /** 一张鱼卡片。所有字段都先量宽度再画，超宽截断＋悬停看全文。 */
    private void drawCard(GuiGraphics graphics, Row row, int y, int mouseX, int mouseY) {
        FishSpecies species = row.species;
        int index = row.index;
        int count = this.data.getCounts()[index];
        boolean killed = this.data.getKilled()[index];
        // r71：解锁条件收严 —— 只有「真的钓上来过」才显示名字和描述。
        // 杀过活鱼（野外遇见过）只解锁一行提示，不推进已发现数。
        boolean discovered = count > 0;

        int x = this.panelX + 1;
        int w = this.panelW - 2;
        // 隔一行铺一层很淡的底，卡片之间、卡片和分组标题之间一眼能分开
        if ((index & 1) == 0) {
            graphics.fill(x, y, x + w, y + row.height - 1, 0x14FFFFFF);
        }
        int line1Y = y + CARD_PAD_Y;
        int rightEdge = x + w - PAD;
        int lengthLeft = rightEdge - COL_LENGTH_W;
        int weightRight = lengthLeft - GAP;
        int weightLeft = weightRight - COL_WEIGHT_W;
        int countRight = weightLeft - GAP;
        int countLeft = countRight - COL_COUNT_W;
        int nameX = x + PAD + ICON + GAP;
        // 窄屏把数字挪到下一行，名字就能用整行宽度
        int nameMaxW = Math.max(24, (this.inlineNumbers ? rightEdge : countLeft - GAP) - nameX);

        // ---- 图标：发现的画物品图标，没发现的画剪影（r71：从「?」方框改成真的鱼形剪影） ----
        int iconX = x + PAD;
        if (discovered) {
            graphics.pose().pushPose();
            graphics.pose().translate(iconX, line1Y, 0.0F);
            graphics.pose().scale(0.75F, 0.75F, 1.0F);
            graphics.renderItem(itemOf(species), 0, 0);
            graphics.pose().popPose();
        } else {
            FishSilhouette.draw(graphics, species, iconX, line1Y, ICON);
        }

        // ---- 名称 ----
        int nameColor = discovered ? colorOf(species.getRarity().getColor()) : COLOR_UNKNOWN;
        Component name = discovered
                ? FishText.item(species)
                : Component.translatable("fishipedia.tidebound.unknown");
        drawClipped(graphics, name, nameX, line1Y, nameMaxW, nameColor,
                mouseX, mouseY, line1Y);

        if (!discovered) {
            return;
        }

        if (!this.inlineNumbers) {
            String countText = Integer.toString(count);
            rightAligned(graphics, countText, countRight, line1Y, COLOR_TEXT);

            String weight = String.format(Locale.ROOT, "%.2fkg", this.data.getWeights()[index]);
            drawClipped(graphics, Component.literal(weight), weightRight - COL_WEIGHT_W,
                    line1Y, COL_WEIGHT_W, COLOR_TEXT, mouseX, mouseY, line1Y, weightRight);

            String length = String.format(Locale.ROOT, "%.1fcm", this.data.getLengths()[index]);
            drawClipped(graphics, Component.literal(length), lengthLeft, line1Y,
                    COL_LENGTH_W, COLOR_TEXT, mouseX, mouseY, line1Y, rightEdge);
        }

        // ---- 第二行起的字段 ----
        List<Field> fields = this.fieldsOf(species, index);
        int fieldY = line1Y + (this.inlineNumbers ? LINE_H * 2 : LINE_H);
        if (this.inlineNumbers) {
            // 窄屏：数量单独一行，字段全部带标签，不需要列名
            String numbers = String.format(Locale.ROOT, "%s %d   %s %s   %s %s",
                    LABEL_COUNT.getString(), count,
                    COL_WEIGHT.getString(),
                    String.format(Locale.ROOT, "%.2fkg", this.data.getWeights()[index]),
                    COL_LENGTH.getString(),
                    String.format(Locale.ROOT, "%.1fcm", this.data.getLengths()[index]));
            drawClipped(graphics, Component.literal(numbers), x + PAD + ICON + GAP,
                    line1Y + LINE_H, w - PAD * 2 - ICON - GAP, COLOR_DIM,
                    mouseX, mouseY, line1Y + LINE_H);
        }

        int columns = this.mode.columns;
        int avail = w - PAD * 2;
        int fieldRows = (fields.size() + columns - 1) / columns;
        for (int i = 0; i < fields.size(); i += columns) {
            List<Field> line = fields.subList(i, Math.min(fields.size(), i + columns));
            int lineY = fieldY + (i / columns) * LINE_H;
            this.drawFieldLine(graphics, line, x + PAD, lineY, avail, mouseX, mouseY);
        }

        // ---- 最后一行：这种鱼的一句话描述（r71）----
        int descY = fieldY + fieldRows * LINE_H;
        if (discovered) {
            Component desc = Component.translatable("fish.tidebound." + species.getId() + ".desc");
            drawClipped(graphics, desc, x + PAD, descY, w - PAD * 2 - 2, COLOR_DESC,
                    mouseX, mouseY, descY);
        } else if (killed) {
            // 野外遇见过、甚至打死过，但没钓上来：给一行提示，不剧透名字
            drawClipped(graphics, Component.translatable("fishipedia.tidebound.seen_wild"),
                    x + PAD, descY, w - PAD * 2 - 2, COLOR_UNKNOWN, mouseX, mouseY, descY);
        }
    }

    /**
     * 「尚未发现」清单里的一行：剪影 + ？？？ + 水域 + 稀有度。
     *
     * <p>不写名字、也不写描述 —— 没钓到就是没钓到，清单只告诉你「还差几条、在什么水域、
     * 大概多稀罕」，剩下的得自己下水去碰。</p>
     */
    private void drawMissingRow(GuiGraphics graphics, Row row, int y, int mouseX, int mouseY) {
        FishSpecies species = row.species;
        int x = this.panelX + 1;
        int w = this.panelW - 2;
        int textY = y + 2;
        FishSilhouette.draw(graphics, species, x + PAD, textY - 2, ICON);
        int textX = x + PAD + ICON + GAP;
        Component line = Component.translatable("fishipedia.tidebound.missing.line",
                FishText.ecology(species.getEcology()),
                FishText.rarity(species.getRarity()));
        drawClipped(graphics, line, textX, textY, w - (textX - x) - PAD, COLOR_UNKNOWN,
                mouseX, mouseY, textY);
    }

    /**
     * 品质 / 变种 / 活跃 / 生态 / 鱼饵 五块。
     *
     * <p>r48 起「生态」这一栏来自 {@link FishTraits}：作息、天气偏好、水层、群性。
     * 没被捕获 / 观察 / 声呐发现过之前显示成问号 —— 图鉴是「研究工具」，
     * 资料得自己一点点解锁，不是开局全给你。</p>
     */
    private List<Field> fieldsOf(FishSpecies species, int index) {
        FishGrade grade = FishGrade.byIndex(this.data.getGrades()[index]);
        int variantCount = variantCount(this.data.getVariants()[index]);
        boolean baitKnown = this.data.getBaits()[index];
        FishTraits traits = FishTraits.of(species);
        int ecoMask = this.data.getEcoMasks()[index];
        boolean ecoKnown = (ecoMask & (Codex.ECO_CAUGHT | Codex.ECO_OBSERVED | Codex.ECO_CLUE)) != 0;
        boolean kept = this.data.getKept()[index];

        Component habit = ecoKnown
                ? Component.translatable(traits.time().getTranslationKey())
                : Component.translatable("fishipedia.tidebound.unknown");
        Component ecology = ecoKnown
                ? Component.translatable("fishipedia.tidebound.ecology_value",
                        Component.translatable(traits.weather().getTranslationKey()),
                        Component.translatable(traits.depth().getTranslationKey()),
                        Component.translatable(traits.school().getTranslationKey()))
                : Component.translatable("fishipedia.tidebound.unknown");
        Component variants = Component.translatable("fishipedia.tidebound.variants", variantCount);
        Component bait = baitKnown
                ? FishText.bait(Bait.forSpecies(species))
                : Component.translatable("fishipedia.tidebound.bait_unknown");

        // 悬停补充：首见地点 / 养殖记录 / 是否见过它的招牌动作
        Component hover = ecoKnown
                ? Component.translatable("fishipedia.tidebound.first_seen",
                        prettyBiome(this.data.getBiomes()[index]), firstSeenText(index),
                        kept ? Component.translatable("fishipedia.tidebound.kept")
                                : Component.translatable("fishipedia.tidebound.not_kept"))
                : Component.translatable("fishipedia.tidebound.ecology_locked");

        List<Field> fields = new ArrayList<>(FIELD_COUNT);
        // r71：稀有度单独一栏（名字颜色只是个提示，明写出来才算「图鉴」）
        fields.add(new Field(LABEL_RARITY, FishText.rarity(species.getRarity()),
                colorOf(species.getRarity().getColor())));
        fields.add(new Field(LABEL_GRADE, FishText.grade(grade), colorOf(grade.getColor())));
        fields.add(new Field(LABEL_WATER, FishText.ecology(species.getEcology()), COLOR_TEXT));
        fields.add(new Field(LABEL_VARIANTS, variants, COLOR_TEXT));
        fields.add(new Field(LABEL_ACTIVITY, habit, ecoKnown ? COLOR_TEXT : COLOR_UNKNOWN));
        fields.add(new Field(LABEL_ECOLOGY, ecology, ecoKnown ? COLOR_TEXT : COLOR_UNKNOWN, hover));
        fields.add(new Field(LABEL_BAIT, bait, baitKnown ? COLOR_TEXT : COLOR_UNKNOWN));
        return fields;
    }

    /**
     * 第一次见到的世界时间 → 「第 N 天 06:20」。
     *
     * <p>只写「第几天」不够：同一个玩家可能第 3 天早上和晚上各钓过一次，
     * 时间点才是「第一次」真正有用的信息。换算和原版时钟一致（0 tick = 06:00）。</p>
     */
    private Component firstSeenText(int index) {
        long time = this.data.getFirstCaught()[index];
        if (time <= 0L) {
            return Component.translatable("fishipedia.tidebound.unknown");
        }
        long day = time / 24000L + 1L;
        int clock = (int) ((time % 24000L) / 1000L + 6L) % 24;
        int minute = (int) ((time % 1000L) * 60L / 1000L);
        return Component.translatable("fishipedia.tidebound.day_time", day,
                String.format(Locale.ROOT, "%02d:%02d", clock, minute));
    }

    /** {@code minecraft:deep_cold_ocean} → {@code deep cold ocean}。 */
    private static String prettyBiome(String id) {
        if (id == null || id.isBlank()) {
            return Component.translatable("fishipedia.tidebound.unknown").getString();
        }
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return path.replace('_', ' ');
    }

    /**
     * 一排字段。先按内容量宽度：放得下就平均分配多余空间，放不下就等分并且各自截断。
     * 无论哪种情况，每个字段都不会画到自己的矩形外面。
     */
    private void drawFieldLine(GuiGraphics graphics, List<Field> fields, int x, int y,
                               int avail, int mouseX, int mouseY) {
        int n = fields.size();
        if (n == 0) {
            return;
        }
        int gaps = GAP * (n - 1);
        int[] natural = new int[n];
        int total = 0;
        for (int i = 0; i < n; i++) {
            Field field = fields.get(i);
            natural[i] = this.font.width(field.label()) + 3 + this.font.width(field.value());
            total += natural[i];
        }
        int[] widths = new int[n];
        if (total + gaps <= avail) {
            int extra = (avail - gaps - total) / n;
            for (int i = 0; i < n; i++) {
                widths[i] = natural[i] + extra;
            }
        } else {
            int each = Math.max(24, (avail - gaps) / n);
            for (int i = 0; i < n; i++) {
                widths[i] = each;
            }
        }

        int cursor = x;
        for (int i = 0; i < n; i++) {
            Field field = fields.get(i);
            if (field.hover() != null && mouseY >= y && mouseY <= y + FONT_H
                    && mouseX >= cursor && mouseX <= cursor + widths[i]) {
                this.hoverTooltip = field.hover();
                this.hoverX = mouseX;
                this.hoverY = mouseY;
            }
            int labelW = this.font.width(field.label());
            int valueW = widths[i] - labelW - 3;
            if (valueW < 10) {
                // 连标签都放不下：只画截断后的值，标签放弃（悬停能看到全的）
                drawClipped(graphics, field.value(), cursor, y, widths[i], field.color(),
                        mouseX, mouseY, y, -1);
            } else {
                graphics.drawString(this.font, field.label(), cursor, y, COLOR_DIM);
                drawClipped(graphics, field.value(), cursor + labelW + 3, y, valueW,
                        field.color(), mouseX, mouseY, y, -1);
            }
            cursor += widths[i] + GAP;
        }
    }

    private void drawScrollbar(GuiGraphics graphics, int viewHeight) {
        if (this.contentHeight <= viewHeight) {
            return;
        }
        int barX = this.panelX + this.panelW - 4;
        int barHeight = Math.max(12, viewHeight * viewHeight / this.contentHeight);
        int scroll = this.scrollTop();
        int maxScroll = Math.max(1, this.contentHeight - viewHeight);
        int barY = this.listTop + (viewHeight - barHeight) * scroll / maxScroll;
        graphics.fill(barX, this.listTop, barX + 2, this.listBottom, 0x40000000);
        graphics.fill(barX, barY, barX + 2, barY + barHeight, COLOR_BORDER);
    }

    // ------------------------------------------------------------------
    // 文本工具：量宽度、截断、右对齐、悬停提示
    // ------------------------------------------------------------------

    /** 右对齐画一段文字。 */
    private void rightAligned(GuiGraphics graphics, Component text, int rightX, int y, int color) {
        graphics.drawString(this.font, text, rightX - this.font.width(text), y, color, false);
    }

    private void rightAligned(GuiGraphics graphics, String text, int rightX, int y, int color) {
        graphics.drawString(this.font, text, rightX - this.font.width(text), y, color, false);
    }

    /** 左对齐画，超宽截断加省略号；真的被截了才登记悬停提示。 */
    private void drawClipped(GuiGraphics graphics, Component text, int x, int y, int maxW,
                             int color, int mouseX, int mouseY, int hitY) {
        drawClipped(graphics, text, x, y, maxW, color, mouseX, mouseY, hitY, -1);
    }

    /**
     * @param rightX 右对齐时的右边界，-1 表示左对齐
     * @param hitY   用来判断鼠标是否停在这一行的 y
     */
    private void drawClipped(GuiGraphics graphics, Component text, int x, int y, int maxW,
                             int color, int mouseX, int mouseY, int hitY, int rightX) {
        String full = text.getString();
        String shown = this.fit(full, maxW);
        int drawX = rightX < 0 ? x : rightX - this.font.width(shown);
        graphics.drawString(this.font, shown, drawX, y, color, false);
        if (!shown.equals(full)
                && mouseX >= drawX && mouseX <= drawX + this.font.width(shown)
                && mouseY >= hitY && mouseY <= hitY + FONT_H) {
            // 截断了才给提示：完整内容永远看得到
            this.hoverTooltip = text;
            this.hoverX = mouseX;
            this.hoverY = mouseY;
        }
    }

    /** 放得下原样返回，放不下按像素截断并补一个省略号。 */
    private String fit(String text, int maxW) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (maxW <= 0) {
            return "";
        }
        if (this.font.width(text) <= maxW) {
            return text;
        }
        int ellipsis = this.font.width("…");
        if (maxW <= ellipsis) {
            return "…";
        }
        return this.font.plainSubstrByWidth(text, maxW - ellipsis) + "…";
    }

    /** 已解锁生态资料的鱼种数（底部那行「已研究 N/55」）。 */
    private int researchedCount() {
        int count = 0;
        for (int mask : this.data.getEcoMasks()) {
            if ((mask & (Codex.ECO_CAUGHT | Codex.ECO_OBSERVED | Codex.ECO_CLUE)) != 0) {
                count++;
            }
        }
        return count;
    }

    private static ItemStack itemOf(FishSpecies species) {
        return new ItemStack(ModItems.FISHES.get(species).get());
    }

    private static int variantCount(int mask) {
        int count = 0;
        for (FishVariant variant : FishVariant.values()) {
            if (variant != FishVariant.NORMAL && (mask & (1 << variant.ordinal())) != 0) {
                count++;
            }
        }
        return count;
    }

    private static int colorOf(ChatFormatting formatting) {
        if (formatting == null || formatting.getColor() == null) {
            return COLOR_TEXT;
        }
        return 0xFF000000 | formatting.getColor();
    }

    // ------------------------------------------------------------------
    // 滚动：以整张卡片为单位
    // ------------------------------------------------------------------

    private int scrollTop() {
        return this.rows.isEmpty() ? 0 : this.rows.get(this.clampRow(this.scrollRow)).top;
    }

    private int maxScrollRow() {
        int viewHeight = this.listBottom - this.listTop;
        int maxScroll = Math.max(0, this.contentHeight - viewHeight);
        int row = 0;
        for (int i = 0; i < this.rows.size(); i++) {
            if (this.rows.get(i).top <= maxScroll) {
                row = i;
            } else {
                break;
            }
        }
        return Math.max(0, row);
    }

    private int clampRow(int row) {
        return Math.max(0, Math.min(maxScrollRow(), row));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta == 0.0D) {
            return true;
        }
        int step = delta > 0 ? -1 : 1;
        this.scrollRow = clampRow(this.scrollRow + step);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int viewHeight = this.listBottom - this.listTop;
        int perPage = Math.max(1, viewHeight / Math.max(1, this.cardH + LINE_H));
        switch (keyCode) {
            case 264 -> { // 下方向键
                this.scrollRow = clampRow(this.scrollRow + 1);
                return true;
            }
            case 265 -> { // 上方向键
                this.scrollRow = clampRow(this.scrollRow - 1);
                return true;
            }
            case 267 -> { // PageDown
                this.scrollRow = clampRow(this.scrollRow + perPage);
                return true;
            }
            case 266 -> { // PageUp
                this.scrollRow = clampRow(this.scrollRow - perPage);
                return true;
            }
            default -> {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
