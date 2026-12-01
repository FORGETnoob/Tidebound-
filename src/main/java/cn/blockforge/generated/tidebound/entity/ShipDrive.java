package cn.blockforge.generated.tidebound.entity;

/**
 * 钓鱼艇的发动机与舵：一整套速度控制，不跟原版 {@code Boat} 抢方向盘。
 *
 * <h2>为什么不直接在 {@code tick()} 里乘一个系数</h2>
 * r38 及以前是「每 tick 把水平速度乘以 1.012，直到 0.55」—— 那种写法有三个毛病：
 * <ol>
 *   <li>不看输入：只要船在动、有人坐，就一直加速，松手也在加速；</li>
 *   <li>和原版 {@code Boat.controlBoat()} 的推力叠加：原版自己每 tick 加 0.04、
 *       再乘 0.9 阻力，两套控制互相打架，速度到底是多少全靠猜；</li>
 *   <li>没有减速、没有倒车、没有转向惯性。</li>
 * </ol>
 *
 * <h2>这一版怎么接管</h2>
 * <ul>
 *   <li>方向键在 {@code ShipEntity.setInput} 里截下来，同时把原版输入置为 false ——
 *       原版那套推力/转向就彻底不参与了，<b>浮力、水线、碰撞全都不动</b>。</li>
 *   <li>速度是「沿船头方向的标量」，按输入、当前速度、阻力、水面状态积分出来：</li>
 * </ul>
 * <pre>
 *   油门   前进  → 目标 +MAX_FORWARD
 *          后退  → 目标 −MAX_REVERSE
 *          没按  → 目标 0（靠阻力自然减速，不是急刹）
 *   加速度 起步 0.030 格/tick²，接近极速时降到 0.011（越接近极速越推不动）
 *   阻力   0.009 ~ 0.015，随速度变大（水阻）
 *   反向   前进中按后退：先按 0.026 刹车，速度过零后自然变成倒车
 * </pre>
 *
 * <h2>转向</h2>
 * 舵角速度也是积分出来的：低速 7.5°/tick（灵活），高速 5.5°/tick（有惯性），
 * 松手后 1.1°/tick² 回正，所以「松开方向键船还在转」不会发生。
 *
 * <p>所有数字都从「原版船 0.4 格/tick = 8 格/秒」换算：这里极速 0.68 格/tick = 13.6 格/秒，
 * 约 1.7 倍。`tools/sim_ship_physics.py` 用同一套公式跑模拟，输出两种船的加速曲线对比。</p>
 */
public final class ShipDrive {
    /** 前进极速（格/tick）：0.68 ≈ 13.6 格/秒，原版木船 0.40 ≈ 8 格/秒 */
    public static final double MAX_FORWARD = 0.68D;
    /** 倒车极速（格/tick）：倒车比前进慢得多，这是故意的 */
    public static final double MAX_REVERSE = 0.26D;
    /** 原版木船的极速（格/tick），只用来做对比和调校，不参与运算 */
    public static final double VANILLA_MAX_FORWARD = 0.40D;

    /** 浅水（水深 ≤ 1 格）时的极速比例 */
    private static final double SHALLOW_FACTOR = 0.72D;
    /** 上岸后只留一点滑行能力，不能保持水上极速 */
    private static final double LAND_FACTOR = 0.25D;
    /** 水面状态切换的平滑速度（每 tick），避免进水/上岸时速度突然跳 */
    private static final double WATER_FACTOR_STEP = 0.04D;

    /** 起步推力（格/tick²） */
    private static final double ACCEL_START = 0.030D;
    /** 接近极速时的推力 */
    private static final double ACCEL_TOP = 0.011D;
    /** 松手后的基础阻力 */
    private static final double COAST_START = 0.009D;
    /** 高速时的阻力 */
    private static final double COAST_TOP = 0.015D;
    /** 前进中按后退的刹车减速度 */
    private static final double BRAKE = 0.026D;

    /** 低速舵角速度（度/tick） */
    private static final double TURN_SLOW = 7.5D;
    /** 高速舵角速度（度/tick） */
    private static final double TURN_FAST = 5.5D;
    /** 舵角加速度（度/tick²） */
    private static final double TURN_SPIN_UP = 0.55D;
    /** 松手后舵回正速度（度/tick²） */
    private static final double TURN_SPIN_DOWN = 1.10D;
    /** 不在水里时舵效打折 */
    private static final double TURN_OUT_OF_WATER = 0.55D;

    /** 当前沿船头方向的速度（格/tick，负数 = 倒车） */
    private double speed;
    /** 当前舵角速度（度/tick，正 = 右转） */
    private double yawRate;
    /** 水面状态系数：1 = 深水，浅水 0.72，上岸 0.25（平滑过渡） */
    private double waterFactor = 1.0D;
    /** 最近一 tick 是否撞住了（给音效用） */
    private boolean blocked;
    /** 撞住时的指令速度（决定撞击声多重） */
    private double blockedSpeed;

    public double speed() {
        return this.speed;
    }

    public double yawRate() {
        return this.yawRate;
    }

    public double waterFactor() {
        return this.waterFactor;
    }

    public boolean blocked() {
        return this.blocked;
    }

    public double blockedSpeed() {
        return this.blockedSpeed;
    }

    /** 速度占前进极速的比例（倒车算绝对值），0~1。 */
    public double speedRatio() {
        return Math.min(1.0D, Math.abs(this.speed) / MAX_FORWARD);
    }

    /** 极速提示：现在这艘船在这个水面状态下的最高前进速度 */
    public double maxForwardHere() {
        return MAX_FORWARD * this.waterFactor;
    }

    /** 直接把速度对齐到实测值（没人在开、或者刚进水时用）。 */
    public void syncTo(double measuredSpeed) {
        this.speed = Math.max(-MAX_REVERSE, Math.min(this.maxForwardHere(), measuredSpeed));
    }

    /**
     * 这一 tick 的油门/舵：更新内部速度与舵角，返回「这一 tick 应该转多少度」。
     *
     * @param forward  W
     * @param back     S
     * @param left     A
     * @param right    D
     * @param inWater  船现在碰得到水吗
     * @param waterDepth 脚下有几格水（≤1 算浅水）
     */
    public double step(boolean forward, boolean back, boolean left, boolean right,
                       boolean inWater, int waterDepth) {
        // ---- 水面状态平滑过渡：进水别突然满速，上岸别保持极速 ----
        double wantWater = inWater ? (waterDepth <= 1 ? SHALLOW_FACTOR : 1.0D) : LAND_FACTOR;
        this.waterFactor = approach(this.waterFactor, wantWater, WATER_FACTOR_STEP);

        // ---- 油门目标 ----
        double maxForward = MAX_FORWARD * this.waterFactor;
        double maxReverse = MAX_REVERSE * this.waterFactor;
        double target;
        if (forward && !back) {
            target = maxForward;
        } else if (back && !forward) {
            target = -maxReverse;
        } else {
            target = 0.0D;
        }

        // ---- 加减速：全按「当前速度离目标多远」算，不硬拽 ----
        double ratio = this.speedRatio();
        double delta;
        if (target == 0.0D) {
            // 松手：阻力随速度变大，滑行一段自然停住
            delta = COAST_START + (COAST_TOP - COAST_START) * ratio;
        } else if (target > 0.0D && this.speed < -0.02D || target < 0.0D && this.speed > 0.02D) {
            // 前进中按后退（或反过来）：先刹车，过零之后再往目标走
            delta = BRAKE;
        } else if (Math.abs(target) > Math.abs(this.speed)) {
            // 还不到目标：推力随速度衰减（低转速扭矩大，极速附近推不动）
            delta = ACCEL_START + (ACCEL_TOP - ACCEL_START) * ratio;
        } else {
            // 超过目标（例如从深水冲进浅水）：让阻力把它拉回来
            delta = COAST_START + (COAST_TOP - COAST_START) * ratio;
        }
        this.speed = approach(this.speed, target, delta);
        this.speed = Math.max(-maxReverse, Math.min(maxForward, this.speed));
        if (Math.abs(this.speed) < 0.002D && target == 0.0D) {
            this.speed = 0.0D;
        }

        // ---- 舵：低速灵活、高速有惯性、松手回正 ----
        double turnMax = TURN_SLOW + (TURN_FAST - TURN_SLOW) * this.speedRatio();
        if (!inWater) {
            turnMax *= TURN_OUT_OF_WATER;
        }
        double targetRate;
        if (left && !right) {
            targetRate = -turnMax;
        } else if (right && !left) {
            targetRate = turnMax;
        } else {
            targetRate = 0.0D;
        }
        double rateDelta = targetRate == 0.0D ? TURN_SPIN_DOWN : TURN_SPIN_UP;
        this.yawRate = approach(this.yawRate, targetRate, rateDelta);
        if (Math.abs(this.yawRate) < 0.02D) {
            this.yawRate = 0.0D;
        }

        // 打舵会吃掉一点速度（船底阻力），但很小，不至于「一转向就掉速」
        this.speed *= 1.0D - 0.0035D * Math.abs(this.yawRate);
        return this.yawRate;
    }

    /**
     * 移动之后对账：指令速度明明不小，实际却几乎没挪动 ⇒ 撞住了。
     *
     * <p>撞住不是「把速度清零」：清零会让船像被瞬间刹停，而且下一 tick 又满推力冲上去会抖。
     * 这里按「挪动了多少」比例掉速，并记下撞住时的速度给音效用。</p>
     *
     * @param actualAlong 这一 tick 真正沿船头方向挪了多少格（可为负，被弹回来）
     */
    public void noteBlocked(double actualAlong, double commanded) {
        this.blocked = false;
        if (Math.abs(commanded) < 0.08D) {
            return;
        }
        double ratio = actualAlong / commanded;
        if (ratio < 0.25D) {
            this.speed *= 0.25D;
            this.blocked = true;
            this.blockedSpeed = Math.abs(commanded);
        } else if (ratio < 0.70D) {
            this.speed *= 0.75D;
        }
    }

    /** 每 tick 开始时清掉上一 tick 的撞击标记 */
    public void clearBlocked() {
        this.blocked = false;
    }

    private static double approach(double current, double target, double maxStep) {
        double diff = target - current;
        if (Math.abs(diff) <= maxStep) {
            return target;
        }
        return current + Math.signum(diff) * maxStep;
    }
}
