package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;

final class Operations {
    private Operations() {}

    static Stock box(Realm r, WorldPort w, Pos p, String message) {
        require(r.owns(p.chunk()),"连接的容器超出领地");
        return check(w.stock(p),message);
    }

    static Job plan(Season s, WorldPort w, Realm r, Machine m) {
        return switch (m.kind) {
            case FARM -> Fields.farm(s,r,m,w);
            case FORESTER -> Fields.forest(s,r,m,w);
            case MINER -> Fields.mine(s,r,m,w);
            case OVEN, PACKER -> craft(w,r,m);
            case LAB -> {
                require(!r.researchPaused,"研究已暂停");
                require(r.researchToday < 10L*HOUR_WORK,"今日已研究 10 点");
                Tech t = check(r.current(),r.queue.isEmpty() ? "请在国碑排入课题" : "前置课题尚未完成");
                long left = t.work() - r.science.getOrDefault(t,0L);
                yield new Job(t.name(),1,null,Math.min(left,10L*HOUR_WORK-r.researchToday),() -> {});
            }
            case CAMP -> {
                require(!r.training.isEmpty(),"没有待训练单位");
                Unit u = r.training.getFirst();
                yield Job.minutes(u.name(),2,null,u.minutes,() -> r.troops.add(r.training.removeFirst()));
            }
            case SORTER -> sort(w,r,m);
            default -> throw new Rule("被动设备");
        };
    }

    private static Job craft(WorldPort w, Realm r, Machine m) {
        Stock src = box(r,w,m.back(),"背面缺原料箱");
        Stock dst = box(r,w,m.front(),"正面缺出料箱");
        int count = 1, minutes = 30, power = 2;
        Map<String,Integer> price;
        String output;
        if (m.kind == Kind.OVEN) {
            count = m.boosted ? 2 : 1;
            minutes = 5;
            power = 2*count;
            price = cost(WHEAT,3*count);
            output = BREAD;
        } else {
            output = m.pack;
            if (m.autoPack) {
                double a = 1 - dst.count(SUPPLY)/(double)m.suppliesTarget;
                double b = 1 - dst.count(PARTS)/(double)m.partsTarget;
                require(Math.max(a,b) > 0,"两类库存均已达标");
                output = a>=b ? SUPPLY : PARTS;
            }
            price = output.equals(SUPPLY) ? cost(BREAD,8,PLANKS,4) : cost(IRON,4,PLANKS,4);
        }
        int floor = r.reserve(src,w);
        Stock.Transaction change = new Stock.Transaction();
        if (!change.edit(src).pay(price,floor))
            throw new Rule("缺 " + describe(src.missing(price,floor)) + (floor>0 ? " · 保留口粮 " + floor : ""));
        require(change.edit(dst).add(output,count),"出料箱已满");
        return Job.minutes(output+count,power,Role.CRAFT,minutes,() -> {
            change.commit();
            r.merit.built.add(m.kind == Kind.OVEN ? Merit.Achievement.BAKE : Merit.Achievement.PACK);
        });
    }

    private static Job sort(WorldPort w, Realm r, Machine m) {
        Stock base = box(r,w,m.back(),"背面缺原料箱");
        Stock.Transaction change = new Stock.Transaction();
        Stock src = change.edit(base);
        int moved = 0;
        for (int slot = 0; slot < src.slots() && moved < 16; slot++) {
            String item = src.id(slot);
            if (item == null || Stock.OPAQUE.equals(item)) continue;
            int keep = Math.max(m.floors.getOrDefault(item,0),BREAD.equals(item) ? r.reserve(base,w) : 0);
            Pos to = Goods.matches(item,m.filter) ? m.front() : m.local(0,1);
            Stock actual = r.owns(to.chunk()) ? w.stock(to) : null;
            if (actual == null || actual == base) continue;
            Stock dst = change.edit(actual);
            int n = Math.min(16-moved,Math.min(src.count(item)-keep,dst.room(item)));
            if (n > 0 && src.take(item,n) && dst.add(item,n)) moved += n;
        }
        require(moved>0,"缺料、已保底或目标箱已满");
        return Job.minutes("sort:" + m.filter,1,null,5,change::commit);
    }
}
