package cn.blockforge.generated.tidebound.client.screen;

import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.fishing.FishingWorldEventManager;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.journal.JournalClue;
import cn.blockforge.generated.tidebound.network.JournalActionPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * 沉船日记的阅读界面（r49 新增）。
 *
 * <p>没有做成现代网页那种卡片，就是原版书页的样子：一块发黄的纸、深色边框、
 * 字是游戏自带字体。内容全部来自服务端发来的 {@link JournalClue}，文字全部走翻译键，
 * 所以中英文都对，不用改代码。</p>
 *
 * <pre>
 *   ┌──────────────────────────────┐
 *   │        沉船日志 · 沉船        │  ← 标题（金）
 *   │  「船沉了……货还在下面。」     │  ← 引文（灰斜体）
 *   │  那页记录写着……                │  ← 正文
 *   │  方位：东北 · 约 186 格        │  ← 关键信息（青）
 *   │  下一步：开船过去，在船体上方下水 │  ← 提示（深灰）
 *   │        [ 追踪线索 ] [ 关闭 ]   │
 *   └──────────────────────────────┘
 * </pre>
 *
 * <p>按钮点「追踪线索」只是发一个包给服务端，真正的状态在服务端（{@code ClueTracker}），
 * 界面这里只做乐观更新，按钮文字立刻变。</p>
 */
public final class JournalScreen extends Screen {
    private static final int PANEL_W = 252;
    private static final int PAD = 14;
    private static final int TEXT_W = PANEL_W - PAD * 2;

    private static final int C_PAPER = 0xC0141010;
    private static final int C_BORDER = 0xFF3A2A18;
    private static final int C_TITLE = 0xFFD166;
    private static final int C_QUOTE = 0xFF9AA7B2;
    private static final int C_BODY = 0xFFE6EDF3;
    private static final int C_INFO = 0xFF7FD4E8;
    private static final int C_HINT = 0xFFA88F6A;

    private final JournalClue clue;
    private boolean tracked;

    public JournalScreen(JournalClue clue, boolean tracked) {
        super(Component.translatable(clue.titleKey()));
        this.clue = clue;
        this.tracked = tracked;
    }

    @Override
    protected void init() {
        int panelH = panelHeight();
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - panelH) / 2;
        int buttonY = y + panelH - 28;
        if (this.clue.hasTarget()) this.addRenderableWidget(Button.builder(trackLabel(), button -> {
            ModNetwork.sendJournalAction(JournalActionPacket.ACTION_TOGGLE_TRACK);
            // 乐观更新：真正的结果由服务端回来（ClueTrackerPacket 会同步 HUD 和状态）
            this.tracked = !this.tracked;
            button.setMessage(trackLabel());
        }).bounds(x + PAD, buttonY, 108, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> this.onClose())
                .bounds(x + PANEL_W - PAD - 108, buttonY, 108, 20).build());
    }

    private Component trackLabel() {
        return Component.translatable(this.tracked
                ? "journal.tidebound.button.untrack" : "journal.tidebound.button.track");
    }

    private int panelHeight() {
        return 96 + wrap().size() * 10 + 30;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        int panelH = panelHeight();
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - panelH) / 2;

        // 纸 + 边框
        graphics.fill(x - 2, y - 2, x + PANEL_W + 2, y + panelH + 2, C_BORDER);
        graphics.fill(x, y, x + PANEL_W, y + panelH, C_PAPER);
        graphics.fill(x + PAD - 4, y + 26, x + PANEL_W - PAD + 4, y + 27, C_BORDER);

        Font font = this.font;
        int centerX = x + PANEL_W / 2;

        // 标题
        Component title = Component.translatable(this.clue.titleKey());
        graphics.drawCenteredString(font, title, centerX, y + 9, C_TITLE);

        // 引文
        Component quote = Component.translatable(this.clue.clueKey()).withStyle(style -> style.withItalic(true));
        List<FormattedCharSequence> quoteLines = font.split(quote, TEXT_W);
        int cursor = y + 34;
        for (FormattedCharSequence line : quoteLines) {
            graphics.drawString(font, line, x + PAD, cursor, C_QUOTE, false);
            cursor += 10;
        }
        cursor += 4;

        // 正文 + 关键信息 + 提示（每一行带自己的颜色）
        for (Line line : wrap()) {
            graphics.drawString(font, line.text(), x + PAD, cursor, line.color(), false);
            cursor += 10;
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** 一行文字 + 它自己的颜色。 */
    private record Line(FormattedCharSequence text, int color) {
    }

    /** 把「正文 / 关键信息 / 提示」三段按面板宽度折行，并记住每行的颜色。 */
    private List<Line> wrap() {
        Font font = this.font;
        List<Line> out = new ArrayList<>();
        for (Component line : bodyLines()) {
            for (FormattedCharSequence seq : font.split(line, TEXT_W)) {
                out.add(new Line(seq, C_BODY));
            }
        }
        for (Component line : infoLines()) {
            for (FormattedCharSequence seq : font.split(line, TEXT_W)) {
                out.add(new Line(seq, C_INFO));
            }
        }
        out.add(new Line(FormattedCharSequence.EMPTY, C_BODY));
        for (FormattedCharSequence seq : font.split(Component.translatable(this.clue.hintKey()), TEXT_W)) {
            out.add(new Line(seq, C_HINT));
        }
        return out;
    }

    private List<Component> bodyLines() {
        List<Component> lines = new ArrayList<>();
        FishSpecies species = this.clue.species();
        FishTraits traits = FishTraits.of(species);
        switch (this.clue.type()) {
            case SHIPWRECK -> lines.add(Component.translatable("journal.tidebound.body.shipwreck"));
            case RUINS -> lines.add(Component.translatable(
                    "journal.tidebound.body.ruins." + this.clue.variant()));
            case SCHOOL -> lines.add(Component.translatable("journal.tidebound.body.school",
                    FishText.itemColored(species)));
            case ECOLOGY -> lines.add(Component.translatable("journal.tidebound.body.ecology",
                    FishText.itemColored(species)));
            case RELIC -> lines.add(Component.translatable("journal.tidebound.relic.body." + this.clue.variant()));
            case STORY -> lines.add(Component.translatable(
                    "journal.tidebound.body.story." + this.clue.story()));
        }
        return lines;
    }

    private List<Component> infoLines() {
        List<Component> lines = new ArrayList<>();
        FishSpecies species = this.clue.species();
        FishTraits traits = FishTraits.of(species);
        switch (this.clue.type()) {
            case SHIPWRECK, RUINS -> bearing(lines);
            case RELIC -> {
                if (this.clue.hasTarget()) {
                    var pos = this.clue.target();
                    lines.add(Component.translatable("journal.tidebound.relic.location", pos.getX(), pos.getY(), pos.getZ()));
                }
                if (!this.clue.variant().equals("merchant")) {
                    lines.add(info("journal.tidebound.info.species", FishText.itemColored(species)));
                    lines.add(info("journal.tidebound.info.water", FishText.ecology(species.getEcology())));
                    lines.add(info("journal.tidebound.info.layer", Component.translatable(traits.depth().getTranslationKey())));
                    lines.add(info("journal.tidebound.info.activity", Component.translatable(traits.time().getTranslationKey())));
                }
            }
            case SCHOOL -> {
                bearing(lines);
                lines.add(info("journal.tidebound.info.species", FishText.itemColored(species)));
                lines.add(info("journal.tidebound.info.activity",
                        Component.translatable(traits.time().getTranslationKey())));
                lines.add(info("journal.tidebound.info.layer",
                        Component.translatable(traits.depth().getTranslationKey())));
            }
            case ECOLOGY -> {
                lines.add(info("journal.tidebound.info.species", FishText.itemColored(species)));
                lines.add(info("journal.tidebound.info.water",
                        FishText.ecology(species.getEcology())));
                lines.add(info("journal.tidebound.info.layer",
                        Component.translatable(traits.depth().getTranslationKey())));
                lines.add(info("journal.tidebound.info.activity",
                        Component.translatable(traits.time().getTranslationKey())));
                lines.add(info("journal.tidebound.info.weather",
                        Component.translatable(traits.weather().getTranslationKey())));
                lines.add(info("journal.tidebound.info.school",
                        Component.translatable(traits.school().getTranslationKey())));
            }
            case STORY -> {
                // 故事没有坐标，也没有数据可报
            }
        }
        return lines;
    }

    /** 方向和距离：只在同一个维度里才有意义。 */
    private void bearing(List<Component> lines) {
        if (!this.clue.hasTarget()) {
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (!player.level().dimension().location().toString().equals(this.clue.dimension())) {
            lines.add(Component.translatable("journal.tidebound.info.other_dimension"));
            return;
        }
        var from = player.blockPosition();
        lines.add(Component.translatable("journal.tidebound.info.bearing",
                FishingWorldEventManager.directionText(from, this.clue.target()),
                FishingWorldEventManager.blocksAway(from, this.clue.target())));
    }

    private static Component info(String key, Component value) {
        return Component.translatable(key, value);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
