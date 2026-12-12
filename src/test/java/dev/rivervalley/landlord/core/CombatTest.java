package dev.rivervalley.landlord.core;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Unit.*;
import static dev.rivervalley.landlord.core.War.*;

class CombatTest extends Valley {
    final Realm peer=realm("山城",256);
    War war;
    Point center;
    int climb;
    boolean sight=true;
    List<String> effects=new ArrayList<>();

    void stage(Unit... units) {
        put(CAMP,0,0);
        put(peer,CAMP,256,0,0);
        for (Realm nation : List.of(r,peer)) {
            stock(nation.warehouse).add(SUPPLY,8);
            stock(nation.warehouse).add(PARTS,4);
        }
        war=War.mine(s,this,r,1);
        War.mine(s,this,peer,1);
        for (Unit u : units) {
            r.troops.add(u);
            r.squad(u,true);
        }
        war.deploy(s,this,r);
        engine.advance(15*MINUTE);
        center=Point.at(war.center);
    }
    Point at(double x) { return new Point(center.x()+x,center.y(),center.z()); }
    void move(double x,double enemy) { players.put(r.owner,at(x)); players.put(peer.owner,at(enemy)); }
    Fighter soldier(int i,double x) {
        Fighter f=war.a.units.get(i);
        f.pos=at(x);
        return f;
    }
    @Override public Point step(Point a,Point b,int climb) { this.climb=climb;return b; }
    @Override public boolean visible(Point from,Point to) { return sight; }
    @Override public void signal(Point p,String kind) { effects.add(kind); }

    @Test void surrenderTracksLossesAndRecoveryWithoutIssuingRewards() {
        stage(ZOMBIE,ZOMBIE,SKELETON);
        int score=r.score();
        vault.take(SUPPLY,vault.count(SUPPLY));
        soldier(0,0).hp=0;
        soldier(2,0).hp=0;
        war.surrender(s,this,r.owner);
        var report=r.ledger.firstBattle;
        assertEquals(1,report.signUpSupplies);
        assertEquals(2,report.deploymentSupplies);
        assertEquals(Map.of(SUPPLY,2,PARTS,1),report.replacementCost);
        assertEquals(Map.of(ZOMBIE,1,SKELETON,1),report.casualties);
        assertEquals(-1,r.ledger.secondsToSolo);
        assertFalse(r.history.stream().anyMatch(l->l.contains("对方认输")));
        engine.advance(2*HOUR);
        vault.add(SUPPLY,1);
        engine.advance(HOUR);
        assertEquals(2L*HOUR,r.ledger.secondsToSolo);
        assertEquals(-1,r.ledger.secondsToSquad);
        vault.add(SUPPLY,1);
        engine.advance(HOUR);
        assertEquals(3L*HOUR,r.ledger.secondsToSquad);
        assertEquals(2,vault.count(SUPPLY));
        assertEquals(score,r.score());
    }

    @Test void exampleSquadTimeCostCapacityAndDeployment() {
        var camp=put(CAMP,2,2);
        staff(camp);
        put(WATERWHEEL,1,2);
        vault.add(SUPPLY,6);
        vault.add(PARTS,1);
        List<Unit> roster=List.of(ZOMBIE,ZOMBIE,SKELETON);
        for (Unit u : roster) r.train(this,u);
        assertEquals(3,vault.count(SUPPLY));
        assertEquals(0,vault.count(PARTS));
        engine.advance(20*MINUTE-1);
        assertEquals(2,r.troops.size());
        engine.advance(1);
        assertEquals(roster,r.troops);
        for (Unit u : roster) r.squad(u,true);
        war=War.mine(s,this,r,1);
        war.deploy(s,this,r);
        war.deploy(s,this,r);
        assertEquals(0,vault.count(SUPPLY));
        assertEquals(2,war.a.fee);
        assertEquals(4,Unit.sizeOf(war.a.chosen));
        assertThrows(Rule.class,()->r.squad(SKELETON,true));
        r.troops.addAll(Collections.nCopies(8,ZOMBIE));
        vault.add(SUPPLY,3);
        assertThrows(Rule.class,()->r.train(this,ZOMBIE));
        r.learned.add(F04);
        r.train(this,ZOMBIE);
        assertEquals(13,r.reservedTroops());
    }

    @Test void ordinaryAttacksUseLivePositionAndOneSecondCooldownThenRespawn() {
        stage();
        move(0,1);
        sight=false;
        assertFalse(Combat.attack(war,this,r.owner,peer.owner));
        sight=true;
        for (int i=0;i<10;i++) {
            if (i>0) engine.advance(1);
            assertTrue(Combat.attack(war,this,r.owner,peer.owner));
            assertFalse(Combat.attack(war,this,r.owner,peer.owner));
        }
        assertEquals(15,war.b.respawn);
        assertEquals(0,war.b.hp);
        assertEquals(0,war.a.held);
        engine.advance(14);
        assertEquals(1,war.b.respawn);
        assertEquals(14,war.a.held);
        engine.advance(1);
        assertEquals(30,war.b.hp);
        assertEquals(war.b.base,players.get(peer.owner));
        assertEquals(15,war.a.held);
    }

    @Test void captureRadiusIncludesHeightAndUsesTheExactBoundary() {
        stage();
        move(8.01,22);
        engine.advance(1);
        assertEquals(0,war.a.held);
        players.put(r.owner,new Point(center.x(),center.y()-9,center.z()));
        engine.advance(1);
        assertEquals(0,war.a.held);
        move(8,22);
        engine.advance(1);
        assertEquals(1,war.a.held);
        players.put(peer.owner,new Point(center.x(),center.y()+8,center.z()));
        engine.advance(1);
        assertEquals(2,Combat.control(war,war.a));
        assertEquals(1,war.a.held);
    }

    @Test void guardAndRallyAndWithdrawal() {
        stage(ZOMBIE,ZOMBIE);
        move(-13,1);
        soldier(0,0); soldier(1,0);
        Combat.command(war,r.owner,Command.GUARD,center);
        engine.advance(1);
        assertEquals(24,war.b.hp);
        assertEquals(0,war.a.held);
        engine.advance(1);
        assertEquals(24,war.b.hp);
        move(-13,9);
        engine.advance(5);
        assertEquals(5,war.a.held);
        assertThrows(Rule.class,()->Combat.command(war,r.owner,Command.RALLY,at(33)));
        Combat.command(war,r.owner,Command.RALLY,at(11));
        engine.advance(7);
        assertEquals(24,war.b.hp);
        assertTrue(war.a.units.getFirst().pos.distance(at(11))<1);
        assertTrue(war.a.units.getFirst().pos.distance(war.a.units.getLast().pos)>1);
        Combat.command(war,r.owner,Command.RETREAT,null);
        assertTrue(war.a.units.stream().noneMatch(Fighter::live));
        war.surrender(s,this,peer.owner);
        assertEquals(2,r.troops.size());
    }

    @Test void fullCompanyArrivesAtSixDifferentSpots() {
        stage(ZOMBIE,ZOMBIE,ZOMBIE,ZOMBIE,ZOMBIE,ZOMBIE);
        move(-12,20);
        Combat.command(war,r.owner,Command.RALLY,center);
        engine.advance(15);
        assertEquals(6,war.a.units.stream().map(f->f.pos.block()).distinct().count());
        assertTrue(war.a.units.stream().allMatch(f->f.pos.distance(center)<=2.5));
        assertTrue(war.a.held>0);
    }

    @Test void rangedDeadZoneVisibilityAndCooldown() {
        stage(SKELETON);
        move(0,3);
        soldier(0,0);
        engine.advance(1);
        assertEquals(30,war.b.hp);
        move(0,9);
        sight=false;
        engine.advance(1);
        assertEquals(30,war.b.hp);
        sight=true;
        engine.advance(1);
        assertEquals(26,war.b.hp);
        engine.advance(1);
        assertEquals(26,war.b.hp);
        engine.advance(1);
        assertEquals(22,war.b.hp);
    }

    @Test void spiderMovesThreeClimbsThreeAndHitsForTwo() {
        stage(SPIDER);
        move(0,7);
        Fighter unit=soldier(0,0);
        engine.advance(1);
        assertEquals(3,climb);
        assertEquals(3,unit.pos.distance(center),1e-6);
        engine.advance(2);
        assertEquals(28,war.b.hp);
    }

    @Test void witchHealsLowestRatioNotItselfOrLord() {
        stage(WITCH,SKELETON,ZOMBIE);
        move(0,18);
        Fighter healer=soldier(0,0),archer=soldier(1,2),undead=soldier(2,3);
        healer.hp=1; archer.hp=8; undead.hp=10; war.a.hp=2;
        engine.advance(1);
        assertEquals(1,healer.hp);
        assertEquals(8,archer.hp);
        assertEquals(14,undead.hp);
        assertEquals(2,war.a.hp);
        engine.advance(4);
        assertEquals(8,archer.hp);
        engine.advance(1);
        assertEquals(12,archer.hp);
    }

    @Test void fuseAndKnockbackNeverLeaveBattlefield() {
        stage(CREEPER);
        move(29,31);
        Fighter f=soldier(0,29);
        engine.advance(1);
        assertEquals(2,f.fuse);
        assertTrue(effects.contains("warning"));
        engine.advance(1);
        assertTrue(f.live());
        engine.advance(1);
        assertFalse(f.live());
        assertEquals(1,Collections.frequency(effects,"burst"));
        assertTrue(war.b.last.distance(center)<=32);
        assertTrue(war.b.last.distance(center)>31);
        assertEquals(30,war.b.hp);
        war.surrender(s,this,r.owner);
        assertTrue(r.troops.isEmpty());
    }

    @Test void ceaseAndDrawRefundEverythingExceptSpentFees() {
        stage();
        war.cease(s,this,r.owner);
        assertTrue(war.active);
        war.cease(s,this,peer.owner);
        assertFalse(war.active);
        assertTrue(s.wars.isEmpty());
        assertNull(s.mine(1).holder);
        assertEquals(0,r.merit.conquest());
        assertEquals(7,vault.count(SUPPLY));
        assertEquals(s.now+3L*DAY,r.peace.get(peer.owner));
        assertEquals(s.now+DAY,r.truceUntil);
    }

    @Test void noPresenceForTwentyMinutesIsADraw() {
        stage();
        engine.advance(1200);
        assertFalse(war.active);
        assertEquals(1200,war.elapsed);
        assertNull(s.mine(1).holder);
        assertEquals(1,left);
        assertEquals(0,r.merit.conquest()+peer.merit.conquest());
    }

    @Test void remoteTerritoryDoesNotLockUnrelatedCountriesOnIntegerOverflow() {
        assertFalse(Season.touches(new Pos.Chunk(1_500_000,-1_500_000),p(0,0),32));
        assertFalse(Season.touches(new Pos.Chunk(4096,0),p(0,0),32));
        assertTrue(Season.touches(new Pos.Chunk(2,0),p(0,0),32));
    }
}
