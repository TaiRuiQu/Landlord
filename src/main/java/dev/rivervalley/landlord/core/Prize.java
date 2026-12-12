package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.Rule.*;

/** Resolved wars never wait on a winner's UI. Any unclaimed choice defaults in deposit order. */
public final class Prize {
    public int war, count;
    public UUID winner, loser;
    public long deadline;
    public List<String> offered = new ArrayList<>();

    public Prize() {}
    public Prize(int war, UUID winner, UUID loser, int held, List<String> deposits, long now) {
        this.war = war;
        this.winner = winner;
        this.loser = loser;
        this.count = Math.min(held/300,deposits.size());
        this.offered.addAll(deposits);
        this.deadline = now + 60;
    }

    public void select(Season s, UUID who, int index) {
        require(s.prizes.contains(this) && winner.equals(who) && count > 0,"无可选赔款");
        require(index >= 0 && index < offered.size(),"选择已失效");
        String item=offered.remove(index);
        s.realm(winner).deposit(item,1);
        count--;
        var from=s.realm(loser);
        from.ledger.paid(from,s.now,war,item,count>0);
        s.realm(winner).log(s.now,"争夺 #"+war+" · 获赔 "+Goods.label(item)+" ×1");
        if (count == 0) refund(s);
    }

    public void refund(Season s) {
        for (String item : offered) s.realm(loser).deposit(item,1);
        offered.clear();
        s.prizes.remove(this);
    }

    void settle(Season s) {
        if (s.now >= deadline || count == offered.size()) {
            while (count > 0) select(s,winner,0);
        }
        if (count == 0 && !offered.isEmpty()) refund(s);
    }
}
