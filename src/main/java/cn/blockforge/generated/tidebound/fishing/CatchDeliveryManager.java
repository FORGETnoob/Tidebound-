package cn.blockforge.generated.tidebound.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 「东西要交到玩家手上」这一件事的唯一入口。
 *
 * <p>r32 的规则很简单，没有任何中间仓库：</p>
 * <ol>
 *   <li>抛竿钓上来的鱼<b>不走这里</b> —— 它们由 {@link ReelFlight} 从鱼漂位置飞回来，
 *       落地后交给原版拾取；</li>
 *   <li>这里只负责两种情况：没有鱼漂的捕获（鱼叉、活鱼被打死）和飞行实在起不来时的兜底 ——
 *       两种都是<b>在玩家脚边生成一个普通的 {@link ItemEntity}</b>，让玩家自己捡；</li>
 *   <li>永远不往背包里硬塞，也永远不会有「暂存仓库」这种东西。</li>
 * </ol>
 *
 * <p>防重复：一场会话（{@link FishingSession}）只能成功领取一次，
 * 而且每个会话 id 在这里再记一笔，同一个 id 第二次直接拒绝。</p>
 */
public final class CatchDeliveryManager {
    /** 记住最近发过的会话 id，超出就丢最老的。 */
    private static final int HISTORY = 512;
    private static final java.util.Map<java.util.UUID, Boolean> DELIVERED =
            new java.util.LinkedHashMap<>(64, 0.75F, false) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<java.util.UUID, Boolean> eldest) {
                    return size() > HISTORY;
                }
            };

    /** 落地时在玩家脚边散布的半径。 */
    private static final double SCATTER = 0.45D;

    private CatchDeliveryManager() {
    }

    /** 一次发放的结果。 */
    public record DeliveryResult(int delivered, boolean duplicate) {
        public int total() {
            return this.delivered;
        }

        public static DeliveryResult duplicateResult() {
            return new DeliveryResult(0, true);
        }
    }

    /**
     * 掉落一组奖励。
     *
     * @param session 这场钓鱼的会话；用来防重复发放，可以是 {@code null}
     */
    public static DeliveryResult deliver(ServerPlayer player, FishingSession session, List<ItemStack> rewards) {
        if (player == null || rewards == null || rewards.isEmpty()) {
            return new DeliveryResult(0, false);
        }
        if (session != null) {
            if (DELIVERED.containsKey(session.getId())) {
                return DeliveryResult.duplicateResult();
            }
            if (!session.claimDelivery()) {
                return DeliveryResult.duplicateResult();
            }
            DELIVERED.put(session.getId(), Boolean.TRUE);
        }
        int delivered = 0;
        for (ItemStack reward : rewards) {
            if (dropAtFeet(player, reward)) {
                delivered++;
            }
        }
        return new DeliveryResult(delivered, false);
    }

    /** 只发一样东西的方便写法。 */
    public static DeliveryResult deliverOne(ServerPlayer player, FishingSession session, ItemStack reward) {
        List<ItemStack> list = new ArrayList<>(1);
        list.add(reward);
        return deliver(player, session, list);
    }

    /**
     * 已经在别处过了防重复关的物品（{@link FishingRewardManager#prepare} 放行过的）：
     * 直接掉在玩家脚边。
     */
    public static DeliveryResult deliverChecked(ServerPlayer player, List<ItemStack> rewards) {
        return deliver(player, null, rewards);
    }

    /**
     * 兜底发放：飞行实在起不来的时候，至少保证东西不丢。
     */
    public static DeliveryResult deliverFallback(ServerPlayer player, ItemStack reward) {
        List<ItemStack> list = new ArrayList<>(1);
        list.add(reward);
        return deliver(player, null, list);
    }

    // ------------------------------------------------------------------
    // 落地
    // ------------------------------------------------------------------

    /**
     * 把一样东西放在玩家脚边安全的地面上。
     *
     * <p>位置的选择顺序：</p>
     * <ol>
     *   <li>玩家脚下可站立的那一格上方（不会掉进岩浆、虚空，也不会沉到深水底）；</li>
     *   <li>玩家在水里时，往四周找一格能站的水面位置 —— 但绝不往深水底下沉；</li>
     *   <li>都不行就贴在玩家身上掉落，也还是能被捡起来。</li>
     * </ol>
     *
     * @return 有没有成功生成物品实体
     */
    public static boolean dropAtFeet(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        Vec3 spot = safeSpot(level, player);
        ItemStack copy = stack.copy();
        ItemEntity entity = new ItemEntity(level, spot.x, spot.y, spot.z, copy);
        entity.setDefaultPickUpDelay();
        // 优先由钓上来的那个人捡；他不要，别人也能捡
        entity.setTarget(player.getUUID());
        boolean added = level.addFreshEntity(entity);
        if (!added) {
            // 连实体都加不进去：退回原版的在脚边掉落，同样不丢东西
            player.drop(copy, false);
            return false;
        }
        return true;
    }

    /**
     * 找一个安全的地面点：优先玩家脚下那一格的上表面。
     *
     * <p>判定用的是「往下一小段距离打一条射线」：打到方块就把东西放在方块顶上；
     * 打到的是岩浆、水就继续往下找，绝不把渔获扔进岩浆里。</p>
     */
    public static Vec3 safeSpot(ServerLevel level, ServerPlayer player) {
        BlockPos base = player.blockPosition();
        // 先看玩家自己这一格：站在地面上就是最理想的落点
        for (int dy = 1; dy >= -2; dy--) {
            BlockPos pos = base.offset(0, dy, 0);
            BlockPos below = pos.below();
            BlockState belowState = level.getBlockState(below);
            BlockState atState = level.getBlockState(pos);
            if (!atState.getFluidState().isEmpty() || !atState.isAir()) {
                continue;
            }
            if (belowState.getFluidState().is(FluidTags.LAVA)) {
                continue;
            }
            if (!belowState.getFluidState().isEmpty()) {
                // 站在水里：落在水面上，不下沉
                continue;
            }
            if (belowState.isAir()) {
                continue;
            }
            return new Vec3(pos.getX() + 0.5D, pos.getY() + 0.15D, pos.getZ() + 0.5D);
        }

        // 玩家在水里 / 空着：往四周找一格能落东西的地方（同一高度上，不往深处沉）
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int radius = 1; radius <= 3; radius++) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                cursor.set(base.getX(), base.getY(), base.getZ());
                cursor.move(direction, radius);
                BlockPos above = cursor.above();
                if (!level.getBlockState(cursor).getFluidState().isEmpty()
                        && level.getBlockState(cursor).getFluidState().is(FluidTags.WATER)) {
                    // 水面上浮着：放在水面之上一点，玩家游过去就能捡
                    return new Vec3(cursor.getX() + 0.5D, cursor.getY() + 1.02D, cursor.getZ() + 0.5D);
                }
                if (level.getBlockState(above).isAir() && !level.getBlockState(cursor).isAir()
                        && level.getBlockState(cursor).getFluidState().isEmpty()) {
                    return new Vec3(cursor.getX() + 0.5D, cursor.getY() + 1.15D, cursor.getZ() + 0.5D);
                }
            }
        }

        // 最后兜底：直接落在玩家脚的位置（扔向准星方向一点点，避免和玩家本身重叠）
        Vec3 look = player.getLookAngle();
        return new Vec3(player.getX() + look.x * SCATTER, player.getY() + 0.2D,
                player.getZ() + look.z * SCATTER);
    }

    /** 背包改过以后通知客户端，不然界面里看不到新东西。 */
    public static void sync(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != null && player.containerMenu != player.inventoryMenu) {
            player.containerMenu.broadcastChanges();
        }
    }

}
