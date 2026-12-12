package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import java.util.UUID;

public record Survey(int chunkX, int chunkZ, long blocked, String reason) {
    public static final int RADIUS=Realm.FULL_RADIUS, WIDTH=2*RADIUS+1;
    public static long bit(int dx,int dz) { return 1L<<((dz+RADIUS)*WIDTH+dx+RADIUS); }
    static Survey make(Game game, UUID id, Pos at) {
        Season s=game.season;
        long mask=0;
        for (int z=-RADIUS;z<=RADIUS;z++) for (int x=-RADIUS;x<=RADIUS;x++) {
            Pos.Chunk c=at.chunk().offset(x,z);
            if (s.claims.containsKey(c) || s.reserved.containsKey(c) || !game.world.withinBorder(c)
                    || s.inPublic(c) || s.locked(c)) mask |= bit(x,z);
        }
        String error="";
        try { Land.founding(s,game.world,id,at); }
        catch (Rule problem) { error=problem.getMessage(); }
        return new Survey(at.chunk().x(),at.chunk().z(),mask,error);
    }
}
