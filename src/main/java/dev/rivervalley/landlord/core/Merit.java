package dev.rivervalley.landlord.core;

import java.util.*;

public final class Merit {
    public enum Achievement {
        HARVEST("自动收麦"), BAKE("自动烤面包"), PACK("封箱"), CAPITAL("国都扩建"), MOTOR("电动机带载");
        public final String title;
        Achievement(String title) { this.title = title; }
    }

    public Set<Achievement> built = new LinkedHashSet<>();
    public Set<Integer> earlyWins = new HashSet<>(), lateWins = new HashSet<>(), tradeDays = new HashSet<>();
    public Map<UUID,Integer> partners = new HashMap<>();

    public void trade(UUID partner, int day) {
        if (partners.getOrDefault(partner,0) < 10 && tradeDays.add(day)) partners.merge(partner,1,Integer::sum);
    }

    public void win(int day, boolean late, int held) {
        if (held >= 300) (late ? lateWins : earlyWins).add(day);
    }

    public int build() { return 5 * built.size(); }
    public int commerce() { return Math.min(25,tradeDays.size()); }
    public int conquest() { return Math.min(5,earlyWins.size()) + Math.min(20,lateWins.size()*2); }
}
