package dev.rivervalley.landlord.core;

import java.util.Map;

public enum Unit {
    ZOMBIE("僵尸", Tech.T03, 1, 1, 0, 5, 24, "近战 · 每2秒3点"),
    SKELETON("骷髅", Tech.T03, 2, 1, 1, 10, 16, "射程3至10格 · 每2秒4点"),
    SPIDER("蜘蛛", Tech.F01, 1, 1, 0, 6, 12, "越障3格 · 1.5倍移速 · 每2秒2点"),
    CREEPER("苦力怕", Tech.F02, 2, 2, 0, 10, 18, "预警2秒 · 击退4格后退场"),
    WITCH("女巫", Tech.F03, 2, 2, 1, 12, 14, "每5秒治疗6格内一位友军4点");

    public final String title, description;
    public final Tech unlock;
    public final int size, minutes, hp;
    public final Map<String,Integer> cost;

    Unit(String title, Tech unlock, int size, int supplies, int parts, int minutes, int hp, String description) {
        this.title = title;
        this.unlock = unlock;
        this.size = size;
        this.minutes = minutes;
        this.hp = hp;
        this.cost = Goods.cost(Goods.SUPPLY,supplies,Goods.PARTS,parts);
        this.description = description;
    }

    public static int sizeOf(Iterable<Unit> units) {
        int sum = 0;
        for (Unit u : units) sum += u.size;
        return sum;
    }
}
