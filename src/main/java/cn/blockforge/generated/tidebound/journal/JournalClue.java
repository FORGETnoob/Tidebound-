package cn.blockforge.generated.tidebound.journal;

import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 一条线索的内容（r49 新增）。
 *
 * <p>r48 的线索只是物品 NBT 里的几个数字：方向和距离，而且方向是随机摇的 ——
 * 就算那个方向上根本没有沉船。r49 起每条线索都记「<b>它到底指的是什么</b>」：</p>
 *
 * <ul>
 *   <li>{@link Type#SHIPWRECK} / {@link Type#RUINS}：世界结构查询得到的真实坐标；</li>
 *   <li>{@link Type#SCHOOL}：正在进行的鱼群迁徙的目标点与鱼种；</li>
 *   <li>{@link Type#ECOLOGY}：某一种鱼的研究记录（水域、时间、天气、水深全部来自
 *       {@code FishTraits} 和 {@code FishSpecies} 的真实数据）；</li>
 *   <li>{@link Type#STORY}：一段航海日志，没有坐标。</li>
 * </ul>
 *
 * <p>这份数据同时存在于两个地方：物品 NBT（Tooltip 和界面都读它）和玩家追踪状态
 * （{@code ClueTracker}）。两边用同一套读写方法，不会出现「物品上写的是沉船、
 * HUD 上写的是遗迹」。</p>
 */
public record JournalClue(Type type, String variant, @Nullable BlockPos target, String dimension,
                          FishSpecies species, int story, long created) {

    /** 线索类型。{@code target} 表示这一类线索必须指向一个真实坐标。 */
    public enum Type {
        SHIPWRECK("shipwreck", true),
        RUINS("ruins", true),
        SCHOOL("school", true),
        ECOLOGY("ecology", false),
        STORY("story", false),
        RELIC("relic", false);

        private final String id;
        private final boolean needsTarget;

        Type(String id, boolean needsTarget) {
            this.id = id;
            this.needsTarget = needsTarget;
        }

        public String getId() {
            return this.id;
        }

        public boolean needsTarget() {
            return this.needsTarget;
        }

        public String getTranslationKey() {
            return "journal.tidebound.type." + this.id;
        }

        public static Type byId(String id) {
            for (Type type : values()) {
                if (type.id.equals(id)) {
                    return type;
                }
            }
            return STORY;
        }
    }

    // ---- NBT 键 ----
    public static final String TAG_CLUE = "Clue";
    public static final String TAG_VARIANT = "ClueVariant";
    public static final String TAG_X = "ClueX";
    public static final String TAG_Y = "ClueY";
    public static final String TAG_Z = "ClueZ";
    public static final String TAG_DIM = "ClueDim";
    public static final String TAG_SPECIES = "ClueSpecies";
    public static final String TAG_STORY = "ClueStory";
    public static final String TAG_CREATED = "ClueCreated";

    public static JournalClue shipwreck(@Nullable BlockPos target, String dimension, long now) {
        return new JournalClue(Type.SHIPWRECK, "", target, dimension, FishSpecies.SARDINE, 0, now);
    }

    public static JournalClue ruins(@Nullable BlockPos target, String dimension, boolean warm,
                                    long now) {
        return new JournalClue(Type.RUINS, warm ? "warm" : "cold", target, dimension,
                FishSpecies.SARDINE, 0, now);
    }

    public static JournalClue school(@Nullable BlockPos target, String dimension,
                                     FishSpecies species, long now) {
        return new JournalClue(Type.SCHOOL, "", target, dimension, species, 0, now);
    }

    public static JournalClue ecology(FishSpecies species, long now) {
        return new JournalClue(Type.ECOLOGY, "", null, "", species, 0, now);
    }

    public static JournalClue story(int index, long now) {
        return new JournalClue(Type.STORY, "", null, "", FishSpecies.SARDINE,
                Math.floorMod(index, STORY_COUNT), now);
    }

    /** 一共几段故事文本（和语言文件里的 story.0 ~ story.N 对应）。 */
    public static final int STORY_COUNT = 6;

    public boolean hasTarget() {
        return this.target != null && !this.dimension.isEmpty();
    }

    /** 界面标题的翻译键（遗迹按冷/暖分开）。 */
    public String titleKey() {
        if (this.type == Type.RELIC) return "journal.tidebound.relic.title." + this.variant;
        if (this.type == Type.RUINS && !this.variant.isEmpty()) {
            return "journal.tidebound.title.ruins." + this.variant;
        }
        return "journal.tidebound.title." + this.type.getId();
    }

    /** 那句「引文」的翻译键（沿用 r48 已有的 clue.* 键）。 */
    public String clueKey() {
        return "clue.tidebound." + this.type.getId();
    }

    /** 下一步该干什么的提示。 */
    public String hintKey() {
        return "journal.tidebound.hint." + this.type.getId();
    }

    /** HUD 上显示的类型名（全大写那种）。 */
    public String trackKey() {
        if (this.type == Type.RUINS) {
            return "journal.tidebound.track.ruins." + (this.variant.isEmpty() ? "cold" : this.variant);
        }
        return "journal.tidebound.track." + this.type.getId();
    }

    // ------------------------------------------------------------------
    // NBT
    // ------------------------------------------------------------------

    public void writeTo(CompoundTag tag) {
        tag.putString(TAG_CLUE, this.type.getId());
        tag.putString(TAG_VARIANT, this.variant == null ? "" : this.variant);
        if (this.target != null) {
            tag.putInt(TAG_X, this.target.getX());
            tag.putInt(TAG_Y, this.target.getY());
            tag.putInt(TAG_Z, this.target.getZ());
        }
        tag.putString(TAG_DIM, this.dimension == null ? "" : this.dimension);
        tag.putString(TAG_SPECIES, this.species == null ? FishSpecies.SARDINE.getId()
                : this.species.getId());
        tag.putInt(TAG_STORY, this.story);
        tag.putLong(TAG_CREATED, this.created);
    }

    /** 从 NBT 读一条线索；没有任何线索数据的返回 {@code null}。 */
    @Nullable
    public static JournalClue readFrom(CompoundTag tag) {
        if (tag == null || !tag.contains(TAG_CLUE)) {
            return null;
        }
        Type type = Type.byId(tag.getString(TAG_CLUE));
        BlockPos target = null;
        if (tag.contains(TAG_X) && tag.contains(TAG_Y) && tag.contains(TAG_Z)) {
            target = new BlockPos(tag.getInt(TAG_X), tag.getInt(TAG_Y), tag.getInt(TAG_Z));
        }
        String dimension = tag.getString(TAG_DIM);
        FishSpecies species = FishSpecies.byId(tag.getString(TAG_SPECIES));
        // 需要坐标却没有坐标的线索是坏数据（老版本、被改过的存档）：当成没有，别让它指错地方
        if (type.needsTarget() && (target == null || dimension.isEmpty())) {
            return null;
        }
        return new JournalClue(type, tag.getString(TAG_VARIANT), target, dimension, species,
                tag.getInt(TAG_STORY), tag.getLong(TAG_CREATED));
    }

    @Nullable
    public static JournalClue read(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        return readFrom(stack.getTag());
    }
}
