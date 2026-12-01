package cn.blockforge.generated.tidebound.advancement;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.resources.ResourceLocation;

/**
 * Tidebound 自己的成就触发器，全部在模组构造时注册进原版触发表
 * （{@link CriteriaTriggers#register}），注册时机早于任何数据包加载，
 * 所以 advancement JSON 里直接写 {@code tidebound:xxx} 就能被解析到。
 *
 * <p>为什么不全用原版触发器：原版没有一个能表达「钓上来的是哪一条鱼」「累计第几条」
 * 「潜了多深」。原版已有的能力仍然照用 —— 比如「第一竿」「海底遗珍」用的就是
 * 原版 {@code minecraft:inventory_changed}，根节点用的是 {@code minecraft:tick}。</p>
 *
 * <p>注册只做一次；{@link #register()} 可以被反复调用（成就相关的工具方法都会先调它一次，
 * 免得以后有人在世界加载之后才碰触发器）。</p>
 */
public final class TideboundTriggers {
    private static boolean registered;

    /** 一条真实的鱼进了玩家手里（唯一闸门：FishingRewardManager.prepare）。 */
    static FishCaughtTrigger FISH_CAUGHT;
    /** 图鉴里已经见过多少种鱼。 */
    static CountTrigger SPECIES_COUNT;
    /** 打完多少场自定义搏鱼（只有 CAUGHT 结算才加）。 */
    static CountTrigger FIGHTS_WON;
    /** 发现了一处哪一类水下遗迹。 */
    static RuinFoundTrigger RUIN_FOUND;
    /** 玩家本人潜进深水区。 */
    static SimpleEventTrigger DEEP_WATER;
    /** 在深海钓上一头巨物。 */
    static SimpleEventTrigger ABYSS;

    private TideboundTriggers() {
    }

    /** 注册全部触发器。重复调用无副作用。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        FISH_CAUGHT = CriteriaTriggers.register(new FishCaughtTrigger(TideboundMod.id("fish_caught")));
        SPECIES_COUNT = CriteriaTriggers.register(new CountTrigger(TideboundMod.id("species_count")));
        FIGHTS_WON = CriteriaTriggers.register(new CountTrigger(TideboundMod.id("fights_won")));
        RUIN_FOUND = CriteriaTriggers.register(new RuinFoundTrigger(TideboundMod.id("ruin_found")));
        DEEP_WATER = CriteriaTriggers.register(new SimpleEventTrigger(TideboundMod.id("deep_water")));
        ABYSS = CriteriaTriggers.register(new SimpleEventTrigger(TideboundMod.id("abyss")));
        TideboundMod.LOGGER.info("[advancement] registered " + ids().length + " Tidebound criteria triggers");
    }

    /** 所有自定义触发器 id，校验脚本和调试用。 */
    public static ResourceLocation[] ids() {
        return new ResourceLocation[]{
                TideboundMod.id("fish_caught"), TideboundMod.id("species_count"),
                TideboundMod.id("fights_won"), TideboundMod.id("ruin_found"),
                TideboundMod.id("deep_water"), TideboundMod.id("abyss")
        };
    }
}
