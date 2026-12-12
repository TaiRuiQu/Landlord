package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Tech.*;

public final class Realm {
    public static final int BASE_RADIUS=2, FULL_RADIUS=3;
    /** Only existing worlds may lack space for the new outer ring. */
    public boolean tightBorder;
    public UUID owner;
    public String lord, name;
    public Pos monument, warehouse;
    public boolean expanded, researchPaused, shortage, remoteMine;
    public long founded, lastRecruit, nextMigrant, nextDay, work, birth, ration, researchToday, truceUntil;
    public int popularity = 60, warPenalty, breadFloor, nextMachine = 1, arrivals;
    public String dailyReport = "尚未结算";
    public Set<Pos> beds = new LinkedHashSet<>();
    public Map<Pos.Chunk,Pos> land = new LinkedHashMap<>();
    public Map<Pos.Chunk,Long> suspended = new LinkedHashMap<>();
    public Map<Integer,Machine> machines = new LinkedHashMap<>();
    public List<Resident> people = new ArrayList<>(), applicants = new ArrayList<>();
    public Set<Tech> learned = new LinkedHashSet<>(), gifts = new LinkedHashSet<>();
    public Map<Tech,Long> science = new LinkedHashMap<>();
    public List<Tech> queue = new ArrayList<>();
    public List<Unit> troops = new ArrayList<>(), training = new ArrayList<>(), squad = new ArrayList<>();
    public Map<String,Integer> mail = new LinkedHashMap<>();
    public List<String> history = new ArrayList<>();
    public Set<UUID> allies = new HashSet<>(), invitations = new HashSet<>();
    public Map<UUID,Long> peace = new HashMap<>();
    public Merit merit = new Merit();
    public Ledger ledger = new Ledger();
    public int giftCount;
    public transient int manual;
    public transient boolean online;
    public transient Tech borrowed;

    public Realm() {}

    public Realm(UUID owner, String lord, Pos pos, long now) {
        this.owner = owner;
        this.lord = lord;
        this.name = lord + "的领地";
        this.monument = pos;
        this.founded = now;
        this.nextDay = now + DAY;
        this.nextMigrant = now + 3L*DAY;
        log(now, "在 " + pos.label() + " 立国");
    }

    public void log(long now, String event) {
        history.add("第" + ((now - founded)/DAY+1) + "日 " + event);
    }

    public int capitalRadius() { return expanded && !tightBorder ? FULL_RADIUS : BASE_RADIUS; }
    public int reservedRadius() { return tightBorder ? BASE_RADIUS : FULL_RADIUS; }
    public String capitalSize() { return capitalRadius()==FULL_RADIUS?"7×7":"5×5"; }
    public boolean capital(Pos.Chunk chunk) { return monument.chunk().distance(chunk) <= capitalRadius(); }
    public boolean owns(Pos.Chunk chunk) { return capital(chunk) || land.containsKey(chunk); }
    public boolean disabled(Pos p, long now) { return suspended.getOrDefault(p.chunk(),0L) > now; }
    public boolean knows(Tech t) { return t == null || learned.contains(t) || gifts.contains(t); }
    public boolean has(Tech t) { return knows(t) || t == borrowed; }
    public int score() { return merit.build() + scienceScore() + merit.commerce() + merit.conquest(); }
    public int scienceScore() { return Math.min(25,learned.size()); }
    public int populationCap() { return has(D01) ? 16 : 12; }
    public int territoryCap() { return has(D03) ? 8 : 4; }
    public int orderCap() { return has(E01) ? 3 : 1; }
    public int troopCap() { return has(F04) ? 18 : 12; }
    public int reservedTroops() { return Unit.sizeOf(troops) + Unit.sizeOf(training); }
    public boolean hasBed() { return people.size() < Math.min(populationCap(), beds.size()); }
    public long recruitAt() { return people.isEmpty() ? 0 : lastRecruit + (has(D02) ? 4 : 6)*HOUR; }

    public Machine machine(int id) { return check(machines.get(id),"找不到这台设备"); }
    public Machine at(Pos p) {
        for (Machine m : machines.values()) if (m.pos.equals(p)) return m;
        return null;
    }
    public Machine find(Kind type) {
        for (Machine m : machines.values()) if (m.kind == type) return m;
        return null;
    }
    public Resident worker(int machine) {
        for (Resident person : people) if (person.station == machine) return person;
        return null;
    }
    public Resident person(UUID id) {
        for (Resident person : people) if (person.id.equals(id)) return person;
        throw new Rule("当前居民不在名册中");
    }
    public boolean vacant() {
        for (Machine m : machines.values()) if (m.kind.staffed && worker(m.id) == null) return true;
        return false;
    }

    public void assign(UUID person, int machine) {
        Resident r = person(person);
        if (machine > 0) {
            require(machine(machine).kind.staffed, "该设备不需要工人");
            require(worker(machine) == null || worker(machine) == r, "工位已有居民");
            if (manual == machine) manual = 0;
        }
        r.station = machine;
    }

    public void enqueue(Tech t, boolean first) {
        require(!knows(t),"已掌握该课题");
        queue.remove(t);
        if (first) queue.addFirst(t); else queue.add(t);
    }

    /** Post-order with deduplication. Borrowed effects do not satisfy prerequisites. */
    public List<Tech> path(Tech goal) {
        Set<Tech> path=new LinkedHashSet<>();
        addPrerequisites(path,goal);
        return List.copyOf(path);
    }

    private void addPrerequisites(Set<Tech> path,Tech tech) {
        if (knows(tech) || path.contains(tech)) return;
        for (Tech prior : tech.prerequisites) addPrerequisites(path,prior);
        path.add(tech);
    }

    public int plan(Tech goal) {
        int previously=queue.size();
        for (Tech topic : path(goal)) if (!queue.contains(topic)) queue.add(topic);
        return queue.size()-previously;
    }

    public Tech current() {
        if (researchPaused || researchToday >= 10L * HOUR_WORK) return null;
        for (Tech t : queue)
            if (!knows(t) && t.prerequisites.stream().allMatch(this::knows)) return t;
        return null;
    }

    public void research(Tech t, long work, long now) {
        long credit = Math.min(work,10L*HOUR_WORK - researchToday);
        while (t != null && credit > 0) {
            long done = science.getOrDefault(t,0L);
            long add = Math.min(credit, t.work() - done);
            science.put(t,done + add);
            researchToday += add;
            credit -= add;
            if (done + add == t.work()) {
                learned.add(t);
                queue.remove(t);
                log(now, "完成研究「" + t.title + "」");
                t = current();
            }
        }
    }

    public void deposit(String item, int amount) {
        if (amount > 0) mail.merge(item, amount, Integer::sum);
    }

    public int reserve(Stock source, WorldPort world) {
        return warehouse != null && source == world.stock(warehouse) ? breadFloor : 0;
    }

    public Stock vault(WorldPort world) {
        require(warehouse != null, "请先登记国仓");
        return check(world.stock(warehouse), "国仓已拆除，请重新登记");
    }

    public void spend(WorldPort world, Map<String,Integer> cost) {
        if (cost.isEmpty()) return;
        Stock s = vault(world);
        Map<String,Integer> missing = s.missing(cost, 0);
        require(missing.isEmpty(), "国仓缺少 " + Goods.describe(missing));
        s.pay(cost,0);
    }

    public void train(WorldPort world, Unit unit) {
        require(find(Kind.CAMP) != null && has(unit.unlock),"缺少集结营或对应科技");
        require(reservedTroops() + unit.size <= troopCap(),"营地编制不足");
        spend(world, unit.cost);
        training.add(unit);
    }

    public void squad(Unit u, boolean add) {
        if (!add) { squad.remove(u); return; }
        require(Collections.frequency(troops,u) > Collections.frequency(squad,u),"营地没有更多该单位");
        require(Unit.sizeOf(squad) + u.size <= 6,"每次最多出场 6 点编制");
        squad.add(u);
    }
}
