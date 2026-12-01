package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.fish.FishCatchData;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.FishVariant;
import cn.blockforge.generated.tidebound.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * r71：利维坦的「传奇捕获」演出。全部在服务端跑，客户端只按包里那一位置位来画。
 *
 * <p>概率不在这里定 —— 0.8% 的抽取仍然只有 {@code FishDrops.roll} 一处
 * （见 {@link cn.blockforge.generated.tidebound.item.FishDrops#LEVIATHAN_CHANCE}），
 * 而且只在「最终鱼种选择」那一步抽一次。这个类只负责：<b>已经确定是利维坦之后</b>，
 * 让这一竿从咬钩到入护都跟普通鱼不一样。</p>
 *
 * <p>四段演出：</p>
 * <ol>
 *   <li><b>咬钩</b>（{@link #onBite}）：一记 2.4 秒的低频闷响 + 水面下沉，不报名字；</li>
 *   <li><b>搏斗</b>（{@link #onFightTick}）：每 5 秒一次低鸣，鱼竿弯得更狠、抖得更凶；</li>
 *   <li><b>出水</b>（{@link #onCaught}）：3.2 秒的低频涌 + 三声钟，亮出名字；</li>
 *   <li><b>广播</b>：多人服务器全服一行，单人模式只提示本人。</li>
 * </ol>
 *
 * <p><b>只认真实捕获。</b>入口只有一个：{@code FishingRewardManager.prepare} ——
 * 那是全模组唯一的「这条鱼真的进了玩家手里」的闸门，而且一场会话只能过闸一次。
 * 物品生成、掉落拾取、命令给鱼、战利品箱都不经过那里，所以都不会触发传奇演出。</p>
 */
public final class LeviathanEvent {
    /** 搏斗中低鸣的间隔（tick）。5 秒一次，比心跳慢，不会吵。 */
    private static final int STRAIN_INTERVAL = 100;

    private LeviathanEvent() {
    }

    /** 是不是利维坦。整个模组只认这一种鱼，别处再写第二份判断就容易漏。 */
    public static boolean isLeviathan(FishSpecies species) {
        return species == FishSpecies.LEVIATHAN;
    }

    // ------------------------------------------------------------------
    // 1. 咬钩：只给「很大」这一个信息，不给名字
    // ------------------------------------------------------------------

    /**
     * 浮漂沉下去的那一刻。普通鱼是「噗」一声，利维坦是一记从水底传上来的闷响。
     *
     * <p>提示语刻意写得含糊（「水下有东西在动，而且很大」）：玩家这时候还不知道
     * 自己钓到了什么，只知道自己摊上事了。</p>
     */
    public static void onBite(ServerLevel level, ServerPlayer player, Vec3 hookPos) {
        if (level == null || hookPos == null) {
            return;
        }
        level.playSound(null, net.minecraft.core.BlockPos.containing(hookPos), ModSounds.FISHING_LEVIATHAN_BITE.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        // 水面往下塌一下：浮漂周围一圈水花，比普通咬钩大三倍
        level.sendParticles(ParticleTypes.SPLASH, hookPos.x, hookPos.y + 0.1D, hookPos.z,
                28, 0.45D, 0.12D, 0.45D, 0.02D);
        level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, hookPos.x, hookPos.y - 0.4D, hookPos.z,
                16, 0.30D, 0.30D, 0.30D, 0.01D);
        if (player != null) {
            player.displayClientMessage(Component.translatable("event.tidebound.leviathan_bite")
                    .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), true);
        }
    }

    // ------------------------------------------------------------------
    // 2. 搏斗：低鸣 + 更明显的受力
    // ------------------------------------------------------------------

    /**
     * 搏斗中每 tick 问一次，按固定节拍放低鸣。
     *
     * <p>节拍由这一场的 tick 数决定（不存额外状态），所以重登、卡帧都不会打乱。</p>
     */
    public static void onFightTick(ServerPlayer player, Vec3 hookPos, int fightTicks) {
        if (player == null || hookPos == null || fightTicks <= 0) {
            return;
        }
        if (fightTicks % STRAIN_INTERVAL != 0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        level.playSound(null, net.minecraft.core.BlockPos.containing(hookPos),
                ModSounds.FISHING_LEVIATHAN_STRAIN.get(), SoundSource.PLAYERS, 0.75F, 1.0F);
        level.sendParticles(ParticleTypes.BUBBLE, hookPos.x, hookPos.y + 0.1D, hookPos.z,
                12, 0.35D, 0.10D, 0.35D, 0.02D);
    }

    // ------------------------------------------------------------------
    // 3. 出水：名字、重量、长度，加上音效和广播
    // ------------------------------------------------------------------

    /**
     * 利维坦真的被拖上来了。
     *
     * <p>调用点必须已经在服务端、并且已经过了「这一场真的钓到了」的闸门
     * （{@code FishingRewardManager.prepare} 里的 {@code claimDelivery()}）。
     * 断线、脱钩、超时都走不到这里。</p>
     *
     * @param fish 这条利维坦的物品（读重量和体长用）
     */
    public static void onCaught(ServerPlayer player, ItemStack fish) {
        if (player == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        FishCatchData data = fish == null || fish.isEmpty() ? null : FishCatchData.read(fish);
        Component name = FishText.itemName(FishSpecies.LEVIATHAN,
                data == null ? FishVariant.NORMAL : data.getVariant());
        String weight = String.format(Locale.ROOT, "%.2f", data == null ? 0.0F : data.getWeight());
        String length = String.format(Locale.ROOT, "%.1f", data == null ? 0.0F : data.getLengthCm());

        // 音效：脚下一记低频涌（全服可听的范围），耳边再叠一层
        level.playSound(null, player.blockPosition(), ModSounds.FISHING_LEVIATHAN_CATCH.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        // 粒子：一圈向上炸开的水柱 + 深海色的光
        for (int i = 0; i < 3; i++) {
            level.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + 1.0D + i * 0.4D,
                    player.getZ(), 20, 0.7D, 0.25D, 0.7D, 0.10D);
        }
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2D, player.getZ(),
                24, 0.5D, 0.8D, 0.5D, 0.06D);

        // 本人的那一行：名字 + 重量 + 体长，暗红加粗（BOSS 的稀有度色）
        player.displayClientMessage(Component.translatable("event.tidebound.leviathan_caught",
                        name.copy().withStyle(ChatFormatting.BOLD), weight, length)
                .withStyle(ChatFormatting.DARK_RED), false);

        String angler = player.getGameProfile().getName();
        MinecraftServer server = player.server;
        if (server != null && server.getPlayerCount() > 1) {
            // 多人：全服一行。别的玩家完全不知道你干了件多了不起的事，那这个 0.8% 就白抽了
            Component broadcast = Component.translatable("event.tidebound.leviathan_broadcast",
                            Component.literal(angler).withStyle(ChatFormatting.AQUA),
                            name.copy().withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
                    .withStyle(ChatFormatting.GOLD);
            server.getPlayerList().broadcastSystemMessage(broadcast, false);
            TideboundMod.LOGGER.info("[leviathan] {} caught the leviathan ({} kg, {} cm)",
                    angler, weight, length);
        } else {
            // 单人：只有自己看得到，不用广播
            player.displayClientMessage(Component.translatable("event.tidebound.leviathan_solo",
                            name.copy().withStyle(ChatFormatting.BOLD))
                    .withStyle(ChatFormatting.GOLD), false);
        }
    }

    // ------------------------------------------------------------------
    // 4. 逃掉
    // ------------------------------------------------------------------

    /**
     * 断线、脱钩、超时。给一句收尾，同样<b>不报名字</b> —— 没钓上来就不该知道是什么。
     */
    public static void onLost(ServerPlayer player) {
        if (player == null) {
            return;
        }
        player.displayClientMessage(Component.translatable("event.tidebound.leviathan_lost")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), false);
        player.serverLevel().playSound(null, player.blockPosition(),
                ModSounds.FISHING_LEVIATHAN_STRAIN.get(), SoundSource.PLAYERS, 0.45F, 0.7F);
    }
}
