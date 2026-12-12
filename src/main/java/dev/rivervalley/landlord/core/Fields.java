package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;

final class Fields {
    private Fields() {}

    static long growth(Machine m, WorldPort w) {
        long next = NEVER;
        for (Pos p : m.area()) {
            String item = w.block(p);
            boolean field = m.kind == Kind.FARM;
            if (!m.timesGrowth(item) || field && w.age(p)>=7) {
                m.growth.remove(p);
                continue;
            }
            Machine.Growth g = m.growth.get(p);
            if (g == null || !item.equals(g.crop())) {
                g = new Machine.Growth(item,m.elapsed + (field ? 10L : 30L)*MINUTE_WORK);
                m.growth.put(p,g);
            }
            next = Math.min(next,g.due()-m.elapsed);
        }
        return next;
    }

    static void grow(Machine m, WorldPort w) {
        for (var it = m.growth.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            Pos p = e.getKey();
            Machine.Growth g = e.getValue();
            if (g.due() > m.elapsed) continue;
            if (w.block(p).equals(g.crop())) {
                if (m.kind == Kind.FARM) w.setBlock(p,g.crop(),7);
                else {
                    if (!clearAbove(w,p,3)) {
                        e.setValue(new Machine.Growth(g.crop(),m.elapsed + MINUTE_WORK));
                        continue;
                    }
                    String log = g.crop().replace("_sapling","_log").replace("mangrove_propagule","mangrove_log");
                    String crown = log.equals("poplar_log") ? switch (Math.floorMod(p.x()*31+p.z(),3)) {
                        case 0 -> "yellow_poplar_leaves";
                        case 1 -> "orange_poplar_leaves";
                        default -> "red_poplar_leaves";
                    } : log.replace("_log","_leaves");
                    for (int y=0; y<4; ++y) w.setBlock(p.add(0,y,0),log,0);
                    // A small crown inside the registered 5x5 plot. Never replace other blocks.
                    for (Pos leaf : m.area()) {
                        if (leaf.flat2(p) <= 2 && w.block(leaf.add(0,4,0)).equals("air"))
                            w.setBlock(leaf.add(0,4,0),crown,0);
                    }
                }
            }
            it.remove();
        }
    }

    private static boolean clearAbove(WorldPort w, Pos p, int height) {
        for (int y=1; y<=height; y++) {
            String b = w.block(p.add(0,y,0));
            if (!b.equals("air") && !b.endsWith("_leaves")) return false;
        }
        return true;
    }

    private record Row(int index, String crop, List<Pos> empty, List<Pos> ripe) {}

    static Job farm(Season s, Realm r, Machine m, WorldPort w) {
        boolean harvest = tool(s,r,m.front(),Kind.HARVESTER);
        boolean sow = tool(s,r,m.local(0,1),Kind.SEEDER) || tool(s,r,m.local(0,-1),Kind.SEEDER);
        require(harvest || sow,"正面接收割头，侧面接播种箱");
        int width = m.wide ? 2 : 1;
        Row best = null;
        for (int d=0; d<3; d++) {
            String crop = m.crops[d];
            Row row = new Row(d,crop,new ArrayList<>(),new ArrayList<>());
            for (int n=-width; n<=width; ++n) {
                Pos p = m.local(d+2,n);
                if (!"farmland".equals(w.block(p.add(0,-1,0)))) continue;
                String b = w.block(p);
                if ("air".equals(b)) row.empty.add(p);
                if (b.equals(crop.equals(WHEAT) ? WHEAT : "carrots") && w.age(p)>=7) row.ripe.add(p);
            }
            int seeds = crop.equals(WHEAT) ? m.seed : m.carrots;
            if (sow && seeds>0 && !row.empty.isEmpty()) {
                List<Pos> target = List.copyOf(row.empty.subList(0,Math.min(seeds,row.empty.size())));
                return Job.minutes("sow:" + crop + target,1 + (m.wide ? 1 : 0),Role.FARM,5,() -> {
                    if (crop.equals(WHEAT)) m.seed -= target.size(); else m.carrots -= target.size();
                    for (Pos p : target) plant(m,w,p,crop);
                });
            }
            if (best == null || row.ripe.size() > best.ripe.size()) best = row;
        }
        require(harvest && best != null && !best.ripe.isEmpty(),
                sow && m.seed+m.carrots == 0 ? "等待成熟或向种槽加入种子" : "等待作物成熟或空耕地");
        Row row = best;
        int n = row.ripe.size();
        boolean wheat = row.crop.equals(WHEAT);
        int output = n * (wheat || sow ? 1 : 2);
        require(!wheat || sow || m.seed + n <= 1024,"种槽已满，请取回种子");
        Stock dst = Operations.box(r,w,m.back(),"背面缺出料箱");
        require(dst.room(row.crop) >= output,"出料箱已满");
        return Job.minutes("reap:" + sow + row.crop + row.ripe,2 + (sow?1:0) + (m.wide?1:0),Role.FARM,5,() -> {
            if (!dst.add(row.crop,output)) throw new Rule("出料箱已满");
            if (wheat && !sow) m.seed += n;
            for (Pos p : row.ripe) {
                if (sow) plant(m,w,p,row.crop);
                else { w.setBlock(p,"air",0); m.growth.remove(p); }
            }
            if (wheat) r.merit.built.add(Merit.Achievement.HARVEST);
        });
    }

    private static void plant(Machine m, WorldPort w, Pos p, String crop) {
        String block = crop.equals(WHEAT) ? WHEAT : "carrots";
        w.setBlock(p,block,0);
        m.growth.put(p,new Machine.Growth(block,m.elapsed+10L*MINUTE_WORK));
    }

    private static boolean tool(Season s,Realm r,Pos p,Kind kind) {
        Machine m = s.devices.get(p);
        return m != null && m.kind == kind && !m.paused && r.owns(p.chunk()) && !r.disabled(p,s.now);
    }

    static Job forest(Season s,Realm r, Machine m, WorldPort w) {
        Stock dst = Operations.box(r,w,m.front(),"正面缺出料箱");
        Stock src = r.owns(m.back().chunk()) ? w.stock(m.back()) : null;
        boolean stump = false;
        for (Pos base : m.area()) {
            String log = w.block(base);
            if (!matches(log,LOGS) || log.startsWith("stripped_") || !log.endsWith("_log")) continue;
            int height = 1;
            while (height<64) {
                Pos next=base.add(0,height,0);
                if (s.fields.containsKey(next) || !w.block(next).equals(log)) break;
                height++;
            }
            String sapling = log.replace("_log","_sapling").replace("mangrove_sapling","mangrove_propagule");
            boolean replant = height<=4 && src != null && src.count(sapling)>0;
            int n = Math.min(4,height - (replant ? 0 : 1));
            if (n<=0) { stump=true; continue; }
            String out = m.saw ? log.replace("_log","_planks") : log;
            int count = n * (m.saw ? 4 : 1);
            int y = height-1;
            require(dst.room(out) >= count,"出料箱已满");
            return Job.minutes("logs:" + base + log + height + replant + out, m.saw?3:2,Role.GATHER,10,() -> {
                Stock.Transaction tx = new Stock.Transaction();
                if (replant) require(tx.edit(src).take(sapling,1),"缺树苗");
                require(tx.edit(dst).add(out,count),"出料箱已满");
                tx.commit();
                for (int i=0; i<n; ++i) w.setBlock(base.add(0,y-i,0),"air",0);
                if (replant) {
                    w.setBlock(base,sapling,0);
                    m.growth.put(base,new Machine.Growth(sapling,m.elapsed+30L*MINUTE_WORK));
                }
            });
        }
        throw new Rule(stump ? "保留树桩 · 后方箱缺对应树苗" : "等待 5×5 林地长成");
    }

    static Job mine(Season s, Realm r, Machine m, WorldPort w) {
        if (!m.surveyed) {
            m.deposit = new ArrayList<>(w.ores(m.pos.chunk(),m.ore));
            m.surveyed = true;
        }
        int count = m.dual ? 2 : 1;
        List<Pos> batch = new ArrayList<>();
        while (!m.deposit.isEmpty() && batch.size() < count) {
            int i = m.deposit.size()-1-batch.size();
            if (i < 0) break;
            Pos p = m.deposit.get(i);
            String id = w.block(p);
            if (s.artificialOres.contains(p) || !(id.equals(m.ore+"_ore") || id.equals("deepslate_"+m.ore+"_ore")))
                m.deposit.remove(i);
            else batch.add(p);
        }
        require(batch.size() == count,count == 2 ? "不足两个天然矿位" : "天然矿藏已耗尽");
        String out = m.ore.equals("coal") ? "coal" : "raw_" + m.ore;
        Stock dst = Operations.box(r,w,m.front(),"正面缺出料箱");
        require(dst.room(out) >= count,"出料箱已满");
        return Job.minutes("mine:" + batch + out,4*count,Role.GATHER,10,() -> {
            require(dst.add(out,count),"出料箱已满");
            for (Pos p : batch) {
                w.setBlock(p,"air",0);
                m.deposit.removeLast();
            }
        });
    }
}
