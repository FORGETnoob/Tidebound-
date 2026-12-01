package cn.blockforge.generated.tidebound.fish;

import cn.blockforge.generated.tidebound.item.FishSpecies;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 鱼类的立体模型数据（r43）。
 *
 * <p>水里的鱼从 r43 起是真正有体积的方块模型：每种鱼由若干个「部件」（身体、头、尾、
 * 背鳍、胸鳍、螯、腿……）拼起来，每个部件里是一串方块（origin + size + 贴图 UV）。
 * 这些数据全在 {@code assets/tidebound/fish_models.json} 里，由
 * {@code tools/gen_fish_models.py} 生成，<b>不要手改</b>。</p>
 *
 * <p>这个类只用 Gson，不碰任何客户端类 —— 服务端也要用它来决定碰撞箱大小，
 * 所以放在 {@code fish} 包里，客户端那边的 {@code Fish3DModel} 再照着它拼 ModelPart。</p>
 *
 * <p>坐标约定和原版实体模型一致：模型空间 Y 向下、鱼头朝 -Z，1 格 = 16 像素。</p>
 */
public final class FishModels {
    private static final String PATH = "/assets/tidebound/fish_models.json";
    /** 数据缺失时的兜底贴图，至少不会变成紫黑方块。 */
    public static final String FALLBACK_TEXTURE = "tidebound:textures/entity/fish3d/sardine.png";

    private static final Map<FishSpecies, Model> MODELS = new EnumMap<>(FishSpecies.class);
    private static final Model FALLBACK = new Model(
            FALLBACK_TEXTURE, 128, 32, 0.7F, 0.35F, 0.25F, 0.45F, 0.35F, "fallback",
            List.of(new Part("body", 0.0F, 0.0F, 0.0F, null,
                    List.of(new Cube(-2.0F, -2.0F, -5.0F, 4, 4, 10, 0, 0)),
                    List.of())));

    private static boolean loaded;

    private FishModels() {
    }

    /** 动画作用在哪根轴上。 */
    public enum Axis {
        X, Y, Z
    }

    /** 动画在什么状态下摆：游动、平时轻微晃、鳍的快速颤动。 */
    public enum Mode {
        SWIM, IDLE, FIN
    }

    /** 一个方块：模型空间原点 + 尺寸（像素）+ 贴图左上角。 */
    public record Cube(float x, float y, float z, int width, int height, int depth, int u, int v) {
    }

    /**
     * 一段动画。
     *
     * @param amplitude 摆动幅度（度）
     * @param rate      频率系数（越大摆得越快）
     * @param phase     相位（弧度），同一部件左右错开
     * @param mode      什么时候摆
     */
    public record Anim(Axis axis, float amplitude, float rate, float phase, Mode mode) {
    }

    /** 一个部件（可挂在别的部件下面）。 */
    public record Part(String name, float pivotX, float pivotY, float pivotZ, String parent,
                       List<Cube> cubes, List<Anim> anim) {
    }

    /**
     * 一种鱼的完整模型。
     *
     * @param length/height/width 模型在水里显示多大（方块），剔除盒按这个放
     * @param hitWidth/hitHeight  实体的碰撞箱（方块），比模型略小一圈
     */
    public record Model(String texture, int texWidth, int texHeight,
                        float length, float height, float width,
                        float hitWidth, float hitHeight, String template,
                        List<Part> parts) {
    }

    public static Model get(FishSpecies species) {
        ensureLoaded();
        Model model = MODELS.get(species);
        return model == null ? FALLBACK : model;
    }

    private static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        try (InputStream stream = FishModels.class.getResourceAsStream(PATH)) {
            if (stream == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject species = root.getAsJsonObject("species");
            if (species == null) {
                return;
            }
            for (String id : species.keySet()) {
                FishSpecies key = FishSpecies.byId(id);
                if (!key.getId().equals(id)) {
                    // byId 找不到会退回沙丁鱼，写错 id 时不能让它顶掉别的鱼
                    continue;
                }
                Model model = parseModel(species.getAsJsonObject(id));
                if (model != null) {
                    MODELS.put(key, model);
                }
            }
        } catch (Exception exception) {
            // 数据坏了不能让游戏崩：所有鱼退回一个最简单的小方块
            MODELS.clear();
        }
    }

    private static Model parseModel(JsonObject raw) {
        if (raw == null || !raw.has("parts")) {
            return null;
        }
        int texWidth = 128;
        int texHeight = 32;
        if (raw.has("texSize")) {
            JsonArray size = raw.getAsJsonArray("texSize");
            if (size.size() >= 2) {
                texWidth = size.get(0).getAsInt();
                texHeight = size.get(1).getAsInt();
            }
        }
        List<Part> parts = new ArrayList<>();
        for (JsonElement element : raw.getAsJsonArray("parts")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject part = element.getAsJsonObject();
            List<Cube> cubes = new ArrayList<>();
            if (part.has("cubes")) {
                for (JsonElement cubeElement : part.getAsJsonArray("cubes")) {
                    JsonObject cube = cubeElement.getAsJsonObject();
                    JsonArray origin = cube.getAsJsonArray("o");
                    JsonArray size = cube.getAsJsonArray("s");
                    JsonArray uv = cube.getAsJsonArray("uv");
                    cubes.add(new Cube(origin.get(0).getAsFloat(), origin.get(1).getAsFloat(),
                            origin.get(2).getAsFloat(),
                            size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(),
                            uv.get(0).getAsInt(), uv.get(1).getAsInt()));
                }
            }
            List<Anim> anim = new ArrayList<>();
            if (part.has("anim")) {
                for (JsonElement animElement : part.getAsJsonArray("anim")) {
                    JsonObject entry = animElement.getAsJsonObject();
                    anim.add(new Anim(
                            axis(entry.has("axis") ? entry.get("axis").getAsString() : "y"),
                            entry.has("amp") ? entry.get("amp").getAsFloat() : 0.0F,
                            entry.has("rate") ? entry.get("rate").getAsFloat() : 1.0F,
                            entry.has("phase") ? entry.get("phase").getAsFloat() : 0.0F,
                            mode(entry.has("mode") ? entry.get("mode").getAsString() : "idle")));
                }
            }
            String parent = part.has("parent") && !part.get("parent").isJsonNull()
                    ? part.get("parent").getAsString() : null;
            JsonArray pivot = part.getAsJsonArray("pivot");
            parts.add(new Part(part.get("name").getAsString(),
                    pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(), pivot.get(2).getAsFloat(),
                    parent, List.copyOf(cubes), List.copyOf(anim)));
        }
        if (parts.isEmpty()) {
            return null;
        }
        return new Model(
                raw.has("texture") ? raw.get("texture").getAsString() : FALLBACK_TEXTURE,
                texWidth, texHeight,
                f(raw, "length", 0.7F), f(raw, "height", 0.35F), f(raw, "width", 0.25F),
                f(raw, "hitWidth", 0.45F), f(raw, "hitHeight", 0.35F),
                raw.has("template") ? raw.get("template").getAsString() : "unknown",
                List.copyOf(parts));
    }

    private static float f(JsonObject object, String key, float fallback) {
        return object.has(key) ? object.get(key).getAsFloat() : fallback;
    }

    private static Axis axis(String id) {
        return switch (id) {
            case "x" -> Axis.X;
            case "z" -> Axis.Z;
            default -> Axis.Y;
        };
    }

    private static Mode mode(String id) {
        return switch (id) {
            case "swim" -> Mode.SWIM;
            case "fin" -> Mode.FIN;
            default -> Mode.IDLE;
        };
    }

    /** 这条鱼在水里最长有多长（方块），剔除盒和碰撞箱都参考它。 */
    public static float length(FishSpecies species) {
        return get(species).length();
    }

    /** 数据文件在不在（自检 / 调试命令用）。 */
    public static boolean dataExists() {
        try (InputStream stream = FishModels.class.getResourceAsStream(PATH)) {
            return stream != null;
        } catch (Exception exception) {
            return false;
        }
    }

    /** 全部 55 种鱼都读到数据了没有（自检 / 调试命令用）。 */
    public static boolean complete() {
        ensureLoaded();
        return MODELS.size() == FishSpecies.values().length;
    }

    /** 给 {@code /tidebound modeltest} 用的一段人话描述。 */
    public static String describe(FishSpecies species) {
        Model model = get(species);
        int cubes = 0;
        int anims = 0;
        for (Part part : model.parts()) {
            cubes += part.cubes().size();
            anims += part.anim().size();
        }
        return "模板 " + model.template() + "，" + model.parts().size() + " 个部件 / " + cubes
                + " 个方块 / " + anims + " 段动画；水里长 "
                + String.format(java.util.Locale.ROOT, "%.2f", model.length()) + " 方块，碰撞箱 "
                + String.format(java.util.Locale.ROOT, "%.2f", model.hitWidth()) + "×"
                + String.format(java.util.Locale.ROOT, "%.2f", model.hitHeight());
    }
}
