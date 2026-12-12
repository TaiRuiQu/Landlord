package dev.rivervalley.landlord.core;

import java.util.*;

public final class Goods {
    private Goods() {}

    // Vanilla ids omit the default namespace. Tags are ingredients only.
    public static final String PLANKS = "#planks", WOOL = "#wool", LOGS = "#logs", SAPLINGS = "#saplings";
    public static final String SUPPLY = "landlord:supply_crate", PARTS = "landlord:parts_crate";
    public static final String BREAD = "bread", WHEAT = "wheat", SEEDS = "wheat_seeds", CARROT = "carrot";
    public static final String IRON = "iron_ingot", COPPER = "copper_ingot", GOLD = "gold_ingot";
    public static final String REDSTONE = "redstone", CHEST = "chest", FURNACE = "furnace";
    // Only trees whose normal trunks and boards have corresponding registry entries.
    // Bamboo shoots and decorative potted block ids also end with "_sapling".
    public static final Set<String> TREE_SEEDS=Set.of("oak_sapling","spruce_sapling","birch_sapling","jungle_sapling",
            "acacia_sapling","dark_oak_sapling","pale_oak_sapling","mangrove_propagule","cherry_sapling","poplar_sapling");
    private static final Map<String, String> NAMES = Map.ofEntries(
        Map.entry(PLANKS, "木板"), Map.entry(WOOL, "羊毛"), Map.entry(LOGS, "原木"),
        Map.entry(SAPLINGS, "树苗"), Map.entry(SUPPLY, "补给箱"), Map.entry(PARTS, "构件箱"),
        Map.entry(BREAD, "面包"), Map.entry(WHEAT, "小麦"), Map.entry(SEEDS, "小麦种子"),
        Map.entry(CARROT, "胡萝卜"), Map.entry(IRON, "铁锭"), Map.entry(COPPER, "铜锭"),
        Map.entry(GOLD, "金锭"), Map.entry(REDSTONE, "红石粉"), Map.entry(CHEST, "箱子"),
        Map.entry(FURNACE, "熔炉"), Map.entry("book", "书"), Map.entry("diamond", "钻石"),
        Map.entry("hopper", "漏斗"), Map.entry("coal", "煤炭"), Map.entry("charcoal", "木炭"),
        Map.entry("raw_iron", "粗铁"), Map.entry("raw_copper", "粗铜"), Map.entry("oak_planks", "橡木板"),
        Map.entry("glass", "玻璃"), Map.entry("lodestone", "磁石"), Map.entry("iron_block", "铁块"),
        Map.entry("blaze_powder", "烈焰粉")
    );

    public static String label(String id) { return NAMES.getOrDefault(id, id); }

    public static Map<String, Integer> cost(Object... pairs) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            int n = (Integer)pairs[i + 1];
            if (n > 0) result.merge((String)pairs[i], n, Integer::sum);
        }
        return Collections.unmodifiableMap(result);
    }

    public static String describe(Map<String, Integer> items) {
        StringJoiner j = new StringJoiner(" · ");
        items.forEach((id, n) -> j.add(label(id) + "×" + n));
        return j.length() == 0 ? "无" : j.toString();
    }

    public static boolean matches(String item, String id) {
        if (item == null) return false;
        return switch (id) {
            case PLANKS -> item.endsWith("_planks");
            case WOOL -> item.endsWith("_wool");
            case LOGS -> item.endsWith("_log") || item.endsWith("_stem");
            case SAPLINGS -> TREE_SEEDS.contains(item);
            default -> item.equals(id);
        };
    }
}
