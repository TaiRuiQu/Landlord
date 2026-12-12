package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Time.*;

/**
 * Rebuilt at each production boundary. Paths only cross shafts or cables. Consumers are indivisible:
 * trial allocations are isolated until every power point can be supplied, including the generator,
 * motor and fuel limits. Power can pass through at most one generator and motor.
 */
public final class Power {
    private final Realm r;
    private final WorldPort world;
    private final long now;
    private final Map<Pos,Machine> nodes = new HashMap<>();
    private final Map<Machine,Integer> capacity = new LinkedHashMap<>();
    private final Map<Machine,List<Machine>> shafts = new HashMap<>(), cables = new HashMap<>();
    private final List<Machine> steam = new ArrayList<>();
    private final List<Machine> wheels = new ArrayList<>(), mills = new ArrayList<>();

    Power(Realm r, WorldPort world, long now) {
        this.r = r;
        this.world = world;
        this.now = now;
        for (Machine m : r.machines.values()) {
            m.idle("待机");
            m.requested = 0;
            if (r.disabled(m.pos,now) || m.paused) {
                m.started=0;
                m.idle(m.paused ? "已暂停" : "边境停产");
                continue;
            }
            nodes.put(m.pos,m);
            if (m.kind == WATERWHEEL) wheels.add(m);
            if (m.kind == WINDMILL) mills.add(m);
            if (m.kind == STEAM) {
                if (!world.steamWater(m.pos)) m.idle("需要相邻水源");
                else if (m.fuel <= 0 && !hasFuel(m)) m.idle("后方箱内缺少煤炭或木炭");
                else capacity.put(m,10);
            }
            if (m.kind == MOTOR) capacity.put(m,r.has(C04) ? 8 : 4);
            if (m.kind == GENERATOR) capacity.put(m,8);
            if (m.kind.wire()) m.idle(m.kind == SHAFT ? "机械传动 · 面对面连接" : "输电线路 · 面对面连接");
        }
        natural(wheels,true);
        natural(mills,false);
    }

    private void natural(List<Machine> list, boolean water) {
        list.sort(Comparator.comparingLong(m -> m.started == 0 ? NEVER : m.started));
        List<Machine> live = new ArrayList<>();
        for (Machine m : list) {
            int drop = water ? world.waterDrop(m.pos) : 0;
            if (drop < 0 || (!water && !world.wind(m.pos))) {
                m.started = 0;
                m.idle(water ? "需跨 3 格连续流动水" : "轮毂须露天，四周 3 格无遮挡");
            } else if (live.stream().anyMatch(other -> m.pos.distance2(other.pos) < (water ? 65 : 64))) {
                m.started = 0;
                m.idle(water ? "附近已有水车运行" : "风车间距不足 8 格");
            } else {
                if (m.started == 0) m.started = Math.max(1, now);
                live.add(m);
                capacity.put(m,water ? drop >= 2 && r.has(C02) ? 5 : 4 : 2);
            }
        }
    }

    private boolean hasFuel(Machine m) {
        Stock s = r.owns(m.back().chunk()) ? world.stock(m.back()) : null;
        return s != null && (s.count("coal") > 0 || s.count("charcoal") > 0);
    }

    private List<Machine> routes(Machine m, boolean electric) {
        var cache = electric ? cables : shafts;
        return cache.computeIfAbsent(m, start -> {
            int limit = electric ? (r.has(C04) ? 128 : 64) : (r.has(C01) ? 32 : 16);
            Kind conductor = electric ? CABLE : SHAFT;
            List<Machine> ends = new ArrayList<>();
            Map<Pos,Integer> distance = new HashMap<>();
            Queue<Pos> queue = new ArrayDeque<>();
            queue.add(start.pos);
            distance.put(start.pos,0);
            while (!queue.isEmpty()) {
                Pos p = queue.remove();
                int d = distance.get(p);
                for (Pos next : p.faces()) {
                    Machine other = nodes.get(next);
                    if (other == null || distance.putIfAbsent(next,d+1) != null) continue;
                    if (other.kind == conductor && d < limit) queue.add(next);
                    else if (capacity.containsKey(other) && (electric ? other.kind == GENERATOR
                            : (other.kind.power > 0 || (start.kind != GENERATOR && other.kind == MOTOR)))) ends.add(other);
                }
            }
            ends.sort(Comparator.<Machine>comparingInt(e -> e.kind == STEAM ? 2 : e.kind == MOTOR ? 1 : 0)
                    .thenComparingInt(e -> e.id));
            return ends;
        });
    }

    private static final class Junction {
        final List<Edge> pipes=new ArrayList<>();
        Edge connect(Junction to,int limit) {
            Edge a=new Edge(this,to,limit),b=new Edge(to,this,0);
            a.reverse=b;
            b.reverse=a;
            pipes.add(a);
            to.pipes.add(b);
            return a;
        }
    }

    private static final class Edge {
        final Junction from,to;
        int free;
        Edge reverse;
        Machine source;
        Edge(Junction from,Junction to,int free) {
            this.from=from;
            this.to=to;
            this.free=free;
        }
        void send(int amount) { free-=amount; reverse.free+=amount; }
        int flow() { return reverse.free; }
    }

    private final Junction root=new Junction();
    private final Map<Machine,Junction> input=new HashMap<>(),output=new HashMap<>();
    private final Map<Machine,Edge> limits=new LinkedHashMap<>();
    private final Map<Stock,Integer> reservedFuel=new HashMap<>();
    private final Set<Machine> onlineGenerators=new HashSet<>();
    private boolean prepared;

    private void connectGrid() {
        prepared=true;
        for (Machine m : capacity.keySet()) {
            Junction to=new Junction();
            output.put(m,to);
            Junction from=root;
            if (m.kind==GENERATOR || m.kind==MOTOR) {
                from=new Junction();
                input.put(m,from);
            }
            Edge limit=from.connect(to,capacity.get(m));
            if (from==root) limit.source=m;
            limits.put(m,limit);
        }
        // One limit for the entire connected cable network, including generators that are
        // farther apart than an individual motor's range. An unpowered machine takes no slot.
        Set<Pos> visited=new HashSet<>();
        for (Machine m : capacity.keySet()) if (m.kind==GENERATOR && visited.add(m.pos)) {
            List<Machine> generators=new ArrayList<>();
            Queue<Machine> todo=new ArrayDeque<>();
            todo.add(m);
            while (!todo.isEmpty()) {
                Machine node=todo.remove();
                if (node.kind==GENERATOR && !routes(node,false).isEmpty()) generators.add(node);
                for (Pos p : node.pos.faces()) {
                    Machine next=nodes.get(p);
                    if (next!=null && (next.kind==CABLE || next.kind==GENERATOR || next.kind==MOTOR)
                            && visited.add(p)) todo.add(next);
                }
            }
            generators.sort(Comparator.comparingInt(generator->generator.id));
            int slots=r.has(T10)?2:1;
            for (Machine generator : generators) {
                if (slots-->0) onlineGenerators.add(generator);
                else generator.idle("同一电网发电机已满 · 并联需要 T10");
            }
        }
        for (Machine m : capacity.keySet()) {
            if (onlineGenerators.contains(m)) {
                for (Machine src : routes(m,false)) output.get(src).connect(input.get(m),8);
            }
            if (m.kind==MOTOR) {
                for (Machine generator : routes(m,true)) if (onlineGenerators.contains(generator))
                    output.get(generator).connect(input.get(m),8);
            }
        }
    }

    private boolean mayDraw(Edge e,int stage) {
        if (e.source==null || e.source.kind!=STEAM) return true;
        if (stage==0) return false;
        if (e.source.fuel>0 || e.flow()>0) return true;
        if (stage==1) return false;
        Stock box=world.stock(e.source.back());
        return box!=null && box.count("coal")+box.count("charcoal")>reservedFuel.getOrDefault(box,0);
    }

    // Residual paths let a flexible earlier consumer switch to another source, without ever
    // reducing its allocation. Try renewable power, already burning fuel, then new fuel.
    private boolean augment(Junction target,int stage,List<Edge> turns) {
        Map<Junction,Edge> parent=new IdentityHashMap<>();
        Queue<Junction> todo=new ArrayDeque<>();
        todo.add(root);
        parent.put(root,null);
        while (!todo.isEmpty()) {
            Junction node=todo.remove();
            for (Edge e : node.pipes) {
                if (e.free==0 || parent.containsKey(e.to) || !mayDraw(e,stage)) continue;
                parent.put(e.to,e);
                if (e.to!=target) { todo.add(e.to); continue; }
                for (Edge step=e;step!=null;step=parent.get(step.from)) {
                    Machine source=step.source;
                    if (source!=null && source.kind==STEAM && source.fuel<=0 && step.flow()==0)
                        reservedFuel.merge(world.stock(source.back()),1,Integer::sum);
                    step.send(1);
                    turns.add(step);
                }
                return true;
            }
        }
        return false;
    }

    public boolean supply(Machine m, int demand) {
        m.requested=demand;
        if (!prepared) connectGrid();
        Junction target=new Junction();
        for (Machine source : routes(m,false)) output.get(source).connect(target,demand);
        List<Edge> turns=new ArrayList<>();
        for (int n=0;n<demand;n++) {
            if (augment(target,0,turns) || augment(target,1,turns) || augment(target,2,turns)) continue;
            for (Edge step : turns.reversed()) {
                step.send(-1);
                Machine source=step.source;
                if (source!=null && source.kind==STEAM && source.fuel<=0 && step.flow()==0)
                    reservedFuel.merge(world.stock(source.back()),-1,Integer::sum);
            }
            m.idle("动力不足 · 需要 " + demand + " 点");
            return false;
        }
        m.granted=demand;
        m.running=true;
        m.status="运转中";
        return true;
    }

    public long remaining() {
        long left=NEVER;
        for (var entry : capacity.entrySet()) {
            Machine m=entry.getKey();
            m.granted=limits.containsKey(m)?limits.get(m).flow():0;
            m.running=m.granted>0;
            if (m.running && m.kind==MOTOR) r.merit.built.add(Merit.Achievement.MOTOR);
            if (m.running && m.kind==STEAM) {
                if (m.fuel<=0) {
                    Stock box=world.stock(m.back());
                    if (!box.take("coal",1) && !box.take("charcoal",1))
                        throw new IllegalStateException("Missing reserved fuel at "+m.back());
                    m.fuel=(r.has(C03)?40L:30L)*MINUTE_WORK;
                }
                steam.add(m);
                left=Math.min(left,m.fuel);
            }
            if (m.kind==GENERATOR && prepared && !onlineGenerators.contains(m)) {
                if (routes(m,false).isEmpty()) m.idle("轴端未接入动力源");
                continue;
            }
            m.status="负载 " + m.granted + " / " + entry.getValue()
                    + (m.kind==STEAM ? " · 燃料余 " + duration(m.fuel/3) : "");
        }
        return left;
    }

    public void advance(long work) {
        for (Machine m : steam) m.fuel=Math.max(0,m.fuel-work);
    }
}
