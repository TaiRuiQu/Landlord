package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.Kind.*;

class Valley implements CombatPort {
    static final long START = 1_800_000_000L;
    final Map<Pos,Stock> boxes = new HashMap<>();
    final Map<Pos,String> terrain = new HashMap<>();
    final Map<Pos,Integer> ages = new HashMap<>();
    final Map<UUID,Point> players = new HashMap<>();
    final Set<Pos> beds = new HashSet<>();
    int drop=2, entered, left;
    boolean wind=true, water=true;
    Season s = new Season(START,new Pos(-1500,64,1000));
    Engine engine = new Engine(s,this);
    Realm r = realm("河谷",0);
    Stock vault = stock(r.warehouse);

    Realm realm(String name, int x) {
        UUID owner=UUID.randomUUID();
        s.nether.add(owner);
        Realm country=Land.found(s,this,owner,name,new Pos(x+6,64,6));
        country.online=true;
        country.warehouse=new Pos(x,64,3);
        box(country.warehouse);
        return country;
    }

    static Pos p(int x, int z) { return new Pos(x,64,z); }
    Stock box(Pos p) { return boxes.computeIfAbsent(p,k->new Stock(27)); }
    Machine put(Realm nation, Kind k, int x, int z, int facing) {
        if (k.unlock!=null) nation.learned.add(k.unlock);
        return Land.place(s,this,nation,k,p(x,z),facing);
    }
    Machine put(Kind k, int x, int z) { return put(r,k,x,z,0); }
    void bed(Realm nation, int offset) {
        Pos bed = nation.monument.add(offset,0,2);
        beds.add(bed);
        nation.beds.add(bed);
    }
    Resident staff(Machine m) {
        Resident worker=new Resident("阿禾","测试",Role.GATHER,s.now);
        bed(r,r.people.size());
        r.people.add(worker);
        r.assign(worker.id,m.id);
        return worker;
    }

    void farm(Machine farm) {
        staff(farm);
        put(HARVESTER,0,-1);
        put(SEEDER,1,0);
        for (Pos field : farm.area()) {
            setBlock(field.add(0,-1,0),"farmland",0);
            setBlock(field,"wheat",7);
        }
        box(farm.back());
    }

    void line() {
        farm(put(FARM,0,0));
        staff(put(r,OVEN,0,2,2));
        staff(put(r,PACKER,0,4,2));
        staff(put(LAB,-2,4));
        r.enqueue(Tech.T02,false);
        r.enqueue(Tech.T03,false);
        put(WATERWHEEL,-1,-1);
        for (int z=0;z<9;z++) put(SHAFT,-1,z);
        put(WATERWHEEL,-1,9);
        box(p(0,5));
        stock(p(0,1)).add(Goods.WHEAT,3);
    }

    @Override public Stock stock(Pos pos) { return boxes.get(pos); }
    @Override public boolean withinBorder(Pos.Chunk c) { return Math.abs(c.x())<2000 && Math.abs(c.z())<2000; }
    @Override public boolean bed(Pos p) { return beds.contains(p); }
    @Override public boolean nearby(UUID lord, Pos pos) { return true; }
    @Override public int waterDrop(Pos hub) { return drop; }
    @Override public boolean wind(Pos hub) { return wind; }
    @Override public boolean steamWater(Pos hub) { return water; }
    @Override public String block(Pos p) { return terrain.getOrDefault(p,"air"); }
    @Override public int age(Pos p) { return ages.getOrDefault(p,0); }
    @Override public void setBlock(Pos p, String block, int age) { terrain.put(p,block); ages.put(p,age); }
    @Override public List<Pos> ores(Pos.Chunk c, String type) {
        return terrain.keySet().stream().filter(p -> c.equals(p.chunk()) && block(p).endsWith(type+"_ore")).toList();
    }
    @Override public Pos surface(Pos pos) { return new Pos(pos.x(),64,pos.z()); }
    @Override public void tell(UUID owner,String text) {}
    @Override public void refresh() {}
    @Override public void enter(War war) {
        entered++;
        players.put(war.a.id,war.a.base);
        players.put(war.b.id,war.b.base);
    }
    @Override public void leave(War war) { left++; }
    @Override public void refreshBattle(War war) {}
    @Override public Point lord(UUID id) { return players.get(id); }
    @Override public void moveLord(UUID id,Point p) { players.put(id,p); }
    @Override public Point step(Point from,Point to,int climb) { return to; }
    @Override public boolean visible(Point from,Point to) { return true; }
    @Override public void signal(Point p,String event) {}
}
