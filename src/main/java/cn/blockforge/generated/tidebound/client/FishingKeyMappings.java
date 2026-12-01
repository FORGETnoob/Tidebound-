package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 钓鱼操作的独立按键，默认 <b>R</b>。
 *
 * <p>r47 之前，搏鱼时的「泄力」是按住 Shift 的。Shift 同时还是潜行键，
 * 蹲着钓鱼或者想边蹲边溜鱼的时候会互相打架，而且玩家根本猜不到 Shift 在钓鱼里还有用途。
 * 现在改成模组自己的按键绑定：走原版 {@code KeyMapping} 那一套，玩家可以在
 * 「选项 → 控制 → 按键绑定 → 潮汐纪行」里改成任何按键（包括鼠标键），
 * 改完自动存进 {@code options.txt}，重启游戏还在。</p>
 *
 * <p>这个键是<b>按住</b>用的（和原来的 Shift 一样）：按住 = 放线泄力，松开 = 正常收。
 * 按下的第一帧和松开的最后一帧由 {@link FishingActionPoller} 发网络包告诉服务端，
 * 客户端自己不参与任何判定。</p>
 *
 * <p>注册（MOD 总线）和轮询（FORGE 总线）分两个类，这是 Forge 的要求。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class FishingKeyMappings {
    /** 和 {@link FishipediaKeyMapping} 共用同一个分类，按键设置里只占一行「潮汐纪行」。 */
    public static final String CATEGORY = FishipediaKeyMapping.CATEGORY;

    /**
     * 钓鱼操作（按住泄力）。
     *
     * <p>用 {@link KeyConflictContext#IN_GAME}：开着背包/聊天框时这个键不生效，
     * 不会在整理背包的时候莫名其妙给鱼放线。</p>
     */
    public static final KeyMapping FISHING_ACTION = new KeyMapping(
            "key.tidebound.fishing_action",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            CATEGORY);

    private FishingKeyMappings() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(FISHING_ACTION);
    }

    /**
     * 玩家当前实际绑定的按键名（比如 {@code R}、{@code 鼠标右键}、{@code 小键盘 5}）。
     *
     * <p>HUD 上的提示必须走这里，绝对不能在文本里写死「R」——
     * 玩家改过键以后那段提示就会骗人。</p>
     */
    public static Component keyName() {
        return FISHING_ACTION.getTranslatedKeyMessage();
    }

    /** {@code [R]} 这种带方括号的写法，给 HUD 用。 */
    public static Component keyBadge() {
        return Component.literal("[").append(keyName()).append("]");
    }
}
