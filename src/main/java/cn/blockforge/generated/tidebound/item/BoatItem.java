package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.entity.ShipEntity;
import cn.blockforge.generated.tidebound.entity.ShipGeometry;
import cn.blockforge.generated.tidebound.entity.ShipWaterline;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 钓鱼艇物品：右击水面，把船放下去。
 *
 * <p>船不会直接掉进玩家背包，也不需要任何前置：合成出来就能用。</p>
 *
 * <h2>出生高度不是「命中方块 Y + 0.4」</h2>
 * <p>那个老写法对一格深的水坑和十格深的海沟一视同仁。现在的顺序是：</p>
 * <ol>
 *   <li>读命中位置的 {@link net.minecraft.world.level.material.FluidState}，
 *       顺着水柱爬到顶，得到<b>真实水面高度</b>（{@link ShipWaterline#surfaceY}）；</li>
 *   <li>交给 {@link ShipGeometry#spawnY} 换算成<b>实体原点</b>（AABB 底面）。
 *       这个换算里含着「原版 Boat 静浮时泡水 65%」的结论，算出来的高度
 *       第一 tick 的竖直速度正好是 0，船放下就不会先沉一下再弹起来；</li>
 *   <li>模型那一侧的抬高由渲染器单独处理（{@link ShipGeometry#MODEL_RENDER_OFFSET_Y}），
 *       所以这里不需要也不允许再动模型。</li>
 * </ol>
 *
 * <p>放不下就不放：水面以上被堵住、水下深度不够龙骨、位置被别的船占着，都直接失败。</p>
 */
public class BoatItem extends Item {
    public BoatItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }
        BlockPos pos = hit.getBlockPos();
        if (!ShipWaterline.isWater(level, pos)) {
            return InteractionResultHolder.pass(stack);
        }
        // 真实液面高度：顺着水柱爬到最上面那格水，水源方块表面在 y + 8/9
        double surface = ShipWaterline.surfaceY(level, pos);
        double spawnY = ShipGeometry.spawnY(surface);
        Vec3 place = new Vec3(pos.getX() + 0.5D, spawnY, pos.getZ() + 0.5D);

        // 龙骨那一格必须是水：水太浅放下去就是搁浅
        int keelY = Mth.floor(surface + ShipGeometry.MODEL_HULL_BOTTOM_Y);
        if (!ShipWaterline.isWater(level, new BlockPos(pos.getX(), keelY, pos.getZ()))) {
            return InteractionResultHolder.pass(stack);
        }
        // 位置被别的船占着（按玩家朝向算船占地范围：船是长的，横竖不一样）
        if (!level.getEntitiesOfClass(ShipEntity.class,
                ShipEntity.shapeAt(place, player.getYRot()).inflate(0.5D)).isEmpty()) {
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        ShipEntity ship = ModEntities.SHIP.get().create(level);
        if (ship == null) {
            return InteractionResultHolder.pass(stack);
        }
        ship.moveTo(place.x, place.y, place.z, player.getYRot(), 0.0F);
        ship.setDeltaMovement(Vec3.ZERO);
        // 水面以上有方块挡着（低矮的桥洞、冰块下面）就别放，放下去一定会卡进方块里
        if (!level.noCollision(ship, ship.getBoundingBox())) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.addFreshEntity(ship)) {
            return InteractionResultHolder.pass(stack);
        }
        level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
        level.playSound(null, place.x, place.y, place.z, SoundEvents.BOAT_PADDLE_WATER,
                SoundSource.NEUTRAL, 1.0F, 0.9F);
        player.awardStat(Stats.ITEM_USED.get(this));
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.success(stack);
    }
}
