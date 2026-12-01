package cn.blockforge.generated.tidebound.advancement;

import cn.blockforge.generated.tidebound.ruin.RuinKind;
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
 * 「真的发现了一处水下遗迹」的触发器。
 *
 * <p>遗迹发现这一件事本来就有权威记录：{@code journal.RuinDiscoveries} 会在玩家
 * <b>走进遗迹范围 / 打开遗迹箱子</b> 时，把这次发现写进玩家的线索列表里。
 * 这里只是在「写进去」的那一行顺手通知成就系统，不去另做一套扫描，
 * 也不看客户端显示状态。</p>
 *
 * <p>JSON 写法：{@code "conditions": {"kind": "sunken_merchant_ship"}}，
 * 三种值分别是沉没商船、深海研究站、古代沉没神殿（见 {@link RuinKind}）。</p>
 */
public final class RuinFoundTrigger extends SimpleCriterionTrigger<RuinFoundTrigger.Instance> {
    private final ResourceLocation id;

    public RuinFoundTrigger(ResourceLocation id) {
        this.id = id;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        String raw = GsonHelper.getAsString(json, "kind", "");
        if (raw.isEmpty()) {
            throw new JsonSyntaxException("ruin_found criterion needs a 'kind'");
        }
        for (RuinKind kind : RuinKind.values()) {
            if (kind.getSerializedName().equals(raw)) {
                return new Instance(this.id, player, kind);
            }
        }
        throw new JsonSyntaxException("Unknown ruin kind in advancement: " + raw);
    }

    /** 玩家刚刚在 {@link RuinKind} 这一类遗迹上推进了发现进度。 */
    void fire(ServerPlayer player, RuinKind kind) {
        this.trigger(player, instance -> instance.kind() == kind);
    }

    /** 一条「发现了某一类遗迹」的条件。 */
    public static final class Instance extends AbstractCriterionTriggerInstance {
        private final RuinKind kind;

        Instance(ResourceLocation criterion, ContextAwarePredicate player, RuinKind kind) {
            super(criterion, player);
            this.kind = kind;
        }

        RuinKind kind() {
            return this.kind;
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            json.addProperty("kind", this.kind.getSerializedName());
            return json;
        }
    }
}
