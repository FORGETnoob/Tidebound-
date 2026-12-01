package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.entity.PiranhaEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * 食人鱼的小群行为。r48 新增。
 *
 * <p>食人鱼不是 {@code LiveFishEntity}（它是独立的实体类型，老存档里已经有了），
 * 所以单独一个 Goal，只做两件事：</p>
 * <ol>
 *   <li><b>成群但不重叠</b>：跟同伴保持 2~4 格，挤在一起就往旁边散；</li>
 *   <li><b>受威胁集体逃离</b>：一条被打了，附近几条一起跑一段。</li>
 * </ol>
 *
 * <p>「无条件围攻玩家」由 {@code PiranhaEntity} 里的目标选择条件限制：
 * 只有附近同类够多、玩家在水里、并且随机通过时才会上来咬。</p>
 */
public class PiranhaPackGoal extends Goal {
    /** 群体保持的距离区间。 */
    private static final double KEEP_MIN = 2.0D;
    private static final double KEEP_MAX = 4.5D;

    private final PiranhaEntity piranha;
    private int nextUpdate;

    public PiranhaPackGoal(PiranhaEntity piranha) {
        this.piranha = piranha;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.piranha.isInWater();
    }

    @Override
    public boolean canContinueToUse() {
        return this.piranha.isInWater();
    }

    @Override
    public void tick() {
        if (this.piranha.tickCount < this.nextUpdate) {
            return;
        }
        this.nextUpdate = this.piranha.tickCount + 12;

        if (this.piranha.fleeTicks() > 0) {
            Vec3 away = this.piranha.position().subtract(this.piranha.fleeSource());
            if (away.lengthSqr() < 0.04D) {
                away = new Vec3(this.piranha.getRandom().nextDouble() - 0.5D, 0.0D,
                        this.piranha.getRandom().nextDouble() - 0.5D);
            }
            Vec3 target = this.piranha.position().add(away.normalize().scale(6.0D));
            FishAi.moveToWater(this.piranha, target, 1.7D);
            return;
        }

        List<PiranhaEntity> pack = this.piranha.level().getEntitiesOfClass(PiranhaEntity.class,
                this.piranha.getBoundingBox().inflate(9.0D),
                other -> other != this.piranha && other.isAlive());
        if (pack.isEmpty()) {
            return;
        }
        Vec3 center = Vec3.ZERO;
        int count = 0;
        for (PiranhaEntity other : pack) {
            center = center.add(other.position());
            count++;
        }
        center = center.scale(1.0D / count);
        double distance = this.piranha.position().distanceTo(center);
        Vec3 target;
        if (distance > KEEP_MAX) {
            // 掉队了：往群体靠
            target = center;
        } else if (distance < KEEP_MIN) {
            // 挤在一起了：往旁边让开
            Vec3 away = this.piranha.position().subtract(center);
            target = this.piranha.position().add(away.normalize().scale(2.0D));
        } else {
            return;
        }
        FishAi.moveToWater(this.piranha, target, 1.05D);
    }
}
