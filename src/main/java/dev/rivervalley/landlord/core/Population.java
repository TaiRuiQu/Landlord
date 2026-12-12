package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;

public final class Population {
    private Population() {}
    private static final String[] NAMES = {
        "阿禾","小满","青石","白露","谷雨","小溪","长林","云舟","小麦","砚秋","初九","青岚","春分","远山","芒种","晴川"
    };

    public static Resident recruit(Realm r, WorldPort w, long now, Role role) {
        require(r.hasBed(), "需要空床和人口名额");
        require(now >= r.recruitAt(),"下次招募还需 " + duration(r.recruitAt()-now));
        r.spend(w,cost(BREAD,8));
        r.lastRecruit = now;
        return arrive(r,now,"招募",role);
    }

    private static Resident arrive(Realm r, long now, String origin, Role role) {
        Resident worker = new Resident(nextName(r),origin,role,now);
        r.people.add(worker);
        r.log(now,origin + " · " + worker.name + "，擅长" + role.title);
        return worker;
    }

    private static String nextName(Realm r) {
        int i = r.arrivals++;
        return NAMES[i % NAMES.length] + (i >= NAMES.length ? Integer.toString(i/NAMES.length+1) : "");
    }

    public static void accept(Realm r, int index, long now) {
        require(r.hasBed(),"没有空床或名额");
        require(index >= 0 && index < r.applicants.size(),"申请已失效");
        Resident pick = r.applicants.get(index);
        pick.arrived = now;
        pick.death = now + 30L*DAY;
        r.people.add(pick);
        r.applicants.clear();
        r.log(now,"接纳移民 " + pick.name + "，擅长" + pick.talent.title);
    }

    static boolean canGrow(Realm r, WorldPort w) {
        if (r.people.size() < 2 || !r.hasBed() || r.popularity < 40 || r.warehouse == null) return false;
        Stock vault = w.stock(r.warehouse);
        return vault != null && vault.count(BREAD) >= r.people.size();
    }

    static long birthTime(Realm r) { return (r.popularity >= 75 ? 18L : 24L)*HOUR_WORK; }

    static long next(Realm r, long now, int rate, boolean growth) {
        long next = r.nextDay;
        if (!r.people.isEmpty()) next = Math.min(next,now + secondsFor(2L*HOUR_WORK - r.ration,rate));
        if (growth) next = Math.min(next,now + secondsFor(birthTime(r) - r.birth,rate));
        if (r.nextMigrant > now) next = Math.min(next,r.nextMigrant);
        for (Resident person : r.people)
            next = Math.min(next,person.warned ? person.death : person.death-2L*DAY);
        return next;
    }

    static void advance(Realm r, WorldPort w, long now, long work, boolean growth) {
        if (!r.people.isEmpty()) r.ration += work;
        if (growth) r.birth += work;
        Stock vault = r.warehouse == null ? null : w.stock(r.warehouse);
        if (r.ration >= 2L*HOUR_WORK) {
            r.ration -= 2L*HOUR_WORK;
            int n = r.people.size();
            int served = vault == null ? 0 : Math.min(vault.count(BREAD),n);
            if (served > 0) vault.take(BREAD,served);
            if (served < n) {
                if (!r.shortage) w.tell(r.owner,"国仓口粮短缺 · 本次发放 " + served + "/" + n);
                r.shortage = true;
            }
        }

        for (Iterator<Resident> it = r.people.iterator(); it.hasNext();) {
            Resident person = it.next();
            if (now >= person.death) {
                it.remove();
                String entry = person.name + " 离世 · " + person.origin + "于第"
                        + ((person.arrived - r.founded)/DAY+1) + "日 · " + person.skills();
                r.log(now,entry);
                w.tell(r.owner,entry);
            } else if (!person.warned && now >= person.death - 2L*DAY) {
                person.warned = true;
                String msg = person.name + " 进入生命最后 48 小时，请安排接任者";
                r.log(now,msg);
                w.tell(r.owner,msg);
            }
        }
        if (r.people.isEmpty()) r.ration = 0;

        if (growth && r.birth >= birthTime(r) && r.people.size() >= 2 && r.hasBed()) {
            r.birth -= birthTime(r);
            Resident child = arrive(r,now,"出生",Role.values()[r.arrivals%3]);
            w.tell(r.owner,child.name + " 出生了，已可指派岗位");
        }

        if (now >= r.nextDay) {
            if (!r.people.isEmpty()) {
                int food = r.shortage ? -6 : 2;
                int beds = r.people.size() > r.beds.size() ? -3 : 0;
                int carrots = vault != null && vault.take(CARROT,r.people.size()) ? 1 : 0;
                int war = Math.min(6,r.warPenalty);
                int delta = food + beds + carrots - war;
                r.popularity = Math.clamp(r.popularity + delta,0,100);
                r.dailyReport = "供粮%+d  住房%+d  蔬菜%+d  战事%+d".formatted(food,beds,carrots,-war);
            } else r.dailyReport = "暂无居民，民生暂不结算";
            r.warPenalty = 0;
            r.shortage = false;
            r.researchToday = 0;
            r.nextDay += DAY;
        }

        if (now >= r.nextMigrant && r.popularity >= 75 && r.vacant() && r.applicants.isEmpty()) {
            int count = r.has(Tech.D04) ? 2 : 1;
            for (int i = 0; i < count; ++i) {
                Role skill = Role.values()[r.arrivals%3];
                Resident p = new Resident(nextName(r),"移民",skill,now);
                p.experience[skill.ordinal()] = 200;
                r.applicants.add(p);
            }
            r.nextMigrant = now + 3L*DAY;
            w.tell(r.owner,"有熟练工匠申请移民，请到国碑查看");
        }
    }
}
