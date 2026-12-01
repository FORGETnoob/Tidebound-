package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.advancement.TideboundAdvancements;
import cn.blockforge.generated.tidebound.codex.Codex;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.data.PlayerFishingData;
import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.fish.FishCatchFactory;
import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.item.FishGrade;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.RodTier;
import cn.blockforge.generated.tidebound.network.CatchFeedPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 「钓上来一条鱼」之后的全部收尾工作，只在一个地方做。
 *
 * <p>顺序是固定的，不要打乱：</p>
 * <ol>
 *   <li>按物种数据库造鱼（重量、体长、品质、变种都在这一步定）；</li>
 *   <li>补上水域信息（生物群系、水深、鱼饵、钓法）；</li>
 *   <li>记图鉴 / 统计；</li>
 *   <li>把这条鱼交回去 —— 由调用方决定它怎么到玩家手上；</li>
 *   <li>发提示：聊天栏一句话 + 屏幕上滑出的捕获卡片 + 音效 + 水花轨迹。</li>
 * </ol>
 *
 * <p><b>第 4 步是重点：这里不把鱼塞进背包。</b>抛竿钓上来的鱼必须走
 * {@link ReelFlight} —— 在鱼漂位置生成真正的物品实体、甩向玩家、由原版拾取系统捡起来。
 * 鱼叉和活鱼被打死这种「手上没有鱼漂」的捕获，落到玩家脚边由他自己捡。</p>
 */
public final class FishingRewardManager {
    private FishingRewardManager() {
    }

    /**
     * 造一条鱼并记好账，返回要发给玩家的那条鱼（<b>不</b>放进背包）。
     *
     * @param hookPos  浮漂的位置，用来画水花轨迹和水深；没有浮漂就传玩家脚下
     * @param baitUsed 用掉的鱼饵物品 id；没用就传 {@code null}
     * @return 造好的鱼；因为防重复被拒绝时返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack grantCatch(ServerPlayer player, FishingSession session, FishSpecies species,
                                       int gradeBonus, float luck, FishingMethod method,
                                       BlockPos hookPos, String baitUsed) {
        return grantCatch(player, session, species, gradeBonus, luck, method, hookPos, baitUsed, null);
    }

    /**
     * r68：多带一个「这一竿用的什么鱼竿」的版本，成就「装备升级 / 钓有所成」要靠它。
     *
     * <p>鱼竿档次只用来填成就条件，不影响这条鱼本身的重量、品质或任何数值 ——
     * 数值仍然只有 {@code gradeBonus} / {@code luck} 两个入参决定。</p>
     */
    public static ItemStack grantCatch(ServerPlayer player, FishingSession session, FishSpecies species,
                                       int gradeBonus, float luck, FishingMethod method,
                                       BlockPos hookPos, String baitUsed, RodTier rod) {
        if (player == null || species == null || !player.isAlive()) {
            return ItemStack.EMPTY;
        }
        ServerLevel level = (ServerLevel) player.level();
        ItemStack fish = FishCatchFactory.create(species, level.getRandom(), gradeBonus, luck);
        BlockPos pos = hookPos == null ? player.blockPosition() : hookPos;
        FishCatchFactory.enrich(fish, level, pos, method, baitUsed);
        return prepare(player, session, fish, pos, rod);
    }

    /**
     * 已经造好的鱼走这条：记账、弹卡片，然后把鱼原样交回去。
     *
     * <p>一场钓鱼会话只能过这道闸一次，所以图鉴、统计都不会加两遍。</p>
     */
    public static ItemStack prepare(ServerPlayer player, FishingSession session, ItemStack fish, BlockPos pos) {
        return prepare(player, session, fish, pos, null);
    }

    /** 同上，多带一个鱼竿档次（只喂给成就条件，不参与任何数值计算）。 */
    public static ItemStack prepare(ServerPlayer player, FishingSession session, ItemStack fish, BlockPos pos,
                                    RodTier rod) {
        if (player == null || fish == null || fish.isEmpty() || !(fish.getItem() instanceof FishItem)) {
            return ItemStack.EMPTY;
        }
        FishingSession actual = session == null
                ? FishingSession.beginAnonymous(player, FishingMethod.ROD_FIGHT) : session;
        if (actual.isDelivered() || !actual.claimDelivery()) {
            // 这一场已经记过账了：图鉴、统计都别再记一遍
            return ItemStack.EMPTY;
        }
        fish.getOrCreateTag().putString(FishCatchData.TAG_SESSION, actual.getId().toString());

        // 图鉴里是不是第一次见到这种鱼 —— 要在记录之前判断
        FishSpecies species = FishItem.speciesOf(fish);
        boolean newRecord = Codex.count(player, species) == 0;

        Codex.record(player, fish);
        player.awardStat(Stats.FISH_CAUGHT, 1);
        PlayerFishingData.countCaught(player, 1);

        // r68：成就系统在全模组唯一的捕获闸门后面接一下（只读已经记好的账，不发任何奖励）
        TideboundAdvancements.onFishCaught(player, species, fish,
                PlayerFishingData.totalCaught(player), rod);

        feedback(player, fish, pos == null ? player.blockPosition() : pos, newRecord);
        return fish;
    }

    /**
     * 兜底：飞行实在起不来的时候，把鱼掉在玩家脚边，保证东西不丢。
     */
    public static void fallback(ServerPlayer player, ItemStack fish) {
        if (fish == null || fish.isEmpty()) {
            return;
        }
        CatchDeliveryManager.deliverFallback(player, fish);
    }

    // ------------------------------------------------------------------
    // 反馈
    // ------------------------------------------------------------------

    private static void feedback(ServerPlayer player, ItemStack fish, BlockPos pos, boolean newRecord) {
        ServerLevel level = (ServerLevel) player.level();
        FishCatchData data = FishCatchData.read(fish);
        if (data == null) {
            return;
        }
        FishGrade grade = data.getGrade();
        FishSpecies species = FishItem.speciesOf(fish);
        Component name = FishText.itemName(species, FishItem.getVariant(fish));
        Component gradeName = FishText.grade(grade);

        // r71：利维坦的「传奇捕获」整段演出走这里 —— 全模组只有本方法算「真的钓上来了」，
        // 而且 prepare() 开头已经用 claimDelivery() 保证一场会话只过一次闸。
        // 物品生成、拾取、命令给鱼、战利品箱都不经过这里，所以都不会触发。
        boolean legendary = LeviathanEvent.isLeviathan(species);
        if (legendary) {
            LeviathanEvent.onCaught(player, fish);
        } else {
            // 聊天栏留一条记录：名字、多重、多长、什么品质
            player.displayClientMessage(Component.translatable("message.tidebound.catch_delivered",
                    name, String.format(Locale.ROOT, "%.2f", data.getWeight()),
                    String.format(Locale.ROOT, "%.1f", data.getLengthCm()), gradeName)
                    .withStyle(ChatFormatting.WHITE), false);
        }

        // 屏幕上的捕获卡片
        ModNetwork.sendCatchFeed(player, CatchFeedPacket.of(fish, data, newRecord));

        // 音效 + 从水面拖到玩家身上的水花轨迹（只是粒子，地上不会留东西）
        if (!legendary) {
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                    0.5F, 1.4F);
        }
        Vec3 from = Vec3.atCenterOf(pos).add(0.0D, 0.2D, 0.0D);
        Vec3 to = player.getEyePosition();
        for (int i = 0; i <= 10; i++) {
            Vec3 point = from.lerp(to, i / 10.0D);
            level.sendParticles(ParticleTypes.SPLASH, point.x, point.y, point.z,
                    1, 0.05D, 0.05D, 0.05D, 0.02D);
        }
        level.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 8, 0.2D, 0.1D, 0.2D, 0.02D);
    }

    /** 杂货之类（不是鱼）的发放：不进图鉴，掉在玩家脚边。 */
    public static void deliverJunk(ServerPlayer player, List<ItemStack> junk) {
        if (junk == null || junk.isEmpty()) {
            return;
        }
        CatchDeliveryManager.deliverChecked(player, new ArrayList<>(junk));
    }
}
