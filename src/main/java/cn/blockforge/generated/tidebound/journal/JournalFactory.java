package cn.blockforge.generated.tidebound.journal;

import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.Structure;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 漂流瓶里的线索是怎么造出来的（r49 重写）。
 *
 * <h2>r48 的问题</h2>
 * <p>沉船 / 遗迹线索的方向和距离是<b>随机摇</b>的：摇一个角度、摇一个距离，写进 NBT 就算数。
 * 玩家按着方向开过去，那里大概率什么都没有。r49 改成真的去问世界要坐标。</p>
 *
 * <h2>怎么问</h2>
 * <ul>
 *   <li>{@link ServerLevel#findNearestMapStructure}：和原版藏宝图、宝藏地图用的是同一套
 *       结构查询，按 {@code StructureTags.SHIPWRECK} / {@code StructureTags.OCEAN_RUIN} 找，
 *       半径 {@value #SEARCH_RADIUS} 区块（约 640 格）；</li>
 *   <li><b>限流</b>：同一个维度每 {@value #WINDOW} tick 最多查 {@value #MAX_SEARCHES} 次，
 *       超了就这封日记改用别的线索 —— 不会因为连开几个漂流瓶把服务器卡住；</li>
 *   <li><b>缓存</b>：查到的结构位置按维度缓存 {@value #CACHE_TICKS} tick，附近再捞到漂流瓶
 *       直接复用，不重复查询；</li>
 *   <li><b>找不到就换</b>：真找不到真实结构时，这封日记变成生态 / 故事线索，
 *       <b>绝不</b>指向一处不存在的东西。</li>
 * </ul>
 *
 * <p>鱼群线索只指向<b>正在发生的</b>迁徙（{@link AquaticEcologyManager#migrationActive}），
 * 没有迁徙就换成生态线索；生态线索的每个字都来自 {@link FishSpecies} 和
 * {@code FishTraits} 的真实数据。</p>
 */
public final class JournalFactory {
    /** 结构搜索半径（区块）。40 区块 ≈ 640 格，正常开船一会儿就到。 */
    private static final int SEARCH_RADIUS = 40;
    /** 结构查询结果的缓存时间（tick）和「多远以内可以复用」。 */
    private static final long CACHE_TICKS = 2400L;
    private static final int CACHE_RADIUS = 2400;
    /** 限流窗口和窗口内允许的查询次数。 */
    private static final long WINDOW = 100L;
    private static final int MAX_SEARCHES = 2;

    private record Finding(BlockPos pos, long expiresAt, int originX, int originZ) {
    }

    private static final Map<String, Finding> CACHE = new HashMap<>();
    private static final Map<ResourceKey<Level>, long[]> BUDGET = new HashMap<>();

    private JournalFactory() {
    }

    // ------------------------------------------------------------------
    // 造一封日记
    // ------------------------------------------------------------------

    /**
     * 造一份漂流瓶里的日志。
     *
     * @param level  漂出瓶子的维度
     * @param player 捞到它的玩家（转成物品直接塞给他，不需要玩家参数也能算，但留着方便以后加记录）
     * @param pos    瓶子出水的位置，结构从这里开始找
     */
    public static ItemStack create(ServerLevel level, ServerPlayer player, BlockPos pos) {
        var random = level.getRandom();
        long now = level.getGameTime();
        int roll = random.nextInt(100);

        JournalClue clue;
        if (roll < 30) {
            clue = shipwreckClue(level, pos, now);
        } else if (roll < 48) {
            clue = ruinsClue(level, pos, now);
        } else if (roll < 68) {
            clue = schoolClue(level, pos, now);
        } else if (roll < 86) {
            clue = ecologyClue(level, pos, now);
        } else {
            clue = JournalClue.story(random.nextInt(JournalClue.STORY_COUNT), now);
        }
        // 任何一种「没有真实目标」的情况都退到生态线索：它一定成立
        if (clue == null) {
            clue = ecologyClue(level, pos, now);
        }
        if (clue == null) {
            clue = JournalClue.story(random.nextInt(JournalClue.STORY_COUNT), now);
        }

        ItemStack stack = new ItemStack(ModItems.SHIPWRECK_LOG.get());
        CompoundTag tag = stack.getOrCreateTag();
        clue.writeTo(tag);
        return stack;
    }

    // ------------------------------------------------------------------
    // 沉船 / 海底遗迹：去问世界
    // ------------------------------------------------------------------

    @Nullable
    private static JournalClue shipwreckClue(ServerLevel level, BlockPos pos, long now) {
        BlockPos found = findStructure(level, StructureTags.SHIPWRECK, pos, now);
        if (found == null) {
            return null;
        }
        return JournalClue.shipwreck(found, dimensionOf(level), now);
    }

    @Nullable
    private static JournalClue ruinsClue(ServerLevel level, BlockPos pos, long now) {
        BlockPos found = findStructure(level, StructureTags.OCEAN_RUIN, pos, now);
        if (found == null) {
            return null;
        }
        return JournalClue.ruins(found, dimensionOf(level), isWarmRuins(level, found), now);
    }

    /**
     * 这处海底遗迹是暖水型还是冷水型。
     *
     * <p>先直接问结构系统「这个坐标上是什么结构」，拿到 {@code ocean_ruin_warm} /
     * {@code ocean_ruin_cold} 这个真正的注册名就按它算；查询失败（坐标刚好落在结构边缘的
     * 空格子上）再退回按目标点所在海域判断 —— 暖水遗迹本来就只会生成在暖海里。</p>
     */
    private static boolean isWarmRuins(ServerLevel level, BlockPos pos) {
        try {
            var start = level.structureManager().getStructureWithPieceAt(pos, StructureTags.OCEAN_RUIN);
            if (start != null && start.isValid()) {
                var key = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                        .getKey(start.getStructure());
                if (key != null) {
                    return key.getPath().contains("warm");
                }
            }
        } catch (RuntimeException ignored) {
            // 结构还没生成完之类的意外：别让一封日记把服务器搞崩，退回海域判断
        }
        return level.getBiome(pos).is(Biomes.WARM_OCEAN)
                || level.getBiome(pos).is(Biomes.LUKEWARM_OCEAN)
                || level.getBiome(pos).is(Biomes.DEEP_LUKEWARM_OCEAN);
    }

    /**
     * 找最近的一处真实结构。
     *
     * <p>带缓存和限流：重复的查询直接吃缓存，密集触发时干脆不查（返回 null 让调用方
     * 换一种线索）。返回的一定是原版结构系统给出的坐标，不是算出来的。</p>
     */
    @Nullable
    public static BlockPos findStructure(ServerLevel level, TagKey<Structure> tag, BlockPos origin,
                                         long now) {
        String dimension = dimensionOf(level);
        String cacheKey = dimension + '|' + tag.location();
        Finding cached = CACHE.get(cacheKey);
        if (cached != null && cached.expiresAt > now
                && Math.abs(cached.pos.getX() - origin.getX()) < CACHE_RADIUS
                && Math.abs(cached.pos.getZ() - origin.getZ()) < CACHE_RADIUS) {
            return cached.pos;
        }
        if (!consumeBudget(level, now)) {
            return null;
        }
        BlockPos found = level.findNearestMapStructure(tag, origin, SEARCH_RADIUS, false);
        if (found != null) {
            CACHE.put(cacheKey, new Finding(found, now + CACHE_TICKS, origin.getX(), origin.getZ()));
        }
        return found;
    }

    /** 限流：每 {@value #WINDOW} tick 每维度最多 {@value #MAX_SEARCHES} 次查询。 */
    private static boolean consumeBudget(ServerLevel level, long now) {
        ResourceKey<Level> key = level.dimension();
        long[] window = BUDGET.get(key);
        if (window == null) {
            window = new long[]{now, 0L};
            BUDGET.put(key, window);
        }
        if (now - window[0] >= WINDOW) {
            window[0] = now;
            window[1] = 0L;
        }
        if (window[1] >= MAX_SEARCHES) {
            return false;
        }
        window[1]++;
        return true;
    }

    // ------------------------------------------------------------------
    // 鱼群：只指向正在发生的迁徙
    // ------------------------------------------------------------------

    @Nullable
    private static JournalClue schoolClue(ServerLevel level, BlockPos pos, long now) {
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        if (!ecology.migrationActive(pos, now)) {
            return null;
        }
        FishSpecies migrant = ecology.migrationSpecies(pos, now);
        BlockPos target = ecology.migrationTarget(pos, now);
        if (migrant == null || target == null) {
            return null;
        }
        return JournalClue.school(target, dimensionOf(level), migrant, now);
    }

    // ------------------------------------------------------------------
    // 生态记录：从真实数据里读
    // ------------------------------------------------------------------

    /**
     * 一条鱼类研究记录。
     *
     * <p>先按这片水的水域类型挑一种鱼，再让客户端按这个鱼种自己的
     * {@code FishTraits} 和水层数据把「什么时候、什么天气、多深、怎么找」写出来 ——
     * 所以这条记录永远不会自相矛盾（不会出现「深海鱼推荐在浅滩找」）。</p>
     */
    @Nullable
    private static JournalClue ecologyClue(ServerLevel level, BlockPos pos, long now) {
        FishSpecies.Ecology zone = FishDrops.zoneAt(level, pos);
        List<FishSpecies> pool = new ArrayList<>();
        for (FishSpecies species : FishSpecies.values()) {
            if (species.getEcology() == zone) {
                pool.add(species);
            }
        }
        if (pool.isEmpty()) {
            for (FishSpecies species : FishSpecies.values()) {
                pool.add(species);
            }
        }
        if (pool.isEmpty()) {
            return null;
        }
        FishSpecies picked = pool.get(level.getRandom().nextInt(pool.size()));
        return JournalClue.ecology(picked, now);
    }

    private static String dimensionOf(ServerLevel level) {
        return level.dimension().location().toString();
    }

    /** 给命令 / 调试用：把某个 tag 的最近结构找出来。 */
    @Nullable
    public static BlockPos debugFind(ServerLevel level, String tagId, BlockPos origin) {
        TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE,
                new net.minecraft.resources.ResourceLocation(tagId));
        return findStructure(level, tag, origin, level.getGameTime());
    }
}
