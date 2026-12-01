package cn.blockforge.generated.tidebound.ruin;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class RuinRegistries {
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, TideboundMod.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, TideboundMod.MOD_ID);
    public static final RegistryObject<StructureType<UnderwaterRuin>> TYPE = TYPES.register("underwater_ruin", () -> () -> UnderwaterRuin.CODEC);
    public static final RegistryObject<StructurePieceType> PIECE = PIECES.register("underwater_ruin", () -> RuinPiece::new);

    private RuinRegistries() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
    }
}
