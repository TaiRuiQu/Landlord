package dev.rivervalley.landlord.core;

import java.util.*;
import java.util.function.Predicate;

/** Seeded survey in five sectors. Only the terrain adapter knows how Minecraft generates a column. */
public final class MineSites {
    public static final int COUNT=5;
    private static final String[] NAMES={"青溪矿","驿道矿","山城矿","松岭矿","赤铜矿"};
    private static final Tech[] TECH={Tech.C02,Tech.E02,Tech.D02,Tech.B02,Tech.A02};
    private static final int[][] PROBES={{-18,0},{18,0},{0,15},{0,-15},{-10,-10},{10,10},{-10,10},{10,-10}};
    private MineSites() {}

    public record Column(int y,boolean dry,String biome) {}
    public interface Terrain {
        int sea();
        Column read(int x,int z);
    }
    public record Location(int id,Pos post,String landscape) {
        public void apply(Mine mine) {
            mine.post=post;
            mine.landscape=landscape;
            mine.radius=1;
            mine.surveyed=true;
            mine.unavailable=false;
        }
    }

    /** Draft positions keep the rules usable before a world is attached. A running server
     * always replaces each draft with a surveyed location before publishing the atlas. */
    public static void populate(Season s) {
        for (int id=1;id<=COUNT;id++) if (!s.mines.containsKey(id)) {
            long seed=s.worldId.getLeastSignificantBits();
            Pos draft=sample(s.spawn,seed,id,0).center(s.spawn.y());
            s.mines.put(id,new Mine(id,NAMES[id-1],TECH[id-1],draft));
        }
    }

    public static void survey(Season s,long seed,Terrain terrain,Predicate<Pos.Chunk> inside) {
        populate(s);
        // Never change an active target or the delivery address of outstanding cargo.
        for (Mine m : s.mines.values()) {
            if (m.surveyed) continue;
            if (m.holder!=null || !m.awaiting.isEmpty() || s.wars.values().stream().anyMatch(w->w.mine==m.id)) {
                m.surveyed=m.anchored=true;
                m.landscape="旧矿区";
                m.radius=room(s,m,m.post.chunk(),inside,1,0)?1:0;
            } else if (m.placed) {
                m.retired=m.post;
                m.placed=false;
            }
        }
        for (Mine m : s.mines.values()) if (!m.surveyed) {
            var best=select(s,seed,m,terrain,inside);
            if (best!=null) best.apply(m);
            else noRoom(m);
        }
    }

    public static void noRoom(Mine m) {
        if (m.retired!=null) {
            m.post=m.retired;
            m.retired=null;
            m.placed=m.surveyed=m.anchored=true;
            m.landscape="旧矿区";
            m.radius=0;
        } else {
            m.unavailable=true;
            m.surveyed=false;
        }
    }

    /** Bound the total number of noise calls. Try the home sector first, then other shores,
     * then a smaller search inside constrained borders, without allocating a single chunk. */
    private static Location select(Season s,long seed,Mine m,Terrain terrain,Predicate<Pos.Chunk> inside) {
        Location best=null;
        int bestScore=Integer.MIN_VALUE;
        for (int attempt=0;attempt<104;attempt++) {
            if (best!=null && attempt>=15) break;
            Pos.Chunk c=sample(s.spawn,seed,m.id,attempt);
            if (!room(s,m,c,inside,attempt<64?3:1,attempt<64?14:5)) continue;
            Pos center=c.center(0);
            var top=terrain.read(center.x(),center.z());
            if (!top.dry()) continue;
            int min=top.y(),max=min,relief=0;
            boolean ok=true;
            for (var delta:PROBES) {
                Column next=terrain.read(center.x()+delta[0],center.z()+delta[1]);
                if (!next.dry() || Math.abs(next.y()-top.y())>6) { ok=false;break; }
                min=Math.min(min,next.y());
                max=Math.max(max,next.y());
                relief+=Math.abs(next.y()-top.y());
            }
            if (!ok || max-min>9) continue;
            String biome=top.biome();
            int height=top.y()-terrain.sea();
            int score=switch (m.id) {
                case 1 -> Math.max(-24,18-Math.abs(height-4)*2)+(coastal(biome)?15:0);
                case 2 -> (open(biome)?24:0)-relief;
                case 3 -> Math.min(38,height)+(rocky(biome)?24:0);
                case 4 -> (woods(biome)?38:0)+Math.min(12,height);
                default -> (warm(biome)?38:0)+Math.min(14,Math.max(0,height));
            };
            score=score*3-relief;
            if (score>bestScore) {
                bestScore=score;
                best=new Location(m.id,c.center(top.y()),landscape(biome,height,max-min));
            }
        }
        return best;
    }

    private static Pos.Chunk sample(Pos origin,long seed,int id,int attempt) {
        double phase=new SplittableRandom(seed^0x7309cd85ce7787afL).nextDouble(Math.TAU);
        var random=new SplittableRandom(seed^0xc6bc279692b5cc83L*id^0x9e3779b97f4a7c15L*(attempt+1));
        double angle=attempt<20?phase+Math.TAU*(id-1)/COUNT+random.nextDouble(-.46,.46):random.nextDouble(Math.TAU);
        int radius=attempt<20?random.nextInt(20,51):attempt<64?random.nextInt(19,80):random.nextInt(6,20);
        return origin.chunk().offset((int)Math.round(Math.cos(angle)*radius),(int)Math.round(Math.sin(angle)*radius));
    }

    public static boolean room(Season s,Mine m,Pos.Chunk candidate,Predicate<Pos.Chunk> inside,int margin,int spacing) {
        if (s.spawn.chunk().distance(candidate)<=margin+1) return false;
        for (Mine other:s.mines.values()) if (m!=other && !other.unavailable && (other.surveyed || other.placed)
                && other.post.chunk().distance(candidate)<Math.max(spacing,2+other.radius)) return false;
        for (int dx=-margin;dx<=margin;dx++) for (int dz=-margin;dz<=margin;dz++) {
            var c=candidate.offset(dx,dz);
            if (!inside.test(c) || s.claims.containsKey(c) || s.reserved.containsKey(c)) return false;
            for (War war:s.wars.values()) if (war.mine!=m.id && Season.touches(c,war.center,32)) return false;
        }
        return true;
    }

    private static boolean coastal(String b) { return b.contains("beach") || b.contains("shore") || b.contains("river"); }
    private static boolean open(String b) { return b.contains("plains") || b.contains("meadow") || b.contains("savanna"); }
    private static boolean rocky(String b) { return b.contains("stony") || b.contains("peak") || b.contains("windswept"); }
    private static boolean woods(String b) { return b.contains("forest") || b.contains("taiga") || b.contains("jungle") || b.contains("grove"); }
    private static boolean warm(String b) { return b.contains("badlands") || b.contains("desert") || b.contains("savanna"); }

    public static String landscape(String biome,int altitude,int slope) {
        if (biome.contains("snow") || biome.contains("frozen") || biome.contains("ice_spikes")) return "雪原";
        if (coastal(biome)) return "河岸";
        if (biome.contains("badlands")) return "红岩台地";
        if (biome.contains("desert")) return "沙丘";
        if (biome.contains("savanna")) return "稀树草原";
        if (woods(biome)) return slope>=4?"林坡":"林地";
        if (rocky(biome) || altitude>=35) return "山岭";
        if (biome.contains("meadow")) return "草甸";
        if (slope>=4) return "丘陵";
        return "平原";
    }
}
