package cn.blockforge.generated.tidebound.journal;

import cn.blockforge.generated.tidebound.network.ClueTrackerPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;

/**
 * 玩家正在追踪的那条线索（r49 新增）。
 *
 * <p>追踪状态存在玩家自己的持久化数据里（{@code ForgeData}），所以退游戏、重进、
 * 换个维度都还在 —— 而且重新登录时会把当前线索<b>重新同步</b>给客户端，
 * 客户端不会拿着上一次登录的旧坐标画 HUD。</p>
 *
 * <p>同一时间只保存一条：再追踪一条会覆盖上一条，HUD 永远不会叠两行。
 * 追踪只保存一个坐标和类型，<b>不加载任何区块</b> —— 距离和方向是拿玩家自己的位置
 * 减出来的，纯数学。</p>
 */
public final class ClueTracker {
    private static final String ROOT = "TideboundClue";
    /** 每个玩家最近一次在界面上打开的线索：界面点「追踪」时按这条来。 */
    private static final java.util.Map<java.util.UUID, JournalClue> LAST_OPENED =
            new java.util.HashMap<>();

    private ClueTracker() {
    }

    /** 记一下「刚才给这个玩家看了哪条线索」。 */
    public static void remember(ServerPlayer player, JournalClue clue) {
        if (clue == null) {
            LAST_OPENED.remove(player.getUUID());
        } else {
            LAST_OPENED.put(player.getUUID(), clue);
        }
    }

    /** 刚才给他看的那条线索。 */
    @Nullable
    public static JournalClue remembered(ServerPlayer player) {
        return LAST_OPENED.get(player.getUUID());
    }

    /** 退游戏时清掉这个玩家的临时记录（日志整理用，不影响存档里的追踪状态）。 */
    public static void forget(ServerPlayer player) {
        LAST_OPENED.remove(player.getUUID());
    }

    @Nullable
    private static CompoundTag root(ServerPlayer player, boolean create) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(ROOT, 10)) {
            if (!create) {
                return null;
            }
            data.put(ROOT, new CompoundTag());
        }
        return data.getCompound(ROOT);
    }

    /** 当前追踪的线索；没有就是 null。数据坏掉（坐标丢了）时会自动清掉，不会显示错目标。 */
    @Nullable
    public static JournalClue current(ServerPlayer player) {
        CompoundTag tag = root(player, false);
        if (tag == null) {
            return null;
        }
        JournalClue clue = JournalClue.readFrom(tag);
        if (clue == null || !clue.hasTarget()) {
            untrack(player, false);
            return null;
        }
        return clue;
    }

    /** 是不是正在追踪这条线索（和手上的物品比）。 */
    public static boolean isTracking(ServerPlayer player, JournalClue clue) {
        JournalClue current = current(player);
        if (current == null || clue == null) {
            return false;
        }
        return current.type() == clue.type() && current.variant().equals(clue.variant())
                && current.target() != null && current.target().equals(clue.target())
                && current.dimension().equals(clue.dimension());
    }

    /** 右键日记：正在追踪这条就取消，否则改成追踪这条。 */
    public static void toggle(ServerPlayer player, @Nullable JournalClue clue) {
        if (clue == null || !clue.hasTarget()) {
            player.displayClientMessage(Component.translatable("message.tidebound.clue_no_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (isTracking(player, clue)) {
            untrack(player, true);
        } else {
            track(player, clue);
        }
    }

    /** 开始追踪一条线索（覆盖上一条）。 */
    public static void track(ServerPlayer player, JournalClue clue) {
        CompoundTag tag = root(player, true);
        if (tag == null) {
            return;
        }
        for (String key : java.util.Set.copyOf(tag.getAllKeys())) {
            tag.remove(key);
        }
        clue.writeTo(tag);
        player.getPersistentData().put(ROOT, tag);
        ModNetwork.sendClueTracker(player, new ClueTrackerPacket(clue));
        player.displayClientMessage(Component.translatable("message.tidebound.clue_tracked",
                Component.translatable(clue.trackKey())).withStyle(ChatFormatting.AQUA), true);
    }

    /** 取消追踪。 */
    public static void untrack(ServerPlayer player, boolean notify) {
        CompoundTag data = player.getPersistentData();
        if (data.contains(ROOT)) {
            data.remove(ROOT);
        }
        ModNetwork.sendClueTracker(player, ClueTrackerPacket.inactive());
        if (notify) {
            player.displayClientMessage(Component.translatable("message.tidebound.clue_untracked")
                    .withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** 把当前追踪状态同步给客户端（登录、换维度、重开界面时用）。 */
    public static void sync(ServerPlayer player) {
        JournalClue clue = current(player);
        ModNetwork.sendClueTracker(player, clue == null
                ? ClueTrackerPacket.inactive() : new ClueTrackerPacket(clue));
    }
}
