package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Time.*;

/** All wall time passes through this boundary scheduler. Offline and online use the same job path. */
public final class Engine {
    private final Season s;
    private final CombatPort world;

    public Engine(Season season, CombatPort world) {
        s=season;
        this.world=world;
        season.index();
    }

    public void presence(UUID id, boolean online) {
        Realm r = s.realms.get(id);
        if (r==null) return;
        r.online = online;
        if (!online) r.manual=0;
        War war = s.war(id);
        if (war!=null) {
            if (online) war.resume(s,world,id);
            else war.disconnect(s,world,id);
        }
    }

    public void recover() {
        for (War war : List.copyOf(s.wars.values())) if (war.active) war.interrupt(s,world);
        for (Realm r : s.realms.values()) {
            r.manual=0;
            r.online=false;
        }
    }

    private record Interval(long since,Industry industry) {}

    /**
     * Plans touch only one country's fields, fuel and containers. During a long catch-up a
     * bakery finishing in a distant town must not rebuild every other power network. Keep
     * each plan until its own next deadline or an event that could change its inputs.
     * All clocks are flushed together before a combat checkpoint or return to Minecraft.
     */
    public void advance(long seconds) {
        if (seconds<=0 || s.closed) return;
        long stop = s.now+Math.min(s.end-s.now,seconds);
        world.refresh();
        Map<UUID,Interval> intervals=new LinkedHashMap<>();
        Set<UUID> due=new HashSet<>();
        boolean initial=true;
        while (s.now < stop) {
            long next=stop;
            for (War war : s.wars.values()) next=Math.min(next,war.active ? s.now+1 : war.starts);
            for (Mine mine : s.mines.values()) if (mine.holder!=null) next=Math.min(next,Math.min(mine.next,mine.until));
            for (Prize prize : s.prizes) next=Math.min(next,prize.deadline);
            for (Order order : s.orders.values()) {
                next=Math.min(next,order.expires);
                if (order.next>s.now) next=Math.min(next,order.next);
            }
            for (Realm r : s.realms.values()) {
                var plan=intervals.computeIfAbsent(r.owner,id->new Interval(s.now,new Industry(s,world,r)));
                next=Math.min(next,plan.industry.next());
            }
            s.now=Math.max(s.now+1,next);
            due.clear();
            if (s.now==stop || s.wars.values().stream().anyMatch(w->w.active || w.starts<=s.now)) {
                due.addAll(intervals.keySet());
            } else {
                intervals.forEach((id,run)->{ if (run.industry.next()<=s.now) due.add(id); });
                for (Mine m : s.mines.values()) if (m.holder!=null && Math.min(m.next,m.until)<=s.now) due.add(m.holder);
                // A receipt may supply the next order, including chains spanning more than two markets.
                int previous;
                do {
                    previous=due.size();
                    for (Order order : s.orders.values()) {
                        if (initial || order.expires<=s.now || order.next==s.now ||
                                due.contains(order.a.owner) || due.contains(order.b.owner)) {
                            due.add(order.a.owner);
                            due.add(order.b.owner);
                        }
                    }
                } while (previous!=due.size());
            }
            for (Realm r : s.realms.values()) if (due.contains(r.owner)) {
                Interval run=intervals.remove(r.owner);
                run.industry.finish(s.now-run.since);
            }
            for (Mine mine : s.mines.values()) mine.advance(s,world);
            for (Order order : List.copyOf(s.orders.values())) if (due.contains(order.a.owner)) order.tick(s,world);
            for (War war : List.copyOf(s.wars.values())) war.tick(s,world);
            for (Prize prize : List.copyOf(s.prizes)) prize.settle(s);
            for (UUID id : due) {
                Realm r=s.realms.get(id);
                if (r!=null) r.ledger.recovery(r,world,s.now);
            }
            initial=false;
        }
        if (s.now>=s.end) close();
    }

    public void close() {
        if (s.closed) return;
        for (War war : List.copyOf(s.wars.values())) war.interrupt(s,world);
        for (Order order : List.copyOf(s.orders.values())) order.cancel(s,world,"赛季结束");
        for (Prize p : List.copyOf(s.prizes)) {
            p.deadline=s.now;
            p.settle(s);
        }
        for (Realm r : s.realms.values()) {
            r.log(s.now,"赛季结算 · "+r.score()+" 分");
            world.tell(r.owner,"本季结束 · 请在国碑查看排名和下季资格");
        }
        s.closed=true;
    }
}
