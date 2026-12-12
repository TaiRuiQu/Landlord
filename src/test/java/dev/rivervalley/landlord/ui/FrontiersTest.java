package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.AtlasData.Country;
import dev.rivervalley.landlord.Survey;
import dev.rivervalley.landlord.core.Archive;
import dev.rivervalley.landlord.core.Pos;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.rivervalley.landlord.ui.Frontiers.*;

class FrontiersTest {
    private static Country capital(int x,boolean expanded,int relation) {
        return new Country("国"+x,"领主",new Pos(x,64,-8),expanded,relation,List.of(),List.of());
    }

    @Test void surveyMaskUsesEveryBitIncludingTheFarCorner() {
        long mask=0;
        for (int z=-3;z<=3;z++) for (int x=-3;x<=3;x++) {
            long bit=Survey.bit(x,z);
            assertEquals(0,mask&bit);
            mask|=bit;
        }
        assertEquals((1L<<49)-1,mask);
        Survey survey=new Survey(-3,-2,mask,"边界");
        assertEquals(survey,Archive.JSON.fromJson(Archive.JSON.toJson(survey),Survey.class));
    }

    @Test void halfBlockLightsCoverOnlyThePerimeterAndSampleInside() {
        for (boolean expanded:List.of(false,true)) {
            Country c=capital(-111,expanded,2);
            var outline=outline(List.of(c));
            int size=expanded?7:5;
            assertEquals(4*size,outline.size());
            Set<String> points=new HashSet<>();
            for (var e:outline) {
                assertEquals(OWN,e.tint());
                for (int t=0;t<PERIOD;t++) for (int i=e.phase(t);i<32;i+=PERIOD) {
                    assertTrue(points.add(e.lightX(i)+","+e.lightZ(i)));
                    Pos at=new Pos(e.columnX(i),64,e.columnZ(i));
                    Pos outside=new Pos(e.neighborX(i),64,e.neighborZ(i));
                    assertEquals(1,at.flat2(outside));
                    assertEquals(c.radius()+1,outside.chunk().distance(c.capital().chunk()));
                    assertEquals(c.radius(),at.chunk().distance(c.capital().chunk()));
                    assertEquals(0,e.distance2(e.lightX(i),e.lightZ(i)));
                }
            }
            assertEquals(size*4*32,points.size());
        }
    }

    @Test void monumentPreviewSeparatesRealLandFromReservationAndFlagsTheFarCorner() {
        var view=new Survey(-4,6,Survey.bit(3,3)|Survey.bit(0,-2),"");
        var edges=proposal(view);
        assertEquals(48,edges.size());
        assertEquals(19,edges.stream().filter(e->e.tint()==OWN).count());
        assertEquals(26,edges.stream().filter(e->e.tint()==RESERVED).count());
        assertEquals(3,edges.stream().filter(e->e.tint()==PAUSED).count());
        assertEquals(2,edges.stream().filter(e->e.tint()==PAUSED && e.distance2(0,160)==0).count());
    }

    @Test void sharedEdgesHaveOneColorAndExternalPostsRemoveTheInternalEdge() {
        Country neighbor=capital(80,false,0),mine=capital(0,false,2);
        var edges=outline(List.of(neighbor,mine));
        assertEquals(35,edges.size());
        assertEquals(20,edges.stream().filter(e->e.tint()==OWN).count());
        assertEquals(15,edges.stream().filter(e->e.tint()==RIVAL).count());
        Pos post=new Pos(48,64,-1);
        var extended=new Country("盟友","乙",mine.capital(),false,1,List.of(post),List.of(post.chunk()));
        edges=outline(List.of(extended));
        assertEquals(22,edges.size());
        assertEquals(3,edges.stream().filter(e->e.tint()==PAUSED).count());
        assertEquals(19,edges.stream().filter(e->e.tint()==ALLY).count());
        assertTrue(edges.stream().noneMatch(e->e.distance2(48,-8)==0));
    }
}
