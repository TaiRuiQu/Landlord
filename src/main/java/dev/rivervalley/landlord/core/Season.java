package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Rule.*;

public final class Season {
    public int schema = 2, number = 1, nextOrder = 1, nextWar = 1;
    public UUID worldId = UUID.randomUUID();
    public long start, lastMonth, end, now, lastWall;
    public boolean closed;
    public transient boolean songfeng;
    public Pos spawn;
    public Set<UUID> nether = new HashSet<>();
    public Set<Pos> artificialOres = new HashSet<>();
    public Map<UUID, Realm> realms = new LinkedHashMap<>();
    /** Two dormant plots only in the separate practice save. They have borders but no
     * clock, player, diplomacy or ranking until chosen once by a real participant. */
    public List<Realm> unclaimed = new ArrayList<>();
    public boolean practice;
    public Map<Integer, Mine> mines = new LinkedHashMap<>();
    public Map<Integer, Order> orders = new LinkedHashMap<>();
    public Map<Integer, War> wars = new LinkedHashMap<>();
    public List<Prize> prizes = new ArrayList<>();
    public Map<UUID, Integer> eligibility = new LinkedHashMap<>();
    public List<Standing> previousStandings = new ArrayList<>();
    public List<Tech> featured = new ArrayList<>();
    public Map<UUID,String> battleSaves = new LinkedHashMap<>();
    public transient Map<Pos.Chunk,Realm> claims = new HashMap<>(), reserved = new HashMap<>();
    public transient Map<Pos,Machine> devices = new HashMap<>(), fields = new HashMap<>();

    public Season() {}

    public Season(long now, Pos spawn) {
        start = this.now = lastWall = now;
        lastMonth = monthsAfter(now,2);
        end = monthsAfter(now,3);
        this.spawn = spawn;
        MineSites.populate(this);
    }

    public void index() {
        claims.clear();
        reserved.clear();
        devices.clear();
        fields.clear();
        for (Realm r : unclaimed) indexRealm(r);
        for (Realm r : realms.values()) indexRealm(r);
        for (Mine m : mines.values()) if (m.holder != null && now < m.until)
            realm(m.holder).borrowed = m.loan;
    }

    private void indexRealm(Realm r) {
        r.borrowed = null;
        int radius=r.reservedRadius();
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            Pos.Chunk c = r.monument.chunk().offset(x,z);
            reserved.put(c,r);
            if (r.capital(c)) claims.put(c,r);
        }
        for (Pos.Chunk c : r.land.keySet()) claims.put(c,r);
        for (Machine m : r.machines.values()) {
            devices.put(m.pos,m);
            for (Pos p : m.area()) fields.put(p,m);
        }
    }

    public void openTrial(List<Realm> plots) {
        require(songfeng && number==1 && !practice && realms.isEmpty() && unclaimed.isEmpty(),"非空白试玩地图");
        require(plots.stream().map(r->r.monument).toList().equals(StarterWorld.ESTATES),"试营位置不符");
        unclaimed.addAll(plots);
        practice=true;
        index();
    }

    public void claim(Realm plot,UUID player,String name) {
        open();
        require(songfeng && practice && !realms.containsKey(player),"无法选择试营");
        require(unclaimed.remove(plot),"这座试营已有人接手，请选择另一座");
        plot.owner=player;
        plot.lord=name;
        plot.founded=now;
        plot.nextDay=now+DAY;
        plot.nextMigrant=now+3L*DAY;
        for (Resident resident : plot.people) {
            resident.arrived=now;
            resident.death=now+30L*DAY;
        }
        plot.log(now,"接手试营 · "+name);
        realms.put(player,plot);
        index();
    }

    public void open() { require(!closed && now < end,"赛季已结算"); }
    public int day() { return (int)((Math.min(now,end-1) - start)/DAY) + 1; }
    public boolean late() { return now >= lastMonth; }
    public Realm realm(UUID id) { return check(realms.get(id),"请先立碑建国"); }
    public Realm owner(Pos p) { return claims.get(p.chunk()); }
    public boolean inPublic(Pos.Chunk c) {
        if (spawn.chunk().distance(c) <= 1) return true;
        for (Mine m : mines.values()) if (!m.unavailable && m.post.chunk().distance(c)<=m.radius) return true;
        return false;
    }
    public boolean landmark(Pos at) {
        if (songfeng && StarterWorld.landmark(at)) return true;
        for (Mine site : mines.values()) {
            if (at.equals(site.retired)) return true;
            if (site.unavailable) continue;
            if (site.placed && at.equals(site.post)) return true;
            if (site.developed && Math.abs(at.x()-site.post.x())<=21 && Math.abs(at.z()-site.post.z())<=21
                    && at.y()>=site.post.y()-7) return true;
        }
        return false;
    }
    public Mine mine(int id) { return check(mines.get(id),"矿场不存在"); }
    public Mine holding(UUID id) {
        for (Mine m : mines.values()) if (id.equals(m.holder)) return m;
        return null;
    }

    public War war(UUID owner) {
        for (War w : wars.values()) if (w.involves(owner)) return w;
        return null;
    }
    public War zone(Pos p, boolean includeNotice) {
        for (War w : wars.values())
            if ((includeNotice || w.active) && w.center.flat2(p) <= 32L*32) return w;
        return null;
    }

    public boolean locked(Pos.Chunk c) {
        for (War w : wars.values()) {
            if (w.target.chunk().equals(c) || touches(c,w.center,32)) return true;
        }
        return false;
    }

    public static boolean touches(Pos.Chunk c, Pos center, int radius) {
        long dx = center.x() - Math.clamp(center.x(), c.x()*16,c.x()*16+15);
        long dz = center.z() - Math.clamp(center.z(), c.z()*16,c.z()*16+15);
        return dx*dx + dz*dz <= radius*radius;
    }

    public List<Standing> ranking() {
        List<Realm> ordered = new ArrayList<>(realms.values());
        ordered.sort(Comparator.comparingInt(Realm::score).reversed().thenComparingLong(r -> r.founded));
        List<Standing> result = new ArrayList<>();
        int previous = -1, rank = 0;
        for (Realm r : ordered) {
            int score = r.score();
            if (score != previous) rank = result.size()+1;
            previous = score;
            result.add(new Standing(r.owner, r.lord, r.name, rank, score, r.merit.build(), r.scienceScore(),
                    r.merit.commerce(), r.merit.conquest(), rank == 1 ? 2 : rank <= 3 ? 1 : 0));
        }
        return result;
    }

    public record Standing(UUID id, String lord, String name, int rank, int score, int build, int research,
                           int trade, int war, int choices) {}

    public void choose(Realm r, Tech t) {
        open();
        require(featured.contains(t) && !r.knows(t) && r.gifts.size() < r.giftCount,"不符合提前解锁条件");
        r.gifts.add(t);
        r.queue.remove(t);
        r.log(now,"上季奖励 · " + t.title);
    }

    public void pact(Realm r, Realm peer) {
        require(peer != r, "不能与自己结盟");
        if (r.allies.contains(peer.owner)) {
            r.allies.remove(peer.owner);
            peer.allies.remove(r.owner);
            protect(r,peer,now + DAY);
            r.log(now,"退出与" + peer.name + "的盟约");
            peer.log(now,r.name + "退出盟约");
            return;
        }
        War conflict = war(r.owner);
        require(conflict == null || !conflict.involves(peer.owner),"争夺期间不能与对方结盟");
        if (r.invitations.remove(peer.owner)) {
            peer.invitations.remove(r.owner);
            r.allies.add(peer.owner);
            peer.allies.add(r.owner);
            r.log(now,"与" + peer.name + "结盟");
            peer.log(now,"与" + r.name + "结盟");
        } else if (!peer.invitations.add(r.owner)) peer.invitations.remove(r.owner);
    }

    public void protect(Realm a, Realm b, long until) {
        a.peace.merge(b.owner,until,Math::max);
        b.peace.merge(a.owner,until,Math::max);
    }
}
