package cn.blockforge.generated.tidebound.fish;

/**
 * 这条鱼是用什么办法弄上来的。
 *
 * <p>以后做「品质受捕获方式影响」「研究系统统计各钓法」都要用到这个字段，
 * 所以从第一条鱼开始就记进物品 NBT，不留到以后再补。</p>
 */
public enum FishingMethod {
    /** 模组自己的搏鱼：抛竿 → 咬钩 → 控张力收线。 */
    ROD_FIGHT("rod_fight"),
    /** 原版鱼竿直接钓上来的（没有拉扯环节）。 */
    VANILLA_ROD("vanilla_rod"),
    /** 鱼叉枪。 */
    SPEARGUN("speargun"),
    /** 手持鱼叉戳上来的。 */
    HARPOON("harpoon"),
    /** 其它方式（例如活鱼被打死）。 */
    HAND("hand");

    private final String id;

    FishingMethod(String id) {
        this.id = id;
    }

    public String getId() {
        return this.id;
    }

    public String getTranslationKey() {
        return "method.tidebound." + this.id;
    }

    /** 存档里读 id，认不出来就当成搏鱼。 */
    public static FishingMethod byId(String id) {
        if (id != null) {
            for (FishingMethod method : values()) {
                if (method.id.equals(id)) {
                    return method;
                }
            }
        }
        return ROD_FIGHT;
    }
}
