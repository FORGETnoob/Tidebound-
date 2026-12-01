package cn.blockforge.generated.tidebound.item;

import cn.blockforge.generated.tidebound.aquarium.AquariumManager;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import cn.blockforge.generated.tidebound.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.particles.ParticleTypes;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * 活鱼运输桶（r48 加入，r49 重写交互）。
 *
 * <p>玩家拿着空桶右键水里的活鱼 → 鱼被装进桶里；拿着装满的桶右键水面 → 鱼被放回去，桶空出来。
 * 桶里存的是物种 + 体重 + 品级 + 变种，放出来还是同一条鱼。</p>
 *
 * <h2>r49 为什么重写</h2>
 * <p>r48 只有 {@link #interactLivingEntity} 一个入口，玩家实测「右键鱼没反应」。这条调用链
 * 在 1.20.1 里其实很长（客户端 {@code Player.interactOn} → 实体 {@code Entity.interact} →
 * {@code Mob.mobInteract} → 物品 {@code ItemStack.interactLivingEntity}），中间任何一环
 * 返回「已处理」都会让物品那一环直接跑不到。r49 的做法是：</p>
 * <ol>
 *   <li>捕获逻辑收进 <b>唯一一个</b> {@link #captureFish} 方法；</li>
 *   <li>{@link LiveFishEntity#mobInteract} 里先接一次（实体自己的入口，最靠前、最可靠）；</li>
 *   <li>{@link #interactLivingEntity} 保留为兼容入口，调用的还是同一个方法；</li>
 *   <li>两条入口共用 {@code captured} 标记，同一次右键绝不会抓两次。</li>
 * </ol>
 *
 * <h2>为什么不会复制鱼 / 不会丢鱼</h2>
 * <ul>
 *   <li>捕获：先构造「装满的桶」，<b>确认能交到玩家手上</b>，成功之后才 {@code discard()} 水里那条鱼；</li>
 *   <li>空桶就在手里时，装鱼桶直接替换这一格（原版 {@code ItemUtils.createFilledResult} 的口径），
 *       所以背包满了也能装回去，不会出现「鱼没了桶也没了」；</li>
 *   <li>放出：只有 {@code addFreshEntity} 成功才清空桶；生成失败、水不够、位置被方块占住都保持原样。</li>
 * </ul>
 */
public class LiveFishBucketItem extends Item {
    public static final String TAG_SPECIES = "BucketSpecies";
    public static final String TAG_WEIGHT = "BucketWeight";
    public static final String TAG_VARIANT = "BucketVariant";
    public static final String TAG_GRADE = "BucketGrade";

    /** 提示语的玩家冷却（tick）：右键连着点不会刷屏。 */
    private static final String TAG_MSG_TICK = "BucketMsgTick";
    private static final int MESSAGE_COOLDOWN = 25;

    /** 一次捕获的结果。界面和提示都按这个分派。 */
    public enum CaptureResult {
        /** 装进去了。 */
        SUCCESS,
        /** 目标不是活鱼。 */
        NOT_FISH,
        /** 手上不是空的活鱼桶（满桶、别的物品）。 */
        BUCKET_NOT_EMPTY,
        /** 鱼已经死了 / 已经被抓走 / 正在被别的流程处理。 */
        FISH_GONE,
        /** 装好的桶没地方放（理论上不会出现，兜底用）。 */
        NO_SPACE
    }

    public LiveFishBucketItem(Properties properties) {
        super(properties);
    }

    // ------------------------------------------------------------------
    // 物品状态
    // ------------------------------------------------------------------

    /** 桶是空的吗。 */
    public static boolean isEmptyBucket(ItemStack stack) {
        return stack == null || !stack.is(ModItems.LIVE_FISH_BUCKET.get())
                || !stack.hasTag() || stack.getTag() == null
                || !stack.getTag().contains(TAG_SPECIES);
    }

    /** 桶里是什么鱼（空桶返回 null）。 */
    @Nullable
    public static FishSpecies speciesOf(ItemStack stack) {
        if (isEmptyBucket(stack)) {
            return null;
        }
        return FishSpecies.byId(stack.getTag().getString(TAG_SPECIES));
    }

    /** 自然刷出来、没有个体数据时的体重（按物种区间摇一个）。 */
    private static float defaultWeight(LiveFishEntity fish) {
        FishSpecies species = fish.getFishSpecies();
        float min = species.getMinWeight();
        float max = species.getMaxWeight();
        return Math.round((min + fish.getRandom().nextFloat() * (max - min)) * 100.0F) / 100.0F;
    }

    /** 这条鱼要写进桶里的体重：有个人数据就用它自己的，没有才现摇。 */
    public static float weightOf(LiveFishEntity fish) {
        return fish.hasCatchData() ? fish.caughtWeight() : defaultWeight(fish);
    }

    /** 造一个装满的桶（不负责交付，也不负责删鱼）。 */
    private static ItemStack filledBucket(ItemStack empty, LiveFishEntity fish) {
        ItemStack filled = new ItemStack(ModItems.LIVE_FISH_BUCKET.get());
        CompoundTag tag = filled.getOrCreateTag();
        tag.putString(TAG_SPECIES, fish.getFishSpecies().getId());
        tag.putFloat(TAG_WEIGHT, weightOf(fish));
        tag.putInt(TAG_GRADE, fish.caughtGrade().ordinal());
        tag.putInt(TAG_VARIANT, fish.caughtVariant().ordinal());
        // 桶本身不堆叠，这里取 1 保险（拿在手里的桶本来就是 1 个）
        filled.setCount(Math.max(1, Math.min(1, empty.getCount())));
        return filled;
    }

    /**
     * 把装满的桶交给玩家。
     *
     * <p>手里的那一格直接换掉 —— 所以背包满不影响；万一不是从手里来的（别的模组/命令），
     * 退回到塞背包，塞不进去就返回 {@code false}，调用方<b>不要</b>删鱼。</p>
     */
    private static boolean deliver(Player player, InteractionHand hand, ItemStack held, ItemStack filled) {
        ItemStack inHand = player.getItemInHand(hand);
        if (inHand == held || ItemStack.isSameItemSameTags(inHand, held)) {
            player.setItemInHand(hand, filled);
            return true;
        }
        if (player.getInventory().add(filled)) {
            if (held.getCount() <= 1) {
                held.setCount(0);
            } else {
                held.shrink(1);
            }
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 抓鱼（唯一入口，两个交互点都走它）
    // ------------------------------------------------------------------

    /**
     * 把一条活鱼装进桶里。
     *
     * @param player 捕鱼的玩家
     * @param hand   拿着桶的那只手
     * @param stack  那只手上的物品（必须是活鱼桶）
     * @param fish   目标鱼
     */
    public static CaptureResult captureFish(Player player, InteractionHand hand, ItemStack stack,
                                            @Nullable LivingEntity fish) {
        if (!(fish instanceof LiveFishEntity live) || !live.isAlive() || live.isRemoved()
                || live.isCaptured()) {
            return CaptureResult.FISH_GONE;
        }
        if (stack == null || !stack.is(ModItems.LIVE_FISH_BUCKET.get())) {
            return CaptureResult.NOT_FISH;
        }
        if (!isEmptyBucket(stack)) {
            return CaptureResult.BUCKET_NOT_EMPTY;
        }
        // 客户端只做预测：真的装鱼由服务端做，避免两边各删一次
        if (player.level().isClientSide) {
            return CaptureResult.SUCCESS;
        }

        ItemStack filled = filledBucket(stack, live);
        if (!deliver(player, hand, stack, filled)) {
            return CaptureResult.NO_SPACE;
        }
        // 桶已经稳稳拿到手了，这才轮到删鱼：两步之间不会出现「鱼没了、桶也没了」
        live.markCaptured();
        live.discard();

        FishSpecies species = live.getFishSpecies();
        float weight = weightOf(live);
        FishGrade grade = live.caughtGrade();
        player.level().playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL_FISH,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.tidebound.fish_captured",
                    FishText.itemColored(species),
                    String.format(Locale.ROOT, "%.2f", weight),
                    FishText.grade(grade)).withStyle(ChatFormatting.AQUA), true);
        }
        return CaptureResult.SUCCESS;
    }

    /** 给玩家一句失败提示（带冷却，不会刷屏）。 */
    public static void message(Player player, String key, Object... args) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        long now = serverPlayer.level().getGameTime();
        CompoundTag data = serverPlayer.getPersistentData();
        if (now - data.getLong(TAG_MSG_TICK) < MESSAGE_COOLDOWN) {
            return;
        }
        data.putLong(TAG_MSG_TICK, now);
        serverPlayer.displayClientMessage(Component.translatable(key, args)
                .withStyle(ChatFormatting.GRAY), true);
    }

    // ------------------------------------------------------------------
    // 兼容入口：ItemStack.interactLivingEntity
    // ------------------------------------------------------------------

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
                                                  InteractionHand hand) {
        if (!(target instanceof LiveFishEntity fish)) {
            return InteractionResult.PASS;
        }
        CaptureResult result = captureFish(player, hand, stack, fish);
        return switch (result) {
            case SUCCESS -> InteractionResult.sidedSuccess(player.level().isClientSide);
            case BUCKET_NOT_EMPTY -> InteractionResult.PASS;
            case FISH_GONE -> InteractionResult.PASS;
            case NO_SPACE -> {
                if (!player.level().isClientSide) {
                    message(player, "message.tidebound.bucket_no_space");
                }
                yield InteractionResult.sidedSuccess(player.level().isClientSide);
            }
            case NOT_FISH -> InteractionResult.PASS;
        };
    }

    // ------------------------------------------------------------------
    // 放鱼
    // ------------------------------------------------------------------

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        FishSpecies species = speciesOf(stack);
        if (species == null) {
            // 空桶右键水：原版会装水，这里不装水，也不假装做了什么
            if (!level.isClientSide) {
                message(player, "message.tidebound.bucket_need_fish");
            }
            return InteractionResultHolder.pass(stack);
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            if (!level.isClientSide) {
                message(player, "message.tidebound.bucket_cannot_release");
            }
            return InteractionResultHolder.pass(stack);
        }
        BlockPos pos = hit.getBlockPos();
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.is(FluidTags.WATER)) {
            if (!level.isClientSide) {
                message(player, "message.tidebound.bucket_cannot_release");
            }
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }

        LiveFishEntity fish = ModEntities.LIVE_FISH.get().create(server);
        if (fish == null) {
            message(player, "message.tidebound.bucket_cannot_release");
            return InteractionResultHolder.pass(stack);
        }
        CompoundTag tag = stack.getOrCreateTag();
        fish.moveTo(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                player.getYRot(), 0.0F);
        fish.setFishSpecies(species);
        // 个体数据原样搬过去：放出来还是同一条鱼，不会重新摇体重和品级
        fish.restoreCatchData(tag.getFloat(TAG_WEIGHT),
                FishVariant.byIndex(tag.getInt(TAG_VARIANT)),
                FishGrade.byIndex(tag.getInt(TAG_GRADE)));
        // 不能生成在陆地或方块里面：位置被占住就不放，桶保持原样（鱼的资料不丢）
        if (!server.noCollision(fish)) {
            fish.discard();
            message(player, "message.tidebound.bucket_cannot_release");
            return InteractionResultHolder.pass(stack);
        }
        if (!server.addFreshEntity(fish)) {
            message(player, "message.tidebound.bucket_cannot_release");
            return InteractionResultHolder.pass(stack);
        }

        // 放进封闭水体 = 水族箱：不再自然消失，开始按环境评健康
        AquariumManager.Scan scan = AquariumManager.scan(server, pos);
        if (scan.tank()) {
            fish.setAquariumFish(true);
            // 环境判定交给 evaluate（它知道桶里是什么鱼，scan 本身不知道）
            AquariumManager.evaluate(server, fish);
            // 图鉴：成功养殖 / 展示过这一种鱼
            cn.blockforge.generated.tidebound.codex.Codex.recordKept(serverPlayer, species);
            serverPlayer.displayClientMessage(Component.translatable("message.tidebound.tank_added",
                    FishText.itemColored(species),
                    Component.translatable(scan.health().getTranslationKey())).withStyle(ChatFormatting.GRAY), false);
        } else {
            // 放回自然水域：帮这片水恢复一点生态
            AquaticEcologyManager.onRelease(server, pos, species);
            serverPlayer.displayClientMessage(Component.translatable("message.tidebound.fish_released",
                    FishText.itemColored(species)).withStyle(ChatFormatting.GREEN), true);
        }
        server.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5D, pos.getY() + 0.9D,
                pos.getZ() + 0.5D, 12, 0.3D, 0.1D, 0.3D, 0.05D);
        server.playSound(null, pos, SoundEvents.BUCKET_EMPTY_FISH, SoundSource.PLAYERS, 1.0F, 1.0F);

        // 桶空出来（只在鱼真的进了水之后）：返回一个新桶，服务端会把它放回手里
        ItemStack empty = new ItemStack(ModItems.LIVE_FISH_BUCKET.get());
        return InteractionResultHolder.success(empty);
    }

    // ------------------------------------------------------------------
    // 显示
    // ------------------------------------------------------------------

    @Override
    public Component getName(ItemStack stack) {
        FishSpecies species = speciesOf(stack);
        if (species == null) {
            return Component.translatable("item.tidebound.live_fish_bucket");
        }
        return Component.translatable("item.tidebound.live_fish_bucket.filled",
                FishText.item(species));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        FishSpecies species = speciesOf(stack);
        if (species == null) {
            tooltip.add(Component.translatable("tooltip.tidebound.live_fish_bucket.empty")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        CompoundTag tag = stack.getTag();
        tooltip.add(Component.translatable("tooltip.tidebound.live_fish_bucket.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.rarity",
                FishText.rarity(species.getRarity())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.weight",
                String.format(Locale.ROOT, "%.2f", tag.getFloat(TAG_WEIGHT)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.grade",
                FishText.grade(FishGrade.byIndex(tag.getInt(TAG_GRADE))))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.variant",
                FishText.variant(FishVariant.byIndex(tag.getInt(TAG_VARIANT))))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.tidebound.live_fish_bucket.place")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
