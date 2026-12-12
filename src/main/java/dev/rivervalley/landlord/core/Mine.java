package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Time.*;

public final class Mine {
    public int id;
    public String name;
    public Tech loan;
    public Pos post;
    /** An unused v1 marker, removed only after its replacement has been established. */
    public Pos retired;
    public boolean placed, surveyed, developed, anchored, unavailable;
    public int radius=1;
    public String landscape="旷野";
    public UUID holder;
    public long until, next;
    public Map<UUID,Integer> awaiting = new LinkedHashMap<>();

    public Mine() {}
    public Mine(int id, String name, Tech loan, Pos pos) {
        this.id = id;
        this.name = name;
        this.loan = loan;
        this.post = pos;
    }

    public void lease(Realm r, long now) {
        holder = r.owner;
        until = now + 72L*HOUR;
        next = now + 12L*HOUR;
        r.borrowed = loan;
        r.log(now,"取得" + name + "的开采权，借用「" + loan.title + "」");
    }

    public void advance(Season s, WorldPort world) {
        if (holder == null) return;
        Realm r = s.realm(holder);
        while (next <= Math.min(s.now,until)) {
            boolean delivered = false;
            if (r.remoteMine && r.has(Tech.E04)) {
                Machine market = r.find(Kind.MARKET);
                if (market != null && !r.disabled(market.pos,s.now)) {
                    Stock dst = world.stock(market.front());
                    delivered = dst != null && r.owns(market.front().chunk()) && dst.add(Goods.PARTS,1);
                }
            }
            if (!delivered) awaiting.merge(holder,1,Integer::sum);
            next += 12L*HOUR;
        }
        if (s.now >= until) {
            r.borrowed = null;
            if (!r.knows(loan) && (loan==Tech.B02 || loan==Tech.A02)) {
                for (Machine m : r.machines.values()) {
                    if (loan==Tech.B02 && m.kind==Kind.FORESTER) m.saw=false;
                    if (loan==Tech.A02 && m.kind==Kind.FARM && m.wide) {
                        m.wide=false;
                        m.growth.keySet().retainAll(m.area());
                    }
                }
                if (loan==Tech.A02) s.index();
            }
            r.log(until, name + "开采期结束");
            world.tell(holder, name + "已到期，未领构件箱仍可到矿场领取");
            holder = null;
        }
    }

    public int collect(UUID who, Stock bag) {
        int n = Math.min(bag.room(Goods.PARTS),awaiting.getOrDefault(who,0));
        Rule.require(n > 0,"没有可领取的构件箱，或背包已满");
        Rule.require(bag.add(Goods.PARTS,n),"背包已满");
        awaiting.compute(who,(id,old) -> old == n ? null : old - n);
        return n;
    }
}
