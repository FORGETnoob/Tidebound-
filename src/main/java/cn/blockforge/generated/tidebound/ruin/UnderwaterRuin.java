package cn.blockforge.generated.tidebound.ruin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.Optional;
import java.util.function.Consumer;

public final class UnderwaterRuin extends Structure {
    public static final Codec<UnderwaterRuin> CODEC = RecordCodecBuilder.create(i -> i.group(
            settingsCodec(i), RuinKind.CODEC.fieldOf("kind").forGetter(s -> s.kind)
    ).apply(i, UnderwaterRuin::new));
    private final RuinKind kind;

    public UnderwaterRuin(StructureSettings settings, RuinKind kind) {
        super(settings);
        this.kind = kind;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        return evaluate(ctx, null);
    }

    public String diagnose(GenerationContext ctx) {
        var detail = new StringBuilder();
        evaluate(ctx, detail::append);
        return detail.toString();
    }

    private Optional<GenerationStub> evaluate(GenerationContext ctx, Consumer<String> detail) {
        var generator = ctx.chunkGenerator();
        int x = ctx.chunkPos().getMiddleBlockX(), z = ctx.chunkPos().getMiddleBlockZ();
        int minBuildHeight = ctx.heightAccessor().getMinBuildHeight();
        int maxBuildHeight = ctx.heightAccessor().getMaxBuildHeight();
        int worldHeight = ctx.heightAccessor().getHeight();
        int seaLevel = generator.getSeaLevel();
        int minSampleY = Math.max(minBuildHeight, generator.getMinY());
        int maxSampleY = (int) Math.min(maxBuildHeight, (long) generator.getMinY() + generator.getGenDepth());
        if (detail != null) detail.accept("X/Z=" + x + "/" + z + "，建造Y=[" + minBuildHeight + "," + maxBuildHeight
                + ")，世界高度=" + worldHeight + "，海平面=" + seaLevel + "；");
        if (minSampleY >= maxSampleY) return reject(detail, "生成器与维度没有共同的建造高度");

        // The fallback Y only labels dry candidates in diagnostics. Biome validation uses the actual surface.
        String conflict = null;
        if (nearCandidate(ctx, new ResourceLocation("minecraft", "ocean_monuments"), 2)) {
            conflict = "距原版海底神殿的候选中心不足 3 区块";
        } else if (kind != RuinKind.MERCHANT && nearCandidate(ctx, RuinKind.MERCHANT.key().location(), 1)) {
            conflict = "距沉没商船候选中心不足 2 区块";
        } else if (kind == RuinKind.SHRINE && nearCandidate(ctx, RuinKind.STATION.key().location(), 2)) {
            conflict = "距深海研究站候选中心不足 3 区块";
        }
        if (detail == null && conflict != null) return Optional.empty();
        if (detail != null && conflict != null) detail.accept("放置间隔冲突：" + conflict + "；");

        WaterColumn center = sample(ctx, x, z, minSampleY, maxSampleY);
        int biomeY = center.surfaceY != null ? center.surfaceY
                : (int) Math.max(minSampleY, Math.min(maxSampleY - 1L, (long) seaLevel - 1));
        var biome = ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(biomeY),
                QuartPos.fromBlock(z), ctx.randomState().sampler());
        boolean oceanBiome = ctx.validBiome().test(biome);
        if (detail == null && (!oceanBiome || center.failure != null || center.depth() < kind.minDepth)) return Optional.empty();
        if (detail != null) detail.accept("候选群系=" + biome.unwrapKey().map(k -> k.location().toString()).orElse("未命名")
                + "（Y=" + biomeY + "）" + (oceanBiome ? "" : "，群系不符") + "；中心" + center.describe() + "；");
        if (center.failure != null) return reject(detail, center.failure);
        var templateId = kind.templateId(kind.variants[ctx.random().nextInt(kind.variants.length)]);
        var template = ctx.structureTemplateManager().get(templateId).orElse(null);
        if (template == null || !RuinPiece.hasTemplateContent(template, templateId)) {
            return reject(detail, "模板缺失或缺少主要宝箱：" + templateId);
        }
        Rotation rotation = Rotation.getRandom(ctx.random());
        var settings = RuinPiece.settings(rotation);
        var relative = template.getBoundingBox(settings, BlockPos.ZERO);
        BlockPos origin = new BlockPos(x - relative.minX() - relative.getXSpan() / 2, 0,
                z - relative.minZ() - relative.getZSpan() / 2);
        var footprint = template.getBoundingBox(settings, origin);
        int lowestSeabed = center.seabedY, highestSeabed = center.seabedY;
        int waterSurfaceY = center.surfaceY, minDepth = center.depth();
        String firstBadColumn = null;
        // The center and a 5×5 grid including the rotated footprint edges must share a submerged vertical band.
        int[] order = {2, 0, 4, 1, 3};
        for (int i : order) for (int j : order) {
            int wx = footprint.minX() + (footprint.getXSpan() - 1) * i / 4;
            int wz = footprint.minZ() + (footprint.getZSpan() - 1) * j / 4;
            if (wx == x && wz == z) continue;
            WaterColumn column = sample(ctx, wx, wz, minSampleY, maxSampleY);
            if (column.failure != null) {
                if (detail == null) return Optional.empty();
                if (firstBadColumn == null) firstBadColumn = "采样 X/Z=" + wx + "/" + wz + "，" + column.failure + "，" + column.describe();
                continue;
            }
            waterSurfaceY = Math.min(waterSurfaceY, column.surfaceY);
            minDepth = Math.min(minDepth, column.depth());
            lowestSeabed = Math.min(lowestSeabed, column.seabedY);
            highestSeabed = Math.max(highestSeabed, column.seabedY);
            if (detail == null && (minDepth < kind.minDepth || highestSeabed - lowestSeabed > kind.maxSlope)) {
                return Optional.empty();
            }
        }
        int slope = highestSeabed - lowestSeabed;
        int structureBottomY = highestSeabed + 1;
        int structureTopY = structureBottomY + relative.getYSpan() - 1;
        int topCover = waterSurfaceY - structureTopY;
        if (detail != null) detail.accept(templateId + "，最低水面Y=" + waterSurfaceY + "，海床Y=" + lowestSeabed + " 至 "
                + highestSeabed + "，最浅水深=" + minDepth + "/" + kind.minDepth + "，坡度=" + slope + "/" + kind.maxSlope
                + "，底部Y=" + structureBottomY + "，顶部Y=" + structureTopY + "，顶部覆盖=" + topCover + "/" + kind.topCover + "；");
        if (!oceanBiome) return reject(detail, "候选水面群系不在允许列表");
        if (conflict != null) return reject(detail, conflict);
        if (firstBadColumn != null) return reject(detail, firstBadColumn);
        if (minDepth < kind.minDepth) return reject(detail, "最浅水深不足 " + kind.minDepth + " 格");
        if (slope > kind.maxSlope) return reject(detail, "海床坡度超过 " + kind.maxSlope + " 格");
        if (structureTopY >= maxBuildHeight) return reject(detail, "建筑顶部超出建造范围");
        if (topCover < kind.topCover) return reject(detail, "建筑顶部的连续覆水不足 " + kind.topCover + " 格");
        BlockPos at = origin.atY(structureBottomY);
        if (detail != null) detail.accept("通过");
        // Vanilla repeats the biome check at the anchor. The piece is placed at the measured seabed.
        return Optional.of(new GenerationStub(new BlockPos(x, center.surfaceY, z), builder ->
                builder.addPiece(new RuinPiece(ctx.structureTemplateManager(), templateId, at, rotation))));
    }

    private record WaterColumn(Integer surfaceY, Integer seabedY, String failure) {
        int depth() { return surfaceY - seabedY; }

        String describe() {
            return "水面Y=" + (surfaceY == null ? "无" : surfaceY) + "，海床Y=" + (seabedY == null ? "无" : seabedY)
                    + "，水深=" + (surfaceY == null || seabedY == null ? "—" : depth());
        }
    }

    private static WaterColumn sample(GenerationContext ctx, int x, int z, int minY, int maxY) {
        var column = ctx.chunkGenerator().getBaseColumn(x, z, ctx.heightAccessor(), ctx.randomState());
        if (column == null) return new WaterColumn(null, null, "生成器未提供地形列");
        int y = maxY - 1;
        while (y >= minY && column.getBlock(y).isAir()) y--;
        // Permit natural ice above a water column while rejecting buried aquifers under solid terrain.
        while (y >= minY && column.getBlock(y).is(net.minecraft.tags.BlockTags.ICE)) y--;
        if (y < minY || !column.getBlock(y).getFluidState().is(FluidTags.WATER)) {
            return new WaterColumn(null, null, "地表没有水柱（首个非空气非冰方块 Y=" + y + "）");
        }
        int waterSurfaceY = y;
        while (y >= minY && column.getBlock(y).getFluidState().is(FluidTags.WATER)) y--;
        if (y < minY) return new WaterColumn(waterSurfaceY, null, "水柱到达生成下界仍无海床");
        var solid = Heightmap.Types.OCEAN_FLOOR_WG.isOpaque();
        if (y == minY || !solid.test(column.getBlock(y)) || !solid.test(column.getBlock(y - 1))) {
            return new WaterColumn(waterSurfaceY, y, "水柱断开或海床缺少连续支撑");
        }
        return new WaterColumn(waterSurfaceY, y, null);
    }

    private static Optional<GenerationStub> reject(Consumer<String> detail, String reason) {
        if (detail != null) detail.accept(reason);
        return Optional.empty();
    }

    public RuinKind kind() { return kind; }

    private static boolean nearCandidate(GenerationContext ctx, ResourceLocation set, int radius) {
        var structureSet = ctx.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(set);
        if (structureSet == null || !(structureSet.placement() instanceof RandomSpreadStructurePlacement placement)) return false;
        ChunkPos here = ctx.chunkPos();
        int spacing = placement.spacing();
        for (int rx = Math.floorDiv(here.x - radius, spacing); rx <= Math.floorDiv(here.x + radius, spacing); rx++) {
            for (int rz = Math.floorDiv(here.z - radius, spacing); rz <= Math.floorDiv(here.z + radius, spacing); rz++) {
                ChunkPos other = placement.getPotentialStructureChunk(ctx.seed(), rx * spacing, rz * spacing);
                if (Math.abs(here.x - other.x) <= radius && Math.abs(here.z - other.z) <= radius) return true;
            }
        }
        return false;
    }

    @Override
    public StructureType<?> type() { return RuinRegistries.TYPE.get(); }
}
