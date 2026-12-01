package cn.blockforge.generated.tidebound.entity;

// 这个文件由 tools/gen_ship_model.py 从 boat.bbmodel 实测几何算出来，不要手改。
// 单位统一是「方块」；模型里 16 像素 = 1 方块。
//
// 这里有三套坐标，混用就是船要么沉底、要么浮在半空：
//
//   1. 模型空间（MODEL_*）：原点在船体水线中心，Y 向上，和 Blockbench 里看到的一致。
//   2. 实体原点（ENTITY_*）：Minecraft 的 AABB 底面就是实体 Y，物理只认这个。
//   3. 渲染：模型整体抬高 MODEL_RENDER_OFFSET_Y，让模型水线正好落在世界水面上。
//
// 关键换算（原版 Boat.floatBoat 的浮力公式解出来的）：
//   实体 Y = 水面 - BUOYANCY_SUBMERSION * PHYSICS_HEIGHT
// 所以模型要抬高同样的距离，水线才会停在水面上。
public final class ShipGeometry {
    private ShipGeometry() {
    }

    /** 模型贴图边长；改船只模型时这个数会跟着变 */
    public static final double MODEL_TEX_SIZE = 512D;

    // ---- 模型空间（原点 = 水线中心，Y 向上）----
    /** 龙骨最低点（水线以下，负数） */
    public static final double MODEL_HULL_BOTTOM_Y = -0.5D;
    /** 水线：模型原点就在这条线上 */
    public static final double MODEL_WATERLINE_Y = 0D;
    /** 主甲板面（船舱里走动的那块板） */
    public static final double MODEL_DECK_TOP_Y = 0.1D;
    /** 艏部甲板面（船头那块高出来的） */
    public static final double MODEL_BOW_DECK_TOP_Y = 0.34D;
    /** 舷缘顶（船舷上沿，船体最高的一圈） */
    public static final double MODEL_GUNWALE_TOP_Y = 0.62D;
    /** 坐垫上表面（屁股真正坐的那张面，不是靠背顶） */
    public static final double MODEL_SEAT_TOP_Y = 0.34D;
    /** 坐垫前沿 / 后沿（模型空间 z，正 = 往船尾）。乘客的前后位置按它算 */
    public static final double MODEL_SEAT_FRONT_Z = 0.16D;
    public static final double MODEL_SEAT_BACK_Z = 0.66D;
    /** 模型最高点（船尾右舷航行灯的灯罩顶；挡风玻璃 r38 已删，这里不再是玻璃） */
    public static final double MODEL_TOP_Y = 1.08D;

    // ---- 乘客（原版 Boat 的乘坐机制，一个数都不许拍脑袋）----
    /** 玩家模型缩放：PlayerRenderer 把整个模型缩到 15/16 */
    public static final double PLAYER_MODEL_SCALE = 0.9375D;
    /** 玩家渲染时整体下移 1.501 格（LivingEntityRenderer），脚底正好落在实体 Y 上 */
    public static final double PLAYER_RENDER_LIFT = 1.501D;
    /** 大腿根（髋关节）在玩家模型里的像素高度：y=12，脚底在 24 */
    public static final double PLAYER_HIP_PIXEL_Y = 12.0D;
    /** 玩家臀部（大腿根 / 躯干底面）比乘客实体 Y 高多少 = 0.9375 × (1.501 − 12/16) */
    public static final double PLAYER_HIP_ABOVE_PASSENGER = 0.7041D;
    /** 玩家作为乘客时自带的偏移 Player.getMyRidingOffset()：原版是 -0.35，漏掉人就浮空 */
    public static final double PLAYER_MY_RIDING_OFFSET = -0.35D;

    // ---- 物理：碰撞箱 ----
    /** 船体吃水：水线到龙骨最低点的距离（方块） */
    public static final double HULL_DRAFT = 0.5D;
    /** 碰撞箱高：从龙骨最低点到舷缘顶。不含驾驶台/挡风玻璃，那是船上的摆件 */
    public static final double PHYSICS_HEIGHT = 1.12D;
    /** 原版 Boat 静止时泡在水里的比例（见文件头推导） */
    public static final double BUOYANCY_SUBMERSION = 0.65D;
    /** 静止时实体 Y 相对水面的高度（负数 = 实体原点在水面以下） */
    public static final double ENTITY_ORIGIN_OFFSET_Y = -0.728D;
    /** 渲染时模型相对实体原点的抬高：正好等于实体原点沉入水中的深度 */
    public static final double MODEL_RENDER_OFFSET_Y = 0.728D;
    /** 坐垫上表面相对实体原点的抬高（世界里的坐垫高度，调试输出用） */
    public static final double SEAT_OFFSET = 1.068D;
    /** getPassengersRidingOffset()：乘客 Y = 实体 Y + RIDER_OFFSET + (−0.35) ⇒ 臀部正好落在坐垫上 */
    public static final double RIDER_OFFSET = 0.7139D;
    /** 乘客在船上的前后位置（模型空间 z，正 = 往船尾）；屁股后沿离靠背 SEAT_BACK_GAP */
    public static final double RIDER_SEAT_Z = 0.5128D;
    /** 屁股后沿到靠背前沿留的空隙：0 是贴死，太大就是「坐在坐垫最前沿」 */
    public static final double SEAT_BACK_GAP = 0.03D;
    /** 玩家躯干（屁股）前后厚度的一半：8×4 像素盒子的半深 × 0.9375 / 16 */
    public static final double PLAYER_BUTT_HALF_DEPTH = 0.1172D;

    // ---- 尺寸（碰撞箱按它们来）----
    /** 船体总长（方块），含艉挂机与螺旋桨 */
    public static final double HULL_LENGTH = 4.53D;
    /** 船体总宽（方块），碰撞箱用宽度这一项 */
    public static final double HULL_BEAM = 2.3D;
    /** 龙骨最低点到模型最高点（船尾右舷航行灯灯罩）的总高（方块） */
    public static final double HULL_HEIGHT = 1.58D;
    /** 船头最前端在模型空间的位置（模型空间船头朝 -Z） */
    public static final double MODEL_BOW_Z = -2.15D;
    /** 船尾最后一点（艉挂机的螺旋桨）在模型空间的位置 */
    public static final double MODEL_STERN_Z = 2.38D;

    /** 静止时碰撞箱底（实体 Y）比船体龙骨低多少：碰撞箱留的安全边，防止船底啃地面。 */
    public static final double COLLISION_RESERVE = 0.228D;

    /** 水面高度（世界 Y）→ 放船时的实体 Y。静止时正好不用上下修正。 */
    public static double spawnY(double waterSurfaceY) {
        return waterSurfaceY + ENTITY_ORIGIN_OFFSET_Y;
    }

    /** 实体 Y → 模型原点（水线）在世界里的高度 */
    public static double modelOriginY(double entityY) {
        return entityY + MODEL_RENDER_OFFSET_Y;
    }

    /** 实体 Y → 龙骨最低点在世界里的高度 */
    public static double hullBottomY(double entityY) {
        return modelOriginY(entityY) + MODEL_HULL_BOTTOM_Y;
    }

    /** 实体 Y → 舷缘顶在世界里的高度 */
    public static double hullTopY(double entityY) {
        return modelOriginY(entityY) + MODEL_GUNWALE_TOP_Y;
    }

    /** 实体 Y → 主甲板面在世界里的高度 */
    public static double deckY(double entityY) {
        return modelOriginY(entityY) + MODEL_DECK_TOP_Y;
    }

    /** 实体 Y → 艏部甲板面在世界里的高度 */
    public static double bowDeckY(double entityY) {
        return modelOriginY(entityY) + MODEL_BOW_DECK_TOP_Y;
    }

    /** 实体 Y → 坐垫面（屁股坐的那张面）在世界里的高度 */
    public static double seatWorldY(double entityY) {
        return entityY + SEAT_OFFSET;
    }

    /**
     * {@code getPassengersRidingOffset()} 的返回值：乘客实体 Y = 船 Y + 这个数 + (−0.35)。
     *
     * <p>它不是坐垫高度。坐垫面在船 Y 上方 SEAT_OFFSET 处，而玩家坐下时屁股在
     * 乘客实体 Y 上方 PLAYER_HIP_ABOVE_PASSENGER 处，乘客自己还带 −0.35 的偏移。
     * 三件事凑齐，屁股才落在坐垫上；只把 SEAT_OFFSET 往里塞，人就浮空 0.354 格。</p>
     */
    public static double passengerRideHeight() {
        return RIDER_OFFSET;
    }
}
