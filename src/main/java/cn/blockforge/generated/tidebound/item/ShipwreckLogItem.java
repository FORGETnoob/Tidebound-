package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.fishing.FishingWorldEventManager;
import cn.blockforge.generated.tidebound.journal.ClueTracker;
import cn.blockforge.generated.tidebound.journal.JournalClue;
import cn.blockforge.generated.tidebound.journal.JournalFactory;
import cn.blockforge.generated.tidebound.network.JournalPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 沉船日志 / 海域记录：漂流瓶里最主要的「线索」。
 *
 * <p>它<b>不是</b>藏宝图。日志可能写着「往东大约两百格有一艘沉船」，
 * 也可能只是某个人最后说的几句话、或者某一种鱼的研究记录。
 * 线索内容由 {@link JournalFactory} 生成，坐标来自真实的结构查询或正在发生的鱼群迁徙。</p>
 *
 * <h2>r49：右键真的能读了</h2>
 * <ul>
 *   <li>普通右键：服务端把线索发给客户端，客户端翻开 {@code JournalScreen}；</li>
 *   <li>潜行 + 右键：直接在 HUD 上<b>追踪 / 取消追踪</b>这条线索（不用开界面）；</li>
 *   <li>对着方块右键也一样能读（{@link #useOn} 走的是同一个方法）。</li>
 * </ul>
 * <p>所有文字都在语言文件里，客户端按玩家自己的语言显示；日记本身不消耗、不叠放。</p>
 */
public class ShipwreckLogItem extends Item {
    /** 生成时记下的「大致方位 / 距离」，用来画 Tooltip（Tooltip 拿不到玩家位置）。 */
    public static final String TAG_DIR = "Dir";
    public static final String TAG_DIST = "Dist";

    public ShipwreckLogItem(Properties properties) {
        super(properties);
    }

    /**
     * 造一份漂流瓶里的日志。
     *
     * @param player 捞到它的玩家
     * @param pos    出水的位置，结构线索从这里开始找
     */
    public static ItemStack create(RandomSource random, ServerLevel level, ServerPlayer player,
                                   BlockPos pos) {
        ItemStack stack = JournalFactory.create(level, player, pos);
        JournalClue clue = JournalClue.read(stack);
        CompoundTag tag = stack.getOrCreateTag();
        if (clue != null && clue.hasTarget()) {
            // 存方向编号而不是已经翻译好的文字：客户端用什么语言就显示什么语言
            tag.putInt(TAG_DIR, FishingWorldEventManager.directionIndex(pos, clue.target()));
            tag.putInt(TAG_DIST, FishingWorldEventManager.blocksAway(pos, clue.target()));
        }
        return stack;
    }

    // ------------------------------------------------------------------
    // 右键阅读
    // ------------------------------------------------------------------

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            // 客户端只做「已处理」的预测，真正的逻辑在服务端
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        JournalClue clue = JournalClue.read(stack);
        if (clue == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.tidebound.clue_unreadable")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.pass(stack);
        }
        if (player.isShiftKeyDown()) {
            // 潜行右键：不打开界面，直接切换追踪
            ClueTracker.toggle(serverPlayer, clue);
        } else {
            if (clue.type() == JournalClue.Type.RELIC && !clue.variant().equals("merchant")) {
                cn.blockforge.generated.tidebound.codex.Codex.observeClue(serverPlayer, clue.species());
            }
            ClueTracker.remember(serverPlayer, clue);
            ModNetwork.sendJournal(serverPlayer, new JournalPacket(clue,
                    ClueTracker.isTracking(serverPlayer, clue)));
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.PLAYERS, 0.8F, 1.1F);
        }
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    /** 对着方块右键：同样打开日记（需求里明确要求的这一条）。 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        InteractionResultHolder<ItemStack> result = use(context.getLevel(), player, context.getHand());
        return result.getResult().consumesAction()
                ? InteractionResult.sidedSuccess(context.getLevel().isClientSide)
                : InteractionResult.PASS;
    }

    // ------------------------------------------------------------------
    // 显示
    // ------------------------------------------------------------------

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.tidebound.shipwreck_log");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag tag = stack.getTag();
        JournalClue clue = JournalClue.read(stack);
        if (tag == null || clue == null) {
            tooltip.add(Component.translatable("tooltip.tidebound.shipwreck_log.hint")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable(clue.titleKey()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(clue.clueKey()).withStyle(ChatFormatting.GRAY));
        if (tag.contains(TAG_DIR)) {
            String key = FishingWorldEventManager.DIRECTION_KEYS[
                    Math.floorMod(tag.getInt(TAG_DIR), 8)];
            tooltip.add(Component.translatable("tooltip.tidebound.shipwreck_log.dir",
                            Component.translatable("dir.tidebound." + key), tag.getInt(TAG_DIST))
                    .withStyle(ChatFormatting.AQUA));
        }
        if (clue.type() == JournalClue.Type.ECOLOGY || clue.type() == JournalClue.Type.SCHOOL) {
            tooltip.add(Component.translatable("tooltip.tidebound.shipwreck_log.species",
                            FishText.itemColored(clue.species()))
                    .withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.tidebound.shipwreck_log.read")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("tooltip.tidebound.shipwreck_log.track")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** 故事线索带附魔光效，一眼能看出这封是「有内容的日志」。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        JournalClue clue = JournalClue.read(stack);
        return clue != null && clue.type() == JournalClue.Type.STORY;
    }
}
