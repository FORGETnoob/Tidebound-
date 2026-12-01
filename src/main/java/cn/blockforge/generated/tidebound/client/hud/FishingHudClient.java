package cn.blockforge.generated.tidebound.client.hud;

import cn.blockforge.generated.tidebound.fishing.FishingDebug;
import cn.blockforge.generated.tidebound.network.FightStatePacket;
import net.minecraft.Util;

/**
 * 客户端这边「这一竿现在什么状态」的唯一存放处。
 *
 * <p>数据只有服务端推过来才算数（{@link FightStatePacket}），客户端<b>不改任何数值</b>，
 * 只负责把收到的数字平滑一下再画出来。所以：</p>
 * <ul>
 *   <li>张力条动得顺，但判定仍然在服务端，插值不会造成任何延迟或作弊；</li>
 *   <li>HUD 上显示哪个键，读的是玩家客户端自己的 {@code KeyMapping}，不是服务端猜的。</li>
 * </ul>
 *
 * <p>退出世界、断线、收到 {@code STAGE_NONE} 都会清干净。</p>
 */
public final class FishingHudClient {
    /** 平滑系数：每秒收敛多少（越大跟得越紧）。 */
    private static final float SMOOTH_PER_SECOND = 16.0F;

    private static byte stage = FightStatePacket.STAGE_NONE;
    private static long stageAt = Util.getMillis();
    private static int species = -1;
    /** r59：这一竿的会话 id，服务端带过来的；调试日志靠它和服务端对上号。 */
    private static int sessionId;

    private static float tension;
    private static float bandLow = 28.0F;
    private static float bandHigh = 60.0F;
    private static float stamina = 1.0F;
    private static float progress;
    private static boolean exhausted;
    private static boolean held;
    /** r71：这一竿是利维坦（服务端下发，只用于画提示和加大竿子受力）。 */
    private static boolean legendary;

    // 画面上显示的平滑值
    private static float shownTension;
    private static float shownStamina = 1.0F;
    private static float shownProgress;
    private static long lastFrameAt = Util.getMillis();

    private FishingHudClient() {
    }

    /** 服务端推来一帧状态。 */
    public static void receive(FightStatePacket packet) {
        byte next = packet.getStage();
        boolean changed = next != stage;
        if (changed) {
            stageAt = Util.getMillis();
        }
        stage = next;
        sessionId = packet.getSessionId();
        if (changed && packet.isDebug()) {
            FishingDebug.logClient(packet.getSessionId(), "packet received: stage=" + stage + " species="
                    + packet.getSpecies() + " -> HUD stage=" + stage);
        }
        species = packet.getSpecies();
        legendary = packet.isLegendary();
        if (next == FightStatePacket.STAGE_FIGHTING) {
            tension = packet.getTension();
            bandLow = packet.getBandLow();
            bandHigh = packet.getBandHigh();
            stamina = packet.getStamina();
            progress = packet.getProgress();
            exhausted = packet.isExhausted();
            held = packet.isHeld();
        } else {
            held = false;
        }
        if (next == FightStatePacket.STAGE_NONE) {
            resetSmoothing();
        }
    }

    /** 退出世界/断线时清空。 */
    public static void clear() {
        stage = FightStatePacket.STAGE_NONE;
        species = -1;
        sessionId = 0;
        legendary = false;
        held = false;
        exhausted = false;
        resetSmoothing();
    }

    private static void resetSmoothing() {
        shownTension = 0.0F;
        shownStamina = 1.0F;
        shownProgress = 0.0F;
        lastFrameAt = Util.getMillis();
    }

    /** 每帧推进一次平滑值（帧率无关的指数逼近）。 */
    public static void smooth() {
        long now = Util.getMillis();
        float dt = Math.min(0.2F, (now - lastFrameAt) / 1000.0F);
        lastFrameAt = now;
        float k = 1.0F - (float) Math.exp(-SMOOTH_PER_SECOND * dt);
        shownTension += (tension - shownTension) * k;
        shownStamina += (stamina - shownStamina) * k;
        shownProgress += (progress - shownProgress) * k;
    }

    /**
     * r61：HUD 只在真正搏鱼时出现。
     *
     * <p>等待、鱼靠近、咬钩这几个阶段不再画底部文字（咬钩只由服务端发一次动作栏
     * 「上钩了！」），所以这里只留 {@code FIGHTING}。搏鱼结束后的提示也不再补一行字。</p>
     */
    public static boolean isVisible() {
        return stage == FightStatePacket.STAGE_FIGHTING;
    }

    public static byte getStage() {
        return stage;
    }

    public static long getStageAt() {
        return stageAt;
    }

    public static int getSpecies() {
        return species;
    }

    /** r59：这一竿的会话 id（{@code 0} = 没有）。 */
    public static int getSessionId() {
        return sessionId;
    }

    public static float getTension() {
        return shownTension;
    }

    public static float getBandLow() {
        return bandLow;
    }

    public static float getBandHigh() {
        return bandHigh;
    }

    public static float getStamina() {
        return shownStamina;
    }

    public static float getProgress() {
        return shownProgress;
    }

    public static boolean isExhausted() {
        return exhausted;
    }

    /** r71：这一竿是利维坦（服务端下发）。HUD 据此画专属提示、鱼竿据此加大受力。 */
    public static boolean isLegendary() {
        return legendary;
    }

    public static boolean isHeld() {
        return held;
    }

    /** 张力高出安全区（该泄力了）。 */
    public static boolean isTooTight() {
        return shownTension > bandHigh;
    }

    /** 张力低出安全区（该收线了）。 */
    public static boolean isTooSlack() {
        return shownTension < bandLow;
    }

    /** 快到断线了。 */
    public static boolean isCritical() {
        return shownTension >= 85.0F;
    }
}
