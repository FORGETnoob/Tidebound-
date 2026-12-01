package cn.blockforge.generated.tidebound.entity.ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * 追着目标游过去并且下口。用 MoveControl 直连，水里也能追上人。
 */
public class FishChaseGoal extends Goal {
    private final Mob predator;
    private final double speed;
    private LivingEntity target;

    public FishChaseGoal(Mob predator, double speed) {
        this.predator = predator;
        this.speed = speed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!this.predator.isInWater()) {
            return false;
        }
        LivingEntity candidate = this.predator.getTarget();
        if (candidate == null || !candidate.isAlive()) {
            return false;
        }
        if (this.predator.distanceToSqr(candidate) > 576.0D) {
            return false;
        }
        this.target = candidate;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.predator.isInWater() && this.target != null && this.target.isAlive()
                && this.predator.distanceToSqr(this.target) < 900.0D;
    }

    @Override
    public void tick() {
        if (this.target == null) {
            return;
        }
        this.predator.getLookControl().setLookAt(this.target, 30.0F, 30.0F);
        this.predator.getMoveControl().setWantedPosition(this.target.getX(),
                this.target.getY() + 0.25D, this.target.getZ(), this.speed);
        if (this.predator.distanceToSqr(this.target) < 2.5D) {
            this.predator.doHurtTarget(this.target);
        }
    }

    @Override
    public void stop() {
        this.target = null;
    }
}
