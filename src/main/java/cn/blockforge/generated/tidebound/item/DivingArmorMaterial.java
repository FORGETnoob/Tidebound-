package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

/** Tidebound 轻型潜水装备的共享材质。 */
public enum DivingArmorMaterial implements ArmorMaterial {
    INSTANCE;

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> 234;
            case CHESTPLATE -> 270;
            case LEGGINGS -> 288;
            case BOOTS -> 198;
        };
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> 2;
            case CHESTPLATE -> 5;
            case LEGGINGS -> 4;
            case BOOTS -> 2;
        };
    }

    @Override
    public int getEnchantmentValue() {
        return 12;
    }

    @Override
    public net.minecraft.sounds.SoundEvent getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.of(ModItems.TORN_NET.get());
    }

    @Override
    public String getName() {
        return "tidebound_diving";
    }

    @Override
    public float getToughness() {
        return 1.0F;
    }

    @Override
    public float getKnockbackResistance() {
        return 0.02F;
    }
}
