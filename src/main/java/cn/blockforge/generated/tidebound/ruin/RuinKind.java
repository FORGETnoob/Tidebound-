package cn.blockforge.generated.tidebound.ruin;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.util.StringRepresentable;

public enum RuinKind implements StringRepresentable {
    MERCHANT("sunken_merchant_ship", 13, 5, 2, "merchant_captain", "split_bow", "broken_stern"),
    STATION("abyssal_research_station", 25, 5, 5, "station_records", "station"),
    SHRINE("ancient_sunken_shrine", 29, 5, 5, "shrine_reliquary", "shrine");

    public static final com.mojang.serialization.Codec<RuinKind> CODEC = StringRepresentable.fromEnum(RuinKind::values);
    public final String id;
    public final int minDepth, maxSlope, topCover;
    public final ResourceLocation mainLoot;
    final String[] variants;

    RuinKind(String id, int minDepth, int maxSlope, int topCover, String mainLoot, String... variants) {
        this.id = id;
        this.minDepth = minDepth;
        this.maxSlope = maxSlope;
        this.topCover = topCover;
        this.mainLoot = TideboundMod.id("chests/" + mainLoot);
        this.variants = variants;
    }

    @Override
    public String getSerializedName() { return id; }

    public ResourceKey<Structure> key() { return ResourceKey.create(Registries.STRUCTURE, TideboundMod.id(id)); }

    public String[] variants() { return variants.clone(); }

    public ResourceLocation templateId(String variant) { return TideboundMod.id("ruins/" + variant); }

    public Component displayName() { return Component.translatable("structure.tidebound." + id); }
}
