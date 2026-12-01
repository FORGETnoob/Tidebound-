package cn.blockforge.generated.tidebound.item;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** 图鉴和实际钓鱼共用的鱼饵偏好、等待和品质配置。 */
public enum Bait {
    HOT_DOG("hot_dog", "Hot Dog", 0.88, 0, 0.10F),
    FRENCH_FRIES("french_fries", "French Fries", 0.88, 0, 0.10F),
    BEGINNER_LURE("beginner_lure", "Beginner Lure", 0.80, 0, 0.10F),
    STANDARD_LURE("standard_lure", "Standard Lure", 0.82, 1, 0.15F),
    PROFESSIONAL_LURE("professional_lure", "Professional Lure", 0.88, 1, 0.22F),
    SCIENTIFIC_LURE("scientific_lure", "Scientific Lure", 0.90, 1, 0.25F),
    BASIC("bait", "Fish Bait", 0.72, 1, 0.30F);

    private final String id;
    private final String itemId;
    private final String englishName;
    private final double waitMultiplier;
    private final int gradeBonus;
    private final float catchLuck;

    Bait(String id, String englishName, double waitMultiplier, int gradeBonus, float catchLuck) {
        this.id = id;
        this.itemId = "tidebound:" + id;
        this.englishName = englishName;
        this.waitMultiplier = waitMultiplier;
        this.gradeBonus = gradeBonus;
        this.catchLuck = catchLuck;
    }

    public String englishName() { return englishName; }
    public double waitMultiplier() { return waitMultiplier; }
    public int gradeBonus() { return gradeBonus; }
    public float catchLuck() { return catchLuck; }

    public static Bait fromStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key == null || !"tidebound".equals(key.getNamespace())) return null;
        for (Bait bait : values()) if (bait.id.equals(key.getPath())) return bait;
        return null;
    }

    /** Applied only after the normal habitat, ecology and night filters; never unlocks absent fish. */
    public float speciesMultiplier(FishSpecies species) {
        if (forSpecies(species) == this) return 1.45F;
        int rarity = species.getRarity().ordinal();
        return switch (this) {
            case BEGINNER_LURE -> rarity <= 1 && species.getHabitat() != FishSpecies.Habitat.DEEP ? 1.22F : 1.0F;
            case STANDARD_LURE -> rarity >= 1 && rarity <= 3 ? 1.16F : 1.0F;
            case PROFESSIONAL_LURE -> (rarity >= 2 || species.getPull() >= 2.2F) ? 1.18F : 1.0F;
            case SCIENTIFIC_LURE -> species.getEcology() == FishSpecies.Ecology.DEEP ? 1.28F : 1.0F;
            default -> 1.0F;
        };
    }

    public String getId() {
        return this.id;
    }

    /** 对应的物品 id（{@code 命名空间:物品名}）。 */
    public String getItemId() {
        return this.itemId;
    }

    /** 图鉴里显示的名字。 */
    public String getTranslationKey() {
        return "bait.tidebound." + this.id;
    }

    /**
     * 这种鱼最喜欢什么饵。
     *
     * <p>规则：看它住在哪类水域，再看稀有度加档 —— 越深越稀有的鱼越吃精细化拟饵。</p>
     */
    public static Bait forSpecies(FishSpecies species) {
        if (species == null) {
            return BEGINNER_LURE;
        }
        int rank = species.getRarity().ordinal();
        return switch (species.getEcology()) {
            case FRESHWATER -> rank >= 4 ? PROFESSIONAL_LURE : rank >= 2 ? STANDARD_LURE : HOT_DOG;
            case COAST -> rank >= 4 ? PROFESSIONAL_LURE : rank >= 2 ? STANDARD_LURE : FRENCH_FRIES;
            case REEF -> rank >= 4 ? SCIENTIFIC_LURE : rank >= 2 ? PROFESSIONAL_LURE : STANDARD_LURE;
            case OCEAN -> rank >= 3 ? SCIENTIFIC_LURE : rank >= 1 ? PROFESSIONAL_LURE : STANDARD_LURE;
            case DEEP -> SCIENTIFIC_LURE;
            default -> rank >= 2 ? STANDARD_LURE : BEGINNER_LURE;
        };
    }

    public static Bait byId(String id) {
        for (Bait bait : values()) {
            if (bait.id.equals(id)) {
                return bait;
            }
        }
        return BEGINNER_LURE;
    }
}
