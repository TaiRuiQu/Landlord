package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import java.util.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Merit.Achievement.*;

/** A read-only view over the actual workshop and achievements. No separate quest state. */
final class FirstLine {
    private record Step(String icon,String name,boolean done,String hint,String button,String page,String diagram) {}
    private final Menu ui;
    private final Realm r;
    private final List<Step> steps=new ArrayList<>();
    private final int completed;
    private final Step next;

    FirstLine(Menu ui, Stock vault) {
        this.ui=ui;
        r=ui.r;
        int bread=vault==null ? 0 : vault.count(Goods.BREAD);
        steps.add(new Step(Goods.CHEST,"登记国仓",vault!=null,
                vault!=null?"国仓 "+ui.at(r.warehouse)+" · 面包 "+bread:"空手潜行，右键境内的原版箱子。把面包和建材存进去。",
                "查看疆域","land",null));
        steps.add(new Step("red_bed","招募居民",!r.people.isEmpty(),
                !r.people.isEmpty()?"现有 "+r.people.size()+" 人 · 登记床位 "+r.beds.size():
                r.beds.isEmpty()?"空手潜行右键空床登记。每位居民需要一张床。":
                bread<8?"已登记床位。国仓再存 "+(8-bread)+" 个面包就能招募。":"从居民名册选一项特长，支付 8 个面包。",
                "居民名册","people",null));
        Machine lab=r.find(LAB);
        boolean queued=r.queue.contains(Tech.T01);
        String research=r.knows(Tech.T01)?"已解锁播种箱、面包炉和装箱台。":
                lab==null?"在国碑旁建研究桌，用传动轴连接水车，给研究桌指派一人。":
                !queued?"点开定居工艺，选「优先研究」。研究桌需要一人和 1 点动力。":
                "T01 已排队 · "+Menu.progress(r.science.getOrDefault(Tech.T01,0L))+" / 4 点\n"+lab.status;
        steps.add(new Step(LAB.id(),"定居工艺",r.knows(Tech.T01),research,
                lab==null?"建研究桌":!queued?"定居工艺":"研究桌",
                lab==null?"recipe LAB":!queued?"node T01":"machine "+lab.id,"WATER"));
        product(FARM,HARVEST,"正面安装收割头，再向前种三排麦。背面放箱子，收割要 2 点动力。","FARM");
        product(OVEN,BAKE,"后箱放 3 小麦，前箱收面包。每批 5 分钟，用 2 点动力。","BAKERY");
        product(PACKER,PACK,"后箱放 4 木板和 8 面包或 4 铁锭，前箱收货。每箱 30 分钟，用 2 点动力。","BAKERY");
        completed=(int)steps.stream().filter(Step::done).count();
        int i=0;
        while (i<steps.size() && steps.get(i).done) i++;
        // The first harvest needs no research. Suggest it while T01 is actually running.
        if (i==2 && lab!=null && lab.running && r.current()==Tech.T01 && !steps.get(3).done) i=3;
        next=i<steps.size()?steps.get(i):null;
    }

    private void product(Kind kind,Merit.Achievement achievement,String detail,String diagram) {
        Machine m=r.find(kind);
        boolean locked=!r.knows(kind.unlock);
        boolean done=r.merit.built.contains(achievement);
        if (done) detail="已完成 · 建设 +5 分";
        else if (m!=null) detail=m.title()+" · "+m.status+"\n"+detail;
        else if (locked) detail="先研究 "+kind.unlock.label()+"。"+detail;
        steps.add(new Step(kind.id(),achievement.title,done,detail,
                m!=null?"检查"+kind.title:locked?"查看研究":"建"+kind.title,
                m!=null?"machine "+m.id:locked?"node "+kind.unlock:"recipe "+kind.name(),diagram));
    }

    void summary() {
        if (next==null) return;
        ui.row(next.icon,"第一条产线 · "+next.name,next.hint,100*completed/steps.size(),completed+" / "+steps.size(),
                ui.link(next.button,next.page),ui.link("开工清单","start"));
    }

    void show() {
        ui.heading("开工清单",completed+" / "+steps.size()+" 项 · 领主也可在空岗 4 格内亲自代班","home");
        for (int i=0;i<steps.size();i++) {
            Step step=steps.get(i);
            ui.row(step.icon,"0"+(i+1)+"   "+step.name,step.hint,-1,
                    step.done?"已完成":step==next?"下一步":"待办",
                    ui.link(step.button,step.page),step.diagram==null?null:ui.link("拼装图解","plan "+step.diagram));
        }
        ui.card("book","从产线到国仓","把封好的箱子送回国仓，用于扩建或出征。生产报表会记录从立国到首次完成收麦、烤面包和封箱的用时。",
                ui.link("生产报表","report"),ui.link("工坊调度","works"));
    }
}
