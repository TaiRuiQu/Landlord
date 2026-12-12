package dev.rivervalley.landlord.ui;

import com.google.gson.reflect.TypeToken;
import dev.rivervalley.landlord.Page;
import dev.rivervalley.landlord.AtlasData;
import dev.rivervalley.landlord.core.Pos;
import dev.rivervalley.landlord.core.Archive;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Validate both the scroll area and the action references actually served to two players. */
public final class TrialLayoutCheck {
    private TrialLayoutCheck() {}
    public static void main(String... args) throws IOException {
        if (args.length!=1 || !args[0].matches("[a-f0-9-]{36}")) throw new IllegalArgumentException("Use -Pworkshop=<UUID>");
        var json=Files.readString(Path.of("build/map-workshop",args[0],"pages.json"));
        var pages=Archive.JSON.fromJson(json,new TypeToken<Map<String,Page>>(){});
        assertTrue(pages.size()>=29);
        int views=0;
        for (var entry : pages.entrySet()) {
            var page=entry.getValue();
            Set<Integer> wanted=new HashSet<>();
            for (var tab : page.tabs) wanted.add(tab.action());
            if (page.back>=0) wanted.add(page.back);
            if (page.tree!=null) {
                page.tree.topics().forEach(n->wanted.add(n.action()));
                page.tree.controls().forEach(n->wanted.add(n.action()));
            }
            page.cards.forEach(c->c.buttons().forEach(b->wanted.add(b.action())));
            for (int[] size : new int[][]{{568,370},{320,240},{360,247},{424,275},{500,310},{864,490}}) {
                var layout=new PanelLayout();
                var missing=new HashSet<>(wanted);
                try (var c=new RasterCanvas(size[0],size[1],size[0]==568?3:2)) {
                    int y=0;
                    do {
                        layout.scroll=y;
                        c.clear();
                        layout.paint(c,page,c.w,c.h,-1,-1,null);
                        if (y==0 && c.w==568) c.export("trial-"+entry.getKey());
                        for (var h : layout.hits) {
                            var box=h.box();
                            assertTrue(box.x()>=0 && box.y()>=0 && box.x()+box.w()<=c.w && box.y()+box.h()<=c.h);
                            if (box.h()<10) continue;
                            assertEquals(h.button(),layout.buttonAt(box.x()+box.w()/2,box.y()+box.h()/2));
                            missing.remove(h.button().action());
                        }
                        views++;
                        if (y==layout.maxScroll) break;
                        y=Math.min(layout.maxScroll,y+Math.max(16,layout.body.h()-26));
                    } while (true);
                    assertTrue(missing.isEmpty(),page.title+" at "+size[0]+" missing actions "+missing);
                }
            }
        }
        System.out.println("Validated "+pages.size()+" captured pages at 6 sizes, "+views+" viewports");
        checkAtlas(Path.of("build/map-workshop",args[0]),pages);
    }

    private static void checkAtlas(Path dir,Map<String,Page> pages) throws IOException {
        AtlasData data=Archive.read(dir.resolve("atlas.json"),AtlasData.class);
        int[] colors=Archive.read(dir.resolve("colors.json"),int[].class);
        Pos home=data.countries().stream().filter(n->n.relation()==2).findFirst().orElseThrow().capital();
        Pos oven=pages.get("oven").cards.stream().flatMap(card->card.buttons().stream())
                .filter(b->b.focus()!=null).findFirst().orElseThrow().focus();
        var map=new AtlasLayout();
        map.pin=data.mines().getFirst().at();
        var chart=Relief.load();
        var player=home.add(0,0,2);
        try (var store=new TerrainStore(dir.resolve("tiles"),warning->fail(warning))) {
            AtlasLayout.Terrain ground=(c,camera)->((RasterCanvas)c).drawTerrain(camera,store.render(camera,colors,chart));
            for (int[] size : new int[][]{{568,370},{320,240}}) {
                try (var c=new RasterCanvas(size[0],size[1],3)) {
                    map.focus(oven,data);
                    map.paint(c,ground,data,player,180,c.w,c.h,-1,-1);
                    assertEquals(oven,map.camera.pick(map.camera.sx(oven.x()+.5),map.camera.sy(oven.z()+.5)).add(0,oven.y(),0));
                    assertEquals(map.pin,data.mines().getFirst().at());
                    for (var site : data.workshops()) {
                        int x=map.camera.sx(site.pos().x()+.5);
                        int y=map.camera.sy(site.pos().z()+.5);
                        if (map.camera.view.contains(x,y) && x>map.camera.view.x()+45 && x<map.sidebar.x()-44) {
                            var action=map.hit(x,y);
                            assertNotNull(action);
                            assertEquals(site.pos(),action.pos(),site.name());
                        }
                    }
                    if (size[0]>400) c.export("trial-atlas");
                    map.focus(home,data);
                    map.camera.scale=3.4;
                    map.offset=0;
                    c.clear();
                    map.paint(c,ground,data,player,180,c.w,c.h,-1,-1);
                    if (size[0]>400) c.export("trial-estate");
                }
            }
        }
    }
}
