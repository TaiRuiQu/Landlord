package dev.rivervalley.landlord.core;

import java.util.List;

public record Pos(int x, int y, int z) {
    public Pos add(int dx, int dy, int dz) { return new Pos(x + dx, y + dy, z + dz); }

    /** Facing values are north, east, south, west. Positive right is local to the machine. */
    public Pos local(int facing, int forward, int right) {
        return switch (facing & 3) {
            case 0 -> add(right, 0, -forward);
            case 1 -> add(forward, 0, right);
            case 2 -> add(-right, 0, forward);
            default -> add(-forward, 0, -right);
        };
    }

    public List<Pos> faces() {
        return List.of(add(1,0,0), add(-1,0,0), add(0,0,1), add(0,0,-1), add(0,1,0), add(0,-1,0));
    }

    public long distance2(Pos p) {
        return flat2(p) + (long)(y - p.y) * (y - p.y);
    }

    public long flat2(Pos p) {
        return (long)(x - p.x) * (x - p.x) + (long)(z - p.z) * (z - p.z);
    }

    public Chunk chunk() { return new Chunk(x >> 4, z >> 4); }
    public String label() { return x + " " + y + " " + z; }

    public record Chunk(int x, int z) {
        public Pos center(int y) { return new Pos((x << 4) + 8, y, (z << 4) + 8); }
        public Chunk offset(int dx, int dz) { return new Chunk(x + dx, z + dz); }
        public int distance(Chunk other) { return Math.max(Math.abs(x - other.x), Math.abs(z - other.z)); }
        public List<Chunk> edges() { return List.of(offset(0,-1),offset(1,0),offset(0,1),offset(-1,0)); }
        public String label() { return "[" + x + ", " + z + "]"; }
    }
}
