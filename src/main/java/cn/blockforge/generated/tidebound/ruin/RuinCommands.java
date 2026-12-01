package cn.blockforge.generated.tidebound.ruin;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.stream.Collectors;

public final class RuinCommands {
    private RuinCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var locate = Commands.literal("locate").requires(s -> s.hasPermission(2));
        for (RuinKind kind : RuinKind.values()) {
            locate.then(Commands.literal(kind.id).executes(c -> locate(c.getSource(), kind)));
        }
        dispatcher.register(Commands.literal("tidebound")
                .then(Commands.literal("structures").executes(c -> status(c.getSource())))
                .then(locate)
                .then(Commands.literal("debug").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("structures").executes(c -> diagnose(c.getSource())))));
    }

    private static int status(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        var state = level.getChunkSource().getGeneratorState();
        var templates = level.getStructureManager();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        BlockPos pos = BlockPos.containing(source.getPosition());
        tell(source, "维度=" + level.dimension().location() + "，群系=" + biomeAt(level, pos)
                + "，建造Y=[" + level.getMinBuildHeight() + "," + level.getMaxBuildHeight() + ")，海平面="
                + level.getSeaLevel() + "，生成建筑=" + level.structureManager().shouldGenerateStructures());
        for (RuinKind kind : RuinKind.values()) {
            var entry = registry.getHolder(kind.key()).orElse(null);
            var set = sets.get(kind.key().location());
            var placement = set != null && set.placement() instanceof RandomSpreadStructurePlacement random ? random : null;
            var structure = entry != null && entry.value() instanceof UnderwaterRuin ruin && ruin.kind() == kind ? ruin : null;
            boolean inSet = structure != null && set != null && set.structures().stream().anyMatch(e -> e.structure().value() == structure);
            boolean active = inSet && level.structureManager().shouldGenerateStructures()
                    && state.getPlacementsForStructure(entry).contains(set.placement());
            tell(source, kind.key().location() + " | 结构=" + (structure != null ? "已注册" : "缺失或不符")
                    + " | 类型=" + (structure == null ? "—" : BuiltInRegistries.STRUCTURE_TYPE.getKey(structure.type()))
                    + " | 结构集=" + (inSet ? "已加载" : "缺失或不符") + " | 当前生成器=" + (active ? "参与" : "不参与")
                    + (placement == null ? "" : " | 间距/分隔=" + placement.spacing() + "/" + placement.separation() + " 区块")
                    + " | 最小水深/最大坡度/最小覆水=" + kind.minDepth + "/" + kind.maxSlope + "/" + kind.topCover);
            if (structure != null) tell(source, "  群系：" + structure.biomes().stream()
                    .map(b -> b.unwrapKey().map(k -> k.location().toString()).orElse("未命名")).sorted().collect(Collectors.joining(", ")));
            for (String variant : kind.variants) {
                var id = kind.templateId(variant);
                boolean loaded = templates.get(id).filter(t -> RuinPiece.hasTemplateContent(t, id)).isPresent();
                tell(source, "  模板 " + id + "：" + (loaded ? "已加载，包含主宝箱" : "缺失或无主宝箱"));
            }
        }
        return 1;
    }

    private static int locate(CommandSourceStack source, RuinKind kind) {
        var level = source.getLevel();
        var chunks = level.getChunkSource();
        var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(kind.key()).orElse(null);
        if (holder == null || !level.structureManager().shouldGenerateStructures()
                || chunks.getGeneratorState().getPlacementsForStructure(holder).isEmpty()) {
            source.sendFailure(Component.translatable("command.tidebound.ruins.inactive", kind.key().location().toString()));
            return 0;
        }
        // Delegate to the same command used by Minecraft, including its radius, output and clickable position.
        return source.getServer().getCommands().performPrefixedCommand(source, "locate structure " + kind.key().location());
    }

    private static int diagnose(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        var cache = level.getChunkSource();
        var gen = cache.getGenerator();
        var state = cache.getGeneratorState();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        BlockPos pos = BlockPos.containing(source.getPosition());
        ChunkPos here = new ChunkPos(pos);
        tell(source, "附近候选预检：" + level.dimension().location() + "，当前群系=" + biomeAt(level, pos) + "，区块 " + here
                + "；每类最近 3 个候选，不加载区块。已生成旧区块不补建。");
        for (RuinKind kind : RuinKind.values()) {
            var holder = registry.getHolder(kind.key()).orElse(null);
            var set = sets.get(kind.key().location());
            if (holder == null || !(holder.value() instanceof UnderwaterRuin ruin) || set == null
                    || !(set.placement() instanceof RandomSpreadStructurePlacement placement)
                    || !state.getPlacementsForStructure(holder).contains(placement) || !level.structureManager().shouldGenerateStructures()) {
                tell(source, kind.id + "：不参与当前维度生成，请先看 /tidebound structures");
                continue;
            }
            int spacing = placement.spacing();
            int rx = Math.floorDiv(here.x, spacing), rz = Math.floorDiv(here.z, spacing);
            var candidates = new ArrayList<ChunkPos>();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                candidates.add(placement.getPotentialStructureChunk(state.getLevelSeed(), (rx + dx) * spacing, (rz + dz) * spacing));
            }
            candidates.sort(Comparator.comparingLong(p -> (long) (p.x - here.x) * (p.x - here.x) + (long) (p.z - here.z) * (p.z - here.z)));
            for (var candidate : candidates.subList(0, 3)) {
                var loaded = cache.getChunkNow(candidate.x, candidate.z);
                var start = loaded == null ? null : loaded.getStartForStructure(ruin);
                String preview = ruin.diagnose(new Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                        cache.randomState(), level.getStructureManager(), state.getLevelSeed(), candidate, level, ruin.biomes()::contains));
                String result;
                if (start != null && start.isValid()) {
                    boolean present = RuinSites.isPresent(level, start, kind);
                    result = "已存结构起点；已加载区块内核验实体建筑=" + present + "；范围中心="
                            + start.getBoundingBox().getCenter().toShortString();
                    for (var piece : start.getPieces()) if (piece instanceof RuinPiece rp) {
                        result += "；主宝箱=" + rp.mainChestPositions(kind).stream().map(BlockPos::toShortString).collect(Collectors.joining(" / "));
                    }
                } else if (!placement.isStructureChunk(state, candidate.x, candidate.z)) {
                    result = "原版放置规则未通过（频率或排斥区）";
                } else {
                    result = loaded == null ? "区块未加载，未读取存档起点" : "已生成区块无起点";
                }
                tell(source, kind.id + " " + candidate + "（间距/分隔=" + spacing + "/" + placement.separation()
                        + " 区块）：" + result + "；当前配置预检：" + preview);
            }
        }
        return 1;
    }

    private static String biomeAt(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        var biome = chunk == null ? level.getUncachedNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2)
                : level.getBiome(pos);
        return biome.unwrapKey().map(k -> k.location().toString()).orElse("未命名");
    }

    private static void tell(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
