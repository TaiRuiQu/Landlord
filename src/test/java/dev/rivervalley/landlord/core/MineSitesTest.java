package dev.rivervalley.landlord.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.util.*;
import java.nio.file.Path;

/** Seed, land-use and migration checks independent of a live chunk generator. */
class MineSitesTest extends Valley {
    private static final class Hills implements MineSites.Terrain {
        int calls;
        final int wet;
        Hills(int wet) { this.wet=wet; }
        @Override public int sea() { return 63; }
        @Override public MineSites.Column read(int x,int z) {
            calls++;
            int y=79+(int)Math.round(7*Math.sin(x/80.0)+6*Math.cos(z/71.0));
            return new MineSites.Column(y,x>wet && (x<130 || x>200),z<0?"forest":"plains");
        }
    }
    private static Season start() { return new Season(START,new Pos(33,68,-9)); }
    private static List<Pos> locations(Season s) { return s.mines.values().stream().map(m->m.post).toList(); }

    @Test void geometryFollowsTheSurfaceAndIgnoresRandomWorldUuid() {
        var observed=new HashSet<Pos>();
        for (int i=0;i<32;i++) {
            Season a=start(),b=start();
            var hills=new Hills(-950);
            MineSites.survey(a,i,hills,c->true);
            MineSites.survey(b,i,hills,c->true);
            assertEquals(locations(a),locations(b));
            assertTrue(hills.calls<2*5*104*9);
            for (Mine m : a.mines.values()) {
                assertTrue(m.surveyed && !m.unavailable && !m.developed);
                assertEquals(hills.read(m.post.x(),m.post.z()).y(),m.post.y());
                assertTrue(hills.read(m.post.x(),m.post.z()).dry());
                assertTrue(a.inPublic(m.post.chunk().offset(-1,1)));
                assertFalse(a.inPublic(m.post.chunk().offset(0,2)));
                for (Mine other : a.mines.values()) if (m!=other)
                    assertTrue(other.post.chunk().distance(m.post.chunk())>=14);
            }
            observed.add(a.mine(1).post);
            int before=hills.calls;
            MineSites.survey(a,99,hills,c->true);
            assertEquals(before,hills.calls);
            assertEquals(locations(b),locations(a));
        }
        assertTrue(observed.size()>28);
    }

    @Test void oceanBorderAndOccupiedCapitalInvalidateTheOriginalSite() {
        var open=start();
        MineSites.survey(open,500,new Hills(-900),c->true);
        Pos chosen=open.mine(1).post;
        Season settled=start();
        Realm neighbor=new Realm(UUID.randomUUID(),"先到",chosen,START);
        settled.realms.put(neighbor.owner,neighbor);
        settled.index();
        MineSites.survey(settled,500,new Hills(-900),c->true);
        for (Mine m : settled.mines.values()) {
            assertTrue(m.surveyed);
            assertTrue(m.post.chunk().distance(chosen.chunk())>4);
        }
        var sea=start();
        MineSites.survey(sea,500,new Hills(5000),c->true);
        assertTrue(sea.mines.values().stream().allMatch(m->m.unavailable));
        var restricted=start();
        MineSites.survey(restricted,500,new Hills(-900),c->c.distance(restricted.spawn.chunk())<=15);
        for (Mine mine : restricted.mines.values()) {
            assertTrue(mine.surveyed);
            assertTrue(mine.post.chunk().distance(restricted.spawn.chunk())<=14);
        }
    }

    @Test void upgradesResurveyIdlePostsKeepLeasesAndDeliveriesAndAddTwoNewOnes(@TempDir Path temp) {
        s.schema=1;
        s.mines.remove(4);
        s.mines.remove(5);
        var original=locations(s);
        s.mine(1).placed=true;
        s.mine(2).lease(r,s.now);
        s.mine(3).awaiting.put(r.owner,3);
        var a=new Archive(temp);
        a.save(s);
        var after=a.load(s.now,s.spawn);
        MineSites.survey(after,321,new Hills(-5000),c->true);
        Land.upgrade(after,this);
        assertEquals(5,after.mines.size());
        assertEquals(original.getFirst(),after.mine(1).retired);
        assertNotEquals(original.getFirst(),after.mine(1).post);
        assertEquals(original.subList(1,3),locations(after).subList(1,3));
        assertEquals(r.owner,after.mine(2).holder);
        assertEquals(3,after.mine(3).awaiting.get(r.owner));
        assertEquals(s.mine(2).until,after.mine(2).until);
        a.save(after);
        assertEquals(locations(after),locations(a.load(s.now,s.spawn)));
    }

    @Test void newLoansEndWithoutLeavingActiveMachinesOrStaleGrowth() {
        Machine farm=put(Kind.FARM,0,0);
        Machine wood=put(Kind.FORESTER,12,0);
        s.mine(4).lease(r,s.now);
        assertTrue(r.has(Tech.B02));
        assertFalse(r.knows(Tech.B02));
        wood.saw=true;
        engine.advance(72*Time.HOUR);
        assertFalse(wood.saw);
        s.mine(5).lease(r,s.now);
        assertTrue(r.has(Tech.A02));
        farm.wide=true;
        var edge=farm.local(2,2);
        farm.growth.put(edge,new Machine.Growth("wheat",1234));
        s.index();
        assertSame(farm,s.fields.get(edge));
        engine.advance(72*Time.HOUR);
        assertFalse(farm.wide);
        assertNull(s.fields.get(edge));
        assertFalse(farm.growth.containsKey(edge));
        r.learned.add(Tech.B02);
        s.mine(4).lease(r,s.now);
        wood.saw=true;
        engine.advance(72*Time.HOUR);
        assertTrue(wood.saw);
    }

    @Test void aPendingContestKeepsItsPhysicalPostEvenIfNoLeaseExistsYet() {
        var proposal=new War();
        proposal.mine=1;
        proposal.center=proposal.target=s.mine(1).post;
        s.wars.put(9,proposal);
        s.mine(1).placed=true;
        MineSites.survey(s,1024,new Hills(-5000),c->true);
        assertEquals(proposal.target,s.mine(1).post);
        assertTrue(s.mine(1).anchored);
        assertNull(s.mine(1).retired);
    }

    @Test void noSafeGroundRetainsAnExistingIdleMarkerAndDoesNotExposeDummyCoordinates() {
        var a=start();
        a.mine(2).placed=true;
        var pos=a.mine(2).post;
        MineSites.survey(a,443,new Hills(5000),c->true);
        assertEquals(pos,a.mine(2).post);
        assertTrue(a.mine(2).placed && !a.mine(2).unavailable);
        assertNull(a.mine(2).retired);
        assertEquals(1,dev.rivervalley.landlord.AtlasData.forPlayer(a,UUID.randomUUID()).mines().size());
    }
}
