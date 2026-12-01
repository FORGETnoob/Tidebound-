package cn.blockforge.generated.tidebound.entity;

import cn.blockforge.generated.tidebound.registry.ModItems;
import cn.blockforge.generated.tidebound.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 钓鱼艇。
 *
 * <p>它继承原版的 {@link Boat}，浮力整套沿用原版（{@code super.tick()} 里那套），
 * 没有另起一套自定义浮力 —— 两套浮力同时跑就是「船慢慢沉底 / 上下抖」的根源。
 * 这里<b>不</b>关重力、<b>不</b>每 tick 强推 {@code setY}、<b>不</b>把垂直速度清零。</p>
 *
 * <h2>三套坐标各管一件事（混用就是船沉底）</h2>
 * <ul>
 *   <li><b>实体原点</b>：{@link #getY()}，也就是碰撞箱底面。原版浮力只认这个点，
 *       静止时它稳定在「水面 - 0.65 × 碰撞箱高」，见 {@link ShipGeometry#ENTITY_ORIGIN_OFFSET_Y}。</li>
 *   <li><b>模型原点</b>：船体水线中心（Blockbench 里的原点）。渲染时整体抬高
 *       {@link ShipGeometry#MODEL_RENDER_OFFSET_Y}，正好等于实体原点沉进水里的深度，
 *       所以模型水线停在水面上。</li>
 *   <li><b>水线</b>：真实水面高度，由 {@link ShipWaterline} 从流体状态读出来。</li>
 * </ul>
 *
 * <h2>r39：碰撞分三层</h2>
 * <ol>
 *   <li><b>基础 AABB</b>：按当前朝向把真实船壳轮廓投影成最小外接矩形
 *       （{@link ShipHullShape#projectedBounds}），只包船壳，不含方向盘/座椅/灯具/挂机。
 *       船头尖、船尾窄的部分不再被一个矩形硬罩住。</li>
 *   <li><b>船壳轮廓判定</b>：{@link #canCollideWith(Entity)} 和 {@link #push(Entity)} 先问
 *       「对方的碰撞盒真的碰到船壳了吗」，没碰到（只是碰到了 AABB 的角）就不撞。船与船之间
 *       直接船壳多边形对多边形，所以两艘船斜着靠近时不会在空气里互相顶住。</li>
 *   <li><b>地形</b>：仍然交给原版 AABB 方块碰撞（一个字节都没关），而且 AABB 是「船壳的最小
 *       外接矩形」，只多不少 —— 宁可早停一点点，也不会让船穿进岸里。</li>
 * </ol>
 *
 * <h2>r39：速度</h2>
 * 方向键在 {@link #setInput} 里被截下来，原版推力/转向被关掉，速度由 {@link ShipDrive}
 * 按油门、速度、阻力、水面状态积分。极速 0.68 格/tick ≈ 13.6 格/秒，原版木船约 8 格/秒。
 * 全部只在「本地控制」那一侧算，所以不存在客户端/服务端各跑一套速度的问题。
 *
 * <h2>r39：音效</h2>
 * 循环声（怠速/负载/破水）在客户端按船 UUID 管理，见
 * {@code client/audio/ShipSoundController}；水花和撞击是一次性事件，在服务端用
 * {@code level.playSound} 播一次，附近每个玩家各听一遍，不会重复叠加。
 */
public class ShipEntity extends Boat {
    /** 让「撞住」判定有点余量的最小速度（格/tick） */
    private static final double IMPACT_MIN_SPEED = 0.10D;
    /** 两次撞击声之间至少隔多少 tick */
    private static final int IMPACT_COOLDOWN = 10;
    /** 两次水花声之间至少隔多少 tick */
    private static final int SPLASH_COOLDOWN = 40;
    /** 传送、上船这类大跳不算速度 */
    private static final double TELEPORT_GUARD = 2.0D;

    // ---- 驾驶输入（原版那套输入被 setInput 置空了，这里是唯一来源）----
    private boolean inputForward;
    private boolean inputBack;
    private boolean inputLeft;
    private boolean inputRight;

    /** 发动机/舵：积分出速度与转向 */
    private final ShipDrive drive = new ShipDrive();

    /** 实测水平速度（格/tick，从位置变化量算，服务端和客户端都有） */
    private double measuredSpeed;
    /** 上一 tick 的实测速度 */
    private double lastSpeed;
    /** 这一 tick 实际挪了多少格 */
    private double movedThisTick;
    /** 这一 tick 转了多少度（正 = 右转） */
    private float yawDeltaThisTick;

    // ---- 音效状态（一次性事件在服务端播）----
    private int impactCooldown;
    private int splashCooldown;
    private double lastImpactStrength;
    private int lastImpactTick = -1000;

    // ---- 稳定性测试（/tidebound boatdebug 用） ----
    private int probeTicksLeft;
    private int probeTotal;
    private int probeTicks;
    private int probeWaterTicks;
    private int probeDeckUnderWater;
    private int probeSamples;
    private double probeErrorSum;
    private double probeErrorMaxAbs;
    private double probeMinY = Double.MAX_VALUE;
    private double probeMaxY = -Double.MAX_VALUE;
    private double probeMinDy;
    private double probeMaxDy;
    private double probeFirstSum;
    private int probeFirstN;
    private double probeLastSum;
    private int probeLastN;
    private double probeLastMinY = Double.MAX_VALUE;
    private double probeLastMaxY = -Double.MAX_VALUE;
    private String probeReport;
    private UUID probePlayer;

    public ShipEntity(EntityType<? extends ShipEntity> type, Level level) {
        super(type, level);
    }

    /**
     * 船在某个朝向下实际占的轴对齐盒子 —— 船壳轮廓的最小外接矩形。
     *
     * <p>Minecraft 的碰撞箱只能是轴对齐的方盒子，而这条船的船壳是一条 4.07 米长的尖头船。
     * r38 及以前用的是「半宽 1.15 × 纵向 −2.15~2.38」的固定矩形：既把艉挂机和螺旋桨算进了
     * 碰撞，又完全不管船头是尖的，斜着开的时候整个盒子有六成以上是空气。</p>
     *
     * <p>现在盒子来自 {@link ShipHullShape}：从 {@code mesh/ship.json} 的 hull 部件量出
     * 20 个轮廓顶点，按当前偏航角投影到世界 XZ 取最小外接矩形。72 个 5° 朝向各存一张表，
     * 表里是「这一格角度区间内所有角度的并集」，所以查表结果永远不会比真实投影小
     * （小一点点就意味着船能穿进方块）。实测：0° 时 2.30 × 4.07，45° 时 3.64 × 3.64，
     * 旧版同一朝向是 4.83 × 4.83。</p>
     */
    public static AABB footprint(double x, double y, double z, float yaw) {
        double[] bounds = ShipHullShape.projectedBounds(yaw);
        return new AABB(x + bounds[0], y, z + bounds[2],
                x + bounds[1], y + ShipGeometry.PHYSICS_HEIGHT, z + bounds[3]);
    }

    /** 放船时判断位置有没有被占（按船头朝向 0 算）。 */
    public static AABB shapeAt(Vec3 pos) {
        return footprint(pos.x, pos.y, pos.z, 0.0F);
    }

    /** 放船时判断位置有没有被占：朝向要按玩家的朝向来算，盒子才对得上。 */
    public static AABB shapeAt(Vec3 pos, float yaw) {
        return footprint(pos.x, pos.y, pos.z, yaw);
    }

    @Override
    public void setPos(double x, double y, double z) {
        super.setPos(x, y, z);
        this.applyFootprint();
    }

    @Override
    public void setYRot(float yaw) {
        super.setYRot(yaw);
        this.applyFootprint();
    }

    @Override
    public void refreshDimensions() {
        super.refreshDimensions();
        this.applyFootprint();
    }

    /** 按当前朝向把碰撞箱换成真实外接盒。船体是横是竖，盒子跟着变。 */
    private void applyFootprint() {
        this.setBoundingBox(footprint(this.getX(), this.getY(), this.getZ(), this.getYRot()));
    }

    // ------------------------------------------------------------------
    // 第二层：船壳轮廓碰撞
    // ------------------------------------------------------------------

    /** 船壳在世界里占的竖直范围（世界 Y）：龙骨 → 舷缘顶。 */
    public double hullMinWorldY() {
        return ShipGeometry.hullBottomY(this.getY());
    }

    public double hullMaxWorldY() {
        return ShipGeometry.hullTopY(this.getY());
    }

    /**
     * 这个实体的碰撞盒真的碰到船壳了吗？
     *
     * <p>这是第二层的核心：AABB 是矩形，船头两边是空气；这里把对方的盒子换算到船体局部坐标，
     * 用船壳多边形判，所以「站在船头侧面上方」不会被算成碰撞。两艘船之间直接轮廓对轮廓。</p>
     */
    public boolean hullTouches(Entity entity) {
        if (entity == this || entity == null) {
            return false;
        }
        AABB other = entity.getBoundingBox();
        if (other.maxY < this.hullMinWorldY() || other.minY > this.hullMaxWorldY()) {
            return false;
        }
        if (entity instanceof ShipEntity ship) {
            return ShipHullShape.overlapsHull(this.getX(), this.getZ(), this.getYRot(),
                    ship.getX(), ship.getZ(), ship.getYRot());
        }
        return ShipHullShape.overlapsBox(this.getX(), this.getZ(), this.getYRot(),
                other.minX, other.minZ, other.maxX, other.maxZ);
    }

    /**
     * 原版对「谁挡谁」的判定只看碰撞箱。这里先过一遍船壳：盒子角碰到但船壳没碰到就不算。
     * 自己开船时不会被空气挡住，被别的实体推也只在真的贴上去时才推得动。
     */
    @Override
    public boolean canCollideWith(Entity entity) {
        return super.canCollideWith(entity) && this.hullTouches(entity);
    }

    /** 撞上别的实体时，只在船壳真的接触的情况下吃推力（避免 AABB 角落的假碰撞把它顶开）。 */
    @Override
    public void push(Entity entity) {
        if (!this.hullTouches(entity)) {
            return;
        }
        super.push(entity);
    }

    // ------------------------------------------------------------------
    // 驾驶：输入 / 速度 / 转向
    // ------------------------------------------------------------------

    /**
     * 原版 {@code Boat} 的方向输入在这里被「接管」：自己记一份，然后给原版全 false。
     *
     * <p>为什么不直接让原版转、我们再叠加速度：原版 {@code controlBoat()} 每 tick 加 0.04 推力、
     * 每 tick 转 10°，我们再加一套就是两套控制互相打架 —— 掉头半径、极速、松手滑行全失控。
     * 给原版 false 之后，原版只剩「浮力 + 水阻 + 方块碰撞」，这三样都是我们要保留的。</p>
     */
    @Override
    public void setInput(boolean left, boolean right, boolean up, boolean down) {
        this.inputLeft = left;
        this.inputRight = right;
        this.inputForward = up;
        this.inputBack = down;
        super.setInput(false, false, false, false);
    }

    /** 有人在开、而且船在水上 —— 发动机才算在工作（渲染、音效、速度控制都用它）。 */
    public boolean isEngineRunning() {
        return this.getControllingPassenger() instanceof Player && this.isInWater();
    }

    /** 速度控制是不是该在「这一侧」跑：只有本地控制的那一侧跑，另一侧等同步。 */
    private boolean isDriveActive() {
        return this.isEngineRunning() && this.isControlledByLocalInstance();
    }

    @Override
    public void tick() {
        double prevX = this.getX();
        double prevZ = this.getZ();
        float prevYaw = this.getYRot();
        this.drive.clearBlocked();
        super.tick();
        this.updateMeasured(prevX, prevZ, prevYaw);

        if (this.isDriveActive()) {
            // 用「移动时用的那个朝向」把实际位移拆成 沿船头 / 横向 两份
            double rad = Math.toRadians(prevYaw);
            double hx = -Math.sin(rad);
            double hz = Math.cos(rad);
            double dx = this.getX() - prevX;
            double dz = this.getZ() - prevZ;
            this.drive.noteBlocked(dx * hx + dz * hz, this.drive.speed());
            double yawStep = this.drive.step(this.inputForward, this.inputBack,
                    this.inputLeft, this.inputRight, this.isInWater(), this.waterDepthHere());
            // 转向放在移动之后：下一 tick 才按新船头走，渲染用 yRotO 插值，转弯是平滑的
            this.setYRot(this.getYRot() + (float) yawStep);
        } else {
            this.drive.syncTo(this.measuredSpeed);
        }

        this.sampleProbe();
        this.tickShipSounds();
    }

    /**
     * 水上移动：把水平速度换成「船头方向 × 发动机速度 + 衰减后的横向速度」。
     *
     * <p>只动水平两个分量，<b>竖直速度原样交给原版</b> —— 浮力/水线一点都不碰。
     * 横向速度不直接清零而是每 tick 衰减到 45%，所以被撞一下、被推一下还有惯性，
     * 但不会像冰面上的船一样横着滑出去。</p>
     */
    @Override
    public void move(MoverType type, Vec3 motion) {
        if (type == MoverType.SELF && this.isDriveActive()) {
            double rad = Math.toRadians(this.getYRot());
            double hx = -Math.sin(rad);
            double hz = Math.cos(rad);
            double along = motion.x * hx + motion.z * hz;
            double lateralX = motion.x - along * hx;
            double lateralZ = motion.z - along * hz;
            double keep = this.isInWater() ? 0.45D : 0.85D;
            double commanded = this.drive.speed();
            motion = new Vec3(hx * commanded + lateralX * keep,
                    motion.y,
                    hz * commanded + lateralZ * keep);
            this.setDeltaMovement(motion);
        }
        super.move(type, motion);
    }

    /** 从位置变化量量速度：服务端、客户端、别人的客户端（位置是插值来的）都能用。 */
    private void updateMeasured(double prevX, double prevZ, float prevYaw) {
        double dx = this.getX() - prevX;
        double dz = this.getZ() - prevZ;
        double moved = Math.sqrt(dx * dx + dz * dz);
        if (moved > TELEPORT_GUARD) {
            moved = this.measuredSpeed;
        }
        this.movedThisTick = moved;
        this.lastSpeed = this.measuredSpeed;
        this.measuredSpeed = this.measuredSpeed * 0.55D + moved * 0.45D;
        if (this.measuredSpeed < 0.002D) {
            this.measuredSpeed = 0.0D;
        }
        this.yawDeltaThisTick = Mth.wrapDegrees(this.getYRot() - prevYaw);
    }

    // ------------------------------------------------------------------
    // 音效：一次性事件（水花 / 撞击）在服务端播，附近每个玩家各听一次
    // ------------------------------------------------------------------

    private void tickShipSounds() {
        if (this.level().isClientSide) {
            return;
        }
        if (this.impactCooldown > 0) {
            this.impactCooldown--;
        }
        if (this.splashCooldown > 0) {
            this.splashCooldown--;
        }

        // ---- 撞击：上一 tick 明明在动，这一 tick 几乎没挪动 ----
        if (this.impactCooldown == 0 && this.lastSpeed > IMPACT_MIN_SPEED
                && this.movedThisTick < this.lastSpeed * 0.35D) {
            double strength = Math.min(1.0D, this.lastSpeed / ShipDrive.MAX_FORWARD * 1.4D);
            this.lastImpactStrength = strength;
            this.lastImpactTick = this.tickCount;
            this.impactCooldown = IMPACT_COOLDOWN;
            this.playAtShip(ModSounds.SHIP_IMPACT.get(),
                    (float) (0.25D + 0.75D * strength), 0.9F + this.random.nextFloat() * 0.2F);
        }

        // ---- 水花：起步 / 高速急转 / 偶尔的高速拍水，都带冷却和随机音高 ----
        if (this.isInWater() && this.splashCooldown == 0) {
            boolean start = this.lastSpeed < 0.07D && this.measuredSpeed > 0.16D;
            boolean hardTurn = this.measuredSpeed > 0.30D
                    && Math.abs(this.yawDeltaThisTick) > 4.0F
                    && this.random.nextInt(12) == 0;
            boolean wash = this.measuredSpeed > 0.45D && this.random.nextInt(80) == 0;
            if (start || hardTurn || wash) {
                float volume = start ? 0.40F : hardTurn ? 0.50F : 0.30F;
                this.splashCooldown = SPLASH_COOLDOWN + this.random.nextInt(30);
                this.playAtShip(ModSounds.SHIP_SPLASH.get(), volume,
                        0.9F + this.random.nextFloat() * 0.25F);
            }
        }
    }

    private void playAtShip(net.minecraft.sounds.SoundEvent event, float volume, float pitch) {
        this.level().playSound(null, this.getX(), this.getY() + 0.4D, this.getZ(),
                event, SoundSource.NEUTRAL, volume, pitch);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    protected void destroy(DamageSource source) {
        // 不销毁、不掉木板：船是玩家的长期载具
    }

    @Override
    public Item getDropItem() {
        return ModItems.BOAT.get();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 乘客坐在驾驶座上，脚底踩在坐垫上 —— 但这里的返回值**不是**坐垫高度。
     *
     * <p>原版 {@code Boat.positionRider} 把乘客摆到：</p>
     * <pre>
     *   乘客 Y = 船 Y + getPassengersRidingOffset() + passenger.getMyRidingOffset()
     * </pre>
     * <p>而 {@code Player.getMyRidingOffset()} 是 <b>-0.35</b>（不是 0），玩家坐下时
     * 屁股又在大腿根处、比自己的实体 Y 高 {@link ShipGeometry#PLAYER_HIP_ABOVE_PASSENGER}
     * （玩家模型缩到 15/16，髋关节在 y=12 像素）。三件事凑在一起，才能让屁股正好落在
     * 坐垫上表面：</p>
     * <pre>
     *   RIDER_OFFSET = 坐垫面(1.068) + 0.35 − 0.7041 = 0.7139
     * </pre>
     * <p>r35 及以前直接把坐垫面 1.068 塞进来，乘客被抬高了 0.35 格 —— 那就是「人浮在
     * 坐垫上方、身体有一部分悬空」。这几个常数全部由 {@code tools/gen_ship_model.py}
     * 从模型实测几何算出来，改模型时会跟着变。</p>
     */
    @Override
    public double getPassengersRidingOffset() {
        return ShipGeometry.passengerRideHeight();
    }

    /**
     * 乘客前后定位：坐垫不在船体中心，只靠原版那套（左右 + 高度）会让人坐在坐垫最前沿。
     *
     * <p>原版 {@code Boat.positionRider} 只管 X 方向的 {@code getSinglePassengerXOffset()}
     * 和 Y 方向的高度，没有「沿船身前后」这一项。这里把原版算好的位置再沿船身轴线挪
     * {@link ShipGeometry#RIDER_SEAT_Z}，<b>仍然走原版那一次 move</b>（不改 tick、不 teleport、
     * 不自己接管乘客跟随），所以脱离、上下船、服务端同步都还是原版逻辑。</p>
     *
     * <p>方向换算：模型空间 +Z 是船尾，而渲染时模型绕 Y 轴转 {@code 180° − yaw}，
     * 所以模型 +Z 在世界里是 {@code (sin yaw, 0, −cos yaw)}。</p>
     */
    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        if (!this.hasPassenger(passenger)) {
            return;
        }
        double seatZ = ShipGeometry.RIDER_SEAT_Z;
        if (seatZ == 0.0D) {
            super.positionRider(passenger, moveFunction);
            return;
        }
        double rad = Math.toRadians(this.getYRot());
        double dx = Math.sin(rad) * seatZ;
        double dz = -Math.cos(rad) * seatZ;
        super.positionRider(passenger, (entity, x, y, z) ->
                moveFunction.accept(entity, x + dx, y, z + dz));
    }

    /** 船速比例（0~1，相对前进极速），渲染器用它决定引擎震动、螺旋桨转速和船身倾斜。 */
    public float speedRatio() {
        return (float) Math.min(1.0D, this.measuredSpeed / ShipDrive.MAX_FORWARD);
    }

    /** 实测航速（格/tick）。倒车时是绝对值，方向看 {@link #reversing()}。 */
    public double measuredSpeed() {
        return this.measuredSpeed;
    }

    /** 航速换算成格/秒，给人看。 */
    public double speedMetersPerSecond() {
        return this.measuredSpeed * 20.0D;
    }

    /** 是不是在倒车（发动机速度是负的）。 */
    public boolean reversing() {
        return this.drive.speed() < -0.02D;
    }

    /** 发动机负载（0~1）：给客户端音效控制器算「加速声」的音量。 */
    public float engineLoad() {
        return (float) Math.min(1.0D, Math.abs(this.drive.speed()) / ShipDrive.MAX_FORWARD);
    }

    /** 水花/撞击这类事件用：最近一次撞击的强度（0~1）与发生在第几 tick。 */
    public double lastImpactStrength() {
        return this.lastImpactStrength;
    }

    public int lastImpactTick() {
        return this.lastImpactTick;
    }

    /** 舵手（没有就是 null）。 */
    public Player getCaptain() {
        return this.getControllingPassenger() instanceof Player player ? player : null;
    }

    // ------------------------------------------------------------------
    // 高度换算：一律走 ShipGeometry，这里不写任何数字
    // ------------------------------------------------------------------

    /** 船底附近真实的水面高度；附近没有水返回 NaN。 */
    public double waterSurfaceY() {
        return ShipWaterline.surfaceUnder(this.level(), this.getX(), this.getY(), this.getZ());
    }

    /** 模型原点（船体水线）在世界里的高度。 */
    public double modelOriginWorldY() {
        return ShipGeometry.modelOriginY(this.getY());
    }

    /** 龙骨最低点在世界里的高度。 */
    public double hullBottomWorldY() {
        return ShipGeometry.hullBottomY(this.getY());
    }

    /** 舷缘顶在世界里的高度。 */
    public double hullTopWorldY() {
        return ShipGeometry.hullTopY(this.getY());
    }

    /** 主甲板面在世界里的高度。 */
    public double deckWorldY() {
        return ShipGeometry.deckY(this.getY());
    }

    /** 艏部甲板面在世界里的高度。 */
    public double bowDeckWorldY() {
        return ShipGeometry.bowDeckY(this.getY());
    }

    /** 坐凳面（玩家脚底）在世界里的高度。 */
    public double seatWorldY() {
        return ShipGeometry.seatWorldY(this.getY());
    }

    /**
     * 真实水线误差：模型水线在世界里的高度 - 水面高度。
     *
     * <p>正数 = 船浮高了（水线在水面之上），负数 = 船沉了（水线在水面之下），0 = 正好。
     * 以前这里算的是「实体 Y - 水面」，那个数字跟船体水线差着一个模型抬高，
     * 船明明沉了也可能显示接近零。</p>
     */
    public double waterlineError() {
        double surface = this.waterSurfaceY();
        if (Double.isNaN(surface)) {
            return Double.NaN;
        }
        return this.modelOriginWorldY() - surface;
    }

    /** 甲板高出水面多少（负数 = 甲板被淹了）。 */
    public double deckAboveWater() {
        double surface = this.waterSurfaceY();
        if (Double.isNaN(surface)) {
            return Double.NaN;
        }
        return this.deckWorldY() - surface;
    }

    public int waterDepthHere() {
        return ShipWaterline.depthBelow(this.level(), this.blockPosition());
    }

    /** 船身位置的水/流体/空气，给调试输出用。 */
    public String fluidName() {
        FluidState fluid = this.level().getFluidState(this.blockPosition());
        if (fluid.isEmpty()) {
            return "空气";
        }
        if (fluid.is(FluidTags.WATER)) {
            return "水";
        }
        return "其他流体";
    }

    /** 竖直速度（格/tick），正数向上。 */
    public double deltaY() {
        return this.getDeltaMovement().y;
    }

    /** 原版物理那一层看到的水平速度（格/tick）。跟 {@link #measuredSpeed()} 不是一回事。 */
    public double horizontalSpeed() {
        Vec3 motion = this.getDeltaMovement();
        return Math.sqrt(motion.x * motion.x + motion.z * motion.z);
    }

    // ------------------------------------------------------------------
    // 稳定性探针：/tidebound boatdebug 会开一个，默认 600 tick
    // ------------------------------------------------------------------
    public void startStabilityProbe(int ticks, ServerPlayer requester) {
        this.probeTicksLeft = Math.max(1, ticks);
        this.probeTotal = this.probeTicksLeft;
        this.probeTicks = 0;
        this.probeWaterTicks = 0;
        this.probeDeckUnderWater = 0;
        this.probeSamples = 0;
        this.probeErrorSum = 0.0D;
        this.probeErrorMaxAbs = 0.0D;
        this.probeMinY = Double.MAX_VALUE;
        this.probeMaxY = -Double.MAX_VALUE;
        this.probeMinDy = Double.MAX_VALUE;
        this.probeMaxDy = -Double.MAX_VALUE;
        this.probeFirstSum = 0.0D;
        this.probeFirstN = 0;
        this.probeLastSum = 0.0D;
        this.probeLastN = 0;
        this.probeLastMinY = Double.MAX_VALUE;
        this.probeLastMaxY = -Double.MAX_VALUE;
        this.probeReport = null;
        this.probePlayer = requester == null ? null : requester.getUUID();
    }

    public int probeTicksLeft() {
        return this.probeTicksLeft;
    }

    public String probeReport() {
        return this.probeReport;
    }

    private void sampleProbe() {
        if (this.probeTicksLeft <= 0) {
            return;
        }
        this.probeTicksLeft--;
        this.probeTicks++;
        double y = this.getY();
        double dy = this.deltaY();
        if (this.isInWater()) {
            this.probeWaterTicks++;
        }
        this.probeMinY = Math.min(this.probeMinY, y);
        this.probeMaxY = Math.max(this.probeMaxY, y);
        this.probeMinDy = Math.min(this.probeMinDy, dy);
        this.probeMaxDy = Math.max(this.probeMaxDy, dy);

        int quarter = Math.max(1, this.probeTotal / 4);
        if (this.probeTicks <= quarter) {
            this.probeFirstSum += y;
            this.probeFirstN++;
        }
        if (this.probeTicksLeft < quarter) {
            this.probeLastSum += y;
            this.probeLastN++;
            this.probeLastMinY = Math.min(this.probeLastMinY, y);
            this.probeLastMaxY = Math.max(this.probeLastMaxY, y);
        }

        double surface = this.waterSurfaceY();
        if (!Double.isNaN(surface) && this.isInWater()) {
            // 只在水里采样：搁浅在岸上时旁边的水跟船体水线没关系
            double error = this.modelOriginWorldY() - surface;
            this.probeErrorSum += error;
            this.probeErrorMaxAbs = Math.max(this.probeErrorMaxAbs, Math.abs(error));
            this.probeSamples++;
            if (this.deckWorldY() < surface) {
                this.probeDeckUnderWater++;
            }
        }
        if (this.probeTicksLeft == 0) {
            this.finishProbe();
        }
    }

    private void finishProbe() {
        double avgError = this.probeSamples == 0 ? Double.NaN : this.probeErrorSum / this.probeSamples;
        double firstAvg = this.probeFirstN == 0 ? Double.NaN : this.probeFirstSum / this.probeFirstN;
        double lastAvg = this.probeLastN == 0 ? Double.NaN : this.probeLastSum / this.probeLastN;
        double drift = (Double.isNaN(firstAvg) || Double.isNaN(lastAvg)) ? Double.NaN : lastAvg - firstAvg;
        double jitter = this.probeLastN == 0 ? Double.NaN : this.probeLastMaxY - this.probeLastMinY;

        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "浮力测试 %d tick：在水里 %d tick，实体 Y 波动 %.3f（%.3f ~ %.3f）",
                this.probeTotal, this.probeWaterTicks, this.probeMaxY - this.probeMinY,
                this.probeMinY, this.probeMaxY));
        lines.add(String.format(Locale.ROOT,
                "水线误差 平均 %s，最大 %s 方块；甲板被淹 %d tick；竖直速度 %+.3f ~ %+.3f",
                fmt(avgError), Double.isNaN(avgError) ? "无法计算"
                        : String.format(Locale.ROOT, "%.3f", this.probeErrorMaxAbs),
                this.probeDeckUnderWater, this.probeMinDy, this.probeMaxDy));
        lines.add(String.format(Locale.ROOT,
                "前后四分之一平均高度 %s → %s", fmt(firstAvg), fmt(lastAvg)));
        lines.add(verdict(drift, jitter, avgError));
        this.probeReport = String.join("\n", lines);
        if (this.probePlayer != null && this.level().getServer() != null) {
            ServerPlayer player = this.level().getServer().getPlayerList().getPlayer(this.probePlayer);
            if (player != null) {
                for (String line : lines) {
                    player.displayClientMessage(Component.literal(line).withStyle(ChatFormatting.AQUA), false);
                }
            }
        }
    }

    /** 600 tick 的结论：一直浮着 / 持续下沉 / 持续上浮 / 抖 / 甲板进水 / 根本没碰到水。 */
    private String verdict(double drift, double jitter, double avgError) {
        if (this.probeWaterTicks == 0) {
            return "结论：整段时间船体没有碰到水（不在水里，检查放船位置）";
        }
        if (this.probeDeckUnderWater > this.probeTotal / 2) {
            return "结论：甲板长时间在水面以下，船沉了（检查模型抬高与碰撞箱高度）";
        }
        if (!Double.isNaN(drift) && drift < -0.15D) {
            return String.format(Locale.ROOT, "结论：持续下沉（后半段比前半段低了 %.3f 格）", -drift);
        }
        if (!Double.isNaN(drift) && drift > 0.15D) {
            return String.format(Locale.ROOT, "结论：持续上浮（后半段比前半段高了 %.3f 格）", drift);
        }
        if (!Double.isNaN(jitter) && jitter > 0.12D) {
            return String.format(Locale.ROOT, "结论：上下抖动 %.3f 格（幅度过大）", jitter);
        }
        if (!Double.isNaN(avgError) && Math.abs(avgError) > 0.12D) {
            return String.format(Locale.ROOT, "结论：稳定漂浮但水线偏了 %.3f 格", avgError);
        }
        return String.format(Locale.ROOT, "结论：稳定漂浮，水线误差 %.3f 格，甲板一直高于水面", avgError);
    }

    private static String fmt(double value) {
        return Double.isNaN(value) ? "无法计算" : String.format(Locale.ROOT, "%+.3f", value);
    }

    /** 一条给人看的现状摘要（/tidebound boatdebug 的即时部分），一行一条。 */
    public List<String> describeState() {
        List<String> lines = new ArrayList<>();
        AABB box = this.getBoundingBox();
        double surface = this.waterSurfaceY();
        boolean hasWater = !Double.isNaN(surface);
        String surfaceText = hasWater ? String.format(Locale.ROOT, "%.3f", surface) : "附近没有水";
        lines.add(String.format(Locale.ROOT,
                "实体 X=%.2f Y=%.3f Z=%.2f；AABB %.3f ~ %.3f；水面 Y=%s；所在流体：%s；在水里：%s",
                this.getX(), this.getY(), this.getZ(), box.minY, box.maxY,
                surfaceText, this.fluidName(), this.isInWater() ? "是" : "否"));
        lines.add(String.format(Locale.ROOT,
                "模型原点（水线）Y=%s；龙骨 Y=%s；舷缘 Y=%s；甲板 Y=%s；座位 Y=%s",
                rounded(this.modelOriginWorldY()), rounded(this.hullBottomWorldY()),
                rounded(this.hullTopWorldY()), rounded(this.deckWorldY()), rounded(this.seatWorldY())));
        lines.add(String.format(Locale.ROOT,
                "水线误差 %s（正=浮高 负=下沉）；甲板高出水面 %s；竖直速度 %+.4f",
                fmt(this.waterlineError()), fmt(this.deckAboveWater()), this.deltaY()));
        // r39：速度现状（实测值，和原版木船对比）
        lines.add(String.format(Locale.ROOT,
                "航速 %.3f 格/tick（%.1f 格/秒）；原版木船约 %.1f 格/秒，倍数 %.2f；%s；油门 %.2f",
                this.measuredSpeed, this.speedMetersPerSecond(),
                ShipDrive.VANILLA_MAX_FORWARD * 20.0D,
                this.measuredSpeed / (ShipDrive.VANILLA_MAX_FORWARD),
                this.reversing() ? "倒车" : (this.measuredSpeed > 0.02D ? "前进" : "停住"),
                this.engineLoad()));
        // r39：碰撞现状（AABB 与真实船壳的差距）
        lines.add(String.format(Locale.ROOT,
                "碰撞箱：高 %.3f（模型抬高 %.3f，龙骨在碰撞箱底上方 %.3f）；"
                        + "当前朝向 AABB %.2f × %.2f；船壳在外接盒里占 %.0f%%，四角最远空出 %.2f 格",
                ShipGeometry.PHYSICS_HEIGHT, ShipGeometry.MODEL_RENDER_OFFSET_Y,
                ShipGeometry.COLLISION_RESERVE,
                box.getXsize(), box.getZsize(),
                100.0D * ShipHullShape.HULL_AREA / Math.max(0.01D, box.getXsize() * box.getZsize()),
                ShipHullShape.worstCornerGap(this.getYRot())));
        lines.add(String.format(Locale.ROOT,
                "船壳轮廓：%d 个顶点，长 %.2f（z %.2f ~ %.2f），宽 %.2f；朝向 %.0f°；"
                        + "载客 %d；水深 %d 格",
                ShipHullShape.POINT_COUNT, ShipHullShape.STERN_Z - ShipHullShape.BOW_Z,
                ShipHullShape.BOW_Z, ShipHullShape.STERN_Z,
                ShipHullShape.MAX_HALF_BEAM * 2.0D, this.getYRot(),
                this.getPassengers().size(), this.waterDepthHere()));
        lines.add(String.format(Locale.ROOT,
                "乘客：ridingOffset %.4f（坐垫面 %.3f + 0.35 − 髋高 %.4f）；前后 %+.3f；"
                        + "坐垫 Y=%s；乘客脚底 Y=%s；臀部 Y=%s",
                ShipGeometry.passengerRideHeight(), ShipGeometry.SEAT_OFFSET,
                ShipGeometry.PLAYER_HIP_ABOVE_PASSENGER, ShipGeometry.RIDER_SEAT_Z,
                rounded(this.seatWorldY()),
                this.getFirstPassenger() == null ? "无"
                        : rounded(this.getFirstPassenger().getY()),
                this.getFirstPassenger() == null ? "无"
                        : rounded(this.getFirstPassenger().getY()
                        + ShipGeometry.PLAYER_HIP_ABOVE_PASSENGER)));
        return lines;
    }

    private static String rounded(double value) {
        return Double.isNaN(value) ? "无法计算" : String.format(Locale.ROOT, "%.3f", value);
    }

    /** 调试用：船体中心所在方块。 */
    public BlockPos centerBlock() {
        return this.blockPosition();
    }

    /** 船体中心所在方块的 XZ 世界坐标（放船、报错用）。 */
    public Vec3 centerVec() {
        return new Vec3(this.getX(), this.getY(), this.getZ());
    }
}
