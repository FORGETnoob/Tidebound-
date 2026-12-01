package cn.blockforge.generated.tidebound.advancement;

import com.google.gson.JsonObject;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * 「累计到多少」的计数器触发器。
 *
 * <p>Minecraft 原版的触发条件不带计数器，所以门槛类成就（累计钓 25 / 100 / 500 条、
 * 完成 10 场搏鱼、图鉴里有 N 种鱼）都要自己比一次数字。</p>
 *
 * <p>数字从哪儿来是<b>服务端已有的账本</b>，不是记在成就里的：</p>
 * <ul>
 *   <li>累计渔获 —— {@code PlayerFishingData.totalCaught}（每场有效捕获 +1）；</li>
 *   <li>搏鱼场次 —— {@code PlayerFishingData.fightsWon}（只在 CAUGHT 结算 +1）；</li>
 *   <li>鱼类种数 —— {@code Codex.discovered}（图鉴里 Count &gt; 0 的鱼种数）。</li>
 * </ul>
 *
 * <p>JSON 写法：{@code "conditions": {"min": 25}}。</p>
 */
public final class CountTrigger extends SimpleCriterionTrigger<CountTrigger.Instance> {
    private final ResourceLocation id;

    public CountTrigger(ResourceLocation id) {
        this.id = id;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new Instance(this.id, player, GsonHelper.getAsInt(json, "min", 1));
    }

    /** @param count 服务端账本上的当前累计值 */
    void fire(ServerPlayer player, int count) {
        this.trigger(player, instance -> count >= instance.min());
    }

    /** 一条「累计值 ≥ min」的条件实例。 */
    public static final class Instance extends AbstractCriterionTriggerInstance {
        private final int min;

        Instance(ResourceLocation criterion, ContextAwarePredicate player, int min) {
            super(criterion, player);
            this.min = min;
        }

        int min() {
            return this.min;
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            json.addProperty("min", this.min);
            return json;
        }
    }
}
