package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 图鉴的键位：默认 <b>K</b>，分类「潮汐纪行」，玩家能在按键设置里改。
 *
 * <p>注册（MOD 总线）和轮询（FORGE 总线）必须分开两个类，
 * 所以轮询在 {@link FishipediaKeyPoller}。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class FishipediaKeyMapping {
    public static final String CATEGORY = "key.categories.tidebound";

    public static final KeyMapping OPEN_FISHIPEDIA = new KeyMapping(
            "key.tidebound.fishipedia",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            CATEGORY);

    private FishipediaKeyMapping() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_FISHIPEDIA);
    }
}
