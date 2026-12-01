package cn.blockforge.generated.tidebound.fishing;

import cn.blockforge.generated.tidebound.advancement.TideboundAdvancements;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.ecology.TimePhase;
import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.ecology.WeatherKind;
import cn.blockforge.generated.tidebound.fish.FishingMethod;
import cn.blockforge.generated.tidebound.fish.FishText;
import cn.blockforge.generated.tidebound.item.Bait;
import cn.blockforge.generated.tidebound.item.FishDrops;
import cn.blockforge.generated.tidebound.item.FishItem;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.item.RodItem;
import cn.blockforge.generated.tidebound.item.RodTier;
import cn.blockforge.generated.tidebound.network.FightStatePacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import cn.blockforge.generated.tidebound.registry.ModItems;
import cn.blockforge.generated.tidebound.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 钓鱼的对抗阶段 —— 整个模组最核心的玩法。
 *
 * <p>流程：抛竿 → 浮漂在水里等 3~8 秒 → 动作栏「上钩了！」 → 玩家右键提竿 → 进入拉扯。</p>
 *
 * <p>拉扯时有三条看不见的线在动：</p>
 * <ul>
 *   <li><b>张力</b>：鱼往回拽就涨，按住钓鱼操作键（默认 R）泄力就掉。涨满 100 线就断了。</li>
 *   <li><b>体力</b>：鱼挣扎会掉体力。掉光以后它就没劲了，这时候最好收。</li>
 *   <li><b>进度</b>：收线进度。只有张力落在「安全区」里才涨，太松鱼会往回游。</li>
 * </ul>
 *
 * <p>右键 = 收一把线（有短冷却），按住 R = 放线泄力。这条 R 键是 r47 从 Shift 上搬过来的：
 * 服务端不再读 {@code isShiftKeyDown()}，而是读客户端 {@code KeyMapping} 报上来的按键状态
 * （见 {@link cn.blockforge.generated.tidebound.network.FishingActionPacket}），
 * 玩家在按键设置里改成什么都行，Shift 也回它原本的潜行功能。</p>
 *
 * <p>搏鱼期间服务端每 2 tick 把张力、安全区、体力、进度打包发给客户端
 * （{@link FightStatePacket}），由客户端画 HUD —— 显示什么、用什么键位都归客户端管，
 * 但<b>判定只在服务端</b>。</p>
 *
 * <p>收线进度满了以后<b>不会</b>把鱼塞进背包，而是交给 {@link ReelFlight}：
 * 鱼获在鱼漂位置生成物品实体，沿着鱼线被甩回玩家脚边，最后走原版拾取。
 * 鱼竿的耐久和原版一样，收一次竿掉一点。</p>
 *
 * <p>全部跑在服务端，客户端只负责显示 —— 多人游戏里每个人各有各的鱼。</p>
 */
public final class FishingFight {
    /** 张力到多少算线断。 */
    private static final float SNAP_TENSION = 100.0F;
    /** 安全区下沿。 */
    private static final float BAND_LOW = 28.0F;
    /** 一次拉扯最多持续多少 tick（90 秒），超时鱼跑掉。 */
    private static final int MAX_TICKS = 1800;
    /** 玩家离鱼钩超过这么远，线也断。 */
    private static final double MAX_DISTANCE = 40.0D;
    /** 两次收线之间的最小间隔（tick），防止按住连点一路平推。 */
    private static final int REEL_COOLDOWN = 6;
    /** 客户端按住泄力键时多久补一次保活（tick），这里留两倍余量。 */
    private static final int HOLD_TIMEOUT = 25;
    /** 搏鱼时每多少 tick 发一次状态包（10 次/秒，客户端插值后很顺滑）。 */
    private static final int SYNC_INTERVAL = 2;
    /** 张力超区警告音的冷却（tick）。 */
    private static final int WARN_COOLDOWN = 26;
    /** r59：离咬钩还剩这么多 tick 时推一次「有东西在靠近」。 */
    private static final int APPROACH_TICKS = 32;
    /** r59：鱼吐钩后「脱钩卡片」显示多久，再补一发等待状态（和客户端 2.2 秒的卡片对齐）。 */
    private static final int WAITING_REPUSH_DELAY = 46;
    /** r61：咬钩等待的下限（tick）。3 秒，任何鱼、鱼饵、天气都不能比这更快。 */
    private static final int MIN_WAIT_TICKS = 60;
    /** r61：咬钩等待的上限（tick）。8 秒，到点必定进入咬钩，不会无限等。 */
    private static final int MAX_WAIT_TICKS = 160;
    /**
     * r62：浮漂短暂离开水面的宽限（tick）。2 秒。
     *
     * <p>原版浮漂停在水面时会上下抖，实体自己的碰水标记可能一 tick 真一 tick 假；
     * 浪尖、鱼啄饵、洋流也会把它顶出水面一瞬间。这些都不是「这一竿作废」，
     * 所以在宽限时间内状态机继续走，<b>等待计时绝不重置</b>。</p>
     */
    private static final int WATER_GRACE_TICKS = 40;
    /** r62：一直没落进水里、又躺在岸上超过这么久，才算这一竿抛空了。 */
    private static final int DRY_LAND_ABORT_TICKS = 100;

    /** 还没提竿的等待状态。 */
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** 正在拉扯的鱼。 */
    private static final Map<UUID, Fight> FIGHTS = new HashMap<>();
    /** 上一次发给客户端 HUD 的阶段，用来避免重复发「收起来」。 */
    private static final Map<UUID, Byte> HUD_STAGE = new HashMap<>();
    /** r59：上一次推给客户端的会话 id，「收起 HUD」那个包也带上它，日志才对得上。 */
    private static final Map<UUID, Integer> HUD_SESSION = new HashMap<>();

    private FishingFight() {
    }

    private static final class Session {
        private final FishingHook hook;
        private final InteractionHand hand;
        private final ItemStack rodStack;
        private final FishingSession fishing;
        /** r59：这一竿的调试 id，服务端和客户端日志靠它对上号。 */
        private final int debugId;
        private Bait selectedBait;
        private boolean baitChosen;
        private long readyAt;
        /** r61：这一轮计划等多少 tick，调试日志用；不参与判定。 */
        private int plannedWait;
        private boolean biting;
        private FishSpecies species;
        private long nextNibble;
        /** r59：「有东西在靠近」这一阶段是不是已经推过（每条鱼只推一次）。 */
        private boolean approaching;
        /** r59：鱼吐钩后的等待卡片，到点补一发「继续等」（0 = 没有待补的）。 */
        private long waitingPushAt;
        /** r62：这一竿有没有真正碰到过水面（抛出去在空中时是 false）。 */
        private boolean everWet;
        /** r62：连续多少 tick 没碰到水面。真离开水域时才会让它一路涨过宽限值。 */
        private int dryTicks;
        /** r62：水面判断有没有写过「第一次 / 变化」的日志，避免每 tick 刷屏。 */
        private boolean waterChecked;
        /** r62：上一次水面判断的结果，只在 true/false 变化时写日志。 */
        private boolean lastWaterResult;
        /** r62：这一 tick 浮漂<b>原始</b>接触结果（宽限期内可能是 false，用来决定水花特效）。 */
        private boolean waterTight;
        /** r62：SESSION_FOUND 只写一次。 */
        private boolean foundLogged;
        /** r62：上一次提前 return 的原因；同一条原因不重复写日志。 */
        private String lastReturn;

        private Session(ServerPlayer player, FishingHook hook, InteractionHand hand) {
            this.hook = hook;
            this.hand = hand;
            this.rodStack = player.getItemInHand(hand);
            this.fishing = FishingSession.begin(player, FishingMethod.ROD_FIGHT);
            this.fishing.setHookEntityId(hook.getId());
            this.debugId = FishingDebug.shortId(this.fishing.getId());
        }

        /**
         * 这一竿还成不成立：人活着、鱼漂还是这一只、钩子还在、同一个世界、离得不太远、
         * 手里还是同一档的竿子。
         *
         * <p><b>r59</b>：手里那根竿改成按「档次」比较，不再用 {@code ItemStack} 引用相等。
         * 服务端在换手、存档同步、创造模式取物这类操作里可能把同一个物品换成新的
         * {@code ItemStack} 实例 —— 引用比较会在那一刻把整竿判成作废（鱼钩一删、HUD 一收），
         * 玩家看到的就是「抛出去没反应、也没有任何提示」。物品档次一样就还是同一根竿。</p>
         */
        private boolean isCurrent(ServerPlayer player) {
            if (!player.isAlive() || player.fishing != hook || !hook.isAlive()
                    || hook.level() != player.level() || hook.distanceTo(player) > MAX_DISTANCE) {
                return false;
            }
            RodTier castTier = RodItem.tierOf(rodStack);
            RodTier heldTier = RodItem.tierOf(player.getItemInHand(hand));
            return castTier != null && heldTier == castTier;
        }

        private String tag() {
            return FishingDebug.tag(this.debugId);
        }

        /**
         * r62：记一条「这一 tick 为什么提前 return」。只在原因<b>变了</b>的时候写，
         * 所以一个 8 秒的等待最多留两三行，不会把日志刷满。
         */
        private void returned(String reason) {
            if (!reason.equals(this.lastReturn)) {
                this.lastReturn = reason;
                FishingDebug.event(tag(), "TICK_RETURN", reason);
            }
        }
    }

    private static final class Fight {
        private final ServerPlayer player;
        private final FishingHook hook;
        private final RodTier rod;
        private final FishSpecies species;
        private final Session cast;
        private final FishingSession session;
        private float tension;
        private float stamina;
        private final float staminaMax;
        private float progress;
        private int ticks;
        private int lastReel;
        private boolean exhausted;
        /** 玩家现在是不是按着泄力键（客户端报上来的，带保活超时）。 */
        private boolean lineHeld;
        /** 保活到期时间，过了就当玩家松手，防止客户端卡住后一直放线。 */
        private int heldUntil;
        /** 当前挣扎风格与它还剩多少 tick。 */
        private StruggleStyle style = StruggleStyle.NORMAL;
        private int styleTicks;
        private float stylePhase;
        /** 这局的平均拉力系数：把风格差异归一化，难度和 r46 持平。 */
        private final float pullScale;
        /** r48：这一场是不是巨物挑战（数值更凶、时间更长，模型不放大）。 */
        private final boolean giant;
        private int warnCooldown;
        private int syncTick;
        /** 传奇鱼竿的「传说韧性」这一局用没用掉（每局只保一次）。 */
        private boolean legendarySaved;

        private Fight(ServerPlayer player, Session cast, RodTier rod, FishSpecies species, boolean giant) {
            this.player = player;
            this.cast = cast;
            this.hook = cast.hook;
            this.rod = rod;
            this.species = species;
            this.session = cast.fishing;
            this.giant = giant;
            this.tension = 45.0F;
            // 巨物体力更厚：要溜更久，但张力变化也更猛（见 tickFight）
            this.stamina = species.getStamina() * (giant ? 1.45F : 1.0F);
            this.staminaMax = this.stamina;
            this.pullScale = StruggleStyle.expectedPullFactor(species);
            this.styleTicks = this.style.duration(player.getRandom(), species, 1.0F);
        }
    }

    // ------------------------------------------------------------------
    // 主循环
    // ------------------------------------------------------------------

    /** 每个服务端 tick 跑一次：管等待咬钩的、也管正在拉扯的。 */
    public static void tick(ServerPlayer player, long now) {
        Fight fight = FIGHTS.get(player.getUUID());
        if (fight != null) {
            tickFight(fight);
            return;
        }
        tickSession(player, now);
    }

    private static void tickSession(ServerPlayer player, long now) {
        if (ReelFlight.isReeling(player)) {
            // 鱼获正在飞回来：这一竿已经收完了，别再判咬钩
            Session finished = SESSIONS.remove(player.getUUID());
            if (finished != null) {
                FishingDebug.event(finished.tag(), "SESSION_ABORTED", "catch is flying back, cast closed");
            }
            clearHud(player);
            return;
        }
        FishingHook hook = player.fishing;
        if (hook != null && !hook.isAlive()) {
            // r59：钩子已经没了（/kill、区块卸载、别的模组删掉、原版抢先收竿……）。
            // 正常情况下鱼的钩子在 remove() 里会顺手清 player.fishing，但保住「这一竿
            // 的引用」这件事不该依赖别人 —— 清一次，下一竿才能正常抛出去。
            player.fishing = null;
            hook = null;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null && hook != null && hook.isAlive() && hook.level() == player.level()) {
            InteractionHand hand = RodItem.tierOf(player.getMainHandItem()) != null ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (RodItem.tierOf(player.getItemInHand(hand)) != null) onCast(player, hook, hand);
            session = SESSIONS.get(player.getUUID());
        }
        if (session == null) return;
        if (!session.foundLogged) {
            session.foundLogged = true;
            FishingDebug.event(session.tag(), "SESSION_FOUND", "hook#" + session.hook.getId()
                    + " hand=" + session.hand
                    + " age=" + (now - session.fishing.getStartedAt()) + "t"
                    + " at=" + session.hook.blockPosition().toShortString());
        }
        if (!session.isCurrent(player)) {
            abandonCast(player, session,
                    "session no longer matches (hand/rod/hook/distance/world changed)");
            return;
        }
        ServerLevel level = player.serverLevel();
        // ---- r62：浮漂水面判断（等待、提竿、nibble/drift 全部共用这一把尺子）----
        FishingWater.Contact water = FishingWater.sample(level, session.hook);
        boolean changed = session.waterChecked && water.valid() != session.lastWaterResult;
        if (!session.waterChecked || changed) {
            FishingDebug.event(session.tag(), "HOOK_WATER_CHECK",
                    (water.valid() ? "valid" : "invalid") + " " + water.describe());
        }
        session.waterChecked = true;
        session.lastWaterResult = water.valid();
        session.waterTight = water.valid();
        if (water.valid()) {
            if (!session.everWet) {
                session.everWet = true;
                FishingDebug.event(session.tag(), "WATER_CONTACT_VALID", water.describe());
            }
            session.dryTicks = 0;
        } else {
            session.dryTicks++;
        }
        if (!stillWet(session, water)) {
            if (session.everWet) {
                abandonCast(player, session, "hook left the water for " + session.dryTicks
                        + "t (grace " + WATER_GRACE_TICKS + "t): " + water.describe());
                return;
            }
            if (session.hook.onGround() && session.dryTicks > DRY_LAND_ABORT_TICKS) {
                abandonCast(player, session,
                        "hook never reached water and is resting on land: " + water.describe());
                return;
            }
            session.returned("hook not in water yet (flying / waiting to land)");
            return;
        }
        if (!water.valid()) {
            // 宽限期里：会话继续，等待计时不重置，只是这一 tick 不画水花。
            // 咬钩时间往后顺延 —— 浮漂不在水面上时不该报「上钩了」，
            // 等它回到水里，剩下的等待时间接着走。
            if (!session.biting) {
                session.readyAt = Math.max(session.readyAt, now) + 1L;
            }
            session.returned("hook briefly out of water, within grace (countdown paused)");
        }
        RodTier tier = RodItem.tierOf(session.rodStack);
        if (session.selectedBait != null && findBait(player, session.selectedBait) < 0) {
            session.selectedBait = null;
            session.species = null;
            session.biting = false;
            session.approaching = false;
            player.displayClientMessage(Component.translatable("bait.tidebound.vanished")
                    .withStyle(ChatFormatting.GRAY), false);
            FishingDebug.event(session.tag(), "BAIT_VANISHED", "selected bait gone from inventory: re-rolling without bait");
        }
        if (session.species == null) {
            beginWaiting(player, session, tier, now);
            session.returned("wait just (re)started");
            return;
        }
        if (session.biting) {
            // 咬钩后晾太久，鱼就吐钩跑了
            if (now - session.readyAt > 600L) {
                long held = now - session.readyAt;
                session.biting = false;
                session.approaching = false;
                session.fishing.setState(FishingSession.State.WAITING);
                session.readyAt = now + 60 + player.getRandom().nextInt(80);
                // r59：吐钩后隔一小段再把阶段切回等待；r61 起 HUD 不再画这段文字，
                // 这里保留阶段本身，供竿尖姿态和客户端状态使用。
                session.waitingPushAt = now + WAITING_REPUSH_DELAY;
                // r61：底部只在真正咬钩时提示一次；吐钩不再刷动作栏。
                level.sendParticles(ParticleTypes.SPLASH, hook.getX(), hook.getY() + 0.1D, hook.getZ(),
                        5, 0.2D, 0.05D, 0.2D, 0.03D);
                level.playSound(null, hook.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                        SoundSource.PLAYERS, 0.4F, 1.4F);
                FishingDebug.event(session.tag(), "BITE_EXPIRED",
                        "fish spat the hook after " + held + "t, waiting again");
                pushState(player, session.species, FightStatePacket.STAGE_LOST_BITE, null, session);
            } else if (now % 6L == 0L) {
                // 鱼漂一沉一沉，和原版咬钩一个样子
                hook.setDeltaMovement(hook.getDeltaMovement().add(0.0D, -0.18D, 0.0D));
            }
            session.returned("biting: waiting for the player to strike");
            return;
        }
        if (now < session.readyAt) {
            // 鱼吐钩之后补一发等待状态，卡片收了 HUD 不会空着
            if (session.waitingPushAt > 0L && now >= session.waitingPushAt) {
                session.waitingPushAt = 0L;
                pushState(player, session.species, FightStatePacket.STAGE_WAITING, null, session);
            }
            // r59：「有东西在靠近」—— 咬钩前最后一段给玩家一个预备动作
            if (!session.approaching && session.readyAt - now <= APPROACH_TICKS) {
                session.approaching = true;
                pushState(player, session.species, FightStatePacket.STAGE_APPROACH, null, session);
            }
            drift(player, session, hook, now);
            nibble(player, session, hook, now);
            session.returned("waiting for the bite (readyAt not reached yet)");
            return;
        }
        // 咬钩提示不扣饵：只有在水里有效提竿后才提交。
        FishingDebug.event(session.tag(), "WAIT_FINISHED",
                "waited " + session.plannedWait + "t, now=" + now + " readyAt=" + session.readyAt);
        session.biting = true;
        session.approaching = false;
        session.waitingPushAt = 0L;
        session.fishing.setState(FishingSession.State.BITING);
        session.readyAt = now;
        biteFeedback(level, hook, session.species);
        // r61：整场钓鱼只有这一句底部提示，而且在「真正进入咬钩状态」的这一刻只发一次。
        // 后面的咬钩窗口里 tickSession 会直接 return，不会每 tick 重发。
        // r71：利维坦咬钩时底部那句由 LeviathanEvent.onBite 发（措辞不一样，不报名字）。
        if (!LeviathanEvent.isLeviathan(session.species)) {
            player.displayClientMessage(Component.translatable("fight.tidebound.bite")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
        FishingDebug.event(session.tag(), "BITE_TRIGGERED", "species=" + (session.species == null ? "none" : session.species.getId())
                + " bait=" + (session.selectedBait == null ? "none" : session.selectedBait.getId())
                + " plannedWait=" + session.plannedWait + "t"
                + " actionBar=fight.tidebound.bite");
        pushState(player, session.species, FightStatePacket.STAGE_BITING, null, session);
    }

    /**
     * r62：这一竿现在还算不算「浮漂在水里」。<b>等待、提竿、收竿兜底全都问这一个方法</b>，
     * 保证不会出现「等待时允许浮漂漂在水面、提竿时又被同一个判断拒绝」。
     *
     * <p>原始接触成立就算；原始接触不成立时，只要这一竿碰过水、并且离开水面还没超过
     * 宽限时间，也算 —— 浮漂被浪顶起来一两 tick 不该把一整竿判死。</p>
     */
    private static boolean stillWet(Session session, FishingWater.Contact water) {
        return water.valid() || (session.everWet && session.dryTicks <= WATER_GRACE_TICKS);
    }

    public static void onCast(ServerPlayer player, FishingHook hook, InteractionHand hand) {
        Session previous = SESSIONS.put(player.getUUID(), new Session(player, hook, hand));
        if (previous != null) previous.fishing.fail();
        Session created = SESSIONS.get(player.getUUID());
        if (created != null) {
            FishingDebug.event(created.tag(), "CAST_CREATED", "hook#" + hook.getId() + " hand=" + hand
                    + " rod=" + RodItem.tierOf(created.rodStack) + " world=" + player.level().dimension().location()
                    + " at=" + hook.blockPosition().toShortString()
                    + " water=" + FishingWater.isValid(player.serverLevel(), hook));
        }
        // r61：抛竿不再显示底部文字；玩家能看到的浮漂飞出和落水就是反馈。
    }

    /**
     * r59：这一竿是不是还在 Tidebound 自己手里（抛出去了、还没咬钩、也没提竿）。
     *
     * <p>右键的处理必须靠它分流：只要是自己手里的这一竿，收竿也要我们自己收，
     * <b>绝不能掉进原版 {@code FishingHook#retrieve()}</b> —— 那条路会直接给一份原版
     * 掉落（我们在事件里换成模组鱼，但整场搏鱼就被跳过了），玩家看到的就是「原版钓鱼」。
     * 这正是 r58 玩家反馈「没有搏鱼、没有 HUD」的直接入口之一。</p>
     */
    public static boolean ownsCast(ServerPlayer player, InteractionHand hand) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.hand == hand && session.isCurrent(player);
    }

    /** 收竿：用会话自己记的那只手。 */
    public static boolean yank(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && yank(player, session.hand);
    }

    /** 只要有一条还在手里的竿（不管哪只手）。 */
    public static boolean ownsCast(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.isCurrent(player);
    }

    /**
     * r59：主动收竿（玩家在没咬钩的时候又右击了一下）。
     *
     * <p>和原版一样是「把线收回来」，但走我们自己的清理路径：鱼钩自己删、会话判负、
     * HUD 收起、动作栏给一句提示。<b>不扣鱼饵</b> —— 只有有效咬钩提竿才扣。</p>
     *
     * @return 收到竿了返回 {@code true}
     */
    public static boolean yank(ServerPlayer player, InteractionHand hand) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.hand != hand) {
            return false;
        }
        SESSIONS.remove(player.getUUID(), session);
        session.fishing.fail();
        if (session.hook.isAlive()) {
            session.hook.discard();
        }
        if (player.fishing == session.hook) {
            player.fishing = null;
        }
        clearHud(player);
        // r61：收竿不再刷底部文字；只留调试日志，避免等待期频繁弹字。
        FishingDebug.event(session.tag(), "SESSION_ABORTED", "reeled in by player before the bite (no bait consumed)");
        return true;
    }

    private static void abandonCast(ServerPlayer player, Session cast, String reason) {
        SESSIONS.remove(player.getUUID(), cast);
        cast.fishing.fail();
        // r59：那一竿作废时，鱼钩和玩家身上那根引用要一起收掉（实测原版 remove() 会清，
        // 这里显式再清一次，不把「还能再抛」寄托在别的类的行为上）。
        if (player.fishing == cast.hook) {
            player.fishing = null;
            if (cast.hook.isAlive()) cast.hook.discard();
        }
        clearHud(player);
        FishingDebug.event(cast.tag(), "SESSION_ABORTED", reason);
    }

    private static void beginWaiting(ServerPlayer player, Session session, RodTier tier, long now) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = session.hook.blockPosition();
        WaterEnvironment env = WaterEnvironment.sample(level, pos);
        FishSpecies.Habitat habitat = habitatAt(level, pos);
        boolean night = isNight(level);
        if (!session.baitChosen) {
            session.baitChosen = true;
            var available = java.util.EnumSet.noneOf(Bait.class);
            Inventory inventory = player.getInventory();
            for (ItemStack stack : inventory.items) {
                Bait bait = Bait.fromStack(stack);
                if (bait != null) available.add(bait);
            }
            Bait offhand = Bait.fromStack(player.getOffhandItem());
            if (offhand != null) available.add(offhand);
            session.selectedBait = FishDrops.selectBait(available, habitat, night, tier, env);
            // r61：抛竿/等待阶段不再发任何聊天栏或动作栏提示；玩家在真正进入搏鱼时
            // 会收到一次「消耗一份鱼饵：X」，那时就能确认这一竿用的是什么饵。
            FishingDebug.event(session.tag(), "BAIT_SELECTED", (session.selectedBait == null ? "none"
                    : session.selectedBait.getId() + " (from " + available.size() + " kind(s) in inventory)")
                    + " habitat=" + habitat + " night=" + night + " zone=" + env.zone());
        }
        FishSpecies rolled = FishDrops.roll(level.getRandom(), habitat, night, tier, env.zone(), env, session.selectedBait);
        if (rolled == null) {
            // r62：理论上 roll 自带 fallback 不会返回 null；真返回了也必须继续走完这一轮，
            // 绝不能把「没有鱼种」留在会话里 —— 那会让 tickSession 每 tick 重新 beginWaiting，
            // 等待计时永远从头开始，玩家看到的就是「等多久都不咬钩」。
            rolled = FishSpecies.SARDINE;
            FishingDebug.event(session.tag(), "SPECIES_SELECTED", "roll returned null: hard fallback to SARDINE");
        }
        session.species = rolled;
        session.fishing.setSpecies(rolled);
        session.fishing.setState(FishingSession.State.WAITING);
        long wait = waitTicks(player, tier, habitat, env, rolled, session.selectedBait);
        session.readyAt = now + wait;
        session.plannedWait = (int) wait;
        session.nextNibble = now + 20L + player.getRandom().nextInt(40);
        session.approaching = false;
        session.waitingPushAt = 0L;
        FishingDebug.event(session.tag(), "SPECIES_SELECTED", "species=" + rolled.getId()
                + " rarity=" + rolled.getRarity() + " habitat=" + habitat + " zone=" + env.zone()
                + " night=" + night + " bait=" + (session.selectedBait == null ? "none" : session.selectedBait.getId()));
        FishingDebug.event(session.tag(), "WAIT_STARTED", "wait=" + wait + "t (" + Math.round(wait / 20.0D)
                + "s) now=" + now + " readyAt=" + session.readyAt);
        pushState(player, session.species, FightStatePacket.STAGE_WAITING, null, session);
    }

    /** 水在流，浮漂就跟着漂一点点，不要钉死在一个点上。 */
    private static void drift(ServerPlayer player, Session session, FishingHook hook, long now) {
        // r62：这里不再单独问 isInWater()，统一用 tickSession 已经算好的水面接触结果
        if (now % 10L != 0L || !session.waterTight) {
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        Vec3 flow = level.getFluidState(hook.blockPosition()).getFlow(level, hook.blockPosition());
        if (flow.lengthSqr() > 1.0E-6D) {
            hook.setDeltaMovement(hook.getDeltaMovement().add(flow.scale(0.03D)));
        }
    }

    /**
     * 咬钩前的「试探」：鱼先啄两下鱼饵，浮漂轻轻一沉。
     *
     * <p>只有一点点下沉和两三颗水花，<b>没有声音</b>，也完全不参与判定 ——
     * 作用是把「死等一个倒计时」变成「水面一直有小动静」，让玩家愿意盯着浮漂。
     * 越是稀有的鱼越沉得住气（试探间隔更长）。</p>
     */
    private static void nibble(ServerPlayer player, Session session, FishingHook hook, long now) {
        // r62：同 drift —— 水面接触判断只做一次，这里只读结果
        if (now < session.nextNibble || !session.waterTight) {
            return;
        }
        RandomSource random = player.getRandom();
        ServerLevel level = (ServerLevel) player.level();
        hook.setDeltaMovement(hook.getDeltaMovement().add(0.0D, -0.05D - random.nextDouble() * 0.03D, 0.0D));
        int count = 1 + random.nextInt(3);
        level.sendParticles(ParticleTypes.SPLASH, hook.getX(), hook.getY() + 0.08D, hook.getZ(),
                count, 0.12D, 0.02D, 0.12D, 0.01D);
        // 稀有的鱼更谨慎：下次试探隔得更久
        int calm = session.species == null ? 0 : session.species.getRarity().ordinal();
        session.nextNibble = now + 35L + random.nextInt(60) + calm * 6L;
    }

    /**
     * 咬钩那一嗓子。
     *
     * <p>水花大小和音高跟着鱼的力量走（大鱼扑腾得更厉害），另外每竿再叠一点随机，
     * 所以<b>不能靠特效直接读出稀有度</b> —— 一条稀有的小鱼和一条普通的中等鱼，
     * 反馈可能一样吵。</p>
     */
    private static void biteFeedback(ServerLevel level, FishingHook hook, FishSpecies species) {
        if (LeviathanEvent.isLeviathan(species)) {
            // r71：利维坦咬钩不走普通「噗」声 —— 换成 2.4 秒的低频闷响，
            // 底部只提示「水下有东西在动，而且很大」，不报名字。
            LeviathanEvent.onBite(level, null, hook.position());
            return;
        }
        RandomSource random = level.getRandom();
        float power = species == null ? 1.0F : Mth.clamp(species.getPull() / 3.3F, 0.0F, 1.0F);
        int count = 8 + Math.round(power * 8.0F) + random.nextInt(4);
        level.sendParticles(ParticleTypes.SPLASH, hook.getX(), hook.getY() + 0.2D, hook.getZ(),
                count, 0.22D + power * 0.1D, 0.1D, 0.22D + power * 0.1D, 0.05D);
        level.playSound(null, hook.blockPosition(), ModSounds.FISHING_BITE.get(), SoundSource.PLAYERS,
                0.9F, 1.05F - power * 0.15F + (random.nextFloat() - 0.5F) * 0.08F);
    }

    /**
     * 这一竿大概要等多久才咬钩。
     *
     * <p>鱼越稀有越谨慎；深水鱼多、有鱼饵、鱼竿好都会快一点。所以「什么时候咬钩」
     * 会随着鱼、饵、水域和装备变，不是固定的倒计时。</p>
     */
    private static long waitTicks(ServerPlayer player, RodTier tier, FishSpecies.Habitat habitat,
                                  WaterEnvironment env, FishSpecies species, Bait bait) {
        RandomSource random = player.level().getRandom();
        // r61：基础窗口 3~6 秒；稀有度/体力/水域/天气/鱼饵只在这个窗口上做修正，
        // 最后硬性夹在 3~8 秒。以前上限没有夹住，稀有大鱼叠上鱼饵和夜间修正能到 11 秒以上，
        // 玩家体会就是「等很久也不咬」。
        double base = 60.0D + random.nextDouble() * 60.0D;
        if (species != null) {
            base *= 1.0D + species.getRarity().ordinal() * 0.06D;
            base *= 0.9D + species.getStamina() / 400.0D;
        }
        if (habitat == FishSpecies.Habitat.DEEP) {
            base *= 0.88D;
        }
        // r48：天气会改咬钩节奏 —— 雨里鱼更活跃，雷暴时反而更谨慎
        if (env.weather() == WeatherKind.RAIN) {
            base *= 0.82D;
        } else if (env.weather() == WeatherKind.STORM) {
            base *= 0.72D;
        }
        TimePhase phase = env.time();
        if (phase.isTwilight()) {
            // 黎明黄昏本来就容易开口
            base *= 0.9D;
        }
        if (bait != null) base *= bait.waitMultiplier();
        base /= 0.85D + tier.getLuck() * 0.6D;
        long ticks = Math.round(base);
        return Math.max(MIN_WAIT_TICKS, Math.min(MAX_WAIT_TICKS, ticks));
    }

    /** Fish bait can move between slots; only the originally selected type may be charged. */
    private static int findBait(ServerPlayer player, Bait bait) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.items.size(); i++) {
            if (Bait.fromStack(inventory.getItem(i)) == bait) return i;
        }
        int offhand = inventory.getContainerSize() - 1;
        return Bait.fromStack(inventory.getItem(offhand)) == bait ? offhand : -1;
    }

    private static Bait commitBait(ServerPlayer player, Session cast) {
        Bait bait = cast.selectedBait;
        if (bait == null) return null;
        int slot = findBait(player, bait);
        if (slot < 0) return null;
        if (player.getAbilities().instabuild) {
            player.displayClientMessage(Component.translatable("bait.tidebound.creative",
                    FishText.bait(bait)).withStyle(ChatFormatting.GRAY), false);
            FishingDebug.log(cast.tag(), "bait consumed: " + bait.getId() + " (creative, not consumed)");
        } else {
            Inventory inventory = player.getInventory();
            ItemStack stack = inventory.getItem(slot);
            stack.shrink(1);
            if (stack.isEmpty()) inventory.setItem(slot, ItemStack.EMPTY);
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
            player.displayClientMessage(Component.translatable("bait.tidebound.consumed",
                    FishText.bait(bait)), false);
            FishingDebug.log(cast.tag(), "bait consumed: " + bait.getId() + " from slot " + slot);
        }
        return bait;
    }

    /** 原版收竿事件的兜底：只提交同一根鱼钩已选好的饵，不在出奖励时重新选饵。 */
    public static Bait finishVanillaBite(ServerPlayer player, FishingHook hook) {
        Session cast = SESSIONS.get(player.getUUID());
        if (cast == null || cast.hook != hook || !cast.isCurrent(player)) return null;
        // r62：这里和等待阶段共用同一把水面尺子，不再单用 isInWater()
        FishingWater.Contact water = FishingWater.sample(player.serverLevel(), hook);
        if (!stillWet(cast, water)) {
            FishingDebug.event(cast.tag(), "VANILLA_RETRIEVE_REJECTED",
                    "vanilla retrieve but the bobber is not in water: " + water.describe());
            return null;
        }
        if (!SESSIONS.remove(player.getUUID(), cast)) return null;
        FishingDebug.event(cast.tag(), "VANILLA_RETRIEVE",
                "vanilla retrieve took this cast (no Tidebound fight): bait charged once");
        cast.fishing.setUsedBait(commitBait(player, cast));
        clearHud(player);
        return cast.fishing.getUsedBait();
    }

    /** 玩家在拉扯中右击一次 = 收一把线。 */
    public static boolean reel(ServerPlayer player, InteractionHand hand) {
        Fight fight = FIGHTS.get(player.getUUID());
        if (fight == null) {
            return false;
        }
        if (!fight.cast.isCurrent(player) || fight.cast.hand != hand) return true;
        int now = player.tickCount;
        if (now - fight.lastReel < REEL_COOLDOWN) {
            return true;
        }
        fight.lastReel = now;
        float reel = fight.rod.getReelSpeed();
        fight.tension = Math.min(120.0F, fight.tension + 7.0F * reel);
        fight.stamina = Math.max(0.0F, fight.stamina - 1.6F * reel);
        float bandLow = bandLow(fight);
        float bandHigh = bandHigh(fight);
        if (fight.tension >= bandLow && fight.tension <= bandHigh) {
            fight.progress = Math.min(100.0F, fight.progress + 1.4F * reel);
            fight.player.level().playSound(null, fight.player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                    SoundSource.PLAYERS, 0.18F, 1.5F);
        } else {
            fight.progress = Math.min(100.0F, fight.progress + 0.3F * reel);
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 按键状态（客户端报上来）
    // ------------------------------------------------------------------

    /**
     * 客户端报了「钓鱼操作键现在是按下还是松开」。
     *
     * <p>这里只改一个布尔量，改多少次结果都一样，所以按住时每 10 tick 的保活包
     * 不会变成多次泄力。不在搏鱼状态的包直接丢掉 —— 没钓鱼、鱼没咬钩、已经结束的时候，
     * 按这个键在服务端什么也不会发生。</p>
     *
     * @param held {@code true} = 按住（放线泄力）
     */
    public static void setLineHeld(ServerPlayer player, boolean held) {
        Fight fight = FIGHTS.get(player.getUUID());
        if (fight == null) {
            return;
        }
        fight.lineHeld = held;
        fight.heldUntil = held ? player.tickCount + HOLD_TIMEOUT : 0;
    }

    /** 这个玩家现在是不是正在跟鱼较劲。 */
    public static boolean isFighting(ServerPlayer player) {
        return FIGHTS.containsKey(player.getUUID());
    }

    /** 玩家现在是不是有一条咬钩了、就等他提竿的鱼。 */
    public static boolean isBiting(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.biting;
    }

    /** 提竿：服务端验证同一竿和水中的有效鱼钩，再把等待状态换成拉扯。 */
    public static void start(ServerPlayer player, InteractionHand hand) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !session.biting) return;
        if (session.hand != hand || !session.isCurrent(player)) {
            FishingDebug.event(session.tag(), "STRIKE_REJECTED", "hand/rod/hook/distance no longer valid, cast abandoned");
            abandonCast(player, session, "strike: hand/rod/hook no longer valid");
            return;
        }
        ServerLevel level = player.serverLevel();
        // r62：提竿和等待共用同一把水面尺子（含宽限），不会出现「等待时算在水里、
        // 提竿时同一个判断又把人拒了」。咬钩那一瞬间浮漂被浪顶出水面一两 tick 也照样能提。
        FishingWater.Contact water = FishingWater.sample(level, session.hook);
        if (!stillWet(session, water)) {
            FishingDebug.event(session.tag(), "STRIKE_REJECTED", "bobber no longer in water: " + water.describe());
            abandonCast(player, session, "strike: bobber no longer in water");
            return;
        }
        RodTier tier = RodItem.tierOf(session.rodStack);
        BlockPos pos = session.hook.blockPosition();
        WaterEnvironment env = WaterEnvironment.sample(level, pos);
        FishSpecies species = session.species;
        if (species == null) {
            // 正常走不到这里（咬钩前一定摇好鱼了）；真到了也不能让状态机卡在「咬钩」上。
            FishingDebug.event(session.tag(), "STRIKE_REJECTED", "no species rolled for this bite");
            abandonCast(player, session, "strike: no species");
            return;
        }
        // A last-moment inventory change invalidates the baited bite rather than giving a free bait roll.
        if (session.selectedBait != null && findBait(player, session.selectedBait) < 0) {
            session.selectedBait = null;
            session.biting = false;
            session.approaching = false;
            player.displayClientMessage(Component.translatable("bait.tidebound.vanished")
                    .withStyle(ChatFormatting.GRAY), false);
            FishingDebug.event(session.tag(), "STRIKE_REJECTED", "bait disappeared at the last moment: re-rolling");
            beginWaiting(player, session, tier, level.getGameTime());
            return;
        }
        if (!SESSIONS.remove(player.getUUID(), session)) return; // Claim this bite exactly once.
        boolean giant = FishingWorldEventManager.tryStartGiant(player, level, pos, species, env, tier);
        Fight fight = new Fight(player, session, tier, species, giant);
        session.fishing.setState(FishingSession.State.FIGHTING);
        FIGHTS.put(player.getUUID(), fight);
        session.fishing.setUsedBait(commitBait(player, session));
        FishingDebug.event(session.tag(), "FIGHT_STARTED", "species=" + species.getId() + " rod=" + tier
                + " giant=" + giant + " stamina=" + fight.stamina + " band="
                + bandLow(fight) + ".." + bandHigh(fight)
                + " tension=" + Math.round(fight.tension));

        level.sendParticles(ParticleTypes.SPLASH, session.hook.getX(), session.hook.getY() + 0.2D,
                session.hook.getZ(), 16, 0.3D, 0.15D, 0.3D, 0.08D);
        level.playSound(null, session.hook.blockPosition(), SoundEvents.FISHING_BOBBER_SPLASH,
                SoundSource.PLAYERS, 1.0F, 0.8F);
        Component fishName = FishText.itemColored(species)
                .withStyle(species.getRarity().getColor());
        Component rarityName = FishText.rarity(species.getRarity())
                .withStyle(species.getRarity().getColor());
        Component waterName = Component.translatable(env.zone().getTranslationKey()).withStyle(ChatFormatting.GRAY);
        if (LeviathanEvent.isLeviathan(species)) {
            // r71：利维坦不发「你钓到了 XX（BOSS）」—— 名字要留到真的拖上来那一刻。
            // 这里只说「钩上挂住了什么巨大的东西」，其余信息（鱼竿、水层、安全区）照常由 HUD 给。
            player.displayClientMessage(Component.translatable("fight.tidebound.start_unknown")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        } else {
            player.displayClientMessage(Component.translatable("fight.tidebound.start_fish",
                    fishName, rarityName, waterName).withStyle(ChatFormatting.YELLOW), false);
        }
        if (giant) {
            player.displayClientMessage(Component.translatable("event.tidebound.giant_start",
                    fishName).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
            level.playSound(null, session.hook.blockPosition(), SoundEvents.CONDUIT_ACTIVATE,
                    SoundSource.PLAYERS, 0.7F, 0.7F);
        }
        pushState(player, species, FightStatePacket.STAGE_FIGHTING, fight, session);
    }

    // ------------------------------------------------------------------
    // 拉扯
    // ------------------------------------------------------------------

    private static void tickFight(Fight fight) {
        ServerPlayer player = fight.player;
        fight.ticks++;
        if (!player.isAlive() || player.fishing != fight.hook || !fight.hook.isAlive()) {
            // 钩子没了（被原版收掉、玩家死了）：算脱钩，别说成「玩家主动放弃」
            if (player.isAlive()) {
                finish(fight, Outcome.ESCAPE);
            } else {
                FIGHTS.remove(player.getUUID());
                fight.session.fail();
                clearHud(player);
            }
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        // 用「现在手里那根」而不是抛竿时记下的那个实例：中途被换成同一个物品的新实例
        // 也不该判这一竿失败，耐久要扣在玩家真正拿着的那根上。
        ItemStack rodStack = player.getItemInHand(fight.cast.hand);
        RodTier tier = RodItem.tierOf(rodStack);
        if (tier == null || tier != fight.rod || fight.hook.level() != player.level()) {
            finish(fight, Outcome.ABANDON);
            return;
        }
        if (fight.hook.distanceTo(player) > MAX_DISTANCE) {
            finish(fight, Outcome.SNAP);
            return;
        }

        // 保活超时：客户端卡住/掉线了，就当玩家松手，别一直给他放线
        if (fight.lineHeld && player.tickCount > fight.heldUntil) {
            fight.lineHeld = false;
        }

        if (LeviathanEvent.isLeviathan(fight.species)) {
            // r71：搏斗中每 5 秒一次低鸣（低音 + 一串气泡），压力感靠它撑住
            LeviathanEvent.onFightTick(player, fight.hook.position(), fight.ticks);
        }

        RandomSource random = level.getRandom();
        float staminaRatio = fight.staminaMax <= 0.0F ? 0.0F : fight.stamina / fight.staminaMax;

        // ---- 鱼的挣扎风格：一段一段地换 ----
        if (--fight.styleTicks <= 0) {
            StruggleStyle next = StruggleStyle.roll(fight.species, random, staminaRatio);
            if (next == StruggleStyle.DASH && next != fight.style) {
                // 冲刺起手：水面炸一下，但不响声音（声音留给「猛拽」和泄力警告）
                level.sendParticles(ParticleTypes.SPLASH, fight.hook.getX(), fight.hook.getY() + 0.15D,
                        fight.hook.getZ(), 4, 0.18D, 0.06D, 0.18D, 0.03D);
            }
            fight.style = next;
            fight.styleTicks = next.duration(random, fight.species, staminaRatio);
            fight.stylePhase = random.nextFloat() * Mth.TWO_PI;
        }
        fight.stylePhase += 0.32F;

        float reel = tier.getReelSpeed();
        float pull = fight.species.getPull() * fight.species.getRarity().getPullMultiplier()
                / (tier.getPullResist() + tier.getControl() * 0.35F);
        if (fight.giant) {
            // 巨物拉得更狠
            pull *= 1.25F;
        }
        pull *= 0.75F + random.nextFloat() * 0.5F;
        // 钩稳会削弱突然的脱钩式冲击；高档鱼竿不是只改 tooltip。
        pull *= 1.0F - fight.rod.getHookStability() * 0.18F;
        // 风格只改「形状」，除以这局的期望系数后平均拉力和 r46 一致
        pull *= fight.style.pullFactor(fight.stylePhase) / fight.pullScale;
        if (fight.exhausted) {
            pull *= 0.35F;
        }

        if (fight.lineHeld) {
            // 泄力：张力掉得快，但鱼会趁机把线往回带，收线进度也跟着退
            fight.tension -= 2.2F + reel * 0.8F;
            fight.progress = Math.max(0.0F, fight.progress - 0.5F * reel);
            fight.stamina = Math.min(fight.staminaMax, fight.stamina + 0.05F);
        } else {
            fight.tension += pull - 1.1F * reel;
        }

        // 鱼会时不时猛拽一下：张力瞬间飙一段，得马上泄力，不然就断
        int lurchChance = fight.style.getLurchChance();
        if (fight.giant) {
            // 巨物猛拽得更频繁：张力曲线起伏明显，逼玩家频繁泄力
            lurchChance = Math.max(8, lurchChance / 2);
        }
        if (!fight.exhausted && random.nextInt(lurchChance) == 0) {
            fight.tension += pull * 8.0F * (fight.style == StruggleStyle.DASH ? 1.15F : 1.0F);
            level.playSound(null, fight.hook.blockPosition(), SoundEvents.FISHING_BOBBER_SPLASH,
                    SoundSource.PLAYERS, 0.45F, 0.7F + random.nextFloat() * 0.25F);
            level.sendParticles(ParticleTypes.SPLASH, fight.hook.getX(), fight.hook.getY() + 0.2D,
                    fight.hook.getZ(), 6, 0.2D, 0.1D, 0.2D, 0.05D);
            // r61：鱼猛拽只保留水花和声音，不再刷「鱼在挣扎」底部文字。
        }
        fight.tension = Mth.clamp(fight.tension, 0.0F, SNAP_TENSION);

        fight.stamina = Math.max(0.0F, fight.stamina - 0.30F * (0.35F + fight.tension / 100.0F));
        if (fight.stamina <= 0.0F && !fight.exhausted) {
            fight.exhausted = true;
            // r61：不再弹「鱼没力气了」底部文字；体力条和 HUD 按键提示已经能看出来。
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.6F, 0.8F);
            level.sendParticles(ParticleTypes.BUBBLE, fight.hook.getX(), fight.hook.getY() + 0.1D,
                    fight.hook.getZ(), 6, 0.2D, 0.05D, 0.2D, 0.02D);
        }

        float bandLow = bandLow(fight);
        float bandHigh = bandHigh(fight);
        float rate = 1.0F * reel * (fight.exhausted ? 1.7F : 1.0F);
        if (fight.giant) {
            // 巨物收线更慢：一场下来要更久
            rate *= 0.72F;
        }
        if (fight.style == StruggleStyle.DIVE) {
            // 往下潜的时候线被水流压着，收得慢一点
            rate *= 0.88F;
        }
        if (fight.tension >= bandLow && fight.tension <= bandHigh) {
            fight.progress = Math.min(100.0F, fight.progress + rate);
        } else if (fight.tension < bandLow) {
            fight.progress = Math.max(0.0F, fight.progress - 0.45F);
        } else {
            fight.progress = Math.max(0.0F, fight.progress - 0.15F);
        }

        // 张力报警：超过安全区才响，带冷却，不会每 tick 刷一遍
        if (fight.warnCooldown > 0) {
            fight.warnCooldown--;
        }
        if (fight.tension >= bandHigh && fight.warnCooldown == 0) {
            fight.warnCooldown = fight.tension >= 85.0F ? WARN_COOLDOWN / 2 : WARN_COOLDOWN;
            level.playSound(null, player.blockPosition(), ModSounds.FISHING_TENSION.get(),
                    SoundSource.PLAYERS, 0.42F, 0.85F + fight.tension / 220.0F);
        }
        // r61：张力危险不再额外刷底部文字；HUD 的张力条和按键提示会变红，声音照旧。

        if (fight.tension >= SNAP_TENSION - 0.01F) {
            // 传奇鱼竿不是「属性拉满」：每局可以硬吃一次临界张力，把线救回来。
            // 只此一次，所以大鱼照样要操作，只是多一条容错。
            if (fight.rod == RodTier.LEGENDARY && !fight.legendarySaved) {
                fight.legendarySaved = true;
                fight.tension = 68.0F;
                // r61：救命效果保留（张力回弹 + 音效 + 粒子），只是不再额外弹底部文字。
                level.playSound(null, player.blockPosition(), ModSounds.FISHING_TENSION.get(),
                        SoundSource.PLAYERS, 0.7F, 0.6F);
                level.sendParticles(ParticleTypes.ENCHANT, fight.hook.getX(), fight.hook.getY() + 0.3D,
                        fight.hook.getZ(), 12, 0.3D, 0.2D, 0.3D, 0.05D);
                pushState(player, fight.species, FightStatePacket.STAGE_FIGHTING, fight, fight.cast);
            } else {
                finish(fight, Outcome.SNAP);
                return;
            }
        }
        if (fight.progress >= 100.0F) {
            finish(fight, Outcome.CAUGHT);
            return;
        }
        if (fight.ticks > (fight.giant ? MAX_TICKS * 2 : MAX_TICKS)) {
            finish(fight, Outcome.TIMEOUT);
            return;
        }

        fight.syncTick++;
        if (fight.syncTick % SYNC_INTERVAL == 0) {
            pushState(player, fight.species, FightStatePacket.STAGE_FIGHTING, fight, fight.cast);
        }
    }

    private static float bandLow(Fight fight) {
        return fight.exhausted ? 12.0F : BAND_LOW;
    }

    private static float bandHigh(Fight fight) {
        return fight.exhausted ? 100.0F : BAND_LOW + fight.rod.getBandWidth();
    }

    // ------------------------------------------------------------------
    // 结果
    // ------------------------------------------------------------------

    private enum Outcome {
        CAUGHT, SNAP, ESCAPE, TIMEOUT, ABANDON
    }

    private static void finish(Fight fight, Outcome outcome) {
        FIGHTS.remove(fight.player.getUUID());
        ServerPlayer player = fight.player;
        ServerLevel level = (ServerLevel) player.level();
        // 同上：扣耐久、发进度都用玩家此刻手里的那根竿
        ItemStack rodStack = player.getItemInHand(fight.cast.hand);
        if (RodItem.tierOf(rodStack) == null) {
            rodStack = fight.cast.rodStack;
        }

        boolean keepHook = false;
        switch (outcome) {
            case CAUGHT -> {
                catchSound(level, player, fight);
                keepHook = catchAndReel(fight, level, player, rodStack, fight.giant);
                pushState(player, fight.species, FightStatePacket.STAGE_CAUGHT, null, fight.cast);
            }
            case SNAP -> {
                fight.session.fail();
                level.playSound(null, player.blockPosition(), ModSounds.FISHING_SNAP.get(),
                        SoundSource.PLAYERS, 0.7F, 0.95F);
                level.playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK,
                        SoundSource.PLAYERS, 0.5F, 0.6F);
                player.displayClientMessage(Component.translatable("fight.tidebound.snap")
                        .withStyle(ChatFormatting.RED), false);
                damageRod(player, rodStack, fight.cast.hand, 2);
                pushState(player, fight.species, FightStatePacket.STAGE_SNAP, null, fight.cast);
            }
            case ESCAPE -> {
                fight.session.fail();
                level.playSound(null, fight.hook.blockPosition(), SoundEvents.FISHING_BOBBER_SPLASH,
                        SoundSource.PLAYERS, 0.5F, 1.4F);
                level.sendParticles(ParticleTypes.SPLASH, fight.hook.getX(), fight.hook.getY() + 0.1D,
                        fight.hook.getZ(), 8, 0.25D, 0.08D, 0.25D, 0.04D);
                player.displayClientMessage(Component.translatable("fight.tidebound.escape")
                        .withStyle(ChatFormatting.GRAY), false);
                damageRod(player, rodStack, fight.cast.hand, 2);
                pushState(player, fight.species, FightStatePacket.STAGE_ESCAPE, null, fight.cast);
            }
            case TIMEOUT -> {
                fight.session.fail();
                level.playSound(null, fight.hook.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                        SoundSource.PLAYERS, 0.6F, 0.7F);
                player.displayClientMessage(Component.translatable("fight.tidebound.timeout")
                        .withStyle(ChatFormatting.GRAY), false);
                damageRod(player, rodStack, fight.cast.hand, 1);
                pushState(player, fight.species, FightStatePacket.STAGE_TIMEOUT, null, fight.cast);
            }
            default -> clearHud(player);
        }
        if (outcome != Outcome.CAUGHT && LeviathanEvent.isLeviathan(fight.species)) {
            // r71：没钓上来就不说名字，只给一句「它沉回去了」的收尾
            LeviathanEvent.onLost(player);
        }
        FishingDebug.event(fight.cast.tag(), "FIGHT_ENDED", outcome
                + " ticks=" + fight.ticks + " progress=" + Math.round(fight.progress)
                + " tension=" + Math.round(fight.tension) + " keepHook=" + keepHook);
        if (!keepHook) {
            if (fight.hook.isAlive()) {
                fight.hook.discard();
            }
            player.fishing = null;
        }
    }

    /** 上鱼那一下：清脆的小铃 + 水面炸开一小片。稀有鱼音高更亮一点，但不夸张。 */
    private static void catchSound(ServerLevel level, ServerPlayer player, Fight fight) {
        if (LeviathanEvent.isLeviathan(fight.species)) {
            // r71：利维坦的「出水」音效在 FishingRewardManager 的结算闸门里放，
            // 这里不再叠一声普通上鱼铃，免得两种音色打架。
            return;
        }
        RandomSource random = level.getRandom();
        int rank = fight.species.getRarity().ordinal();
        level.playSound(null, player.blockPosition(), ModSounds.FISHING_CATCH.get(), SoundSource.PLAYERS,
                0.75F, 0.95F + rank * 0.035F);
        if (fight.hook.isAlive()) {
            level.sendParticles(ParticleTypes.SPLASH, fight.hook.getX(), fight.hook.getY() + 0.2D,
                    fight.hook.getZ(), 12 + rank * 2, 0.25D, 0.1D, 0.25D, 0.06D);
        }
        level.sendParticles(ParticleTypes.BUBBLE_POP, player.getX(), player.getY() + 1.0D, player.getZ(),
                3 + random.nextInt(3), 0.3D, 0.3D, 0.3D, 0.02D);
    }

    /**
     * 拖上来了：造鱼 → 记账 → 交给 {@link ReelFlight} 从鱼漂那里甩回玩家。
     *
     * <p>这里<b>不会</b>把鱼塞进背包，也不会瞬移。鱼漂要留给飞行过程用 ——
     * 原版鱼线是从玩家手里连到鱼漂的，鱼漂跟着鱼获往回飞，线就自然缩短，
     * 飞行结束才把鱼漂收掉。</p>
     *
     * @return {@code true} 表示鱼漂交给飞行过程管了，这里不要再删
     */
    private static boolean catchAndReel(Fight fight, ServerLevel level, ServerPlayer player,
                                        ItemStack rodStack, boolean giant) {
        Bait bait = fight.session.getUsedBait();
        ItemStack fish = FishingRewardManager.grantCatch(player, fight.session, fight.species,
                fight.rod.getGradeBonus() + (bait == null ? 0 : bait.gradeBonus()),
                fight.rod.getLuck() + (bait == null ? 0.0F : bait.catchLuck()),
                FishingMethod.ROD_FIGHT, fight.hook.blockPosition(), bait == null ? null : bait.getItemId(),
                fight.rod);
        if (fish.isEmpty()) {
            return false;
        }
        // r68：这一场搏鱼是真的打赢了（断线、脱钩、超时都不走这里），成就「百发百中」靠它计数
        TideboundAdvancements.onFightWon(player);
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rodStack, fight.hook, java.util.List.of(fish));
        // 这一竿把这片水又捞了一次：局部捕捞压力 +1（生态恢复靠时间，不靠刷鱼）
        AquaticEcologyManager.onHarvest(level, fight.hook.blockPosition());
        // 收一次竿，鱼竿照原版掉一点耐久
        damageRod(player, rodStack, fight.cast.hand, 1);
        if (giant) {
            // 巨物：额外的特殊记录（聊天栏 + 号角 + 粒子）
            FishingWorldEventManager.giantCaught(player, fight.species, FishItem.getWeight(fish));
        }
        // 漂流瓶是「钓上鱼之后的额外发现」，不替代这一条鱼
        WaterEnvironment env = WaterEnvironment.sample(level, fight.hook.blockPosition());
        FishingWorldEventManager.onCatch(player, level, fight.hook.blockPosition(), env);
        // r68：深海巨物（现有的事件里唯一限定在深水才有的特殊遭遇）
        if (giant && env.zone() == FishSpecies.Ecology.DEEP
                && env.depth() >= FishDrops.LEVIATHAN_MIN_DEPTH) {
            TideboundAdvancements.onAbyssEncounter(player);
        }

        if (ReelFlight.start(player, fight.hook, fight.hook.position(), java.util.List.of(fish),
                fight.rod, FishItem.getWeight(fish))) {
            return true;
        }
        // 连物品实体都生成不了（极少见）：退回安全发放，东西不能丢
        FishingRewardManager.fallback(player, fish);
        return false;
    }

    private static void damageRod(ServerPlayer player, ItemStack rodStack, InteractionHand hand, int amount) {
        if (rodStack.isEmpty() || amount <= 0 || player.getAbilities().instabuild) {
            return;
        }
        rodStack.hurtAndBreak(amount, player, broken -> broken.broadcastBreakEvent(hand));
    }

    /** 玩家退出、死亡、换维度的时候，把这一场收干净，别留下野生的鱼钩。 */
    public static void clear(ServerPlayer player) {
        Fight fight = FIGHTS.remove(player.getUUID());
        Session cast = SESSIONS.remove(player.getUUID());
        FishingHook hook = null;
        if (fight != null) {
            fight.session.fail();
            hook = fight.hook;
        }
        if (cast != null) {
            cast.fishing.fail();
            if (hook == null) hook = cast.hook;
        }
        if (hook != null) {
            // r59：钩子和 player.fishing 一起清。下线、重生、换维度之后玩家手里那根竿
            // 必须还能正常抛，不能留着一个已经不在这个世界里的钩子挡路。
            //
            // 注意顺序：原版鱼钩被删的时候会把「主人身上的 fishing 字段」无条件写成 null，
            // 所以玩家此刻如果已经拿着另一只鱼钩，删完要把它还回去。
            FishingHook current = player.fishing;
            if (hook.isAlive()) hook.discard();
            player.fishing = current == hook ? null : current;
        }
        if (fight != null || cast != null) {
            FishingDebug.event(FishingDebug.tag(fight != null ? fight.cast.debugId : cast.debugId),
                    "SESSION_ABORTED", "state cleared (logout/death/dimension change): fight=" + (fight != null)
                            + " cast=" + (cast != null));
        }
        // 这里不补发「收起 HUD」的包：下线时连接正在关闭，发出去也没意义；
        // 死亡、重生、换维度、退出世界这几种情况，客户端都会换一个 ClientLevel，
        // 那边的 FishingActionPoller 看到 level 变了就会自己清干净。
        HUD_STAGE.remove(player.getUUID());
        HUD_SESSION.remove(player.getUUID());
    }

    // ------------------------------------------------------------------
    // 给客户端发 HUD 状态
    // ------------------------------------------------------------------

    private static int speciesId(FishSpecies species) {
        return species == null ? -1 : species.ordinal();
    }

    /**
     * 把这一竿的状态推给客户端。
     *
     * <p>r59：包上带这一竿的 session id 和调试标记，客户端日志才和服务端对得上号。
     * 调试日志只在<b>阶段真的变了</b>的时候写一行 —— 搏鱼时每 2 tick 一发的同步包不会刷日志。</p>
     *
     * @param fight {@code null} 时只发阶段（等待、咬钩、结束）
     */
    private static void pushState(ServerPlayer player, FishSpecies species, byte stage, Fight fight, Session cast) {
        int sessionId = cast == null ? 0 : cast.debugId;
        boolean debug = FishingDebug.isEnabled();
        // r71：利维坦标记（服务端判定，随包下发；客户端只用来画提示和加大竿子受力）
        boolean legendary = LeviathanEvent.isLeviathan(species);
        FightStatePacket packet;
        if (fight == null) {
            packet = FightStatePacket.stage(stage, speciesId(species), sessionId, debug, legendary);
        } else {
            packet = new FightStatePacket(stage, speciesId(species), sessionId, debug, fight.tension,
                    bandLow(fight), bandHigh(fight),
                    fight.staminaMax <= 0.0F ? 1.0F : fight.stamina / fight.staminaMax,
                    fight.progress, fight.exhausted, fight.lineHeld, legendary);
        }
        HUD_SESSION.put(player.getUUID(), sessionId);
        Byte previous = HUD_STAGE.put(player.getUUID(), stage);
        boolean stageChanged = previous == null || previous.byteValue() != stage;
        if (stageChanged) {
            FishingDebug.event(FishingDebug.tag(sessionId), "HUD_PACKET_SENT", "stage=" + stageName(stage)
                    + " species=" + (species == null ? "-" : species.getId())
                    + " session=" + String.format("%08x", sessionId));
        }
        ModNetwork.sendFightState(player, packet);
    }

    /** 日志里读得懂的阶段名。 */
    private static String stageName(byte stage) {
        return switch (stage) {
            case FightStatePacket.STAGE_NONE -> "NONE";
            case FightStatePacket.STAGE_WAITING -> "WAITING";
            case FightStatePacket.STAGE_APPROACH -> "APPROACH";
            case FightStatePacket.STAGE_BITING -> "BITING";
            case FightStatePacket.STAGE_FIGHTING -> "FIGHTING";
            case FightStatePacket.STAGE_CAUGHT -> "CAUGHT";
            case FightStatePacket.STAGE_SNAP -> "SNAP";
            case FightStatePacket.STAGE_ESCAPE -> "ESCAPE";
            case FightStatePacket.STAGE_TIMEOUT -> "TIMEOUT";
            case FightStatePacket.STAGE_LOST_BITE -> "LOST_BITE";
            default -> "?" + stage;
        };
    }

    /** 把 HUD 收起来（只发一次，不重复刷包）。 */
    private static void clearHud(ServerPlayer player) {
        Byte previous = HUD_STAGE.get(player.getUUID());
        if (previous != null && previous == FightStatePacket.STAGE_NONE) {
            return;
        }
        HUD_STAGE.put(player.getUUID(), FightStatePacket.STAGE_NONE);
        int sessionId = HUD_SESSION.getOrDefault(player.getUUID(), 0);
        FishingDebug.event(FishingDebug.tag(sessionId), "HUD_PACKET_SENT", "stage=NONE (HUD closed)");
        ModNetwork.sendFightState(player,
                FightStatePacket.stage(FightStatePacket.STAGE_NONE, -1, sessionId, FishingDebug.isEnabled()));
    }

    // ------------------------------------------------------------------
    // 环境
    // ------------------------------------------------------------------

    /** 钩子底下是浅水还是深水：往下数 24 格水，10 格以上算深。 */
    public static FishSpecies.Habitat habitatAt(ServerLevel level, BlockPos pos) {
        return FishDrops.habitatAt(level, pos);
    }

    public static boolean isNight(ServerLevel level) {
        long time = level.getDayTime() % 24000L;
        return time >= 13000L && time <= 23000L;
    }

    /** 提示用：这一档竿子在当前水域大概能碰上什么。 */
    public static FishSpecies sample(ServerLevel level, BlockPos pos, RodTier tier) {
        return FishDrops.roll(level.getRandom(), habitatAt(level, pos), isNight(level), tier);
    }
}
