package cn.blockforge.generated.tidebound.advancement;

import com.google.gson.JsonObject;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 「某件事发生过一次」的触发器：没有附加条件，JSON 里只写 {@code {"trigger": "..."}}。
 *
 * <p>用来接那些游戏里已经有明确「那一刻」的事件：玩家真正潜到深水里、
 * 潜水艇探照灯真的亮起来、深海里上了一条巨物。服务端在事件发生的那一行调用
 * {@link #fire}，客户端不参与任何判断。</p>
 */
public final class SimpleEventTrigger extends SimpleCriterionTrigger<SimpleEventTrigger.Instance> {
    private final ResourceLocation id;

    public SimpleEventTrigger(ResourceLocation id) {
        this.id = id;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new Instance(this.id, player);
    }

    /** 事件已经真实发生：通知所有正在听这个触发器的玩家进度。 */
    void fire(ServerPlayer player) {
        this.trigger(player, instance -> true);
    }

    /** 一条「发生过」的条件实例；没有额外字段。 */
    public static final class Instance extends AbstractCriterionTriggerInstance {
        Instance(ResourceLocation criterion, ContextAwarePredicate player) {
            super(criterion, player);
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            return super.serializeToJson(context);
        }
    }
}
