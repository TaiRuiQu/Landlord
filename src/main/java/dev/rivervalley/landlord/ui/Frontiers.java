package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.AtlasData.Country;
import dev.rivervalley.landlord.Survey;
import dev.rivervalley.landlord.core.Pos;
import dev.rivervalley.landlord.core.Realm;
import java.util.*;

/** The union of owned chunks. An edge belongs to a single country even where two claims meet.
 * Coordinates are the actual block planes, with samples taken just inside the owner. */
public final class Frontiers {
    public static final int OWN=0xff25ffab, ALLY=0xff4bdcff, RIVAL=0xffff8748, PAUSED=0xffff435e;
    public static final int RESERVED=0xffffcb47;
    public static final int PERIOD=16;
    private Frontiers() {}
    public static int color(int relation) { return relation==2?OWN:relation==1?ALLY:RIVAL; }

    public record Edge(int x,int z,int dx,int dz,int insideX,int insideZ,int tint) {
        public double distance2(double px,double pz) {
            double a=Math.clamp(px,x,x+16*dx)-px,b=Math.clamp(pz,z,z+16*dz)-pz;
            return a*a+b*b;
        }
        public int columnX(int i) { return x+dx*(i>>1)+insideX; }
        public int columnZ(int i) { return z+dz*(i>>1)+insideZ; }
        public int neighborX(int i) { return x+dx*(i>>1)-insideX-dz; }
        public int neighborZ(int i) { return z+dz*(i>>1)-insideZ-dx; }
        public double lightX(int i) { return x+dx*(i*.5+.25); }
        public double lightZ(int i) { return z+dz*(i*.5+.25); }
        // Interleave half-block lights so that a newly loaded border fills evenly.
        public int phase(int tick) { return (tick*7+Math.floorDiv(x,16)*3+Math.floorDiv(z,16)*5+dx)&(PERIOD-1); }
    }

    public static List<Edge> proposal(Survey view) {
        List<Edge> edges=new ArrayList<>();
        for (int r=Realm.BASE_RADIUS;r<=Realm.FULL_RADIUS;r++) {
            for (int a=-r;a<=r;a++) for (int b=-r;b<=r;b++) {
                int x=(view.chunkX()+a)*16,z=(view.chunkZ()+b)*16;
                int tint=(view.blocked()&Survey.bit(a,b))!=0?PAUSED:r==Realm.BASE_RADIUS?OWN:RESERVED;
                if (a==-r) edges.add(new Edge(x,z,0,1,0,0,tint));
                if (b==-r) edges.add(new Edge(x,z,1,0,0,0,tint));
                if (a==r) edges.add(new Edge(x+16,z,0,1,-1,0,tint));
                if (b==r) edges.add(new Edge(x,z+16,1,0,0,-1,tint));
            }
        }
        return List.copyOf(edges);
    }

    public static List<Edge> outline(List<Country> countries) {
        Map<Pos.Chunk,Country> owned=new LinkedHashMap<>();
        for (Country c : countries) {
            int r=c.radius();
            for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) owned.put(c.capital().chunk().offset(x,z),c);
            for (Pos marker : c.land()) owned.put(marker.chunk(),c);
        }
        List<Edge> edges=new ArrayList<>();
        owned.forEach((p,c)->{
            int x=p.x()<<4,z=p.z()<<4;
            int tint=c.paused().contains(p)?PAUSED:color(c.relation());
            if (draw(c,owned.get(p.offset(-1,0)),false)) edges.add(new Edge(x,z,0,1,0,0,tint));
            if (draw(c,owned.get(p.offset(0,-1)),false)) edges.add(new Edge(x,z,1,0,0,0,tint));
            if (draw(c,owned.get(p.offset(1,0)),true)) edges.add(new Edge(x+16,z,0,1,-1,0,tint));
            if (draw(c,owned.get(p.offset(0,1)),true)) edges.add(new Edge(x,z+16,1,0,0,-1,tint));
        });
        return List.copyOf(edges);
    }
    private static boolean draw(Country owner,Country neighbor,boolean positive) {
        return neighbor==null || owner!=neighbor && (owner.relation()>neighbor.relation()
                || owner.relation()==neighbor.relation() && positive);
    }
}
