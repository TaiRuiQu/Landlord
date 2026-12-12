package dev.rivervalley.landlord.core;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Time.*;

class EconomyTest extends Valley {
    @Test void queuePlannerDeduplicatesAndPreservesPersonalChoices() {
        var nation=new Realm(UUID.randomUUID(),"学者",new Pos(0,64,0),s.now);
        nation.gifts.add(Tech.T01);
        nation.borrowed=Tech.C02;
        nation.enqueue(Tech.A01,false);
        nation.enqueue(Tech.T04,false);
        assertTrue(nation.path(Tech.C04).contains(Tech.C02));
        assertFalse(nation.path(Tech.C04).contains(Tech.T01));
        assertEquals(9,nation.plan(Tech.C04));
        assertEquals(List.of(Tech.A01,Tech.T04),nation.queue.subList(0,2));
        assertEquals(0,nation.plan(Tech.C04));
        assertEquals(11,nation.queue.size());
        while (!nation.queue.isEmpty()) {
            Tech topic=nation.current();
            assertNotNull(topic);
            nation.queue.remove(topic);
            nation.learned.add(topic);
        }
        assertTrue(nation.knows(Tech.C04));
    }
    @Test void registeredPlotVolumeIncludesSoilAndCrownsOnlyForManagedSpecies() {
        var forest=put(FORESTER,0,0);
        assertTrue(forest.timesGrowth("mangrove_propagule"));
        assertFalse(forest.timesGrowth("bamboo_sapling"));
        assertFalse(forest.timesGrowth("carrots"));
        for (int y=1;y<=5;y++) {
            Pos at=p(0,0).add(0,y,0);
            assertThrows(Rule.class,()->Land.place(s,this,r,FARM,at,0));
        }
        var terrace=Land.place(s,this,r,FARM,p(0,0).add(0,6,0),0);
        assertTrue(terrace.timesGrowth("wheat"));
        assertTrue(terrace.timesGrowth("carrots"));
        assertFalse(terrace.timesGrowth("potatoes"));
        assertFalse(terrace.timesGrowth("oak_sapling"));
    }

    @Test void catalogTotalsAndAccess() {
        assertEquals(20,Kind.values().length);
        assertEquals(36,Tech.values().length);
        assertEquals(1260,Arrays.stream(Tech.values()).mapToInt(t->t.hours).sum());
        assertEquals(420,Arrays.stream(Tech.values()).filter(t->t.name().startsWith("T")).mapToInt(t->t.hours).sum());
        assertEquals(25,s.claims.size());
        assertEquals(49,s.reserved.size());
        UUID peer=UUID.randomUUID();
        assertThrows(Rule.class,()->Land.founding(s,this,peer,p(320,0)));
        s.nether.add(peer);
        assertThrows(Rule.class,()->Land.founding(s,this,peer,p(64,0)));
        assertThrows(Rule.class,()->Land.founding(s,this,peer,s.spawn));
        assertThrows(Rule.class,()->Land.founding(s,this,peer,s.mine(1).post));
        assertThrows(Rule.class,()->Land.founding(s,this,r.owner,p(320,0)));
        assertThrows(Rule.class,()->Land.founding(s,this,peer,p(31999,0)));
        assertEquals(1,s.realms.size());
        r.learned.add(T02);
        vault.add(PARTS,6);
        assertThrows(Rule.class,()->Land.expand(s,this,r));
        assertEquals(6,vault.count(PARTS));
        vault.add(SUPPLY,6);
        Land.expand(s,this,r);
        assertEquals(49,s.claims.size());
        assertThrows(Rule.class,()->put(MARKER,64,64));
        Machine one=put(MARKER,64,0), two=put(MARKER,80,0);
        assertThrows(Rule.class,()->Land.remove(s,r,one));
        Land.remove(s,r,two);
        Land.remove(s,r,one);
        assertTrue(r.land.isEmpty());
        assertEquals(0,vault.count(PARTS));
    }

    @Test void tenHourWorkedExample() {
        line();
        r.breadFloor=16;
        vault.add(BREAD,16);
        vault.add("oak_planks",32);
        vault.add(IRON,8);
        Machine pack=r.find(PACKER);
        pack.pack=PARTS;
        for (int turn=0;turn<120;turn++) {
            // PLAYTEST explicitly holds proficiency at entry level for this worked example.
            for (Resident person : r.people) Arrays.fill(person.experience,0);
            if (turn==12) pack.pack=SUPPLY;
            engine.advance(5*MINUTE);
        }
        assertEquals(120,r.find(FARM).batches);
        assertEquals(120,r.find(OVEN).batches);
        assertEquals(3,stock(p(0,1)).count(WHEAT));
        assertEquals(68,vault.count(BREAD));
        assertEquals(0,vault.count(PLANKS));
        assertEquals(6,stock(pack.front()).count(SUPPLY));
        assertEquals(2,stock(pack.front()).count(PARTS));
        assertTrue(r.knows(T02));
        assertEquals(4L*HOUR_WORK,r.science.get(T03));
        assertEquals(10L*HOUR_WORK,r.researchToday);
        assertEquals(30L*MINUTE,r.ledger.secondsToFirstLine);
        assertEquals(30L*MINUTE,r.ledger.workSecondsToFirstLine);
        assertEquals(10L*HOUR,r.ledger.stations.get(r.find(FARM).id).running);
        assertEquals(40L*HOUR,r.ledger.total.total());
        assertEquals(0,r.ledger.total.unpowered);
        assertEquals(0,r.ledger.total.vacant);
    }

    @Test void playtestCountersKeepWallTimeEvenWhenOfflineOrRetired() {
        var oven=put(r,OVEN,0,2,2);
        engine.advance(59);
        staff(oven);
        engine.advance(68);
        box(oven.back()).add(WHEAT,3);
        engine.advance(72);
        put(WATERWHEEL,1,2);
        engine.presence(r.owner,false);
        engine.advance(900);
        oven.paused=true;
        engine.advance(193);
        var t=r.ledger.stations.get(oven.id);
        assertEquals(59,t.vacant);
        assertEquals(68,t.standby);
        assertEquals(72,t.unpowered);
        assertEquals(900,t.running);
        assertEquals(193,t.paused);
        assertEquals(1,oven.batches);
        Land.remove(s,r,oven);
        engine.advance(HOUR);
        assertEquals(1292,r.ledger.total.total());
        assertEquals(t.total(),r.ledger.stations.get(oven.id).total());
    }

    @Test void powerAndFullOutputDoNotUnassignOrConsume() {
        Machine farm=put(FARM,0,0);
        farm(farm);
        Machine oven=put(r,OVEN,0,2,2);
        Resident baker=staff(oven);
        stock(farm.back()).add(WHEAT,3);
        put(WATERWHEEL,-1,0);
        put(SHAFT,-1,1); put(SHAFT,-1,2);
        engine.advance(300);
        assertEquals(6,stock(farm.back()).count(WHEAT));
        assertEquals(0,oven.granted);
        assertTrue(oven.status.contains("动力"));
        put(WINDMILL,-2,2);
        vault.add("stone",27*64);
        engine.advance(300);
        assertEquals(9,stock(farm.back()).count(WHEAT));
        assertTrue(oven.status.contains("满"));
        assertSame(baker,r.worker(oven.id));
        vault.take("stone",64);
        engine.advance(300);
        assertEquals(1,vault.count(BREAD));
        assertEquals(9,stock(farm.back()).count(WHEAT));
        assertEquals(4,baker.experience[Role.CRAFT.ordinal()]);
    }

    @Test void splitOfflineTimeDeathAndResearchCeiling() {
        Machine lab=put(LAB,0,0);
        put(WATERWHEEL,1,0);
        Resident worker=staff(lab);
        r.enqueue(T03,false);
        r.enqueue(T01,false);
        r.enqueue(T02,false);
        engine.presence(r.owner,false);
        for (int i=0;i<7;i++) engine.advance(1);
        engine.advance(12*HOUR-7);
        assertTrue(r.knows(T01));
        assertEquals(4L*HOUR_WORK,r.researchToday);
        engine.presence(r.owner,true);
        engine.advance(10*HOUR);
        assertTrue(r.knows(T02));
        assertEquals(10L*HOUR_WORK,r.researchToday);
        worker.death=s.now + 5*HOUR;
        engine.presence(r.owner,false);
        engine.advance(DAY);
        assertEquals((long)HOUR_WORK,r.science.get(T03));
        assertNull(r.worker(lab.id));
        assertTrue(r.people.isEmpty());
        assertTrue(r.history.stream().anyMatch(line->line.contains("离世")));
    }

    @Test void idleSteamKeepsFuelAndMotorCannotLoop() {
        Machine oven=put(r,OVEN,0,2,2);
        staff(oven);
        put(MOTOR,1,2);
        put(CABLE,2,2);
        Machine generator=put(GENERATOR,3,2);
        put(SHAFT,4,2);
        Machine steam=put(STEAM,5,2);
        Stock fuel=box(steam.back()), src=box(oven.back());
        fuel.add("coal",1);
        engine.advance(1800);
        assertEquals(1,fuel.count("coal"));
        src.add(WHEAT,3);
        engine.advance(300);
        assertEquals(1,vault.count(BREAD));
        assertEquals(0,fuel.count("coal"));
        assertEquals(2,generator.granted);
        assertEquals(25L*MINUTE_WORK,steam.fuel);
        engine.advance(3600);
        assertEquals(25L*MINUTE_WORK,steam.fuel);
        assertTrue(r.merit.built.contains(Merit.Achievement.MOTOR));
        steam.paused=true;
        src.add(WHEAT,3);
        put(SHAFT,1,3);
        put(SHAFT,2,3);
        put(SHAFT,3,3);
        engine.advance(300);
        assertEquals(3,src.count(WHEAT));
    }

    @Test void frozenJobRetainsIdentityAndNoDuplicateAfterHandHarvest() {
        Machine farm=put(FARM,0,0);
        farm(farm);
        put(WATERWHEEL,-1,0);
        engine.advance(299);
        setBlock(farm.local(2,0),"air",0);
        engine.advance(1);
        assertEquals(0,stock(farm.back()).count(WHEAT));
        engine.advance(299);
        assertEquals(3,stock(farm.back()).count(WHEAT));
        assertEquals(1,farm.batches);
    }

    @Test void reserveAndMixedPlanksAndFullBagAreAtomic() {
        vault.add("birch_planks",2);
        vault.add("oak_planks",3);
        vault.add(IRON,3);
        Stock bag=new Stock(1);
        bag.add("stone",64);
        assertThrows(Rule.class,()->Land.build(r,this,bag,FARM));
        assertEquals(5,vault.count(PLANKS));
        bag.take("stone",64);
        Land.build(r,this,bag,FARM);
        assertEquals(1,vault.count(PLANKS));
        assertEquals(1,bag.count(FARM.id()));
        assertEquals(2,vault.count(IRON));
    }

    @Test void immigrationRecruitmentFoodAndSkills() {
        bed(r,0); bed(r,1); bed(r,2); bed(r,3);
        vault.add(BREAD,128);
        Resident first=Population.recruit(r,this,s.now,Role.FARM);
        assertThrows(Rule.class,()->Population.recruit(r,this,s.now,Role.CRAFT));
        for (int i=0;i<40;i++) first.train(Role.FARM);
        assertEquals(95,first.percent(Role.FARM));
        assertEquals(100,first.percent(Role.GATHER));
        first.experience[0]=800;
        assertEquals(90,first.percent(Role.FARM));
        engine.advance(6*HOUR);
        Population.recruit(r,this,s.now,Role.CRAFT);
        r.popularity=75;
        vault.add(CARROT,3);
        engine.advance(18*HOUR);
        assertEquals(3,r.people.size());
        assertEquals(78,r.popularity);
        put(LAB,0,0);
        r.learned.add(D04);
        engine.advance(2*DAY);
        assertEquals(2,r.applicants.size());
        assertThrows(Rule.class,()->Population.accept(r,0,s.now));
        bed(r,5);
        Population.accept(r,1,s.now);
        assertTrue(r.applicants.isEmpty());
    }
}
