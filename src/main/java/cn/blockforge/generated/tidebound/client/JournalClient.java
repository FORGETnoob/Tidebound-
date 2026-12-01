package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.client.screen.JournalScreen;
import cn.blockforge.generated.tidebound.journal.JournalClue;
import cn.blockforge.generated.tidebound.network.JournalPacket;
import net.minecraft.client.Minecraft;

/**
 * 客户端这边的日记入口。
 *
 * <p>服务端把线索发过来，这里就翻开界面 —— 没有「先开一个空界面再填内容」的中间态，
 * 玩家看到的第一帧就是完整的（和图鉴书那边同一个思路）。</p>
 */
public final class JournalClient {
    private JournalClient() {
    }

    public static void open(JournalPacket packet) {
        JournalClue clue = packet.clue();
        if (clue == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        minecraft.setScreen(new JournalScreen(clue, packet.tracked()));
    }
}
