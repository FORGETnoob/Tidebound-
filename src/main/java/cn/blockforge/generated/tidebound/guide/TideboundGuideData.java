package cn.blockforge.generated.tidebound.guide;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 「这个存档里，哪些人已经拿到过教程书」。
 *
 * <p>为什么不用背包判断：玩家完全可以把书放进箱子、丢掉、或者死的时候掉在岩浆里。
 * 如果靠「背包里有没有」来决定发不发，那书一丢就会重新发 —— 每死一次发一本。
 * 反过来，如果只看标记，书丢了也不会再有第二本。</p>
 *
 * <p>为什么不用玩家自己的持久化数据：那个数据挂在玩家实体上，死亡重生、换维度的时候
 * 要自己搬一次，搬漏了就会重发。这份 {@link SavedData} 挂在存档（主世界）上，
 * 跟玩家实体完全无关，所以：</p>
 * <ul>
 *   <li>死亡、重生、换维度都不会重发；</li>
 *   <li>多人游戏里每个人一个 UUID，各发各的；</li>
 *   <li>关掉游戏再开，标记还在存档里。</li>
 * </ul>
 */
public final class TideboundGuideData extends SavedData {
    /** 存档里的文件名：{@code <world>/data/tidebound_guide.dat}。 */
    public static final String FILE_NAME = "tidebound_guide";

    private static final String GRANTED_KEY = "Granted";
    private static final String UUID_KEY = "Id";

    private final Set<UUID> granted = new HashSet<>();

    public static TideboundGuideData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                TideboundGuideData::load, TideboundGuideData::new, FILE_NAME);
    }

    private static TideboundGuideData load(CompoundTag tag) {
        TideboundGuideData data = new TideboundGuideData();
        ListTag list = tag.getList(GRANTED_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            try {
                data.granted.add(UUID.fromString(entry.getString(UUID_KEY)));
            } catch (IllegalArgumentException ignored) {
                // 手改坏的存档条目：跳过就好，不能让世界读不进来
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (UUID id : this.granted) {
            CompoundTag entry = new CompoundTag();
            entry.putString(UUID_KEY, id.toString());
            list.add(entry);
        }
        tag.put(GRANTED_KEY, list);
        return tag;
    }

    /** 这个人以前是不是已经拿过一本了。 */
    public boolean isGranted(UUID playerId) {
        return playerId != null && this.granted.contains(playerId);
    }

    /** 记下「已经拿过」，并让存档下次保存时写盘。 */
    public void grant(UUID playerId) {
        if (playerId != null && this.granted.add(playerId)) {
            this.setDirty();
        }
    }

    /** 已经发给多少人了（日志和调试用）。 */
    public int grantedCount() {
        return this.granted.size();
    }
}
