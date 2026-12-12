package dev.rivervalley.landlord.core;

import java.util.*;
import java.util.function.ToIntFunction;

/**
 * Projection of one physical container. Opaque slots preserve named or component-bearing stacks.
 * Mutations are staged, including both sides of a trade. Publish only after every check succeeds.
 */
public class Stock {
    public static final String OPAQUE = "!occupied";
    private final String[] ids;
    private final int[] counts;
    private final ToIntFunction<String> capacity;

    public Stock(int slots) { this(slots, id -> 64); }

    public Stock(int slots, ToIntFunction<String> capacity) {
        this.capacity = capacity;
        this.ids = new String[slots];
        this.counts = new int[slots];
    }

    private Stock(Stock base) {
        this.ids = base.ids.clone();
        this.counts = base.counts.clone();
        this.capacity = base.capacity;
    }

    public int slots() { return ids.length; }
    public String id(int slot) { return ids[slot]; }
    public int size(int slot) { return counts[slot]; }

    protected void load(int slot, String id, int count) {
        ids[slot] = count == 0 ? null : id;
        counts[slot] = count;
    }

    protected void write(int slot, String id, int count) {
        load(slot, id, count);
    }

    public int count(String id) {
        int total = 0;
        for (int i = 0; i < ids.length; ++i) if (Goods.matches(ids[i], id)) total += counts[i];
        return total;
    }

    public String first(String id) {
        for (String item : ids) if (Goods.matches(item,id)) return item;
        return null;
    }

    public int room(String item) {
        if (item == null || item.startsWith("#") || item.equals(OPAQUE)) return 0;
        int cap = capacity.applyAsInt(item);
        int room = 0;
        for (int i = 0; i < ids.length; ++i)
            if (ids[i] == null || item.equals(ids[i])) room += Math.max(0,cap - counts[i]);
        return room;
    }

    public boolean add(String item, int n) {
        if (n < 0 || n > room(item)) return false;
        int cap = capacity.applyAsInt(item);
        for (int pass = 0; pass <= 1 && n > 0; ++pass) {
            for (int i = 0; i < ids.length && n > 0; ++i) {
                if (pass == 0 ? item.equals(ids[i]) : ids[i] == null) {
                    int moved = Math.min(n, Math.max(0, cap - counts[i]));
                    if (moved > 0) write(i, item, counts[i] + moved);
                    n -= moved;
                }
            }
        }
        return n == 0;
    }

    public boolean take(String id, int n) {
        if (n < 0 || OPAQUE.equals(id) || count(id) < n) return false;
        for (int i = 0; i < ids.length && n > 0; ++i) {
            if (Goods.matches(ids[i],id)) {
                int moved = Math.min(n, counts[i]);
                write(i, ids[i], counts[i] - moved);
                n -= moved;
            }
        }
        return true;
    }

    public Map<String,Integer> missing(Map<String,Integer> price, int breadFloor) {
        Map<String,Integer> missing = new LinkedHashMap<>();
        for (var e : price.entrySet()) {
            int available = count(e.getKey()) - (Goods.BREAD.equals(e.getKey()) ? breadFloor : 0);
            if (available < e.getValue()) missing.put(e.getKey(), e.getValue() - Math.max(0, available));
        }
        return missing;
    }

    public boolean pay(Map<String,Integer> price, int breadFloor) {
        if (!missing(price,breadFloor).isEmpty()) return false;
        for (var e : price.entrySet()) take(e.getKey(), e.getValue());
        return true;
    }

    public static final class Transaction {
        private final Map<Stock,Stock> copies = new LinkedHashMap<>();

        public Stock edit(Stock original) {
            return copies.computeIfAbsent(Objects.requireNonNull(original), Stock::new);
        }

        public void commit() {
            copies.forEach((base, copy) -> {
                for (int i = 0; i < base.slots(); ++i) {
                    if (copy.counts[i] != base.counts[i] || !Objects.equals(copy.ids[i],base.ids[i]))
                        base.write(i,copy.ids[i],copy.counts[i]);
                }
            });
            copies.clear();
        }
    }
}
