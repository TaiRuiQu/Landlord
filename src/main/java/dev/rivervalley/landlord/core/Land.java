package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Realm.FULL_RADIUS;

/** Validate the full footprint before a vanilla block is placed or any materials change hands. */
public final class Land {
    private Land() {}

    private static void available(Season s, WorldPort world, Realm existing, Pos.Chunk c) {
        String where = c.label();
        require(world.withinBorder(c),"超出世界边界 " + where);
        require(!s.inPublic(c),"出生区或公共矿场 " + where);
        require(!s.locked(c),"战场已锁定 " + where);
        require(!s.claims.containsKey(c) || s.claims.get(c)==existing,"已被占领 " + where);
        require(!s.reserved.containsKey(c) || s.reserved.get(c)==existing,"国都预留圈 " + where);
    }

    public static void founding(Season s, WorldPort world, UUID id, Pos pos) {
        s.open();
        require(s.nether.contains(id),"本季须亲自进入下界");
        require(!s.realms.containsKey(id),"每位领主只能立一座国碑");
        for (int x=-FULL_RADIUS; x<=FULL_RADIUS; x++) for (int z=-FULL_RADIUS; z<=FULL_RADIUS; z++)
            available(s,world,null,pos.chunk().offset(x,z));
    }

    public static Realm found(Season s, WorldPort world, UUID id, String name, Pos pos) {
        founding(s,world,id,pos);
        Realm r = new Realm(id,name,pos,s.now);
        r.giftCount = s.eligibility.getOrDefault(id,0);
        s.realms.put(id,r);
        s.index();
        return r;
    }

    private static void outerRing(Season s, WorldPort world, Realm r) {
        for (int x=-FULL_RADIUS; x<=FULL_RADIUS; ++x) for (int z=-FULL_RADIUS; z<=FULL_RADIUS; ++z) {
            if (Math.max(Math.abs(x),Math.abs(z))!=FULL_RADIUS) continue;
            var c=r.monument.chunk().offset(x,z);
            require(!r.land.containsKey(c),"原有界桩在扩建圈内 "+c.label()+"，保留原领土");
            available(s,world,r,c);
        }
    }

    /** Old capitals already reserved their entire five-by-five area. Preserve every
     * boundary post, including a previous expansion lying on the new third ring. */
    public static void upgrade(Season s,WorldPort w) {
        if (s.schema!=1) return;
        List<Realm> all=new ArrayList<>(s.realms.values());
        all.addAll(s.unclaimed);
        for (var r : all) r.tightBorder=true;
        s.index();
        for (var r : all) {
            try {
                outerRing(s,w,r);
                r.tightBorder=false;
                s.index();
            } catch (Rule conflict) {
                r.log(s.now,"保留 5×5 国都 · "+conflict.getMessage());
            }
        }
        s.schema=2;
    }

    public static void expand(Season s, WorldPort world, Realm r) {
        s.open();
        require(r.knows(Tech.T02) && (!r.expanded || r.tightBorder),"需要丈量土地，且国都尚未扩建");
        outerRing(s,world,r);
        if (!r.expanded) r.spend(world,cost(SUPPLY,4,PARTS,4));
        r.tightBorder=false;
        r.expanded = true;
        r.merit.built.add(Merit.Achievement.CAPITAL);
        r.log(s.now,"国都扩建至 7×7 区块");
        s.index();
    }

    public static void validate(Season s, WorldPort world, Realm r, Machine m) {
        s.open();
        Pos.Chunk c = m.pos.chunk();
        require(m.kind != Kind.MONUMENT && r.knows(m.kind.unlock),"尚未解锁 " + m.kind.title);
        require(!s.devices.containsKey(m.pos) && !r.monument.equals(m.pos),"已有设施");
        if (m.kind == Kind.MARKER) {
            require(r.expanded,"请先把国都扩至 7×7 区块");
            require(r.land.size() < r.territoryCap(),"已达领土上限");
            available(s,world,null,c);
            require(c.edges().stream().anyMatch(edge -> r.owns(edge) && !r.disabled(edge.center(0),s.now)),
                    "需要与可用的本国区块共边");
            require(r.vault(world).missing(cost(SUPPLY,1,PARTS,1),0).isEmpty(),"扩地费为 1 补给箱和 1 构件箱");
        } else {
            require(r.owns(c),"请放在本国境内");
            require(!r.disabled(m.pos,s.now),"该区块还在停产期");
            if (m.kind == Kind.LAB || m.kind == Kind.CAMP || m.kind == Kind.MARKET)
                require(r.find(m.kind) == null,"本国已有" + m.kind.title);
            area(s,r,m);
        }
    }

    public static void area(Season s, Realm r, Machine m) {
        for (Pos p : m.area()) {
            require(r.owns(p.chunk()),"作业范围越界 " + p.label());
            for (int y=m.workBottom()-4;y<=m.workTop()+1;y++) {
                Machine plot=s.fields.get(new Pos(p.x(),y,p.z()));
                require(plot==null || plot==m || plot.workBottom()>m.workTop() || plot.workTop()<m.workBottom(),
                        "与其他作业范围重叠 " + p.label());
            }
            for (Machine other : r.machines.values())
                require(other.kind != Kind.MINER || !other.pos.chunk().equals(p.chunk()),"与采矿区块重叠");
        }
        if (m.kind == Kind.MINER) {
            for (Machine other : r.machines.values()) {
                if (other == m) continue;
                require(other.kind != Kind.MINER || !other.pos.chunk().equals(m.pos.chunk()),"该区块已有采矿机");
                require(other.area().stream().noneMatch(p -> p.chunk().equals(m.pos.chunk())),"与现有耕地或林地重叠");
            }
        }
    }

    public static Machine place(Season s, WorldPort world, Realm r, Kind k, Pos p, int facing) {
        Machine m = new Machine(r.nextMachine,k,p,facing);
        validate(s,world,r,m);
        if (k == Kind.MARKER) {
            r.spend(world,cost(SUPPLY,1,PARTS,1));
            r.land.put(p.chunk(),p);
            r.log(s.now,"设立界桩 " + p.chunk().label());
        }
        r.nextMachine++;
        r.machines.put(m.id,m);
        s.index();
        return m;
    }

    public static void build(Realm r, WorldPort w, Stock bag, Kind k) {
        require(k != Kind.MONUMENT && r.knows(k.unlock),"尚未解锁此设备");
        Stock.Transaction change = new Stock.Transaction();
        Stock vault = change.edit(r.vault(w));
        require(vault.pay(k.cost,0),"国仓缺少 " + describe(vault.missing(k.cost,0)));
        require(change.edit(bag).add(k.id(),k.quantity),"背包空间不足");
        change.commit();
    }

    public static boolean connectedWithout(Realm r, Pos.Chunk removed) {
        Set<Pos.Chunk> unseen = new HashSet<>(r.land.keySet());
        unseen.remove(removed);
        Queue<Pos.Chunk> frontier = new ArrayDeque<>();
        for (Pos.Chunk c : unseen) if (c.edges().stream().anyMatch(r::capital)) frontier.add(c);
        while (!frontier.isEmpty()) {
            Pos.Chunk c = frontier.remove();
            if (unseen.remove(c)) frontier.addAll(c.edges());
        }
        return unseen.isEmpty();
    }

    public static boolean exposed(Season s, Pos.Chunk c) {
        return c.edges().stream().anyMatch(edge -> !s.claims.containsKey(edge)
                && !s.reserved.containsKey(edge) && !s.inPublic(edge));
    }

    public static void canRemove(Season s, Realm r, Machine m) {
        if (m.kind == Kind.MARKER) {
            Pos.Chunk c = m.pos.chunk();
            require(!s.locked(c) && !r.disabled(m.pos,s.now),"战区或停产区块暂时锁定");
            require(connectedWithout(r,c),"移除此界桩会使领土断开");
            for (Machine other : r.machines.values()) if (m != other) {
                require(!c.equals(other.pos.chunk()) && other.area().stream().noneMatch(p -> c.equals(p.chunk())),
                        "请先拆除该区块内的设备和作业区");
            }
        }
        if (m.kind == Kind.MARKET)
            require(s.orders.values().stream().noneMatch(o -> o.involves(r.owner)),"请先结束本站订单");
        if (m.kind == Kind.CAMP) require(s.war(r.owner)==null,"争夺期间不能拆除集结营");
    }

    public static void remove(Season s, Realm r, Machine m) {
        canRemove(s,r,m);
        if (m.kind == Kind.MARKER) {
            Pos.Chunk c = m.pos.chunk();
            r.land.remove(c);
            r.beds.removeIf(p -> p.chunk().equals(c));
            if (r.warehouse != null && c.equals(r.warehouse.chunk())) r.warehouse = null;
            r.log(s.now,"放弃领土 " + c.label());
        }
        r.deposit(SEEDS,m.seed);
        r.deposit(CARROT,m.carrots);
        Resident worker = r.worker(m.id);
        if (worker != null) worker.station = 0;
        if (r.manual == m.id) r.manual = 0;
        r.machines.remove(m.id);
        s.index();
    }
}
