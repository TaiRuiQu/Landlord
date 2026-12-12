package dev.rivervalley.landlord.core;

import java.util.Map;

import static dev.rivervalley.landlord.core.Goods.*;

public enum Kind {
    MONUMENT("国碑", null, false, 0, 1, cost("glass",2,"diamond",1,GOLD,2,"lodestone",1,"iron_block",2,"blaze_powder",1)),
    SHAFT("传动轴", null, false, 0, 8, cost(PLANKS,2,IRON,1)),
    WATERWHEEL("水车", null, false, 4, 1, cost(PLANKS,8,IRON,2)),
    WINDMILL("风车", null, false, 2, 1, cost(PLANKS,6,WOOL,4,IRON,1)),
    FARM("耕作台", null, true, 0, 1, cost(PLANKS,4,IRON,1)),
    HARVESTER("收割头", null, false, -2, 1, cost(PLANKS,2,IRON,2)),
    SEEDER("播种箱", Tech.T01, false, -1, 1, cost(CHEST,1,IRON,1)),
    OVEN("面包炉", Tech.T01, true, -2, 1, cost(FURNACE,1,IRON,2)),
    PACKER("装箱台", Tech.T01, true, -2, 1, cost(CHEST,1,PLANKS,4,IRON,2)),
    LAB("研究桌", null, true, -1, 1, cost("book",1,PLANKS,4,COPPER,1)),
    MARKER("界桩", Tech.T02, false, 0, 1, cost(PLANKS,4,IRON,1)),
    CAMP("集结营", Tech.T03, true, -2, 1, cost(PARTS,1,PLANKS,4)),
    MARKET("贸易站", Tech.T04, false, 0, 1, cost(CHEST,2,PARTS,1,GOLD,1)),
    MINER("采矿机", Tech.T05, true, -4, 1, cost(PARTS,2,"diamond",1)),
    FORESTER("伐木台", Tech.B01, true, -2, 1, cost(PARTS,1,PLANKS,4)),
    STEAM("蒸汽机", Tech.T06, false, 10, 1, cost(PARTS,2,FURNACE,1,COPPER,4)),
    GENERATOR("发电机", Tech.T07, false, 0, 1, cost(PARTS,2,COPPER,4,REDSTONE,2)),
    CABLE("电缆", Tech.T07, false, 0, 16, cost(COPPER,2,REDSTONE,1)),
    MOTOR("电动机", Tech.T07, false, 0, 1, cost(PARTS,1,COPPER,2,REDSTONE,1)),
    SORTER("分拣机", Tech.T08, false, -1, 1, cost(PARTS,1,"hopper",1,REDSTONE,2));

    public final String title;
    public final Tech unlock;
    public final boolean staffed;
    public final int power, quantity;
    public final Map<String, Integer> cost;

    Kind(String title, Tech unlock, boolean staffed, int power, int quantity, Map<String, Integer> cost) {
        this.title = title;
        this.unlock = unlock;
        this.staffed = staffed;
        this.power = power;
        this.quantity = quantity;
        this.cost = cost;
    }

    public String path() { return name().toLowerCase(java.util.Locale.ROOT); }
    public String id() { return "landlord:" + path(); }
    public String code() { return "K%02d".formatted(ordinal() + 1); }
    public boolean wire() { return this == SHAFT || this == CABLE; }
    public boolean connects(Kind neighbor) {
        return wire() && neighbor!=null && (neighbor==this || neighbor==GENERATOR || neighbor==MOTOR
                || this==SHAFT && (neighbor.consumer() || neighbor.power>0));
    }
    public boolean consumer() { return staffed || this == SORTER; }
}
