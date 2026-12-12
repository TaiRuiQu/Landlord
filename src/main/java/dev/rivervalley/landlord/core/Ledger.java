package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Merit.Achievement.*;

/** Read-only playtest measurements. No totals here contribute to merit, production or payment. */
public final class Ledger {
    public enum State { RUNNING, VACANT, UNPOWERED, STANDBY, PAUSED }

    /** Seconds of simulated real time, accumulated separately for each station, including retired ones. */
    public static final class Meter {
        public Kind kind;
        public long running, vacant, unpowered, standby, paused;
        public Meter() {}
        Meter(Kind kind) { this.kind=kind; }
        void add(State state,long seconds) {
            switch (state) {
                case RUNNING -> running+=seconds;
                case VACANT -> vacant+=seconds;
                case UNPOWERED -> unpowered+=seconds;
                case STANDBY -> standby+=seconds;
                case PAUSED -> paused+=seconds;
            }
        }
        public long total() { return running+vacant+unpowered+standby+paused; }
        public int utilization() { return total()==0?0:(int)(running*100/total()); }
    }

    public static final class Battle {
        public int war, durationSeconds, controlSeconds, signUpSupplies, deploymentSupplies;
        public String site,result;
        public Map<Unit,Integer> casualties=new LinkedHashMap<>();
        public Map<String,Integer> replacementCost=new LinkedHashMap<>(),compensationPaid=new LinkedHashMap<>();
        public boolean pending;
        public Battle() {}
        public int lost() { return casualties.values().stream().mapToInt(Integer::intValue).sum(); }
        public String summary() {
            return "报名 "+signUpSupplies+" 补 · 出场 "+deploymentSupplies+" 补 · 阵亡 "+lost()+
                    (lost()==0?"":" · 补训需 "+describe(replacementCost));
        }
    }

    public Map<Integer,Meter> stations=new LinkedHashMap<>();
    public Meter total=new Meter();
    public long secondsToFirstLine=-1, workSecondsToFirstLine=-1;
    public Battle firstBattle;
    public long surrenderedAt, secondsToSolo=-1, secondsToSquad=-1;

    void measure(Machine m,State state,long seconds) {
        stations.computeIfAbsent(m.id,id->new Meter(m.kind)).add(state,seconds);
        total.add(state,seconds);
    }

    void production(Realm r,long now) {
        if (secondsToFirstLine>=0) return;
        var done=r.merit.built;
        if (done.contains(HARVEST) && done.contains(BAKE) && done.contains(PACK)) {
            secondsToFirstLine=now-r.founded;
            workSecondsToFirstLine=r.work/3;
            r.log(now,"首次收麦、烤面包与封箱均已完成 · 建国后 "+Time.duration(secondsToFirstLine));
        }
    }

    void battle(Season s,Realm r,War war,War.Side side,String result,boolean surrendered) {
        Battle b=new Battle();
        b.war=war.id;
        b.durationSeconds=war.elapsed;
        b.controlSeconds=side.held;
        b.site=war.label(s);
        b.result=result;
        b.signUpSupplies=war.mine!=0?1:side==war.a?2:0;
        b.deploymentSupplies=side.fee;
        for (var soldier : side.units) if (soldier.hp<=0) {
            b.casualties.merge(soldier.type,1,Integer::sum);
            soldier.type.cost.forEach((item,count)-> {
                if (count>0) b.replacementCost.merge(item,count,Integer::sum);
            });
        }
        if (firstBattle==null) firstBattle=b;
        if (surrendered && surrenderedAt==0) surrenderedAt=s.now;
        r.log(s.now,"战报 #"+war.id+" · "+b.summary());
    }

    void paid(Realm realm,long now,int war,String item,boolean pending) {
        if (firstBattle!=null && firstBattle.war==war) {
            firstBattle.compensationPaid.merge(item,1,Integer::sum);
            firstBattle.pending=pending;
        }
        realm.log(now,"争夺 #"+war+" · 赔付 "+label(item)+" ×1");
    }

    /** Readiness is measured from the first surrender. Do not wait for a suitable opponent or vacancy. */
    void recovery(Realm r,WorldPort world,long now) {
        if (surrenderedAt==0 || secondsToSquad>=0 || !r.has(Tech.T03)
                || r.find(Kind.CAMP)==null || r.warehouse==null) return;
        Stock vault=world.stock(r.warehouse);
        if (vault==null) return;
        int n=vault.count(SUPPLY);
        if (n>=1 && secondsToSolo<0) secondsToSolo=now-surrenderedAt;
        if (n>=2 && !r.troops.isEmpty()) {
            secondsToSquad=now-surrenderedAt;
            r.log(now,"首次认输后已备齐带兵再战的补给 · 相隔 "+(secondsToSquad==0?"0 秒":Time.duration(secondsToSquad)));
        }
    }
}
