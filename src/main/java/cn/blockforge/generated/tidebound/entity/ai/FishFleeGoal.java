package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * 受惊逃跑。r48 新增。
 *
 * <p>玩家靠近、在水中快速游动、打了鱼一下，都会给鱼一个「惊吓来源」和一段惊吓时间
 * （见 {@code LiveFishEntity.scare}）。这个 Goal 只负责在被吓到的时候拼命往反方向游，
 * 时间一过自动回到正常的游动 / 群游。</p>
 *
 * <p>它跑在最高优先级：被吓到的时候，群游、贴底、找暗处这些行为都得让路。</p>
 */
public class FishFleeGoal extends Goal {
    private final LiveFishEntity fish;
    private int nextUpdate;

    public FishFleeGoal(LiveFishEntity fish) {
        this.fish = fish;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.fish.isInWater() && this.fish.scareTicks() > 0;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        this.nextUpdate = 0;
    }

    @Override
    public void tick() {
        if (this.fish.tickCount < this.nextUpdate) {
            return;
        }
        // 每 8 tick 重新算一次方向：惊吓来源可能一直在动，但不用每 tick 找
        this.nextUpdate = this.fish.tickCount + 8;
        Vec3 from = this.fish.scareSource();
        Vec3 away = this.fish.position().subtract(from);
        if (away.lengthSqr() < 0.04D) {
            // 正好站在惊吓来源上：随机挑一个方向
            away = new Vec3(this.fish.getRandom().nextDouble() - 0.5D, 0.0D,
                    this.fish.getRandom().nextDouble() - 0.5D);
        }
        Vec3 dir = away.normalize();
        // 每条鱼再自己转一个角度：一片鱼同时逃跑时不会像方阵一样平移
        double swing = (this.fish.getRandom().nextDouble() - 0.5D) * 1.2D;
        dir = new Vec3(dir.x * Math.cos(swing) - dir.z * Math.sin(swing), dir.y,
                dir.x * Math.sin(swing) + dir.z * Math.cos(swing));
        Vec3 target = this.fish.position()
                .add(dir.scale(6.0D + this.fish.getRandom().nextDouble() * 4.0D))
                .add(0.0D, this.fish.getRandom().nextDouble() * 2.0D - 0.5D, 0.0D);
        FishAi.moveToWater(this.fish, target, 1.9D);
    }
}
