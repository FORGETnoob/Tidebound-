package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.fish.FishModels;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * 水里的日常游动（r49 重写）。
 *
 * <h2>r48 的问题</h2>
 * <ul>
 *   <li>每 tick 有 1/25 的概率直接摇一个<b>不检查是不是水</b>的坐标，鱼经常被指挥到岸上或墙里；</li>
 *   <li>只 {@code setWantedPosition} 一次，Goal 下一 tick 就结束，鱼游两下就停；</li>
 *   <li>完全不看鱼的体型、水层和活动范围，大鱼小鱼一个样。</li>
 * </ul>
 *
 * <h2>r49 的循环</h2>
 * <pre>
 *   找目标（按体型决定距离、按 FishTraits 决定水层，候选点要过水/空间/连线三关）
 *        ↓
 *   游过去（转向平滑、快到了减速）
 *        ↓
 *   到达 / 卡住 / 游太久 → 停一小会儿（真正「停下来观察」，但只有十几到几十 tick）
 *        ↓
 *   再找下一个目标（间隔按体型和上次结果浮动，找不到就歇一会儿）
 * </pre>
 *
 * <p><b>性能</b>：一次搜索最多 {@value FishAi#SEARCH_ATTEMPTS} 个候选点，而且只在
 * 「需要新目标」的那一刻做；平时每 tick 只做一次距离比较。水族箱里的鱼用的是更小的
 * 活动范围和更长的停顿时长，不会在玻璃角落反复撞。</p>
 *
 * <p>食人鱼（{@code PiranhaEntity}）用的是同一个类，但走「通用模式」：按自己的碰撞箱
 * 检查空间，没有水层偏好，一直游。</p>
 */
public class FishWanderGoal extends Goal {
    /** 活鱼专用模式；食人鱼这类普通水生生物为 null。 */
    private final LiveFishEntity live;
    private final PathfinderMob fish;
    /** 通用模式的速度系数（活鱼按体型自己算）。 */
    private final double genericSpeed;
    private final int genericChance;

    /** 当前目标点（null = 没在游）。 */
    private Vec3 target;
    /** 这段游了多久 / 最多游多久。 */
    private int swimTicks;
    private int maxSwimTicks;
    /** 停下来观察还剩多久。 */
    private int hoverTicks;
    /** 下一次允许找目标的时间（tickCount）。 */
    private int nextPick;
    /** 连续几次没找到目标：找到一次就清零。 */
    private int failures;
    /** 卡住检测：上一采样位置和没挪窝的连续次数。 */
    private Vec3 lastSample;
    private int noProgressSamples;
    private int sampleTimer;

    /** 活鱼：范围、水层、节奏都按物种数据来。 */
    public FishWanderGoal(LiveFishEntity fish) {
        this.live = fish;
        this.fish = fish;
        this.genericSpeed = 1.0D;
        this.genericChance = 1;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /** 通用水生生物（食人鱼）：简单的连续游动。 */
    public FishWanderGoal(PathfinderMob fish, double speed, int chance) {
        this.live = fish instanceof LiveFishEntity liveFish ? liveFish : null;
        this.fish = fish;
        this.genericSpeed = Math.max(0.3D, speed);
        this.genericChance = Math.max(1, chance);
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.fish.isInWater();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        this.target = null;
        this.swimTicks = 0;
        this.hoverTicks = 0;
        this.nextPick = this.fish.tickCount + 5 + this.fish.getRandom().nextInt(15);
        this.failures = 0;
        this.noProgressSamples = 0;
        this.sampleTimer = 0;
        this.lastSample = this.fish.position();
    }

    @Override
    public void stop() {
        this.target = null;
        this.hoverTicks = 0;
    }

    @Override
    public void tick() {
        if (this.live == null) {
            tickGeneric();
            return;
        }
        if (this.live.isCaptured() || this.live.isLeaping()) {
            return;
        }
        if (this.live.isAquariumFish()) {
            tickAquarium();
            return;
        }
        if (this.target != null) {
            swim();
            return;
        }
        if (this.hoverTicks > 0) {
            // 停下来观察：轻微上下浮动 + 慢慢转头，不是完全僵住
            this.hoverTicks--;
            drift();
            return;
        }
        if (this.fish.tickCount < this.nextPick) {
            return;
        }
        pickTarget();
    }

    // ------------------------------------------------------------------
    // 找目标
    // ------------------------------------------------------------------

    private void pickTarget() {
        FishTraits traits = this.live.traits();
        FishModels.Model model = FishModels.get(this.live.getFishSpecies());
        double length = model.length();
        // 小鱼短距离频繁游，大鱼范围大、游得慢
        double range = Math.max(2.0D, Math.min(12.0D, 2.2D + length * 2.0D));
        int vertical = length > 1.4D ? 3 : 2;
        Vec3 picked = FishAi.pickSwimTarget(this.live, range, vertical, traits.depth());
        if (picked == null) {
            // 这一圈找不到合适的水：歇一会儿再来，别每 tick 重算
            this.failures = Math.min(this.failures + 1, 5);
            this.nextPick = this.fish.tickCount + 20 + this.failures * 15
                    + this.fish.getRandom().nextInt(20);
            this.hoverTicks = Math.min(40, 10 + this.failures * 8);
            return;
        }
        this.failures = 0;
        this.target = picked;
        this.swimTicks = 0;
        double distance = this.fish.position().distanceTo(picked);
        // 游这段最多允许多少 tick：距离 / 大约速度，再给一点余量
        this.maxSwimTicks = (int) (14 + distance * 22.0D);
        this.noProgressSamples = 0;
        this.sampleTimer = 0;
        this.lastSample = this.fish.position();
        FishAi.moveToWater(this.fish, picked, speedFor(this.live));
    }

    /** 体型越大越慢；海马、河豚再慢一点。 */
    private static double speedFor(LiveFishEntity fish) {
        double length = FishModels.get(fish.getFishSpecies()).length();
        double speed = length > 1.6D ? 0.85D : length > 0.9D ? 0.95D : 1.05D;
        FishTraits traits = fish.traits();
        if (traits.special() == FishTraits.Special.SEAHORSE) {
            speed *= 0.55D;
        } else if (traits.special() == FishTraits.Special.PUFFER) {
            speed *= 0.8D;
        }
        return speed;
    }

    // ------------------------------------------------------------------
    // 游
    // ------------------------------------------------------------------

    private void swim() {
        Vec3 target = this.target;
        if (target == null) {
            return;
        }
        this.swimTicks++;
        double distance = this.fish.position().distanceTo(target);
        if (distance < 0.55D) {
            arrive();
            return;
        }
        if (this.swimTicks > this.maxSwimTicks) {
            // 游太久了：多半是绕不过去，换目标
            giveUp();
            return;
        }
        if (++this.sampleTimer >= 10) {
            this.sampleTimer = 0;
            if (this.fish.position().distanceToSqr(this.lastSample) < 0.012D) {
                // 10 tick 挪动不到 0.11 格：被玻璃 / 方块挡住了
                if (++this.noProgressSamples >= 2) {
                    giveUp();
                    return;
                }
            } else {
                this.noProgressSamples = 0;
            }
            this.lastSample = this.fish.position();
        }
        // 每 10 tick 重下一次目标：路径里的水可能被玩家改掉，或者鱼被推开了
        if (this.swimTicks % 10 == 1) {
            FishAi.moveToWater(this.fish, target, speedFor(this.live));
        }
    }

    /** 到了：停一小会儿，再去下一个地方。 */
    private void arrive() {
        this.target = null;
        FishTraits traits = this.live.traits();
        int min = switch (traits.depth()) {
            case BOTTOM -> 12;
            case SURFACE -> 8;
            default -> 6;
        };
        if (traits.special() == FishTraits.Special.SEAHORSE
                || traits.special() == FishTraits.Special.FLATFISH
                || traits.special() == FishTraits.Special.CATFISH) {
            min += 16;
        }
        this.hoverTicks = min + this.fish.getRandom().nextInt(18);
        this.nextPick = this.fish.tickCount + this.hoverTicks
                + 4 + this.fish.getRandom().nextInt(14);
    }

    /** 游不下去：这次放弃，等一会儿再找新目标（并确保不会连着撞墙）。 */
    private void giveUp() {
        this.target = null;
        this.failures = Math.min(this.failures + 1, 5);
        this.hoverTicks = 6 + this.fish.getRandom().nextInt(10);
        this.nextPick = this.fish.tickCount + this.hoverTicks + 10 + this.failures * 10;
    }

    /** 停留时的轻微漂移：让鱼看起来在「悬停观察」，而不是定格。 */
    private void drift() {
        if (this.hoverTicks % 12 != 0) {
            return;
        }
        Vec3 origin = this.fish.position();
        Vec3 small = origin.add(this.fish.getRandom().nextDouble() * 0.8D - 0.4D,
                this.fish.getRandom().nextDouble() * 0.3D - 0.15D,
                this.fish.getRandom().nextDouble() * 0.8D - 0.4D);
        Vec3 clamped = FishAi.clampToWater(this.fish.level(), origin, small);
        if (clamped != null) {
            this.fish.getMoveControl().setWantedPosition(clamped.x, clamped.y, clamped.z, 0.35D);
        }
    }

    // ------------------------------------------------------------------
    // 水族箱：小范围、慢节奏，绝不往玻璃上撞
    // ------------------------------------------------------------------

    private void tickAquarium() {
        if (this.target != null && this.swimTicks++ < 90) {
            if (this.fish.position().distanceTo(this.target) < 0.5D) {
                this.target = null;
                this.hoverTicks = 30 + this.fish.getRandom().nextInt(40);
            } else if (this.swimTicks % 10 == 1) {
                FishAi.moveToWater(this.fish, this.target, 0.6D);
            }
            return;
        }
        if (this.hoverTicks > 0) {
            this.hoverTicks--;
            drift();
            return;
        }
        // 水族箱里活动范围很小：鱼不会在箱子里横冲直撞
        Vec3 picked = FishAi.pickSwimTarget(this.fish, 2.4D, 1, FishTraits.DepthBand.ANY);
        if (picked == null) {
            this.hoverTicks = 30 + this.fish.getRandom().nextInt(20);
            return;
        }
        this.target = picked;
        this.swimTicks = 0;
        FishAi.moveToWater(this.fish, picked, 0.55D);
    }

    // ------------------------------------------------------------------
    // 通用模式（食人鱼这类不归 FishTraits 管的生物）
    // ------------------------------------------------------------------

    private void tickGeneric() {
        if (this.target != null) {
            if (this.fish.position().distanceTo(this.target) < 0.6D) {
                this.target = null;
                this.nextPick = this.fish.tickCount + 5 + this.fish.getRandom().nextInt(20);
            } else if (this.swimTicks++ > 90) {
                this.target = null;
                this.nextPick = this.fish.tickCount + 10;
            } else if (this.swimTicks % 10 == 1) {
                FishAi.moveToWater(this.fish, this.target, this.genericSpeed);
            }
            return;
        }
        if (this.fish.tickCount < this.nextPick) {
            return;
        }
        if (this.fish.getRandom().nextInt(this.genericChance) != 0) {
            this.nextPick = this.fish.tickCount + 2;
            return;
        }
        Vec3 picked = FishAi.pickSwimTarget(this.fish, 8.0D, 2, FishTraits.DepthBand.ANY);
        if (picked == null) {
            this.nextPick = this.fish.tickCount + 15;
            return;
        }
        this.target = picked;
        this.swimTicks = 0;
        FishAi.moveToWater(this.fish, picked, this.genericSpeed);
    }
}
