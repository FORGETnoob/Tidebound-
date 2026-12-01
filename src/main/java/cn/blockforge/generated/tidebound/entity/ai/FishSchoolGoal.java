package cn.blockforge.generated.tidebound.entity.ai;

import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * 鱼群行为（r49 完善）。
 *
 * <p>不是「多条鱼随机聚在一起」，而是三条规则叠起来：</p>
 * <ol>
 *   <li><b>靠拢</b>：往附近同种鱼的平均位置游；</li>
 *   <li><b>分离</b>：离得太近就往反方向推，所以鱼群不会叠成一坨；</li>
 *   <li><b>错位</b>：每条鱼的目标点按自己的 id 往一边偏一点 —— 十几条鱼围着同一个坐标
 *       打转是鱼群最难看的样子。</li>
 * </ol>
 *
 * <p>另外还负责「集体逃离」：只要群里有一条被吓到，身边这几条立刻一起跑；
 * 逃跑方向由各自的位置决定（{@code FishFleeGoal} 里再叠一点随机偏转），
 * 所以不会像一把尺子一样朝同一个方向平移。</p>
 *
 * <p><b>性能</b>：只在会成群的鱼身上注册；每 10~16 tick 才算一次，而且每条鱼的计算
 * 时刻按实体 id 错开，不会出现同一 tick 几十条鱼一起扫范围。同一次计算最多看
 * {@value #MAX_MATES} 条同伴，目标点换得也不勤（30~60 tick 一段），鱼群才不会抽搐。</p>
 */
public class FishSchoolGoal extends Goal {
    /** 一次最多看几个同伴（看多了也没意义，鱼群本来就这么大）。 */
    private static final int MAX_MATES = 8;
    /** 找同伴的半径（格）。 */
    private static final double MATE_RADIUS = 9.0D;

    private final LiveFishEntity fish;
    private int nextUpdate;
    /** 当前这段目标 / 还保持多久（避免每 10 tick 换一次方向）。 */
    private Vec3 target;
    private int targetTicks;

    public FishSchoolGoal(LiveFishEntity fish) {
        this.fish = fish;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.fish.isInWater() && this.fish.traits().schools() && this.fish.scareTicks() <= 0
                && !this.fish.isLeaping() && !this.fish.isCaptured();
    }

    @Override
    public boolean canContinueToUse() {
        return this.fish.isInWater() && this.fish.scareTicks() <= 0 && !this.fish.isCaptured();
    }

    @Override
    public void start() {
        this.target = null;
        this.targetTicks = 0;
        this.nextUpdate = this.fish.tickCount + this.fish.getRandom().nextInt(10);
    }

    @Override
    public void tick() {
        // 有一段目标就继续游，不每 tick 重算
        if (this.target != null && this.targetTicks > 0) {
            this.targetTicks--;
            if (this.fish.tickCount % 8 == 0) {
                FishAi.moveToWater(this.fish, this.target, speed());
            }
        }
        if (this.fish.tickCount < this.nextUpdate) {
            return;
        }
        this.nextUpdate = this.fish.tickCount + 10 + this.fish.getRandom().nextInt(6);

        List<LiveFishEntity> mates = this.fish.level().getEntitiesOfClass(LiveFishEntity.class,
                this.fish.getBoundingBox().inflate(MATE_RADIUS),
                mate -> mate != this.fish && mate.isAlive()
                        && mate.getFishSpecies() == this.fish.getFishSpecies());

        Vec3 center = this.fish.position();
        Vec3 separate = Vec3.ZERO;
        int count = 1;
        int seen = Math.min(mates.size(), MAX_MATES);
        for (int i = 0; i < seen; i++) {
            LiveFishEntity mate = mates.get(i);
            center = center.add(mate.position());
            count++;
            Vec3 diff = this.fish.position().subtract(mate.position());
            double distance = diff.length();
            if (distance > 0.01D && distance < 1.6D) {
                // 离得太近：推开的力度随距离减小而变大
                separate = separate.add(diff.scale((1.6D - distance) / distance));
            }
            if (mate.isScared() && this.fish.scareTicks() <= 0) {
                // 同伴被吓到了：整群一起跑（方向在 FishFleeGoal 里各算各的）
                this.fish.scare(mate.scareSource(), 70);
                return;
            }
        }
        center = center.scale(1.0D / count);

        if (seen == 0) {
            // 暂时没同伴：按自己的节奏游一段，等别的鱼跟上来
            if (this.target == null || this.targetTicks <= 0) {
                retarget(FishAi.pickSwimTarget(this.fish, 5.0D, 2, this.fish.traits().depth()));
            }
            return;
        }

        double distanceToCenter = this.fish.position().distanceTo(center);
        if (distanceToCenter < 1.4D && separate.lengthSqr() < 0.25D && this.target != null) {
            // 已经站在鱼群中间了：别再往里挤，保持当前这一段
            return;
        }

        // 每条鱼按 id 取一个固定角度错开，鱼群才有队形而不是一个点
        double spread = 0.55D + 0.35D * (this.fish.getId() % 5);
        double angle = (this.fish.getId() % 17) * 2.399D + this.fish.tickCount * 0.01D;
        Vec3 offset = new Vec3(Math.cos(angle) * spread, 0.0D, Math.sin(angle) * spread);
        Vec3 wanted = center.add(separate.scale(1.4D)).add(offset);
        retarget(FishAi.pickSwimTargetTowards(this.fish, wanted));
    }

    private void retarget(Vec3 picked) {
        if (picked == null) {
            // 找不到合适的水点：保持现在这一段，过一会儿再试（不会原地乱转）
            if (this.target == null) {
                this.targetTicks = 0;
            }
            return;
        }
        this.target = picked;
        this.targetTicks = 30 + this.fish.getRandom().nextInt(30);
        FishAi.moveToWater(this.fish, picked, speed());
    }

    private double speed() {
        return this.fish.isAquariumFish() ? 0.6D : 0.9D;
    }
}
