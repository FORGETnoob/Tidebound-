package cn.blockforge.generated.tidebound.entity.ai;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;

/**
 * 鱼类专用的移动控制器（r49）。
 *
 * <h2>为什么要自己写</h2>
 * <p>1.20.1 的 {@link SmoothSwimmingMoveControl} 只要<b>没有导航路径</b>就会把
 * {@code speed / zza / yya} 全部清零 —— 它只认 {@code getNavigation().moveTo(...)}。
 * r48 的鱼类 Goal 全都是直接 {@code getMoveControl().setWantedPosition(...)}，
 * 于是「设了目标 → 控制器每 tick 清零 → 鱼不动」，这就是玩家看到的「鱼几乎不动」。</p>
 *
 * <p>而这个项目里的鱼又不能用寻路：水域窄、目标点常常贴着岸，寻路失败率高，
 * 失败之后鱼会原地不动，反而更糟。</p>
 *
 * <h2>两种模式</h2>
 * <ul>
 *   <li><b>导航模式</b>：有寻路路径时直接交给原版（{@code super.tick()}），保持兼容；</li>
 *   <li><b>直游模式</b>：没有路径时自己算 —— 先把身体平滑转向目标，再按俯仰角分配
 *       {@code zza}（前进）和 {@code yya}（上浮/下潜），然后交给原版水生物理去移动。
 *       数值口径和原版 {@code SmoothSwimmingMoveControl} 完全一致（{@code speedModifier
 *       × MOVEMENT_SPEED}），所以看起来和原版鱼一样自然。</li>
 * </ul>
 *
 * <p>转弯有角速度上限，所以鱼会画弧线而不是原地掉头；到达目标附近会自己收油，
 * 不会在目标点上抖动。控制器本身不做任何方块查询 —— 目标点是否在水里由 Goal 那边保证。</p>
 */
public class FishMoveControl extends SmoothSwimmingMoveControl {
    /** 每 tick 最多转多少度（偏航）。 */
    private final int turnYaw;
    /** 每 tick 最多抬/低头多少度。 */
    private final int turnPitch;
    /** 俯仰角上限：鱼不会垂直往上冲。 */
    private final float maxPitch;
    /** 进水里时的速度系数（和原版一致）。 */
    private final float inWaterSpeed;
    /**
     * 游动速度的额外系数。
     *
     * <p>鱼的 {@code MOVEMENT_SPEED} 属性只有 0.12，是照陆生动物的口径填的；水里靠
     * {@code moveRelative} 的 0.02 系数推动，直接按属性算出来的速度大概只有 0.4 格/秒，
     * 看着像在飘。原版热带鱼这个属性是 0.4，所以这里补一个 2 倍系数：
     * 实际大约 0.9~1.2 格/秒，大鱼慢一点、小鱼快一点，和原版鱼一个观感。
     * 只影响游泳输入，不动属性本体（免得影响跳跃、上岸这些别的行为）。</p>
     */
    private static final float SWIM_SPEED_SCALE = 2.0F;

    /** 当前这段移动是不是「直游模式」。 */
    private boolean direct;
    /** 到达判定半径。 */
    private double arriveRadius = 0.45D;
    /** 上一 tick 的位置，用来判断是不是被卡住了。 */
    private double lastX;
    private double lastY;
    private double lastZ;

    public FishMoveControl(Mob mob, int turnYaw, int turnPitch, float maxPitch) {
        // 原版参数：maxTurnX(俯仰) / maxTurnY(偏航) / 水中速度系数 / 出水速度系数 / 是否受重力
        super(mob, turnPitch, turnYaw, 0.9F, 0.9F, true);
        this.turnYaw = turnYaw;
        this.turnPitch = turnPitch;
        this.maxPitch = maxPitch;
        this.inWaterSpeed = 0.9F;
    }

    /** 想让鱼游到哪（和原版 MoveControl 的入口一致，Goal 那边不用改）。 */
    @Override
    public void setWantedPosition(double x, double y, double z, double speed) {
        super.setWantedPosition(x, y, z, speed);
        this.direct = true;
    }

    /** 停下（不再推进，靠水的阻力慢慢滑住）。 */
    public void stopSwimming() {
        this.direct = false;
        this.operation = MoveControl.Operation.WAIT;
        this.mob.setSpeed(0.0F);
        this.mob.setZza(0.0F);
        this.mob.setYya(0.0F);
        this.mob.setXxa(0.0F);
    }

    /** 现在还有目标吗。 */
    public boolean isSwimming() {
        return this.direct && this.operation == MoveControl.Operation.MOVE_TO;
    }

    /** 调整「算到达了」的距离：大鱼用大一点，小鱼用小一点。 */
    public void setArriveRadius(double radius) {
        this.arriveRadius = Math.max(0.2D, radius);
    }

    @Override
    public void tick() {
        this.lastX = this.mob.getX();
        this.lastY = this.mob.getY();
        this.lastZ = this.mob.getZ();

        if (this.operation != MoveControl.Operation.MOVE_TO) {
            this.direct = false;
            // 原版：没目标时收油。这里不清速度，让水阻把鱼慢慢带停，看起来才像鱼
            this.mob.setZza(0.0F);
            this.mob.setYya(0.0F);
            this.mob.setXxa(0.0F);
            return;
        }
        if (!this.direct) {
            // 有寻路路径：原版那套平滑游动（保持兼容）
            super.tick();
            return;
        }
        // 有路径时优先用路径（比如以后要绕墙）
        if (!this.mob.getNavigation().isDone()) {
            super.tick();
            return;
        }
        this.swimDirect();
    }

    /** 直游：平滑转向 + 按俯仰分配前进/上浮分量。 */
    private void swimDirect() {
        double dx = this.wantedX - this.mob.getX();
        double dy = this.wantedY - this.mob.getY();
        double dz = this.wantedZ - this.mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < this.arriveRadius) {
            this.stopSwimming();
            return;
        }

        // 1. 偏航：朝目标方向转，但每 tick 有上限 → 转弯是弧线
        float wantedYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.mob.setYRot(this.rotlerp(this.mob.getYRot(), wantedYaw, this.turnYaw));
        this.mob.yBodyRot = this.mob.getYRot();
        this.mob.yHeadRot = this.mob.getYRot();

        // 2. 俯仰：只为「改变深度」服务，且不能太陡
        float wantedPitch = (float) (-Math.toDegrees(Mth.atan2(dy, Math.max(0.05D, horizontal))));
        wantedPitch = Mth.clamp(wantedPitch, -this.maxPitch, this.maxPitch);
        this.mob.setXRot(this.rotlerp(this.mob.getXRot(), wantedPitch, this.turnPitch));

        // 3. 速度：口径和原版 SmoothSwimmingMoveControl 一致
        float base = (float) (this.speedModifier
                * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED)) * SWIM_SPEED_SCALE;
        if (this.mob.isInWater()) {
            this.mob.setSpeed(base * this.inWaterSpeed);
            float radian = Mth.DEG_TO_RAD * this.mob.getXRot();
            float cos = Mth.cos(radian);
            float sin = Mth.sin(radian);
            // 快到了就减速，免得在目标点上抽搐
            float near = distance < 1.2D ? (float) (distance / 1.2D) : 1.0F;
            this.mob.setZza(cos * base * near);
            this.mob.setYya(-sin * base * near);
            this.mob.setXxa(0.0F);
        } else {
            // 不小心窜出水面：给一点点向前的力，剩下的交给重力，落回水里继续游
            this.mob.setSpeed(base);
            this.mob.setZza(base);
            this.mob.setYya(0.0F);
        }
    }

    /** 这一 tick 是不是几乎没挪窝（被墙/玻璃挡住）。供 Goal 判断要不要换目标。 */
    public boolean madeNoProgress() {
        double dx = this.mob.getX() - this.lastX;
        double dy = this.mob.getY() - this.lastY;
        double dz = this.mob.getZ() - this.lastZ;
        return dx * dx + dy * dy + dz * dz < 2.0E-5D && this.direct
                && this.operation == MoveControl.Operation.MOVE_TO;
    }
}
