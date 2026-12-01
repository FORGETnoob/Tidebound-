package cn.blockforge.generated.tidebound;

import cn.blockforge.generated.tidebound.command.ModCommands;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import cn.blockforge.generated.tidebound.registry.ModBlocks;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import cn.blockforge.generated.tidebound.registry.ModItems;
import cn.blockforge.generated.tidebound.registry.ModSounds;
import cn.blockforge.generated.tidebound.registry.ModTabs;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Tidebound / 潮汐纪行。
 *
 * <p>一个独立的钓鱼模组：抛竿、搏鱼、收杆、收集鱼类图鉴、开船找新水域。
 * 没有剧情、没有 NPC、没有鱼市、没有货币、没有仓库。</p>

 */
@Mod(TideboundMod.MOD_ID)
public final class TideboundMod {
    public static final String MOD_ID = "tidebound";
    /** 模组日志，缺翻译键、吃鱼排查都写这里（不会发给玩家）。 */
    public static final Logger LOGGER = LogUtils.getLogger();

    public TideboundMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.ITEMS.register(bus);
        ModBlocks.BLOCKS.register(bus);
        ModEntities.ENTITY_TYPES.register(bus);
        ModTabs.TABS.register(bus);
        cn.blockforge.generated.tidebound.ruin.RuinRegistries.register(bus);
        // 船的六个音效事件（发动机怠速/加速、破水、水花、撞击、熄火）
        ModSounds.SOUND_EVENTS.register(bus);
        // 图鉴要开独立界面，客户端得先向服务端要数据，所以有一条自己的网络通道
        ModNetwork.register();
        // r68：成就触发器必须在任何数据包（advancements/*.json）读进来之前注册好，
        // 否则那些 json 里的 "trigger": "tidebound:..." 会被当成未知触发器直接解析失败。
        cn.blockforge.generated.tidebound.advancement.TideboundTriggers.register();
        // 开发用的 /tidebound modeltest 和 /tidebound boatdebug
        MinecraftForge.EVENT_BUS.addListener(ModCommands::register);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
