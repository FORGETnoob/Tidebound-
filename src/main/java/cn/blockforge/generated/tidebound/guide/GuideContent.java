package cn.blockforge.generated.tidebound.guide;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.Bait;
import cn.blockforge.generated.tidebound.item.FishRarity;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.network.GuideDataPacket;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 教程书的「目录」：六大分类、每个分类里有什么、每页放几格。
 *
 * <p>数据分两半：</p>
 * <ul>
 *   <li><b>物品清单</b>是按模组真实注册的物品排的（鱼直接从
 *       {@link FishSpecies} 枚举来，所以 55 种一条都不会漏）；</li>
 *   <li><b>配方</b>是从服务端实时发来的真实配方（{@link GuideDataPacket}）。</li>
 * </ul>
 *
 * <p>两者按「产物物品 id」对上。对不上的情况分两种，都不许伪造：</p>
 * <ul>
 *   <li>物品有配方 → 详情页画合成格；</li>
 *   <li>物品没配方 → 按真实获取途径画：钓上来（鱼竿图标）或者只存在于创造栏。
 *       绝不给它编一个合成表。</li>
 * </ul>
 *
 * <p>另外还有一条兜底：如果以后加了新配方，而这里没把它列进任何分类，
 * 它会被自动追加到「加工与其他物品」的最后，并在日志里提示一句 ——
 * 这样「新增配方书里没有」不会悄悄发生。</p>
 */
public final class GuideContent {
    /** 一页最多放几格物品（4 列 × 3 行）。 */
    public static final int PAGE_CAPACITY = 12;

    public enum Category {
        GEAR("gear", "wooden_fishing_rod"),
        BAIT("bait", "professional_lure"),
        FISH("fish", null),
        PROCESS("process", null),
        BOAT("boat", "fishing_boat"),
        MISC("misc", "smoked_fish");

        private final String id;
        private final String iconId;

        Category(String id, String iconId) {
            this.id = id;
            this.iconId = iconId;
        }

        public String getId() {
            return this.id;
        }

        public String getTranslationKey() {
            return "guide.tidebound.category." + this.id;
        }

        /** 侧栏按钮上的小图标；鱼分类用旗鱼，流程分类用原版鱼竿。 */
        public ItemStack icon() {
            return switch (this) {
                case FISH -> new ItemStack(ModItems.FISHES.get(FishSpecies.SWORDFISH).get());
                case PROCESS -> new ItemStack(Items.FISHING_ROD);
                case GEAR -> new ItemStack(ModItems.LEGENDARY_FISHING_ROD.get());
                case BAIT -> new ItemStack(ModItems.PROFESSIONAL_LURE.get());
                case BOAT -> new ItemStack(ModItems.BOAT.get());
                case MISC -> new ItemStack(ModItems.SMOKED_FISH.get());
            };
        }
    }

    /** 这一格画什么。 */
    public enum Kind {
        /** 普通物品：有配方就画配方，没配方就画获取方式。 */
        ITEM,
        /** 一条鱼：画图标、稀有度、水域、钓法。 */
        FISH,
        /** 「从抛竿到上鱼」的六步流程。 */
        PROCESS,
        /** 钓鱼艇的驾驶操作。 */
        BOAT_CONTROLS
    }

    /** 物品没有合成表时，它是怎么来的。 */
    public enum Obtain {
        /** 有合成表。 */
        RECIPE,
        /** 只能钓上来（海草、破渔网、贝壳、锈鱼钩、珍珠）。 */
        FISHING,
        /** 游戏里拿不到，只有创造栏有。 */
        CREATIVE
    }

    /** 一个可翻的条目（一格里的一件东西 / 一条鱼 / 一页流程）。 */
    public static final class Entry {
        private final Category category;
        private final Kind kind;
        private final ItemStack icon;
        private final Component title;
        private final FishSpecies species;
        private final List<GuideRecipe> recipes;
        private final Obtain obtain;
        private final int caught;

        Entry(Category category, Kind kind, ItemStack icon, Component title, FishSpecies species,
              List<GuideRecipe> recipes, Obtain obtain, int caught) {
            this.category = category;
            this.kind = kind;
            this.icon = icon;
            this.title = title;
            this.species = species;
            this.recipes = recipes;
            this.obtain = obtain;
            this.caught = caught;
        }

        public Category getCategory() {
            return this.category;
        }

        public Kind getKind() {
            return this.kind;
        }

        public ItemStack getIcon() {
            return this.icon;
        }

        public Component getTitle() {
            return this.title;
        }

        public FishSpecies getSpecies() {
            return this.species;
        }

        public List<GuideRecipe> getRecipes() {
            return this.recipes;
        }

        public GuideRecipe getRecipe() {
            return this.recipes.isEmpty() ? null : this.recipes.get(0);
        }

        public Obtain getObtain() {
            return this.obtain;
        }

        public int getCaught() {
            return this.caught;
        }

        public boolean hasRecipe() {
            return !this.recipes.isEmpty();
        }
    }

    /** 列表里的「一页」：标题（水域分组 / 分类名）+ 最多 12 个条目。 */
    public record ListPage(Component title, List<Entry> entries) {
    }

    // ---- 物品分类表：这里的 id 必须都是真实注册的物品 ----

    private static final String[] GEAR_IDS = {
            "wooden_fishing_rod", "iron_fishing_rod", "reinforced_fishing_rod",
            "advanced_fishing_rod", "master_fishing_rod", "legendary_fishing_rod",
            "harpoon", "speargun", "heavy_speargun", "oxygen_tank",
            // r71：潜水四件套和活鱼桶以前没进书，玩家在书里找不到（guide_check 报的错）
            "diving_helmet", "diving_suit", "diving_leggings", "diving_boots",
            "live_fish_bucket"
    };

    private static final String[] BAIT_IDS = {
            "bait", "beginner_lure", "standard_lure", "professional_lure", "scientific_lure",
            "hot_dog", "french_fries"
    };

    private static final String[] MISC_IDS = {
            "smoked_fish", "seaweed", "torn_net", "shell", "rusty_hook", "pearl",
            // r71：沉船日志和古代遗物同理，以前书里没有它们
            "shipwreck_log", "ancient_relic"
    };

    // r71：submarine 已随「潜水艇与声呐」一起下架归档，书里不能再列它（点了会显示空气）
    private static final String[] BOAT_IDS = {"fishing_boat"};

    /** 只能钓上来的东西（钓鱼战利品表里真的有它们）。 */
    private static final Set<String> FISHING_ONLY = Set.of("seaweed", "torn_net", "shell", "rusty_hook", "pearl");

    /** 不应该出现在教程书里的物品：书自己、刷怪蛋（创造栏专用，没有获取途径可讲）。 */
    private static final Set<String> EXCLUDED = Set.of("tidebound_guide", "live_fish_spawn_egg", "piranha_spawn_egg");

    private final Map<Category, List<Entry>> entries = new EnumMap<>(Category.class);
    private final Map<Category, List<ListPage>> pages = new EnumMap<>(Category.class);
    private final Map<ResourceLocation, List<GuideRecipe>> recipesByOutput;
    private final int fishFound;
    private final int fishTotal;
    private final int recipeCount;

    private GuideContent(Map<ResourceLocation, List<GuideRecipe>> recipesByOutput, int[] caught) {
        this.recipesByOutput = recipesByOutput;
        this.recipeCount = recipesByOutput.values().stream().mapToInt(List::size).sum();
        Set<ResourceLocation> used = new HashSet<>();

        List<Entry> gear = new ArrayList<>();
        for (String id : GEAR_IDS) {
            addItem(gear, Category.GEAR, id, caught, used);
        }
        this.entries.put(Category.GEAR, gear);

        List<Entry> bait = new ArrayList<>();
        for (String id : BAIT_IDS) {
            addItem(bait, Category.BAIT, id, caught, used);
        }
        this.entries.put(Category.BAIT, bait);

        this.entries.put(Category.FISH, buildFish(caught));
        int found = 0;
        for (int value : caught) {
            if (value > 0) {
                found++;
            }
        }
        this.fishFound = found;
        this.fishTotal = FishSpecies.values().length;

        List<Entry> boat = new ArrayList<>();
        for (String id : BOAT_IDS) {
            addItem(boat, Category.BOAT, id, caught, used);
        }
        boat.add(new Entry(Category.BOAT, Kind.BOAT_CONTROLS, new ItemStack(ModItems.BOAT.get()),
                Component.translatable("guide.tidebound.entry.controls"), null, List.of(), Obtain.CREATIVE, 0));
        this.entries.put(Category.BOAT, boat);

        List<Entry> process = new ArrayList<>();
        process.add(new Entry(Category.PROCESS, Kind.PROCESS, GuideIngredient.stackOf(
                new ResourceLocation("minecraft", "fishing_rod")),
                Component.translatable("guide.tidebound.entry.process"), null, List.of(), Obtain.CREATIVE, 0));
        this.entries.put(Category.PROCESS, process);

        List<Entry> misc = new ArrayList<>();
        for (String id : MISC_IDS) {
            addItem(misc, Category.MISC, id, caught, used);
        }
        // 兜底一：出现了没被上面任何清单收进去的本模组配方产物，就追加到「加工与其他物品」
        for (Map.Entry<ResourceLocation, List<GuideRecipe>> entry : recipesByOutput.entrySet()) {
            ResourceLocation output = entry.getKey();
            if (used.contains(output)) {
                continue;
            }
            if (!TideboundMod.MOD_ID.equals(output.getNamespace())) {
                // 兜底二：本模组的配方，产出的却是原版物品（锈鱼钩 → 铁粒、贝壳 → 骨粉）。
                // 这些也是玩家真能做的事，所以收进杂项；标题写成「材料 → 产物」，
                // 免得和原版同名物品（铁粒、骨粉）的获取方式混在一起。
                misc.add(recycleEntry(entry.getValue()));
                continue;
            }
            if (EXCLUDED.contains(output.getPath())) {
                continue;
            }
            TideboundMod.LOGGER.warn("[Tidebound Guide] 配方产物 {} 没有归类，已追加到「加工与其他物品」", output);
            addItem(misc, Category.MISC, output.getPath(), caught, used);
        }
        this.entries.put(Category.MISC, misc);

        for (Category category : Category.values()) {
            this.pages.put(category, buildPages(category, this.entries.get(category)));
        }
    }

    /** 从服务端发来的数据搭出整本书。 */
    public static GuideContent build(GuideDataPacket packet) {
        Map<ResourceLocation, List<GuideRecipe>> byOutput = new LinkedHashMap<>();
        if (packet != null) {
            for (GuideRecipe recipe : packet.getRecipes()) {
                byOutput.computeIfAbsent(recipe.getOutput(), key -> new ArrayList<>()).add(recipe);
            }
        }
        int total = FishSpecies.values().length;
        int[] caught = new int[total];
        if (packet != null) {
            int[] fromServer = packet.getCaught();
            System.arraycopy(fromServer, 0, caught, 0, Math.min(total, fromServer.length));
        }
        return new GuideContent(byOutput, caught);
    }

    private void addItem(List<Entry> target, Category category, String path, int[] caught,
                         Set<ResourceLocation> used) {
        ResourceLocation id = new ResourceLocation(TideboundMod.MOD_ID, path);
        ItemStack stack = GuideIngredient.stackOf(id);
        if (stack.isEmpty()) {
            TideboundMod.LOGGER.warn("[Tidebound Guide] 物品 {} 不存在，教程书跳过它", id);
            return;
        }
        used.add(id);
        List<GuideRecipe> recipes = this.recipesByOutput.getOrDefault(id, List.of());
        Obtain obtain;
        if (!recipes.isEmpty()) {
            obtain = Obtain.RECIPE;
        } else if (FISHING_ONLY.contains(path)) {
            obtain = Obtain.FISHING;
        } else {
            obtain = Obtain.CREATIVE;
        }
        target.add(new Entry(category, Kind.ITEM, stack, stack.getHoverName(), null, recipes, obtain, 0));
    }

    /** 「本模组材料 → 原版产物」这类回收配方的条目（标题写成「材料 → 产物」）。 */
    private Entry recycleEntry(List<GuideRecipe> recipes) {
        GuideRecipe first = recipes.get(0);
        ItemStack output = first.outputStack();
        Component title = output.getHoverName();
        List<GuideIngredient> materials = first.materialSlots();
        if (!materials.isEmpty()) {
            ItemStack input = materials.get(0).icon();
            if (!input.isEmpty()) {
                title = Component.literal(input.getHoverName().getString()
                        + " → " + output.getHoverName().getString());
            }
        }
        return new Entry(Category.MISC, Kind.ITEM, output, title, null, List.copyOf(recipes),
                Obtain.RECIPE, 0);
    }

    private List<Entry> buildFish(int[] caught) {
        List<Entry> list = new ArrayList<>();
        for (FishSpecies.Ecology ecology : orderedEcologies()) {
            for (FishSpecies species : FishSpecies.values()) {
                if (species.getEcology() != ecology) {
                    continue;
                }
                ItemStack stack = new ItemStack(ModItems.FISHES.get(species).get());
                int count = caught[species.ordinal()];
                list.add(new Entry(Category.FISH, Kind.FISH, stack, FishText.itemName(species, null),
                        species, List.of(), Obtain.FISHING, count));
            }
        }
        return list;
    }

    /** 鱼类按水域分组时的顺序：由浅到深。 */
    public static List<FishSpecies.Ecology> orderedEcologies() {
        return List.of(FishSpecies.Ecology.FRESHWATER, FishSpecies.Ecology.COAST,
                FishSpecies.Ecology.REEF, FishSpecies.Ecology.OCEAN, FishSpecies.Ecology.DEEP,
                FishSpecies.Ecology.ANY);
    }

    private List<ListPage> buildPages(Category category, List<Entry> list) {
        List<ListPage> result = new ArrayList<>();
        if (category != Category.FISH) {
            List<Entry> chunk = new ArrayList<>();
            for (Entry entry : list) {
                chunk.add(entry);
                if (chunk.size() == PAGE_CAPACITY) {
                    result.add(new ListPage(Component.translatable(category.getTranslationKey()), List.copyOf(chunk)));
                    chunk.clear();
                }
            }
            if (!chunk.isEmpty() || list.isEmpty()) {
                result.add(new ListPage(Component.translatable(category.getTranslationKey()), List.copyOf(chunk)));
            }
            return result;
        }
        // 鱼：按水域分页，每个水域从新的一页开始，页标题就是水域名
        for (FishSpecies.Ecology ecology : orderedEcologies()) {
            List<Entry> group = new ArrayList<>();
            for (Entry entry : list) {
                if (entry.getSpecies() != null && entry.getSpecies().getEcology() == ecology) {
                    group.add(entry);
                }
            }
            if (group.isEmpty()) {
                continue;
            }
            Component title = FishText.ecology(ecology);
            for (int start = 0; start < group.size(); start += PAGE_CAPACITY) {
                int end = Math.min(group.size(), start + PAGE_CAPACITY);
                result.add(new ListPage(title, List.copyOf(group.subList(start, end))));
            }
        }
        if (result.isEmpty()) {
            result.add(new ListPage(Component.translatable(category.getTranslationKey()), List.of()));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public List<Entry> entries(Category category) {
        return this.entries.getOrDefault(category, List.of());
    }

    public List<ListPage> pages(Category category) {
        return this.pages.getOrDefault(category, List.of());
    }

    public int getFishFound() {
        return this.fishFound;
    }

    public int getFishTotal() {
        return this.fishTotal;
    }

    public int getRecipeCount() {
        return this.recipeCount;
    }

    /** 每种饵在哪些水域是「偏好饵」（来自 {@link Bait#forSpecies} 这张真表）。 */
    public List<FishSpecies.Ecology> preferredEcologies(String baitItemId) {
        Set<FishSpecies.Ecology> found = new LinkedHashSet<>();
        for (FishSpecies species : FishSpecies.values()) {
            if (Bait.forSpecies(species).getItemId().equals(baitItemId)) {
                found.add(species.getEcology());
            }
        }
        return List.copyOf(found);
    }

    /** 这条鱼偏好哪种饵。 */
    public static Bait baitOf(FishSpecies species) {
        return Bait.forSpecies(species);
    }

    /** 稀有度对应的颜色（画小色块用）。 */
    public static int rarityColor(FishRarity rarity) {
        Integer color = rarity.getColor().getColor();
        return color == null ? 0xFFAAAAAA : 0xFF000000 | color;
    }

    /** 调试用：书的概况。 */
    public String summary() {
        StringBuilder builder = new StringBuilder();
        for (Category category : Category.values()) {
            builder.append(String.format(Locale.ROOT, "%s=%d/%d ", category.getId(),
                    entries(category).size(), pages(category).size()));
        }
        return builder.append("recipes=").append(this.recipeCount)
                .append(" fish=").append(this.fishFound).append('/').append(this.fishTotal).toString();
    }
}
