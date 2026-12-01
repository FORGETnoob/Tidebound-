package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.item.Bait;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * 一场钓鱼会话。
 *
 * <p>从抛竿那一刻开始，到鱼进背包（或者跑掉）结束。每一场都有唯一的 id，
 * 发放奖励时要拿着这个 id 去 {@link CatchDeliveryManager} 报到：</p>
 *
 * <ul>
 *   <li>{@link #claimDelivery()} 只会返回一次 {@code true}；</li>
 *   <li>所以同一条鱼不可能被发两份 —— 哪怕服务端 tick 重复调用、或者以后加了新的
 *       捕获路径，都过不了这道闸。</li>
 * </ul>
 *
 * <p>会话本身不存盘：鱼一旦进了背包，物品 NBT 里就带着 {@code CatchSession}，
 * 需要追溯的时候看那个就行。</p>
 */
public final class FishingSession {
    public enum State {
        /** 浮漂在水里，还没咬钩。 */
        WAITING,
        /** 咬钩了，等玩家提竿。 */
        BITING,
        /** 正在搏鱼。 */
        FIGHTING,
        /** 已经发放过奖励。 */
        DELIVERED,
        /** 鱼跑了 / 线断了 / 玩家放弃了。 */
        FAILED
    }

    private final UUID id;
    private final UUID owner;
    private final FishingMethod method;
    private final long startedAt;
    private State state = State.WAITING;
    private boolean delivered;
    private Bait usedBait;
    private FishSpecies species;
    private int hookEntityId = -1;

    private FishingSession(UUID id, UUID owner, FishingMethod method, long startedAt) {
        this.id = id;
        this.owner = owner;
        this.method = method;
        this.startedAt = startedAt;
    }

    /** 开一场新会话。 */
    public static FishingSession begin(ServerPlayer player, FishingMethod method) {
        return new FishingSession(UUID.randomUUID(), player.getUUID(), method, player.level().getGameTime());
    }

    /** 给「没有浮漂」的捕获用（活鱼被打死、原版鱼竿兜底），只需要一个 id 防重复。 */
    public static FishingSession beginAnonymous(ServerPlayer player, FishingMethod method) {
        return begin(player, method);
    }

    public UUID getId() {
        return this.id;
    }

    public UUID getOwner() {
        return this.owner;
    }

    public FishingMethod getMethod() {
        return this.method;
    }

    public long getStartedAt() {
        return this.startedAt;
    }

    public State getState() {
        return this.state;
    }

    public FishSpecies getSpecies() {
        return this.species;
    }

    public void setSpecies(FishSpecies species) {
        this.species = species;
    }

    public int getHookEntityId() {
        return this.hookEntityId;
    }

    public void setHookEntityId(int hookEntityId) {
        this.hookEntityId = hookEntityId;
    }

    public void setState(State state) {
        this.state = state;
    }

    void setUsedBait(Bait bait) { this.usedBait = bait; }

    Bait getUsedBait() { return this.usedBait; }

    /**
     * 申请「这一场由我来发奖」。
     *
     * @return 只有第一场成功拿到奖励才返回 {@code true}
     */
    public boolean claimDelivery() {
        if (this.delivered) {
            return false;
        }
        this.delivered = true;
        this.state = State.DELIVERED;
        return true;
    }

    public boolean isDelivered() {
        return this.delivered;
    }

    /** 鱼跑了：这一场作废，以后谁也别想再拿它领奖。 */
    public void fail() {
        if (!this.delivered) {
            this.state = State.FAILED;
        }
    }
}
