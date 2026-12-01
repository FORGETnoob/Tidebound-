package cn.blockforge.generated.tidebound.journal;

import cn.blockforge.generated.tidebound.TideboundMod;
import cn.blockforge.generated.tidebound.item.FishSpecies;
import cn.blockforge.generated.tidebound.network.JournalPacket;
import cn.blockforge.generated.tidebound.network.ModNetwork;
import cn.blockforge.generated.tidebound.ruin.RuinKind;
import cn.blockforge.generated.tidebound.ruin.RuinPiece;
import cn.blockforge.generated.tidebound.ruin.RuinSites;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Locale;

@Mod.EventBusSubscriber(modid = TideboundMod.MOD_ID)
public final class RuinDiscoveries {
    private static final String KEY = "TideboundRuinDiscoveries";
    private static final String PROGRESS = "RuinProgress";
    private static final String PREFIX = "journal.tidebound.relic.";
    private static final int DISCOVERED = 1, ENTERED = 2, EXPLORED = 3;
    private static final int RANGE = 8;
    private static final int PAGE_SIZE = 6;

    private RuinDiscoveries() {}

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.isSpectator() || player.tickCount % 20 != 0) return;
        var level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        RuinSites.forEachNearby(level, pos, RANGE, (start, kind) -> {
            boolean entered = start.getPieces().stream().anyMatch(piece -> piece.getBoundingBox().isInside(pos));
            // Dry rooms count as entered too. Outside, require close approach in the water, not a boat overhead.
            if (entered || player.isInWater()) advance(player, start, kind, entered ? ENTERED : DISCOVERED);
        });
    }

    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || !(event.getContainer() instanceof ChestMenu menu)) return;
        var level = player.serverLevel();
        var opened = menu.getContainer();
        if (!(opened instanceof ChestBlockEntity) && !(opened instanceof BarrelBlockEntity)
                && !(opened instanceof CompoundContainer)) return;
        RuinSites.forEachNearby(level, player.blockPosition(), RANGE, (start, kind) -> {
            for (var piece : start.getPieces()) if (piece instanceof RuinPiece ruin) {
                for (BlockPos pos : ruin.lootContainerPositions(kind)) {
                    if (!pos.closerThan(player.blockPosition(), RANGE)) continue;
                    var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                    if (chunk == null) continue;
                    var blockEntity = chunk.getBlockEntity(pos);
                    if (opened == blockEntity || blockEntity instanceof ChestBlockEntity chest
                            && opened instanceof CompoundContainer doubleChest && doubleChest.contains(chest)) {
                        // Side loot discovers the site; the journal's existing completion goal is still its main chest.
                        advance(player, start, kind, ruin.mainChestPositions(kind).contains(pos) ? EXPLORED : DISCOVERED);
                        return;
                    }
                }
            }
        });
    }

    private static void advance(ServerPlayer player, StructureStart start, RuinKind kind, int progress) {
        var level = player.serverLevel();
        String variant = kind.name().toLowerCase(Locale.ROOT);
        String dimension = level.dimension().location().toString();
        BlockPos target = start.getBoundingBox().getCenter();
        long origin = start.getChunkPos().toLong();
        var root = player.getPersistentData();
        var list = root.getList(KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            var tag = list.getCompound(i);
            if (!variant.equals(tag.getString(JournalClue.TAG_VARIANT)) || !dimension.equals(tag.getString(JournalClue.TAG_DIM))) continue;
            boolean same = tag.contains("RuinOrigin") ? tag.getLong("RuinOrigin") == origin
                    : target.getX() == tag.getInt(JournalClue.TAG_X) && target.getZ() == tag.getInt(JournalClue.TAG_Z)
                    && target.getY() == tag.getInt(JournalClue.TAG_Y);
            if (!same) continue;
            if (progress > progress(tag)) {
                tag.putLong("RuinOrigin", origin);
                tag.putInt(PROGRESS, progress);
                if (progress == EXPLORED) notifyProgress(player, kind, "completed");
                // r68：发现进度真的推进了，才通知成就（同一个遗迹不会重复触发，成就本身也不发奖励）
                cn.blockforge.generated.tidebound.advancement.TideboundAdvancements.onRuinFound(player, kind);
            }
            return;
        }
        var species = switch (kind) {
            case MERCHANT -> FishSpecies.HERRING;
            case STATION -> FishSpecies.ANGLERFISH;
            case SHRINE -> FishSpecies.LEVIATHAN;
        };
        var tag = new CompoundTag();
        new JournalClue(JournalClue.Type.RELIC, variant, target, dimension, species, 0, level.getGameTime()).writeTo(tag);
        tag.putLong("RuinOrigin", origin);
        tag.putInt(PROGRESS, progress);
        list.add(tag);
        root.put(KEY, list);
        notifyProgress(player, kind, "discovered");
        if (progress == EXPLORED) notifyProgress(player, kind, "completed");
        cn.blockforge.generated.tidebound.advancement.TideboundAdvancements.onRuinFound(player, kind);
    }

    private static void notifyProgress(ServerPlayer player, RuinKind kind, String key) {
        player.displayClientMessage(Component.translatable(PREFIX + key, kind.displayName()), false);
    }

    // r55 only added an entry after entering; never infer that its main chest was opened.
    private static int progress(CompoundTag tag) { return tag.contains(PROGRESS) ? tag.getInt(PROGRESS) : ENTERED; }

    public static int summary(ServerPlayer player) { return summary(player, 1); }

    public static int summary(ServerPlayer player, int page) {
        var list = player.getPersistentData().getList(KEY, Tag.TAG_COMPOUND);
        int entered = 0, explored = 0;
        int[][] counts = new int[RuinKind.values().length][2];
        var entries = new ArrayList<Entry>();
        for (int i = list.size() - 1; i >= 0; i--) {
            var tag = list.getCompound(i);
            var clue = JournalClue.readFrom(tag);
            if (clue == null || !clue.hasTarget()) continue;
            int p = progress(tag);
            entries.add(new Entry(entries.size() + 1, clue, p));
            if (p >= ENTERED) entered++;
            if (p >= EXPLORED) explored++;
            for (RuinKind kind : RuinKind.values()) if (kind.name().equalsIgnoreCase(clue.variant())) {
                counts[kind.ordinal()][0]++;
                if (p >= EXPLORED) counts[kind.ordinal()][1]++;
            }
        }
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page > pages) {
            player.displayClientMessage(Component.translatable(PREFIX + "pages", pages, pages), false);
            return 0;
        }
        player.displayClientMessage(Component.translatable(PREFIX + "summary", entries.size(), entered, explored,
                entries.size() - explored).withStyle(ChatFormatting.AQUA), false);
        player.displayClientMessage(Component.translatable(PREFIX + "scope").withStyle(ChatFormatting.GRAY), false);
        for (RuinKind kind : RuinKind.values()) {
            var count = counts[kind.ordinal()];
            player.displayClientMessage(Component.translatable(PREFIX + "type_count", kind.displayName(), count[0], count[1]), false);
        }
        if (entries.isEmpty()) return 1;
        player.displayClientMessage(Component.translatable(PREFIX + "recent", link(entries.get(0))), false);
        player.displayClientMessage(Component.translatable(PREFIX + "pages", page, pages)
                .append(page > 1 ? pageLink("previous", page - 1) : Component.empty())
                .append(page < pages ? pageLink("next", page + 1) : Component.empty()), false);
        for (var entry : entries.subList((page - 1) * PAGE_SIZE, Math.min(page * PAGE_SIZE, entries.size()))) {
            player.displayClientMessage(Component.translatable(PREFIX + "entry", entry.number(), link(entry), status(entry.progress())), false);
        }
        return 1;
    }

    private record Entry(int number, JournalClue clue, int progress) {}

    private static Component status(int progress) {
        return Component.translatable(PREFIX + "status." + (progress >= EXPLORED ? "explored" : progress >= ENTERED ? "entered" : "discovered"));
    }

    private static Component link(Entry entry) {
        return Component.translatable(entry.clue().titleKey()).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tidebound journal " + entry.number())));
    }

    private static Component pageLink(String key, int page) {
        return Component.translatable(PREFIX + key).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tidebound journal page " + page)));
    }

    public static int open(ServerPlayer player, int number) {
        ListTag list = player.getPersistentData().getList(KEY, Tag.TAG_COMPOUND);
        int valid = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            var tag = list.getCompound(i);
            var clue = JournalClue.readFrom(tag);
            if (clue == null || !clue.hasTarget() || ++valid != number) continue;
            player.displayClientMessage(status(progress(tag)), false);
            ClueTracker.remember(player, clue);
            ModNetwork.sendJournal(player, new JournalPacket(clue, ClueTracker.isTracking(player, clue)));
            return 1;
        }
        player.displayClientMessage(Component.translatable(PREFIX + "empty", valid), false);
        return 0;
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        var old = event.getOriginal().getPersistentData();
        if (old.contains(KEY, Tag.TAG_LIST)) event.getEntity().getPersistentData().put(KEY, old.get(KEY).copy());
    }
}
