package cn.blockforge.generated.tidebound.registry;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块注册表。
 *
 * <p>r32 之后这个模组<b>没有自己的新方块</b>：鱼市摊位已经删掉（没有配方、不进创造栏、
 * 右键没有任何反应、世界生成也不再出现）。</p>
 *
 * <p>唯一留着的是一个<b>兼容占位</b>：旧存档里玩家手动摆过的 {@code tidebound:market_stall}
 * 方块还留在区块里。如果直接把注册删掉，那些区块读档时会变成一堆未知方块 ——
 * 为了不炸老存档，这个 id 保留成一块普通的木板方块，什么也不做，
 * 玩家可以自己敲掉。新世界里它永远拿不到、也放不下去。</p>
 */
public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, TideboundMod.MOD_ID);

    /** 旧鱼市摊位的占位方块：只是为了让老存档里的方块还能读出来。 */
    public static final RegistryObject<Block> LEGACY_MARKET_STALL = BLOCKS.register("market_stall",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS).strength(1.5F)));

    private ModBlocks() {
    }
}
