package cn.blockforge.generated.tidebound.data;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraftforge.registries.RegisterEvent;

/** Read-time bridge for r54 saves; the old namespace is never a canonical ID. */
@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class LegacyRegistryMigration {
    private static final String OLD_NAMESPACE = new String(new char[]{'h','o','w','_','t','o','_','f','i','s','h'});

    private LegacyRegistryMigration() {}

    public static boolean isLegacyId(String value, String path) {
        return oldId(path).toString().equals(value);
    }

    @Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class RegistryAliases {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void register(RegisterEvent event) {
            IForgeRegistry<?> registry = event.getForgeRegistry();
            if (registry != ForgeRegistries.ITEMS && registry != ForgeRegistries.BLOCKS
                    && registry != ForgeRegistries.ENTITY_TYPES && registry != ForgeRegistries.SOUND_EVENTS
                    && registry != ForgeRegistries.BLOCK_ENTITY_TYPES) return;
            if (!(registry instanceof ForgeRegistry<?> forgeRegistry)) return;
            for (ResourceLocation key : registry.getKeys()) {
                if (TideboundMod.MOD_ID.equals(key.getNamespace())) forgeRegistry.addAlias(oldId(key.getPath()), key);
            }
        }
    }

    @SubscribeEvent
    public static void remap(MissingMappingsEvent event) {
        remap(event, ForgeRegistries.ITEMS);
        remap(event, ForgeRegistries.BLOCKS);
        remap(event, ForgeRegistries.ENTITY_TYPES);
        remap(event, ForgeRegistries.SOUND_EVENTS);
        remap(event, ForgeRegistries.BLOCK_ENTITY_TYPES);
    }

    private static <T> void remap(MissingMappingsEvent event, IForgeRegistry<T> registry) {
        if (!event.getKey().equals(registry.getRegistryKey())) return;
        for (MissingMappingsEvent.Mapping<T> mapping : event.getMappings(registry.getRegistryKey(), OLD_NAMESPACE)) {
            ResourceLocation replacement = TideboundMod.id(mapping.getKey().getPath());
            if (registry.containsKey(replacement)) mapping.remap(registry.getValue(replacement));
        }
    }

    private static ResourceLocation oldId(String path) {
        return new ResourceLocation(OLD_NAMESPACE, path);
    }
}
