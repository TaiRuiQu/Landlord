package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.AtlasData;
import dev.rivervalley.landlord.ContestData;
import dev.rivervalley.landlord.Page;
import dev.rivervalley.landlord.client.Pointer;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.MouseButtonEvent;
import dev.rivervalley.landlord.core.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PreviewTest {
    private static final Pos PLAYER=new Pos(-96,69,61);
    private static MouseButtonEvent mouse(double x,double y,int button) {
        return new MouseButtonEvent(x,y,new MouseButtonInfo(button,0));
    }

    @Test void physicalButtonsIn263DragMarkersPinOnRightAndCloseBothScreens() throws IOException {
        assertTrue(Pointer.primary(mouse(1,1,1)));
        assertTrue(Pointer.secondary(mouse(1,1,3)));
        assertFalse(Pointer.secondary(mouse(1,1,1)));
        assertFalse(Pointer.primary(mouse(1,1,2)));
        for (int width : new int[]{320,428,580}) try (var c=new RasterCanvas(width,260,1)) {
            var data=demo();
            var m=new AtlasLayout();
            var pointer=new Pointer.MapDrag();
            m.paint(c,(canvas,cam)->{},data,PLAYER,0,width,c.h,-1,-1);
            var pin=m.hits.stream().filter(h->h.action().tool()==AtlasLayout.Tool.PIN && h.action().pos()!=null &&
                    h.box().w()>3 && h.box().h()>3 && h.action().equals(m.hit(h.box().x()+2,h.box().y()+2))).findFirst().orElseThrow();
            double x=pin.box().x()+2,y=pin.box().y()+2;
            assertEquals(pin.action(),pointer.press(m,mouse(x,y,3)));
            assertFalse(pointer.held());
            var previous=new Pos(314,0,120);
            m.pin=previous;
            double cx=m.camera.x,cz=m.camera.z;
            assertNull(pointer.press(m,mouse(x,y,1)));
            assertTrue(pointer.move(m,mouse(x+8,y+3,1)));
            assertTrue(pointer.release(m,mouse(x+18,y+4,1)));
            assertEquals(cx-18/m.camera.scale,m.camera.x,0.00001);
            assertEquals(cz-4/m.camera.scale,m.camera.z,0.00001);
            assertEquals(previous,m.pin);
            assertFalse(pointer.held());
            double blankY=m.camera.view.y()+m.camera.view.h()/2;
            int blankX=m.camera.view.x()+8;
            while (m.hit(blankX,blankY)!=null) blankX++;
            assertTrue(m.camera.view.contains(blankX,blankY));
            assertNull(pointer.press(m,mouse(blankX,blankY,1)));
            assertTrue(pointer.release(m,mouse(blankX,blankY,1)));
            assertEquals(previous,m.pin);
            assertEquals(new AtlasLayout.Action(AtlasLayout.Tool.PIN,m.camera.pick(blankX,blankY)),
                    pointer.press(m,mouse(blankX,blankY,3)));
            var close=m.hits.stream().filter(h->h.action().tool()==AtlasLayout.Tool.CLOSE).findFirst().orElseThrow().box();
            assertEquals(AtlasLayout.Tool.CLOSE,pointer.press(m,mouse(close.x()+9,close.y()+9,1)).tool());
            var ledger=new PanelLayout();
            ledger.paint(c,home(),width,c.h,-1,-1,null);
            close=ledger.hits.stream().filter(h->h.button().action()==PanelLayout.CLOSE).findFirst().orElseThrow().box();
            var click=mouse(close.x()+9,close.y()+9,1);
            assertTrue(Pointer.primary(click));
            assertEquals(PanelLayout.CLOSE,ledger.buttonAt(click.x(),click.y()).action());
        }
    }
    @TempDir Path temp;

    private static Page.Card card(String icon,String title,String body,int progress,String badge,String... captions) {
        AtomicInteger n=new AtomicInteger(40);
        return new Page.Card(icon,title,body,progress,badge,
                Arrays.stream(captions).map(t->new Page.Button(n.getAndIncrement(),t,"","","")).toList());
    }

    private static Page home() {
        Page page=new Page();
        page.title="领地总览";
        page.strap="Aster  ·  国都 5×5  ·  领土 3/4";
        page.nation="松涛郡";
        page.time="S1  /  第 27 天";
        page.route="home";
        for (String name : List.of("国情","地图","居民","建造","工坊","研究","贸易","集结","争夺","排名","指南"))
            page.tabs.add(new Page.Tab("",name,name.equals("地图")?-4:page.tabs.size()));
        page.cards.add(card(Kind.MARKER.id(),"争夺动态","青溪矿 · 12 分 18 秒后开战",-1,"","查看战况"));
        page.cards.add(card(Kind.MONUMENT.id(),page.nation,"供粮充足  +2    加餐  +1\n居民 8 / 12    床位 10    已指派 7",
                82,"民望 82","居民名册","管理疆域","改国名"));
        page.cards.add(card("chest","国仓   -156 70 83","面包 68   保留 16    木板 48   铁锭 24\n补给箱 6    构件箱 2    胡萝卜 18",
                -1,"","建造设备","口粮保留"));
        page.cards.add(card(Kind.WATERWHEEL.id(),"工坊   6 / 7 运转","研究 远距输电 · 7.50 / 16 点",
                46,"","检查工坊","安排研究"));
        page.cards.add(card("gold_ingot","本季成绩   38 分","国碑 -152 69 88    赛季剩余 64 天",
                38,"","排名","国史","盟约"));
        return page;
    }

    @Test void ledgerSizesModalAndScrolling() throws IOException {
        var layout=new PanelLayout();
        for (int[] size : new int[][]{{568,370},{320,240},{428,280}}) {
            var page=home();
            try (RasterCanvas c=new RasterCanvas(size[0],size[1],3)) {
                layout.scroll=0;
                layout.paint(c,page,c.w,c.h,-1,-1,null);
                c.export("ledger-"+c.w);
                assertEquals(1,layout.hits.stream().filter(h->h.button().action()==-4).count());
                for (var hit : layout.hits) {
                    var box=hit.box();
                    assertSame(hit.button(),layout.buttonAt(box.x()+box.w()/2,box.y()+box.h()/2));
                    assertTrue(box.x()>=0 && box.y()>=0 && box.x()+box.w()<=c.w && box.y()+box.h()<=c.h);
                }
                page.cards.addAll(Collections.nCopies(16,page.cards.getLast()));
                layout.scroll=20000;
                layout.paint(c,page,c.w,c.h,-1,-1,null);
                assertNotNull(layout.thumb);
                assertTrue(layout.maxScroll>300);
                assertEquals(layout.maxScroll,layout.scroll);
                assertTrue(layout.hits.stream().anyMatch(h->h.button().text().equals("国史")));
                for (var h : layout.hits) if (h.button().action()>=40)
                    assertEquals(h.box(),h.box().intersect(layout.body));
                var prompt=new Page.Button(10,"改国名","为国家命名，最多 16 个字",page.nation,"");
                layout.scroll=0;
                layout.paint(c,home(),c.w,c.h,-1,-1,prompt);
                assertNotNull(layout.input);
                assertEquals(2,layout.hits.size());
                assertTrue(layout.hits.stream().allMatch(h->Set.of(PanelLayout.ACCEPT,PanelLayout.CANCEL).contains(h.button().action())));
                c.text(prompt.initial(),layout.input.x()+5,layout.input.y()+5,Skin.PAPER);
                if (c.w==428) c.export("dialog");
            }
        }
    }

    private static Pos p(int x,int z) { return new Pos(x,64,z); }

    @Test void diagramsFitEveryViewportAndMatchPlacement() throws IOException {
        for (var plan : Blueprint.values()) {
            assertTrue(plan.rows.stream().allMatch(row->row.length()==plan.rows.getFirst().length()));
            for (var size : List.of(new int[]{568,370},new int[]{320,240})) {
                var page=home();
                page.route="plan "+plan.name();
                page.selected=10;
                page.title="拼装图册";
                page.strap="俯视 · 一格一个方块 · 设备正面朝放置者";
                page.back=151;
                page.cards.clear();
                page.cards.add(new Page.Card(plan.icon.id(),plan.title,plan.hint(),-1,"悬停查看",
                        plan==Blueprint.MONUMENT ? List.of() : List.of(new Page.Button(201,"建造详情","","","")),plan));
                page.cards.add(card("book","其他图解","",-1,"",Arrays.stream(Blueprint.values()).skip(1)
                        .filter(other->other!=plan).map(other->other.title).toArray(String[]::new)));
                var layout=new PanelLayout();
                try (var c=new RasterCanvas(size[0],size[1],3)) {
                    layout.paint(c,page,c.w,c.h,-1,-1,null);
                    if (size[0]>400 && (plan==Blueprint.FARM || plan==Blueprint.MONUMENT || plan==Blueprint.ELECTRIC))
                        c.export("handbook-"+plan.name().toLowerCase(Locale.ROOT));
                    layout.scroll=layout.maxScroll;
                    layout.paint(c,page,c.w,c.h,-1,-1,null);
                    assertTrue(layout.hits.stream().anyMatch(hit->hit.button().action()>=40));
                }
            }
        }
        var farm=new Machine(1,Kind.FARM,new Pos(2,0,4),0);
        for (Pos p : farm.area()) assertEquals('w',Blueprint.FARM.rows.get(p.z()).charAt(p.x()));
        assertEquals('H',Blueprint.FARM.rows.get(farm.front().z()).charAt(farm.front().x()));
        assertEquals('c',Blueprint.FARM.rows.get(farm.back().z()).charAt(farm.back().x()));
        var yard=new Machine(2,Kind.FORESTER,new Pos(2,0,6),0);
        for (Pos p : yard.area()) assertEquals('t',Blueprint.FOREST.rows.get(p.z()).charAt(p.x()));
    }

    @Test void starterSurveyExplorationOverridesChart() throws IOException {
        Relief relief=Relief.load();
        var spawn=StarterWorld.SPAWN;
        var season=new Season(1_800_000_000L,spawn);
        StarterWorld.landmarks(season);
        for (var extra:Archive.read(java.nio.file.Path.of("docs/preview",StarterWorld.SURVEY),MineSites.Location[].class)) {
            extra.apply(season.mine(extra.id()));
            season.mine(extra.id()).placed=true;
        }
        assertTrue(StarterWorld.matches(season,StarterWorld.SEED));
        assertFalse(StarterWorld.matches(season,42));
        season.songfeng=true;
        var data=AtlasData.forPlayer(season,UUID.randomUUID());
        assertEquals(0,relief.at(Relief.WEST-6,0,0.5));
        assertTrue(StarterWorld.landmark(spawn));
        for (var site : data.mines()) {
            assertTrue(season.inPublic(site.at().chunk().offset(1,-1)));
            assertNotEquals(0,relief.at(site.at().x(),site.at().z(),1));
        }
        var palette=AtlasPalette.make(id -> 0x666566);
        try (var store=new TerrainStore(temp,warning->fail(warning))) {
            for (int[] size : new int[][]{{580,370},{320,240},{854,480}}) {
                var map=new AtlasLayout();
                try (var c=new RasterCanvas(size[0],size[1],3)) {
                    map.paint(c,(painter,view)->c.drawTerrain(view,store.render(view,palette,relief)),
                            data,spawn,0,c.w,c.h,-1,-1);
                    for (var site : data.mines())
                        assertTrue(map.camera.view.contains(map.camera.sx(site.at().x()),map.camera.sy(site.at().z())));
                    c.export("songfeng-atlas-"+c.w);
                    var toggle=map.hits.stream().filter(h->h.action().tool()==AtlasLayout.Tool.CHART).findFirst().orElseThrow();
                    map.apply(toggle.action(),data,spawn);
                    assertFalse(map.chart);
                }
            }
            var camera=new AtlasCamera();
            camera.center(spawn);
            camera.scale=1;
            assertEquals(relief.at(spawn.x(),spawn.z(),1),store.render(camera,palette,relief)[0]);
            assertNotEquals(store.render(camera,palette)[0],store.render(camera,palette,relief)[0]);
            byte[] tile=new byte[256];
            Arrays.fill(tile,(byte)49);
            store.record(spawn.chunk().x(),spawn.chunk().z(),tile);
            assertEquals(palette[49],store.render(camera,palette,relief)[0]);
            assertEquals(palette[49],store.render(camera,palette)[0]);
        }
    }

    @Test void researchChartOffersEveryNodeAndTracesPrerequisites() throws IOException {
        var page=home();
        page.cards.clear();
        page.title="科技树";
        page.route="research";
        page.strap="今日 6.25 / 10 点   ·   自研 9 / 36";
        page.selected=5;
        page.back=38;
        Set<Tech> known=Set.of(Tech.T01,Tech.T02,Tech.T03,Tech.T04,Tech.T05,Tech.T06,Tech.A01,Tech.C01,Tech.F01);
        var queued=List.of(Tech.T07,Tech.T08,Tech.A02,Tech.E01);
        var levels=Arrays.stream(Tech.values()).map(t->new Page.Node(t,t.ordinal()+100,known.contains(t)?100:t==Tech.T07?52:0,
                queued.indexOf(t)+1,known.contains(t),false,t==Tech.C02,t==Tech.T07)).toList();
        page.tree=new Page.Tree(levels,card("book","","",0,"","队列 4","研究桌","暂停").buttons(),"T07 电力传输  43.75 / 84");
        for (int[] size : new int[][]{{568,370},{428,280},{320,240}}) {
            var panel=new PanelLayout();
            Set<Integer> seen=new HashSet<>();
            try (RasterCanvas c=new RasterCanvas(size[0],size[1],3)) {
                panel.paint(c,page,c.w,c.h,-1,-1,null);
                for (int i=0;i<=panel.maxScroll+20;i+=20) {
                    panel.scroll=i;
                    c.clear();
                    panel.paint(c,page,c.w,c.h,-1,-1,null);
                    if (i==0) c.export("research-"+size[0]);
                    for (var h : panel.hits) if (h.button().action()>=100) {
                        seen.add(h.button().action());
                        var b=h.box();
                        assertEquals(b,b.intersect(panel.body));
                        assertEquals(h.button(),panel.buttonAt(b.x()+b.w()/2,b.y()+b.h()/2));
                    }
                }
                assertEquals(36,seen.size());
                if (size[0]==568) {
                    var target=panel.hits.stream().filter(h->h.button().action()==100+Tech.A04.ordinal()).findFirst().orElseThrow().box();
                    c.clear();
                    panel.paint(c,page,c.w,c.h,target.x()+5,target.y()+5,null);
                    c.export("research-path");
                }
            }
        }
    }

    @Test void contestHudAndDirections() throws IOException {
        var data=new ContestData(1,"青溪矿",p(25,25),"松涛郡","长风城",true,420,269,26,3,"驻守",440,0,0,1);
        try (var canvas=new RasterCanvas(320,56,4)) {
            ContestLayout.paint(canvas,data,canvas.w,21,64,25,0,"G");
            canvas.export("contest");
        }
        assertEquals("↑",ContestLayout.bearing(0,4,0));
        assertEquals("→",ContestLayout.bearing(-4,0,0));
        assertEquals("↓",ContestLayout.bearing(4,0,90));
    }

    @Test void tacticsWheelHasADeadZoneAndSeparateConfirmation() throws IOException {
        var data=new ContestData(1,"青溪矿",p(25,25),"松涛郡","长风城",true,420,269,26,3,"驻守",440,0,0,1);
        for (int[] size : new int[][]{{320,240},{480,300},{850,466}}) {
            var layout=new TacticsLayout();
            int w=size[0],h=size[1];
            try (var canvas=new RasterCanvas(w,h,3)) {
                ContestLayout.paint(canvas,data,w,21,64,25,0,"G");
                layout.paint(canvas,data,w,h,w/2+82,h/2,"G","25 64 25");
                assertEquals(4,layout.boxes.size());
                assertNull(layout.pick(w/2,h/2));
                for (var entry : layout.boxes.entrySet()) {
                    var r=entry.getValue();
                    assertTrue(r.x()>0 && r.x()+r.w()<w && r.y()>=50 && r.y()+r.h()<h-30);
                    assertEquals(entry.getKey(),layout.pick(r.x()+3,r.y()+7));
                }
                assertEquals(War.Command.RALLY,layout.pick(w/2+82,h/2));
                if (w==480) canvas.export("tactics");
                layout.confirming=true;
                canvas.clear();
                ContestLayout.paint(canvas,data,w,21,64,25,0,"G");
                layout.paint(canvas,data,w,h,w/2+51,h/2+20,"G","25 64 25");
                assertNull(layout.pick(w/2+82,h/2));
                assertNotNull(layout.accept);
                assertFalse(layout.accept.contains(layout.cancel.x(),layout.cancel.y()));
                if (w==320) canvas.export("tactics-confirm");
            }
        }
    }

    private static AtlasData demo() {
        return new AtlasData(new UUID(1,1),1,27,0,p(96,125),false,
                List.of(new AtlasData.Country("松涛郡","Aster",p(-152,88),true,2,
                                List.of(p(-104,88),p(-104,104),p(-104,120)),List.of()),
                        new AtlasData.Country("归云港","Wren",p(161,-113),false,1,List.of(),List.of()),
                        new AtlasData.Country("长风城","Rowan",p(-220,-137),true,0,List.of(),List.of())),
                List.of(new AtlasData.Site("青溪矿",p(250,43),"","改良水轮",0,0),
                        new AtlasData.Site("驿道矿",p(-34,-113),"长风城","定期交货",3600,0),
                        new AtlasData.Site("山城矿",p(-341,20),"","招募告示",0,0)),
                List.of(),List.of(),List.of());
    }

    // An invented landscape for an off-screen layout check. The mod itself samples loaded chunks.
    private static int color(int x,int z) {
        double river=x-31*Math.cos(z/36.)-Math.sin(z/14.0)*11-14;
        double shore=Math.min(Math.abs(river)-15-Math.sin(z/12.)*4,
                x>0?Math.abs(z-57+24*Math.sin(x/31.0)+8*Math.sin(x/11.0))-9:1000);
        double hill=0.7*Math.sin(x/47.+z/31.)+Math.cos(z/40.)-0.82*Math.cos(x/62.0)
                +0.2*Math.sin(z/9.+Math.sin(x/11.))+0.2*Math.sin((z-x)/13.);
        int noise=(x*61571^z*32443)*124963;
        double thicket=hill+0.7*Math.sin(x/21.-Math.cos(z/20.))+0.4*Math.sin(z/11.);
        int shade=(noise&31)<4?(noise&1)*2:1;
        if (shore<0) return 12*4+(shore<-15?3:shore<-7?0:shore<-3?1:2);
        if (shore<3+hill) return 2*4+shade;
        if (hill>1.53) return 11*4+((int)(hill*4)&1)+shade/2;
        if (Math.abs(z-61+30*Math.cos(x/51.))<2.5 || Math.abs(x+170+25*Math.sin(z/53.))<2.5) return 10*4+1;
        if (thicket<-0.55+(noise>>>28)*0.023) return 7*4+((noise>>>5)&3);
        if (x>-185 && x<-96 && z>63 && z<123 && (x&15)>1 && (z&15)>1) return 2*4+((z>>1)&1);
        return 1*4+(hill>1?2:hill<-0.3?0:shade);
    }

    @Test void atlasControlsAndLayout() throws IOException {
        try (var store=new TerrainStore(temp,warning->fail(warning))) {
            for (int z=-19;z<=19;z++) for (int x=-30;x<=30;x++) {
                byte[] tile=new byte[256];
                for (int i=0;i<256;i++) tile[i]=(byte)color(x*16+(i&15),z*16+(i>>4));
                store.record(x,z,tile);
            }
            int[] palette=AtlasPalette.make(id->0x888888);
            var data=demo();
            AtlasLayout.Terrain terrain=(c,view)->((RasterCanvas)c).drawTerrain(view,store.render(view,palette));
            for (int[] size : new int[][]{{580,370},{320,240}}) {
                var map=new AtlasLayout();
                try (RasterCanvas c=new RasterCanvas(size[0],size[1],3)) {
                    map.paint(c,terrain,data,PLAYER,-125,c.w,c.h,-1,-1);
                    assertEquals(PLAYER.x()+0.5,map.camera.x);
                    var dest=p(77,-50);
                    map.apply(new AtlasLayout.Action(AtlasLayout.Tool.PIN,dest),data,PLAYER);
                    map.camera.center(p(-25,0));
                    map.camera.scale=c.w>400?0.54:0.36;
                    c.clear();
                    map.paint(c,terrain,data,PLAYER,-125,c.w,c.h,-1,-1);
                    assertEquals(dest,map.pin);
                    assertEquals(AtlasLayout.Tool.PIN,map.hit(map.camera.sx(dest.x()),map.camera.sy(dest.z())).tool());
                    c.export("atlas-"+c.w);
                    map.apply(new AtlasLayout.Action(AtlasLayout.Tool.PLACES,null),data,PLAYER);
                    map.paint(c,terrain,data,PLAYER,-125,c.w,c.h,-1,-1);
                    assertNull(map.sidebar);
                    map.apply(new AtlasLayout.Action(AtlasLayout.Tool.FIT,null),data,PLAYER);
                    for (var mine : data.mines())
                        assertTrue(map.camera.view.contains(map.camera.sx(mine.at().x()),map.camera.sy(mine.at().z())));
                }
            }
        }
    }
}
