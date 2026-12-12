package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.AtlasData;
import dev.rivervalley.landlord.AtlasData.Link;
import dev.rivervalley.landlord.core.*;
import java.util.*;
import static dev.rivervalley.landlord.ui.Skin.*;

/** Cartographic layer shared by the game and the headless layout checks. */
public final class AtlasLayout {
    public enum Tool { CLOSE, LEDGER, CENTER, FIT, IN, OUT, BORDERS, GRID, PLACES, PIN, LOCATE, CHART, WORKS }
    public record Action(Tool tool,Pos pos) {}
    public record Hit(Rect box,Action action) {}
    private record Place(int icon,String name,String detail,Pos pos,int color,String item) {
        Place(int icon,String name,String detail,Pos pos,int color) { this(icon,name,detail,pos,color,null); }
    }
    @FunctionalInterface public interface Terrain { void draw(Canvas c,AtlasCamera camera); }

    public final AtlasCamera camera=new AtlasCamera();
    public final List<Hit> hits=new ArrayList<>();
    public boolean borders=true,grid=false,places=true,chart=true,works=true;
    public int offset,maximum;
    public Pos pin,focus;
    public Rect sidebar;
    private int mx,my;
    private Place hover;
    private boolean initial=true;
    private final List<Rect> labels=new ArrayList<>();
    private static final int GOLD=0xffffc15b, OWN=Frontiers.OWN, ALLY=Frontiers.ALLY, RIVAL=Frontiers.RIVAL;
    private static final int RED=0xffff7361;

    public Action hit(double x,double y) {
        for (Hit h : hits.reversed()) if (h.box.contains(x,y)) return h.action;
        return null;
    }

    /** Camera focus is temporary. Only an explicit marker action replaces the saved waypoint. */
    public void focus(Pos target,AtlasData data) {
        initial=false;
        focus=target;
        camera.center(target);
        boolean local=data.workshops().stream().anyMatch(m->m.pos().equals(target));
        if (local) works=true;
        camera.scale=local?20:2.2;
        int slot=0;
        for (var p : markers(data)) {
            if (p.pos.equals(target)) { offset=Math.max(0,slot*27-54); break; }
            ++slot;
        }
    }

    public void fit(AtlasData data,Pos player) {
        int minX=data.spawn().x(), maxX=minX,minZ=data.spawn().z(),maxZ=minZ;
        for (var mine : data.mines()) {
            minX=Math.min(minX,mine.at().x()); minZ=Math.min(minZ,mine.at().z());
            maxX=Math.max(maxX,mine.at().x()); maxZ=Math.max(maxZ,mine.at().z());
        }
        for (var country : data.countries()) {
            Pos p=country.capital();
            minX=Math.min(minX,p.x()-64);maxX=Math.max(maxX,p.x()+64);
            minZ=Math.min(minZ,p.z()-64);maxZ=Math.max(maxZ,p.z()+64);
            for (Pos land : country.land()) {
                minX=Math.min(minX,land.x()-16);maxX=Math.max(maxX,land.x()+16);
                minZ=Math.min(minZ,land.z()-16);maxZ=Math.max(maxZ,land.z()+16);
            }
        }
        for (var zone : data.zones()) {
            Pos p=zone.center();
            minX=Math.min(minX,p.x()-32);maxX=Math.max(maxX,p.x()+32);
            minZ=Math.min(minZ,p.z()-32);maxZ=Math.max(maxZ,p.z()+32);
        }
        if (pin!=null) {
            minX=Math.min(minX,pin.x());maxX=Math.max(maxX,pin.x());
            minZ=Math.min(minZ,pin.z());maxZ=Math.max(maxZ,pin.z());
        }
        if (player!=null) {
            minX=Math.min(minX,player.x());maxX=Math.max(maxX,player.x());
            minZ=Math.min(minZ,player.z());maxZ=Math.max(maxZ,player.z());
        }
        camera.x=(minX+maxX)*0.5;
        camera.z=(minZ+maxZ)*0.5;
        camera.scale=Math.clamp(Math.min((camera.view.w()-100.0)/Math.max(1,maxX-minX),
                (camera.view.h()-80.0)/Math.max(1,maxZ-minZ)),camera.minimum(),2);
    }

    public void apply(Action action,AtlasData data,Pos player) {
        var view=camera.view;
        if (action.tool==Tool.CENTER || action.tool==Tool.FIT || action.tool==Tool.PIN) focus=null;
        switch (action.tool) {
            case CENTER -> { camera.center(player==null ? data.spawn():player); camera.scale=Math.max(1,camera.scale); }
            case FIT -> fit(data,player);
            case IN,OUT -> camera.zoom(view.x()+view.w()/2.0,view.y()+view.h()/2.0,action.tool==Tool.IN?1:-1);
            case GRID -> grid=!grid;
            case CHART -> chart=!chart;
            case WORKS -> {
                if (camera.scale<2) {
                    data.countries().stream().filter(n->n.relation()==2).findFirst().ifPresent(n->camera.center(n.capital()));
                    camera.scale=3.7;
                    works=true;
                    focus=null;
                } else works=!works;
            }
            case PLACES -> places=!places;
            case BORDERS -> borders=!borders;
            case PIN -> pin=action.pos;
            case LOCATE -> focus(action.pos,data);
            default -> {}
        }
    }

    private void control(Canvas c,int x,int y,int w,String label,Tool tool,boolean active) {
        Rect box=new Rect(x,y,w,16);
        button(c,box,label,box.contains(mx,my),active,false);
        hits.add(new Hit(box,new Action(tool,null)));
    }

    public void paint(Canvas c,Terrain terrain,AtlasData data,Pos player,float yaw,
                      int width,int height,int mouseX,int mouseY) {
        hits.clear(); labels.clear(); hover=null;
        mx=mouseX;my=mouseY;
        int pad=width<400 || height<265 ? 3:9;
        int x=pad+3,y=pad+3,w=width-2*x,h=height-2*y;
        int top=31,foot=20;
        int side=places ? (w<410?88:w<530?107:133) : 0;
        c.rect(0,0,width,height,0x94102025);
        frame(c,pad,pad,width-2*pad,height-2*pad);
        c.rect(x,y,w,top,SEA);
        c.image("crest",x+5,y+2,26,26,32,32);
        c.text("河谷舆图",x+36,y+5,PAPER);
        c.text("S"+data.season()+"  /  第 "+data.day()+" 天",x+36,y+17,BRASS);
        int right=x+w;
        Rect close=new Rect(right-20,y+7,14,14);
        cross(c,close.x(),close.y(),close.contains(mx,my));
        hits.add(new Hit(new Rect(close.x()-2,close.y()-2,18,18),new Action(Tool.CLOSE,null)));
        int bx=right-27;
        for (Tool tool : List.of(Tool.PLACES,Tool.GRID,Tool.BORDERS,Tool.LEDGER)) {
            int size=w<365?34:44;
            bx-=size;
            String label=switch (tool) { case PLACES->"地点";case GRID->"网格";case BORDERS->"国界";default->"国情"; };
            control(c,bx,y+7,size,label,tool,tool==Tool.PLACES?places:tool==Tool.BORDERS?borders:tool==Tool.GRID&&grid);
            bx-=4;
        }
        if (bx-x>205) {
            c.rect(x+103,y+7,1,16,LINE);
            c.text(data.songfeng()?"松风渡   /   北向上":"主世界   /   北向上",x+112,y+11,FAINT);
        }

        c.rect(x,y+top-1,w,1,FRAME);
        Rect view=camera.view=new Rect(x,y+top,w-side,h-top-foot);
        if (initial) {
            if (data.songfeng() && player!=null && player.flat2(data.spawn())<=160*160) fit(data,player);
            else if (player!=null) { camera.center(player); camera.scale=0.85; }
            else fit(data,null);
            initial=false;
        }
        camera.scale=Math.max(camera.scale,camera.minimum());
        c.clip(view.x(),view.y(),view.w(),view.h());
        terrain.draw(c,camera);
        drawGrid(c);
        if (borders) borders(c,data);
        boolean canShow=!data.workshops().isEmpty() || !data.links().isEmpty();
        boolean systems=canShow && works && camera.scale>=2;
        if (systems) infrastructure(c,data);
        List<Place> pins=markers(data);
        for (var zone : data.zones()) {
            ring(c,zone.center(),32,zone.active()?RED:GOLD);
            ring(c,zone.center(),8,PAPER);
        }
        if (pin!=null && player!=null) route(c,player,pin);
        // Draw labels only in free space. Controls, the player and other icons have priority.
        labels.add(new Rect(view.x(),view.y(),42,(data.songfeng()?62:43)+(canShow?19:0)));
        labels.add(new Rect(view.x()+view.w()-24,view.y(),24,43));
        labels.add(new Rect(view.x(),view.y()+view.h()-25,82,25));
        if (view.w()>=235) labels.add(new Rect(view.x()+view.w()-44,view.y()+view.h()-44,44,44));
        if (player!=null) labels.add(new Rect(camera.sx(player.x()+0.5)-8,camera.sy(player.z()+0.5)-8,17,17));
        for (Place place : pins) labels.add(placemark(place));
        for (Place place : pins.reversed()) marker(c,place);
        if (player!=null) player(c,player,yaw);
        if (focus!=null) {
            int fx=camera.sx(focus.x()+0.5),fy=camera.sy(focus.z()+0.5);
            for (int a : new int[]{-1,1}) for (int b : new int[]{-1,1}) {
                c.rect(fx+a*11-(a>0?4:0),fy+b*11,5,1,GOLD);
                c.rect(fx+a*11,fy+b*11-(b>0?4:0),1,5,GOLD);
            }
        }
        c.unclip();

        int cy=view.y()+6,rx=view.x()+view.w()-22;
        control(c,rx,cy,17,"+",Tool.IN,false);
        control(c,rx,cy+19,17,"−",Tool.OUT,false);
        control(c,view.x()+5,cy,35,"定位",Tool.CENTER,true);
        control(c,view.x()+5,cy+19,35,"全览",Tool.FIT,false);
        if (data.songfeng()) control(c,view.x()+5,cy+38,35,"底图",Tool.CHART,chart);
        if (canShow) control(c,view.x()+5,cy+(data.songfeng()?57:38),35,"工坊",Tool.WORKS,systems);
        if (view.w()>=235) c.image("compass",view.x()+view.w()-41,view.y()+view.h()-42,36,36,40,40);
        drawScale(c,view);
        sidebar=places?new Rect(right-side,view.y(),side,view.h()):null;
        if (places) sidebar(c,pins,player);
        int fy=y+h-foot;
        c.rect(x,fy,w,foot,SEA);
        c.rect(x,fy,w,1,LINE);
        Pos at=camera.pick(view.contains(mx,my)?mx:view.x()+view.w()/2.0,view.contains(mx,my)?my:view.y()+view.h()/2.0);
        String coords="X "+at.x()+"   Z "+at.z();
        c.text(coords,x+7,fy+6,PAPER);
        String hint=pin==null?"拖动平移  ·  滚轮缩放  ·  右键标记":"路标 "+pin.x()+", "+pin.z()+
                (player==null?"":"   "+distance(player,pin)+" 格");
        String region=borders && view.contains(mx,my)?district(data,at):"";
        if (!region.isBlank()) hint=region;
        int start=x+Math.max(92,c.width(coords)+16);
        c.text(c.shorten(hint,w-(start-x)-(pin==null?8:48)),start,fy+6,!region.isBlank()?MINT:pin==null?FAINT:GOLD);
        if (pin!=null) control(c,right-42,fy+2,38,"清除",Tool.PIN,false);
        if (hover!=null) tooltip(c,hover,width,height);
    }

    private String district(AtlasData data,Pos p) {
        var chunk=p.chunk();
        if (chunk.distance(data.spawn().chunk())<=1) return "出生区  ·  禁止圈地";
        for (var mine : data.mines()) if (mine.at().chunk().distance(chunk)<=mine.radius()) return mine.name()+" · "+mine.landscape()+" · 公共矿场";
        for (var n : data.countries()) {
            int d=n.capital().chunk().distance(chunk);
            if (d<=n.radius()) return n.name()+"  ·  国都  "+chunk.label();
            if (d==Realm.FULL_RADIUS && !n.expanded() && !n.tightBorder()) return n.name()+"  ·  预留区  "+chunk.label();
            for (Pos land : n.land()) if (land.chunk().equals(chunk))
                return n.name()+(n.paused().contains(chunk)?"  ·  停产中  ":"  ·  领土  ")+chunk.label();
        }
        return grid?"荒野  ·  区块 "+chunk.label():"";
    }

    private void drawGrid(Canvas c) {
        Rect v=camera.view;
        int spacing=grid?16:128;
        while (spacing*camera.scale<(grid?8:45)) spacing*=2;
        int startX=Math.floorDiv((int)Math.floor(camera.wx(v.x())),spacing)*spacing;
        int startZ=Math.floorDiv((int)Math.floor(camera.wz(v.y())),spacing)*spacing;
        for (int x=startX;camera.sx(x)<v.x()+v.w();x+=spacing)
            c.rect(camera.sx(x),v.y(),1,v.h(),grid?0x423e3026:0x1b93c9ac);
        for (int z=startZ;camera.sy(z)<v.y()+v.h();z+=spacing)
            c.rect(v.x(),camera.sy(z),v.w(),1,grid?0x423e3026:0x1b93c9ac);
    }

    private void borders(Canvas c,AtlasData data) {
        if (grid) {
            block(c,data.spawn().chunk().offset(-1,-1),3,BRASS,false);
            for (var mine : data.mines()) {
                int r=mine.radius();
                block(c,mine.at().chunk().offset(-r,-r),2*r+1,BRASS,false);
            }
        }
        for (var nation : data.countries()) {
            int color=tint(nation.relation());
            int rad=nation.radius();
            Pos.Chunk center=nation.capital().chunk();
            if ((grid || nation.relation()==2) && !nation.expanded() && !nation.tightBorder())
                block(c,center.offset(-Realm.FULL_RADIUS,-Realm.FULL_RADIUS),2*Realm.FULL_RADIUS+1,0xffffce6a,false);
            block(c,center.offset(-rad,-rad),rad*2+1,color,true);
            for (Pos marker : nation.land()) {
                block(c,marker.chunk(),1,nation.paused().contains(marker.chunk())?RED:color,true);
            }
        }
    }
    private void block(Canvas c,Pos.Chunk from,int n,int color,boolean filled) {
        int x=camera.sx(from.x()*16),y=camera.sy(from.z()*16);
        int w=Math.max(1,camera.sx((from.x()+n)*16)-x),h=Math.max(1,camera.sy((from.z()+n)*16)-y);
        Rect v=camera.view;
        if (x+w<v.x() || y+h<v.y() || x>v.x()+v.w() || y>v.y()+v.h()) return;
        if (filled) {
            c.rect(x,y,w,h,color&0xffffff|0x59000000);
            if (w>8) c.border(x-1,y-1,w+2,h+2,0xff10242b);
            c.border(x,y,w,h,color);
            if (w>14) c.border(x+1,y+1,w-2,h-2,color);
            if (w>20) c.border(x+2,y+2,w-4,h-4,0xb50b2123);
        } else {
            for (int i=0;i<w;i+=5) { c.rect(x+i,y,2,1,color);c.rect(x+i,y+h,2,1,color); }
            for (int i=0;i<h;i+=5) { c.rect(x,y+i,1,2,color);c.rect(x+w,y+i,1,2,color); }
        }
    }

    private void infrastructure(Canvas c,AtlasData data) {
        Rect v=camera.view;
        int thick=camera.scale>=10?3:1;
        int margin=(int)Math.ceil(camera.scale);
        for (var link : data.links()) {
            int x=camera.sx(link.x()+.5),y=camera.sy(link.z()+.5),mask=link.sides();
            if (x<v.x()-margin || x>v.x()+v.w()+margin || y<v.y()-margin || y>v.y()+v.h()+margin) continue;
            int left=(mask&Link.WEST)!=0?camera.sx(link.x()-.5):x;
            int right=(mask&Link.EAST)!=0?camera.sx(link.x()+1.5):x;
            int top=(mask&Link.NORTH)!=0?camera.sy(link.z()-.5):y;
            int bottom=(mask&Link.SOUTH)!=0?camera.sy(link.z()+1.5):y;
            int tint=link.suspended()?RED:link.electric()?0xff74dbff:0xfff4c174;
            int pad=thick/2;
            if (left!=right) {
                c.rect(left,y-pad-1,right-left+1,thick+2,0xb60e1d24);
                c.rect(left,y-pad,right-left+1,thick,tint);
            }
            if (top!=bottom) {
                c.rect(x-pad-1,top,thick+2,bottom-top+1,0xb60e1d24);
                c.rect(x-pad,top,thick,bottom-top+1,tint);
            }
            boolean vertical=(mask&(Link.UP|Link.DOWN))!=0;
            if (mask==0 || vertical || camera.scale>=10) {
                c.rect(x-pad-1,y-pad-1,thick+2,thick+2,INK);
                c.rect(x-pad,y-pad,thick,thick,vertical?PAPER:tint);
            }
        }
        if (v.w()>=263 && !data.links().isEmpty()) {
            int x=v.x()+5,y=v.y()+v.h()-41;
            Rect legend=new Rect(x,y,108,15);
            labels.add(legend);
            c.rect(x,y,108,15,0xdf0c2127);
            c.text("━ 传动轴",x+6,y+3,0xfff4c174);
            c.text("━ 电缆",x+63,y+3,0xff74dbff);
        }
    }

    private static int tint(int relation) { return Frontiers.color(relation); }

    private List<Place> markers(AtlasData data) {
        List<Place> pins=new ArrayList<>();
        if (pin!=null) pins.add(new Place(12,"我的路标","右键其他位置更改",pin,GOLD));
        for (var zone : data.zones()) pins.add(new Place(8,zone.name(),zone.active()?"争夺中":"准备期",zone.center(),RED));
        for (var n : data.countries()) if (n.relation()==2) pins.add(country(n));
        pins.add(new Place(13,data.songfeng()?"松风渡":"出生地","出生地 · 公共区域",data.spawn(),MINT));
        for (var mine : data.mines()) {
            String detail=mine.developing()?"勘测中":mine.holder().isBlank()?"开放申请":mine.holder()+" · "+Time.duration(mine.until()-data.now());
            pins.add(new Place(11,mine.name(),mine.landscape()+" · "+detail+" · "+mine.effect()+(mine.crates()>0?" · 待领 "+mine.crates():""),mine.at(),GOLD));
        }
        for (var n : data.countries()) if (n.relation()!=2) pins.add(country(n));
        if (works && camera.scale>=2) for (var workshop : data.workshops())
            pins.add(new Place(4,workshop.name(),workshop.status(),workshop.pos(),workshop.running()?MINT:PAPER,workshop.icon()));
        return pins;
    }

    private static Place country(AtlasData.Country n) {
        String relation=n.relation()==2?"本国":n.relation()==1?"盟友":"邻国";
        int size=2*n.radius()+1;
        return new Place(0,n.name(),relation+" · "+n.lord()+" · 国都 "+size+"×"+size+" · 界桩 "+n.land().size(),n.capital(),tint(n.relation()));
    }

    private Rect placemark(Place place) {
        int size=place.item!=null && camera.scale<18 ? Math.clamp((int)camera.scale-2,3,10) : 16;
        return new Rect(camera.sx(place.pos.x()+0.5)-size/2-1,camera.sy(place.pos.z()+0.5)-size/2-1,size+2,size+2);
    }

    private boolean blocked(Rect label) {
        for (Rect area : labels)
            if (label.x()<area.x()+area.w() && label.x()+label.w()>area.x()
                    && label.y()<area.y()+area.h() && label.y()+label.h()>area.y()) return true;
        return false;
    }

    private void marker(Canvas c,Place place) {
        int x=camera.sx(place.pos.x()+0.5),y=camera.sy(place.pos.z()+0.5);
        Rect v=camera.view;
        if (!v.contains(x,y)) return;
        Rect hit=placemark(place);
        int size=hit.w()-2;
        boolean over=hit.contains(mx,my) && v.contains(mx,my);
        if (over) hover=place;
        hits.add(new Hit(hit.intersect(v),new Action(Tool.PIN,place.pos)));
        c.rect(hit.x(),hit.y(),hit.w(),hit.h(),0xb10b2028);
        c.border(hit.x(),hit.y(),hit.w(),hit.h(),over?PAPER:place.color);
        if (place.item!=null && size==16) c.item(place.item,x-8,y-8);
        else if (size>=8) c.image("icons",x-size/2,y-size/2,size,size,place.icon*16,0,16,16,256,16);
        else c.rect(x-size/2,y-size/2,size,size,place.color);
        if (place.icon==4 && camera.scale<5) return;
        int width=c.width(place.name)+8;
        if (width+4>v.w()) return;
        int left=Math.clamp(x-width/2,v.x()+2,v.x()+v.w()-width-2);
        for (Rect label : List.of(new Rect(left,y+size/2+3,width,13),new Rect(left,y-size/2-16,width,13),
                new Rect(x+size/2+3,y-6,width,13),new Rect(x-size/2-width-3,y-6,width,13))) {
            if (!label.intersect(v).equals(label) || blocked(label)) continue;
            labels.add(label);
            c.rect(label.x(),label.y(),label.w(),label.h(),0xde0d2027);
            c.center(place.name,label.x()+width/2,label.y()+2,place.color);
            hits.add(new Hit(label,new Action(Tool.PIN,place.pos)));
            if (label.contains(mx,my)) hover=place;
            break;
        }
    }

    private void sidebar(Canvas c,List<Place> list,Pos player) {
        Rect b=sidebar;
        c.rect(b.x(),b.y(),b.w(),b.h(),DEEP);
        c.rect(b.x(),b.y(),1,b.h(),FRAME);
        c.text("地点索引",b.x()+8,b.y()+7,BRASS);
        c.right(Integer.toString(list.size()),b.x()+b.w()-7,b.y()+7,FAINT);
        int step=27;
        int total=b.h()-51;
        maximum=Math.max(0,list.size()*step-total);
        offset=Math.clamp(offset,0,maximum);
        Rect area=new Rect(b.x()+3,b.y()+21,b.w()-6,total);
        c.clip(area.x(),area.y(),area.w(),area.h());
        int y=area.y()-offset;
        for (Place place : list) {
            Rect box=new Rect(area.x(),y,area.w(),step-1);
            var visible=area.intersect(box);
            if (visible.h()>0) {
                if (visible.contains(mx,my)) hover=place;
                boolean here=place.pos.equals(focus);
                c.rect(box.x(),box.y(),box.w(),box.h(),visible.contains(mx,my)?DIM:here?0xff33403b:SEA);
                if (here) c.rect(box.x(),box.y()+1,2,box.h()-2,GOLD);
                if (place.item!=null) c.item(place.item,box.x()+3,y+5);
                else c.icon(place.icon,box.x()+3,y+5);
                c.text(c.shorten(place.name,box.w()-25),box.x()+22,y+3,place.color);
                String detail=player==null?place.pos.x()+" "+place.pos.z():distance(player,place.pos)+" 格";
                c.text(c.shorten(detail,box.w()-24),box.x()+22,y+15,FAINT);
                hits.add(new Hit(visible,new Action(Tool.LOCATE,place.pos)));
            }
            y+=step;
        }
        c.unclip();
        if (maximum>0) c.rect(area.x()+area.w()-2,area.y()+offset*(total-9)/maximum,2,9,BRASS);
        int foot=b.y()+b.h()-26;
        c.text("■ 本国",b.x()+6,foot,OWN);
        c.text("■ 盟友",b.x()+b.w()/2,foot,ALLY);
        c.text("■ 邻国",b.x()+6,foot+12,RIVAL);
        c.text("■ 战区",b.x()+b.w()/2,foot+12,RED);
    }

    private static long distance(Pos a,Pos b) { return Math.round(Math.sqrt(a.flat2(b))); }

    private void drawScale(Canvas c,Rect v) {
        int length=1;
        while (length*camera.scale<32) length*=2;
        int n=(int)Math.round(length*camera.scale);
        int x=v.x()+9,y=v.y()+v.h()-10;
        c.rect(x-4,y-13,n+10,20,0xb50a1c23);
        c.rect(x,y,n,1,PAPER);c.rect(x,y-2,1,4,PAPER);c.rect(x+n,y-2,1,4,PAPER);
        c.center(length+" 格",x+n/2,y-11,PAPER);
    }

    private void player(Canvas c,Pos pos,float yaw) {
        int x=camera.sx(pos.x()+0.5),y=camera.sy(pos.z()+0.5);
        if (!camera.view.contains(x,y)) return;
        double a=Math.toRadians(yaw);
        for (int n=0;n<9;n++) {
            int dx=(int)Math.round(-n*Math.sin(a)),dy=(int)Math.round(n*Math.cos(a));
            c.rect(x+dx-1,y+dy-1,3,3,INK);
        }
        for (int n=0;n<9;n++) c.rect(x-(int)Math.round(n*Math.sin(a)),y+(int)Math.round(n*Math.cos(a)),1,1,PAPER);
        c.rect(x-4,y-4,9,9,INK);c.rect(x-3,y-3,7,7,PAPER);c.rect(x-2,y-2,5,5,0xff2ea385);
    }

    private void ring(Canvas c,Pos center,int blocks,int color) {
        int x=camera.sx(center.x()+0.5),y=camera.sy(center.z()+0.5);
        double radius=blocks*camera.scale;
        Rect view=camera.view;
        if (x+radius<view.x() || y+radius<view.y() || x-radius>view.x()+view.w() || y-radius>view.y()+view.h()) return;
        int dots=Math.max(16,(int)(radius*2.4));
        for (int i=0;i<dots;i++) {
            double a=i*2*Math.PI/dots;
            int xx=(int)Math.round(x+radius*Math.cos(a)), yy=(int)Math.round(y+radius*Math.sin(a));
            if (view.contains(xx,yy)) c.rect(xx,yy,2,2,color);
        }
    }

    private void route(Canvas c,Pos a,Pos b) {
        double x=camera.sx(a.x()),y=camera.sy(a.z());
        double dx=camera.sx(b.x())-x,dy=camera.sy(b.z())-y;
        double length=Math.hypot(dx,dy);
        if (length<1) return;
        Rect v=camera.view;
        double start=((v.x()+v.w()/2.0-x)*dx+(v.y()+v.h()/2.0-y)*dy)/length;
        double span=Math.hypot(v.w(),v.h());
        for (double n=Math.max(0,start-span);n<Math.min(length,start+span);n+=5)
            c.rect((int)(x+dx*n/length),(int)(y+dy*n/length),2,2,GOLD);
    }

    private void tooltip(Canvas c,Place place,int width,int height) {
        boolean fromList=sidebar!=null && sidebar.contains(mx,my);
        String coords="X "+place.pos.x()+(place.item!=null?"   Y "+place.pos.y():"")+"   Z "+place.pos.z()+
                (fromList?"  ·  左键定位  /  右键标记":"  ·  左键拖动  /  右键标记");
        int w=Math.min(width-16,Math.max(c.width(coords),Math.max(c.width(place.name),c.width(place.detail)))+16);
        int x=fromList?Math.max(5,sidebar.x()-w-5):Math.min(width-w-5,mx+10),y=Math.min(height-51,my+11);
        c.rect(x,y,w,44,0xf3091921);
        c.border(x,y,w,44,FRAME);
        c.text(c.shorten(place.name,w-12),x+7,y+5,place.color);
        c.text(c.shorten(place.detail,w-12),x+7,y+17,TEXT);
        c.text(c.shorten(coords,w-12),x+7,y+29,FAINT);
    }
}
