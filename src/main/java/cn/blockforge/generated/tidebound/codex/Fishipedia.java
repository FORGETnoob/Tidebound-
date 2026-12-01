package cn.blockforge.generated.tidebound.codex;

import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.server.level.ServerPlayer;

/**
 * 图鉴的服务器侧入口。
 *
 * <p>客户端不能自己算图鉴，所以打开界面的流程是：
 * 客户端发请求 → 这里读玩家存档 → 打包发回去 → 客户端开界面。</p>
 */
public final class Fishipedia {
    private Fishipedia() {
    }

    /** 给这个人发一份图鉴，客户端收到就开界面。 */
    public static void openFor(ServerPlayer player) {
        ModNetwork.sendFishipedia(player);
    }
}
