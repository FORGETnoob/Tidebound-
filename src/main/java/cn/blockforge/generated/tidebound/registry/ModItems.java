package cn.blockforge.generated.tidebound.registry;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.BoatItem;
import cn.blockforge.generated.tidebound.item.DivingArmorItem;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.GuideBookItem;
import cn.blockforge.generated.tidebound.item.HarpoonItem;
import cn.blockforge.generated.tidebound.item.OxygenTankItem;
import cn.blockforge.generated.tidebound.item.RodItem;
import cn.blockforge.generated.tidebound.item.RodTier;
import cn.blockforge.generated.tidebound.item.LiveFishBucketItem;
import cn.blockforge.generated.tidebound.item.ShipwreckLogItem;
import cn.blockforge.generated.tidebound.item.SpeargunItem;
import cn.blockforge.generated.tidebound.item.TooltipItem;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * 物品注册表。
 *
 * <p>r32 清理后的原则：<b>只保留跟钓鱼有关、而且能靠合成拿到的东西</b>。</p>
 * <ul>
 *   <li>鱼：54 种，每一种都是一个独立物品（数据在 NBT 里）；</li>
 *   <li>鱼竿：六档合成升级；</li>
 *   <li>鱼饵/拟饵：六种；</li>
 *   <li>杂货：海草、破渔网、贝壳、锈鱼钩、珍珠、鱼饵、熏鱼；</li>
 *   <li>水下装备：鱼叉、鱼叉枪、重型鱼叉枪、氧气瓶；</li>
 *   <li>船：钓鱼艇。</li>
 * </ul>
 *
 * <p>已经删掉的：渔币、鱼市摊位、任务手册、五岛任务道具、雷达、六种枪与刀、炸药、子弹、
 * 六个 NPC 的刷怪蛋、Boss 拟饵。旧存档里这些东西由 {@code PlayerFishingData} 迁移时清掉。</p>
 */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TideboundMod.MOD_ID);

    public static final Map<FishSpecies, RegistryObject<Item>> FISHES = new EnumMap<>(FishSpecies.class);

    static {
        for (FishSpecies species : FishSpecies.values()) {
            FISHES.put(species, ITEMS.register(species.getId(), () -> new FishItem(species,
                    new Item.Properties().stacksTo(1).food(new FoodProperties.Builder()
                            .nutrition(species.getNutrition())
                            .saturationMod(species.getSaturation())
                            .build()))));
        }
    }

    // ---- 钓上来的杂货 ----

    public static final RegistryObject<Item> SEAWEED = ITEMS.register("seaweed",
            () -> new TooltipItem(new Item.Properties(), "item.tidebound.seaweed.tooltip"));

    public static final RegistryObject<Item> TORN_NET = ITEMS.register("torn_net",
            () -> new TooltipItem(new Item.Properties(), "item.tidebound.torn_net.tooltip"));

    public static final RegistryObject<Item> SHELL = ITEMS.register("shell",
            () -> new TooltipItem(new Item.Properties(), "item.tidebound.shell.tooltip"));

    public static final RegistryObject<Item> RUSTY_HOOK = ITEMS.register("rusty_hook",
            () -> new TooltipItem(new Item.Properties(), "item.tidebound.rusty_hook.tooltip"));

    public static final RegistryObject<Item> PEARL = ITEMS.register("pearl",
            () -> new TooltipItem(new Item.Properties(), "item.tidebound.pearl.tooltip"));

    public static final RegistryObject<Item> BAIT = ITEMS.register("bait",
            () -> new TooltipItem(new Item.Properties().stacksTo(64), "item.tidebound.bait.tooltip"));

    /** r48：漂流瓶里的沉船日志 / 海域记录（线索，不是藏宝图）。 */
    public static final RegistryObject<Item> SHIPWRECK_LOG = ITEMS.register("shipwreck_log",
            () -> new ShipwreckLogItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> SMOKED_FISH = ITEMS.register("smoked_fish",
            () -> new TooltipItem(new Item.Properties().food(new FoodProperties.Builder()
                    .nutrition(9)
                    .saturationMod(0.9F)
                    .build()), "item.tidebound.smoked_fish.tooltip"));

    // ---- 鱼饵 / 拟饵 ----

    public static final RegistryObject<Item> HOT_DOG = lure("hot_dog", "item.tidebound.hot_dog.tooltip");
    public static final RegistryObject<Item> FRENCH_FRIES = lure("french_fries",
            "item.tidebound.french_fries.tooltip");
    public static final RegistryObject<Item> BEGINNER_LURE = lure("beginner_lure",
            "item.tidebound.beginner_lure.tooltip");
    public static final RegistryObject<Item> STANDARD_LURE = lure("standard_lure",
            "item.tidebound.standard_lure.tooltip");
    public static final RegistryObject<Item> PROFESSIONAL_LURE = lure("professional_lure",
            "item.tidebound.professional_lure.tooltip");
    public static final RegistryObject<Item> SCIENTIFIC_LURE = lure("scientific_lure",
            "item.tidebound.scientific_lure.tooltip");

    // ---- 水下装备 ----

    public static final RegistryObject<Item> HARPOON = ITEMS.register("harpoon",
            () -> new HarpoonItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> SPEARGUN = ITEMS.register("speargun",
            () -> new SpeargunItem(new Item.Properties().durability(320)));

    public static final RegistryObject<Item> HEAVY_SPEARGUN = ITEMS.register("heavy_speargun",
            () -> new SpeargunItem(new Item.Properties().durability(640),
                    "item.tidebound.heavy_speargun.tooltip", 16.0F, 4.4F, 28, 0.15F));

    public static final RegistryObject<Item> OXYGEN_TANK = ITEMS.register("oxygen_tank",
            () -> new OxygenTankItem(new Item.Properties().stacksTo(1).durability(32)));
    public static final RegistryObject<Item> DIVING_HELMET = ITEMS.register("diving_helmet",
            () -> new DivingArmorItem(net.minecraft.world.item.ArmorItem.Type.HELMET, new Item.Properties()));
    public static final RegistryObject<Item> DIVING_SUIT = ITEMS.register("diving_suit",
            () -> new DivingArmorItem(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> DIVING_LEGGINGS = ITEMS.register("diving_leggings",
            () -> new DivingArmorItem(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, new Item.Properties()));
    public static final RegistryObject<Item> DIVING_BOOTS = ITEMS.register("diving_boots",
            () -> new DivingArmorItem(net.minecraft.world.item.ArmorItem.Type.BOOTS, new Item.Properties()));

    public static final RegistryObject<Item> ANCIENT_RELIC = ITEMS.register("ancient_relic",
            () -> new TooltipItem(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE),
                    "item.tidebound.ancient_relic.tooltip"));

    // ---- 活鱼运输 ----

    /**
     * 活鱼运输桶（r48）：空桶右键水里的鱼把它装走，装满的桶右键水面放回去。
     * 只有一个物品、两种状态（靠 NBT），不额外加「每种鱼一个桶」。
     */
    public static final RegistryObject<Item> LIVE_FISH_BUCKET = ITEMS.register("live_fish_bucket",
            () -> new LiveFishBucketItem(new Item.Properties().stacksTo(1)));

    // ---- 鱼竿 ----

    public static final RegistryObject<Item> WOODEN_FISHING_ROD = rod(RodTier.WOOD);
    public static final RegistryObject<Item> IRON_FISHING_ROD = rod(RodTier.IRON);
    public static final RegistryObject<Item> REINFORCED_FISHING_ROD = rod(RodTier.REINFORCED);
    public static final RegistryObject<Item> ADVANCED_FISHING_ROD = rod(RodTier.ADVANCED);
    public static final RegistryObject<Item> MASTER_FISHING_ROD = rod(RodTier.MASTER);
    public static final RegistryObject<Item> LEGENDARY_FISHING_ROD = rod(RodTier.LEGENDARY);

    // ---- 船 ----

    public static final RegistryObject<Item> BOAT = ITEMS.register("fishing_boat",
            () -> new BoatItem(new Item.Properties().stacksTo(1)));

    // ---- 教程书 ----

    /** Tidebound Guide：第一次进存档会自动发一本，右键翻开。 */
    public static final RegistryObject<Item> GUIDE_BOOK = ITEMS.register("tidebound_guide",
            () -> new GuideBookItem(new Item.Properties().stacksTo(1)));

    // ---- 刷怪蛋（只留水里会动的两种）----

    public static final RegistryObject<Item> LIVE_FISH_SPAWN_EGG = ITEMS.register("live_fish_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.LIVE_FISH, 0x2E6E8E, 0x9FD6E8, new Item.Properties()));

    public static final RegistryObject<Item> PIRANHA_SPAWN_EGG = ITEMS.register("piranha_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.PIRANHA, 0x6B2B2B, 0xF2B5B5, new Item.Properties()));

    private static RegistryObject<Item> rod(RodTier tier) {
        return ITEMS.register(tier.getId() + "_fishing_rod",
                () -> new RodItem(tier, new Item.Properties()));
    }

    private static RegistryObject<Item> lure(String id, String tooltipKey) {
        return ITEMS.register(id, () -> new TooltipItem(new Item.Properties().stacksTo(64), tooltipKey));
    }

    private ModItems() {
    }
}
