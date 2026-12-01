package cn.blockforge.generated.tidebound.registry;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.entity.HarpoonEntity;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.entity.PiranhaEntity;
import cn.blockforge.generated.tidebound.entity.ShipEntity;
import cn.blockforge.generated.tidebound.entity.ShipGeometry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 实体注册表：活鱼、食人鱼、鱼叉、钓鱼艇四种。
 * 旧剧情里的六个 NPC 和七只 Boss 全部删掉了。
 */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, TideboundMod.MOD_ID);

    /**
     * 普通活鱼。
     *
     * <p>r45 起用 {@link MobCategory#WATER_AMBIENT}，和原版鳕鱼、鲑鱼、热带鱼同一个
     * 生成类别：这个类别的水生动物名额比 {@code WATER_CREATURE} 宽松得多，鱼群才刷得出来，
     * 也不会和海豚、鱿鱼这些「大型水生生物」抢那 5 个名额。食人鱼仍是
     * {@code WATER_CREATURE}，保持它「稀有掠食者」的定位。</p>
     */
    public static final RegistryObject<EntityType<LiveFishEntity>> LIVE_FISH = ENTITY_TYPES.register("live_fish",
            () -> EntityType.Builder.<LiveFishEntity>of(LiveFishEntity::new, MobCategory.WATER_AMBIENT)
                    .sized(0.7F, 0.5F)
                    .clientTrackingRange(10)
                    .build("tidebound:live_fish"));

    public static final RegistryObject<EntityType<PiranhaEntity>> PIRANHA = ENTITY_TYPES.register("piranha",
            () -> EntityType.Builder.<PiranhaEntity>of(PiranhaEntity::new, MobCategory.WATER_CREATURE)
                    .sized(0.8F, 0.8F)
                    .clientTrackingRange(8)
                    .build("tidebound:piranha"));

    public static final RegistryObject<EntityType<HarpoonEntity>> HARPOON = ENTITY_TYPES.register("harpoon",
            () -> EntityType.Builder.<HarpoonEntity>of(HarpoonEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(6)
                    .updateInterval(20)
                    .build("tidebound:harpoon"));

    /**
     * 钓鱼艇。船壳实测 4.07 × 2.30 × 1.12 方块（长 × 宽 × 高），见
     * {@code entity/ShipGeometry.java} 与 {@code entity/ShipHullShape.java}
     * （这两个文件都是生成出来的）。
     *
     * <p>碰撞箱的<b>高度</b><b>不能随便填</b>：原版 Boat 的浮力是
     * 「碰撞箱泡进水里 65% 就停住」，碰撞箱一高，实体原点就沉得更深，
     * 模型跟着整体往下掉 —— 之前 1.8 × 1.5 就是这个毛病（沉下去将近一格）。</p>
     *
     * <p>所以这里只填「宽 = 船体总宽 {@link ShipGeometry#HULL_BEAM}、
     * 高 = 龙骨到舷缘 {@link ShipGeometry#PHYSICS_HEIGHT}」这两个保底尺寸。
     * 真正的碰撞盒每个 tick 由 {@code ShipEntity.footprint()} 按当前朝向、
     * 从船壳轮廓重新算（见 r39 的三层碰撞），所以这里填的是「没有朝向时」的尺寸。</p>
     */
    public static final RegistryObject<EntityType<ShipEntity>> SHIP = ENTITY_TYPES.register("ship",
            () -> EntityType.Builder.<ShipEntity>of(ShipEntity::new, MobCategory.MISC)
                    .sized((float) ShipGeometry.HULL_BEAM, (float) ShipGeometry.PHYSICS_HEIGHT)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build("tidebound:ship"));


    private ModEntities() {
    }
}
