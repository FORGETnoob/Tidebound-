package cn.blockforge.generated.tidebound.entity;

import cn.blockforge.generated.tidebound.codex.Codex;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.entity.ai.FishFleeGoal;
import cn.blockforge.generated.tidebound.entity.ai.FishPredatorGoal;
import cn.blockforge.generated.tidebound.entity.ai.FishSchoolGoal;
import cn.blockforge.generated.tidebound.entity.ai.FishSpecialGoal;
import cn.blockforge.generated.tidebound.entity.ai.FishWanderGoal;
import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.fish.FishCatchFactory;
import cn.blockforge.generated.tidebound.fish.FishModels;
import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.aquarium.AquariumManager;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishRarity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import cn.blockforge.generated.tidebound.item.LiveFishBucketItem;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 海里的活鱼。
 *
 * <p>每条活鱼都是<b>一个具体的物种</b>（同步给客户端，渲染时用自己的模型和贴图），
 * 出生时按脚下那片水（水域类型 + 水深 + 昼夜 + 天气）来挑。r48 起它还会：</p>
 *
 * <ul>
 *   <li>按 {@link FishTraits} 长出对应的 AI（群游 / 独居 / 捕食 / 贴底 / 躲藏 / 膨胀……）；</li>
 *   <li>被玩家靠近、快速游动、攻击时受惊逃开，而且会把惊吓传给同群的其他鱼；</li>
 *   <li>记得自己所在区域的生态状态，并参与迁徙；</li>
 *   <li>被装进水族箱以后不再自然消失，行为也收敛到「安安静静展示」。</li>
 * </ul>
 *
 * <p><b>性能</b>：环境采样每 60~80 tick 一次；受惊检查每 20 tick 一次；捕食扫描每 40 tick
 * 一次并且按实体 id 错开；迁徙检查每 100 tick 一次。没有任何「每 tick 扫一片区块」的代码。</p>
 */
public class LiveFishEntity extends WaterAnimal {
    private static final EntityDataAccessor<Integer> DATA_SPECIES =
            SynchedEntityData.defineId(LiveFishEntity.class, EntityDataSerializers.INT);
    /** 河豚膨胀程度 0~1，客户端拿来放大模型。 */
    private static final EntityDataAccessor<Float> DATA_INFLATE =
            SynchedEntityData.defineId(LiveFishEntity.class, EntityDataSerializers.FLOAT);
    private static final String TAG_SPECIES = "FishSpecies";
    private static final String TAG_AQUARIUM = "TankFish";
    private static final String TAG_TANK_HEALTH = "TankHealth";
    private static final String TAG_CAUGHT_WEIGHT = "CaughtWeight";
    private static final String TAG_CAUGHT_VARIANT = "CaughtVariant";
    private static final String TAG_CAUGHT_GRADE = "CaughtGrade";

    /** 缓存的行为配置（物种换了就丢）。 */
    private FishTraits traits;
    /** 缓存的环境快照，60~80 tick 刷新一次。 */
    private WaterEnvironment environment;
    private int envTimer;

    /** 受惊剩余时间 / 惊吓来源 / 传播冷却。 */
    private int scareTicks;
    private Vec3 scareFrom = Vec3.ZERO;
    private int scareCooldown;

    /** 被哪条鱼盯上了（实体 id，-1 表示没有）和这个「盯上」还有效多久。 */
    private int claimedBy = -1;
    private int claimTicks;

    /** 河豚膨胀的客户端平滑值。 */
    private float inflate;

    /** 飞鱼跃出状态。 */
    private boolean leaping;
    private int leapTicks;

    /** 电鳗电击冷却。 */
    private int shockCooldown;

    /** 水族馆里养的鱼：不自然消失，行为收敛。 */
    private boolean aquariumFish;
    private int tankHealth;

    /** 迁徙目标（读到区域迁徙时才有）。 */
    private Vec3 migrationTarget;
    private int migrationTimer;

    /** 被桶装走 / 放进水族箱时携带的个体信息（重量、品级、变种），再打死时会还原。 */
    private float caughtWeight = -1.0F;
    private FishVariant caughtVariant = FishVariant.NORMAL;
    private FishGrade caughtGrade = FishGrade.COMMON;
    /** 水族箱扫描计时。 */
    private int tankTimer;
    /** 已经被装进桶里了（防止同一次右键被两个入口各抓一次）。 */
    private boolean captured;
    /** 客户端动画相位：按当前游速推进，转身/停下来的过渡也靠它。 */
    private float swimPhase;
    private float swimPhasePrev;
    /** 客户端平滑后的「游得多快」，0~1。 */
    private float swimPower;

    public LiveFishEntity(EntityType<? extends LiveFishEntity> type, Level level) {
        super(type, level);
        // r49：换成鱼类专用的移动 / 视角控制器。
        // 原版 SmoothSwimmingMoveControl 只认寻路路径，Goal 直接下目标时会把速度清零，
        // 鱼就「几乎不动」；FishMoveControl 在没有路径时自己算朝向和前进分量。
        this.moveControl = new cn.blockforge.generated.tidebound.entity.ai.FishMoveControl(this, 14, 18, 30.0F);
        this.lookControl = new net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl(this, 10);
        // 物种默认是沙丁鱼，构造完先把碰撞箱换成小鱼的尺寸，
        // 否则客户端收到「和默认值一样」的沙丁鱼时不会触发同步回调，一直用实体类型的默认大盒子
        refreshDimensions();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.12D)
                .add(Attributes.FOLLOW_RANGE, 12.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_SPECIES, FishSpecies.SARDINE.ordinal());
        this.entityData.define(DATA_INFLATE, 0.0F);
    }

    /** 这条鱼是什么物种。 */
    public FishSpecies getFishSpecies() {
        return FishSpecies.values()[Math.floorMod(this.entityData.get(DATA_SPECIES),
                FishSpecies.values().length)];
    }

    public void setFishSpecies(FishSpecies species) {
        FishSpecies previous = getFishSpecies();
        this.entityData.set(DATA_SPECIES, species.ordinal());
        this.traits = null;
        refreshDimensions();
        if (previous != species) {
            rebuildGoals();
        }
    }

    /** 这个物种的生态性格（群游规模、捕食、作息、招牌动作……）。 */
    public FishTraits traits() {
        if (this.traits == null) {
            this.traits = FishTraits.of(getFishSpecies());
        }
        return this.traits;
    }

    /** 最近一次采样的环境；没在水里就是 null。 */
    public WaterEnvironment environment() {
        return this.environment;
    }

    /**
     * 碰撞箱按物种体型走：小虾只有零点几格高，利维坦接近一格。
     *
     * <p>尺寸来自 {@code fish_models.json} 的 hitWidth / hitHeight，和模型对得上，
     * 但比模型略小一圈 —— 免得大鱼看起来还差一点却已经被「蹭」到了。</p>
     */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        FishModels.Model model = FishModels.get(getFishSpecies());
        return EntityDimensions.scalable(model.hitWidth(), model.hitHeight());
    }

    /** 物种同步到客户端之后，碰撞箱也要跟着换一次。 */
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_SPECIES.equals(key)) {
            refreshDimensions();
        }
    }

    /**
     * 离玩家太远就自然消失，和原版鳕鱼、鲑鱼一样。水族箱里养的鱼例外 ——
     * 玩家回基地时它们必须还在。
     */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !this.aquariumFish;
    }

    /**
     * 立体模型比碰撞箱长得多（大鱼最长 2.5 格），剔除盒要跟着放大，
     * 否则鱼游到屏幕边缘时整条会「啪」一下消失。
     */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        FishModels.Model model = FishModels.get(getFishSpecies());
        float extra = model.length() * 0.5F + 0.25F;
        return super.getBoundingBoxForCulling().inflate(extra);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(TAG_SPECIES, getFishSpecies().getId());
        if (this.aquariumFish) {
            tag.putBoolean(TAG_AQUARIUM, true);
            tag.putInt(TAG_TANK_HEALTH, this.tankHealth);
        }
        if (this.caughtWeight > 0.0F) {
            tag.putFloat(TAG_CAUGHT_WEIGHT, this.caughtWeight);
            tag.putInt(TAG_CAUGHT_VARIANT, this.caughtVariant.ordinal());
            tag.putInt(TAG_CAUGHT_GRADE, this.caughtGrade.ordinal());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_SPECIES)) {
            setFishSpecies(FishSpecies.byId(tag.getString(TAG_SPECIES)));
        }
        if (tag.getBoolean(TAG_AQUARIUM)) {
            setAquariumFish(true);
            this.tankHealth = tag.getInt(TAG_TANK_HEALTH);
        }
        if (tag.contains(TAG_CAUGHT_WEIGHT)) {
            this.caughtWeight = tag.getFloat(TAG_CAUGHT_WEIGHT);
            this.caughtVariant = FishVariant.byIndex(tag.getInt(TAG_CAUGHT_VARIANT));
            this.caughtGrade = FishGrade.byIndex(tag.getInt(TAG_CAUGHT_GRADE));
        }
    }

    // ------------------------------------------------------------------
    // 个体信息（被桶装走 / 放进水族箱时用，防止信息丢失）
    // ------------------------------------------------------------------

    public void restoreCatchData(float weight, FishVariant variant, FishGrade grade) {
        if (weight > 0.0F) {
            this.caughtWeight = weight;
        }
        this.caughtVariant = variant == null ? FishVariant.NORMAL : variant;
        this.caughtGrade = grade == null ? FishGrade.COMMON : grade;
    }

    public boolean hasCatchData() {
        return this.caughtWeight > 0.0F;
    }

    public float caughtWeight() {
        return this.caughtWeight;
    }

    public FishVariant caughtVariant() {
        return this.caughtVariant;
    }

    public FishGrade caughtGrade() {
        return this.caughtGrade;
    }

    // ------------------------------------------------------------------
    // 抓进桶里
    // ------------------------------------------------------------------

    /** 已经被装进桶里了（装走之后实体就不再参与任何逻辑）。 */
    public boolean isCaptured() {
        return this.captured;
    }

    public void markCaptured() {
        this.captured = true;
    }

    /**
     * 实体自己的右键入口（r49）。
     *
     * <p>1.20.1 的交互顺序是「实体先回应，物品再补一刀」：{@code Mob.interact} 是 final 的，
     * 它先调 {@link #mobInteract}，只有在实体返回 PASS 时 {@code Player.interactOn}
     * 才会去问物品的 {@code interactLivingEntity}。r48 只写了物品那一侧，鱼自己的入口是空的，
     * 一旦中间哪一环把结果判成「已处理」，物品那边就永远跑不到 —— 玩家看到的就是「右键没反应」。</p>
     *
     * <p>现在两侧都接上，调用的都是 {@link LiveFishBucketItem#captureFish}，
     * 抓到之后 {@code captured} 标记会挡住第二次调用。</p>
     */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(ModItems.LIVE_FISH_BUCKET.get())) {
            return super.mobInteract(player, hand);
        }
        LiveFishBucketItem.CaptureResult result =
                LiveFishBucketItem.captureFish(player, hand, held, this);
        if (result == LiveFishBucketItem.CaptureResult.BUCKET_NOT_EMPTY) {
            if (!player.level().isClientSide) {
                LiveFishBucketItem.message(player, "message.tidebound.bucket_need_empty");
            }
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        if (result == LiveFishBucketItem.CaptureResult.SUCCESS) {
            // 两端都返回「已处理」：客户端会自己播手部动作，服务端不会再走物品那一侧
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    // ------------------------------------------------------------------
    // 客户端动画状态
    // ------------------------------------------------------------------

    /** 当前摆尾相位（渲染用，已按 partialTick 插值）。 */
    public float swimPhase(float partialTick) {
        return Mth.lerp(partialTick, this.swimPhasePrev, this.swimPhase);
    }

    /** 平滑后的游速权重 0~1（渲染用）。 */
    public float swimPower() {
        return this.swimPower;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, SpawnGroupData spawnData, CompoundTag tag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData, tag);
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
            FishSpecies species;
            if (data instanceof SchoolData school && school.schools) {
                // 一群里第一条摇出什么，后面几条就是什么 —— 同种小鱼才叫鱼群
                species = school.species;
            } else {
                species = pickSpawnSpecies(serverLevel);
                data = new SchoolData(species, canSchool(species));
            }
            setFishSpecies(species);
        }
        return data;
    }

    /**
     * 这条鱼会不会成群出现。r48 起直接用 {@link FishTraits} 的表：
     * 沙丁鱼、鲱鱼、虾是大群，鲤鱼、鲑鱼是小群，鲨鱼、鲶鱼独居。
     */
    private static boolean canSchool(FishSpecies species) {
        FishTraits traits = FishTraits.of(species);
        if (!traits.schools()) {
            return false;
        }
        FishRarity rarity = species.getRarity();
        boolean common = rarity == FishRarity.COMMON || rarity == FishRarity.UNCOMMON;
        return common && FishModels.get(species).length() < 1.3F;
    }

    /** 按脚下这片水（水域类型 + 水深 + 昼夜 + 天气 + 捕捞压力）挑一条能在这儿活的鱼。 */
    private FishSpecies pickSpawnSpecies(ServerLevel level) {
        FishSpecies.Ecology zone = FishDrops.zoneAt(level, this.blockPosition());
        RandomSource random = level.getRandom();
        boolean night = !level.isDay();
        int room = FishDrops.waterRoom(level, this.blockPosition(), 32);
        WaterEnvironment env = WaterEnvironment.sample(level, this.blockPosition());
        FishSpecies species = FishDrops.rollForSpawn(random, zone, night, env);
        for (int attempt = 0; attempt < 6; attempt++) {
            int needed = Math.max(1, traitsRoomNeeded(species));
            if (room >= needed) {
                return species;
            }
            species = FishDrops.rollForSpawn(random, zone, night, env);
        }
        // 实在挑不到够小的：换一条小杂鱼，总比卡在方块里强
        return room <= 1 ? FishSpecies.SARDINE : species;
    }

    /** 这条鱼至少需要多高的水柱才不憋屈。 */
    private static int traitsRoomNeeded(FishSpecies species) {
        FishModels.Model model = FishModels.get(species);
        int needed = Math.max(1, (int) Math.ceil(model.hitHeight()));
        if (model.length() >= 1.4F) {
            needed = Math.max(needed, 2);
        }
        return Math.max(needed, FishTraits.of(species).tankMinDepth());
    }

    @Override
    protected void registerGoals() {
        FishTraits traits = traits();
        // 0：被吓到了先跑
        this.goalSelector.addGoal(0, new FishFleeGoal(this));
        // 1：掠食鱼追小鱼
        if (traits.prey().hunts()) {
            this.goalSelector.addGoal(1, new FishPredatorGoal(this));
        }
        // 2：招牌动作（膨胀 / 跃出 / 贴底 / 躲藏 / 漂浮 / 发光）
        if (traits.special() != FishTraits.Special.NONE) {
            this.goalSelector.addGoal(2, new FishSpecialGoal(this));
        }
        // 3：群游
        if (traits.schools()) {
            this.goalSelector.addGoal(3, new FishSchoolGoal(this));
        }
        // 4：兜底游动
        this.goalSelector.addGoal(4, new FishWanderGoal(this));
    }

    /** 物种换掉时重建 AI：沙丁鱼不会带着鲨鱼的捕食 Goal。 */
    private void rebuildGoals() {
        this.goalSelector.removeAllGoals(goal -> true);
        this.targetSelector.removeAllGoals(goal -> true);
        registerGoals();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            // 客户端只要把河豚的鼓胀程度平滑一下，别的都听服务端；
            // r49 再加一条：按真实位移推一个「摆尾相位」，渲染时尾鳍、身体、胸鳍都跟着它动。
            this.inflate = Mth.lerp(0.18F, this.inflate, this.entityData.get(DATA_INFLATE));
            this.swimPhasePrev = this.swimPhase;
            double speed = this.getDeltaMovement().length();
            float target = Mth.clamp((float) speed * 9.0F, 0.0F, 1.0F);
            this.swimPower = Mth.lerp(0.22F, this.swimPower, target);
            // 停着也留一点摆动（鳍还在划水），冲刺时明显加快
            this.swimPhase += 0.14F + 0.66F * this.swimPower;
            return;
        }
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        if (this.shockCooldown > 0) {
            this.shockCooldown--;
        }
        if (this.scareCooldown > 0) {
            this.scareCooldown--;
        }
        if (this.scareTicks > 0) {
            this.scareTicks--;
        }
        if (this.claimTicks > 0) {
            this.claimTicks--;
            if (this.claimTicks == 0) {
                this.claimedBy = -1;
            }
        }
        if (this.leaping) {
            tickLeap(server);
        }
        if (--this.envTimer <= 0) {
            this.envTimer = 60 + this.random.nextInt(20);
            refreshEnvironment(server);
        }
        // 每 20 tick：玩家靠近 / 玩家在水里扑腾 → 受惊
        if (this.tickCount % 20 == 0) {
            checkPlayerDisturbance();
        }
        // 每 20 tick：被掠食者盯上了就赶紧跑
        if (this.claimedBy != -1 && this.tickCount % 20 == 0) {
            scareFromClaim();
        }
        // 每 100 tick：看看这片水有没有正在经过的迁徙鱼群
        if (this.tickCount % 100 == 0) {
            checkMigration(server);
        }
        if (this.migrationTimer > 0) {
            this.migrationTimer--;
            if (this.migrationTarget != null && this.migrationTimer % 10 == 0) {
                this.getMoveControl().setWantedPosition(this.migrationTarget.x, this.migrationTarget.y,
                        this.migrationTarget.z, 1.15D);
            }
        }
        // 水族箱里：不做自然消失，也不往外窜；每 200 tick 重新评一次环境（扫描有缓存）
        if (this.aquariumFish && isInWater()) {
            this.scareTicks = 0;
            if (--this.tankTimer <= 0) {
                this.tankTimer = 200 + this.random.nextInt(60);
                AquariumManager.evaluate(server, this);
            }
        }
    }

    /** 重新采一次环境（60~80 tick 一次，不每 tick 扫方块）。 */
    private void refreshEnvironment(ServerLevel level) {
        if (!this.isInWater()) {
            this.environment = null;
            return;
        }
        this.environment = WaterEnvironment.sample(level, this.blockPosition());
    }

    /** 玩家靠近或者在水里猛游，会把附近的鱼惊到。 */
    private void checkPlayerDisturbance() {
        if (this.aquariumFish) {
            return;
        }
        Player player = this.level().getNearestPlayer(this, 8.0D);
        if (player == null) {
            return;
        }
        double distance = this.distanceTo(player);
        if (distance < 4.0D) {
            scare(player.position(), 70);
        } else if (player.isInWater() && player.getDeltaMovement().lengthSqr() > 0.022D) {
            // 在水里快速移动（游泳、快艇）会把鱼吓散
            scare(player.position(), 45);
        }
    }

    /** 被掠食者盯上：往反方向逃。 */
    private void scareFromClaim() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        var predator = server.getEntity(this.claimedBy);
        if (predator != null) {
            scare(predator.position(), 40);
        } else {
            this.claimedBy = -1;
            this.claimTicks = 0;
        }
    }

    /** 迁徙：目标点来自区域生态状态，只在范围内游，不会游上岸。 */
    private void checkMigration(ServerLevel level) {
        if (this.aquariumFish || !this.traits().schools()) {
            return;
        }
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        long now = level.getGameTime();
        if (!ecology.migrationActive(this.blockPosition(), now)) {
            return;
        }
        FishSpecies migrant = ecology.migrationSpecies(this.blockPosition(), now);
        if (migrant != this.getFishSpecies()) {
            return;
        }
        BlockPos target = ecology.migrationTarget(this.blockPosition(), now);
        if (target == null) {
            return;
        }
        Vec3 aim = new Vec3(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        // 目标可能在上岸；只取这段水域里能到的位置
        Vec3 clamped = cn.blockforge.generated.tidebound.entity.ai.FishAi
                .clampToWater(level, this.position(), aim);
        if (clamped == null) {
            return;
        }
        this.migrationTarget = clamped;
        this.migrationTimer = 60;
    }

    // ------------------------------------------------------------------
    // 受惊
    // ------------------------------------------------------------------

    /** 现在是不是被吓到了。 */
    public boolean isScared() {
        return this.scareTicks > 0;
    }

    public int scareTicks() {
        return this.scareTicks;
    }

    public Vec3 scareSource() {
        return this.scareFrom;
    }

    /**
     * 吓这条鱼一下，并且把惊吓传给附近同种的几条。
     *
     * <p>传播有冷却，而且只传一代（被传到的鱼 30 tick 内不会再往外传），
     * 所以不会出现「一条鱼被吓到 → 整片海洋都在算」。</p>
     */
    public void scare(Vec3 from, int ticks) {
        if (this.aquariumFish) {
            return;
        }
        this.scareTicks = Math.max(this.scareTicks, ticks);
        if (from != null) {
            this.scareFrom = from;
        }
        if (this.scareCooldown > 0) {
            return;
        }
        this.scareCooldown = 30;
        List<LiveFishEntity> mates = this.level().getEntitiesOfClass(LiveFishEntity.class,
                this.getBoundingBox().inflate(6.0D),
                mate -> mate != this && mate.isAlive()
                        && mate.getFishSpecies() == this.getFishSpecies());
        int spread = 0;
        for (LiveFishEntity mate : mates) {
            if (spread++ >= 5) {
                break;
            }
            mate.scare(this.scareFrom, Math.max(30, ticks - 20));
        }
    }

    // ------------------------------------------------------------------
    // 捕食关系
    // ------------------------------------------------------------------

    /** 我能不能吃它：体型明显比自己小，而且在食谱范围内。 */
    public boolean canHunt(LiveFishEntity other) {
        if (other == null || other == this || !this.traits().prey().hunts()) {
            return false;
        }
        if (other.aquariumFish || this.aquariumFish) {
            return false;
        }
        float myLength = FishModels.get(this.getFishSpecies()).length();
        float preyLength = FishModels.get(other.getFishSpecies()).length();
        return preyLength <= this.traits().prey().maxPreyLength() && myLength > preyLength * 1.7F;
    }

    /** 抢占一个猎物：抢不到（已经有别的掠食者）返回 false。 */
    public boolean claimAsPrey(int predatorId, int ticks) {
        if (this.claimTicks > 0 && this.claimedBy != predatorId) {
            return false;
        }
        this.claimedBy = predatorId;
        this.claimTicks = ticks;
        return true;
    }

    /** 放弃猎物。 */
    public void releasePreyClaim(int predatorId) {
        if (this.claimedBy == predatorId) {
            this.claimedBy = -1;
            this.claimTicks = 0;
        }
    }

    /** 附近有没有能吃掉自己的鱼（河豚判断威胁用）。 */
    public boolean hasNearbyPredator(double radius) {
        List<LiveFishEntity> near = this.level().getEntitiesOfClass(LiveFishEntity.class,
                this.getBoundingBox().inflate(radius), other -> other != this && other.canHunt(this));
        return !near.isEmpty();
    }

    /** 离最近的玩家有多远；没有玩家返回一个大数。 */
    public double distanceToNearestPlayer() {
        Player player = this.level().getNearestPlayer(this, 16.0D);
        return player == null ? 999.0D : this.distanceTo(player);
    }

    // ------------------------------------------------------------------
    // 河豚 / 飞鱼 / 贴底 之类的状态
    // ------------------------------------------------------------------

    /** 河豚膨胀程度（客户端渲染放大用）。 */
    public float inflate() {
        return this.inflate;
    }

    public void setInflate(float value) {
        float clamped = Mth.clamp(value, 0.0F, 1.0F);
        float previous = this.entityData.get(DATA_INFLATE);
        if (Math.abs(clamped - previous) > 0.05F) {
            this.entityData.set(DATA_INFLATE, clamped);
        }
        if (clamped > 0.9F && previous < 0.5F) {
            // 玩家正好看见它鼓起来：图鉴里「见过它的招牌动作」+1
            observe();
        }
    }

    /**
     * 玩家在 16 格内看到了这条鱼的招牌动作 → 解锁图鉴里对应的一条行为记录。
     * 只在动作真的发生时才调（膨胀、跃出、放电、捕食），不是每 tick 都查。
     */
    public void observe() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        Player player = server.getNearestPlayer(this, 16.0D);
        if (player instanceof ServerPlayer serverPlayer) {
            Codex.observeBehavior(serverPlayer, getFishSpecies());
        }
    }

    /** 头顶离水面还有几格水；上面立刻就是空气时返回 0，数到 8 格还是水返回 8。 */
    public int surfaceGap() {
        BlockPos origin = this.blockPosition();
        for (int i = 1; i <= 8; i++) {
            if (!this.level().getFluidState(origin.above(i)).is(FluidTags.WATER)) {
                return i - 1;
            }
        }
        return -1;
    }

    public boolean isLeaping() {
        return this.leaping;
    }

    /** 飞鱼窜出水面：给一个向上向前的速度，剩下的交给原版物理。 */
    public void startLeap() {
        if (this.leaping || !this.isInWater()) {
            return;
        }
        this.leaping = true;
        this.leapTicks = 0;
        Vec3 move = this.getDeltaMovement();
        Vec3 dir;
        if (move.lengthSqr() > 0.001D) {
            dir = new Vec3(move.x, 0.0D, move.z).normalize();
        } else {
            dir = Vec3.directionFromRotation(0.0F, this.getYRot());
        }
        this.setDeltaMovement(dir.x * 0.42D, 0.46D, dir.z * 0.42D);
        this.hasImpulse = true;
        observe();
    }

    private void tickLeap(ServerLevel level) {
        this.leapTicks++;
        if (this.isInWater()) {
            // 落回水里：结束滑翔
            this.leaping = false;
            level.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 0.1D, this.getZ(),
                    6, 0.2D, 0.08D, 0.2D, 0.04D);
            return;
        }
        if (this.leapTicks % 4 == 0) {
            level.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY(), this.getZ(),
                    1, 0.1D, 0.02D, 0.1D, 0.01D);
        }
        if (this.leapTicks > 60) {
            this.leaping = false;
            recoverToWater(level);
        }
    }

    /** 万一落在岸上，送回最近的水里，别让它在地上扑腾到死。 */
    private void recoverToWater(ServerLevel level) {
        BlockPos origin = this.blockPosition();
        for (int radius = 1; radius <= 5; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos candidate = origin.offset(dx, 1, dz);
                    if (level.getFluidState(candidate).is(FluidTags.WATER)
                            && level.getFluidState(candidate.above()).is(FluidTags.WATER)) {
                        this.moveTo(candidate.getX() + 0.5D, candidate.getY() + 0.2D,
                                candidate.getZ() + 0.5D, this.getYRot(), this.getXRot());
                        this.setDeltaMovement(Vec3.ZERO);
                        return;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 水族馆
    // ------------------------------------------------------------------

    public boolean isAquariumFish() {
        return this.aquariumFish;
    }

    /** 放进水族箱：不再自然消失；环境状态由 {@code AquariumManager} 定期写进来。 */
    public void setAquariumFish(boolean aquariumFish) {
        this.aquariumFish = aquariumFish;
        if (aquariumFish) {
            setPersistenceRequired();
            this.scareTicks = 0;
        }
    }

    /** 水族箱健康等级 0=好 1=一般 2=不适 3=糟糕。 */
    public int tankHealth() {
        return this.tankHealth;
    }

    public void setTankHealth(int health) {
        this.tankHealth = Mth.clamp(health, 0, 3);
    }

    // ------------------------------------------------------------------
    // 声音 / 死亡 / 掉落
    // ------------------------------------------------------------------

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.COD_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.COD_DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        RandomSource random = level.getRandom();
        FishSpecies species = getFishSpecies();
        // 被桶装过 / 放进过水族箱的鱼：掉落还原成它本来的体重和品级，不会变成另一条随机鱼
        var fish = hasCatchData()
                ? FishCatchFactory.toStack(new FishCatchData(species, this.caughtWeight,
                        FishCatchData.lengthFor(species, this.caughtWeight), this.caughtGrade,
                        this.caughtVariant, 0L, "", FishCatchData.UNKNOWN_DEPTH,
                        FishCatchData.NO_BAIT, FishingMethod.HAND, ""))
                : FishCatchFactory.create(species, random, 0, 0.0F);
        // 鱼叉枪打出的是鱼叉实体，戳死的就是「鱼叉捕获」，徒手 / 剑就是「活鱼」
        FishingMethod method = source.getDirectEntity() instanceof HarpoonEntity
                ? FishingMethod.HARPOON : FishingMethod.HAND;
        FishCatchFactory.enrich(fish, level, this.blockPosition(), method, null);
        this.spawnAtLocation(fish);
        // 打死一条鱼也算这片水被捞了一次
        AquaticEcologyManager.onHarvest(level, this.blockPosition());
        if (source.getEntity() instanceof ServerPlayer player) {
            // 击杀也算「见过」：图鉴在首次击杀后会写出它喜欢用的饵
            Codex.recordKill(player, species);
        }
    }

    /**
     * 电鳗的反击：被打的时候放电，电到身边一圈（建筑里的玩家也会被电到），
     * 有 6 秒冷却，所以不会持续掉血。
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (!hurt || this.level().isClientSide || this.shockCooldown > 0) {
            return hurt;
        }
        if (this.traits().special() != FishTraits.Special.ELECTRIC) {
            return hurt;
        }
        this.shockCooldown = 120;
        observe();
        if (!(this.level() instanceof ServerLevel level)) {
            return hurt;
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.3D, this.getZ(),
                18, 0.6D, 0.4D, 0.6D, 0.12D);
        level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.NEUTRAL, 0.8F, 0.7F);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(3.5D),
                entity -> entity != this && entity.isAlive() && !(entity instanceof LiveFishEntity));
        for (LivingEntity victim : victims) {
            victim.hurt(level.damageSources().magic(), 4.0F);
            Vec3 push = victim.position().subtract(this.position()).normalize().scale(0.45D);
            victim.push(push.x, 0.25D, push.z);
        }
        return hurt;
    }

    /** 一次生成的一群鱼：第一条挑好物种，同群的其余几条跟它一样（仅限会成群的小鱼）。 */
    private static final class SchoolData implements SpawnGroupData {
        private final FishSpecies species;
        private final boolean schools;

        private SchoolData(FishSpecies species, boolean schools) {
            this.species = species;
            this.schools = schools;
        }
    }
}
