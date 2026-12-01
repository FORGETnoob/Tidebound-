package cn.blockforge.generated.tidebound.fish;

import cn.blockforge.generated.tidebound.item.FishSpecies;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

/**
 * 鱼类平面贴图的运行时数据（r40）。
 *
 * <p>每种鱼一张 32×32 的像素贴图，三帧摆尾循环；55 种鱼的贴图打包在同一张贴图集里
 * （{@code textures/entity/fish_sheet.png}）。物品图标是每种鱼单独一张 16×16 的
 * {@code textures/item/fish/<id>.png}（r63 起使用新的原版风格美术），
 * 只负责背包、掉落物和图鉴里的平面显示，不参与实体渲染。</p>
 *
 * <p>数据来自 {@code assets/tidebound/fish_sprites.json}，那份文件由
 * {@code tools/gen_fish_sprites.py} 生成。这个类只用 Gson，不碰任何客户端类，
 * 所以服务端也能安全读取（调试命令要用）。</p>
 */
public final class FishSprites {
    private static final String PATH = "/assets/tidebound/fish_sprites.json";
    /** 数据文件缺失时的兜底：至少不会画出紫黑方块。 */
    public static final String FALLBACK_ATLAS = "tidebound:textures/entity/fish_sheet.png";

    private static final Map<FishSpecies, Sprite> SPRITES = new EnumMap<>(FishSpecies.class);
    private static final Sprite FALLBACK = new Sprite(0, 0.05F, 0.25F, 0.95F, 0.75F, 0.40F, 0.10F, 0.35F);

    private static boolean loaded;
    private static String atlas = FALLBACK_ATLAS;
    private static int cols = 12;
    private static int rows = 14;
    private static int cell = 32;
    private static int frames = 3;

    private FishSprites() {
    }

    /**
     * 一种鱼在贴图集里的位置 + 显示参数。
     *
     * @param cellIndex 第一帧的格子序号（之后两帧紧跟其后）
     * @param artX0/…   画面里真正有像素的范围（0~1 相对格子）
     * @param length    实体在水里显示多长（方块）
     * @param sway      游动时身体左右摆动的幅度（弧度）
     * @param flap      摆尾快慢系数
     */
    public record Sprite(int cellIndex, float artX0, float artY0, float artX1, float artY1,
                         float length, float sway, float flap) {
        public float artWidth() {
            return Math.max(0.05F, this.artX1 - this.artX0);
        }

        public float artHeight() {
            return Math.max(0.05F, this.artY1 - this.artY0);
        }

        /** 画面垂直中心（0~1），用来把鱼摆正在实体碰撞箱中间。 */
        public float artCenterY() {
            return (this.artY0 + this.artY1) * 0.5F;
        }
    }

    private static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        try (InputStream stream = FishSprites.class.getResourceAsStream(PATH)) {
            if (stream == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("atlas")) {
                atlas = root.get("atlas").getAsString();
            }
            cols = root.has("cols") ? root.get("cols").getAsInt() : cols;
            rows = root.has("rows") ? root.get("rows").getAsInt() : rows;
            cell = root.has("cell") ? root.get("cell").getAsInt() : cell;
            frames = root.has("frames") ? root.get("frames").getAsInt() : frames;
            JsonObject species = root.getAsJsonObject("species");
            for (String id : species.keySet()) {
                FishSpecies key = FishSpecies.byId(id);
                if (!key.getId().equals(id)) {
                    // byId 找不到会退回沙丁鱼，写错 id 时不能让它顶掉别的鱼
                    continue;
                }
                JsonObject raw = species.getAsJsonObject(id);
                var art = raw.getAsJsonArray("art");
                SPRITES.put(key, new Sprite(
                        raw.get("cell").getAsInt(),
                        art.get(0).getAsFloat(),
                        art.get(1).getAsFloat(),
                        art.get(2).getAsFloat(),
                        art.get(3).getAsFloat(),
                        raw.get("length").getAsFloat(),
                        raw.get("sway").getAsFloat(),
                        raw.get("flap").getAsFloat()));
            }
        } catch (Exception exception) {
            // 数据坏了不能让游戏崩：退化成「一张图、固定比例」的鱼
            SPRITES.clear();
        }
    }

    public static Sprite sprite(FishSpecies species) {
        ensureLoaded();
        Sprite sprite = SPRITES.get(species);
        return sprite == null ? FALLBACK : sprite;
    }

    public static String atlas() {
        ensureLoaded();
        return atlas;
    }

    public static int cols() {
        ensureLoaded();
        return cols;
    }

    public static int rows() {
        ensureLoaded();
        return rows;
    }

    public static int cell() {
        ensureLoaded();
        return cell;
    }

    public static int frames() {
        ensureLoaded();
        return frames;
    }

    /** 全部 55 种鱼都读到数据了没有（调试 / 自检用）。 */
    public static boolean complete() {
        ensureLoaded();
        return SPRITES.size() == FishSpecies.values().length;
    }

    /** 给 {@code /tidebound modeltest} 用的一段人话描述。 */
    public static String describe(FishSpecies species) {
        Sprite sprite = sprite(species);
        return "贴图集 " + atlas + "，第 " + sprite.cellIndex() + " 格起共 " + frames()
                + " 帧，" + cell() + "×" + cell() + "；画面占格子 "
                + Math.round(sprite.artWidth() * 100) + "%×" + Math.round(sprite.artHeight() * 100)
                + "%，水里显示长 " + String.format(java.util.Locale.ROOT, "%.2f", sprite.length())
                + " 方块";
    }

    /** 数据文件在不在（自检用）。 */
    public static boolean dataExists() {
        try (InputStream stream = FishSprites.class.getResourceAsStream(PATH)) {
            return stream != null;
        } catch (Exception exception) {
            return false;
        }
    }
}
