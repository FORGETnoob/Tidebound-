package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.client.screen.FishipediaScreen;
import cn.blockforge.generated.tidebound.network.FishipediaPacket;
import net.minecraft.client.Minecraft;

/**
 * 客户端收到图鉴数据后开界面。
 *
 * <p>这个类只会在客户端被加载（由 {@code FishipediaPacket} 通过 {@code DistExecutor} 间接调用），
 * 服务端环境里不会碰到 {@code Minecraft} 客户端类。</p>
 */
public final class FishipediaClient {
    private FishipediaClient() {
    }

    public static void open(FishipediaPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new FishipediaScreen(packet));
    }
}
