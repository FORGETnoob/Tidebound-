package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishRarity;
import cn.blockforge.generated.tidebound.item.RodTier;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import cn.blockforge.generated.tidebound.network.ReelPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 收杆那一下的「把鱼从水里甩回来」。
 *
 * <p>原版钓上来东西时其实做过同一件事：在鱼漂的位置生成一个 {@link ItemEntity}，
 * 然后给它一个朝着玩家、带一点上抛的速度，让它自己飞过去（原版公式是
 * {@code dx * 0.1, dy * 0.1 + sqrt(距离) * 0.08, dz * 0.1}）。</p>
 *
 * <p>这里沿用同样的思路，但把落点算准：</p>
 * <ol>
 *   <li>在鱼漂所在的水面高度生成真正的物品实体（不是瞬移，也不碰背包）；</li>
 *   <li>按距离、鱼的重量、鱼竿的收线速度算一段飞行时间；</li>
 *   <li>用和物品实体完全一样的一套「每 tick 先加重力、再移动、再乘 0.98 阻」的
 *       积分，反解出初速度，所以鱼获会走一条真正的抛物线；</li>
 *   <li>飞行期间鱼漂一直活着，并且跟着鱼获走 —— 原版鱼线是从玩家手里连到鱼漂的，
 *       鱼漂往回飞，线就自然缩短；</li>
 *   <li>落点就在玩家脚边，飞行时间一到就把拾取延迟清零，剩下的交给原版拾取。</li>
 * </ol>
 *
 * <p>重量只影响「手感」：小鱼甩得快，大鱼沉、飞得久一点，但绝对飞得到玩家身边。</p>
 */
public final class ReelFlight {
    /** 物品实体每 tick 受到的重力。 */
    private static final double GRAVITY = 0.04D;
    /** 物品实体在空中的速度衰减。 */
    private static final double DRAG = 0.98D;
    /** 再快的鱼竿也得飞这么多 tick，不能变成瞬移。 */
    private static final int MIN_TICKS = 8;
    /** 再重的鱼也不能飞太久，免得弧线高得像放风筝。 */
    private static final int MAX_TICKS = 26;
    /** 每隔这么多 tick 重新朝玩家瞄一次（玩家走开了、半路被方块挡了都能救回来）。 */
    private static final int AIM_INTERVAL = 5;
    /** 收杆后鱼怎么都到不了玩家身边时，最多再追这么久就放到脚边。 */
    private static final int RESCUE_TICKS = 60;
    /** 离玩家这么近就算到家了。 */
    private static final double ARRIVE_DISTANCE = 2.0D;

    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();

    private ReelFlight() {
    }

    /** 一次收杆飞行。 */
    private static final class Flight {
        private final ServerPlayer player;
        private final ServerLevel level;
        private final int totalTicks;
        private final List<Tracked> items = new ArrayList<>(2);
        private FishingHook hook;
        private int ticks;

        private Flight(ServerPlayer player, ServerLevel level, int totalTicks, FishingHook hook) {
            this.player = player;
            this.level = level;
            this.totalTicks = totalTicks;
            this.hook = hook;
        }
    }

    /** 一条正在飞的鱼获。{@code aimOffset} 是它相对玩家身上的落点偏移，多条一起飞时不会叠成一坨。 */
    private static final class Tracked {
        private final ItemEntity item;
        private final Vec3 aimOffset;
        /** 这条鱼的稀有度，决定身后拖什么颜色的光尾；杂货是 {@code null}。 */
        private final FishRarity rarity;
        private int stuck;
        private int lastAim;

        private Tracked(ItemEntity item, Vec3 aimOffset, FishRarity rarity) {
            this.item = item;
            this.aimOffset = aimOffset;
            this.rarity = rarity;
        }
    }

    // ------------------------------------------------------------------
    // 起飞
    // ------------------------------------------------------------------

    /**
     * 把鱼获从鱼漂那里甩向玩家。
     *
     * @param hook     还在水里的鱼漂；飞行期间它会跟着鱼获走，结束时才消失。可以为 {@code null}
     * @param fromHint 起飞位置（一般就是鱼漂的位置）
     * @param rewards  要甩回去的东西，第一条是主角
     * @param tier     手上的鱼竿，好的竿子收得更快
     * @param weightKg 最重的那条鱼有多重，决定飞行时间
     * @return 有没有真的飞起来；返回 {@code false} 时调用方要自己走安全发放
     */
    public static boolean start(ServerPlayer player, FishingHook hook, Vec3 fromHint,
                                List<ItemStack> rewards, RodTier tier, float weightKg) {
        if (player == null || !player.isAlive() || rewards == null || rewards.isEmpty()) {
            return false;
        }
        if (FLIGHTS.containsKey(player.getUUID())) {
            return false;
        }
        ServerLevel level = (ServerLevel) player.level();
        Vec3 from = launchPoint(level, fromHint == null ? player.position() : fromHint);
        Vec3 to = target(player);
        int ticks = flightTicks(from, to, weightKg, tier);
        Vec3 velocity = solve(from, to, ticks);
        Flight flight = new Flight(player, level, ticks, hook);

        RandomSource random = level.getRandom();
        int index = 0;
        for (ItemStack reward : rewards) {
            if (reward == null || reward.isEmpty()) {
                continue;
            }
            Vec3 offset = index == 0 ? Vec3.ZERO : lateral(random);
            ItemEntity item = new ItemEntity(level,
                    from.x + offset.x * 0.2D, from.y + offset.y * 0.2D, from.z + offset.z * 0.2D,
                    reward.copy());
            // 只能由钓上来的那个人捡：别人抢不走，自己随时能捡
            item.setTarget(player.getUUID());
            item.setThrower(player.getUUID());
            // 飞行途中不许被吸走，落地那一刻再放开
            item.setPickUpDelay(ticks + 3);
            // 从水面到玩家这一小段路上要是遇到岩浆、仙人掌、火，鱼获不能被烧掉：
            // 落地（或交给玩家）时会恢复成普通物品，之后就照常会被环境破坏
            item.setInvulnerable(true);
            item.setDeltaMovement(velocity.add(offset));
            if (!level.addFreshEntity(item)) {
                continue;
            }
            FishRarity rarity = reward.getItem() instanceof FishItem
                    ? FishItem.speciesOf(reward).getRarity() : null;
            flight.items.add(new Tracked(item, offset, rarity));
            index++;
        }
        if (flight.items.isEmpty()) {
            return false;
        }
        FLIGHTS.put(player.getUUID(), flight);
        // 客户端那只鱼漂是自己模拟位置的，服务端挪不动它，得告诉它跟着谁飞
        if (hook != null && hook.isAlive()) {
            ModNetwork.sendReel(player, new ReelPacket(hook.getId(), flight.items.get(0).item.getId()));
        }
        splash(level, from, weightKg);
        level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                SoundSource.PLAYERS, 0.9F, 1.15F);
        return true;
    }

    // ------------------------------------------------------------------
    // 每 tick
    // ------------------------------------------------------------------

    /** 服务端 tick 跑一次。要在 {@link FishingFight} 之前调用，这样新起飞的那一杆从下一 tick 开始数。 */
    public static void tick(ServerPlayer player) {
        Flight flight = FLIGHTS.get(player.getUUID());
        if (flight == null) {
            return;
        }
        if (!player.isAlive() || player.level() != flight.level) {
            finish(flight);
            return;
        }
        flight.ticks++;

        Vec3 to = target(player);
        boolean anyAlive = false;
        boolean arrived = true;
        for (Tracked tracked : flight.items) {
            ItemEntity item = tracked.item;
            if (item == null || !item.isAlive()) {
                continue;
            }
            anyAlive = true;
            Vec3 aim = to.add(tracked.aimOffset);
            boolean near = item.position().distanceToSqr(aim) <= ARRIVE_DISTANCE * ARRIVE_DISTANCE;
            if (!near) {
                arrived = false;
            }
            tracked.stuck = item.getDeltaMovement().lengthSqr() < 0.0025D ? tracked.stuck + 1 : 0;

            int remaining = flight.totalTicks - flight.ticks;
            boolean overrun = flight.ticks >= flight.totalTicks;
            boolean needAim = tracked.stuck >= 3
                    || flight.ticks - tracked.lastAim >= AIM_INTERVAL
                    || (overrun && !near);
            if (needAim && (remaining > 1 || (overrun && !near))) {
                // 剩余时间不够就按 6 tick 慢慢补过去，别突然加速穿过玩家
                int span = overrun ? 6 : Math.max(2, remaining);
                item.setDeltaMovement(solve(item.position(), aim, span));
                tracked.lastAim = flight.ticks;
            }
            if (overrun) {
                item.setPickUpDelay(0);
            }
            // 身后拖一条看得见的光尾，玩家一眼就知道鱼正朝自己飞过来
            if (flight.ticks % 2 == 0) {
                trail(flight.level, item, tracked.rarity);
            }
        }

        // 鱼漂跟着鱼获走：鱼线（客户端从玩家手里画到鱼漂）就自然缩短了
        syncHook(flight);

        if (!anyAlive) {
            finish(flight);
            return;
        }
        if (flight.ticks >= flight.totalTicks && arrived) {
            finish(flight);
            return;
        }
        if (flight.ticks > flight.totalTicks + RESCUE_TICKS) {
            // 兜底：还是到不了就放到玩家脚边的安全地面上（不是水底、不是岩浆、不悬空），
            // 东西一样在，照样走原版拾取，不会凭空消失
            Vec3 landing = CatchDeliveryManager.safeSpot(flight.level, player);
            for (Tracked tracked : flight.items) {
                ItemEntity item = tracked.item;
                if (item == null || !item.isAlive()) {
                    continue;
                }
                item.setPos(landing.x, landing.y, landing.z);
                item.setDeltaMovement(0.0D, 0.05D, 0.0D);
                item.setPickUpDelay(0);
            }
            finish(flight);
        }
    }

    /** 玩家现在是不是正在收杆（鱼获还在飞）。 */
    public static boolean isReeling(ServerPlayer player) {
        return player != null && FLIGHTS.containsKey(player.getUUID());
    }

    /** 退出、死亡、换维度时收干净，不要留下没人管的鱼钩和半空的鱼。 */
    public static void clear(ServerPlayer player) {
        Flight flight = FLIGHTS.remove(player.getUUID());
        if (flight == null) {
            return;
        }
        if (flight.hook != null && flight.hook.isAlive()) {
            ModNetwork.sendReel(player, new ReelPacket(flight.hook.getId(), ReelPacket.NONE));
            flight.hook.discard();
        }
        flight.hook = null;
        // 已经生成的鱼获留在原地，归属还是他，回来还能捡
        for (Tracked tracked : flight.items) {
            if (tracked.item != null && tracked.item.isAlive()) {
                tracked.item.setPickUpDelay(0);
                tracked.item.setInvulnerable(false);
            }
        }
    }

    // ------------------------------------------------------------------
    // 细节
    // ------------------------------------------------------------------

    private static void finish(Flight flight) {
        FLIGHTS.remove(flight.player.getUUID());
        if (flight.hook != null && flight.hook.isAlive()) {
            ModNetwork.sendReel(flight.player, new ReelPacket(flight.hook.getId(), ReelPacket.NONE));
            // discard 会顺手把 player.fishing 清空，下一竿才能正常抛
            flight.hook.discard();
        }
        flight.hook = null;
        // 到站了就把鱼获交还给世界：能捡、也能被环境破坏，不再受飞行保护
        for (Tracked tracked : flight.items) {
            if (tracked.item != null && tracked.item.isAlive()) {
                tracked.item.setPickUpDelay(0);
                tracked.item.setInvulnerable(false);
            }
        }
    }

    private static void syncHook(Flight flight) {
        FishingHook hook = flight.hook;
        if (hook == null || !hook.isAlive()) {
            flight.hook = null;
            return;
        }
        for (Tracked tracked : flight.items) {
            ItemEntity item = tracked.item;
            if (item != null && item.isAlive()) {
                hook.setPos(item.getX(), item.getY() + 0.2D, item.getZ());
                return;
            }
        }
    }

    private static Vec3 target(ServerPlayer player) {
        return new Vec3(player.getX(), player.getY() + 0.6D, player.getZ());
    }

    /**
     * 起飞点抬到水面以上。
     *
     * <p>鱼漂一般半沉在水里，如果直接把鱼获生成在它那一点，物品实体一出来就泡在水里，
     * 水里的浮力和阻力会把抛物线搅乱。所以先在钩子这一列上下找一找水面，
     * 把起飞点抬到最上面那格水之上。</p>
     */
    private static Vec3 launchPoint(ServerLevel level, Vec3 hint) {
        BlockPos pos = BlockPos.containing(hint);
        BlockPos waterTop = null;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < 64; i++) {
            cursor.set(pos.getX(), pos.getY() + i, pos.getZ());
            if (level.getFluidState(cursor).is(FluidTags.WATER)) {
                waterTop = cursor.immutable();
            } else {
                break;
            }
        }
        if (waterTop == null) {
            // 鱼漂正好浮在水面上时，自己那一格已经是空气，水面在脚下一格
            BlockPos below = pos.below();
            if (level.getFluidState(below).is(FluidTags.WATER)) {
                waterTop = below;
            }
        }
        double y = waterTop != null ? waterTop.getY() + 1.0D : hint.y;
        return new Vec3(hint.x, Math.max(y + 0.25D, hint.y + 0.35D), hint.z);
    }

    /** 飞多久：距离越远越久，鱼越重越久，竿越好越快。 */
    private static int flightTicks(Vec3 from, Vec3 to, float weightKg, RodTier tier) {
        double distance = from.distanceTo(to);
        double base = 6.0D + distance * 0.75D;
        double burden = 1.0D + Math.min(0.75D, Math.log10(1.0D + Math.max(0.0D, weightKg)) * 0.42D);
        double reel = tier == null ? 1.0D : Math.max(0.6D, tier.getReelSpeed() * tier.getCastPower());
        int ticks = (int) Math.round(base * burden / reel);
        return Mth.clamp(ticks, MIN_TICKS, MAX_TICKS);
    }

    /**
     * 反解初速度：和 {@link ItemEntity} 的积分方式保持一致，所以落点不会偏。
     *
     * <p>每个 tick 的算法是「先加重力 -0.04，再按速度移动，再乘 0.98 阻力」，
     * 位置对初速度是线性的，所以只要跑两遍（一遍只算初速度系数、一遍只算重力部分）
     * 就能直接解出初速度。</p>
     */
    private static Vec3 solve(Vec3 from, Vec3 to, int ticks) {
        int span = Math.max(1, ticks);
        double sumX = 0.0D;
        double sumY = 0.0D;
        double sumG = 0.0D;
        double sx = 1.0D;
        double sy = 1.0D;
        double g = -GRAVITY;
        for (int i = 0; i < span; i++) {
            sumX += sx;
            sx *= DRAG;
            sumY += sy;
            sy *= DRAG;
            sumG += g;
            g = (g - GRAVITY) * DRAG;
        }
        if (sumX < 1.0E-4D || sumY < 1.0E-4D) {
            return Vec3.ZERO;
        }
        double vx = (to.x - from.x) / sumX;
        double vz = (to.z - from.z) / sumX;
        double vy = (to.y - from.y - sumG) / sumY;
        // 至少带一点上抛，鱼获是从水里「蹦」出来的，不是贴水面滑过来的
        if (vy < 0.15D) {
            vy = 0.15D;
        }
        return new Vec3(vx, vy, vz);
    }

    private static Vec3 lateral(RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double radius = 0.12D + random.nextDouble() * 0.18D;
        return new Vec3(Math.cos(angle) * radius, 0.05D + random.nextDouble() * 0.08D,
                Math.sin(angle) * radius);
    }

    private static void splash(ServerLevel level, Vec3 at, float weightKg) {
        int count = (int) Mth.clamp(10.0D + weightKg * 1.2D, 10.0D, 40.0D);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, count, 0.3D, 0.2D, 0.3D, 0.08D);
        if (weightKg >= 8.0F) {
            // 大鱼出水：水花大一点、声音沉一点，手感上有分量
            level.sendParticles(ParticleTypes.BUBBLE, at.x, at.y, at.z, count / 2, 0.35D, 0.25D, 0.35D, 0.05D);
            level.playSound(null, BlockPos.containing(at), SoundEvents.FISHING_BOBBER_SPLASH,
                    SoundSource.PLAYERS, 1.2F, 0.7F);
        }
    }

    /**
     * 飞行途中的光尾。
     *
     * <p>所有鱼都有水珠；稀有度 RARE 以上的鱼再拖一条自己颜色的粉末，越稀有越密。
     * 这样「这条鱼不一般」在收杆那一下就看得见，而不是等它掉进背包看提示才知道。</p>
     */
    private static void trail(ServerLevel level, ItemEntity item, FishRarity rarity) {
        double x = item.getX();
        double y = item.getY() + 0.1D;
        double z = item.getZ();
        level.sendParticles(ParticleTypes.SPLASH, x, y, z, 1, 0.06D, 0.06D, 0.06D, 0.01D);
        if (rarity == null || rarity.ordinal() < FishRarity.RARE.ordinal()) {
            return;
        }
        // 越稀有的鱼，光尾越密
        int count = Mth.clamp(rarity.ordinal() - FishRarity.RARE.ordinal() + 1, 1, 4);
        Integer rgb = rarity.getColor().getColor();
        if (rgb == null) {
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, count, 0.05D, 0.05D, 0.05D, 0.0D);
            return;
        }
        Vector3f color = new Vector3f(
                ((rgb >> 16) & 0xFF) / 255.0F,
                ((rgb >> 8) & 0xFF) / 255.0F,
                (rgb & 0xFF) / 255.0F);
        level.sendParticles(new DustParticleOptions(color, 0.9F), x, y, z, count,
                0.06D, 0.06D, 0.06D, 0.0D);
    }
}
