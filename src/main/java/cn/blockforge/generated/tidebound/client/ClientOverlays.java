package cn.blockforge.generated.tidebound.client;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.client.hud.CatchFeedOverlay;
import cn.blockforge.generated.tidebound.client.hud.ClueHudOverlay;
import cn.blockforge.generated.tidebound.client.hud.FishingHudOverlay;
import cn.blockforge.generated.tidebound.client.hud.OxygenHudOverlay;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 把自己画的 HUD 挂到原版界面上。
 *
 * <p>捕获卡片挂在快捷栏上面一层，位置在屏幕中下方，不挡准星和视野；
 * r47 起再加一层搏鱼 HUD（阶段、张力条、按键提示），同样挂在快捷栏上方。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class ClientOverlays {
    private ClientOverlays() {
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "catch_feed", new CatchFeedOverlay());
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "fishing_hud", new FishingHudOverlay());
        // r49：日记线索的追踪条（屏幕顶部一行，不挡视野）
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "clue_tracker", new ClueHudOverlay());
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "oxygen_hud", new OxygenHudOverlay());
    }
}
