package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.Page;
import dev.rivervalley.landlord.core.Tech;
import java.util.*;
import java.util.stream.Collectors;
import static dev.rivervalley.landlord.ui.Skin.*;

/** Four milestones per row, with a folding main line above the six disciplines. */
final class ResearchChart {
    private static final int BLUE=0xff8bc9f0, GREY=0xff82999c;
    private static final String[] ROWS={"起步","工业","联动","农业","林矿","动力","人口","贸易","部队"};
    private static final String[] SYMBOLS={"landlord:monument","landlord:steam","landlord:sorter","landlord:farm","landlord:forester",
            "landlord:waterwheel",null,"landlord:market","landlord:camp"};
    private final Rect view;
    private final int width,rowH,left;
    private final Map<Tech,Page.Node> topics=new EnumMap<>(Tech.class);
    private final Map<Tech,Rect> boxes=new EnumMap<>(Tech.class);
    private final Page.Tree tree;
    private final List<PanelLayout.Hit> hits;
    private String tooltip;

    ResearchChart(Rect view,Page.Tree tree,List<PanelLayout.Hit> hits) {
        this.view=view;
        this.tree=tree;
        this.hits=hits;
        width=view.w()-6;
        rowH=Math.clamp((view.h()-42)/9,20,29);
        left=width>=340?49:27;
        for (Page.Node topic : tree.topics()) topics.put(topic.tech(),topic);
    }

    int height() { return 42+9*rowH; }

    private Rect clipped(Rect box,Page.Button action) {
        Rect inside=box.intersect(view);
        if (inside.h()>0 && inside.w()>0) hits.add(new PanelLayout.Hit(inside,action));
        return inside;
    }

    private int color(Page.Node n) {
        if (n.known()) return MINT;
        if (n.active()) return BRASS;
        if (n.position()>0) return BLUE;
        if (n.borrowed()) return CORAL;
        return n.tech().prerequisites.stream().allMatch(prior->topics.get(prior).known())?PAPER:GREY;
    }

    private String info(Page.Node n) {
        Tech t=n.tech();
        String state=n.gift()?"提前掌握":n.known()?"已完成":n.active()?"研究中":n.position()>0?"队列第 "+n.position()+" 项":
                color(n)==GREY?"等待前置":"可排入队列";
        String prior=t.prerequisites.isEmpty()?"立碑":t.prerequisites.stream().map(p->p.name()+
                (topics.get(p).known()?" ✓":"")).collect(Collectors.joining(" + "));
        return t.label()+"   ·   "+state+"   ·   "+t.hours+" 点\n前置  "+prior+(n.percent()>0 && !n.known()?"    进度 "+n.percent()+"%":"")+
                "\n"+t.effect+(n.borrowed() && !n.known()?"\n矿权临时借用 · 不抵研究前置":"");
    }

    String paint(Canvas c,int scroll,int mx,int my) {
        int x=view.x(),y=view.y()-scroll;
        int end=x+width-3;
        c.rect(x,y,width,21,SEA);
        List<Page.Button> controls=tree.controls();
        for (Page.Button option : controls.reversed()) {
            int w=c.width(option.text())+11;
            Rect r=new Rect(end-w,y+2,w,16);
            button(c,r,option.text(),clipped(r,option).contains(mx,my),option==controls.getFirst(),false);
            end-=w+3;
        }
        if (width>=312) { c.icon(5,x+3,y+2); x+=18; }
        String status=c.shorten(tree.current(),end-x-7);
        c.text(status,x+5,y+6,PAPER);
        if (!status.equals(tree.current()) && view.contains(mx,my) && new Rect(x,y,end-x,21).contains(mx,my))
            tooltip=tree.current();
        x=view.x();
        int tx=x+3;
        int[] tones={MINT,BRASS,BLUE,PAPER,GREY,CORAL};
        String[] names={"掌握","研究中","已排队","可研","缺前置","借用"};
        for (int i=0;i<names.length;i++) {
            c.rect(tx,y+27,5,5,tones[i]);
            c.text(names[i],tx+8,y+25,tones[i]);
            tx+=c.width(names[i])+Math.clamp((width-150)/8,13,22);
        }
        if (tx+86<x+width) c.right("点选课题查看路径",x+width-4,y+25,FAINT);
        int start=y+38;
        int span=width-left;
        for (int i=0;i<9;i++) {
            int row=start+i*rowH+(i>=3?4:0);
            int mid=row+(rowH-3)/2;
            if (i==3) c.rect(x,row-4,width,1,LINE);
            c.rect(x,row,left-3,rowH-3,i<3?0xff2c3332:SEA);
            if (left>=40) {
                if (SYMBOLS[i]!=null) c.item(SYMBOLS[i],x+3,mid-8);
                else c.icon(2,x+3,mid-8);
            }
            c.center(ROWS[i],x+left-(left>=40?15:14),mid-4,i<3?BRASS:FAINT);
            for (int j=0;j<4;j++) {
                int col=i==1?3-j:j;
                Tech tech=Tech.values()[i*4+j];
                int bx=x+left+col*span/4;
                int bw=x+left+(col+1)*span/4-bx;
                boxes.put(tech,new Rect(bx+2,row,bw-5,rowH-3));
            }
        }
        Tech over=null;
        for (var entry : boxes.entrySet()) if (view.contains(mx,my) && entry.getValue().contains(mx,my)) over=entry.getKey();
        Set<Tech> chain=EnumSet.noneOf(Tech.class);
        if (over!=null) trace(over,chain);
        for (Tech t : topics.keySet()) {
            Rect r=boxes.get(t);
            int middle=r.y()+r.h()/2;
            if (!t.prerequisites.isEmpty()) {
                Tech prev=t.prerequisites.getFirst();
                int edge=chain.contains(t)?BRASS:topics.get(prev).known()?0xff418475:LINE;
                if (t==Tech.T05 || t==Tech.T09) c.rect(r.x()+r.w()/2,r.y()-4,2,4,edge);
                else if (t.ordinal()%4!=0) c.rect(t.ordinal()>=4 && t.ordinal()<=7?r.x()+r.w():r.x()-5,middle,5,1,edge);
            }
        }
        for (Page.Node topic : tree.topics()) {
            Rect box=boxes.get(topic.tech());
            var action=new Page.Button(topic.action(),topic.tech().label(),"","","");
            boolean hot=clipped(box,action).contains(mx,my);
            node(c,topic,box,hot,chain.contains(topic.tech()));
            if (hot) tooltip=info(topic);
        }
        return tooltip;
    }

    private static void trace(Tech t,Set<Tech> chain) {
        if (chain.add(t)) for (Tech p : t.prerequisites) trace(p,chain);
    }

    private void node(Canvas c,Page.Node n,Rect r,boolean hot,boolean path) {
        int tint=color(n),x=r.x(),y=r.y(),w=r.w(),h=r.h();
        int border=hot?PAPER:path?BRASS:n.active()?FRAME:n.known()?0xff3c796e:n.position()>0?0xff4e819c:LINE;
        int fill=hot?0xff385551:n.active()?0xff4c3828:n.known()?0xff19413e:n.position()>0?0xff1e3947:
                tint==GREY?0xff12272c:0xff263e41;
        c.rect(x,y,w,h,border);
        c.rect(x+1,y+1,w-2,h-2,fill);
        int baseline=y+h/2-4;
        int room=w-c.width(n.tech().title);
        if (w>=65 && room>=c.width(n.tech().name())+13) {
            int prefix=c.width(n.tech().name());
            c.text(n.tech().name(),x+5,baseline,tint);
            c.rect(x+prefix+8,y+4,1,h-8,border);
            c.center(n.tech().title,x+(w+prefix+8)/2,baseline,hot?PAPER:tint);
        } else c.center(c.shorten(n.tech().title,w-4),x+w/2,baseline,tint);
        if (n.percent()>0 && !n.known()) {
            c.rect(x+2,y+h-3,w-4,2,INK);
            c.rect(x+2,y+h-3,Math.max(1,(w-4)*n.percent()/100),2,tint);
        }
        if (n.borrowed() && !n.known()) c.rect(x+w-4,y,4,4,CORAL);
        if (n.known()) {
            c.rect(x+1,y+1,3,1,MINT);
            c.rect(x+1,y+1,1,3,MINT);
        }
    }
}
