package cn.blockforge.generated.tidebound.entity;

import cn.blockforge.generated.tidebound.registry.ModEntities;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/**
 * 鱼叉。水下减速很小，打中鱼基本一击带走，而且不管打中什么都能捡回来。
 */
public class HarpoonEntity extends AbstractArrow {
    private boolean pickupDropped;

    public HarpoonEntity(EntityType<? extends HarpoonEntity> type, Level level) {
        super(type, level);
        this.pickup = AbstractArrow.Pickup.ALLOWED;
    }

    public HarpoonEntity(Level level, LivingEntity owner) {
        super(ModEntities.HARPOON.get(), owner, level);
        this.pickup = AbstractArrow.Pickup.ALLOWED;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        // 原版的箭打中生物后二话不说就消失，鱼叉不能这么丢：补一次掉落。
        if (!this.level().isClientSide && this.isRemoved() && !this.pickupDropped) {
            this.spawnAtLocation(new ItemStack(ModItems.HARPOON.get()), 0.1F);
        }
    }

    @Override
    public ItemEntity spawnAtLocation(ItemStack stack) {
        this.pickupDropped = true;
        return super.spawnAtLocation(stack);
    }

    @Override
    public ItemEntity spawnAtLocation(ItemStack stack, float offsetY) {
        this.pickupDropped = true;
        return super.spawnAtLocation(stack, offsetY);
    }

    @Override
    protected ItemStack getPickupItem() {
        return new ItemStack(ModItems.HARPOON.get());
    }

    @Override
    protected float getWaterInertia() {
        return 0.99F;
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }
}
