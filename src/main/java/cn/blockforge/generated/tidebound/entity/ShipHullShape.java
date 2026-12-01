package cn.blockforge.generated.tidebound.entity;

// 这个文件由 tools/gen_hull_collision.py 从 mesh/ship.json 的 hull 部件实测生成，不要手改。
// 单位：方块。模型空间 X 向右、Z 朝船尾（船头在 -Z），和 ShipGeometry / 渲染一致。
//
// 这是 r39 碰撞的「第二层」：AABB 说不清的部分（船头尖、船尾窄、船与船之间）
// 用这张凸多边形在局部坐标里判。多边形 = 船壳所有顶点在水平面上的凸包，
// 顶点是船壳外皮的凸包（不再放大）；按朝向算 AABB 时四边各让 0.01 格安全边，
// 所以算出来的盒子一定罩得住船壳。
public final class ShipHullShape {
    private ShipHullShape() {
    }

    /** 船体轮廓顶点数 */
    public static final int POINT_COUNT = 20;
    /** 轮廓顶点：{模型 x, 模型 z} 交替存放（方块） */
    public static final double[] OUTLINE = {
            -1.1500D, 0.0000D, -1.0500D, -0.5500D, -0.8800D, -1.1000D, -0.6400D, -1.5200D,
            -0.3600D, -1.8800D, -0.1000D, -2.1500D, 0.1000D, -2.1500D, 0.3600D, -1.8800D,
            0.6400D, -1.5200D, 0.8800D, -1.1000D, 1.0500D, -0.5500D, 1.1500D, 0.0000D,
            1.1500D, 0.6000D, 1.1100D, 1.1500D, 1.0400D, 1.6200D, 0.9800D, 1.9200D,
            -0.9800D, 1.9200D, -1.0400D, 1.6200D, -1.1100D, 1.1500D, -1.1500D, 0.6000D,
    };

    /** 船壳最前端（船头，模型 z，负数） */
    public static final double BOW_Z = -2.1500D;
    /** 船壳最后端（艉板，不含挂机与螺旋桨） */
    public static final double STERN_Z = 1.9200D;
    /** 船壳最大半宽（舷缘外沿） */
    public static final double MAX_HALF_BEAM = 1.1500D;
    /** 舷缘顶（模型 y） */
    public static final double GUNWALE_TOP_Y = 0.6200D;
    /** 龙骨最低点（模型 y，负数） */
    public static final double HULL_BOTTOM_Y = -0.5000D;
    /** 船壳水平投影的面积（格²），用来算「外接盒里有多少是船」 */
    public static final double HULL_AREA = 7.6336D;
    /** 船壳总长（格，艏到艉板，不含挂机与螺旋桨） */
    public static final double HULL_LENGTH = 4.0700D;

    /** AABB 相对船壳外皮的安全边（格）：只多不少，保证不会因为浮点误差穿模 */
    public static final double SAFETY = 0.01D;

    // ------------------------------------------------------------------
    // 坐标换算：模型空间 (x, z) → 世界偏移（和渲染器 Axis.YP.rotationDegrees(180 - yaw) 同一个式子）
    // ------------------------------------------------------------------

    /** 模型点相对实体原点的世界偏移 X */
    public static double worldX(double localX, double localZ, float yaw) {
        double rad = Math.toRadians(yaw);
        return -localX * Math.cos(rad) + localZ * Math.sin(rad);
    }

    /** 模型点相对实体原点的世界偏移 Z */
    public static double worldZ(double localX, double localZ, float yaw) {
        double rad = Math.toRadians(yaw);
        return -localX * Math.sin(rad) - localZ * Math.cos(rad);
    }

    /** 世界坐标（相对实体原点）转回模型局部坐标，返回 {x, z} */
    public static double[] toLocal(double dx, double dz, float yaw) {
        double rad = Math.toRadians(yaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        // 世界 = R * 局部，R = [[-cos, sin], [-sin, -cos]]；逆矩阵就是它的转置
        return new double[] {-dx * cos - dz * sin, dx * sin - dz * cos};
    }

    /** 轮廓顶点转成世界坐标，返回 {x0, z0, x1, z1, …}（相对实体原点） */
    public static double[] worldOutline(double originX, double originZ, float yaw) {
        double rad = Math.toRadians(yaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double[] out = new double[POINT_COUNT * 2];
        for (int i = 0; i < POINT_COUNT; i++) {
            double lx = OUTLINE[i * 2];
            double lz = OUTLINE[i * 2 + 1];
            out[i * 2] = originX - lx * cos + lz * sin;
            out[i * 2 + 1] = originZ - lx * sin - lz * cos;
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 第一层：投影外接盒（每个朝向现算，就是这批顶点的最小外接矩形）
    // ------------------------------------------------------------------

    /**
     * 当前朝向的最小外接盒，返回 {minX, maxX, minZ, maxZ}（相对实体原点）。
     *
     * <p>20 个顶点投影到世界 XZ 取极值 —— 这就是「罩住船壳的最小轴对齐矩形」，
     * 任何朝向都是数学最小（外加 {@link #SAFETY} 的安全边）。</p>
     */
    public static double[] projectedBounds(float yaw) {
        double rad = Math.toRadians(yaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < POINT_COUNT; i++) {
            double lx = OUTLINE[i * 2];
            double lz = OUTLINE[i * 2 + 1];
            double x = -lx * cos + lz * sin;
            double z = -lx * sin - lz * cos;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        return new double[] {minX - SAFETY, maxX + SAFETY, minZ - SAFETY, maxZ + SAFETY};
    }

    /** 这个朝向的外接盒有多大（格）：{宽, 长}，调试用 */
    public static double[] projectedSize(float yaw) {
        double[] b = projectedBounds(yaw);
        return new double[] {b[1] - b[0], b[3] - b[2]};
    }

    /** 模型点是否在船体轮廓内（局部坐标） */
    public static boolean containsLocal(double lx, double lz) {
        boolean inside = false;
        for (int i = 0, j = POINT_COUNT - 1; i < POINT_COUNT; j = i++) {
            double xi = OUTLINE[i * 2];
            double zi = OUTLINE[i * 2 + 1];
            double xj = OUTLINE[j * 2];
            double zj = OUTLINE[j * 2 + 1];
            if ((zi > lz) != (zj > lz)
                    && lx < (xj - xi) * (lz - zi) / (zj - zi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    // ------------------------------------------------------------------
    // 第二层：船壳轮廓 vs 世界里的矩形 / 另一条船的轮廓（分离轴定理）
    // ------------------------------------------------------------------

    /**
     * 世界里的轴对齐矩形有没有碰到船壳。
     *
     * @param originX 实体 X
     * @param originZ 实体 Z
     * @param yaw     船头朝向
     * @param minX    对方盒子的世界 X 下界
     * @param minZ    对方盒子的世界 Z 下界
     * @param maxX    对方盒子的世界 X 上界
     * @param maxZ    对方盒子的世界 Z 上界
     */
    public static boolean overlapsBox(double originX, double originZ, float yaw,
                                      double minX, double minZ, double maxX, double maxZ) {
        double[] poly = worldOutline(originX, originZ, yaw);
        // 轴 1、2：矩形的两条边（世界 X / Z）
        if (!overlapsAxis(poly, 1.0D, 0.0D, minX, maxX)) {
            return false;
        }
        if (!overlapsAxis(poly, 0.0D, 1.0D, minZ, maxZ)) {
            return false;
        }
        // 轴 3..：多边形每条边的法线
        for (int i = 0; i < POINT_COUNT; i++) {
            int j = (i + 1) % POINT_COUNT;
            double ex = poly[j * 2] - poly[i * 2];
            double ez = poly[j * 2 + 1] - poly[i * 2 + 1];
            double ax = -ez;
            double az = ex;
            double len = Math.sqrt(ax * ax + az * az);
            if (len < 1.0E-9D) {
                continue;
            }
            ax /= len;
            az /= len;
            double polyMin = Double.MAX_VALUE;
            double polyMax = -Double.MAX_VALUE;
            for (int k = 0; k < POINT_COUNT; k++) {
                double p = poly[k * 2] * ax + poly[k * 2 + 1] * az;
                polyMin = Math.min(polyMin, p);
                polyMax = Math.max(polyMax, p);
            }
            double r0 = minX * ax + minZ * az;
            double r1 = maxX * ax + minZ * az;
            double r2 = minX * ax + maxZ * az;
            double r3 = maxX * ax + maxZ * az;
            double rectMin = Math.min(Math.min(r0, r1), Math.min(r2, r3));
            double rectMax = Math.max(Math.max(r0, r1), Math.max(r2, r3));
            if (polyMax < rectMin || rectMax < polyMin) {
                return false;
            }
        }
        return true;
    }

    private static boolean overlapsAxis(double[] poly, double ax, double az,
                                        double rectMin, double rectMax) {
        double polyMin = Double.MAX_VALUE;
        double polyMax = -Double.MAX_VALUE;
        for (int k = 0; k < POINT_COUNT; k++) {
            double p = poly[k * 2] * ax + poly[k * 2 + 1] * az;
            polyMin = Math.min(polyMin, p);
            polyMax = Math.max(polyMax, p);
        }
        return polyMax >= rectMin && rectMax >= polyMin;
    }

    /** 两条船的船壳轮廓有没有真的叠在一起（船与船之间用这个，不用 AABB） */
    public static boolean overlapsHull(double ax, double az, float aYaw,
                                       double bx, double bz, float bYaw) {
        double[] pa = worldOutline(ax, az, aYaw);
        double[] pb = worldOutline(bx, bz, bYaw);
        return !separated(pa, pb) && !separated(pb, pa);
    }

    /** 用 a 的每条边当分离轴，能不能把 a、b 分开 */
    private static boolean separated(double[] a, double[] b) {
        for (int i = 0; i < POINT_COUNT; i++) {
            int j = (i + 1) % POINT_COUNT;
            double ex = a[j * 2] - a[i * 2];
            double ez = a[j * 2 + 1] - a[i * 2 + 1];
            double ax = -ez;
            double az = ex;
            double len = Math.sqrt(ax * ax + az * az);
            if (len < 1.0E-9D) {
                continue;
            }
            ax /= len;
            az /= len;
            double aMin = Double.MAX_VALUE;
            double aMax = -Double.MAX_VALUE;
            for (int k = 0; k < POINT_COUNT; k++) {
                double p = a[k * 2] * ax + a[k * 2 + 1] * az;
                aMin = Math.min(aMin, p);
                aMax = Math.max(aMax, p);
            }
            double bMin = Double.MAX_VALUE;
            double bMax = -Double.MAX_VALUE;
            for (int k = 0; k < POINT_COUNT; k++) {
                double p = b[k * 2] * ax + b[k * 2 + 1] * az;
                bMin = Math.min(bMin, p);
                bMax = Math.max(bMax, p);
            }
            if (aMax < bMin || bMax < aMin) {
                return true;
            }
        }
        return false;
    }

    /** 局部坐标下，这个点到船壳边缘的最近距离（在船内为正、船外为负），调试/靠岸判定用 */
    public static double signedDistanceLocal(double lx, double lz) {
        double minDist = Double.MAX_VALUE;
        for (int i = 0; i < POINT_COUNT; i++) {
            int j = (i + 1) % POINT_COUNT;
            double x0 = OUTLINE[i * 2];
            double z0 = OUTLINE[i * 2 + 1];
            double x1 = OUTLINE[j * 2];
            double z1 = OUTLINE[j * 2 + 1];
            double dx = x1 - x0;
            double dz = z1 - z0;
            double len2 = dx * dx + dz * dz;
            double t = len2 < 1.0E-12D ? 0.0D : ((lx - x0) * dx + (lz - z0) * dz) / len2;
            t = Math.min(1.0D, Math.max(0.0D, t));
            double px = x0 + t * dx;
            double pz = z0 + t * dz;
            double dist = Math.sqrt((lx - px) * (lx - px) + (lz - pz) * (lz - pz));
            minDist = Math.min(minDist, dist);
        }
        return containsLocal(lx, lz) ? minDist : -minDist;
    }

    /** 这个朝向的 AABB 四个角里，离船壳最远的那个角离船有多远（格）：AABB 的「空余」有多大 */
    public static double worstCornerGap(float yaw) {
        double[] b = projectedBounds(yaw);
        double[] corners = {b[0], b[2], b[1], b[2], b[0], b[3], b[1], b[3]};
        double worst = 0.0D;
        for (int i = 0; i < 4; i++) {
            double[] local = toLocal(corners[i * 2], corners[i * 2 + 1], yaw);
            worst = Math.max(worst, -signedDistanceLocal(local[0], local[1]));
        }
        return worst;
    }
}
