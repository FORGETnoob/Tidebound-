package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.TideboundMod;

import java.util.UUID;

/**
 * 钓鱼链路的开发调试开关（r59）。
 *
 * <p>钓鱼出问题时最难查的是「这一竿到底走到哪一步断了」—— 服务端有一套状态机，
 * 客户端另有一套表现，两边还隔着一层网络包。这个开关打开以后，两边都会在日志里
 * 留下带 <b>session id</b> 的记录，直接搜同一个 id 就能把一条竿的前后文拼起来。</p>
 *
 * <p>用法（需要 OP 或单人存档）：</p>
 * <pre>
 * /tidebound fishingdebug          —— 切换开/关，并回显当前状态
 * /tidebound fishingdebug on       —— 打开
 * /tidebound fishingdebug off      —— 关掉
 * </pre>
 *
 * <p><b>只在状态改变或关键事件时打一行</b>：抛竿、选饵、咬钩、进入搏鱼、阶段切换、
 * 结束原因。不会每 tick 刷屏 —— 打开以后正常玩一局，日志也就十几行。</p>
 *
 * <p>单人存档里客户端和服务端在同一个 JVM，开关一次两边都生效；专用服务器上这个开关
 * 只管服务端日志，客户端是否记录由服务端在状态包里带过去的 debug 标记决定。</p>
 */
public final class FishingDebug {
    /** 是否输出钓鱼调试日志。命令切换；默认关，正式玩的时候日志保持干净。 */
    private static volatile boolean enabled;

    private FishingDebug() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    /** @return 切换之后的开关状态 */
    public static boolean toggle() {
        enabled = !enabled;
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    /**
     * 一场钓鱼的短 id：取会话 UUID 的高低 64 位异或，写成 8 位十六进制。
     *
     * <p>同一场钓鱼在服务端和客户端日志里是同一个 id，靠它把两边串起来。</p>
     */
    public static int shortId(UUID sessionId) {
        if (sessionId == null) {
            return 0;
        }
        long mixed = sessionId.getMostSignificantBits() ^ sessionId.getLeastSignificantBits();
        return (int) (mixed ^ (mixed >>> 32));
    }

    /** 日志里那种 {@code [fishing #1a2b3c4d]} 前缀。 */
    public static String tag(int sessionId) {
        return String.format("[fishing #%08x]", sessionId);
    }

    /** 服务端 / 共用逻辑的调试日志。开关关着时几乎零开销（只多一次布尔判断）。 */
    public static void log(String sessionTag, String message) {
        if (enabled) {
            TideboundMod.LOGGER.info("{} {}", sessionTag, message);
        }
    }

    /**
     * r62：带<b>事件名</b>的日志。钓鱼状态机每一步都用固定的事件名，
     * 事后 grep 一个事件名就能看到全体玩家的同一环节，比盯自由文本快得多。
     *
     * <p>事件名清单（一次有效抛竿会经过的环节）：</p>
     * <pre>
     * CAST_CREATED / SESSION_FOUND / SESSION_ABORTED
     * HOOK_WATER_CHECK / WATER_CONTACT_VALID
     * BAIT_SELECTED / SPECIES_SELECTED / WAIT_STARTED / WAIT_FINISHED
     * BITE_TRIGGERED / HUD_PACKET_SENT / STRIKE_REJECTED / FIGHT_STARTED / FIGHT_ENDED
     * TICK_RETURN（这一 tick 提前 return 的原因，同一条原因只写一次）
     * </pre>
     *
     * @param event  上面那种事件名
     * @param detail 具体数据；没有就传空串
     */
    public static void event(String sessionTag, String event, String detail) {
        if (enabled) {
            if (detail == null || detail.isEmpty()) {
                TideboundMod.LOGGER.info("{} {} | -", sessionTag, event);
            } else {
                TideboundMod.LOGGER.info("{} {} | {}", sessionTag, event, detail);
            }
        }
    }

    /**
     * 客户端侧日志（收到包、HUD 阶段）。
     *
     * <p>这里<strong>不再</strong>看本地开关：专用服务器上客户端根本没有服务端那个开关，
     * 所以由服务端在状态包里带上 debug 标记，客户端照着标记决定要不要调这个方法。
     * 调用方负责用 {@code packet.isDebug()} 判断。</p>
     */
    public static void logClient(int sessionId, String message) {
        TideboundMod.LOGGER.info("{} [client] {}", tag(sessionId), message);
    }
}
