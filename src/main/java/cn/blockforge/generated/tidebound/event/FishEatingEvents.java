package cn.blockforge.generated.tidebound.event;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.client.FishTextProbe;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 吃鱼路径的可追踪日志（<b>默认关闭</b>，用 {@code /tidebound textdebug} 开）。
 *
 * <p>为什么要有这个：玩家报「吃鱼时出现乱码」，但原版吃食物这条路上
 * <b>根本不显示任何文字</b> —— 不弹提示、不发聊天栏，只有音效和饥饿值变化。
 * 所以真出问题只可能是「玩家看到的某个 Component 本身有问题」，
 * 而那个 Component 只会出现在物品名、tooltip、捕获卡片、聊天栏提示里。
 * 这个日志把这几处依赖的东西一次列清楚，对着日志就能判断是哪一条坏了：</p>
 *
 * <ul>
 *   <li>物品注册 ID、翻译键、物品名（Component 拍平后的结果）；</li>
 *   <li>客户端当前语言，以及客户端语言包里到底有没有这条键；</li>
 *   <li>营养值、饱和度（吃下去恢复多少）；</li>
 *   <li>是否带自定义 NBT、是否用了动态拼出来的稀有度/品级/变种键；</li>
 *   <li>这次食用有没有发送任何文本（当前实现：没有，也不该有）。</li>
 * </ul>
 *
 * <p>日志只写进 {@code logs/latest.log}，<b>不会</b>给玩家发任何游戏内消息。</p>
 */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class FishEatingEvents {
    /** 开关是全局的，默认关；调试完记得再执行一次关掉。 */
    private static volatile boolean debugEnabled;

    private FishEatingEvents() {
    }

    /** 切换开关，返回切换后的状态。 */
    public static boolean toggleDebug(CommandSourceStack source) {
        debugEnabled = !debugEnabled;
        TideboundMod.LOGGER.info("[潮汐纪行] 吃鱼文本日志 {}", debugEnabled ? "开启" : "关闭");
        if (debugEnabled && source.getEntity() instanceof ServerPlayer player) {
            TideboundMod.LOGGER.info("[潮汐纪行] 由 {} 开启；之后再吃一条鱼就会输出明细", player.getName().getString());
        }
        return debugEnabled;
    }

    public static boolean isDebugEnabled() {
        return debugEnabled;
    }

    @SubscribeEvent
    public static void onStartUsing(LivingEntityUseItemEvent.Start event) {
        log("开始食用", event.getItem(), event.getEntity());
    }

    @SubscribeEvent
    public static void onFinishedUsing(LivingEntityUseItemEvent.Finish event) {
        log("食用完成", event.getItem(), event.getEntity());
    }

    private static void log(String stage, ItemStack stack, LivingEntity entity) {
        if (!debugEnabled || stack == null || !(stack.getItem() instanceof FishItem fish)) {
            return;
        }
        FishSpecies species = fish.getSpecies();
        String key = species.getTranslationKey();
        FoodProperties food = stack.getFoodProperties(entity);
        String clientInfo = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                () -> () -> FishTextProbe.describe(key));
        TideboundMod.LOGGER.info(
                "[吃鱼排查] {} | 物品ID={} | 翻译键={} | 物品名={} | {} | 营养={} 饱和度={} | "
                        + "自定义NBT={} | 动态键 稀有度={} 品级={} 变种={} | 翻译键在服务端={} | "
                        + "自动消息=无 | 端={}",
                stage,
                ForgeRegistries.ITEMS.getKey(stack.getItem()),
                key,
                FishText.flatten(stack.getHoverName()),
                clientInfo == null ? "语言=服务端" : clientInfo,
                food == null ? "无" : food.getNutrition(),
                food == null ? "无" : food.getSaturationModifier(),
                stack.hasTag() ? "有" : "无",
                FishText.flatten(FishText.rarity(species.getRarity())),
                FishText.flatten(FishText.grade(FishItem.getGrade(stack))),
                FishText.flatten(FishText.variant(FishItem.getVariant(stack))),
                FishText.exists(key) ? "是" : "否",
                entity != null && entity.level().isClientSide ? "客户端" : "服务端");
    }
}
