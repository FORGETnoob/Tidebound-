package cn.blockforge.generated.tidebound.client.audio;

import cn.blockforge.generated.tidebound.entity.ShipEntity;
import cn.blockforge.generated.tidebound.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * 一艘船的发动机/水声控制器，按船（UUID）一个。
 *
 * <p>它只做三件事：</p>
 * <ol>
 *   <li>有人坐在驾驶位、船在水上 ⇒ 创建一次循环声实例（怠速 + 负载 + 破水），
 *       之后每 tick 只改音量/音高/坐标；</li>
 *   <li>油门/速度变化 ⇒ 音量和音高平滑过渡（每 tick 最多变 0.04 音量），
 *       不会「一到某个速度突然变大」；</li>
 *   <li>驾驶员离船 ⇒ 引擎声淡出，淡完播一次熄火声，然后停掉实例并停止创建。</li>
 * </ol>
 *
 * <p>音量用「实测速度」算（{@code ShipEntity.measuredSpeed}），不依赖驾驶输入 ——
 * 这样别人开船从你旁边过去，你听到的也是对的。负载声看速度变化率：在加速时更响、更尖。</p>
 */
public final class ShipSoundController {
    /** 音量每 tick 最多变化多少（20 tick 走完 0.8，约 0.8 秒淡入淡出） */
    private static final float VOLUME_STEP = 0.04F;
    /** 引擎淡出的速度（比淡入慢一点，听起来像转速掉下来） */
    private static final float ENGINE_FADE_STEP = 0.035F;

    private ShipLoopSound idleLoop;
    private ShipLoopSound loadLoop;
    private ShipLoopSound waterLoop;

    private boolean engineOn;
    private float engineFade;
    private double lastSpeedRatio;
    private double accelSmoothed;
    private int quietWaterTicks;
    private boolean stopped;

    public void tick(ShipEntity ship) {
        if (this.stopped) {
            return;
        }
        double x = ship.getX();
        double y = ship.getY() + 0.5D;
        double z = ship.getZ();
        float speed = ship.speedRatio();
        double accel = speed - this.lastSpeedRatio;
        this.lastSpeedRatio = speed;
        this.accelSmoothed = this.accelSmoothed * 0.85D + accel * 0.15D;

        boolean captain = ship.getCaptain() != null;
        boolean onWater = ship.isInWater();
        boolean running = captain && onWater && !ship.isRemoved();

        // ---- 引擎：淡入 / 淡出 ----
        float fadeTarget = running ? 1.0F : 0.0F;
        float step = running ? VOLUME_STEP : ENGINE_FADE_STEP;
        this.engineFade = approach(this.engineFade, fadeTarget, step);

        if (running && !this.engineOn) {
            this.startEngineLoops(x, y, z);
        }
        if (this.engineOn) {
            if (this.engineFade <= 0.001F && !running) {
                this.stopEngineLoops(ship);
            } else {
                float load = (float) Mth.clamp(0.45D * speed + this.accelSmoothed * 22.0D, 0.0D, 1.0D);
                float pitch = 0.86F + 0.50F * speed + 0.10F * load;
                if (this.idleLoop != null) {
                    this.idleLoop.follow(x, y, z);
                    this.idleLoop.setTone(this.engineFade * 0.34F * (1.0F - 0.22F * speed), pitch);
                }
                if (this.loadLoop != null) {
                    this.loadLoop.follow(x, y, z);
                    this.loadLoop.setTone(this.engineFade * (0.10F + 0.62F * load), pitch * 1.02F);
                }
            }
        }

        // ---- 破水声：只跟速度走，停船后淡出并停掉实例 ----
        float waterTarget = (float) Math.min(1.0D, Math.pow(speed, 1.25D));
        if (waterTarget > 0.02F) {
            this.quietWaterTicks = 0;
            if (this.waterLoop == null) {
                this.waterLoop = new ShipLoopSound(ModSounds.SHIP_WATER_MOVEMENT.get(), x, y, z);
                Minecraft.getInstance().getSoundManager().play(this.waterLoop);
            }
            this.waterLoop.follow(x, y, z);
            this.waterLoop.setTone(approach(this.waterLoop.currentVolume(),
                    waterTarget * 0.80F, VOLUME_STEP),
                    0.88F + 0.30F * speed);
        } else if (this.waterLoop != null) {
            float next = approach(this.waterLoop.currentVolume(), 0.0F, VOLUME_STEP);
            this.waterLoop.setTone(next, 0.9F);
            this.quietWaterTicks++;
            if (next <= 0.001F || this.quietWaterTicks > 40) {
                this.waterLoop.stopNow();
                this.waterLoop = null;
                this.quietWaterTicks = 0;
            }
        }
    }

    private void startEngineLoops(double x, double y, double z) {
        this.engineOn = true;
        if (this.idleLoop == null) {
            this.idleLoop = new ShipLoopSound(ModSounds.SHIP_ENGINE_IDLE.get(), x, y, z);
            Minecraft.getInstance().getSoundManager().play(this.idleLoop);
        }
        if (this.loadLoop == null) {
            this.loadLoop = new ShipLoopSound(ModSounds.SHIP_ENGINE_ACCELERATE.get(), x, y, z);
            Minecraft.getInstance().getSoundManager().play(this.loadLoop);
        }
    }

    private void stopEngineLoops(ShipEntity ship) {
        this.engineOn = false;
        if (this.idleLoop != null) {
            this.idleLoop.stopNow();
            this.idleLoop = null;
        }
        if (this.loadLoop != null) {
            this.loadLoop.stopNow();
            this.loadLoop = null;
        }
        // 熄火声：只在这里播一次（不是每 tick），所以不会叠
        if (Minecraft.getInstance().level != null) {
            Minecraft.getInstance().level.playLocalSound(ship.getX(), ship.getY() + 0.5D, ship.getZ(),
                    ModSounds.SHIP_ENGINE_STOP.get(), SoundSource.NEUTRAL, 0.65F, 1.0F, false);
        }
        this.engineFade = 0.0F;
    }

    /** 船被移除、离开加载范围或世界卸载：立刻停掉所有实例，不留声音 */
    public void shutdown() {
        this.stopped = true;
        if (this.idleLoop != null) {
            this.idleLoop.stopNow();
            this.idleLoop = null;
        }
        if (this.loadLoop != null) {
            this.loadLoop.stopNow();
            this.loadLoop = null;
        }
        if (this.waterLoop != null) {
            this.waterLoop.stopNow();
            this.waterLoop = null;
        }
        this.engineOn = false;
    }

    private static float approach(float current, float target, float maxStep) {
        float diff = target - current;
        if (Math.abs(diff) <= maxStep) {
            return target;
        }
        return current + Math.signum(diff) * maxStep;
    }
}
