package cn.blockforge.generated.tidebound.client.hud;

import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import cn.blockforge.generated.tidebound.network.CatchFeedPacket;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 钓上来鱼之后，屏幕中下方滑出来的一张捕获卡片。
 *
 * <p>以前只有聊天栏一行字，很容易被别的消息顶掉，玩家根本不知道刚才那条是新的图鉴记录。
 * 现在卡片上写清楚：上鱼了、图标、名字、稀有度、重量、体长、品质、变种，
 * 第一次钓到还会盖一个「新记录」。卡片几秒后自己淡出，位置在快捷栏上方，不挡视野。</p>
 *
 * <p>所有数字都来自服务端推过来的 {@link CatchFeedPacket}（也就是这条鱼物品上真正存着的
 * 重量、体长、品质、变种），不会为了好看随机编一个。</p>
 */
public final class CatchFeedOverlay implements IGuiOverlay {
    /** 一张卡片显示多久（毫秒）。 */
    private static final long LIFE_MS = 4000L;
    /** 淡入淡出各占多久。 */
    private static final long FADE_MS = 350L;
    /** 同屏最多堆几张。 */
    private static final int MAX_CARDS = 3;
    private static final int CARD_W = 196;
    private static final int CARD_H = 50;

    private static final List<Card> CARDS = new ArrayList<>();

    private record Card(CatchFeedPacket packet, long shownAt, Component name, ItemStack icon) {
    }

    /** 服务端推来一条新渔获。 */
    public static void push(CatchFeedPacket packet) {
        FishSpecies[] all = FishSpecies.values();
        if (packet.getSpecies() < 0 || packet.getSpecies() >= all.length) {
            return;
        }
        FishSpecies species = all[packet.getSpecies()];
        Component name = FishText.itemColored(species);
        ItemStack icon = new ItemStack(ModItems.FISHES.get(species).get());
        CARDS.add(new Card(packet, Util.getMillis(), name, icon));
        while (CARDS.size() > MAX_CARDS) {
            CARDS.remove(0);
        }
    }

    /** 退出世界 / 重连时清干净。 */
    public static void clear() {
        CARDS.clear();
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (CARDS.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        CARDS.removeIf(card -> now - card.shownAt() > LIFE_MS);
        if (CARDS.isEmpty()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        // 搏鱼 HUD 也在这一带：它开着的时候卡片整体上移，两边不打架
        int lift = FishingHudClient.isVisible() ? CARD_H + 24 : 0;
        int index = 0;
        for (Card card : CARDS) {
            long age = now - card.shownAt();
            float fade = Math.min(1.0F, Math.min(age / (float) FADE_MS, (LIFE_MS - age) / (float) FADE_MS));
            fade = Math.max(0.0F, Math.min(1.0F, fade));
            // 放在快捷栏和物品名之上，避免压住它们
            int bottom = screenHeight - 58 - lift - index * (CARD_H + 4);
            int x = (screenWidth - CARD_W) / 2;
            int y = bottom - CARD_H;
            drawCard(graphics, font, card, x, y, fade);
            index++;
        }
    }

    private void drawCard(GuiGraphics graphics, Font font, Card card, int x, int y, float fade) {
        CatchFeedPacket packet = card.packet();
        int alpha = (int) (fade * 0xFF) << 24;
        if (alpha == 0) {
            return;
        }
        FishSpecies[] all = FishSpecies.values();
        FishSpecies species = packet.getSpecies() >= 0 && packet.getSpecies() < all.length
                ? all[packet.getSpecies()] : null;
        int accent = species == null ? 0xFFD166 : colorOf(species.getRarity().getColor());

        // 面板 + 顶上一条装饰线（颜色跟着稀有度走，稀有鱼一眼就能看出来）
        graphics.fill(x, y, x + CARD_W, y + CARD_H, alpha | 0x0E1720);
        graphics.fill(x, y, x + CARD_W, y + 1, alpha | accent);
        graphics.fill(x, y + CARD_H - 1, x + CARD_W, y + CARD_H, alpha | 0x2E4250);

        // 鱼图标（放大到 24×24 左右）
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 6.0F, y + CARD_H / 2.0F - 12.0F, 0.0F);
        pose.scale(1.5F, 1.5F, 1.0F);
        graphics.renderItem(card.icon(), 0, 0);
        pose.popPose();

        int textX = x + 34;
        // 第一行：上鱼了！ + 品质
        graphics.drawString(font, Component.translatable("catch.tidebound.caught"),
                textX, y + 4, alpha | 0xFFD166, true);
        FishGrade grade = FishGrade.byIndex(packet.getGrade());
        Component gradeName = FishText.grade(grade);
        graphics.drawString(font, gradeName, x + CARD_W - 8 - font.width(gradeName), y + 4,
                alpha | colorOf(grade.getColor()));

        // 第二行：名字 + 稀有度
        graphics.drawString(font, card.name(), textX, y + 15, alpha | 0xFFFFFF);
        if (species != null) {
            Component rarity = Component.translatable("catch.tidebound.rarity_line",
                    FishText.rarity(species.getRarity()));
            int rarityWidth = font.width(rarity);
            graphics.drawString(font, rarity, x + CARD_W - 8 - rarityWidth, y + 15,
                    alpha | colorOf(species.getRarity().getColor()));
        }

        // 第三行：重量 · 体长 · 变种
        StringBuilder detail = new StringBuilder();
        detail.append(String.format(Locale.ROOT, "%.2f", packet.getWeight())).append(" kg · ")
                .append(String.format(Locale.ROOT, "%.1f", packet.getLength())).append(" cm");
        FishVariant variant = FishVariant.byIndex(packet.getVariant());
        int detailColor = 0xE6EDF3;
        if (variant != FishVariant.NORMAL) {
            detail.append(" · ").append(FishText.variant(variant).getString());
            detailColor = colorOf(variant.getColor());
        }
        graphics.drawString(font, detail.toString(), textX, y + 26, alpha | detailColor);

        // 第四行：新记录 / 已经到手
        int lineY = y + 37;
        if (packet.isNewRecord()) {
            graphics.drawString(font, Component.translatable("catch.tidebound.new_record"),
                    textX, lineY, alpha | 0xFFD166);
        } else {
            graphics.drawString(font, Component.translatable("catch.tidebound.delivered"),
                    textX, lineY, alpha | 0x9AA7B2);
        }
    }

    private static int colorOf(ChatFormatting formatting) {
        if (formatting == null || formatting.getColor() == null) {
            return 0xFFFFFF;
        }
        return formatting.getColor();
    }
}
