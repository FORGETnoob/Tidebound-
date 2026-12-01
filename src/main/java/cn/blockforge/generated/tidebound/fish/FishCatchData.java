package cn.blockforge.generated.tidebound.fish;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * 一条鱼的「身份证」。
 *
 * <p>以前鱼身上只存了重量、品级、变种三个数，图鉴里看不出这条鱼是在哪片水、多深的地方、
 * 用什么饵、怎么弄上来的。现在这些全部写进物品 NBT：</p>
 *
 * <ul>
 *   <li>{@code FishId} —— 带命名空间的物种 id，例如 {@code tidebound:tuna}；</li>
 *   <li>{@code Species} —— 不带命名空间的物种 id，例如 {@code tuna}；</li>
 *   <li>{@code FishWeight} —— 重量（公斤）；</li>
 *   <li>{@code FishLength} —— 体长（厘米），由重量和物种区间推出来，不会蹦出不合理的数；</li>
 *   <li>{@code FishGrade} / {@code FishQuality} —— 品质（数字 + 文本两份，方便别的模组读）；</li>
 *   <li>{@code FishVariant} —— 变种；</li>
 *   <li>{@code CatchTime} —— 钓到时世界过了多少 tick；</li>
 *   <li>{@code CatchBiome} —— 当时站着的生物群系 id；</li>
 *   <li>{@code WaterDepth} —— 钩子底下的水深（格），不知道就是 -1；</li>
 *   <li>{@code BaitUsed} —— 用掉的鱼饵 id，没用就是 {@code none}；</li>
 *   <li>{@code FishingMethod} —— 用什么方式弄上来的；</li>
 *   <li>{@code CatchSession} —— 发放时那场钓鱼会话的 id，用来防重复发放。</li>
 * </ul>
 *
 * <p>老存档的鱼没有后面这些字段，读的时候会自动退回默认值，不会崩。</p>
 */
public final class FishCatchData {
    public static final String TAG_FISH_ID = "FishId";
    public static final String TAG_SPECIES = "Species";
    public static final String TAG_WEIGHT = FishItem.TAG_WEIGHT;
    public static final String TAG_LENGTH = "FishLength";
    public static final String TAG_GRADE = FishItem.TAG_GRADE;
    public static final String TAG_QUALITY = "FishQuality";
    public static final String TAG_VARIANT = FishItem.TAG_VARIANT;
    public static final String TAG_CATCH_TIME = "CatchTime";
    public static final String TAG_CATCH_BIOME = "CatchBiome";
    public static final String TAG_WATER_DEPTH = "WaterDepth";
    public static final String TAG_BAIT_USED = "BaitUsed";
    public static final String TAG_METHOD = "FishingMethod";
    public static final String TAG_SESSION = "CatchSession";

    /** 没用鱼饵时的记录值。 */
    public static final String NO_BAIT = "none";
    /** 不知道水深时的记录值。 */
    public static final int UNKNOWN_DEPTH = -1;

    private final FishSpecies species;
    private final float weight;
    private final float lengthCm;
    private final FishGrade grade;
    private final FishVariant variant;
    private final long catchTime;
    private final String biome;
    private final int waterDepth;
    private final String baitUsed;
    private final FishingMethod method;
    private final String sessionId;

    public FishCatchData(FishSpecies species, float weight, float lengthCm, FishGrade grade,
                         FishVariant variant, long catchTime, String biome, int waterDepth,
                         String baitUsed, FishingMethod method, String sessionId) {
        this.species = species;
        this.weight = weight;
        this.lengthCm = lengthCm;
        this.grade = grade;
        this.variant = variant;
        this.catchTime = catchTime;
        this.biome = biome == null ? "" : biome;
        this.waterDepth = waterDepth;
        this.baitUsed = baitUsed == null || baitUsed.isEmpty() ? NO_BAIT : baitUsed;
        this.method = method == null ? FishingMethod.ROD_FIGHT : method;
        this.sessionId = sessionId == null ? "" : sessionId;
    }

    public FishSpecies getSpecies() {
        return this.species;
    }

    public float getWeight() {
        return this.weight;
    }

    public float getLengthCm() {
        return this.lengthCm;
    }

    public FishGrade getGrade() {
        return this.grade;
    }

    public FishVariant getVariant() {
        return this.variant;
    }

    public long getCatchTime() {
        return this.catchTime;
    }

    public String getBiome() {
        return this.biome;
    }

    public int getWaterDepth() {
        return this.waterDepth;
    }

    public String getBaitUsed() {
        return this.baitUsed;
    }

    public FishingMethod getMethod() {
        return this.method;
    }

    public String getSessionId() {
        return this.sessionId;
    }

    // ------------------------------------------------------------------
    // 读写
    // ------------------------------------------------------------------

    /** 把这一份数据写到物品 NBT 上（覆盖旧值）。 */
    public void applyTo(ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTag();
        writeTo(tag);
    }

    /** 写到一个（新的或已有的）NBT 里。 */
    public void writeTo(CompoundTag tag) {
        tag.putString(TAG_FISH_ID, TideboundMod.MOD_ID + ":" + this.species.getId());
        tag.putString(TAG_SPECIES, this.species.getId());
        tag.putFloat(TAG_WEIGHT, this.weight);
        tag.putFloat(TAG_LENGTH, this.lengthCm);
        tag.putInt(TAG_GRADE, this.grade.ordinal());
        tag.putString(TAG_QUALITY, this.grade.getId());
        tag.putInt(TAG_VARIANT, this.variant.ordinal());
        tag.putLong(TAG_CATCH_TIME, this.catchTime);
        if (!this.biome.isEmpty()) {
            tag.putString(TAG_CATCH_BIOME, this.biome);
        }
        tag.putInt(TAG_WATER_DEPTH, this.waterDepth);
        tag.putString(TAG_BAIT_USED, this.baitUsed);
        tag.putString(TAG_METHOD, this.method.getId());
        if (!this.sessionId.isEmpty()) {
            tag.putString(TAG_SESSION, this.sessionId);
        }
    }

    /** 从一条鱼上读出来；不是鱼就给 species 兜底的空记录。 */
    public static FishCatchData read(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof FishItem)) {
            return null;
        }
        CompoundTag tag = stack.getOrCreateTag();
        FishSpecies species = FishItem.speciesOf(stack);
        float weight = tag.contains(TAG_WEIGHT) ? tag.getFloat(TAG_WEIGHT) : species.getMinWeight();
        float length = tag.contains(TAG_LENGTH) ? tag.getFloat(TAG_LENGTH) : lengthFor(species, weight);
        FishGrade grade = FishGrade.byIndex(tag.getInt(TAG_GRADE));
        FishVariant variant = FishVariant.byIndex(tag.getInt(TAG_VARIANT));
        return new FishCatchData(species, weight, length, grade, variant,
                tag.getLong(TAG_CATCH_TIME),
                tag.contains(TAG_CATCH_BIOME) ? tag.getString(TAG_CATCH_BIOME) : "",
                tag.contains(TAG_WATER_DEPTH) ? tag.getInt(TAG_WATER_DEPTH) : UNKNOWN_DEPTH,
                tag.contains(TAG_BAIT_USED) ? tag.getString(TAG_BAIT_USED) : NO_BAIT,
                FishingMethod.byId(tag.getString(TAG_METHOD)),
                tag.contains(TAG_SESSION) ? tag.getString(TAG_SESSION) : "");
    }

    /**
     * 按重量推个体长（厘米）。
     *
     * <p>鱼的密度差不多，体长大约跟体重的三次方根成正比，所以用一个系数换算：
     * 0.05 公斤的小鲱鱼约 17 厘米，14 公斤的鲶鱼约 1.1 米，260 公斤的巨兽约 3 米。
     * 这样体长永远落在物种的重量区间里推出来的合理范围内，不会出现「半公斤的鱼一米八」。</p>
     */
    public static float lengthFor(FishSpecies species, float weightKg) {
        float safe = Math.max(0.01F, weightKg);
        float length = 10.0F * (float) Math.cbrt(safe * 100.0D);
        // 稀有的大物种按物种自身的最大体重收一下，免得长成不合理的怪物
        float cap = 10.0F * (float) Math.cbrt(Math.max(0.01F, species.getMaxWeight()) * 100.0D) * 1.7F;
        return Math.round(Math.min(length, Math.max(5.0F, cap)) * 10.0F) / 10.0F;
    }
}
