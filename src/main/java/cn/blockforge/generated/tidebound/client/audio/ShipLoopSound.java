package cn.blockforge.generated.tidebound.client.audio;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * 一个跟着船走的循环声实例（怠速 / 负载 / 破水都用它）。
 *
 * <p>要点：<b>一个循环声只创建一次</b>，之后每 tick 只改音量、音高和坐标 ——
 * 而不是每 tick 调 {@code playSound}。后者就是「发动机声音叠成一片」和
 * 「船开走了声音还留在原地」的成因。</p>
 *
 * <p>{@link #canStartSilent()} 返回 true：实例创建时音量是 0，先让它悄悄开始播，
 * 再由控制器把音量推上去，这样能做出淡入，不会有一下「啪」。</p>
 */
public class ShipLoopSound extends AbstractSoundInstance implements TickableSoundInstance {
    /** 控制器让它停的时候置 true，声音管理器会把实例丢掉 */
    private boolean stopped;

    public ShipLoopSound(SoundEvent event, double x, double y, double z) {
        super(event, SoundSource.NEUTRAL, RandomSource.create());
        this.x = x;
        this.y = y;
        this.z = z;
        this.looping = true;
        this.volume = 0.0F;
        this.pitch = 1.0F;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
    }

    /** 跟着船移动（每 tick 一次） */
    public void follow(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** 音量和音高都是控制器平滑算好的，这里只负责写进去 */
    public void setTone(float volume, float pitch) {
        this.volume = Math.max(0.0F, volume);
        this.pitch = Math.max(0.5F, Math.min(2.0F, pitch));
    }

    public float currentVolume() {
        return this.volume;
    }

    /** 立刻停掉（船被移除、离开加载范围、世界卸载时调用） */
    public void stopNow() {
        this.volume = 0.0F;
        this.stopped = true;
    }

    @Override
    public boolean isStopped() {
        return this.stopped;
    }

    @Override
    public void tick() {
        // 音量和坐标由 ShipSoundController 每 tick 更新
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
