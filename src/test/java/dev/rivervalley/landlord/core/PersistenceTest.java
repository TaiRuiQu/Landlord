package dev.rivervalley.landlord.core;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Time.*;

class PersistenceTest extends Valley {
    @TempDir Path temp;

    @Test void incompleteCurrentSeasonNeverInventsAReplacementMine() {
        var archive=new Archive(temp);
        s.mines.remove(4);
        archive.save(s);
        assertThrows(IllegalStateException.class,()->archive.load(s.now,s.spawn));
    }

    @Test void neighboringLegacyCapitalsKeepTheirOldBuffersWithoutTakingEachOthersLand() {
        Realm peer=new Realm(UUID.randomUUID(),"西邻",r.monument.add(-80,0,0),s.now);
        s.realms.put(peer.owner,peer);
        r.expanded=true;
        r.learned.add(Tech.T02);
        s.schema=1;
        var store=new Archive(temp);
        store.save(s);
        var loaded=store.load(s.now,s.spawn);
        Land.upgrade(loaded,this);
        assertEquals(2,loaded.schema);
        assertEquals(50,loaded.claims.size());
        assertEquals(50,loaded.reserved.size());
        Realm self=loaded.realm(r.owner);
        assertTrue(self.tightBorder);
        assertTrue(loaded.realm(peer.owner).tightBorder);
        assertEquals(peer.owner,loaded.owner(r.monument.add(-48,0,0)).owner);
        assertThrows(Rule.class,()->Land.expand(loaded,this,self));
        loaded.realms.remove(peer.owner);
        loaded.index();
        Land.expand(loaded,this,self);
        assertFalse(self.tightBorder);
        assertEquals(49,loaded.claims.size());
        assertEquals(0,vault.count(PARTS));
        store.save(loaded);
        assertEquals(49,store.load(s.now,s.spawn).claims.size());
    }

    @Test void legacyBoundaryPostSurvivesAndIsNotSwallowedByExpansion() {
        r.expanded=true;
        r.learned.add(Tech.T02);
        Pos outside=p(48,0);
        r.land.put(outside.chunk(),outside);
        s.schema=1;
        Land.upgrade(s,this);
        assertEquals(26,s.claims.size());
        assertTrue(r.tightBorder);
        assertSame(r,s.owner(outside));
        assertFalse(r.capital(outside.chunk()));
        assertThrows(Rule.class,()->Land.expand(s,this,r));
        r.land.clear();
        s.schema=1;
        Land.upgrade(s,this);
        assertEquals(49,s.claims.size());
        assertFalse(r.tightBorder);
    }

    @Test void onlyOptInPracticeWorldOffersTwoOneTimeClaims() {
        var fresh=new Season(s.now,StarterWorld.SPAWN);
        var plots=StarterWorld.ESTATES.stream().map(p->new Realm(UUID.randomUUID(),"待接手",p,0)).toList();
        assertThrows(Rule.class,()->fresh.openTrial(plots));
        fresh.songfeng=true;
        assertThrows(Rule.class,()->fresh.openTrial(plots.reversed()));
        fresh.openTrial(plots);
        assertTrue(fresh.ranking().isEmpty());
        assertEquals(50,fresh.claims.size());
        var first=UUID.randomUUID();
        var second=UUID.randomUUID();
        fresh.claim(plots.getFirst(),first,"甲");
        assertThrows(Rule.class,()->fresh.claim(plots.getFirst(),second,"乙"));
        assertThrows(Rule.class,()->fresh.claim(plots.getLast(),first,"甲"));
        Archive archive=new Archive(temp);
        archive.save(fresh);
        var again=archive.load(s.now,fresh.spawn);
        again.songfeng=true;
        assertEquals(first,again.owner(StarterWorld.ESTATES.getFirst()).owner);
        assertTrue(again.practice);
        assertEquals(1,again.unclaimed.size());
        assertEquals(1,again.ranking().size());
        again.now+=DAY;
        again.claim(again.unclaimed.getFirst(),second,"乙");
        assertEquals(s.now+2L*DAY,again.realm(second).nextDay);
        assertTrue(again.unclaimed.isEmpty());
        assertEquals(2,again.ranking().size());
        assertThrows(Rule.class,()->again.openTrial(plots));
    }

    @Test void roundTripPreservesClocksIdentitiesAndLazyIndexes() {
        line();
        vault.add(BREAD,128);
        engine.advance(300);
        Resident worker=r.worker(r.find(FARM).id);
        UUID unique=worker.id;
        r.learned.add(Tech.T02);
        vault.add(SUPPLY,6);
        vault.add(PARTS,6);
        Land.expand(s,this,r);
        Machine post=put(MARKER,64,0);
        r.suspended.put(post.pos.chunk(),s.now+DAY);
        s.mine(1).lease(r,s.now);
        Archive archive=new Archive(temp);
        archive.save(s);
        Season loaded=archive.load(s.now+3600,s.spawn);
        Realm country=loaded.realm(r.owner);
        assertSame(country,loaded.owner(post.pos));
        assertEquals(9,loaded.fields.size());
        assertEquals(3,country.find(FARM).growth.size());
        assertSame(country.person(unique),country.worker(country.find(FARM).id));
        assertFalse(country.online);
        assertTrue(country.has(Tech.C02));
        assertEquals(300L*3,country.work);
        int wheat=stock(p(0,1)).count(WHEAT);
        Engine next=new Engine(loaded,this);
        next.recover();
        next.advance(0);
        assertEquals(wheat,stock(p(0,1)).count(WHEAT));
        next.advance(900);
        assertEquals(2,country.find(FARM).batches);
        assertEquals(300L*6,country.work);
        assertEquals(s.now+DAY,country.suspended.get(post.pos.chunk()));
        archive.save(loaded);
        assertTrue(Files.exists(temp.resolve("season.previous.json")));
    }

    @Test void roundTripWarRecoveryAndDeferredDeliveryAreIdempotent() {
        Realm peer=realm("邻国",256);
        put(CAMP,1,1); put(peer,CAMP,255,1,0);
        for (Realm t:List.of(r,peer)) {
            t.vault(this).add(SUPPLY,10);
            t.troops.add(Unit.ZOMBIE);
            t.squad(Unit.ZOMBIE,true);
        }
        War war=War.mine(s,this,r,1);
        War.mine(s,this,peer,1);
        for (Realm t:List.of(r,peer)) {
            war.deploy(s,this,t);
            war.deposit(s,this,t,SUPPLY);
        }
        engine.advance(15*MINUTE);
        s.battleSaves.put(peer.owner,"fake-tag");
        Archive archive=new Archive(temp);
        archive.save(s);
        Season loaded=archive.load(s.now,s.spawn);
        Engine recovered=new Engine(loaded,this);
        recovered.recover();
        assertTrue(loaded.wars.isEmpty());
        assertEquals(2,loaded.realm(r.owner).mail.get(SUPPLY));
        assertEquals(1,loaded.realm(r.owner).troops.size());
        assertEquals("fake-tag",loaded.battleSaves.get(peer.owner));
        archive.save(loaded);
        Season again=archive.load(s.now,s.spawn);
        new Engine(again,this).recover();
        assertEquals(2,again.realm(peer.owner).mail.get(SUPPLY));
        assertEquals(1,left);
    }

    @Test void newMapImportsOnlyImmediatePreviousStanding() throws Exception {
        Realm peer=realm("对手",256);
        r.learned.add(Tech.T01);
        engine.close();
        Archive archive=new Archive(temp);
        archive.save(s);
        Path fresh=Files.createDirectory(temp.resolve("new"));
        Files.copy(temp.resolve("standings.json"),fresh.resolve("previous-standings.json"));
        Files.writeString(fresh.resolve("featured.json"),"[\"A01\",\"B01\",\"C01\"]");
        Season next=new Archive(fresh).load(s.end+1,s.spawn);
        assertEquals(2,next.number);
        assertTrue(next.realms.isEmpty());
        assertTrue(next.nether.isEmpty());
        next.nether.addAll(List.of(r.owner,peer.owner));
        Realm winner=Land.found(next,this,r.owner,"Reborn",p(0,0));
        assertEquals(2,winner.giftCount);
        assertFalse(winner.knows(Tech.T01));
        next.choose(winner,Tech.A01);
        next.choose(winner,Tech.B01);
        assertThrows(Rule.class,()->next.choose(winner,Tech.C01));
        assertEquals(0,winner.score());
        assertNotEquals(s.worldId,next.worldId);
    }

    @Test void badSaveNeverSilentlyResets() throws Exception {
        Files.writeString(temp.resolve("season.json"),"{}");
        assertThrows(IllegalStateException.class,()->new Archive(temp).load(s.now,s.spawn));
        assertEquals("{}",Files.readString(temp.resolve("season.json")));
    }

    @Test void handoffIncludesStandingsAndPicksButNoWorldOrOlderPrivileges() throws Exception {
        var b=realm("乙",160);
        var c=realm("丙",320);
        var d=realm("丁",480);
        r.learned.addAll(List.of(Tech.T01,Tech.T02));
        b.learned.add(Tech.T01);
        c.learned.add(Tech.T01);
        var archive=new Archive(temp);
        var picks=List.of(Tech.A01,Tech.B01,Tech.C01);
        assertThrows(Rule.class,()->archive.handoff(s,picks));
        engine.advance(94L*DAY);
        assertEquals(s.day(),(s.end-s.start)/DAY);
        assertThrows(Rule.class,()->archive.handoff(s,List.of(Tech.A01,Tech.B01,Tech.A01)));
        archive.save(s);
        byte[] saved=Files.readAllBytes(temp.resolve("season.json"));
        var zip=archive.handoff(s,picks);
        assertArrayEquals(saved,Files.readAllBytes(temp.resolve("season.json")));
        Path fresh=Files.createDirectories(temp.resolve("new/data/landlord"));
        try (var file=new java.util.zip.ZipFile(zip.toFile())) {
            assertEquals(2,file.size());
            for (String name : List.of("previous-standings.json","featured.json")) {
                try (var in=file.getInputStream(file.getEntry("data/landlord/"+name))) {
                    Files.copy(in,fresh.resolve(name));
                }
            }
        }
        var next=new Archive(fresh).load(s.end+1,s.spawn);
        assertEquals(2,next.number);
        assertEquals(s.ranking(),next.previousStandings);
        assertEquals(List.of(1,2,2,4),next.previousStandings.stream().map(Season.Standing::rank).toList());
        assertEquals(Map.of(r.owner,2,b.owner,1,c.owner,1,d.owner,0),next.eligibility);
        assertEquals(picks,next.featured);
        assertTrue(next.claims.isEmpty());
        assertTrue(next.realms.isEmpty());
        assertTrue(next.nether.isEmpty());
        next.nether.add(d.owner);
        var only=Land.found(next,this,d.owner,"丁",p(0,0));
        assertEquals(0,only.giftCount);
        new Engine(next,this).close();
        var third=new Archive(temp.resolve("third"));
        try (var file=new java.util.zip.ZipFile(third.handoff(next,picks).toFile());
                var in=file.getInputStream(file.getEntry("data/landlord/previous-standings.json"))) {
            var summary=Archive.JSON.fromJson(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8),Archive.Summary.class);
            assertEquals(2,summary.season());
            assertEquals(1,summary.standings().size());
            assertEquals(d.owner,summary.standings().getFirst().id());
            assertEquals(2,summary.standings().getFirst().choices());
        }
    }
}
