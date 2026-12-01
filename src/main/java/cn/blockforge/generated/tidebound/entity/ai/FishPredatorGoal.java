package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * 掠食性鱼类捕食小型鱼。r48 新增。
 *
 * <p>只给 {@code FishTraits.Prey} 不是 {@code NONE} 的鱼注册。规则：</p>
 * <ul>
 *   <li>只看自己周围 12 格；</li>
 *   <li>猎物必须明显比自己小（见 {@code LiveFishEntity.canHunt}），所以鲨鱼不会去追另一条鲨鱼；</li>
 *   <li>同一条猎物在同一时间只归一个掠食者：抢不到目标的鱼直接放弃，
 *       不会出现五条鲨鱼追同一条沙丁鱼；</li>
 *   <li>捕食成功后有 200 tick 冷却，不会一直吃。</li>
 * </ul>
 *
 * <p>猎物会被吓跑（{@code LiveFishEntity} 每 20 tick 检查一次自己有没有被盯上），
 * 所以玩家能看到「小鱼四处逃、大鱼在后面追」。</p>
 */
public class FishPredatorGoal extends Goal {
    private static final double SEARCH_RADIUS = 12.0D;
    /** 两次捕食之间至少隔这么久（tick）。 */
    private static final int HUNT_COOLDOWN = 200;
    /** 追多久追不到就放弃。 */
    private static final int MAX_CHASE = 140;

    private final LiveFishEntity fish;
    private LiveFishEntity prey;
    private int cooldown;
    private int chaseTicks;

    public FishPredatorGoal(LiveFishEntity fish) {
        this.fish = fish;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!this.fish.isInWater() || this.fish.isLeaping() || this.fish.isAquariumFish()) {
            return false;
        }
        if (!this.fish.traits().prey().hunts()) {
            return false;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            return false;
        }
        // 按 id 错开扫描时刻：同一个 tick 不会有几十条掠食鱼一起扫范围
        if (this.fish.tickCount % 40 != this.fish.getId() % 40) {
            return false;
        }
        this.prey = this.findPrey();
        return this.prey != null;
    }

    @Override
    public boolean canContinueToUse() {
        return this.prey != null && this.prey.isAlive() && this.fish.isInWater()
                && this.chaseTicks < MAX_CHASE;
    }

    @Override
    public void start() {
        this.chaseTicks = 0;
    }

    @Override
    public void stop() {
        if (this.prey != null) {
            this.prey.releasePreyClaim(this.fish.getId());
        }
        this.prey = null;
        this.chaseTicks = 0;
    }

    @Override
    public void tick() {
        LiveFishEntity target = this.prey;
        if (target == null || !target.isAlive()) {
            return;
        }
        this.chaseTicks++;
        // 冲刺：比普通游动快很多，但有限
        Vec3 aim = target.position();
        this.fish.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.fish.getMoveControl().setWantedPosition(aim.x, aim.y + 0.1D, aim.z, 1.65D);

        // 猎物被盯上之后会一直逃：让「被追」这件事传出去
        if (this.chaseTicks % 20 == 0) {
            target.scare(this.fish.position(), 40);
        }
        if (this.fish.distanceToSqr(target) < 1.7D) {
            this.eat(target);
        }
    }

    /** 一口吞掉：猎物直接消失（不掉鱼物品，避免「养一条鲨鱼就能刷鱼」），掠食者回一点血。 */
    private void eat(LiveFishEntity target) {
        this.cooldown = HUNT_COOLDOWN;
        this.fish.heal(2.0F);
        // 玩家正好看见这场捕食：图鉴里「见过捕食行为」解锁
        this.fish.observe();
        if (this.fish.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.BUBBLE_POP, target.getX(), target.getY() + 0.2D,
                    target.getZ(), 8, 0.25D, 0.15D, 0.25D, 0.03D);
            level.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + 0.2D,
                    target.getZ(), 6, 0.2D, 0.1D, 0.2D, 0.04D);
            level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL,
                    0.4F, 1.4F);
        }
        target.releasePreyClaim(this.fish.getId());
        target.discard();
        this.prey = null;
    }

    /** 找一条能吃的鱼，抢不到就继续找下一条。 */
    private LiveFishEntity findPrey() {
        List<LiveFishEntity> candidates = this.fish.level().getEntitiesOfClass(LiveFishEntity.class,
                this.fish.getBoundingBox().inflate(SEARCH_RADIUS),
                candidate -> candidate.isAlive() && candidate != this.fish
                        && this.fish.canHunt(candidate));
        LiveFishEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        int checked = 0;
        for (LiveFishEntity candidate : candidates) {
            if (checked++ >= 8) {
                break;
            }
            // 已经归别的掠食者了：跳过，避免多条鱼追同一目标
            if (!candidate.claimAsPrey(this.fish.getId(), 120)) {
                continue;
            }
            double distance = this.fish.distanceToSqr(candidate);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            } else {
                candidate.releasePreyClaim(this.fish.getId());
            }
        }
        return best;
    }
}
