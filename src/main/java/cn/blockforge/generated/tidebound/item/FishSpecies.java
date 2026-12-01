package cn.blockforge.generated.tidebound.item;

/**
 * 鱼的种类。重量区间、稀有度、挣扎力度、喜欢的水域全部在这里定。
 *
 * <p><b>枚举顺序是存档兼容锚点，不能动。</b>物品 id 就是这里的 {@code id}，
 * 新增鱼种一律追加到末尾。</p>
 *
 * <p>r32 起，鱼不再属于某座「剧情岛」，而是属于一类自然水域（{@link Ecology}）：
 * 河流湖泊、海岸、珊瑚礁、外海、深海。玩家在哪个生物群系、水有多深，
 * 决定这一竿能碰上什么鱼 —— 这就是「水域探索」的动力来源。</p>
 */
public enum FishSpecies {
    // ---- 第一批：早期就有的远洋通用鱼（老存档兼容，顺序不要动）----
    SARDINE("sardine", FishRarity.COMMON, 0.05F, 0.45F, 1, 0.2F, 0.55F, 20, Ecology.COAST, false, 0xB9C6CE),
    MACKEREL("mackerel", FishRarity.COMMON, 0.25F, 1.8F, 2, 0.3F, 0.7F, 26, Ecology.OCEAN, false, 0x4E7A8A),
    RIVER_BASS("river_bass", FishRarity.COMMON, 0.4F, 2.6F, 2, 0.4F, 0.8F, 30, Ecology.FRESHWATER, false, 0x6E8B3D),
    EEL("eel", FishRarity.UNCOMMON, 0.8F, 6.5F, 3, 0.5F, 1.0F, 34, Ecology.FRESHWATER, false, 0x4A4A38),
    TUNA("tuna", FishRarity.UNCOMMON, 4.0F, 28.0F, 4, 0.6F, 1.35F, 48, Ecology.OCEAN, false, 0x2F5D7C),
    SWORDFISH("swordfish", FishRarity.RARE, 15.0F, 72.0F, 5, 0.8F, 1.8F, 66, Ecology.OCEAN, false, 0x3B4A5A),
    HAMMERHEAD("hammerhead", FishRarity.LEGENDARY, 30.0F, 150.0F, 6, 0.8F, 2.4F, 92, Ecology.OCEAN, false, 0x6B7B86),
    LEVIATHAN("leviathan", FishRarity.BOSS, 60.0F, 260.0F, 8, 1.0F, 3.3F, 150, Ecology.DEEP, false, 0x1B2A3A),
    HERRING("herring", FishRarity.COMMON, 0.1F, 0.9F, 1, 0.2F, 0.6F, 22, Ecology.COAST, false, 0xA8C4D4),
    CARP("carp", FishRarity.COMMON, 0.6F, 4.5F, 2, 0.35F, 0.85F, 30, Ecology.FRESHWATER, false, 0x9A7B4F),
    SALMON("salmon", FishRarity.UNCOMMON, 1.5F, 9.0F, 3, 0.6F, 1.1F, 38, Ecology.FRESHWATER, false, 0xC96A5A),
    CATFISH("catfish", FishRarity.UNCOMMON, 2.0F, 14.0F, 3, 0.5F, 1.2F, 44, Ecology.FRESHWATER, false, 0x5C5140),
    PIKE("pike", FishRarity.RARE, 3.0F, 16.0F, 3, 0.5F, 1.55F, 52, Ecology.FRESHWATER, false, 0x6E7A46),
    PUFFER("puffer", FishRarity.RARE, 0.5F, 3.5F, 2, 0.3F, 1.5F, 40, Ecology.REEF, false, 0xD9B45A),
    SNAPPER("snapper", FishRarity.RARE, 2.5F, 18.0F, 4, 0.6F, 1.6F, 50, Ecology.REEF, false, 0xC05A4A),
    ELECTRIC_EEL("electric_eel", FishRarity.EPIC, 3.0F, 22.0F, 4, 0.6F, 2.0F, 60, Ecology.DEEP, true, 0x7E6BD6),
    GIANT_CARP("giant_carp", FishRarity.EPIC, 25.0F, 95.0F, 6, 0.8F, 2.1F, 84, Ecology.FRESHWATER, false, 0x7C6435),
    GOLDEN_FISH("golden_fish", FishRarity.EPIC, 0.2F, 1.2F, 2, 0.4F, 1.7F, 36, Ecology.FRESHWATER, false, 0xE8B33A),
    SHADOW_FISH("shadow_fish", FishRarity.LEGENDARY, 8.0F, 40.0F, 4, 0.7F, 2.3F, 70, Ecology.DEEP, true, 0x2B2B3C),
    CRYSTAL_FISH("crystal_fish", FishRarity.LEGENDARY, 2.0F, 12.0F, 3, 0.6F, 2.2F, 58, Ecology.DEEP, false, 0x8AD6E8),
    ANCIENT_FISH("ancient_fish", FishRarity.MYTHICAL, 45.0F, 190.0F, 7, 1.0F, 2.9F, 120, Ecology.DEEP, true, 0x6E5B8A),

    // ---- 甲壳类：海岸 ----
    BROWN_CRAB("brown_crab", FishRarity.COMMON, 0.3F, 1.2F, 2, 0.3F, 0.7F, 24,
            Ecology.COAST, false, 0x8B5A2B),
    SHRIMP("shrimp", FishRarity.COMMON, 0.05F, 0.3F, 1, 0.2F, 0.5F, 18,
            Ecology.COAST, false, 0xF0A090),
    ROCK_CRAB("rock_crab", FishRarity.UNCOMMON, 0.4F, 1.6F, 2, 0.35F, 0.85F, 30,
            Ecology.COAST, false, 0x9A4B3B),
    LOBSTER("lobster", FishRarity.UNCOMMON, 0.6F, 2.4F, 3, 0.4F, 1.0F, 36,
            Ecology.OCEAN, false, 0xC0392B),

    // ---- 淡水：河流、湖泊、沼泽 ----
    GAR("gar", FishRarity.COMMON, 2.0F, 9.0F, 3, 0.4F, 1.1F, 40,
            Ecology.FRESHWATER, false, 0x6B7A4A),
    COD("cod", FishRarity.COMMON, 0.5F, 4.0F, 2, 0.3F, 0.7F, 26,
            Ecology.OCEAN, false, 0xB08D57),
    PIRANHA_FISH("piranha_fish", FishRarity.COMMON, 0.3F, 1.5F, 2, 0.3F, 1.2F, 32,
            Ecology.FRESHWATER, false, 0xB33B3B),
    TRIGGERFISH("triggerfish", FishRarity.UNCOMMON, 0.4F, 2.0F, 2, 0.35F, 1.0F, 34,
            Ecology.REEF, false, 0xE6A23C),
    GOBY("goby", FishRarity.COMMON, 0.05F, 0.4F, 1, 0.2F, 0.6F, 20,
            Ecology.COAST, false, 0x9E7B4F),
    GOLDFISH("goldfish", FishRarity.UNCOMMON, 0.1F, 0.5F, 1, 0.25F, 0.7F, 22,
            Ecology.FRESHWATER, false, 0xFFB300),
    PERCH("perch", FishRarity.COMMON, 0.3F, 1.4F, 2, 0.3F, 0.8F, 28,
            Ecology.FRESHWATER, false, 0x7FA650),
    SUNFISH("sunfish", FishRarity.RARE, 3.0F, 14.0F, 3, 0.5F, 1.5F, 60,
            Ecology.FRESHWATER, false, 0xF2C94C),
    OLD_PIKE("old_pike", FishRarity.EPIC, 8.0F, 30.0F, 4, 0.6F, 2.0F, 76,
            Ecology.FRESHWATER, false, 0x4A5D23),

    // ---- 珊瑚礁：温暖浅海 ----
    BLUEGILL("bluegill", FishRarity.COMMON, 0.2F, 1.0F, 2, 0.3F, 0.8F, 28,
            Ecology.FRESHWATER, false, 0x3A6EA5),
    YELLOW_BOXFISH("yellow_boxfish", FishRarity.UNCOMMON, 0.4F, 2.2F, 2, 0.35F, 1.0F, 32,
            Ecology.REEF, false, 0xF4D03F),
    ANGELFISH("angelfish", FishRarity.UNCOMMON, 0.2F, 1.2F, 2, 0.3F, 0.9F, 30,
            Ecology.REEF, false, 0xE8DAEF),
    NEEDLEFISH("needlefish", FishRarity.COMMON, 0.5F, 3.0F, 2, 0.3F, 1.0F, 34,
            Ecology.REEF, false, 0x52BE80),
    SEA_URCHIN("sea_urchin", FishRarity.COMMON, 0.1F, 0.5F, 1, 0.2F, 0.6F, 18,
            Ecology.OCEAN, false, 0x6C3483),
    CLOWNFISH("clownfish", FishRarity.UNCOMMON, 0.1F, 0.6F, 1, 0.25F, 0.8F, 24,
            Ecology.REEF, false, 0xE67E22),
    SEAHORSE("seahorse", FishRarity.RARE, 0.05F, 0.3F, 1, 0.2F, 0.7F, 22,
            Ecology.REEF, false, 0xF5B041),
    BOWLFISH("bowlfish", FishRarity.RARE, 0.3F, 1.5F, 2, 0.3F, 0.9F, 30,
            Ecology.REEF, false, 0xAF7AC5),

    // ---- 外海：专业级海鱼 ----
    SENGARAT("sengarat", FishRarity.COMMON, 0.8F, 4.0F, 2, 0.3F, 1.0F, 34,
            Ecology.FRESHWATER, false, 0x8E6E53),
    TIGERFISH("tigerfish", FishRarity.UNCOMMON, 1.0F, 5.0F, 3, 0.4F, 1.2F, 44,
            Ecology.FRESHWATER, false, 0xD4AC0D),
    PARROTFISH("parrotfish", FishRarity.UNCOMMON, 0.5F, 3.0F, 2, 0.35F, 1.0F, 36,
            Ecology.REEF, false, 0x1ABC9C),
    HALIBUT("halibut", FishRarity.RARE, 3.0F, 15.0F, 4, 0.5F, 1.4F, 56,
            Ecology.OCEAN, false, 0xAAB7B8),
    FLYING_FISH("flying_fish", FishRarity.UNCOMMON, 0.2F, 1.0F, 1, 0.25F, 0.9F, 30,
            Ecology.OCEAN, false, 0x5DADE2),
    VOXEL_FISH("voxel_fish", FishRarity.RARE, 0.5F, 2.0F, 2, 0.3F, 1.2F, 40,
            Ecology.REEF, false, 0x2ECC71),
    DRIPPER("dripper", FishRarity.RARE, 0.8F, 3.0F, 2, 0.3F, 1.3F, 44,
            Ecology.DEEP, false, 0xE74C3C),

    // ---- 深海：越深越怪 ----
    STONEFISH("stonefish", FishRarity.UNCOMMON, 1.0F, 5.0F, 3, 0.4F, 1.2F, 46,
            Ecology.REEF, false, 0x7F8C8D),
    BLOBFISH("blobfish", FishRarity.RARE, 2.0F, 8.0F, 3, 0.4F, 1.3F, 50,
            Ecology.DEEP, false, 0xF5CBA7),
    ANGLERFISH("anglerfish", FishRarity.RARE, 1.0F, 6.0F, 3, 0.4F, 1.4F, 52,
            Ecology.DEEP, false, 0x2C3E50),
    OARFISH("oarfish", FishRarity.EPIC, 10.0F, 50.0F, 5, 0.6F, 2.0F, 80,
            Ecology.DEEP, false, 0xC0C0C0),
    SUPERDWARF_FISH("superdwarf_fish", FishRarity.EPIC, 0.05F, 0.3F, 2, 0.3F, 1.0F, 30,
            Ecology.DEEP, false, 0x9B59B6),
    GOBLIN_SHARK("goblin_shark", FishRarity.LEGENDARY, 20.0F, 80.0F, 6, 0.7F, 2.4F, 100,
            Ecology.DEEP, false, 0x7D3C98);

    /** 鱼喜欢待在哪种自然水域。 */
    public enum Ecology {
        /** 河流、湖泊、沼泽。 */
        FRESHWATER("freshwater"),
        /** 海岸、沙滩前那一带浅水。 */
        COAST("coast"),
        /** 珊瑚礁、温暖浅海。 */
        REEF("reef"),
        /** 外海：不算浅也不算深，金枪鱼和鲨鱼的世界。 */
        OCEAN("ocean"),
        /** 深海：往下十格以上都是水的地方。 */
        DEEP("deep"),
        /** 哪儿都能活（留给以后的特殊鱼）。 */
        ANY("any");

        private final String id;

        Ecology(String id) {
            this.id = id;
        }

        public String getId() {
            return this.id;
        }

        public String getTranslationKey() {
            return "ecology.tidebound." + this.id;
        }

        public static Ecology byId(String id) {
            for (Ecology ecology : values()) {
                if (ecology.id.equals(id)) {
                    return ecology;
                }
            }
            return COAST;
        }
    }

    /** 鱼喜欢待的水深。 */
    public enum Habitat {
        /** 浅水：岸边、礁石附近。 */
        SHALLOW,
        /** 深水：得抛远一点、下潜一点。 */
        DEEP,
        /** 哪儿都有。 */
        ANY
    }

    private final String id;
    private final FishRarity rarity;
    private final float minWeight;
    private final float maxWeight;
    private final int nutrition;
    private final float saturation;
    private final float pull;
    private final float stamina;
    private final Ecology ecology;
    private final boolean nightOnly;
    /** 物品图标的染色，白表示不染。 */
    private final int tint;

    FishSpecies(String id, FishRarity rarity, float minWeight, float maxWeight, int nutrition, float saturation,
                float pull, float stamina, Ecology ecology, boolean nightOnly, int tint) {
        this.id = id;
        this.rarity = rarity;
        this.minWeight = minWeight;
        this.maxWeight = maxWeight;
        this.nutrition = nutrition;
        this.saturation = saturation;
        this.pull = pull;
        this.stamina = stamina;
        this.ecology = ecology;
        this.nightOnly = nightOnly;
        this.tint = tint;
    }

    public String getId() {
        return this.id;
    }

    public FishRarity getRarity() {
        return this.rarity;
    }

    public float getMinWeight() {
        return this.minWeight;
    }

    public float getMaxWeight() {
        return this.maxWeight;
    }

    public int getNutrition() {
        return this.nutrition;
    }

    public float getSaturation() {
        return this.saturation;
    }

    /** 每 tick 往水里拽多大力气。 */
    public float getPull() {
        return this.pull;
    }

    /** 这条鱼有多少体力可以耗。 */
    public float getStamina() {
        return this.stamina;
    }

    /** 它属于哪一类自然水域。 */
    public Ecology getEcology() {
        return this.ecology;
    }

    public boolean isNightOnly() {
        return this.nightOnly;
    }

    public int getTint() {
        return this.tint;
    }

    /** 深水鱼还是浅水鱼，由水域推出来（筛池子用）。 */
    public Habitat getHabitat() {
        return switch (this.ecology) {
            case DEEP -> Habitat.DEEP;
            case FRESHWATER, COAST, REEF -> Habitat.SHALLOW;
            default -> Habitat.ANY;
        };
    }

    /** 越大越难搞：决定它在海里刷新时的稀有度和活体血量。 */
    public float getDifficulty() {
        return (float) ordinal() / (values().length - 1);
    }

    /** 名字的翻译键。 */
    public String getTranslationKey() {
        return "item.tidebound." + this.id;
    }

    /** 按 id 找鱼种，找不到返回沙丁鱼（老存档兜底）。 */
    public static FishSpecies byId(String id) {
        if (id != null) {
            for (FishSpecies species : values()) {
                if (species.id.equals(id)) {
                    return species;
                }
            }
        }
        return SARDINE;
    }
}
