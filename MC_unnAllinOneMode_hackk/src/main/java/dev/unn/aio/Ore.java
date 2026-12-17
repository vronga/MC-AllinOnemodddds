package dev.unn.aio;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public enum Ore {
    COAL("Уголь", 0x000000, "coal_ore", "deepslate_coal_ore"),
    IRON("Железо", 0xA8A8A8, "iron_ore", "deepslate_iron_ore"),
    GOLD("Золото", 0xFFE000, "gold_ore", "deepslate_gold_ore", "nether_gold_ore"),
    DIAMOND("Алмазы", 0x35E8FF, "diamond_ore", "deepslate_diamond_ore"),
    DEBRIS("Древние обломки", 0x8B4A2B, "ancient_debris"),
    AMETHYST("Аметист", 0xFF70C8, "amethyst_cluster", "budding_amethyst"),
    COPPER("Медь", 0xE0734D, "copper_ore", "deepslate_copper_ore"),
    REDSTONE("Редстоун", 0xFF1010, "redstone_ore", "deepslate_redstone_ore"),
    LAPIS("Лазурит", 0x2450E0, "lapis_ore", "deepslate_lapis_ore"),
    EMERALD("Изумруд", 0x17DD62, "emerald_ore", "deepslate_emerald_ore"),
    QUARTZ("Кварц", 0xF2EEE6, "nether_quartz_ore");

    public final String title;
    public final int color;
    private final List<String> ids;
    private static final Map<Block, Optional<Ore>> CACHE = new HashMap<>();

    Ore(String title, int color, String... ids) {
        this.title = title;
        this.color = color;
        this.ids = List.of(ids);
    }

    public static Ore of(Block block) {
        return CACHE.computeIfAbsent(block, b -> {
            String path = BuiltInRegistries.BLOCK.getKey(b).getPath();
            for (Ore o : values()) if (o.ids.contains(path)) return Optional.of(o);
            return Optional.empty();
        }).orElse(null);
    }
}
