package cn.blockforge.generated.tidebound.entity;

import cn.blockforge.generated.tidebound.entity.ai.FishChaseGoal;
import cn.blockforge.generated.tidebound.entity.ai.FishWanderGoal;
import cn.blockforge.generated.tidebound.entity.ai.PiranhaPackGoal;
import cn.blockforge.generated.tidebound.fish.FishCatchFactory;
import cn.blockforge.generated.tidebound.fish.FishModels;
import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/**
 * 食人鱼：下水摸鱼时最讨厌的东西，会主动咬人。打死能掉一条真鱼。
 */
public class PiranhaEntity extends WaterAnimal {
    /** 受到威胁后的逃离时间（tick）。 */
    private int fleeTicks;
    private Vec3 fleeFrom = Vec3.ZERO;

    public PiranhaEntity(EntityType<? extends PiranhaEntity> type, Level level) {
        super(type, level);
        // r49：和活鱼一样换成「没有寻路也能游」的移动控制器，
        // 否则食人鱼的 Goal 直接下目标时会被原版平滑游动控制器清零速度
        this.moveControl = new cn.blockforge.generated.tidebound.entity.ai.FishMoveControl(this, 14, 18, 30.0F);
        this.lookControl = new net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl(this, 10);
        // 实体类型上填的是兜底尺寸，真正的大小按食人鱼模型来
        refreshDimensions();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 12.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.16D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D)
                .add(Attributes.FOLLOW_RANGE, 16.0D);
    }

    /** 碰撞箱和自己的模型对得上，不然咬人时看起来隔着一格。 */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        FishModels.Model model = FishModels.get(FishSpecies.PIRANHA_FISH);
        return EntityDimensions.scalable(model.hitWidth(), model.hitHeight());
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FishChaseGoal(this, 1.3D));
        this.goalSelector.addGoal(2, new PiranhaPackGoal(this));
        this.goalSelector.addGoal(3, new FishWanderGoal(this, 1.0D, 30));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // r48：不再「无条件围攻玩家」。只有当附近同类够多、玩家在水里、
        // 而且这一下随机通过时才锁定目标 —— 单条食人鱼不会追着人咬。
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10,
                false, false, player -> canHuntPlayer()));
    }

    /** 这一 tick 允不允许把玩家当目标。 */
    private boolean canHuntPlayer() {
        if (!this.isInWater() || this.fleeTicks > 0) {
            return false;
        }
        // 每 20 tick 才判一次概率，避免每 tick 都重新摇
        if (this.tickCount % 20 != 0) {
            return false;
        }
        Player nearest = this.level().getNearestPlayer(this, 12.0D);
        if (nearest == null || !nearest.isInWater()) {
            return false;
        }
        List<PiranhaEntity> pack = this.level().getEntitiesOfClass(PiranhaEntity.class,
                this.getBoundingBox().inflate(8.0D), other -> other != this && other.isAlive());
        if (pack.size() < 2) {
            return false;
        }
        return this.getRandom().nextInt(100) < 30 + pack.size() * 8;
    }

    /** 被吓到：离开来源，并把附近的同类一起带走。 */
    public void scareFrom(Vec3 from, int ticks) {
        this.fleeTicks = Math.max(this.fleeTicks, ticks);
        if (from != null) {
            this.fleeFrom = from;
        }
    }

    public int fleeTicks() {
        return this.fleeTicks;
    }

    public Vec3 fleeSource() {
        return this.fleeFrom;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.fleeTicks > 0) {
            this.fleeTicks--;
        }
    }

    /**
     * 被打了：自己逃，也叫上身边的同伴 —— 玩家看到的是「一群食人鱼瞬间散开」。
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            Vec3 from = source.getEntity() == null ? this.position() : source.getEntity().position();
            this.scareFrom(from, 80);
            if (this.level() instanceof ServerLevel level) {
                List<PiranhaEntity> pack = level.getEntitiesOfClass(PiranhaEntity.class,
                        this.getBoundingBox().inflate(7.0D), other -> other != this && other.isAlive());
                int spread = 0;
                for (PiranhaEntity other : pack) {
                    if (spread++ >= 5) {
                        break;
                    }
                    other.scareFrom(from, 60);
                }
            }
        }
        return hurt;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PUFFER_FISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PUFFER_FISH_DEATH;
    }

    /** 掉一条大鱼：正常的死亡掉落，落在尸体旁边。 */
    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        RandomSource random = level.getRandom();
        var fish = FishCatchFactory.create(FishDrops.randomBigSpecies(random), random, 0, 0.0F);
        FishingMethod method = source.getDirectEntity() instanceof HarpoonEntity
                ? FishingMethod.HARPOON : FishingMethod.HAND;
        FishCatchFactory.enrich(fish, level, this.blockPosition(), method, null);
        this.spawnAtLocation(fish);
    }
}
