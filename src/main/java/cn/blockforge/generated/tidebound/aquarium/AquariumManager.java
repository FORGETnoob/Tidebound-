package cn.blockforge.generated.tidebound.aquarium;

import cn.blockforge.generated.tidebound.ecology.FishTraits;
import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 水族箱识别与环境判定（r48）。
 *
 * <p>玩家<b>不需要专用方块</b>：玻璃、水、海草、石头，随便怎么搭都行。这里做的事是
 * 「看一眼这摊水像不像一个能养鱼的箱子」：</p>
 *
 * <ul>
 *   <li>从鱼所在的那格水开始做一次局部洪水填充（最多 {@value #MAX_VOLUME} 格，不超过
 *       半径 {@value #SCAN_RADIUS}）—— 所以它永远不会扫整个世界；</li>
 *   <li>水里有没有和天空连通的开口 → 有就是「大片自然水域」，不是水族箱；</li>
 *   <li>水体有多大、有多深、是淡水还是海水、附近有没有海草/海带。</li>
 * </ul>
 *
 * <p>判定结果用来给鱼一个健康等级。⚠️ <b>健康等级不会让鱼死</b>：环境糟糕时鱼只是
 * 游得慢、偶尔冒泡、看起来不舒服。玩家离线一段时间回来，不会发现一缸鱼全没了。</p>
 *
 * <p>扫描结果按 16×16×16 的小节缓存 {@value #CACHE_TICKS} tick，同一个水族箱里的几条鱼
 * 共用一次扫描，不会每条鱼各扫一遍。</p>
 */
public final class AquariumManager {
    /** 一次洪水填充最多看多少格水。超过这个数就当自然水域，不再算水族箱。 */
    public static final int MAX_VOLUME = 1024;
    /** 扫描的水平半径（格）。 */
    private static final int SCAN_RADIUS = 20;
    /** 垂直扫描范围。 */
    private static final int SCAN_HEIGHT = 12;
    /** 缓存多少 tick 失效。 */
    private static final int CACHE_TICKS = 100;
    /** 缓存最多存多少个小节。 */
    private static final int MAX_CACHE = 128;

    /** 健康等级。 */
    public enum Health {
        HEALTHY("healthy"),
        STRESSED("stressed"),
        UNCOMFORTABLE("uncomfortable"),
        CRITICAL("critical");

        private final String id;

        Health(String id) {
            this.id = id;
        }

        public String getId() {
            return this.id;
        }

        public String getTranslationKey() {
            return "aquarium.tidebound.health." + this.id;
        }

        public int index() {
            return ordinal();
        }

        public static Health byIndex(int index) {
            return values()[Math.floorMod(index, values().length)];
        }
    }

    /** 一次扫描的结果。 */
    public record Scan(boolean tank, int volume, int depth, WaterEnvironment.WaterKind water,
                       int plants, int sameSpecies, int otherSpecies, Health health, String reason) {
        /** 能不能当水族箱养鱼。 */
        public boolean valid() {
            return this.tank;
        }
    }

    private record Cached(Scan scan, long expiresAt) {
    }

    private static final Map<Long, Cached> CACHE = new HashMap<>();

    private AquariumManager() {
    }

    /**
     * 扫一遍这格水所在的水体。
     *
     * @param start 必须是水里的一格
     */
    public static Scan scan(ServerLevel level, BlockPos start) {
        if (!level.getFluidState(start).is(FluidTags.WATER)) {
            return new Scan(false, 0, 0, WaterEnvironment.WaterKind.FRESH, 0, 0, 0,
                    Health.CRITICAL, "not_water");
        }
        // 缓存键里混进维度：否则主世界和海里的同一个坐标会共用一份扫描结果
        long key = SectionPos.asLong(start.getX() >> 4, start.getY() >> 4, start.getZ() >> 4)
                ^ (level.dimension().location().hashCode() * 31L);
        long now = level.getGameTime();
        Cached cached = CACHE.get(key);
        if (cached != null && cached.expiresAt > now) {
            return cached.scan;
        }

        int minY = start.getY() - SCAN_HEIGHT;
        int maxY = start.getY() + 2;
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        int volume = 0;
        int plants = 0;
        int minYSeen = start.getY();
        boolean openToSky = false;
        boolean overflow = false;

        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (!visited.add(pos)) {
                continue;
            }
            if (pos.getY() < minY || pos.getY() > maxY
                    || Math.abs(pos.getX() - start.getX()) > SCAN_RADIUS
                    || Math.abs(pos.getZ() - start.getZ()) > SCAN_RADIUS) {
                continue;
            }
            if (!level.getFluidState(pos).is(FluidTags.WATER)) {
                continue;
            }
            volume++;
            minYSeen = Math.min(minYSeen, pos.getY());
            if (volume > MAX_VOLUME) {
                overflow = true;
                break;
            }
            // 水面直通天空 → 这是自然水域/露天水池，不算封闭水族箱
            if (!level.getFluidState(pos.above()).is(FluidTags.WATER) && level.canSeeSky(pos.above())) {
                openToSky = true;
            }
            if (countsAsPlant(level.getBlockState(pos))) {
                plants++;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!visited.contains(next)) {
                    queue.add(next);
                }
            }
        }

        int depth = Math.max(1, start.getY() - minYSeen + 1);
        WaterEnvironment.WaterKind water = zoneWater(level, start);
        boolean tank = !overflow && !openToSky && volume >= 8;
        CACHE.put(key, new Cached(
                new Scan(tank, volume, depth, water, plants, 0, 0, Health.HEALTHY, tank ? "ok" : "open_water"),
                now + CACHE_TICKS));
        trimCache(now);
        return new Scan(tank, volume, depth, water, plants, 0, 0, Health.HEALTHY,
                tank ? "ok" : overflow ? "too_large" : "open_water");
    }

    /**
     * 给一条已经住在水族箱里的鱼算健康等级，并写回实体。
     *
     * <p>规则很简单，而且都是「能不能过得舒服」，不是「什么时候死」：</p>
     * <ul>
     *   <li>水族箱根本不成立（露天、太大）→ 不适；</li>
     *   <li>淡水鱼放在海水里（或反过来）→ 严重不适；</li>
     *   <li>水太浅 / 水体太小 / 同类太挤 / 缺海草 → 一般到不适；</li>
     *   <li>别的都行 → 健康。</li>
     * </ul>
     */
    public static Scan evaluate(ServerLevel level, LiveFishEntity fish) {
        BlockPos pos = fish.blockPosition();
        Scan base = scan(level, pos);
        FishSpecies species = fish.getFishSpecies();
        FishTraits traits = FishTraits.of(species);
        int same = 0;
        int other = 0;
        for (LiveFishEntity neighbour : level.getEntitiesOfClass(LiveFishEntity.class,
                fish.getBoundingBox().inflate(16.0D), entity -> entity != fish && entity.isAlive()
                        && entity.isAquariumFish())) {
            if (neighbour.getFishSpecies() == species) {
                same++;
            } else {
                other++;
            }
        }
        Health health = Health.HEALTHY;
        String reason = "ok";

        if (!base.tank()) {
            health = Health.UNCOMFORTABLE;
            reason = base.reason();
        }
        WaterEnvironment.WaterKind need = traits.special() == FishTraits.Special.SEAHORSE
                ? WaterEnvironment.WaterKind.MARINE
                : (species.getEcology() == FishSpecies.Ecology.FRESHWATER
                        ? WaterEnvironment.WaterKind.FRESH : WaterEnvironment.WaterKind.MARINE);
        if (need != base.water()) {
            health = Health.CRITICAL;
            reason = "wrong_water";
        } else if (base.depth() < traits.tankMinDepth()) {
            health = worse(health, Health.UNCOMFORTABLE);
            reason = "too_shallow";
        } else if (base.volume() < 24) {
            health = worse(health, Health.UNCOMFORTABLE);
            reason = "too_small";
        } else if (same > traits.tankMaxSame()) {
            health = worse(health, Health.STRESSED);
            reason = "crowded";
        } else if (traits.tankPlants() && base.plants() == 0) {
            health = worse(health, Health.STRESSED);
            reason = "no_plants";
        } else if (other > 6) {
            health = worse(health, Health.STRESSED);
            reason = "too_many_fish";
        }

        Scan result = new Scan(base.tank(), base.volume(), base.depth(), base.water(), base.plants(),
                same, other, health, reason);
        fish.setTankHealth(health.index());
        return result;
    }

    private static Health worse(Health current, Health candidate) {
        return candidate.ordinal() > current.ordinal() ? candidate : current;
    }

    private static WaterEnvironment.WaterKind zoneWater(ServerLevel level, BlockPos pos) {
        FishSpecies.Ecology zone = cn.blockforge.generated.tidebound.item.FishDrops.zoneAt(level, pos);
        return zone == FishSpecies.Ecology.FRESHWATER
                ? WaterEnvironment.WaterKind.FRESH : WaterEnvironment.WaterKind.MARINE;
    }

    private static boolean countsAsPlant(BlockState state) {
        return state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
                || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }

    private static void trimCache(long now) {
        if (CACHE.size() <= MAX_CACHE) {
            return;
        }
        CACHE.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
        if (CACHE.size() > MAX_CACHE) {
            CACHE.clear();
        }
    }

    /** 健康等级的说明文字键。 */
    public static String reasonKey(String reason) {
        return "aquarium.tidebound.reason." + reason;
    }
}
