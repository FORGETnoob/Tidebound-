package cn.blockforge.generated.tidebound.ruin;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class RuinPiece extends TemplateStructurePiece {
    RuinPiece(StructureTemplateManager manager, ResourceLocation template, BlockPos at, Rotation rotation) {
        super(RuinRegistries.PIECE.get(), 0, manager, template, template.toString(), settings(rotation), at);
    }

    RuinPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(RuinRegistries.PIECE.get(), tag, context.structureTemplateManager(),
                id -> settings(Rotation.valueOf(tag.getString("Rot"))));
    }

    static StructurePlaceSettings settings(Rotation rotation) {
        return new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true).setKeepLiquids(false);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", getRotation().name());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
        super.postProcess(level, structures, generator, random, clip, chunk, pivot);
        var box = getBoundingBox();
        int y = templatePosition().getY();
        // Only foundation blocks that this template placed; never fill dry caves below.
        var cursor = new BlockPos.MutableBlockPos();
        for (int x = Math.max(box.minX(), clip.minX()); x <= Math.min(box.maxX(), clip.maxX()); x++) {
            for (int z = Math.max(box.minZ(), clip.minZ()); z <= Math.min(box.maxZ(), clip.maxZ()); z++) {
                if (!level.getBlockState(cursor.set(x, y, z)).is(Blocks.COBBLESTONE)) continue;
                for (int n = 1; n <= 5; n++) {
                    cursor.set(x, y - n, z);
                    if (!level.getFluidState(cursor).is(FluidTags.WATER) || !clip.isInside(cursor)) break;
                    level.setBlock(cursor, Blocks.COBBLESTONE.defaultBlockState(), 2);
                }
            }
        }
    }

    static boolean hasTemplateContent(StructureTemplate template, ResourceLocation id) {
        for (RuinKind kind : RuinKind.values()) {
            for (String variant : kind.variants) {
                if (kind.templateId(variant).equals(id)) return !mainChests(template, kind).isEmpty();
            }
        }
        return false;
    }

    private static java.util.List<StructureTemplate.StructureBlockInfo> mainChests(StructureTemplate template, RuinKind kind) {
        return template.filterBlocks(BlockPos.ZERO, settings(Rotation.NONE), Blocks.CHEST).stream()
                .filter(b -> b.nbt() != null && kind.mainLoot.toString().equals(b.nbt().getString("LootTable")))
                .toList();
    }

    public java.util.List<BlockPos> mainChestPositions(RuinKind kind) {
        return mainChests(this.template, kind).stream().map(b -> this.templatePosition.offset(
                StructureTemplate.calculateRelativePosition(settings(getRotation()), b.pos()))).toList();
    }

    public java.util.List<BlockPos> lootContainerPositions(RuinKind kind) {
        String prefix = switch (kind) {
            case MERCHANT -> "tidebound:chests/merchant_";
            case STATION -> "tidebound:chests/station_";
            case SHRINE -> "tidebound:chests/shrine_";
        };
        var settings = settings(Rotation.NONE);
        return java.util.stream.Stream.concat(template.filterBlocks(BlockPos.ZERO, settings, Blocks.CHEST).stream(),
                        template.filterBlocks(BlockPos.ZERO, settings, Blocks.BARREL).stream())
                .filter(b -> b.nbt() != null && b.nbt().getString("LootTable").startsWith(prefix))
                .map(b -> templatePosition.offset(StructureTemplate.calculateRelativePosition(settings(getRotation()), b.pos())))
                .toList();
    }

    /** Verify that recognizable template blocks are present in an already finished chunk. */
    boolean isPresent(ServerLevel level, RuinKind kind) {
        for (BlockPos pos : mainChestPositions(kind)) {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null && chunk.getBlockState(pos).is(Blocks.CHEST)) return true;
        }
        // A looted or broken chest does not erase the site. Verify a block unique to each design too.
        Block marker = switch (kind) {
            case MERCHANT -> Blocks.BROWN_WOOL;
            case STATION -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case SHRINE -> Blocks.DARK_PRISMARINE;
        };
        BlockPos local = switch (kind) {
            case MERCHANT -> new BlockPos(6, templateName.endsWith("broken_stern") ? 5 : 6, 12);
            case STATION -> new BlockPos(18, 9, 8);
            case SHRINE -> new BlockPos(16, 4, 15);
        };
        BlockPos pos = this.templatePosition.offset(StructureTemplate.calculateRelativePosition(settings(getRotation()), local));
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getBlockState(pos).is(marker);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox clip) {}
}
