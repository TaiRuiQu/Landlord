package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.Page;
import java.util.*;
import static dev.rivervalley.landlord.ui.Skin.*;

/** Responsive ledger. Hit regions are clipped to exactly the same rectangle as the artwork. */
public final class PanelLayout {
    public static final int CLOSE=-10, ACCEPT=-11, CANCEL=-12, REFRESH=-3;
    public record Hit(Rect box,Page.Button button) {}
    private record Plan(Page.Card card,List<String> body,List<Rect> buttons,int height,boolean banner) {}
    private record Cell(Plan plan,int x,int y,int width) {}
    public final List<Hit> hits=new ArrayList<>();
    public Rect body,thumb,input;
    public int scroll,maxScroll;
    public String panelKey="K",mapKey="M";
    private int mx,my;
    private boolean modal;
    private String tip;

    public Page.Button buttonAt(double x,double y) {
        for (Hit hit : hits.reversed()) if (hit.box.contains(x,y)) return hit.button;
        return null;
    }

    private void hit(Rect area,int action) {
        hits.add(new Hit(area,new Page.Button(action,"","","","")));
    }
    private boolean hot(Rect box) { return !modal && box.contains(mx,my); }
    private void label(Canvas c,String text,int x,int y,int max,int color) {
        String line=c.shorten(text,max);
        c.text(line,x,y,color);
        if (!line.equals(text) && hot(new Rect(x,y-2,max,13))) tip=text;
    }

    private void tooltip(Canvas c,int width,int height) {
        int w=Math.min(width-16,Math.min(280,c.width(tip)+16));
        List<String> copy=c.lines(tip,w-14);
        int h=10+copy.size()*12;
        int x=Math.clamp(mx+8,4,width-w-4);
        int y=my+12+h>height-4 ? Math.max(4,my-7-h) : my+12;
        c.rect(x,y,w,h,0xf509181e);
        c.border(x,y,w,h,FRAME);
        for (String str : copy) { c.text(str,x+7,y+6,PAPER); y+=12; }
    }

    public void paint(Canvas c,Page page,int width,int height,int mouseX,int mouseY,Page.Button prompt) {
        mx=mouseX;
        my=mouseY;
        modal=prompt!=null;
        tip=null;
        hits.clear();
        thumb=input=null;
        int w=Math.min(width-(width<400?8:24),550);
        int h=Math.min(height-(height<290?8:20),420);
        int x=(width-w)/2,y=(height-h)/2;
        int header=h<275?39:53,foot=19;
        int nav=w<355?50:w<430?65:78;
        c.rect(0,0,width,height,0x80101c23);
        frame(c,x,y,w,h);
        int left=x+3,top=y+3,right=x+w-3,bottom=y+h-3;
        int split=top+header;
        // Keep the horizon crisp rather than stretching the skyline across tall windows.
        c.image("valley",left,top,w-6,header,544,60);
        c.rect(left,split-1,w-6,1,FRAME);
        c.image("crest",left+7,top+(header-30)/2,30,30,32,32);
        label(c,page.nation,left+43,top+header/2-11,Math.min(178,w/2-35),PAPER);
        c.text(page.time,left+43,top+header/2+3,BRASS);
        Rect close=new Rect(right-20,top+5,14,14);
        cross(c,close.x(),close.y(),hot(close));
        hit(new Rect(close.x()-2,close.y()-2,18,18),CLOSE);
        int footer=bottom-foot;
        c.rect(left,split,nav,footer-split,SEA);
        c.rect(left+nav-1,split,1,footer-split,LINE);
        drawTabs(c,page,left,split,nav,footer-split);
        int sx=left+nav+7,sw=right-sx-7;
        int headingH=h<275?30:35;
        label(c,page.title,sx,split+6,sw-(page.back>=0?40:3),PAPER);
        label(c,page.strap,sx,split+18,sw-3,FAINT);
        if (page.back>=0) {
            Rect back=new Rect(right-40,split+3,33,13);
            button(c,back,"返回",hot(back),false,false);
            hit(back,page.back);
        }
        int by=split+headingH;
        body=new Rect(sx,by,sw,footer-by-3);
        drawCards(c,page);
        c.rect(left,footer,w-6,foot,SEA);
        c.rect(left,footer,w-6,1,LINE);
        int end=right-4;
        Rect refresh=new Rect(end-32,footer+3,32,13);
        button(c,refresh,"刷新",hot(refresh),false,false);
        hit(refresh,REFRESH);
        end-=40;
        if (page.count>1) {
            for (boolean next : new boolean[]{true,false}) {
                Rect arrow=new Rect(end-15,footer+3,15,13);
                int ref=next?page.next:page.prev;
                if (ref>=0) {
                    button(c,arrow,next?">":"<",hot(arrow),false,false);
                    hit(arrow,ref);
                }
                end-=18;
                if (next) {
                    String label=(page.page+1)+" / "+page.count;
                    c.right(label,end,footer+6,BRASS);
                    end-=c.width(label)+4;
                }
            }
        }
        String msg=page.message.isBlank()?panelKey+"  领地    "+mapKey+"  地图    ·    滚轮翻阅":page.message;
        int color=page.message.startsWith("§c")?CORAL:page.message.isBlank()?FAINT:MINT;
        label(c,msg.replace("§a","").replace("§c",""),left+7,footer+6,end-left-14,color);
        if (prompt!=null) dialog(c,width,height,prompt);
        else if (tip!=null) tooltip(c,width,height);
    }

    private void drawTabs(Canvas c,Page page,int x,int y,int w,int h) {
        int count=page.tabs.size();
        int row=Math.min(28,(h-4)/Math.max(1,count));
        int top=y+2;
        for (int i=0;i<count;i++) {
            var tab=page.tabs.get(i);
            Rect box=new Rect(x+2,top+i*row,w-5,row);
            boolean selected=i==page.selected;
            if (selected || hot(box)) {
                c.rect(box.x(),box.y(),box.w(),box.h()-1,selected?0xff2a504b:DIM);
                c.rect(box.x(),box.y(),2,box.h()-1,selected?BRASS:MINT);
                if (selected) c.rect(box.x()+2,box.y(),box.w()-2,1,0xff437162);
            }
            int idx=switch (tab.text()) {
                case "国情" -> 0; case "地图" -> 1; case "居民" -> 2; case "建造" -> 3;
                case "工坊" -> 4; case "研究" -> 5; case "贸易" -> 6; case "集结" -> 7;
                case "争夺" -> 8; case "排名" -> 9; default -> 10;
            };
            int icon=Math.min(16,row-1);
            int middle=box.y()+row/2;
            c.image("icons",x+(w<60?4:8),middle-icon/2,icon,icon,idx*16,0,16,16,256,16);
            c.text(tab.text(),x+(w<60?21:29),middle-4,selected?PAPER:hot(box)?MINT:TEXT);
            if (tab.action()==-4 && w>=76 && c.width(mapKey)<=12) c.right(mapKey,x+w-9,middle-4,BRASS);
            hit(box,tab.action());
        }
        if (h-row*count>44) {
            c.rect(x+10,y+row*count+10,w-20,1,LINE);
            c.center("河谷争矿",x+w/2,y+h-26,BRASS);
            c.center("LANDLORD",x+w/2,y+h-14,FAINT);
        }
    }

    private Plan plan(Canvas c,Page.Card card,int width) {
        int inset=width<210?7:9;
        if (card.title().equals("争夺动态") && card.buttons().size()==1 && width>=320) {
            int len=c.width(card.buttons().getFirst().text())+13;
            return new Plan(card,List.of(),List.of(new Rect(width-inset-len,7,len,16)),31,true);
        }
        int top=card.title().isEmpty()?3:23;
        List<String> lines=c.lines(card.detail(),width-inset*2-2);
        int y=top+lines.size()*12;
        if (card.diagram()!=null) y+=card.diagram().height(c,width-2*inset)+5;
        if (card.fill()>=0) y+=10;
        if (lines.isEmpty() && card.fill()<0) y+=3;
        List<Rect> buttons=new ArrayList<>();
        int x=inset;
        y+=2;
        for (var button : card.buttons()) {
            int len=Math.min(width-inset*2,Math.max(31,c.width(button.text())+13));
            if (x+len>width-inset) { x=inset; y+=20; }
            buttons.add(new Rect(x,y,len,16));
            x+=len+4;
        }
        if (!buttons.isEmpty()) y+=17;
        return new Plan(card,lines,buttons,y+6,false);
    }

    private void drawCards(Canvas c,Page page) {
        if (page.tree!=null) {
            var chart=new ResearchChart(body,page.tree,hits);
            int total=chart.height();
            maxScroll=Math.max(0,total-body.h());
            scroll=Math.clamp(scroll,0,maxScroll);
            c.clip(body.x(),body.y(),body.w(),body.h());
            String over=chart.paint(c,scroll,modal?-1:mx,modal?-1:my);
            c.unclip();
            if (over!=null) tip=over;
            scrollBar(c,total);
            return;
        }
        int available=body.w()-6;
        String section=page.route.split(" ")[0];
        boolean paired=available>=390 && Set.of("home","people","build","works","rank","camp","mines","land","help","survey","research","squad").contains(section);
        int columns=paired?2:1;
        int[] height={0,0};
        int colWidth=(available-5*(columns-1))/columns;
        List<Cell> cells=new ArrayList<>();
        for (Page.Card card : page.cards) {
            boolean full=paired && (card.diagram()!=null || card.buttons().size()>4 || section.equals("research") && cells.size()<2
                    || section.equals("home") && Set.of("争夺动态","上季奖励","国碑待领").contains(card.title()));
            int column=full || columns==1 || height[0]<=height[1]?0:1;
            int w=full?available:colWidth;
            int y=full?Math.max(height[0],height[1]):height[column];
            Plan plan=plan(c,card,w);
            cells.add(new Cell(plan,body.x()+(colWidth+5)*column,y,w));
            height[column]=y+plan.height+5;
            if (full) height[1]=height[0];
            if (paired && section.equals("home") && !full && column==1) {
                int baseline=Math.max(height[0],height[1]);
                for (int k=cells.size()-2;k<cells.size();k++) {
                    Cell cell=cells.get(k);
                    Plan p=cell.plan;
                    int extra=baseline-cell.y-5-p.height;
                    if (extra>0) {
                        List<Rect> buttons=p.buttons.stream().map(b->new Rect(b.x(),b.y()+extra,b.w(),b.h())).toList();
                        cells.set(k,new Cell(new Plan(p.card,p.body,buttons,p.height+extra,false),cell.x,cell.y,cell.width));
                    }
                }
                height[0]=height[1]=baseline;
            }
        }
        int total=Math.max(height[0],height[1])-5;
        maxScroll=Math.max(0,total-body.h());
        scroll=Math.clamp(scroll,0,maxScroll);
        c.clip(body.x(),body.y(),body.w(),body.h());
        for (Cell cell : cells) {
            int top=body.y()+cell.y-scroll;
            if (top+cell.plan.height<=body.y() || top>=body.y()+body.h()) continue;
            drawCard(c,cell.plan,cell.x,top,cell.width);
        }
        c.unclip();
        scrollBar(c,total);
    }

    private void scrollBar(Canvas c,int total) {
        if (maxScroll>0) {
            int h=Math.max(13,body.h()*body.h()/total);
            int y=body.y()+(body.h()-h)*scroll/maxScroll,x=body.x()+body.w()-3;
            c.rect(x,body.y(),3,body.h(),SEA);
            c.rect(x,y,3,h,FRAME);
            c.rect(x,y,2,h,BRASS);
            thumb=new Rect(x-2,y,7,h);
        }
    }

    private void drawCard(Canvas c,Plan plan,int x,int y,int w) {
        var card=plan.card;
        int h=plan.height;
        boolean hover=hot(body)&&new Rect(x,y,w,h).contains(mx,my);
        c.rect(x,y,w,h,plan.banner?0xff392c2c:hover?0xff1f3b40:PANEL);
        c.border(x,y,w,h,plan.banner?0xff946042:hover?0xff637965:LINE);
        c.rect(x+1,y+1,w-2,1,0x175e9f8f);
        c.rect(x+1,y+h-2,w-2,1,0x54081418);
        int inset=w<210?7:9;
        int delta=plan.banner?3:0;
        c.rect(x+inset-2,y+3+delta,18,18,0x62112123);
        if (!card.icon().isBlank()) c.item(card.icon(),x+inset-1,y+4+delta);
        int badge=card.badge().isBlank()?0:c.width(card.badge())+9;
        int titleWidth=w-2*inset-21-badge;
        if (!hot(body)) c.text(c.shorten(card.title(),titleWidth),x+inset+21,y+8+delta,plan.banner?CORAL:PAPER);
        else label(c,card.title(),x+inset+21,y+8+delta,titleWidth,plan.banner?CORAL:PAPER);
        if (plan.banner) {
            int sx=inset+32+c.width(card.title());
            c.rect(x+sx-6,y+9,1,13,FRAME);
            label(c,card.detail(),x+sx,y+11,plan.buttons.getFirst().x()-sx-8,TEXT);
        }
        if (badge>0) {
            int bx=x+w-inset-badge+2;
            c.rect(bx,y+6,badge,12,0xff10272b);
            c.center(card.badge(),bx+badge/2,y+8,card.badge().contains("离世")?CORAL:BRASS);
        }
        int textY=y+23;
        if (card.diagram()!=null) {
            String material=card.diagram().paint(c,x+inset,textY,w-inset*2,hot(body)?mx:-1,hot(body)?my:-1);
            if (material!=null && hot(body)) tip=material;
            textY+=card.diagram().height(c,w-inset*2)+5;
        }
        for (String line : plan.body) { c.text(line,x+inset,textY,TEXT); textY+=12; }
        if (card.fill()>=0) {
            int py=plan.buttons.isEmpty()?textY+1:y+plan.buttons.getFirst().y()-11;
            progress(c,x+inset,py,w-2*inset,card.fill());
        }
        for (int i=0;i<plan.buttons.size();i++) {
            var option=card.buttons().get(i);
            Rect local=plan.buttons.get(i);
            Rect box=new Rect(x+local.x(),y+local.y(),local.w(),local.h());
            Rect clip=box.intersect(body);
            boolean danger=Set.of("认输","撤销订单","宣战","退出同盟","撤回").contains(option.text());
            button(c,box,option.text(),hot(clip),i==0,danger);
            if (clip.w()>0 && clip.h()>0) hits.add(new Hit(clip,option));
        }
    }

    private void dialog(Canvas c,int width,int height,Page.Button action) {
        hits.clear();
        thumb=null;
        boolean editing=!action.prompt().isBlank();
        int w=Math.min(width-28,285);
        var lines=c.lines(editing?action.prompt():action.warning(),w-28);
        int h=72+12*lines.size()+(editing?25:0);
        int x=(width-w)/2,y=(height-h)/2;
        c.rect(0,0,width,height,0xa6051016);
        frame(c,x,y,w,h);
        c.rect(x+4,y+4,w-8,21,PANEL);
        c.icon(editing?5:8,x+9,y+6);
        c.text(action.text(),x+30,y+11,PAPER);
        int cy=y+32;
        for (String line : lines) { c.text(line,x+14,cy,TEXT); cy+=12; }
        if (editing) {
            input=new Rect(x+14,cy+4,w-28,19);
            c.rect(input.x(),input.y(),input.w(),input.h(),INK);
            c.border(input.x(),input.y(),input.w(),input.h(),FRAME);
        }
        Rect ok=new Rect(x+w-77,y+h-27,64,17),cancel=new Rect(x+w-145,y+h-27,60,17);
        button(c,ok,"确认",ok.contains(mx,my),true,action.text().equals("认输"));
        button(c,cancel,"取消",cancel.contains(mx,my),false,false);
        hit(ok,ACCEPT);
        hit(cancel,CANCEL);
    }
}
