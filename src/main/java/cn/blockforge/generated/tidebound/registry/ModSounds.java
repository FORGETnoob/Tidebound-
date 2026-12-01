package cn.blockforge.generated.tidebound.registry;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 音效注册表：船的声音 + r47 起的钓鱼反馈音。
 *
 * <p>船那六个事件全部用 {@link SoundEvent#createVariableRangeEvent}：距离衰减交给
 * {@code sounds.json} 里每条音频自己的 {@code attenuation_distance}，引擎声近处大、远处小，
 * 而不是一律按固定 16 格切掉。</p>
 *
 * <p>实际音频文件在 {@code assets/tidebound/sounds/ship/*.ogg}，由
 * {@code tools/gen_ship_sounds.py} 合成：循环声按整数周期生成，首尾无缝；
 * 水花和撞击各有三段不同的变体，{@code sounds.json} 里按权重随机挑，
 * 所以同一个动作不会每次听起来一模一样。</p>
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, TideboundMod.MOD_ID);

    /** 发动机怠速：有人坐在驾驶位、船在水上就响 */
    public static final RegistryObject<SoundEvent> SHIP_ENGINE_IDLE = register("ship_engine_idle");
    /** 发动机负载（加速）：油门踩下去时叠在怠速上，音量/音高随速度走 */
    public static final RegistryObject<SoundEvent> SHIP_ENGINE_ACCELERATE = register("ship_engine_accelerate");
    /** 船体破水：航速越快越明显 */
    public static final RegistryObject<SoundEvent> SHIP_WATER_MOVEMENT = register("ship_water_movement");
    /** 水花：起步、急转、偶尔的高速拍水，带冷却和随机音高 */
    public static final RegistryObject<SoundEvent> SHIP_SPLASH = register("ship_splash");
    /** 撞击：撞岸、撞方块、撞船，音量按撞击强度走 */
    public static final RegistryObject<SoundEvent> SHIP_IMPACT = register("ship_impact");
    /** 熄火：驾驶员离船后发动机停转 */
    public static final RegistryObject<SoundEvent> SHIP_ENGINE_STOP = register("ship_engine_stop");

    // ------------------------------------------------------------------
    // r47：钓鱼反馈音（比原版更贴场景的四种，全部低音量、短时长）
    // ------------------------------------------------------------------
    /** 咬钩：水面「噗」一声，比原版水花更容易和背景噪音区分开 */
    public static final RegistryObject<SoundEvent> FISHING_BITE = register("fishing_bite");
    /** 张力超出安全区：短促的鱼线绷紧「吱」声，带冷却，不会每 tick 响 */
    public static final RegistryObject<SoundEvent> FISHING_TENSION = register("fishing_tension");
    /** 上鱼：两声清亮的小铃 */
    public static final RegistryObject<SoundEvent> FISHING_CATCH = register("fishing_catch");
    /** 断线：一声干脆的「啪」 */
    public static final RegistryObject<SoundEvent> FISHING_SNAP = register("fishing_snap");

    // ------------------------------------------------------------------
    // r71：利维坦专属三段（只在 0.8% 的那一竿出现）
    // ------------------------------------------------------------------
    /** 咬钩：水底传上来的闷响，2.4 秒低频，和普通鱼的「噗」完全不是一回事 */
    public static final RegistryObject<SoundEvent> FISHING_LEVIATHAN_BITE =
            register("fishing_leviathan_bite");
    /** 搏斗中的低鸣：约 5 秒一次，提示钩上挂着的不是普通鱼 */
    public static final RegistryObject<SoundEvent> FISHING_LEVIATHAN_STRAIN =
            register("fishing_leviathan_strain");
    /** 出水：3.2 秒的低频涌 + 三声钟，比普通上鱼低两个八度、长四倍 */
    public static final RegistryObject<SoundEvent> FISHING_LEVIATHAN_CATCH =
            register("fishing_leviathan_catch");

    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name,
                () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(TideboundMod.MOD_ID, name)));
    }
}
