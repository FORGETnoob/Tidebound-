package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.ecology.TimePhase;
import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.ecology.WeatherKind;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.fish.FishModels;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.RodTier;
import cn.blockforge.generated.tidebound.item.ShipwreckLogItem;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * 世界事件的统一入口（r48）：
 * 漂流瓶、巨物挑战、鱼群迁徙、声呐异常回声。
 *
 * <p><b>为什么要有一个总管理器</b>：这四个事件彼此不能各跑各的。它们共用同一套
 * 「这片区域刚才是不是刚出过事」的冷却记录（存在 {@link AquaticEcologyManager} 里，
 * 跟着存档走），所以不会出现「同一段河连续钓出三个漂流瓶」或者「迁徙鱼群刚走又回来」。</p>
 *
 * <p><b>稀有度</b>：每个事件的冷却都很长（漂流瓶 10 分钟、巨物 20 分钟、迁徙 30 分钟），
 * 而且都挂在实际水域上，不是挂在玩家身上 —— 换一片水才可能再碰到。
 * 反复抛竿收竿不会加速触发，因为冷却按「区域」记，不按「这一竿」记。</p>
 *
 * <p><b>不绕开钓鱼系统</b>：漂流瓶是「钓上鱼之后的额外发现」，巨物也是正常的
 * 钓鱼对抗，只是数值更凶、时间更长。两者都走原来的奖励 / 收杆流程。</p>
 */
public final class FishingWorldEventManager {
    /** 漂流瓶：同一片水 10 分钟内最多一次。 */
    public static final long BOTTLE_COOLDOWN = 12000L;
    /** 巨物挑战：同一片水 20 分钟。 */
    public static final long GIANT_COOLDOWN = 24000L;
    /** 迁徙：同一片水 30 分钟。 */
    public static final long MIGRATION_COOLDOWN = 36000L;
    /** 迁徙事件本身的持续时间。 */
    private static final long MIGRATION_DURATION = 3600L;
    /** 一次迁徙最多放出多少条鱼（防止无限生成）。 */
    private static final int MIGRATION_BUDGET = 14;

    private FishingWorldEventManager() {
    }

    // ------------------------------------------------------------------
    // 每 200 tick：检查迁徙
    // ------------------------------------------------------------------

    /** 每 200 tick 由 {@code FishingEvents} 调一次。 */
    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        RandomSource random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            // 只在玩家真的在水里时考虑：迁徙是「你正好在海里/河边」才看得到的事件
            if (!player.isInWater() || !player.isAlive()) {
                continue;
            }
            if (random.nextInt(4) != 0) {
                continue;
            }
            BlockPos pos = player.blockPosition();
            WaterEnvironment env = WaterEnvironment.sample(level, pos);
            if (env.zone() == FishSpecies.Ecology.DEEP) {
                // 深海自己有一套节奏，不做表层迁徙
                continue;
            }
            AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
            if (!ecology.eventReady(pos, AquaticEcologyManager.RegionEvent.MIGRATION, now)) {
                continue;
            }
            FishSpecies migrant = pickMigrant(env.zone(), random);
            if (migrant == null) {
                continue;
            }
            BlockPos target = findWaterTarget(level, pos, 80 + random.nextInt(70), env.zone());
            if (target == null) {
                continue;
            }
            ecology.startMigration(level, pos, migrant, target, MIGRATION_DURATION, MIGRATION_BUDGET);
            ecology.markEvent(level, pos, AquaticEcologyManager.RegionEvent.MIGRATION, MIGRATION_COOLDOWN);
            spawnMigrantWave(level, pos, migrant, 4 + random.nextInt(4));
            announceMigration(player, migrant, target);
        }
    }

    /** 手动触发一次迁徙（调试命令用；正常玩法走 {@link #tick}）。 */
    public static boolean startMigrationAt(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.getFluidState(pos).is(FluidTags.WATER)) {
            return false;
        }
        WaterEnvironment env = WaterEnvironment.sample(level, pos);
        FishSpecies migrant = pickMigrant(env.zone(), level.getRandom());
        if (migrant == null) {
            return false;
        }
        BlockPos target = findWaterTarget(level, pos, 100, env.zone());
        if (target == null) {
            return false;
        }
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        ecology.startMigration(level, pos, migrant, target, MIGRATION_DURATION, MIGRATION_BUDGET);
        ecology.markEvent(level, pos, AquaticEcologyManager.RegionEvent.MIGRATION, MIGRATION_COOLDOWN);
        spawnMigrantWave(level, pos, migrant, 6);
        return true;
    }

    /** 这类水里谁适合迁徙：只挑会成群、体型不大的常见鱼。 */
    private static FishSpecies pickMigrant(FishSpecies.Ecology zone, RandomSource random) {
        List<FishSpecies> candidates = new ArrayList<>();
        for (FishSpecies species : FishSpecies.values()) {
            if (species.getEcology() != zone) {
                continue;
            }
            FishTraits traits = FishTraits.of(species);
            if (!traits.schools() || traits.prey() == FishTraits.Prey.ANY) {
                continue;
            }
            if (FishModels.get(species).length() > 1.1F) {
                continue;
            }
            candidates.add(species);
        }
        if (candidates.isEmpty()) {
            return zone == FishSpecies.Ecology.FRESHWATER ? FishSpecies.CARP : FishSpecies.SARDINE;
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    private static void announceMigration(ServerPlayer player, FishSpecies species, BlockPos target) {
        Component name = cn.blockforge.generated.tidebound.fish.FishText.itemColored(species);
        player.displayClientMessage(Component.translatable("event.tidebound.migration",
                name, directionText(player.blockPosition(), target), blocksAway(player.blockPosition(), target))
                .withStyle(ChatFormatting.AQUA), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.DOLPHIN_AMBIENT,
                SoundSource.NEUTRAL, 0.7F, 1.1F);
    }

    // ------------------------------------------------------------------
    // 迁徙期间的钓鱼加成
    // ------------------------------------------------------------------

    /**
     * 迁徙期间，这条鱼出现的概率提高：如果摇到的不是迁徙鱼种，有 35% 的机会换成它。
     * 只在水域对得上的时候换。
     */
    public static FishSpecies applyMigration(ServerLevel level, BlockPos pos, FishSpecies rolled) {
        if (rolled == null) {
            return null;
        }
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        long now = level.getGameTime();
        FishSpecies migrant = ecology.migrationSpecies(pos, now);
        if (migrant == null || migrant.getEcology() != rolled.getEcology()) {
            return rolled;
        }
        return level.getRandom().nextFloat() < 0.35F ? migrant : rolled;
    }

    /** 现在这一格有没有迁徙鱼群经过（给命令 / HUD 用）。 */
    public static boolean migrationHere(ServerLevel level, BlockPos pos) {
        return AquaticEcologyManager.get(level).migrationActive(pos, level.getGameTime());
    }

    // ------------------------------------------------------------------
    // 漂流瓶
    // ------------------------------------------------------------------

    /**
     * 钓上一条鱼之后额外检查一次漂流瓶。
     *
     * <p>它<b>不替代</b>这一竿的鱼，只是在原来的奖励之后多给一件东西，
     * 所以不会破坏原有的钓鱼流程。</p>
     */
    public static void onCatch(ServerPlayer player, ServerLevel level, BlockPos pos,
                               WaterEnvironment env) {
        if (player == null || level == null || pos == null) {
            return;
        }
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        long now = level.getGameTime();
        if (!ecology.eventReady(pos, AquaticEcologyManager.RegionEvent.BOTTLE, now)) {
            return;
        }
        RandomSource random = level.getRandom();
        float chance = 0.035F;
        if (env != null) {
            if (env.weather() == WeatherKind.RAIN) {
                chance += 0.02F;
            }
            if (env.zone() == FishSpecies.Ecology.COAST
                    || env.zone() == FishSpecies.Ecology.FRESHWATER) {
                chance += 0.015F;
            }
            // 没被捞过的地方更容易漂着旧东西
            chance *= 1.0F - env.pressure() / 300.0F;
        }
        if (random.nextFloat() >= chance) {
            return;
        }
        ecology.markEvent(level, pos, AquaticEcologyManager.RegionEvent.BOTTLE, BOTTLE_COOLDOWN);
        ItemStack loot = rollBottle(random, level, player, pos);
        FishingRewardManager.deliverJunk(player, List.of(loot));
        player.displayClientMessage(Component.translatable("event.tidebound.bottle")
                .withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL,
                SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    /** 瓶子里装什么：多数是线索，少数是能用的小东西。 */
    private static ItemStack rollBottle(RandomSource random, ServerLevel level, ServerPlayer player,
                                        BlockPos pos) {
        int roll = random.nextInt(100);
        if (roll < 58) {
            return ShipwreckLogItem.create(random, level, player, pos);
        }
        if (roll < 72) {
            return new ItemStack(Items.MAP);
        }
        if (roll < 82) {
            return new ItemStack(Items.COMPASS);
        }
        if (roll < 92) {
            return new ItemStack(ModItems.PEARL.get(), 1 + random.nextInt(2));
        }
        return new ItemStack(ModItems.SHELL.get(), 1 + random.nextInt(3));
    }

    // ------------------------------------------------------------------
    // 巨物挑战
    // ------------------------------------------------------------------

    /** 哪些鱼能成为「巨物」。都是现有的大型 / 稀有鱼种，不新增生物。 */
    public static boolean giantCandidate(FishSpecies species) {
        return switch (species) {
            case LEVIATHAN, GIANT_CARP, OARFISH, GOBLIN_SHARK, ANCIENT_FISH, HAMMERHEAD, SWORDFISH -> true;
            default -> false;
        };
    }

    /**
     * 提竿那一刻决定这一场是不是巨物挑战。
     *
     * <p>条件：至少强化鱼竿、水深 10 格以上、鱼本身是巨物候选、这片水域 20 分钟内没出过，
     * 然后才摇概率。所以巨物是「碰上一回记很久」的事，不是随便抛两竿就来的。</p>
     */
    public static boolean tryStartGiant(ServerPlayer player, ServerLevel level, BlockPos pos,
                                        FishSpecies species, WaterEnvironment env, RodTier rod) {
        if (player == null || level == null || species == null || rod == null) {
            return false;
        }
        if (rod.ordinal() < RodTier.REINFORCED.ordinal() || !giantCandidate(species)) {
            return false;
        }
        if (env == null || env.depth() < 10) {
            return false;
        }
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        long now = level.getGameTime();
        if (!ecology.eventReady(pos, AquaticEcologyManager.RegionEvent.GIANT, now)) {
            return false;
        }
        RandomSource random = level.getRandom();
        float chance = 0.30F + rod.getLuck() * 0.35F;
        if (env.weather() == WeatherKind.STORM) {
            chance += 0.12F;
        }
        if (env.time() == TimePhase.NIGHT) {
            chance += 0.06F;
        }
        if (random.nextFloat() >= chance) {
            return false;
        }
        ecology.markEvent(level, pos, AquaticEcologyManager.RegionEvent.GIANT, GIANT_COOLDOWN);
        return true;
    }

    /** 巨物拖上来之后的特殊记录（聊天栏 + 全服可听的一段音效）。 */
    public static void giantCaught(ServerPlayer player, FishSpecies species, float weight) {
        if (player == null || species == null) {
            return;
        }
        player.displayClientMessage(Component.translatable("event.tidebound.giant_caught",
                        cn.blockforge.generated.tidebound.fish.FishText.itemColored(species),
                        String.format(java.util.Locale.ROOT, "%.2f", weight))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP,
                SoundSource.PLAYERS, 0.8F, 0.7F);
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 24,
                    0.6D, 0.6D, 0.6D, 0.15D);
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static void spawnMigrantWave(ServerLevel level, BlockPos origin, FishSpecies species,
                                         int count) {
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        long now = level.getGameTime();
        for (int i = 0; i < count; i++) {
            if (!ecology.spendMigrationBudget(origin, now)) {
                return;
            }
            BlockPos spawn = findWaterNear(level, origin, 8 + level.getRandom().nextInt(12));
            if (spawn == null) {
                continue;
            }
            LiveFishEntity fish = ModEntities.LIVE_FISH.get().create(level);
            if (fish == null) {
                return;
            }
            fish.moveTo(spawn.getX() + 0.5D, spawn.getY() + 0.3D, spawn.getZ() + 0.5D,
                    level.getRandom().nextFloat() * 360.0F, 0.0F);
            // 先定物种再入世界：不能再走 finalizeSpawn，它会重新摇鱼种，把迁徙鱼群摇成别的鱼
            fish.setFishSpecies(species);
            level.addFreshEntity(fish);
        }
    }

    /** 在附近找一个至少有 2 格水柱的位置。 */
    private static BlockPos findWaterNear(ServerLevel level, BlockPos origin, int radius) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < 24; attempt++) {
            int dx = level.getRandom().nextInt(radius * 2 + 1) - radius;
            int dy = level.getRandom().nextInt(7) - 3;
            int dz = level.getRandom().nextInt(radius * 2 + 1) - radius;
            cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
            if (level.getFluidState(cursor).is(FluidTags.WATER)
                    && level.getFluidState(cursor.above()).is(FluidTags.WATER)) {
                return cursor.immutable();
            }
        }
        return null;
    }

    /** 沿一个大致方向找一片能当迁徙目标的水面。 */
    private static BlockPos findWaterTarget(ServerLevel level, BlockPos origin, int distance,
                                            FishSpecies.Ecology zone) {
        RandomSource random = level.getRandom();
        double angle = random.nextDouble() * Math.PI * 2.0D;
        int dx = Mth.floor(Math.cos(angle) * distance);
        int dz = Mth.floor(Math.sin(angle) * distance);
        BlockPos center = origin.offset(dx, 0, dz);
        for (int attempt = 0; attempt < 12; attempt++) {
            int x = center.getX() + random.nextInt(33) - 16;
            int z = center.getZ() + random.nextInt(33) - 16;
            // 只找已经加载的区块：getHeight 对没加载的区块会触发世界生成，
            // 而迁徙目标最远 140 格，不能为了一个目标点去生成一片新地形
            if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 3;
            for (int probe = 0; probe < 8; probe++) {
                BlockPos candidate = new BlockPos(x, y - probe, z);
                if (level.getFluidState(candidate).is(FluidTags.WATER)
                        && FishDrops.zoneAt(level, candidate) == zone) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /** 八个方向的后缀，和 {@link #directionIndex} 一一对应。 */
    public static final String[] DIRECTION_KEYS = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};

    /** 从 a 看向 b 是第几个方向（0 = 北，顺时针）。 */
    public static int directionIndex(BlockPos from, BlockPos to) {
        if (from == null || to == null) {
            return 0;
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        // Minecraft 的 -Z 是北
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        int index = Mth.floor(((angle + 22.5D) % 360.0D + 360.0D) % 360.0D / 45.0D);
        return index % 8;
    }

    /** 方向名（北 / 东北 / …）。 */
    public static Component directionText(BlockPos from, BlockPos to) {
        if (from == null || to == null) {
            return Component.translatable("dir.tidebound.unknown");
        }
        return Component.translatable("dir.tidebound." + DIRECTION_KEYS[directionIndex(from, to)]);
    }

    /** 大致多少格（取整到 10 格）。 */
    public static int blocksAway(BlockPos from, BlockPos to) {
        if (from == null || to == null) {
            return 0;
        }
        double distance = Math.sqrt(from.distSqr(to));
        return Math.max(10, Mth.floor(distance / 10.0D) * 10);
    }
}
