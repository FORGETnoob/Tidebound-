package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.client.screen.GuideBookScreen;
import cn.blockforge.generated.tidebound.guide.GuideContent;
import cn.blockforge.generated.tidebound.network.GuideDataPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.client.Minecraft;

/**
 * 客户端这边的教程书入口。
 *
 * <p>「点书 → 等数据 → 开界面」这三步拆开放，是因为界面上的所有配方都来自服务端：
 * 如果点开就开界面，玩家会先看到一本空书，过一两 tick 才填上内容。
 * 现在只有数据真的到了才 {@link Minecraft#setScreen}，玩家看到的第一帧就是完整的。</p>
 */
public final class GuideBookClient {
    /** 上一次收到的书，重开界面时先用它顶上（数据刷新后再替换）。 */
    private static GuideContent cached;

    /** 已经点了书、正在等数据。 */
    private static boolean openPending;

    private GuideBookClient() {
    }

    /** 玩家右键了教程书：向服务端要一份最新的真实配方。 */
    public static void requestOpen() {
        openPending = true;
        ModNetwork.requestGuide();
        // 以前翻过书：先用缓存立刻打开，服务端的新数据到了再原地刷新（翻页位置不丢）
        if (cached != null) {
            Minecraft.getInstance().setScreen(new GuideBookScreen(cached));
        }
    }

    /** 服务端的数据到了。 */
    public static void receive(GuideDataPacket packet) {
        GuideContent content = GuideContent.build(packet);
        cached = content;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof GuideBookScreen screen) {
            // 书已经开着（比如又点了一次书）：原地刷新，不打断翻页位置
            screen.refresh(content);
            openPending = false;
            return;
        }
        if (!openPending) {
            return;
        }
        openPending = false;
        minecraft.setScreen(new GuideBookScreen(content));
    }

    /** 重开书时先用缓存（一般是同一份数据，界面会立刻有内容）。 */
    public static GuideContent cached() {
        return cached;
    }
}
