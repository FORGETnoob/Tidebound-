package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.ecology.FishTraits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * 特殊鱼类动作的总入口：河豚膨胀、飞鱼跃出、鲶鱼找暗处、海马小范围漂浮、鲽鱼贴底、深海鱼发光。
 *
 * <p>为什么放在一个 Goal 里而不是每种鱼一个类：这些动作都很短，而且同一时刻一条鱼只会做
 * 其中一种（它们由 {@link FishTraits.Special} 决定，互斥）。拆成六个类每个只有十来行，
 * 反而更难找。真正的分派在 {@link #tick()} 里，一个 switch 看得清。</p>
 *
 * <p>鲨鱼、食人鱼、电鳗不在这个类里：捕食走 {@code FishPredatorGoal}，
 * 电击在 {@code LiveFishEntity.hurt} 里（它是对「被打」的反应，不是主动行为）。</p>
 */
public class FishSpecialGoal extends Goal {
    private final LiveFishEntity fish;
    private int timer;
    private int leapCooldown;
    private int inflateTicks;

    public FishSpecialGoal(LiveFishEntity fish) {
        this.fish = fish;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        FishTraits.Special special = this.fish.traits().special();
        return this.fish.isInWater() && special != FishTraits.Special.NONE
                && special != FishTraits.Special.SHARK && special != FishTraits.Special.PIRANHA
                && special != FishTraits.Special.ELECTRIC;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (this.leapCooldown > 0) {
            this.leapCooldown--;
        }
        if (this.timer > 0) {
            this.timer--;
            return;
        }
        this.timer = 20 + this.fish.getRandom().nextInt(30);
        switch (this.fish.traits().special()) {
            case PUFFER -> this.puffer();
            case FLYING -> this.flying();
            case CATFISH -> this.bottomDweller(true);
            case FLATFISH -> this.bottomDweller(false);
            case SEAHORSE -> this.seahorse();
            case ANGLER -> this.anglerGlow();
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------
    // 河豚：有威胁就鼓起来，威胁没了再缩回去
    // ------------------------------------------------------------------

    private void puffer() {
        if (this.fish.isAquariumFish()) {
            // 水族箱里没有威胁，除非玩家贴到玻璃上
            this.fish.setInflate(this.fish.distanceToNearestPlayer() < 2.6D ? 1.0F : 0.0F);
            return;
        }
        boolean threatened = this.fish.distanceToNearestPlayer() < 5.0D
                || this.predatorNear()
                || this.fish.getHealth() < this.fish.getMaxHealth() * 0.6F;
        if (threatened) {
            this.fish.setInflate(1.0F);
            this.inflateTicks = 0;
        } else if (++this.inflateTicks > 60) {
            // 威胁解除后再保持一小会儿，然后缩回正常大小
            this.fish.setInflate(0.0F);
        }
    }

    // ------------------------------------------------------------------
    // 飞鱼：从水面窜出去滑一小段
    // ------------------------------------------------------------------

    private void flying() {
        if (this.leapCooldown > 0 || this.fish.isLeaping() || this.fish.isAquariumFish()) {
            return;
        }
        if (this.fish.getRandom().nextInt(4) != 0) {
            return;
        }
        int surfaceGap = this.fish.surfaceGap();
        if (surfaceGap > 2 || surfaceGap < 0) {
            // 在深水里不乱窜；-1 表示头顶上面没水，本来就在水面附近
            return;
        }
        if (this.fish.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SPLASH, this.fish.getX(), this.fish.getY() + 0.1D,
                    this.fish.getZ(), 8, 0.25D, 0.1D, 0.25D, 0.06D);
        }
        this.fish.startLeap();
        this.leapCooldown = 180 + this.fish.getRandom().nextInt(120);
    }

    // ------------------------------------------------------------------
    // 鲶鱼：贴底 + 喜欢往暗处钻；鲽鱼：只贴底
    // ------------------------------------------------------------------

    private void bottomDweller(boolean seekCover) {
        BlockPos origin = this.fish.blockPosition();
        BlockPos bottom = FishAi.bottomOf(this.fish.level(), origin);
        Vec3 target = new Vec3(this.fish.getX(), bottom.getY() + 0.3D, this.fish.getZ());
        if (seekCover && this.fish.getRandom().nextInt(3) == 0) {
            BlockPos shade = FishAi.shadySpotNear(this.fish.level(), bottom, 5);
            if (shade != null) {
                target = new Vec3(shade.getX() + 0.5D, shade.getY() + 0.35D, shade.getZ() + 0.5D);
            }
        } else {
            // 沿着水底慢慢挪一小段
            target = target.add(this.fish.getRandom().nextDouble() * 3.0D - 1.5D, 0.0D,
                    this.fish.getRandom().nextDouble() * 3.0D - 1.5D);
        }
        // r49：目标点先过一遍「是不是水、放不放得下」，再让控制器直游过去
        Vec3 picked = FishAi.pickSwimTargetTowards(this.fish, target);
        if (picked != null) {
            FishAi.moveToWater(this.fish, picked, 0.75D);
        }
    }

    // ------------------------------------------------------------------
    // 海马：只在很小的范围里漂
    // ------------------------------------------------------------------

    private void seahorse() {
        Vec3 origin = this.fish.position();
        Vec3 target = origin.add(this.fish.getRandom().nextDouble() * 1.6D - 0.8D,
                this.fish.getRandom().nextDouble() * 0.8D - 0.4D,
                this.fish.getRandom().nextDouble() * 1.6D - 0.8D);
        Vec3 picked = FishAi.pickSwimTargetTowards(this.fish, target);
        if (picked != null) {
            FishAi.moveToWater(this.fish, picked, 0.45D);
        }
    }

    // ------------------------------------------------------------------
    // 深海发光鱼：身上偶尔冒一点光
    // ------------------------------------------------------------------

    private void anglerGlow() {
        if (!(this.fish.level() instanceof ServerLevel level)) {
            return;
        }
        level.sendParticles(ParticleTypes.END_ROD, this.fish.getX(), this.fish.getY() + 0.25D,
                this.fish.getZ(), 1, 0.08D, 0.08D, 0.08D, 0.0D);
    }

    /** 附近有没有掠食者（河豚判断威胁用）。 */
    private boolean predatorNear() {
        return this.fish.hasNearbyPredator(6.0D);
    }
}
