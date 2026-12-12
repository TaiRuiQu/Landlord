package dev.rivervalley.landlord.core;

import java.util.*;

public final class Machine {
    public int id, facing, priority;
    public Kind kind;
    public Pos pos;
    public boolean paused, boosted, autoPack, saw, wide, dual;
    public String pack = Goods.SUPPLY, ore = "iron", filter = Goods.BREAD;
    public String[] crops = {Goods.WHEAT, Goods.WHEAT, Goods.WHEAT};
    public int seed, carrots;
    public int suppliesTarget = 4, partsTarget = 4;
    public Map<String,Integer> floors = new LinkedHashMap<>();
    public int order;
    public long fuel, progress, batches, elapsed;
    public String task = "";
    public Map<Pos, Growth> growth = new LinkedHashMap<>();
    public List<Pos> deposit = new ArrayList<>();
    public boolean surveyed;
    public long started;

    public transient String status = "等待检查";
    public transient int requested, granted;
    public transient long duration;
    public transient boolean running;
    transient Ledger.State activity;

    public record Growth(String crop, long due) {}

    public Machine() {}

    public Machine(int id, Kind kind, Pos pos, int facing) {
        this.id = id;
        this.priority = id;
        this.kind = kind;
        this.pos = pos;
        this.facing = facing & 3;
    }

    public Pos local(int forward, int right) { return pos.local(facing,forward,right); }
    public Pos back() { return local(-1,0); }
    public Pos front() { return local(1,0); }
    public Pos output(int route) {
        return switch (route) {
            case 1 -> local(0,-1);
            case 2 -> local(0,1);
            default -> front();
        };
    }

    public List<Pos> area() {
        if (kind != Kind.FARM && kind != Kind.FORESTER) return List.of();
        List<Pos> cells = new ArrayList<>();
        int w = kind == Kind.FORESTER || wide ? 2 : 1;
        int depth = kind == Kind.FORESTER ? 5 : 3;
        for (int d = 0; d < depth; d++)
            for (int r = -w; r <= w; r++) cells.add(local(d + 2, r));
        return cells;
    }

    public boolean timesGrowth(String block) {
        return switch (kind) {
            case FARM -> Goods.WHEAT.equals(block) || "carrots".equals(block);
            case FORESTER -> Goods.matches(block,Goods.SAPLINGS);
            default -> false;
        };
    }

    // A farm includes the soil below its crops. A tree needs four logs and a crown.
    public int workBottom() { return pos.y()-(kind==Kind.FARM?1:0); }
    public int workTop() { return pos.y()+(kind==Kind.FORESTER?4:0); }

    public void idle(String reason) {
        status = reason;
        running = false;
        granted = 0;
    }

    public void resetBatch() {
        task = "";
        progress = duration = 0;
    }

    public String title() { return kind.title + " #" + id; }
}
