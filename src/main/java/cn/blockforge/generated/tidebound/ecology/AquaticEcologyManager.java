package cn.blockforge.generated.tidebound.ecology;

import cn.blockforge.generated.tidebound.item.FishRarity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 局部水域生态状态。
 *
 * <p>不是「全世界共享一个鱼类数量」，也不是每条鱼各记一份 —— 而是把世界切成
 * 64×64 格（4×4 个区块）的格子，每格记一件事：<b>这片水最近被捞得有多狠</b>。</p>
 *
 * <ul>
 *   <li>钓走一条鱼、打死一条活鱼 → 压力上升；</li>
 *   <li>压力高 → 这块水域钓鱼权重下降、自然生成变少（但不会彻底没有）；</li>
 *   <li>长时间没人来 → 压力自己衰减回去；</li>
 *   <li>玩家把活鱼放回水里 → 压力下降得更快一点。</li>
 * </ul>
 *
 * <p>恢复只改「状态」，不直接生成鱼实体：状态回去了，正常的自然生成机制会慢慢把鱼补回来，
 * 不会一瞬间刷出一大片鱼。</p>
 *
 * <p><b>性能</b>：读取是 O(1) 的 map 查询；衰减每 200 tick 跑一次，格子总数有上限
 * （{@link #MAX_CELLS}），超了就丢最久没碰过的。数据跟着维度存盘，旧存档没有这份数据时
 * 一切按「没被捞过」处理。</p>
 */
public final class AquaticEcologyManager extends SavedData {
    private static final String DATA_NAME = "tidebound_aquatic_ecology";
    /** 每个生态格多少格宽（2 的幂）。64 格 = 4×4 区块。 */
    public static final int CELL_SHIFT = 6;
    /** 最多记多少格。超过就淘汰最久没访问的。 */
    private static final int MAX_CELLS = 2048;
    /** 压力上限。 */
    public static final float MAX_PRESSURE = 100.0F;

    /** 区域事件：记录冷却用，具体触发逻辑在 {@code FishingWorldEventManager}。 */
    public enum RegionEvent {
        /** 漂流瓶。 */
        BOTTLE,
        /** 巨物挑战。 */
        GIANT,
        /** 鱼群迁徙。 */
        MIGRATION;

        public int index() {
            return ordinal();
        }
    }

    /** 一格水域的生态状态。 */
    private static final class Cell {
        /** 0 = 没被捞过，100 = 已经捞空了。 */
        float pressure;
        /** 放生带来的额外恢复力，会随时间消退。 */
        float release;
        /** 最后一次被访问的世界时间。 */
        long lastTouch;
        /** 各类事件的冷却结束时间。 */
        final long[] cooldownEnd = new long[RegionEvent.values().length];
        /** 迁徙结束时间（0 = 没有迁徙）。 */
        long migrationUntil;
        /** 迁徙鱼种（null 表示没有）。 */
        FishSpecies migrationSpecies;
        /** 迁徙目标点（BlockPos.asLong）。 */
        long migrationTarget;
        /** 迁徙经过的条数上限，防止无限生成。 */
        int migrationBudget;
    }

    private final Map<Long, Cell> cells = new HashMap<>();

    public AquaticEcologyManager() {
    }

    // ------------------------------------------------------------------
    // 存取
    // ------------------------------------------------------------------

    public static AquaticEcologyManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(AquaticEcologyManager::load,
                AquaticEcologyManager::new, DATA_NAME);
    }

    private static long key(int x, int z) {
        return ((long) (x >> CELL_SHIFT) << 32) | ((z >> CELL_SHIFT) & 0xFFFFFFFFL);
    }

    private Cell cell(int x, int z, boolean create) {
        long key = key(x, z);
        Cell cell = this.cells.get(key);
        if (cell == null && create) {
            if (this.cells.size() >= MAX_CELLS) {
                evictOldest();
            }
            cell = new Cell();
            this.cells.put(key, cell);
        }
        return cell;
    }

    private void evictOldest() {
        long oldestKey = 0L;
        long oldest = Long.MAX_VALUE;
        for (Map.Entry<Long, Cell> entry : this.cells.entrySet()) {
            if (entry.getValue().lastTouch < oldest) {
                oldest = entry.getValue().lastTouch;
                oldestKey = entry.getKey();
            }
        }
        this.cells.remove(oldestKey);
    }

    private Cell cellAt(BlockPos pos) {
        return cell(pos.getX(), pos.getZ(), false);
    }

    /** 这片水被捞得多狠，0~100。 */
    public float pressure(BlockPos pos) {
        Cell cell = cellAt(pos);
        return cell == null ? 0.0F : cell.pressure;
    }

    /** 压力对钓鱼/生成的权重系数，1.0 = 没压力，最低 0.35。 */
    public float pressureFactor(BlockPos pos) {
        float value = Mth.clamp(this.pressure(pos), 0.0F, MAX_PRESSURE);
        return 1.0F - 0.65F * (value / MAX_PRESSURE);
    }

    /** 记一次捕捞压力（钓走一条、打死一条）。 */
    public void addPressure(ServerLevel level, BlockPos pos, float amount) {
        Cell cell = cell(pos.getX(), pos.getZ(), true);
        cell.pressure = Mth.clamp(cell.pressure + amount, 0.0F, MAX_PRESSURE);
        cell.lastTouch = level.getGameTime();
        this.setDirty();
    }

    /**
     * 放生一条鱼：立刻给这片水松一点，并且留一点持续恢复力。
     *
     * <p>r71 起按稀有度算分量：放回一条沙丁鱼只是礼貌，放回一条稀有鱼才是真的
     * 「把大海欠的还回去一点」—— 稀有的鱼本来就少，一条顶好几条常见鱼。
     * 传入 {@code null} 时按最常见那档算（老调用点、调试命令都不会因为多一个参数炸掉）。</p>
     */
    public void release(ServerLevel level, BlockPos pos, FishSpecies species) {
        Cell cell = cell(pos.getX(), pos.getZ(), true);
        float relief = switch (species == null ? FishRarity.COMMON : species.getRarity()) {
            case COMMON -> 6.0F;
            case UNCOMMON -> 9.0F;
            case RARE -> 14.0F;
            case EPIC -> 18.0F;
            case LEGENDARY, MYTHICAL, BOSS -> 24.0F;
        };
        cell.pressure = Mth.clamp(cell.pressure - relief, 0.0F, MAX_PRESSURE);
        cell.release = Math.min(20.0F, cell.release + relief * 0.6F);
        cell.lastTouch = level.getGameTime();
        this.setDirty();
    }

    /** 老签名（不知道放的是哪种鱼）：按常见鱼算。 */
    public void release(ServerLevel level, BlockPos pos) {
        release(level, pos, null);
    }

    /** 事件冷却到点了没有。 */
    public boolean eventReady(BlockPos pos, RegionEvent event, long now) {
        Cell cell = cellAt(pos);
        return cell == null || cell.cooldownEnd[event.index()] <= now;
    }

    /** 冷却还剩多久（tick）；已经好了返回 0。 */
    public long eventCooldownLeft(BlockPos pos, RegionEvent event, long now) {
        Cell cell = cellAt(pos);
        if (cell == null) {
            return 0L;
        }
        return Math.max(0L, cell.cooldownEnd[event.index()] - now);
    }

    /** 标记一个事件，在 {@code now + duration} 之前不会再触发。 */
    public void markEvent(ServerLevel level, BlockPos pos, RegionEvent event, long duration) {
        Cell cell = cell(pos.getX(), pos.getZ(), true);
        cell.cooldownEnd[event.index()] = level.getGameTime() + duration;
        cell.lastTouch = level.getGameTime();
        this.setDirty();
    }

    // ------------------------------------------------------------------
    // 迁徙
    // ------------------------------------------------------------------

    /** 目前这一格有没有正在进行的迁徙鱼群。 */
    public boolean migrationActive(BlockPos pos, long now) {
        Cell cell = cellAt(pos);
        return cell != null && cell.migrationUntil > now && cell.migrationSpecies != null;
    }

    /** 迁徙的鱼种（没有返回 null）。 */
    public FishSpecies migrationSpecies(BlockPos pos, long now) {
        Cell cell = cellAt(pos);
        return cell != null && cell.migrationUntil > now ? cell.migrationSpecies : null;
    }

    /** 迁徙目标点（没有返回 null）。 */
    public BlockPos migrationTarget(BlockPos pos, long now) {
        Cell cell = cellAt(pos);
        if (cell == null || cell.migrationUntil <= now) {
            return null;
        }
        return BlockPos.of(cell.migrationTarget);
    }

    /** 迁徙还剩多少 tick（0 = 没有）。 */
    public long migrationLeft(BlockPos pos, long now) {
        Cell cell = cellAt(pos);
        return cell == null ? 0L : Math.max(0L, cell.migrationUntil - now);
    }

    /** 开一场迁徙。 */
    public void startMigration(ServerLevel level, BlockPos pos, FishSpecies species, BlockPos target,
                               long duration, int budget) {
        Cell cell = cell(pos.getX(), pos.getZ(), true);
        cell.migrationUntil = level.getGameTime() + Math.max(200L, duration);
        cell.migrationSpecies = species;
        cell.migrationTarget = target.asLong();
        cell.migrationBudget = Math.max(0, budget);
        cell.lastTouch = level.getGameTime();
        this.setDirty();
    }

    /** 迁徙鱼群又放出一条：预算用完时返回 false（防止无限生成）。 */
    public boolean spendMigrationBudget(BlockPos pos, long now) {
        Cell cell = cellAt(pos);
        if (cell == null || cell.migrationUntil <= now || cell.migrationBudget <= 0) {
            return false;
        }
        cell.migrationBudget--;
        this.setDirty();
        return true;
    }

    /** 结束迁徙（到期或被打断）。 */
    public void stopMigration(BlockPos pos) {
        Cell cell = cellAt(pos);
        if (cell != null) {
            cell.migrationUntil = 0L;
            cell.migrationSpecies = null;
            this.setDirty();
        }
    }

    // ------------------------------------------------------------------
    // 定时更新
    // ------------------------------------------------------------------

    /**
     * 每 200 tick 调一次（10 秒）。压力慢慢衰减，放生带来的恢复力加快这个过程；
     * 同时清掉太旧、又没有任何状态的格子，防止存档无限增长。
     */
    public void tick(ServerLevel level) {
        long now = level.getGameTime();
        boolean changed = false;
        Iterator<Map.Entry<Long, Cell>> iterator = this.cells.entrySet().iterator();
        while (iterator.hasNext()) {
            Cell cell = iterator.next().getValue();
            if (cell.pressure > 0.0F) {
                // 基础恢复：每 10 秒掉 0.45；放生加成按 0.03/点 再补一点
                cell.pressure = Math.max(0.0F,
                        cell.pressure - 0.45F - cell.release * 0.03F);
                changed = true;
            }
            if (cell.release > 0.0F) {
                cell.release = Math.max(0.0F, cell.release - 0.12F);
                changed = true;
            }
            if (cell.migrationUntil > 0L && cell.migrationUntil <= now) {
                cell.migrationUntil = 0L;
                cell.migrationSpecies = null;
                changed = true;
            }
            if (isIdle(cell, now)) {
                iterator.remove();
                changed = true;
            }
        }
        if (changed) {
            this.setDirty();
        }
    }

    private static boolean isIdle(Cell cell, long now) {
        if (cell.pressure > 0.01F || cell.release > 0.01F || cell.migrationUntil > 0L) {
            return false;
        }
        for (long end : cell.cooldownEnd) {
            if (end > now) {
                return false;
            }
        }
        // 现实 2 小时（现实 tick 按 20/s 算 = 144000）没碰过就丢掉
        return now - cell.lastTouch > 144000L;
    }

    // ------------------------------------------------------------------
    // 存盘
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<Long, Cell> entry : this.cells.entrySet()) {
            CompoundTag data = new CompoundTag();
            data.putLong("K", entry.getKey());
            Cell cell = entry.getValue();
            data.putFloat("P", cell.pressure);
            data.putFloat("R", cell.release);
            data.putLong("T", cell.lastTouch);
            long[] ends = new long[RegionEvent.values().length];
            System.arraycopy(cell.cooldownEnd, 0, ends, 0, ends.length);
            long[] packed = new long[ends.length];
            for (int i = 0; i < ends.length; i++) {
                packed[i] = ends[i];
            }
            data.putLongArray("C", packed);
            if (cell.migrationUntil > 0L && cell.migrationSpecies != null) {
                data.putLong("MU", cell.migrationUntil);
                data.putString("MS", cell.migrationSpecies.getId());
                data.putLong("MT", cell.migrationTarget);
                data.putInt("MB", cell.migrationBudget);
            }
            list.add(data);
        }
        tag.put("Cells", list);
        return tag;
    }

    private static AquaticEcologyManager load(CompoundTag tag) {
        AquaticEcologyManager manager = new AquaticEcologyManager();
        ListTag list = tag.getList("Cells", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag data = list.getCompound(i);
            if (!data.contains("K")) {
                continue;
            }
            Cell cell = new Cell();
            cell.pressure = Mth.clamp(data.getFloat("P"), 0.0F, MAX_PRESSURE);
            cell.release = Math.max(0.0F, data.getFloat("R"));
            cell.lastTouch = data.getLong("T");
            long[] ends = data.getLongArray("C");
            for (int e = 0; e < Math.min(ends.length, cell.cooldownEnd.length); e++) {
                cell.cooldownEnd[e] = ends[e];
            }
            if (data.contains("MU") && data.contains("MS")) {
                cell.migrationUntil = data.getLong("MU");
                cell.migrationSpecies = FishSpecies.byId(data.getString("MS"));
                cell.migrationTarget = data.getLong("MT");
                cell.migrationBudget = data.getInt("MB");
            }
            manager.cells.put(data.getLong("K"), cell);
        }
        return manager;
    }

    // ------------------------------------------------------------------
    // 静态快捷入口（别的系统基本只用这几个）
    // ------------------------------------------------------------------

    /** 这个位置的压力；拿不到世界就按 0 算。 */
    public static float pressureAt(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return 0.0F;
        }
        return get(level).pressure(pos);
    }

    /** 这个位置的压力对权重的影响（1.0 = 没压力）。 */
    public static float pressureFactorAt(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return 1.0F;
        }
        return get(level).pressureFactor(pos);
    }

    /** 钓走 / 打死一条鱼时记一笔。 */
    public static void onHarvest(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        get(level).addPressure(level, pos, 1.6F);
    }

    /** 放生一条鱼时记一笔。 */
    public static void onRelease(ServerLevel level, BlockPos pos) {
        onRelease(level, pos, null);
    }

    /** 放生（知道是哪种鱼）：稀有鱼恢复得更多。 */
    public static void onRelease(ServerLevel level, BlockPos pos, FishSpecies species) {
        if (level == null || pos == null) {
            return;
        }
        get(level).release(level, pos, species);
    }
}
