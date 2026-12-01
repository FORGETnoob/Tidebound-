package cn.blockforge.generated.tidebound.event;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.entity.PiranhaEntity;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * 注册生物属性和刷新规则。
 *
 * <p>r32 只剩水里会动的两种生物：活鱼和食人鱼。旧剧情里的 NPC 和 Boss 全部删掉了，
 * 所以这里也不再需要给它们注册属性。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntityEvents {
    private ModEntityEvents() {
    }

    @SubscribeEvent
    public static void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(ModEntities.LIVE_FISH.get(), LiveFishEntity.createAttributes().build());
        event.put(ModEntities.PIRANHA.get(), PiranhaEntity.createAttributes().build());
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            SpawnPlacements.register(ModEntities.LIVE_FISH.get(), SpawnPlacements.Type.IN_WATER,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ModEntityEvents::isInWater);
            SpawnPlacements.register(ModEntities.PIRANHA.get(), SpawnPlacements.Type.IN_WATER,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ModEntityEvents::isInWater);
        });
    }

    /**
     * 一片水域里最多同时有多少条鱼（16 格半径内）。
     *
     * <p>原版的「每个类别上限」是全局的，管不到「一小片水洼里挤了几十条鱼」；
     * 这里再加一道本地密度闸门：周围已经够热闹就不往这儿刷了。数值比原版
     * 水生动物上限（20）略高，正常海湾不会触发，只在鱼群堆在一起时兜底。</p>
     */
    private static final int LOCAL_FISH_CAP = 24;
    private static final double LOCAL_FISH_RADIUS = 16.0D;

    /**
     * 鱼只能刷在真正的水里：这一格是水、头顶一格也是水；而且周围不能已经挤满鱼。
     *
     * <p>用流体状态而不是方块状态来判断，水草、海带这些「水里的方块」不会挡住刷新；
     * 同时头顶必须是水，所以不会刷在水面之上，也不会半个身子露在空气里。</p>
     */
    private static boolean isInWater(EntityType<?> type, ServerLevelAccessor level, MobSpawnType spawnType,
                                     BlockPos pos, RandomSource random) {
        if (!level.getFluidState(pos).is(FluidTags.WATER)
                || !level.getFluidState(pos.above()).is(FluidTags.WATER)) {
            return false;
        }
        // 只对自然刷新做密度检查：刷怪蛋、命令、刷怪笼是玩家主动要的，不该被拦
        if (spawnType == MobSpawnType.NATURAL && type == ModEntities.LIVE_FISH.get()) {
            int nearby = level.getLevel().getEntitiesOfClass(LiveFishEntity.class,
                    new AABB(pos).inflate(LOCAL_FISH_RADIUS), fish -> fish.isAlive()).size();
            if (nearby >= LOCAL_FISH_CAP) {
                return false;
            }
            // r48：被捞狠了的水域，刷新明显变少 —— 但不会彻底归零，
            // 玩家离开一段时间后压力衰减，鱼群自己就回来了
            float pressure = AquaticEcologyManager.pressureAt(level.getLevel(), pos);
            if (pressure > 65.0F && random.nextFloat() < (pressure - 65.0F) / 35.0F) {
                return false;
            }
        }
        return true;
    }
}
