package cn.blockforge.generated.tidebound.client.hud;

import cn.blockforge.generated.tidebound.client.FishingKeyMappings;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.network.FightStatePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * 钓鱼时快捷栏上方那一小块 HUD。
 *
 * <p>r46 之前这些信息是塞在动作栏里的一行字（{@code 张力 ███░░ 62% 鱼的体力 …}），
 * 字条只有 8 格、看不出「安全区在哪」，而且动作栏是服务端拼的文本 ——
 * 服务端不知道你把「泄力」键改成了什么，提示就只能写死。</p>
 *
 * <p>现在改成用原版字体和颜色画：</p>
 * <pre>
 *        搏鱼中 · 大西洋鲑（稀有）
 *   张力 [████████▒▒▒▒▒▒]  62%
 *   收线 [██████░░░░░░░░]  48%
 *   体力 [█████░░░░░░░░░]
 *        右键收线 · 按住 [R] 泄力
 * </pre>
 *
 * <p>几条硬要求：</p>
 * <ul>
 *   <li>不进准星范围、不挡视野，位置固定在中下方快捷栏上方；</li>
 *   <li>只有细细的条底色，没有整块半透明面板；</li>
 *   <li>所有文字走翻译键，按键名走 {@link FishingKeyMappings#keyBadge()}，玩家改键后自动跟着变；</li>
 *   <li>数值是服务端推过来的，这里只做平滑，不参与任何判定。</li>
 * </ul>
 */
public final class FishingHudOverlay implements IGuiOverlay {
    private static final int BAR_W = 132;
    /** 条右边留给百分比文字的宽度。 */
    private static final int PERCENT_W = 30;
    private static final int TOTAL_W = BAR_W + PERCENT_W;
    /** 安全区 / 正常 / 过松 / 危险 四档颜色（不带 alpha）。 */
    private static final int C_SAFE = 0x63C463;
    private static final int C_OK = 0x55FF55;
    private static final int C_SLACK = 0x9AA7B2;
    private static final int C_DANGER = 0xFF5555;
    private static final int C_CRITICAL = 0xFF3030;
    private static final int C_PROGRESS = 0xF2C94C;
    private static final int C_STAMINA = 0x55D6D6;
    private static final int C_TEXT = 0xE6EDF3;
    private static final int C_DIM = 0x9AA7B2;
    private static final int C_HELD = 0xFFE066;
    /** r71：利维坦提示的两种颜色（脉动用），暗红 ↔ 暗金，不用荧光色。 */
    private static final int C_LEGEND_DARK = 0x8E1F2A;
    private static final int C_LEGEND_GOLD = 0xE0B24C;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (!FishingHudClient.isVisible()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null) {
            return;
        }
        FishingHudClient.smooth();

        Font font = minecraft.font;
        long now = Util.getMillis();
        long age = now - FishingHudClient.getStageAt();
        byte stage = FishingHudClient.getStage();
        if (stage != FightStatePacket.STAGE_FIGHTING) {
            return;
        }

        // r61：HUD 只在搏鱼时出现；整体淡入 180ms，不加任何整屏闪烁，也不再有结束提示行。
        float alpha = Math.max(0.0F, Math.min(1.0F, age / 180.0F));
        if (alpha <= 0.01F) {
            return;
        }

        int left = (screenWidth - TOTAL_W) / 2;
        // 屏幕矮（GUI 缩放拉得很大）时换成紧凑版：去掉体力条、行距收紧，
        // 这样「搏鱼中」这一块不会顶到准星上，也不会压到动作栏和物品名。
        boolean compact = screenHeight < 300;
        int bottom = compact ? screenHeight - 72 : screenHeight - 74;
        int centerX = left + TOTAL_W / 2;

        renderFight(graphics, font, left, centerX, bottom, alpha, now, compact);
    }

    // ------------------------------------------------------------------
    // 各阶段
    // ------------------------------------------------------------------

    private static void renderFight(GuiGraphics graphics, Font font, int left, int centerX, int bottom,
                                    float alpha, long now, boolean compact) {
        int barX = left;
        int headerY = compact ? bottom - 40 : bottom - 46;
        int tensionY = compact ? bottom - 28 : bottom - 33;
        int progressY = compact ? bottom - 18 : bottom - 22;

        // ---- 第一行：阶段 + 鱼名（稀有度决定颜色） ----
        // r71：利维坦不走这一行 —— 搏斗中途只提示「深海巨物正在挣扎」，名字留到真的拖上来。
        FishSpecies species = speciesOrNull(FishingHudClient.getSpecies());
        if (FishingHudClient.isLegendary()) {
            // 暗红到金之间缓慢脉动，0.9 秒一个来回；不用整屏闪烁，不刺眼
            float pulse = 0.5F + 0.5F * (float) Math.sin(now / 145.0D);
            int color = lerpRgb(C_LEGEND_DARK, C_LEGEND_GOLD, pulse);
            drawCentered(graphics, font,
                    fade(Component.translatable("fight.tidebound.hud_legendary"), color, alpha),
                    centerX, headerY);
        } else {
            MutableComponent header = fade(Component.translatable("fight.tidebound.hud_fighting"), C_DIM, alpha)
                    .append(raw(" · ", 0x5A6470, alpha));
            if (species != null) {
                header.append(fade(FishText.itemColored(species),
                        colorOf(species.getRarity().getColor()), alpha));
            }
            drawCentered(graphics, font, header, centerX, headerY);
        }

        // ---- 张力条（带安全区） ----
        drawTensionBar(graphics, font, barX, tensionY, alpha, now);
        // ---- 收线进度 ----
        drawBar(graphics, font, barX, progressY, BAR_W, 4,
                0.01F * FishingHudClient.getProgress(), C_PROGRESS, alpha);
        drawPercent(graphics, font, barX + BAR_W + 4, progressY,
                Math.round(FishingHudClient.getProgress()), C_PROGRESS, alpha);
        // ---- 鱼的体力（紧凑版为了不顶到准星，这一行省掉）----
        if (!compact) {
            drawBar(graphics, font, barX, bottom - 15, BAR_W, 3, FishingHudClient.getStamina(),
                    FishingHudClient.isExhausted() ? 0x666666 : C_STAMINA, alpha);
        }

        // ---- 按键提示（读的是玩家自己绑定的键） ----
        drawCentered(graphics, font, hintFor(alpha), centerX, bottom - 8);
    }

    /** 底部那行提示：按当前张力给出该做什么，键名来自玩家自己的设置。 */
    private static Component hintFor(float alpha) {
        String keyName = "[" + FishingKeyMappings.keyName().getString() + "]";
        if (FishingHudClient.isHeld()) {
            // 正按着泄力键：高亮一下，让玩家确认服务端收到这个状态了
            return Component.literal("● ")
                    .append(Component.translatable("fight.tidebound.hud_hint_holding", keyName))
                    .withStyle(style -> style.withColor(TextColor.fromRgb(withAlpha(C_HELD, alpha))));
        }
        Component text;
        int color;
        if (FishingHudClient.isCritical() || FishingHudClient.isTooTight()) {
            text = Component.translatable("fight.tidebound.hud_hint_high", keyName);
            color = C_DANGER;
        } else if (FishingHudClient.isTooSlack()) {
            text = Component.translatable("fight.tidebound.hud_hint_low", keyName);
            color = C_SLACK;
        } else if (FishingHudClient.isExhausted()) {
            text = Component.translatable("fight.tidebound.hud_hint_exhausted", keyName);
            color = C_OK;
        } else {
            text = Component.translatable("fight.tidebound.hud_hint_ok", keyName);
            color = C_TEXT;
        }
        return fade(text, color, alpha);
    }

    // ------------------------------------------------------------------
    // 条
    // ------------------------------------------------------------------

    private static void drawTensionBar(GuiGraphics graphics, Font font, int x, int y, float alpha, long now) {
        float tension = clampPct(FishingHudClient.getTension());
        float low = clampPct(FishingHudClient.getBandLow());
        float high = clampPct(FishingHudClient.getBandHigh());
        boolean tight = FishingHudClient.isTooTight();
        boolean critical = FishingHudClient.isCritical();
        int color = critical ? C_CRITICAL : tight ? C_DANGER
                : FishingHudClient.isTooSlack() ? C_SLACK : C_OK;

        // 底色 + 细边框
        graphics.fill(x - 1, y - 1, x + BAR_W + 1, y + 7, withAlpha(0x000000, alpha * 0.55F));
        graphics.fill(x, y, x + BAR_W, y + 6, withAlpha(0x101010, alpha * 0.60F));

        // 安全区：淡绿底 + 两条边界线（这就是「该把张力维持在哪」）
        int zoneX = x + Math.round(BAR_W * low / 100.0F);
        int zoneW = Math.max(2, Math.round(BAR_W * (high - low) / 100.0F));
        graphics.fill(zoneX, y, zoneX + zoneW, y + 6, withAlpha(C_SAFE, alpha * 0.22F));
        graphics.fill(zoneX, y, zoneX + 1, y + 6, withAlpha(C_SAFE, alpha * 0.85F));
        graphics.fill(zoneX + zoneW - 1, y, zoneX + zoneW, y + 6, withAlpha(C_SAFE, alpha * 0.85F));

        // 当前张力
        int fillW = Math.round(BAR_W * tension / 100.0F);
        if (fillW > 0) {
            graphics.fill(x, y, x + fillW, y + 6, withAlpha(color, alpha * 0.70F));
        }

        // 指针（2px）；快到断线时跟着慢慢闪
        float markerAlpha = critical
                ? alpha * (0.45F + 0.55F * (float) Math.abs(Math.sin(now / 110.0D)))
                : alpha;
        int headX = Math.max(x, Math.min(x + BAR_W - 2, x + fillW - 1));
        graphics.fill(headX, y - 1, headX + 2, y + 7, withAlpha(0xFFFFFF, markerAlpha));

        drawPercent(graphics, font, x + BAR_W + 4, y - 1, Math.round(tension), color, alpha);

        if (critical) {
            graphics.fill(x - 1, y - 1, x + 1, y + 7, withAlpha(C_CRITICAL, markerAlpha));
            graphics.fill(x + BAR_W - 1, y - 1, x + BAR_W + 1, y + 7, withAlpha(C_CRITICAL, markerAlpha));
        }
    }

    private static void drawBar(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                float ratio, int color, float alpha) {
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, withAlpha(0x000000, alpha * 0.55F));
        graphics.fill(x, y, x + width, y + height, withAlpha(0x101010, alpha * 0.60F));
        int fillW = Math.round(width * clamp01(ratio));
        if (fillW > 0) {
            graphics.fill(x, y, x + fillW, y + height, withAlpha(color, alpha * 0.85F));
        }
    }

    private static void drawPercent(GuiGraphics graphics, Font font, int x, int y, int percent,
                                    int color, float alpha) {
        graphics.drawString(font, percent + "%", x, y, withAlpha(color, alpha), true);
    }

    // ------------------------------------------------------------------
    // 文本小工具（alpha 一定写进颜色里，才能整体淡入淡出）
    // ------------------------------------------------------------------

    /** 字面量文本（分隔符这种），带 alpha 颜色。 */
    private static MutableComponent raw(String value, int rgb, float alpha) {
        return Component.literal(value)
                .withStyle(style -> style.withColor(TextColor.fromRgb(withAlpha(rgb, alpha))));
    }

    /**
     * 把一个自带颜色的组件换成带 alpha 的同色版本。
     *
     * <p>Minecraft 的字体渲染里，组件自带的 {@code TextColor} 会覆盖
     * {@code drawString} 传进去的颜色，所以想整体淡入淡出，只能把 alpha 写进组件自己的颜色。</p>
     */
    private static MutableComponent fade(Component component, int rgb, float alpha) {
        return component.copy().withStyle(style -> style.withColor(TextColor.fromRgb(withAlpha(rgb, alpha))));
    }

    private static void drawCentered(GuiGraphics graphics, Font font, Component text, int centerX, int y) {
        int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int maxWidth = Math.max(40, screenWidth - 8);
        if (font.width(text) > maxWidth) {
            // 窄窗口保险：太长就截断，绝不让它越过屏幕边缘
            String plain = text.getString();
            String cut = font.plainSubstrByWidth(plain, Math.max(8, maxWidth - font.width("...")));
            plain = cut + "...";
            graphics.drawString(font, plain, centerX - font.width(plain) / 2, y, 0xFFFFFFFF, true);
            return;
        }
        graphics.drawString(font, text, centerX - font.width(text) / 2, y, 0xFFFFFFFF, true);
    }

    // ------------------------------------------------------------------
    // 杂项
    // ------------------------------------------------------------------

    private static FishSpecies speciesOrNull(int id) {
        FishSpecies[] all = FishSpecies.values();
        if (id < 0 || id >= all.length) {
            return null;
        }
        return all[id];
    }

    private static int colorOf(ChatFormatting formatting) {
        if (formatting == null || formatting.getColor() == null) {
            return C_TEXT;
        }
        return formatting.getColor();
    }

    private static float clampPct(float value) {
        return Math.max(0.0F, Math.min(100.0F, value));
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    /** 两个颜色之间线性插值（脉动提示用）。 */
    private static int lerpRgb(int a, int b, float t) {
        float k = clamp01(t);
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * k);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * k);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * k);
        return (r << 16) | (g << 8) | bl;
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
