package dev.rivervalley.landlord.core;

import org.junit.jupiter.api.Test;
import java.util.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static org.junit.jupiter.api.Assertions.*;

class ProductionTest extends Valley {
    @Test void twoOresMeansTwoNaturalPositionsAndEightPower() {
        Machine miner=put(MINER,5,5);
        staff(miner);
        miner.dual=true;
        miner.ore="copper";
        r.learned.addAll(List.of(B03,B04));
        Stock out=box(miner.front());
        Pos normal=p(3,2),deep=p(4,3),playerPlaced=p(8,8);
        setBlock(normal,"copper_ore",0);
        setBlock(deep,"deepslate_copper_ore",0);
        setBlock(playerPlaced,"copper_ore",0);
        s.artificialOres.add(playerPlaced);
        Machine steam=put(STEAM,4,5);
        box(steam.back()).add("coal",1);
        engine.advance(599);
        assertEquals(0,out.count("raw_copper"));
        assertEquals(8,miner.granted);
        engine.advance(1);
        assertEquals("air",block(normal));
        assertEquals("air",block(deep));
        assertEquals(2,out.count("raw_copper"));
        engine.advance(2*HOUR);
        assertEquals("copper_ore",block(playerPlaced));
        assertEquals(2,out.count("raw_copper"));
        assertEquals(20*MINUTE_WORK,steam.fuel);
        assertThrows(Rule.class,()->put(FARM,7,9));
        assertThrows(Rule.class,()->put(MINER,8,8));
    }

    @Test void foresterLeavesAStumpThenReplantsWithRealSaplings() {
        Machine m=put(FORESTER,2,3);
        staff(m);
        put(WATERWHEEL,1,3);
        Stock out=box(m.front()),in=box(m.back());
        assertEquals(25,m.area().size());
        assertFalse(m.area().contains(m.front()));
        Pos base=m.local(2,0);
        for (int i=0;i<4;i++) setBlock(base.add(0,i,0),"oak_log",0);
        engine.advance(20*MINUTE);
        assertEquals(3,out.count("oak_log"));
        assertEquals("oak_log",block(base));
        assertTrue(m.status.contains("树桩"));
        in.add("oak_sapling",2);
        m.saw=true;
        engine.advance(10*MINUTE);
        assertEquals(4,out.count("oak_planks"));
        assertEquals(1,in.count("oak_sapling"));
        assertEquals("oak_sapling",block(base));
        engine.advance(30*MINUTE-1);
        assertEquals("oak_sapling",block(base));
        engine.advance(1);
        for (int i=0;i<4;i++) assertEquals("oak_log",block(base.add(0,i,0)));
        engine.advance(10*MINUTE);
        assertEquals(20,out.count("oak_planks"));
        assertEquals(0,in.count("oak_sapling"));
        assertEquals("oak_sapling",block(base));
        assertEquals(3,m.granted);
    }

    @Test void sorterHonorsBothFloorsAndLeavesOverflowAtSource() {
        Machine sorter=put(SORTER,0,2);
        assertEquals(r.warehouse,sorter.back());
        put(WATERWHEEL,-1,2);
        Stock a=box(sorter.front());
        Stock b=new Stock(1);
        boxes.put(sorter.local(0,1),b);
        b.add(IRON,63);
        r.breadFloor=10;
        sorter.floors.put(BREAD,8);
        sorter.floors.put(IRON,7);
        vault.add(BREAD,28);
        vault.add(IRON,10);
        engine.advance(5*MINUTE);
        assertEquals(16,a.count(BREAD));
        assertEquals(63,b.count(IRON));
        engine.advance(10*MINUTE);
        assertEquals(18,a.count(BREAD));
        assertEquals(10,vault.count(BREAD));
        assertEquals(64,b.count(IRON));
        assertEquals(9,vault.count(IRON));
        b.take(IRON,10);
        engine.advance(5*MINUTE);
        assertEquals(7,vault.count(IRON));
        assertEquals(56,b.count(IRON));
    }

    @Test void carrotsWideRowsSowBeforeHarvestAndWheatComesBackInTenMinutes() {
        Machine m=put(FARM,0,0);
        m.wide=true;
        m.crops[1]=CARROT;
        s.index();
        farm(m);
        for (int x=-2;x<=2;x++) setBlock(m.local(3,x),"carrots",7);
        setBlock(m.local(4,1),"air",0);
        m.seed=1;
        put(WATERWHEEL,-1,0);
        Stock out=stock(m.back());
        engine.advance(5*MINUTE);
        assertEquals(2,m.granted);
        assertEquals(0,m.seed);
        assertEquals(0,out.count(WHEAT));
        engine.advance(5*MINUTE);
        assertEquals(5,out.count(WHEAT));
        assertEquals(4,m.granted);
        engine.advance(5*MINUTE);
        assertEquals(5,out.count(CARROT));
        assertEquals(0,age(m.local(2,0)));
        assertEquals(7,age(m.local(4,1)));
        engine.advance(5*MINUTE);
        assertEquals(7,age(m.local(2,0)));
        assertEquals(10,out.count(WHEAT));
    }

    @Test void poplarUsesSeasonalLeafNamesAndDecorationsStayIntact() {
        Machine m=put(FORESTER,0,0);
        var tree=m.local(2,-2);
        var pot=m.local(2,2);
        var bamboo=m.local(6,2);
        setBlock(tree,"poplar_sapling",0);
        setBlock(pot,"potted_oak_sapling",0);
        setBlock(bamboo,"bamboo_sapling",0);
        engine.advance(30*MINUTE);
        assertEquals("poplar_log",block(tree.add(0,3,0)));
        assertTrue(block(tree.add(0,4,0)).endsWith("_poplar_leaves"));
        assertEquals("potted_oak_sapling",block(pot));
        assertEquals("bamboo_sapling",block(bamboo));
    }

    @Test void aSameTimeSharedBoxCannotBeSpentTwice() {
        Machine a=put(OVEN,1,0);
        Machine b=put(r,OVEN,1,2,2);
        staff(a);
        staff(b);
        put(WATERWHEEL,0,1);
        put(SHAFT,0,0);
        put(SHAFT,0,2);
        Stock left=box(a.front()),right=box(b.front());
        assertEquals(a.back(),b.back());
        Stock input=box(a.back());
        input.add(WHEAT,3);
        engine.advance(10*MINUTE);
        assertEquals(1,left.count(BREAD)+right.count(BREAD));
        assertEquals(0,input.count(WHEAT));
        assertEquals(1,a.batches+b.batches);
    }

    @Test void automaticPackingTargetsAndLinkedOrderReleasePower() {
        Machine m=put(PACKER,6,2);
        staff(m);
        m.autoPack=true;
        m.suppliesTarget=2;
        m.partsTarget=1;
        put(WATERWHEEL,5,2);
        Stock in=box(m.back()),out=box(m.front());
        in.add(IRON,12);
        in.add("oak_planks",24);
        in.add(BREAD,32);
        out.add(SUPPLY,1);
        engine.advance(30*MINUTE);
        assertEquals(1,out.count(PARTS));
        engine.advance(60*MINUTE);
        assertEquals(2,out.count(SUPPLY));
        assertEquals(2,m.batches);
        assertFalse(m.running);
        Realm peer=realm("邻居",320);
        Machine market=put(MARKET,6,0);
        assertEquals(m.front(),market.back());
        put(peer,MARKET,325,5,0);
        Order o=Order.open(s,r,peer,SUPPLY,3,PARTS,1,2,2,false);
        m.order=o.id;
        m.autoPack=false;
        engine.advance(HOUR);
        assertEquals(3,out.count(SUPPLY));
        assertEquals(3,m.batches);
        assertFalse(m.running);
        assertEquals(0,m.granted);
        o.cancel(s,this,"测试撤单");
        engine.advance(HOUR);
        assertTrue(m.status.contains("已结束"));
        assertEquals(3,out.count(SUPPLY));
    }

    @Test void experienceStaysWithWorkerAndResearchAndTrainingStayFixed() {
        Machine m=put(OVEN,1,0);
        Resident p=staff(m);
        p.talent=Role.CRAFT;
        for (int i=0;i<40;i++) p.train(Role.CRAFT);
        assertEquals(95,p.percent(Role.CRAFT));
        for (int i=0;i<120;i++) p.train(Role.CRAFT);
        assertEquals(90,p.percent(Role.CRAFT));
        assertEquals(100,p.percent(Role.FARM));
        assertEquals(100,p.percent(null));
        m.boosted=true;
        put(WATERWHEEL,0,0);
        box(m.back()).add(WHEAT,6);
        Stock out=box(m.front());
        engine.advance(269);
        assertEquals(0,out.count(BREAD));
        engine.advance(1);
        assertEquals(2,out.count(BREAD));
        assertEquals(4,m.granted);
        r.assign(p.id,0);
        assertEquals(90,p.percent(Role.CRAFT));
    }
}
