package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.client.hud.FishingHudClient;
import cn.blockforge.generated.tidebound.network.FightStatePacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 第一人称钓鱼动作的「导演」。
 *
 * <p>r50 之前鱼竿只有原版挥手 + 一点固定倾斜，抛竿、等鱼、咬钩、收线、断线看起来几乎一样。
 * 这里把一次钓鱼拆成几个阶段，每个阶段给出两组数据：</p>
 * <ul>
 *   <li><b>姿态</b>（{@link #idleSway()}、{@link #landLift()}、{@link #endKick()}）：
 *       鱼竿整体怎么摆，由 {@link ActionRenderEvents} 应用；抛竿和收线不再额外做挥臂动作，</li>
 *   <li><b>弯曲</b>（{@link #bend()}）：竿身弯到什么程度，由 {@link RodBendingRenderer}
 *       真正把像素模型掰弯。</li>
 * </ul>
 *
 * <p>所有数据都来自服务端推过来的 {@link FightStatePacket} 和玩家自己的鱼漂，
 * 客户端只做表现、不参与任何判定，所以动作再花哨也不会影响咬钩和断线结果。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, value = Dist.CLIENT)
public final class RodPoseClient {
    /** 结束类阶段的回弹时长。 */
    private static final long SNAP_MS = 320L;
    /** 平滑系数：每秒收敛多少。 */
    private static final float SMOOTH_PER_SECOND = 14.0F;

    /** 阶段变化的时间点，结束类阶段要靠它做回弹。 */
    private static byte lastStage = FightStatePacket.STAGE_NONE;
    private static long stageAt = Util.getMillis();

    /** 上一次 tick 在哪个世界，换世界要清计时。 */
    private static ClientLevel lastLevel;

    /** 平滑后的弯曲值（0 = 直杆）。 */
    private static float shownBend;
    private static long lastFrameAt = Util.getMillis();
    /** 上一帧算出来的目标弯曲，渲染时只算一次。 */
    private static float targetBend;

    private RodPoseClient() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            reset();
            return;
        }
        if (minecraft.level != lastLevel) {
            lastLevel = minecraft.level;
            reset();
        }
        long now = Util.getMillis();
        byte stage = FishingHudClient.getStage();
        if (stage != lastStage) {
            lastStage = stage;
            stageAt = now;
        }
    }

    /** 换世界/断线时把计时清掉，免得重进游戏时沿用上一个世界的弯曲和阶段计时。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        lastStage = FightStatePacket.STAGE_NONE;
        stageAt = Util.getMillis();
        shownBend = 0.0F;
        targetBend = 0.0F;
        lastFrameAt = Util.getMillis();
    }

    // ------------------------------------------------------------------
    // 弯曲
    // ------------------------------------------------------------------

    /** 每帧推进一次平滑，返回当前弯曲量。弯曲 1.0 大约是竿尖下垂 10 像素。 */
    public static float bend() {
        long now = Util.getMillis();
        float dt = Math.min(0.2F, (now - lastFrameAt) / 1000.0F);
        lastFrameAt = now;
        targetBend = computeBend(now);
        float k = 1.0F - (float) Math.exp(-SMOOTH_PER_SECOND * dt);
        shownBend += (targetBend - shownBend) * k;
        return shownBend;
    }

    private static float computeBend(long now) {
        byte stage = FishingHudClient.getStage();
        long sinceStage = now - stageAt;
        // r71：利维坦（服务端下发的那一位）整场都更沉：弯曲底线抬高、抖动更快更大，
        // 玩家不看 HUD 也能从竿子上感觉到「这条不一样」。
        boolean legendary = FishingHudClient.isLegendary();
        if (stage == FightStatePacket.STAGE_FIGHTING) {
            // 搏鱼：张力越高竿尖越弯；泄力（放线）时竿身回弹一些
            float tension = Mth.clamp(FishingHudClient.getTension() / 100.0F, 0.0F, 1.2F);
            float bend = 0.20F + tension * 0.80F;
            if (FishingHudClient.isHeld()) {
                bend *= 0.45F;
            }
            // 鱼剧烈挣扎（体力还多、张力在危险区）时再抖一点
            if (FishingHudClient.isCritical()) {
                bend += 0.10F * Mth.sin(now * 0.045F);
            }
            if (legendary) {
                // 底线 +0.22（比普通鱼最弯时还弯），再叠一层 0.9 秒的低频起伏，
                // 像有东西在水下缓慢地拉、松、拉
                bend += 0.22F + 0.08F * Mth.sin(now * 0.011F);
                bend += 0.05F * Mth.sin(now * 0.061F + 1.7F);
            }
            return Math.max(0.0F, bend);
        }
        if (stage == FightStatePacket.STAGE_BITING) {
            // 咬钩：明显下沉 + 快速小抖
            float bite = 0.46F + 0.10F * Mth.sin(now * 0.055F);
            if (legendary) {
                // 利维坦咬钩那一下几乎把竿尖摁进水里，然后被拽得直抖
                bite = 0.82F + 0.14F * Mth.sin(now * 0.075F) + 0.05F * Mth.sin(now * 0.19F);
            }
            return bite;
        }
        if (stage == FightStatePacket.STAGE_APPROACH && legendary) {
            // 有巨物靠近的那几秒：比普通鱼抖得明显，玩家能提前握紧
            return 0.26F + 0.10F * Mth.sin(now * 0.028F);
        }
        if (stage == FightStatePacket.STAGE_APPROACH) {
            // r59：有东西在靠近：竿尖开始小幅抖，让玩家知道该准备提竿了
            return 0.16F + 0.06F * Mth.sin(now * 0.012F);
        }
        if (stage == FightStatePacket.STAGE_WAITING) {
            // 等鱼：几乎直杆，只有很轻的呼吸
            return 0.08F + 0.03F * Mth.sin(now * 0.0045F);
        }
        if (stage == FightStatePacket.STAGE_CAUGHT) {
            // 上鱼：短暂弯曲后回正
            return 0.40F * remainder(sinceStage, 520L);
        }
        if (stage == FightStatePacket.STAGE_SNAP || stage == FightStatePacket.STAGE_ESCAPE
                || stage == FightStatePacket.STAGE_TIMEOUT || stage == FightStatePacket.STAGE_LOST_BITE) {
            // 断线/脱钩：先绷一下再快速回弹，带一点反向晃动
            float t = Mth.clamp(sinceStage / (float) SNAP_MS, 0.0F, 1.0F);
            float decay = (float) Math.exp(-3.2F * t);
            return 0.80F * decay * Mth.cos(t * 9.0F);
        }
        return 0.0F;
    }

    /** 1 → 0 的衰减：阶段开始后 {@code duration} 毫秒内从 1 掉到 0。 */
    private static float remainder(long elapsed, long duration) {
        return 1.0F - Mth.clamp(elapsed / (float) duration, 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------
    // 姿态
    // ------------------------------------------------------------------

    /** 上鱼那一下向上提竿：0 → 1 → 0，约 320 毫秒。 */
    public static float landLift() {
        if (FishingHudClient.getStage() != FightStatePacket.STAGE_CAUGHT) {
            return 0.0F;
        }
        long t = Util.getMillis() - stageAt;
        if (t < 0L || t > 320L) {
            return 0.0F;
        }
        return Mth.sin(t / 320.0F * Mth.PI);
    }

    /** 断线/脱钩时手上被带一下的抖动（-1..1）。 */
    public static float endKick() {
        byte stage = FishingHudClient.getStage();
        if (stage != FightStatePacket.STAGE_SNAP && stage != FightStatePacket.STAGE_ESCAPE
                && stage != FightStatePacket.STAGE_TIMEOUT && stage != FightStatePacket.STAGE_LOST_BITE) {
            return 0.0F;
        }
        long t = Util.getMillis() - stageAt;
        if (t < 0L || t > 420L) {
            return 0.0F;
        }
        float decay = (float) Math.exp(-3.0F * t / 420.0F);
        return decay * Mth.sin(t * 0.05F);
    }

    /** 等待时的轻微摆动（-1..1），让持竿姿势不是一块木头。 */
    public static float idleSway() {
        long now = Util.getMillis();
        byte stage = FishingHudClient.getStage();
        float amp = stage == FightStatePacket.STAGE_WAITING || stage == FightStatePacket.STAGE_APPROACH ? 1.0F
                : stage == FightStatePacket.STAGE_NONE ? 0.35F : 0.0F;
        return amp * Mth.sin(now * 0.0012F);
    }
}
