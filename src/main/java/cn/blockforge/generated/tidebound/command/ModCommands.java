package cn.blockforge.generated.tidebound.command;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.aquarium.AquariumManager;
import cn.blockforge.generated.tidebound.ecology.AquaticEcologyManager;
import cn.blockforge.generated.tidebound.ecology.WaterEnvironment;
import cn.blockforge.generated.tidebound.fishing.FishingWorldEventManager;
import cn.blockforge.generated.tidebound.fish.FishModels;
import cn.blockforge.generated.tidebound.entity.LiveFishEntity;
import cn.blockforge.generated.tidebound.entity.ShipEntity;
import cn.blockforge.generated.tidebound.entity.ShipGeometry;
import cn.blockforge.generated.tidebound.guide.GuideGrant;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.registry.ModEntities;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;

import java.util.List;
import java.util.Locale;

/**
 * 开发用调试命令。
 *
 * <pre>
 * /tidebound modeltest &lt;鱼种&gt;   —— 当场召出一条鱼并打印它的模型信息
 * /tidebound boatdebug          —— 打印船的水线状态，并开一个 600 tick 的静止浮力测试
 * /tidebound guide              —— 补发一本《潮汐纪行指南》（书丢了时用）
 * /tidebound ecology            —— 打印脚下这片水的环境判定（r48）
 * /tidebound event &lt;类型&gt;       —— 手动触发漂流瓶 / 迁徙（调试用，r48）
 * /tidebound aquarium           —— 扫一遍脚下这片水，看它算不算水族箱（r48）
 * </pre>
 *
 * <p>命令只是在世界里放东西、打日志，不改任何玩法数据。单人存档里不需要开作弊也能用；
 * 多人服务器要 OP（等级 2）。</p>
 */
public final class ModCommands {
    /** 船静置测试的时长：600 tick = 30 秒。 */
    private static final int BOAT_PROBE_TICKS = 600;

    private ModCommands() {
    }

    private static boolean canDebug(CommandSourceStack source) {
        return source.hasPermission(2) || (source.getServer() != null && source.getServer().isSingleplayer());
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        cn.blockforge.generated.tidebound.ruin.RuinCommands.register(dispatcher);
        dispatcher.register(Commands.literal("tidebound")
                .then(Commands.literal("journal")
                        .executes(c -> cn.blockforge.generated.tidebound.journal.RuinDiscoveries.summary(c.getSource().getPlayerOrException()))
                        .then(Commands.literal("page").then(Commands.argument("page", IntegerArgumentType.integer(1))
                                .executes(c -> cn.blockforge.generated.tidebound.journal.RuinDiscoveries.summary(
                                        c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "page")))))
                        .then(Commands.argument("entry", IntegerArgumentType.integer(1))
                                .executes(c -> cn.blockforge.generated.tidebound.journal.RuinDiscoveries.open(
                                        c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "entry"))))));
        dispatcher.register(Commands.literal("tidebound")
                .then(Commands.literal("modeltest").requires(ModCommands::canDebug)
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (FishSpecies species : FishSpecies.values()) {
                                        builder.suggest(species.getId());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(context -> modelTest(context.getSource(),
                                        StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("boatdebug").requires(ModCommands::canDebug)
                        .executes(context -> boatDebug(context.getSource(), BOAT_PROBE_TICKS))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(20, 12000))
                                .executes(context -> boatDebug(context.getSource(),
                                        IntegerArgumentType.getInteger(context, "ticks")))))
                .then(Commands.literal("textdebug").requires(ModCommands::canDebug)
                        .executes(context -> textDebug(context.getSource())))
                .then(Commands.literal("guide").requires(ModCommands::canDebug)
                        .executes(context -> guide(context.getSource())))
                .then(Commands.literal("ecology").requires(ModCommands::canDebug)
                        .executes(context -> ecology(context.getSource())))
                .then(Commands.literal("aquarium").requires(ModCommands::canDebug)
                        .executes(context -> aquarium(context.getSource())))
                .then(Commands.literal("fishingdebug").requires(ModCommands::canDebug)
                        .executes(context -> fishingDebug(context.getSource(), null))
                        .then(Commands.literal("on")
                                .executes(context -> fishingDebug(context.getSource(), true)))
                        .then(Commands.literal("off")
                                .executes(context -> fishingDebug(context.getSource(), false))))
                .then(Commands.literal("event").requires(ModCommands::canDebug)
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    builder.suggest("bottle");
                                    builder.suggest("migration");
                                    return builder.buildFuture();
                                })
                                .executes(context -> event(context.getSource(),
                                        StringArgumentType.getString(context, "type"))))));
    }

    /**
     * 补发一本教程书。
     *
     * <p>自动发放一辈子只有一次（书丢了也不补），所以给一条手动命令兜底：
     * 把书掉进岩浆、或者塞进箱子忘了的玩家，输一次就能再拿到。
     * 命令只是给物品，不改存档里的「已领取」标记。</p>
     */
    private static int guide(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (CommandSyntaxException exception) {
            source.sendFailure(Component.literal("这个子命令要由玩家执行（控制台没有背包）。"));
            return 0;
        }
        GuideGrant.forceGive(player);
        say(source, "已补发一本《潮汐纪行指南》，右键翻开。", ChatFormatting.AQUA);
        return 1;
    }

    /** 外观展示验收：打印这条鱼用的是贴图集第几格、画面多大、水里多长，并把它召出来。 */
    private static int modelTest(CommandSourceStack source, String id) {
        FishSpecies species = FishSpecies.byId(id);
        if (species == null || !species.getId().equals(id)) {
            source.sendFailure(Component.literal("没有这条鱼：" + id
                    + "。可用的有 " + FishSpecies.values().length + " 种，输入 id 时不会自动补全就说明拼错了。"));
            return 0;
        }
        boolean dataOk = FishModels.dataExists();
        say(source, "物种 ID：" + species.getId() + "（" + species.getTranslationKey() + "）",
                ChatFormatting.GOLD);
        say(source, "画法：立体模型（身体 / 头 / 尾 / 鳍拼出来的方块模型，游动时摆尾）",
                ChatFormatting.GRAY);
        say(source, "外观数据：" + (dataOk ? "已读取" : "缺失！file: assets/tidebound/fish_models.json"),
                dataOk ? ChatFormatting.GRAY : ChatFormatting.RED);
        say(source, FishModels.describe(species), ChatFormatting.GRAY);
        say(source, "全部 " + FishSpecies.values().length + " 种鱼的模型数据："
                        + (FishModels.complete() ? "齐全" : "有缺失，检查 fish_models.json"),
                FishModels.complete() ? ChatFormatting.GREEN : ChatFormatting.RED);

        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 1;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 target = eye.add(player.getLookAngle().scale(2.0D));
        LiveFishEntity fish = ModEntities.LIVE_FISH.get().create(player.serverLevel());
        if (fish == null) {
            source.sendFailure(Component.literal("活鱼实体创建失败：检查实体注册。"));
            return 0;
        }
        fish.moveTo(target.x, target.y, target.z, player.getYRot(), 0.0F);
        fish.setFishSpecies(species);
        player.serverLevel().addFreshEntity(fish);
        say(source, "已在你面前 2 格处放出一条 " + Component.translatable(species.getTranslationKey()).getString()
                + "（朝你站的方向）。", ChatFormatting.AQUA);
        return 1;
    }

    /**
     * 船的水线自检：先报现状，再开一个静止测试（默认 600 tick = 30 秒）。
     *
     * <p>报的全是<b>真实几何</b>算出来的世界坐标：模型原点（水线）、龙骨、舷缘、甲板、座位，
     * 以及 AABB 的上下沿。水线误差用的是「模型水线 - 水面」，不是「实体 Y - 水面」。</p>
     */
    private static int boatDebug(CommandSourceStack source, int ticks) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("这个命令要玩家在游戏里执行（要在世界里找船）。"));
            return 0;
        }
        ShipEntity ship = findShip(player);
        if (ship == null) {
            source.sendFailure(Component.literal("附近 10 格内没有钓鱼艇：先把船放到水里，或者先上船。"));
            return 0;
        }
        say(source, "钓鱼艇：" + entityName(ship) + "，方块位置 " + ship.centerBlock().toShortString(),
                ChatFormatting.GOLD);
        for (String line : ship.describeState()) {
            say(source, line, ChatFormatting.GRAY);
        }
        say(source, String.format(Locale.ROOT,
                        "模型常量：吃水 %.3f，主甲板高出水线 %.3f，舷缘高出水线 %.3f，"
                                + "碰撞箱高 %.3f，模型抬高 %.3f，船体 %.2f × %.2f",
                        ShipGeometry.HULL_DRAFT, ShipGeometry.MODEL_DECK_TOP_Y,
                        ShipGeometry.MODEL_GUNWALE_TOP_Y, ShipGeometry.PHYSICS_HEIGHT,
                        ShipGeometry.MODEL_RENDER_OFFSET_Y,
                        ShipGeometry.HULL_LENGTH, ShipGeometry.HULL_BEAM),
                ChatFormatting.GRAY);
        double surface = ship.waterSurfaceY();
        if (!Double.isNaN(surface)) {
            say(source, String.format(Locale.ROOT,
                            "按几何算的静止目标：实体 Y=%.3f，水线 Y=%.3f，龙骨 Y=%.3f，甲板 Y=%.3f；"
                                    + "现在的误差 %+.3f",
                            ShipGeometry.spawnY(surface), surface,
                            surface + ShipGeometry.MODEL_HULL_BOTTOM_Y,
                            surface + ShipGeometry.MODEL_DECK_TOP_Y,
                            ship.waterlineError()),
                    ChatFormatting.DARK_AQUA);
        }
        if (ship.probeTicksLeft() > 0) {
            say(source, "上一次测试还没跑完（还剩 " + ship.probeTicksLeft() + " tick），这次重新计时。",
                    ChatFormatting.YELLOW);
        }
        ship.startStabilityProbe(ticks, player);
        say(source, "开始 " + ticks + " tick（" + (ticks / 20) + " 秒）静止浮力测试：这期间别上船、别开船，"
                + "跑完会把结果发到聊天栏。", ChatFormatting.AQUA);
        if (ship.probeReport() != null) {
            for (String line : ship.probeReport().split("\n")) {
                say(source, "上一次结果：" + line, ChatFormatting.AQUA);
            }
        }
        return 1;
    }

    /** 吃鱼文本排查：只影响日志，不会给玩家发任何游戏内提示。 */
    private static int textDebug(CommandSourceStack source) {
        boolean on = cn.blockforge.generated.tidebound.event.FishEatingEvents.toggleDebug(source);
        say(source, on
                        ? "吃鱼文本日志：开。之后开始吃 / 吃完一条鱼，会把物品 ID、翻译键、当前客户端语言"
                                + "写进日志（logs/latest.log），游戏里不会弹任何提示。再执行一次关闭。"
                        : "吃鱼文本日志：关。",
                ChatFormatting.AQUA);
        return 1;
    }

    private static ShipEntity findShip(ServerPlayer player) {
        if (player.getVehicle() instanceof ShipEntity ship) {
            return ship;
        }
        AABB box = player.getBoundingBox().inflate(10.0D);
        List<ShipEntity> ships = player.serverLevel().getEntitiesOfClass(ShipEntity.class, box);
        if (ships.isEmpty()) {
            return null;
        }
        ShipEntity best = ships.get(0);
        double bestDistance = best.distanceToSqr(player);
        for (ShipEntity candidate : ships) {
            double distance = candidate.distanceToSqr(player);
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static String entityName(Entity entity) {
        return entity.getName().getString();
    }

    /** 打印脚下这片水的环境判定（开发/测试用）。 */
    private static int ecology(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        BlockPos water = player.isInWater() ? player.blockPosition() : nearestWater(level, player.blockPosition());
        if (water == null) {
            say(source, "附近 16 格内没有水", ChatFormatting.RED);
            return 0;
        }
        WaterEnvironment env = WaterEnvironment.sample(level, water);
        say(source, String.format(Locale.ROOT,
                "水域=%s 水深=%d 水柱=%d 水流=%s 水草=%s",
                env.zone(), env.depth(), env.room(), env.flow().getId(), env.plants()), ChatFormatting.WHITE);
        say(source, String.format(Locale.ROOT, "时段=%s 天气=%s 捕捞压力=%.1f",
                env.time().getId(), env.weather().getId(), env.pressure()), ChatFormatting.WHITE);
        AquaticEcologyManager ecology = AquaticEcologyManager.get(level);
        FishSpecies migrant = ecology.migrationSpecies(water, level.getGameTime());
        say(source, migrant == null ? "迁徙=无"
                : "迁徙=" + migrant.getId() + " 剩余 " + ecology.migrationLeft(water, level.getGameTime()) + " tick",
                ChatFormatting.GRAY);
        return 1;
    }

    /** 扫一遍脚下水体，看它算不算水族箱。 */
    private static int aquarium(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        BlockPos water = player.isInWater() ? player.blockPosition() : nearestWater(level, player.blockPosition());
        if (water == null) {
            say(source, "附近 16 格内没有水", ChatFormatting.RED);
            return 0;
        }
        AquariumManager.Scan scan = AquariumManager.scan(level, water);
        say(source, scan.tank()
                ? "算水族箱：" + scan.volume() + " 格水 / 深 " + scan.depth() + " / 水草 " + scan.plants()
                : "不算水族箱：" + AquariumManager.reasonKey(scan.reason()), ChatFormatting.WHITE);
        return 1;
    }

    /** 手动触发一个世界事件（调试用）。 */
    private static int event(CommandSourceStack source, String type) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        BlockPos water = player.isInWater() ? player.blockPosition() : nearestWater(level, player.blockPosition());
        BlockPos pos = water == null ? player.blockPosition() : water;
        switch (type) {
            case "bottle" -> {
                ItemStack bottle = cn.blockforge.generated.tidebound.item.ShipwreckLogItem
                        .create(level.getRandom(), level, player, pos);
                player.getInventory().placeItemBackInInventory(bottle);
                say(source, "已发放一份沉船日志", ChatFormatting.GOLD);
            }
            case "migration" -> {
                boolean started = FishingWorldEventManager.startMigrationAt(level, pos);
                say(source, started ? "已开始一次迁徙" : "这里触发不了迁徙（没水/没合适的鱼）",
                        started ? ChatFormatting.GREEN : ChatFormatting.RED);
            }
            default -> {
                say(source, "未知事件：" + type, ChatFormatting.RED);
                return 0;
            }
        }
        return 1;
    }

    /** 以中心为原点找最近的一格水（最多 16 格）。 */
    private static BlockPos nearestWater(ServerLevel level, BlockPos center) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int radius = 1; radius <= 16; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dy = 6; dy >= -8; dy--) {
                        cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                        if (level.getFluidState(cursor).is(FluidTags.WATER)) {
                            return cursor.immutable();
                        }
                    }
                }
            }
        }
        return null;
    }

    /**
     * r59：钓鱼链路调试日志开关。
     *
     * <p>打开以后，抛竿 / 选饵 / 咬钩 / 进入搏鱼 / 阶段切换 / 结束原因都会写一行日志，
     * 每条都带这一竿的 session id（{@code [fishing #1a2b3c4d]}），单人存档里
     * 客户端与服务端是同一个 JVM，两边的日志能直接对上。</p>
     *
     * @param wanted {@code null} = 切换
     */
    private static int fishingDebug(CommandSourceStack source, Boolean wanted) {
        boolean state = wanted == null ? !cn.blockforge.generated.tidebound.fishing.FishingDebug.isEnabled() : wanted;
        cn.blockforge.generated.tidebound.fishing.FishingDebug.setEnabled(state);
        if (state) {
            say(source, "钓鱼调试日志：开。抛竿、选饵、咬钩、搏鱼、结束原因都会写进日志，每条带 [fishing #xxxxxxxx]。",
                    ChatFormatting.AQUA);
            TideboundMod.LOGGER.info("[fishing] debug logging enabled by {}", source.getTextName());
        } else {
            say(source, "钓鱼调试日志：关。", ChatFormatting.GRAY);
        }
        return 1;
    }

    private static void say(CommandSourceStack source, String text, ChatFormatting color) {
        source.sendSuccess(() -> Component.literal(text).withStyle(color), false);
    }
}
