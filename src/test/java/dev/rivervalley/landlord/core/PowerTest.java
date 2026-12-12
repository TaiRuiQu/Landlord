package dev.rivervalley.landlord.core;

import java.util.*;
import org.junit.jupiter.api.Test;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Time.*;
import static org.junit.jupiter.api.Assertions.*;

class PowerTest extends Valley {
    @Test void flexibleLoadCanYieldItsSourceWithoutLosingPriority() {
        Machine water=put(WATERWHEEL,0,0);
        Machine flexible=put(OVEN,1,0);
        Machine mill=put(WINDMILL,2,0);
        Machine fixed=put(MINER,-1,0);
        Power power=new Power(r,this,s.now);
        assertTrue(power.supply(flexible,2));
        assertTrue(power.supply(fixed,4));
        power.remaining();
        assertEquals(4,water.granted);
        assertEquals(2,mill.granted);
        assertEquals(2,flexible.granted);
        assertEquals(4,fixed.granted);
    }

    @Test void failedRequestReturnsEveryPointAndDoesNotBurnCoal() {
        Machine steam=put(STEAM,0,0);
        Stock tank=box(steam.back());
        tank.add("coal",1);
        Machine large=put(MINER,-1,0);
        Machine small=put(OVEN,1,0);
        Power power=new Power(r,this,s.now);
        assertFalse(power.supply(large,11));
        assertEquals(NEVER,power.remaining());
        assertEquals(1,tank.count("coal"));
        assertFalse(large.running);
        assertTrue(power.supply(small,2));
        assertEquals(30*MINUTE_WORK,power.remaining());
        assertEquals(0,tank.count("coal"));
        assertEquals(2,steam.granted);
    }

    @Test void parallelConversionLimitAndSharedFuelAreEnforced() {
        Machine a=put(STEAM,-2,-1);
        Machine b=put(r,STEAM,-2,1,2);
        assertEquals(a.back(),b.back());
        Stock fuel=box(a.back());
        fuel.add("charcoal",1);
        Machine g1=put(GENERATOR,-1,-1);
        Machine g2=put(GENERATOR,-1,1);
        for (int z=-1;z<=1;z++) put(CABLE,0,z);
        Machine m1=put(MOTOR,1,-1),m2=put(MOTOR,1,1);
        Machine first=put(MINER,2,-1),second=put(OVEN,2,1);
        Power p=new Power(r,this,s.now);
        assertFalse(p.supply(first,8),"T07 motor maximum is 4");
        r.learned.add(C04);
        p=new Power(r,this,s.now);
        assertTrue(p.supply(first,8));
        assertFalse(p.supply(second,2),"T10 required");
        r.learned.add(T10);
        p=new Power(r,this,s.now);
        assertTrue(p.supply(first,8));
        assertFalse(p.supply(second,2),"one piece of fuel must not start two engines");
        fuel.add("coal",1);
        assertTrue(p.supply(second,2));
        assertEquals(30*MINUTE_WORK,p.remaining());
        assertEquals(8,g1.granted);
        assertEquals(2,g2.granted);
        assertEquals(8,m1.granted);
        assertEquals(2,m2.granted);
        assertEquals(0,fuel.count("coal")+fuel.count("charcoal"));
        assertTrue(r.merit.built.contains(Merit.Achievement.MOTOR));
        p.advance(10*MINUTE_WORK);
        assertEquals(20*MINUTE_WORK,a.fuel);
        assertEquals(20*MINUTE_WORK,b.fuel);
    }

    @Test void shaftRangeAndHeadBonusDoNotStackWithLoan() {
        put(WATERWHEEL,-1,0);
        for (int i=0;i<17;i++) put(SHAFT,i,0);
        Machine consumer=put(OVEN,17,0);
        assertFalse(new Power(r,this,s.now).supply(consumer,2));
        r.learned.add(C01);
        assertTrue(new Power(r,this,s.now).supply(consumer,4));
        assertFalse(new Power(r,this,s.now).supply(consumer,5));
        r.borrowed=C02;
        assertTrue(new Power(r,this,s.now).supply(consumer,5));
        r.learned.add(C02);
        assertFalse(new Power(r,this,s.now).supply(consumer,6));
        drop=1;
        assertFalse(new Power(r,this,s.now).supply(consumer,5));
    }

    @Test void firstWorkingWheelKeepsItsPlace() {
        Machine first=put(WATERWHEEL,0,0);
        Machine second=put(WATERWHEEL,8,0);
        Machine load=put(OVEN,9,0);
        assertFalse(new Power(r,this,s.now).supply(load,2));
        first.paused=true;
        assertTrue(new Power(r,this,++s.now).supply(load,2));
        assertTrue(second.started>0);
        first.paused=false;
        assertTrue(new Power(r,this,++s.now).supply(load,2));
    }
}
