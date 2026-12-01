package cn.blockforge.generated.tidebound.network;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.codex.Codex;
import cn.blockforge.generated.tidebound.codex.Fishipedia;
import cn.blockforge.generated.tidebound.guide.GuideRecipe;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;

/**
 * 模组自己的网络通道。现在跑这七件事：
 *
 * <ol>
 *   <li><b>图鉴</b>：客户端请求 → 服务端读玩家存档 → 打包发回 → 客户端开界面；</li>
 *   <li><b>捕获卡片</b>：钓上鱼就把这条鱼的信息推给客户端，画在屏幕中下方；</li>
 *   <li><b>收杆动画</b>：告诉客户端鱼漂该跟着哪只鱼获飞回来；</li>
 *   <li><b>教程书</b>：客户端翻开书 → 服务端把当前真实配方 + 收集进度发回来；</li>
 *   <li><b>钓鱼操作键</b>：客户端把「R 键按下/松开」报给服务端（r47 起替代 Shift）；</li>
 *   <li><b>搏鱼状态</b>：服务端把张力、安全区、体力、进度推给客户端画 HUD。</li>
 * </ol>
 *
 * <p>旧的暂存仓库同步包、任务 HUD 包已经整个删掉了 —— 不再有任何「仓库」在网络里跑。</p>
 */
public final class ModNetwork {
    /** 协议版本：改包结构就加一，老客户端会被挡在门外，而不是读出乱码。 */
    private static final String PROTOCOL = "11";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            TideboundMod.id("main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    private static int nextId;

    private ModNetwork() {
    }

    /** 在模组构造里调一次。 */
    public static void register() {
        CHANNEL.registerMessage(nextId++, FishipediaRequestPacket.class,
                FishipediaRequestPacket::encode, FishipediaRequestPacket::decode,
                FishipediaRequestPacket::handle);
        CHANNEL.registerMessage(nextId++, FishipediaPacket.class,
                FishipediaPacket::encode, FishipediaPacket::decode, FishipediaPacket::handle);
        CHANNEL.registerMessage(nextId++, CatchFeedPacket.class,
                CatchFeedPacket::encode, CatchFeedPacket::decode, CatchFeedPacket::handle);
        CHANNEL.registerMessage(nextId++, ReelPacket.class,
                ReelPacket::encode, ReelPacket::decode, ReelPacket::handle);
        // 教程书：客户端点书 → 要数据；服务端把真实配方 + 收集进度发回来
        CHANNEL.registerMessage(nextId++, GuideRequestPacket.class,
                GuideRequestPacket::encode, GuideRequestPacket::decode, GuideRequestPacket::handle);
        CHANNEL.registerMessage(nextId++, GuideDataPacket.class,
                GuideDataPacket::encode, GuideDataPacket::decode, GuideDataPacket::handle);
        // r47：钓鱼操作键（默认 R）的按下/松开，以及搏鱼时推给客户端画 HUD 的状态
        CHANNEL.registerMessage(nextId++, FishingActionPacket.class,
                FishingActionPacket::encode, FishingActionPacket::decode, FishingActionPacket::handle);
        CHANNEL.registerMessage(nextId++, FightStatePacket.class,
                FightStatePacket::encode, FightStatePacket::decode, FightStatePacket::handle);
        // r49：沉船日记的阅读界面 + 线索追踪
        CHANNEL.registerMessage(nextId++, JournalPacket.class,
                JournalPacket::encode, JournalPacket::decode, JournalPacket::handle);
        CHANNEL.registerMessage(nextId++, JournalActionPacket.class,
                JournalActionPacket::encode, JournalActionPacket::decode, JournalActionPacket::handle);
        CHANNEL.registerMessage(nextId++, ClueTrackerPacket.class,
                ClueTrackerPacket::encode, ClueTrackerPacket::decode, ClueTrackerPacket::handle);
        CHANNEL.registerMessage(nextId++, DivingTankPacket.class, DivingTankPacket::encode,
                DivingTankPacket::decode, DivingTankPacket::handle,
                java.util.Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    /** 把某个玩家的图鉴发给他自己。 */
    public static void sendFishipedia(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), FishipediaPacket.of(player));
    }

    /** 客户端按了图鉴键：发一个空包请求数据。 */
    public static void requestFishipedia() {
        CHANNEL.sendToServer(new FishipediaRequestPacket());
    }

    /** 把一条刚上来的鱼推给玩家，屏幕上弹卡片。 */
    public static void sendCatchFeed(ServerPlayer player, CatchFeedPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** 收杆时告诉客户端：这只鱼漂要跟着那只鱼获一起往回飞。 */
    public static void sendReel(ServerPlayer player, ReelPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /**
     * 客户端按了/松了钓鱼操作键。
     *
     * <p>只是一个开关状态，重复发不会造成重复动作（服务端只是把布尔量设一下），
     * 所以按住期间每 10 tick 的保活包是安全的。</p>
     */
    public static void sendFishingAction(byte action) {
        CHANNEL.sendToServer(new FishingActionPacket(action));
    }

    /** 把这一竿的搏鱼状态推给客户端画 HUD（每 2 tick 一次，很小的包）。 */
    public static void sendFightState(ServerPlayer player, FightStatePacket packet) {
        if (player == null || player.connection == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** 给 {@link Fishipedia} 用的入口，客户端请求到了就回一份。 */
    public static void replyFishipedia(ServerPlayer player) {
        sendFishipedia(player);
    }

    /** 把教程书需要的真实配方发给玩家（每打开一次书发一次，永远跟当前配方一致）。 */
    public static void sendGuide(ServerPlayer player, List<GuideRecipe> recipes) {
        if (player == null) {
            return;
        }
        FishSpecies[] all = FishSpecies.values();
        int[] caught = new int[all.length];
        for (int i = 0; i < all.length; i++) {
            caught[i] = Codex.count(player, all[i]);
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new GuideDataPacket(recipes, caught));
    }

    /** 客户端点了教程书：发一个空包请求数据。 */
    public static void requestGuide() {
        CHANNEL.sendToServer(new GuideRequestPacket());
    }

    /** 把一封日记的内容发给玩家（客户端收到就开界面）。 */
    public static void sendJournal(ServerPlayer player, JournalPacket packet) {
        if (player == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** 客户端在日记界面里点了追踪 / 取消追踪。 */
    public static void sendJournalAction(byte action) {
        CHANNEL.sendToServer(new JournalActionPacket(action));
    }

    /** 把玩家当前追踪的线索同步给他的客户端（HUD 用）。 */
    public static void sendClueTracker(ServerPlayer player, ClueTrackerPacket packet) {
        if (player == null || player.connection == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
