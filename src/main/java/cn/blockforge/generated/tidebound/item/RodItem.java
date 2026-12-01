package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.fishing.FishingFight;
import cn.blockforge.generated.tidebound.fishing.ReelFlight;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 一根有档次的鱼竿。除了耐久和外观，真正的差别在钓鱼小游戏的数值上，
 * 具体数字全在 {@link RodTier} 里。
 */
public class RodItem extends FishingRodItem {
    private final RodTier tier;
    /** 物品名。蟹竿这类「档位一样但名字不一样」的竿子用得上。 */
    private final String nameKey;

    public RodItem(RodTier tier, Properties properties) {
        this(tier, properties, tier.getTranslationKey());
    }

    public RodItem(RodTier tier, Properties properties, String nameKey) {
        super(properties.durability(tier.getDurability()));
        this.tier = tier;
        this.nameKey = nameKey;
    }

    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        return net.minecraft.network.chat.Component.translatable(this.nameKey);
    }

    public RodTier getTier() {
        return this.tier;
    }

    /** 手上这根东西是哪一档；原版鱼竿算第一个档次。 */
    public static RodTier tierOf(ItemStack stack) {
        if (stack.getItem() instanceof RodItem rod) {
            return rod.getTier();
        }
        if (stack.is(Items.FISHING_ROD)) {
            return RodTier.VANILLA;
        }
        return null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // 右键有四种意思：收线、提竿、收竿、抛竿。前三种全部由我们接管，
        // 只有「手上根本没有这一竿」的时候才交给原版去抛。
        //
        // r59：多出来的「收竿」这一档是必须的。r58 之前，等咬钩的时候右键会直接落到
        // 原版 FishingRodItem#use → FishingHook#retrieve()：鱼钩被原版收掉，走
        // ItemFishedEvent 给一份鱼（我们在事件里换成了模组鱼），但整场搏鱼被跳过了。
        // 玩家看到的就是「原版钓鱼、没有 HUD、没有拉线」—— 这是自定义体验消失的直接入口。
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (FishingFight.isFighting(serverPlayer)) {
                // r61：不再主动广播挥臂动作，右键只负责收线
                FishingFight.reel(serverPlayer, hand);
                return InteractionResultHolder.success(player.getItemInHand(hand));
            }
            if (ReelFlight.isReeling(serverPlayer)) {
                // 鱼获正在飞回来：这一下右键什么也别做，别让原版把鱼漂收掉
                return InteractionResultHolder.success(player.getItemInHand(hand));
            }
            if (FishingFight.isBiting(serverPlayer)) {
                FishingFight.start(serverPlayer, hand);
                return InteractionResultHolder.success(player.getItemInHand(hand));
            }
            if (FishingFight.ownsCast(serverPlayer, hand)) {
                // 还在等咬钩：右击 = 我们自己的收竿（不扣饵，也绝不走原版收竿）
                FishingFight.yank(serverPlayer, hand);
                return InteractionResultHolder.success(player.getItemInHand(hand));
            }
        }
        boolean casting = player.fishing == null;
        InteractionResultHolder<ItemStack> result = super.use(level, player, hand);
        if (casting && player instanceof ServerPlayer serverPlayer && player.fishing != null) {
            FishingFight.onCast(serverPlayer, player.fishing, hand);
            float power = this.tier.getCastPower();
            net.minecraft.world.entity.projectile.FishingHook hook = player.fishing;
            hook.setDeltaMovement(hook.getDeltaMovement().scale(power));
        }
        return result;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairMaterial) {
        return repairMaterial.is(Items.STRING) || super.isValidRepairItem(stack, repairMaterial);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ChatFormatting color = this.tier.getColor();
        tooltip.add(Component.translatable("tooltip.tidebound.rod_tier",
                Component.translatable(this.tier.getTranslationKey()).withStyle(color))
                .withStyle(ChatFormatting.GRAY));
        // 每条属性都带一根十格条：不看数字也能一眼看出两把竿差多少。
        tooltip.add(stat("tooltip.tidebound.rod_cast", ratio(this.tier.getCastPower(), 0.85F, 1.65F),
                percent(this.tier.getCastPower()), color));
        tooltip.add(stat("tooltip.tidebound.rod_reel", ratio(this.tier.getReelSpeed(), 0.80F, 1.90F),
                percent(this.tier.getReelSpeed()), color));
        tooltip.add(stat("tooltip.tidebound.rod_control", ratio(this.tier.getBandWidth(), 24.0F, 64.0F),
                percent(this.tier.getControl() + 0.85F), color));
        tooltip.add(stat("tooltip.tidebound.rod_hook", ratio(this.tier.getHookStability(), 0.0F, 0.35F),
                percent(this.tier.getHookStability()), color));
        tooltip.add(stat("tooltip.tidebound.rod_fight", ratio(this.tier.getPullResist(), 0.9F, 1.7F),
                percent(this.tier.getPullResist()), color));
        tooltip.add(stat("tooltip.tidebound.rod_luck", ratio(this.tier.getLuck(), 0.0F, 0.6F),
                percent(this.tier.getLuck()), color));
        tooltip.add(Component.translatable("tooltip.tidebound.rod_range",
                Component.translatable(this.tier.getRangeKey()))
                .withStyle(ChatFormatting.DARK_GRAY));
        if (this.tier == RodTier.LEGENDARY) {
            tooltip.add(Component.translatable("tooltip.tidebound.rod_special.legendary")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    private static Component stat(String key, float ratio, String value, ChatFormatting color) {
        return Component.translatable(key, bar(ratio, color), Component.literal(value))
                .withStyle(ChatFormatting.GRAY);
    }

    /** 十格条：▮ 表示已填，▯ 表示空。 */
    private static Component bar(float ratio, ChatFormatting color) {
        int filled = Math.max(0, Math.min(10, Math.round(ratio * 10.0F)));
        StringBuilder builder = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            builder.append(i < filled ? '\u25AE' : '\u25AF');
        }
        return Component.literal(builder.toString()).withStyle(color);
    }

    private static float ratio(float value, float min, float max) {
        if (max <= min) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, (value - min) / (max - min)));
    }

    private static String percent(float value) {
        return Math.round(value * 100.0F) + "%";
    }
}
