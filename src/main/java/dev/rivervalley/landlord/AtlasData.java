package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import java.util.*;

/** Public borders and points of interest. Only the optional starter world has a base chart. */
public record AtlasData(UUID world, int season, int day, long now, Pos spawn, boolean songfeng, List<Country> countries,
                        List<Site> mines, List<Zone> zones, List<Workshop> workshops, List<Link> links) {
    public record Country(String name, String lord, Pos capital, boolean expanded, int relation,
                          List<Pos> land, List<Pos.Chunk> paused,boolean tightBorder) {
        public Country(String name,String lord,Pos capital,boolean expanded,int relation,List<Pos> land,List<Pos.Chunk> paused) {
            this(name,lord,capital,expanded,relation,land,paused,false);
        }
        public int radius() { return expanded&&!tightBorder?Realm.FULL_RADIUS:Realm.BASE_RADIUS; }
    }
    public record Site(String name, Pos at, String holder, String effect, long until, int crates, String landscape,int radius,boolean developing) {
        public Site(String name,Pos at,String holder,String effect,long until,int crates) {
            this(name,at,holder,effect,until,crates,"旷野",1,false);
        }
    }
    public record Zone(String name, Pos center, Pos target, long starts, boolean active) {}
    public record Workshop(String name, Pos pos, boolean running, String status, String icon) {}
    /** Six physical connector faces, independent of whether the line is presently loaded. */
    public record Link(int x,int z,int sides,boolean electric,boolean suspended) {
        public static final int EAST=1,WEST=2,SOUTH=4,NORTH=8,UP=16,DOWN=32;
        public static int direction(Pos from,Pos to) {
            if (from.x()!=to.x()) return from.x()<to.x()?EAST:WEST;
            if (from.z()!=to.z()) return from.z()<to.z()?SOUTH:NORTH;
            return from.y()<to.y()?UP:DOWN;
        }
    }

    /** Lightweight snapshot for detecting a change even when the atlas is closed. */
    static List<Country> countries(Season s,UUID id) {
        List<Country> countries=new ArrayList<>();
        for (Realm r : s.unclaimed)
            countries.add(new Country(r.name,"待接手",r.monument,false,0,List.of(),List.of(),r.tightBorder));
        for (Realm r : s.realms.values()) {
            boolean own=id.equals(r.owner);
            countries.add(new Country(r.name,r.lord,r.monument,r.expanded,own?2:r.allies.contains(id)?1:0,
                    List.copyOf(r.land.values()),List.copyOf(r.suspended.keySet()),r.tightBorder));
        }
        return countries;
    }

    public static AtlasData forPlayer(Season s,UUID id) {
        List<Country> countries=countries(s,id);
        List<Site> mines=new ArrayList<>();
        List<Zone> zones=new ArrayList<>();
        List<Workshop> workshops=new ArrayList<>();
        List<Link> links=new ArrayList<>();
        Realm r=s.realms.get(id);
        if (r!=null) {
            if (r.warehouse!=null)
                workshops.add(new Workshop("国仓",r.warehouse,true,"口粮保留 "+r.breadFloor+" 面包","chest"));
            for (Machine m : r.machines.values()) {
                if (!m.kind.wire() && m.kind!=Kind.MARKER && workshops.size()<256)
                    workshops.add(new Workshop(m.title(),m.pos,m.running,m.status,m.kind.id()));
                if (m.kind.wire() && links.size()<1280) {
                    int mask=0;
                    for (Pos p : m.pos.faces()) {
                        var neighbor=s.devices.get(p);
                        if (neighbor!=null && s.owner(p)==r && m.kind.connects(neighbor.kind)) mask|=Link.direction(m.pos,p);
                    }
                    links.add(new Link(m.pos.x(),m.pos.z(),mask,m.kind==Kind.CABLE,r.disabled(m.pos,s.now)));
                }
            }
        }
        for (Mine m : s.mines.values()) if (!m.unavailable)
            mines.add(new Site(m.name,m.post,m.holder==null?"":s.realm(m.holder).name,m.loan.title,m.until,
                    m.awaiting.getOrDefault(id,0),m.landscape,m.radius,!m.placed));
        for (War w : s.wars.values()) zones.add(new Zone(w.label(s),w.center,w.target,w.starts,w.active));
        return new AtlasData(s.worldId,s.number,s.day(),s.now,s.spawn,s.songfeng,countries,mines,zones,workshops,links);
    }
}
