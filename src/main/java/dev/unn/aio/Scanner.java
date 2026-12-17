package dev.unn.aio;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Incremental chunk scanner: at most ~2 ms of work per tick. */
public final class Scanner {
    private record Hit(BlockPos pos, Ore ore) {}
    private record ChunkRef(int x, int z) {}

    private static final Map<ChunkRef, List<Hit>> FOUND = new HashMap<>();
    private static final ArrayDeque<ChunkRef> QUEUE = new ArrayDeque<>();
    private static List<Hit> visible = List.of();
    private static Object level;
    private static int ticks;
    private static int cooldown;
    /** Distance to the nearest lava inside the warning range, or -1. */
    public static double nearestLava = -1;

    public static void reset() {
        FOUND.clear();
        QUEUE.clear();
        visible = List.of();
        nearestLava = -1;
        cooldown = 0;
        level = null;
    }

    /** Call after settings change so the next tick rescans. */
    public static void invalidate() {
        reset();
    }

    private static LevelChunk chunk(Minecraft mc, ChunkRef ref) {
        return mc.level.getChunkSource().getChunk(ref.x, ref.z, ChunkStatus.FULL, false) instanceof LevelChunk c ? c : null;
    }

    public static void tick(Minecraft mc) {
        Config cfg = Config.get();
        if (mc.level == null || mc.player == null || (!cfg.oreEsp && !cfg.lavaFinder)) {
            if (level != null) reset();
            return;
        }
        if (mc.level != level) {
            reset();
            level = mc.level;
        }
        ticks++;
        int radius = Math.max(cfg.oreEsp ? cfg.oreRadius : 0, cfg.lavaFinder ? cfg.lavaRadius : 0);
        if (QUEUE.isEmpty() && --cooldown <= 0) fillQueue(mc, radius);

        long deadline = System.nanoTime() + 2_000_000L;
        while (!QUEUE.isEmpty() && System.nanoTime() < deadline) {
            ChunkRef ref = QUEUE.poll();
            LevelChunk c = chunk(mc, ref);
            if (c == null) FOUND.remove(ref);
            else FOUND.put(ref, scan(mc, c, ref, cfg));
        }
        if (ticks % 10 == 0) rebuild(mc, cfg, radius);
        if (ticks % 5 == 0) findNearestLava(mc, cfg);
    }

    private static void fillQueue(Minecraft mc, int radius) {
        int px = mc.player.getBlockX() >> 4, pz = mc.player.getBlockZ() >> 4;
        int r = (radius >> 4) + 1;
        List<ChunkRef> refs = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) refs.add(new ChunkRef(px + x, pz + z));
        refs.sort(Comparator.comparingInt(c -> (c.x - px) * (c.x - px) + (c.z - pz) * (c.z - pz)));
        QUEUE.addAll(refs);
        FOUND.keySet().retainAll(new HashSet<>(refs));
        cooldown = 40;
    }

    private static boolean wanted(BlockState s, Config cfg) {
        if (cfg.lavaFinder && s.getFluidState().is(FluidTags.LAVA)) return true;
        if (!cfg.oreEsp) return false;
        Ore o = Ore.of(s.getBlock());
        return o != null && cfg.oreEnabled.get(o.name());
    }

    private static List<Hit> scan(Minecraft mc, LevelChunk c, ChunkRef ref, Config cfg) {
        List<Hit> out = new ArrayList<>();
        LevelChunkSection[] sections = c.getSections();
        int radius = Math.max(cfg.oreRadius, cfg.lavaRadius);
        int py = mc.player.getBlockY();
        int lava = 0;
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            int baseY = (mc.level.getMinSectionY() + i) << 4;
            if (baseY > py + radius || baseY + 15 < py - radius) continue;
            if (section.hasOnlyAir() || !section.maybeHas(s -> wanted(s, cfg))) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState s = section.getBlockState(x, y, z);
                if (!wanted(s, cfg)) continue;
                boolean isLava = s.getFluidState().is(FluidTags.LAVA);
                // lava lakes are huge, so limit boxes per chunk
                if (isLava && ++lava > 600) continue;
                out.add(new Hit(new BlockPos((ref.x << 4) + x, baseY + y, (ref.z << 4) + z), isLava ? null : Ore.of(s.getBlock())));
            }
        }
        return out;
    }

    private static void rebuild(Minecraft mc, Config cfg, int radius) {
        BlockPos p = mc.player.blockPosition();
        List<Hit> list = new ArrayList<>();
        FOUND.keySet().removeIf(ref -> chunk(mc, ref) == null);
        for (List<Hit> hits : FOUND.values()) {
            for (Hit h : hits) {
                int r = h.ore == null ? cfg.lavaRadius : cfg.oreRadius;
                if (h.pos.distSqr(p) > (double) r * r) continue;
                // drop blocks that were mined or replaced since the scan
                BlockState s = mc.level.getBlockState(h.pos);
                boolean same = h.ore == null ? s.getFluidState().is(FluidTags.LAVA) : Ore.of(s.getBlock()) == h.ore;
                if (same) list.add(h);
            }
        }
        list.sort(Comparator.comparingDouble(h -> h.pos.distSqr(p)));
        visible = list.size() > cfg.maxBoxes ? new ArrayList<>(list.subList(0, cfg.maxBoxes)) : list;
    }

    private static void findNearestLava(Minecraft mc, Config cfg) {
        nearestLava = -1;
        if (!cfg.lavaFinder || !cfg.lavaWarning) return;
        int r = Math.min(cfg.lavaWarnDistance, cfg.lavaRadius);
        BlockPos p = mc.player.blockPosition();
        double best = (double) r * r + 0.001;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
            double d = x * x + y * y + z * z;
            if (d >= best) continue;
            m.set(p.getX() + x, p.getY() + y, p.getZ() + z);
            if (mc.level.getBlockState(m).getFluidState().is(FluidTags.LAVA)) {
                best = d;
                nearestLava = Math.sqrt(d);
            }
        }
    }

    public static void render() {
        Config cfg = Config.get();
        for (Hit h : visible) {
            boolean on = h.ore == null ? cfg.lavaFinder : cfg.oreEsp && cfg.oreEnabled.get(h.ore.name());
            if (!on) continue;
            int rgb = h.ore == null ? cfg.lavaColor : cfg.oreColors.get(h.ore.name());
            Gizmos.cuboid(new AABB(h.pos), GizmoStyle.strokeAndFill(0xFF000000 | rgb, 2.0F, 0x30000000 | (rgb & 0xFFFFFF)))
                    .setAlwaysOnTop();
        }
    }
}
