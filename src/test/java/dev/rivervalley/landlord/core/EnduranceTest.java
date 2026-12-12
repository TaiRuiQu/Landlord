package dev.rivervalley.landlord.core;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Time.*;

class EnduranceTest extends Valley {
    private void outfit(Realm country,int x) {
        Machine field=put(country,FARM,x,0,0);
        put(country,HARVESTER,x,-1,0);
        put(country,SEEDER,x+1,0,0);
        for (Pos fieldPos : field.area()) {
            setBlock(fieldPos.add(0,-1,0),"farmland",0);
            setBlock(fieldPos,"wheat",7);
        }
        box(field.back()).add(WHEAT,3);
        Machine oven=put(country,OVEN,x,2,2);
        Machine pack=put(country,PACKER,x,4,2);
        Machine lab=put(country,LAB,x-2,4,0);
        put(country,WATERWHEEL,x-1,-1,0);
        for (int z=0;z<9;z++) put(country,SHAFT,x-1,z,0);
        put(country,WATERWHEEL,x-1,9,0);
        box(pack.front());
        country.breadFloor=16;
        stock(country.warehouse).add(BREAD,50);
        stock(country.warehouse).add("oak_planks",512);
        for (var job : List.of(field,oven,pack,lab)) {
            Resident member=new Resident("小满","招募",Role.CRAFT,s.now);
            bed(country,country.people.size());
            country.people.add(member);
            country.assign(member.id,job.id);
        }
        Machine trade=put(country,MARKET,x+6,0,0);
        box(trade.front());
        box(trade.back()).add(x%320==0?SUPPLY:PARTS,15);
        country.learned.add(E02);
        for (Tech tech : List.of(T02,T03,T05,T06,T07,T08,T09,T10,T11,T12,A01)) country.enqueue(tech,false);
    }

    @Test void twelveOfflineNationsAcrossAnEntireSeason() {
        List<Realm> realms=new ArrayList<>();
        for (int i=0;i<12;i++) {
            if (i>0) engine.advance(17+i);
            Realm nation=i==0?r:realm("河谷"+i,160*i);
            outfit(nation,160*i);
            realms.add(nation);
            engine.presence(nation.owner,false);
        }
        for (int i=0;i<12;i+=2) {
            var order=Order.open(s,realms.get(i),realms.get(i+1),SUPPLY,1,PARTS,1,15,20,true);
            order.a.confirmed=order.b.confirmed=true;
            order.tick(s,this);
        }
        long started=System.nanoTime();
        engine.advance(94L*DAY);
        System.out.printf(Locale.ROOT,"12 countries / 48 workers / 6 orders: %.3fs%n",(System.nanoTime()-started)*1.0e-9);
        assertTrue(s.closed);
        assertEquals(s.end,s.now);
        assertEquals(12,s.ranking().size());
        assertTrue(s.orders.isEmpty());
        for (int i=0;i<realms.size();i++) {
            var nation=realms.get(i);
            assertEquals(10,nation.merit.commerce());
            Machine market=nation.find(MARKET);
            assertEquals(15,stock(market.front()).count(i%2==0?PARTS:SUPPLY));
            assertTrue(nation.people.isEmpty());
            assertTrue(nation.knows(T07));
            assertFalse(nation.knows(T12));
            assertEquals(4,nation.history.stream().filter(line->line.contains("离世")).count());
            assertEquals(128,stock(nation.find(PACKER).front()).count(SUPPLY));
            assertEquals(0,stock(nation.warehouse).count(PLANKS));
            assertTrue(nation.find(OVEN).batches>2000);
            // Every loaf is either in the vault, consumed by a resident or inside a crate.
            assertEquals(50+nation.find(OVEN).batches-4*120-128*8,stock(nation.warehouse).count(BREAD));
        }
        String summary=Archive.JSON.toJson(s.ranking());
        engine.advance(10L*DAY);
        assertEquals(summary,Archive.JSON.toJson(s.ranking()));
    }

    @Test void catchUpEqualsManyShortStepsIncludingTradeAndLoanExpiry() {
        var peer=realm("驿路",160);
        var third=realm("云山",320);
        outfit(r,0);
        outfit(peer,160);
        outfit(third,320);
        for (Realm nation : s.realms.values()) engine.presence(nation.owner,false);
        r.learned.remove(E02);
        s.mine(2).lease(r,s.now);
        s.index();
        peer.find(OVEN).progress=87;
        third.people.getFirst().death=s.now+34L*HOUR+33;
        var order=Order.open(s,r,peer,SUPPLY,1,PARTS,1,6,6,true);
        order.a.confirmed=order.b.confirmed=true;
        order.tick(s,this);
        var other=new Valley();
        other.s=Archive.JSON.fromJson(Archive.JSON.toJson(s),Season.class);
        other.engine=new Engine(other.s,other);
        other.beds.addAll(beds);
        other.ages.putAll(ages);
        other.terrain.putAll(terrain);
        other.boxes.clear();
        boxes.forEach((pos,source)->{
            var copy=new Stock(source.slots());
            for (int i=0;i<source.slots();i++) copy.load(i,source.id(i),source.size(i));
            other.boxes.put(pos,copy);
        });
        long duration=4L*DAY+137;
        engine.advance(duration);
        var random=new SplittableRandom(263);
        while (duration>0) {
            long step=Math.min(duration,random.nextInt(1,513));
            other.engine.advance(step);
            duration-=step;
        }
        assertEquals(3,order.delivered);
        assertFalse(order.periodic);
        assertEquals(Archive.JSON.toJsonTree(s),Archive.JSON.toJsonTree(other.s));
        assertEquals(terrain,other.terrain);
        assertEquals(ages,other.ages);
        boxes.forEach((pos,one)->{
            var two=other.stock(pos);
            for (int i=0;i<one.slots();i++) {
                assertEquals(one.id(i),two.id(i));
                assertEquals(one.size(i),two.size(i));
            }
        });
    }
}
