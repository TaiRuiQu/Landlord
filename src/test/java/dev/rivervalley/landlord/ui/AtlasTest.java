package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.AtlasData;
import dev.rivervalley.landlord.core.Pos;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AtlasTest {
    @TempDir Path dir;

    @Test void lineDrawingSeparatesNorthSouthFromUpDownAndElectricalFromMechanical() {
        var origin=new Pos(10,66,10);
        var invisible=new Pos(400,66,500);
        var m=new AtlasLayout();
        m.camera.scale=20;
        m.places=false;
        m.borders=false;
        for (var pos : origin.faces()) for (boolean electric : List.of(false,true)) {
            var link=new AtlasData.Link(origin.x(),origin.z(),AtlasData.Link.direction(origin,pos),electric,false);
            var data=new AtlasData(UUID.randomUUID(),1,1,0,invisible,false,List.of(),List.of(),List.of(),List.of(),List.of(link));
            try (var c=new RasterCanvas(480,320,1)) {
                m.focus(origin,data);
                m.camera.scale=20;
                m.paint(c,(p,v)->{},data,null,0,c.w,c.h,-1,-1);
                int x=m.camera.sx(10.5),y=m.camera.sy(10.5);
                for (Pos adjacent : origin.faces()) if (adjacent.y()==origin.y()) {
                    int pixel=c.colorAt(x+(adjacent.x()-10)*8,y+(adjacent.z()-10)*8);
                    assertEquals(pos.equals(adjacent),pixel==(electric?0xff74dbff:0xfff4c174),pos+" vs "+adjacent);
                }
                assertEquals(pos.y()!=origin.y(),c.colorAt(x,y)==Skin.PAPER);
                m.apply(new AtlasLayout.Action(AtlasLayout.Tool.WORKS,null),data,null);
                assertFalse(m.works);
                m.works=true;
            }
        }
    }

    @Test void worldTilesRoundTripNegativeCoordinatesAndColorRevision() {
        int[] palette=AtlasPalette.make(n->0x999999);
        try (var storage=new TerrainStore(dir,msg->fail(msg))) {
            assertEquals(0,storage.colorAt(-1,-1));
            byte[] colors=new byte[256];
            Arrays.fill(colors,(byte)231);
            for (int x=-33;x<=32;x++) storage.record(x,-1,colors);
            assertEquals(66,storage.revision);
            storage.record(-1,-1,colors);
            assertEquals(66,storage.revision);
            storage.flushOne();
        }
        try (var storage=new TerrainStore(dir,msg->fail(msg))) {
            for (int x : List.of(-513,-512,-1,0,511,512)) assertEquals(231,storage.colorAt(x,-1));
            assertEquals(0,storage.colorAt(-1,0));
            var camera=new AtlasCamera();
            camera.view=new Skin.Rect(17,20,1200,4);
            camera.scale=1;
            int[] pixels=storage.render(camera,palette);
            for (int x=-528;x<528;x++) assertEquals(palette[231],pixels[1200+600+x]);
            assertNotEquals(palette[231],pixels[2400+600]);
        }
        try (var other=new TerrainStore(dir.resolve("other"),msg->fail(msg))) {
            assertEquals(0,other.colorAt(-1,-1));
        }
    }

    @Test void sparseOverviewSurvivesReloadAndExtremeDistances() {
        int[] palette=AtlasPalette.make(n->0x777777);
        try (var storage=new TerrainStore(dir,msg->fail(msg))) {
            byte[] colors=new byte[256];
            Arrays.fill(colors,(byte)49);
            storage.record(-1,-1,colors);
            storage.record(1_800_000,-1,colors);
        }
        var origin=new Pos(0,0,0);
        var far=new Pos(28_800_000,0,-8);
        var data=new AtlasData(UUID.randomUUID(),1,1,0,origin,false,List.of(),List.of(),List.of(),List.of(),List.of());
        var layout=new AtlasLayout();
        layout.camera.view=new Skin.Rect(10,15,320,220);
        layout.fit(data,far);
        var cam=layout.camera;
        assertTrue(cam.view.contains(cam.sx(0),cam.sy(0)));
        assertTrue(cam.view.contains(cam.sx(far.x()),cam.sy(far.z())));
        try (var storage=new TerrainStore(dir,msg->fail(msg))) {
            var pixels=storage.render(cam,palette);
            assertEquals(2,Arrays.stream(pixels).filter(v->v==palette[49]).count());
        }
    }

    @Test void cacheCorruptionIsLocalAndRecoverable() throws IOException {
        Files.writeString(dir.resolve("-1_0.atlas"),"interrupted");
        List<String> warnings=new ArrayList<>();
        try (var storage=new TerrainStore(dir,warnings::add)) {
            assertEquals(0,storage.colorAt(-1,10));
            byte[] patch=new byte[256];
            patch[175]=5;
            storage.record(-1,0,patch);
        }
        assertEquals(1,warnings.size());
        try (var storage=new TerrainStore(dir,msg->fail(msg))) {
            assertEquals(5,storage.colorAt(-1,10));
        }
    }

    @Test void cursorAnchorPanZoomAndWorldLimits() {
        AtlasCamera camera=new AtlasCamera();
        camera.view=new Skin.Rect(6,39,520,248);
        camera.center(new Pos(-45,62,283));
        double before=camera.wx(358);
        Pos block=camera.pick(358,145);
        camera.zoom(358,145,2.5);
        assertEquals(before,camera.wx(358),1e-9);
        assertEquals(block,camera.pick(358,145));
        camera.pan(10,-3);
        assertEquals(block,camera.pick(368,142));
        camera.pan(-1e18,1e18);
        assertEquals(new Pos(29_999_984,0,-29_999_984),camera.pick(526,39));
    }
}
