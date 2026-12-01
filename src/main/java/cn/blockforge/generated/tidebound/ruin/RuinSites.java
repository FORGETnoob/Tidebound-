package cn.blockforge.generated.tidebound.ruin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.function.BiConsumer;

/** Shared lookup of decorated sites; never requests generation or loads chunks from disk. */
public final class RuinSites {
    private RuinSites() {}

    public static void forEachNearby(ServerLevel level, BlockPos pos, int range,
                                     BiConsumer<StructureStart, RuinKind> visit) {
        // All bundled templates are centered on the origin chunk and extend at most 17 blocks.
        int padding = range + 17;
        for (int x = (pos.getX() - padding) >> 4; x <= (pos.getX() + padding) >> 4; x++) {
            for (int z = (pos.getZ() - padding) >> 4; z <= (pos.getZ() + padding) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var start : chunk.getAllStarts().values()) {
                    if (start.getStructure() instanceof UnderwaterRuin ruin && start.isValid()
                            && distanceSquared(start.getBoundingBox(), pos) <= range * range
                            && isPresent(level, start, ruin.kind())) visit.accept(start, ruin.kind());
                }
            }
        }
    }

    public static boolean isPresent(ServerLevel level, StructureStart start, RuinKind kind) {
        return start.isValid() && start.getPieces().stream()
                .anyMatch(piece -> piece instanceof RuinPiece ruin && ruin.isPresent(level, kind));
    }

    public static double distanceSquared(BoundingBox box, BlockPos pos) {
        double dx = Math.max(0, Math.max(box.minX() - pos.getX(), pos.getX() - box.maxX()));
        double dy = Math.max(0, Math.max(box.minY() - pos.getY(), pos.getY() - box.maxY()));
        double dz = Math.max(0, Math.max(box.minZ() - pos.getZ(), pos.getZ() - box.maxZ()));
        return dx * dx + dy * dy + dz * dz;
    }
}
