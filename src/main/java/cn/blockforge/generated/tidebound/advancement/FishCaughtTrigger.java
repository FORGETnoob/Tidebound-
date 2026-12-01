package cn.blockforge.generated.tidebound.advancement;

import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.RodTier;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * 「真的钓上来一条鱼」的触发器 —— 整套成就里最重要的一条。
 *
 * <p>它只在 {@code FishingRewardManager.prepare} 里调用一次。那个方法是全模组
 * <b>唯一</b>的捕获结算闸门：一场钓鱼会话只能过一次，鱼叉捡鱼、物品复制、命令给的鱼、
 * 从箱子里翻出来的鱼都到不了这里。所以拿这条触发器做成就，天然满足
 * 「不能靠拾取 / 生成物品冒充捕获」。</p>
 *
 * <p>可选条件（都写在 {@code "conditions"} 里，不写就是不限）：</p>
 * <ul>
 *   <li>{@code "species": "leviathan"} —— 必须是这一种鱼（用注册 id，大小写敏感）；</li>
 *   <li>{@code "min_total": 100} —— 这一竿之后累计渔获至少这么多；</li>
 *   <li>{@code "bait": true} —— 这一竿<b>确实用掉了鱼饵</b>（鱼 NBT 里的 BaitUsed 不是 none）；</li>
 *   <li>{@code "min_rod": "advanced"} —— 用这一档或更好的鱼竿钓上来的（档次按 {@link RodTier} 顺序比较）；</li>
 *   <li>{@code "ecology": "reef"} —— 这条鱼属于哪片水域（r71，用来做「钓遍四片水」那颗成就）。</li>
 * </ul>
 */
public final class FishCaughtTrigger extends SimpleCriterionTrigger<FishCaughtTrigger.Instance> {
    private final ResourceLocation id;

    public FishCaughtTrigger(ResourceLocation id) {
        this.id = id;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new Instance(this.id, player,
                GsonHelper.getAsString(json, "species", ""),
                GsonHelper.getAsInt(json, "min_total", 0),
                GsonHelper.getAsBoolean(json, "bait", false),
                parseRod(GsonHelper.getAsString(json, "min_rod", "")),
                parseEcology(GsonHelper.getAsString(json, "ecology", "")));
    }

    private static RodTier parseRod(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        for (RodTier tier : RodTier.values()) {
            if (tier.getId().equals(raw)) {
                return tier;
            }
        }
        // 写错了要在加载数据包时就炸出来，不能悄悄当成「不限」，否则成就门槛会失踪
        throw new JsonSyntaxException("Unknown fishing rod tier in advancement: " + raw);
    }

    /** 把 {@code "reef"} 这种写法的水域解析成枚举；写错了加载时就报错，不悄悄放宽条件。 */
    private static FishSpecies.Ecology parseEcology(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        for (FishSpecies.Ecology ecology : FishSpecies.Ecology.values()) {
            if (ecology.getId().equals(raw)) {
                return ecology;
            }
        }
        throw new JsonSyntaxException("Unknown water zone in advancement: " + raw);
    }

    /**
     * 一次真实捕获结算完成之后调用。
     *
     * @param totalCaught 这一竿之后的累计渔获数（含这一条）
     * @param baitUsed    鱼 NBT 里记录的鱼饵 id；没用鱼饵是 {@link FishCatchData#NO_BAIT}
     * @param rod         这一竿用的鱼竿档次；拿不到就传 {@code null}
     */
    void fire(ServerPlayer player, FishSpecies species, int totalCaught, String baitUsed, RodTier rod) {
        String bait = baitUsed == null || baitUsed.isEmpty() ? FishCatchData.NO_BAIT : baitUsed;
        this.trigger(player, instance -> instance.matches(species, totalCaught, bait, rod));
    }

    /** 一条具体的「钓上某种鱼」的条件。 */
    public static final class Instance extends AbstractCriterionTriggerInstance {
        private final String species;
        private final int minTotal;
        private final boolean bait;
        private final RodTier minRod;
        private final FishSpecies.Ecology ecology;

        Instance(ResourceLocation criterion, ContextAwarePredicate player, String species, int minTotal,
                 boolean bait, RodTier minRod, FishSpecies.Ecology ecology) {
            super(criterion, player);
            this.species = species == null ? "" : species;
            this.minTotal = minTotal;
            this.bait = bait;
            this.minRod = minRod;
            this.ecology = ecology;
        }

        boolean matches(FishSpecies caught, int totalCaught, String baitUsed, RodTier rod) {
            if (caught == null) {
                return false;
            }
            if (!this.species.isEmpty() && !this.species.equals(caught.getId())) {
                return false;
            }
            if (totalCaught < this.minTotal) {
                return false;
            }
            if (this.bait && FishCatchData.NO_BAIT.equals(baitUsed)) {
                return false;
            }
            // r71：水域条件 —— 「深海钓到过的鱼」和「河里钓到过的鱼」是两颗不同的格子
            if (this.ecology != null && caught.getEcology() != this.ecology) {
                return false;
            }
            return this.minRod == null || rod != null && rod.ordinal() >= this.minRod.ordinal();
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            if (!this.species.isEmpty()) {
                json.addProperty("species", this.species);
            }
            if (this.minTotal > 0) {
                json.addProperty("min_total", this.minTotal);
            }
            if (this.bait) {
                json.addProperty("bait", true);
            }
            if (this.minRod != null) {
                json.addProperty("min_rod", this.minRod.getId());
            }
            if (this.ecology != null) {
                json.addProperty("ecology", this.ecology.getId());
            }
            return json;
        }
    }
}
