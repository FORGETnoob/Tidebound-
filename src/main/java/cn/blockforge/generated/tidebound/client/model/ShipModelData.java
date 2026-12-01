package cn.blockforge.generated.tidebound.client.model;

import cn.blockforge.generated.tidebound.TideboundMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 运行时网格的读取器：{@code assets/tidebound/mesh/ship.json}。
 *
 * <p>船壳是放样出来的闭合曲面，不是一堆长方体，所以没法用原版的
 * {@code ModelPart} / {@code CubeList}（那套只认轴对齐方块）。这个文件就是
 * 「一共多少张四边形、每张属于哪根骨头、四个角的坐标和贴图坐标」的清单，
 * 由 {@code tools/gen_ship_model.py} 从 {@code boat.bbmodel} 转出来。</p>
 *
 * <p>坐标单位是<b>像素</b>（16 像素 = 1 方块），Y 朝下（和原版实体模型一个约定），
 * 原点在骨头轴心。渲染时 {@link ShipModel} 会除以 16 换成方块。</p>
 */
public final class ShipModelData {

    /** 网格文件位置（钓鱼艇） */
    public static final ResourceLocation MESH_ID =
            new ResourceLocation(TideboundMod.MOD_ID, "mesh/ship.json");

    /** 一张四边形写 4 个顶点、每个顶点 5 个数：x y z u v */
    public static final int FLOATS_PER_VERTEX = 5;
    /** 一张四边形 20 个数 */
    public static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 4;

    private ShipModelData() {
    }

    /** 一根骨头：名字 + 轴心（像素，Y 朝下）。 */
    public record Part(String name, float pivotX, float pivotY, float pivotZ) {
    }

    /** 读好的整艘船。 */
    public static final class Mesh {
        public final Part[] parts;
        /** 每张四边形 20 个数（x y z u v × 4），坐标已经相对轴心 */
        public final float[] vertices;
        /** 每张四边形 12 个数（4 个顶点各一个法线），加载时算一次 */
        public final float[] normals;
        /** 每根骨头的第一张四边形下标 */
        public final int[] firstQuad;
        /** 每根骨头有几张四边形 */
        public final int[] quadCount;
        /** 总面数 */
        public final int totalQuads;

        private Mesh(Part[] parts, float[] vertices, float[] normals,
                     int[] firstQuad, int[] quadCount) {
            this.parts = parts;
            this.vertices = vertices;
            this.normals = normals;
            this.firstQuad = firstQuad;
            this.quadCount = quadCount;
            this.totalQuads = vertices.length / FLOATS_PER_QUAD;
        }
    }

    /** 读网格。文件缺了或者格式不对就返回空网格并记一条日志，不让客户端崩。 */
    public static Mesh load(ResourceManager resources) {
        return load(resources, MESH_ID, "船只");
    }

    /** 同一套解析器读别的网格，出错时的日志会带上叫什么、读的哪个文件。 */
    public static Mesh load(ResourceManager resources, ResourceLocation meshId, String what) {
        try (InputStream stream = resources.getResourceOrThrow(meshId).open();
             InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (Exception error) {
            TideboundMod.LOGGER.error("读不到{}网格 {}，这一次会渲染成一个空壳", what, meshId, error);
            return new Mesh(new Part[0], new float[0], new float[0], new int[0], new int[0]);
        }
    }

    private static Mesh parse(JsonObject root) {
        JsonArray partArray = root.getAsJsonArray("parts");
        Part[] parts = new Part[partArray.size()];
        for (int i = 0; i < parts.length; i++) {
            JsonObject entry = partArray.get(i).getAsJsonObject();
            JsonArray pivot = entry.getAsJsonArray("pivot");
            parts[i] = new Part(entry.get("name").getAsString(),
                    pivot.get(0).getAsFloat(),
                    pivot.get(1).getAsFloat(),
                    pivot.get(2).getAsFloat());
        }

        JsonArray quadArray = root.getAsJsonArray("quads");
        int total = quadArray.size();
        float[] vertices = new float[total * FLOATS_PER_QUAD];
        int[] firstQuad = new int[parts.length];
        int[] quadCount = new int[parts.length];
        Arrays.fill(firstQuad, -1);

        for (int i = 0; i < total; i++) {
            JsonArray row = quadArray.get(i).getAsJsonArray();
            int part = row.get(0).getAsInt();
            if (part < 0 || part >= parts.length) {
                throw new IllegalStateException("第 " + i + " 张四边形的骨头下标 " + part + " 越界");
            }
            if (firstQuad[part] < 0) {
                firstQuad[part] = i;
            }
            quadCount[part]++;
            for (int k = 0; k < FLOATS_PER_QUAD; k++) {
                // 第 0 个数是骨头下标，后面才是坐标和贴图
                vertices[i * FLOATS_PER_QUAD + k] = row.get(k + 1).getAsFloat();
            }
        }
        for (int i = 0; i < parts.length; i++) {
            if (firstQuad[i] < 0) {
                firstQuad[i] = 0;
            }
        }

        return new Mesh(parts, vertices, buildNormals(vertices, total), firstQuad, quadCount);
    }

    /**
     * 每张四边形一个平面法线，四个顶点共用。
     *
     * <p>网格数据里的 Y 已经翻过一次（Blockbench 空间 Y 向上 → 数据 Y 向下），
     * 一次反射会把绕向反过来，所以叉乘算出来是朝里的法线，要再翻一次才朝外。
     * 翻错的后果不是船消失（渲染类型不剔除背面），而是整艘船的明暗反了：
     * 甲板发黑、船底发亮。</p>
     */
    private static float[] buildNormals(float[] vertices, int total) {
        float[] normals = new float[total * 12];
        Vector3f p0 = new Vector3f();
        Vector3f p1 = new Vector3f();
        Vector3f p2 = new Vector3f();
        Vector3f edge1 = new Vector3f();
        Vector3f edge2 = new Vector3f();
        Vector3f normal = new Vector3f();
        for (int q = 0; q < total; q++) {
            int base = q * FLOATS_PER_QUAD;
            p0.set(vertices[base], vertices[base + 1], vertices[base + 2]);
            p1.set(vertices[base + 5], vertices[base + 6], vertices[base + 7]);
            p2.set(vertices[base + 10], vertices[base + 11], vertices[base + 12]);
            edge1.set(p1).sub(p0);
            edge2.set(p2).sub(p0);
            normal.set(edge1).cross(edge2);
            if (normal.lengthSquared() < 1.0E-12F) {
                // 退化面：给一个朝下的法线，别让光照算出 NaN
                normal.set(0.0F, -1.0F, 0.0F);
            } else {
                normal.normalize().negate();
            }
            for (int k = 0; k < 4; k++) {
                int out = q * 12 + k * 3;
                normals[out] = normal.x;
                normals[out + 1] = normal.y;
                normals[out + 2] = normal.z;
            }
        }
        return normals;
    }
}
