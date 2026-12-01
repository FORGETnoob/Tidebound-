package cn.blockforge.generated.tidebound.registry;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 创造模式物品栏。r32 清理后的四个分类，一眼就知道东西是干什么的：
 *
 * <ul>
 *   <li><b>鱼</b>：54 种鱼；</li>
 *   <li><b>鱼竿与装备</b>：六档鱼竿、鱼叉、鱼叉枪、氧气瓶、整套潜水装备、船；</li>
 *   <li><b>鱼饵与杂货</b>：六种饵、海草、破渔网、贝壳、锈鱼钩、珍珠、熏鱼；</li>
 *   <li><b>刷怪蛋</b>：活鱼、食人鱼。</li>
 * </ul>
 *
 * <p>任务手册、渔币、鱼市摊位、旧剧情道具、Boss 拟饵、NPC 刷怪蛋都已经不在这里出现 ——
 * 它们连注册都没有了。</p>
 */
public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TideboundMod.MOD_ID);

    public static final RegistryObject<CreativeModeTab> FISH = TABS.register("fish", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tidebound.fish"))
            .icon(() -> new ItemStack(ModItems.FISHES.get(FishSpecies.SWORDFISH).get()))
            .displayItems((parameters, output) -> {
                for (RegistryObject<Item> fish : ModItems.FISHES.values()) {
                    output.accept(fish.get());
                }
            })
            .build());

    public static final RegistryObject<CreativeModeTab> GEAR = TABS.register("gear", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tidebound.gear"))
            .icon(() -> new ItemStack(ModItems.LEGENDARY_FISHING_ROD.get()))
            .displayItems((parameters, output) -> {
                output.accept(ModItems.GUIDE_BOOK.get());
                output.accept(ModItems.WOODEN_FISHING_ROD.get());
                output.accept(ModItems.IRON_FISHING_ROD.get());
                output.accept(ModItems.REINFORCED_FISHING_ROD.get());
                output.accept(ModItems.ADVANCED_FISHING_ROD.get());
                output.accept(ModItems.MASTER_FISHING_ROD.get());
                output.accept(ModItems.LEGENDARY_FISHING_ROD.get());
                output.accept(ModItems.HARPOON.get());
                output.accept(ModItems.SPEARGUN.get());
                output.accept(ModItems.HEAVY_SPEARGUN.get());
                output.accept(ModItems.OXYGEN_TANK.get());
                output.accept(ModItems.DIVING_HELMET.get());
                output.accept(ModItems.DIVING_SUIT.get());
                output.accept(ModItems.DIVING_LEGGINGS.get());
                output.accept(ModItems.DIVING_BOOTS.get());
                output.accept(ModItems.LIVE_FISH_BUCKET.get());
                output.accept(ModItems.SHIPWRECK_LOG.get());
                output.accept(ModItems.ANCIENT_RELIC.get());
                output.accept(ModItems.BOAT.get());
            })
            .build());

    public static final RegistryObject<CreativeModeTab> BAIT = TABS.register("bait", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tidebound.bait"))
            .icon(() -> new ItemStack(ModItems.BAIT.get()))
            .displayItems((parameters, output) -> {
                output.accept(ModItems.BAIT.get());
                output.accept(ModItems.HOT_DOG.get());
                output.accept(ModItems.FRENCH_FRIES.get());
                output.accept(ModItems.BEGINNER_LURE.get());
                output.accept(ModItems.STANDARD_LURE.get());
                output.accept(ModItems.PROFESSIONAL_LURE.get());
                output.accept(ModItems.SCIENTIFIC_LURE.get());
                output.accept(ModItems.SEAWEED.get());
                output.accept(ModItems.TORN_NET.get());
                output.accept(ModItems.SHELL.get());
                output.accept(ModItems.RUSTY_HOOK.get());
                output.accept(ModItems.PEARL.get());
                output.accept(ModItems.SMOKED_FISH.get());
            })
            .build());

    public static final RegistryObject<CreativeModeTab> SPAWN = TABS.register("spawn", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tidebound.spawn"))
            .icon(() -> new ItemStack(ModItems.LIVE_FISH_SPAWN_EGG.get()))
            .displayItems((parameters, output) -> {
                output.accept(ModItems.LIVE_FISH_SPAWN_EGG.get());
                output.accept(ModItems.PIRANHA_SPAWN_EGG.get());
            })
            .build());

    private ModTabs() {
    }
}
