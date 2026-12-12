package dev.rivervalley.landlord.core;

import java.util.List;

/** Coordinates in the optional Songfengdu survival save. The map is opt-in via a file inside the save. */
public final class StarterWorld {
    public static final String MARKER="songfeng-v1";
    public static final String TRIAL="trial-estates.json";
    public static final String SURVEY="quarries.json";
    public static final List<Pos> ESTATES=List.of(new Pos(184,66,-376),new Pos(-88,91,-472));
    public static final long SEED=2630915L;
    public static final Pos SPAWN=new Pos(40,73,-440);
    public static final List<Pos> POSTS=List.of(new Pos(552,67,-440),new Pos(-216,67,8),new Pos(-216,122,-888));
    private StarterWorld() {}

    public static boolean matches(Season s,long seed) {
        return seed==SEED && s.spawn.x()==SPAWN.x() && s.spawn.z()==SPAWN.z();
    }

    public static void landmarks(Season s) {
        for (int id=1;id<=POSTS.size();id++) {
            Mine m=s.mine(id);
            new MineSites.Location(id,POSTS.get(id-1),switch (id) {
                case 1 -> "溪畔水车";
                case 2 -> "河湾栈桥";
                default -> "山巅堡垒";
            }).apply(m);
            m.anchored=m.developed=m.placed=true;
        }
    }

    /** Preserve the authored plazas. The underground and surrounding wilderness are still playable. */
    public static boolean landmark(Pos at) {
        if (inside(at,SPAWN)) return true;
        for (Pos post : POSTS) if (inside(at,post)) return true;
        return false;
    }

    private static boolean inside(Pos at,Pos center) {
        return Math.abs(center.x()-at.x())<=21 && Math.abs(center.z()-at.z())<=21 && at.y()>=center.y()-5;
    }
}
