package cn.blockforge.generated.tidebound.client.screen;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 未发现鱼类的剪影（r71）。
 *
 * <p>以前图鉴里没钓到的鱼是一个灰色方框加一个「?」—— 看不出是什么鱼，也看不出体型。
 * 现在改成<b>真的剪影</b>：把这一种鱼的物品图标压成一个暗色块，只留轮廓。
 * 玩家能认出「这条是细长的」「这条是圆滚滚的」，但认不出颜色和花纹，正好是图鉴该有的悬念。</p>
 *
 * <p>55 张剪影预先烘在一张贴图集里（8 列 × 7 行、每格 16×16，共 128×112），
 * 由 {@code tools/gen_fish_sprites.py} 随鱼类贴图一起生成。为什么不运行时给物品图标染色：
 * 原版画物品用的是自己的着色器，GUI 层拿不到能给它乘色的接口；烘焙成贴图最稳，
 * 而且任何时候加一种鱼，跑一次生成脚本就多一格。</p>
 */
public final class FishSilhouette {
    /** 剪影图集：8 列 × 7 行，格子按 {@link FishSpecies#ordinal()} 顺序排 */
    public static final ResourceLocation ATLAS =
            TideboundMod.id("textures/gui/fish_silhouette.png");
    /** 每格 16 像素 */
    private static final int CELL = 16;
    private static final int COLS = 8;
    private static final int ROWS = 7;
    private static final int ATLAS_W = COLS * CELL;
    private static final int ATLAS_H = ROWS * CELL;

    private FishSilhouette() {
    }

    /** 在 (x, y) 画一格剪影，边长 {@code size} 像素。 */
    public static void draw(GuiGraphics graphics, FishSpecies species, int x, int y, int size) {
        if (species == null || size <= 0) {
            return;
        }
        int index = species.ordinal();
        if (index >= COLS * ROWS) {
            return;
        }
        float u = (index % COLS) * CELL;
        float v = (index / COLS) * CELL;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        float scale = size / (float) CELL;
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.blit(ATLAS, 0, 0, CELL, CELL, u, v, CELL, CELL, ATLAS_W, ATLAS_H);
        graphics.pose().popPose();
    }
}
