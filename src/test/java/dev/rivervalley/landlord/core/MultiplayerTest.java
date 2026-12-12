package dev.rivervalley.landlord.core;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Time.*;

class MultiplayerTest extends Valley {
    final Realm peer=realm("驿道",256);
    final Stock other=stock(peer.warehouse);

    void camps() {
        put(CAMP,0,0);
        put(peer,CAMP,256,0,0);
        for (Stock stock : List.of(vault,other)) {
            stock.add(SUPPLY,20);
            stock.add(PARTS,20);
        }
    }

    War start(boolean stake) {
        camps();
        War war=War.mine(s,this,r,1);
        assertSame(war,War.mine(s,this,peer,1));
        if (stake) for (Realm actor : List.of(r,peer)) {
            war.deposit(s,this,actor,SUPPLY);
            war.deposit(s,this,actor,PARTS);
        }
        engine.advance(15*MINUTE);
        assertTrue(war.active);
        assertEquals(1,entered);
        players.put(r.owner,Point.at(war.center));
        return war;
    }

    @ParameterizedTest @ValueSource(ints={299,300,420,600})
    void compensationBoundariesAndLoan(int control) {
        War war=start(true);
        engine.advance(control);
        if (control<600) war.surrender(s,this,peer.owner);
        assertTrue(s.wars.isEmpty());
        assertEquals(1,left);
        assertEquals(control>=300 ? 1 : 0,r.merit.conquest());
        assertEquals(r.owner,s.mine(1).holder);
        assertTrue(r.has(C02));
        assertFalse(r.knows(C02));
        r.learned.add(T06);
        r.enqueue(C03,false);
        assertNull(r.current());
        if (control>=300 && control<600) {
            Prize prize=s.prizes.getFirst();
            assertTrue(peer.ledger.firstBattle.pending);
            prize.select(s,r.owner,1);
            assertThrows(Rule.class,()->prize.select(s,r.owner,0));
        }
        assertEquals(control,r.ledger.firstBattle.controlSeconds);
        assertFalse(peer.ledger.firstBattle.pending);
        assertEquals(control/300,peer.ledger.firstBattle.compensationPaid.values().stream().mapToInt(x->x).sum());
        assertEquals(2+control/300,r.mail.values().stream().mapToInt(n->n).sum());
        assertEquals(2-control/300,peer.mail.values().stream().mapToInt(n->n).sum());
        engine.advance(72*HOUR);
        assertFalse(r.has(C02));
        assertEquals(6,s.mine(1).collect(r.owner,vault));
        assertThrows(Rule.class,()->s.mine(1).collect(r.owner,vault));
        assertNull(s.mine(1).holder);
    }

    @Test void emptyLeaseAndNoDuplicateEnrollment() {
        camps();
        s.pact(r,peer);
        s.pact(peer,r);
        War.mine(s,this,r,1);
        assertThrows(Rule.class,()->War.mine(s,this,peer,1));
        assertThrows(Rule.class,()->War.mine(s,this,r,2));
        engine.advance(15*MINUTE);
        assertEquals(r.owner,s.mine(1).holder);
        assertThrows(Rule.class,()->War.mine(s,this,r,2));
        assertEquals(0,r.merit.conquest());
        assertEquals(0,entered);
        assertNull(r.ledger.firstBattle);
        assertEquals(19,vault.count(SUPPLY));
        assertEquals(20,other.count(SUPPLY));
    }

    @Test void reconnectFreezesOnceAndForfeit() {
        War war=start(false);
        engine.advance(30);
        engine.presence(peer.owner,false);
        engine.advance(119);
        assertEquals(30,war.a.held);
        assertEquals(30,war.elapsed);
        engine.presence(peer.owner,true);
        engine.advance(3);
        assertEquals(33,war.a.held);
        engine.presence(peer.owner,false);
        assertEquals(1,left);
        assertEquals(r.owner,s.mine(1).holder);
    }

    @Test void activeCrashReturnsStakesPreservesArmyAndStopsScore() {
        War war=start(true);
        r.troops.add(Unit.ZOMBIE);
        War.Fighter lost=new War.Fighter(Unit.ZOMBIE,war.a.last);
        lost.hp=0;
        war.a.units.add(lost);
        engine.advance(340);
        engine.recover();
        engine.recover();
        assertEquals(1,left);
        assertTrue(s.wars.isEmpty());
        assertEquals(1,r.troops.size());
        assertNull(r.ledger.firstBattle);
        assertEquals(0,r.merit.conquest());
        assertEquals(1,r.mail.get(SUPPLY));
        assertNull(s.mine(1).holder);
    }

    @Test void finalMonthRescheduleProtectionAndNoTransfer() {
        camps();
        r.learned.add(T02);
        Land.expand(s,this,r);
        Machine target=put(MARKER,64,0);
        Pos.Chunk c=target.pos.chunk();
        assertThrows(Rule.class,()->War.border(s,this,peer,r,c));
        engine.advance(s.lastMonth-s.now);
        War war=War.border(s,this,peer,r,c);
        assertThrows(Rule.class,()->Land.remove(s,r,target));
        long later=(s.now/HOUR+2)*HOUR;
        war.delay(s,this,r.owner,later);
        assertThrows(Rule.class,()->war.delay(s,this,r.owner,later+HOUR));
        engine.advance(later-s.now);
        players.put(peer.owner,Point.at(war.center));
        engine.advance(300);
        war.surrender(s,this,r.owner);
        assertTrue(r.disabled(target.pos,s.now));
        assertSame(r,s.owner(target.pos));
        assertEquals(2,peer.mail.get(PARTS));
        assertEquals(2,peer.merit.conquest());
        engine.advance(DAY);
        assertFalse(r.disabled(target.pos,s.now));
        assertThrows(Rule.class,()->War.border(s,this,peer,r,c));
        engine.advance(2*DAY);
        assertNotNull(War.border(s,this,peer,r,c));
    }

    @Test void fullReceiverAtomicSwapAutoPausesAndRefunds() {
        Machine station=put(MARKET,0,0);
        Machine foreign=put(peer,MARKET,256,0,0);
        Stock a=box(station.back()), b=box(foreign.back()), left=box(station.front()), right=box(foreign.front());
        a.add(SUPPLY,4); b.add(PARTS,4);
        right.add("stone",27*64);
        r.learned.add(E02);
        s.mine(2).lease(peer,s.now);
        Order o=Order.open(s,r,peer,SUPPLY,1,PARTS,1,7,12,true);
        o.a.confirmed=o.b.confirmed=true;
        engine.advance(1);
        assertEquals(0,left.count(PARTS));
        assertEquals(3,a.count(SUPPLY));
        assertTrue(o.a.sealed && o.b.sealed);
        engine.advance(10);
        assertEquals(3,b.count(PARTS));
        right.take("stone",64);
        engine.advance(1);
        assertEquals(1,left.count(PARTS));
        assertEquals(1,right.count(SUPPLY));
        assertEquals(1,r.merit.commerce());
        engine.advance(3*DAY);
        assertEquals(3,o.delivered);
        assertFalse(o.periodic || o.a.confirmed || o.b.confirmed);
        o.a.confirmed=true;
        o.tick(s,this);
        assertEquals(0,a.count(SUPPLY));
        o.cancel(s,this,"撤销");
        assertEquals(1,a.count(SUPPLY));
        assertEquals(3,right.count(SUPPLY));
        assertTrue(s.orders.isEmpty());
    }

    @Test void score81TiesAndNextSeason() {
        r.merit.built.addAll(List.of(Merit.Achievement.values()));
        r.learned.addAll(Arrays.asList(Tech.values()).subList(0,22));
        for (int i=0;i<16;i++) {
            r.merit.trade(peer.owner,i);
            r.merit.trade(r.owner,i);
        }
        for (int day=0;day<4;day++) r.merit.win(day,false,400);
        for (int day=60;day<67;day++) r.merit.win(day,true,300);
        assertEquals(81,r.score());
        assertEquals(10,r.merit.partners.get(peer.owner));
        assertEquals(2,s.ranking().getFirst().choices());
        realm("第三",512);
        realm("第四",768);
        assertEquals(List.of(1,2,2,2),s.ranking().stream().map(Season.Standing::rank).toList());
        peer.giftCount=1;
        s.featured=List.of(A01,B01,C01);
        s.choose(peer,A01);
        assertTrue(peer.knows(A01));
        assertEquals(0,peer.scienceScore());
        assertThrows(Rule.class,()->s.choose(peer,B01));
    }
}
