package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.Blueprint;
import java.util.*;
import java.util.stream.Collectors;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.Menu.progress;

final class Stewardship {
    private final Menu ui;
    private final Season s;
    private final Realm r;
    private final MinecraftWorld w;
    Stewardship(Menu ui) { this.ui=ui; s=ui.s; r=ui.r; w=ui.world; }

    void guide() {
        boolean choose=r==null && !s.closed && !s.unclaimed.isEmpty();
        ui.heading(choose?"松风渡 · 双人试营":"河谷争矿",choose?"选择一座庄园，直接体验经营与争夺":"从一座国碑开始 · 第一赛季","");
        if (choose) for (Realm plot : s.unclaimed) {
            boolean east=plot.monument.x()>s.spawn.x();
            ui.card(east?"light_blue_banner":"red_banner",plot.name+(east?"   ·   东岸":"   ·   西山"),
                    (east?"装箱台生产补给，贸易站已备补给。":"装箱台生产构件，贸易站已备构件。")+
                    "\n4 名居民 · 水力产线 · 预备小队",
                    ui.confirm("接手"+plot.name,"将前往国碑并登记为领主。每人限选一处，确认后本季不能更换。",()->ui.g.takeEstate(ui.p,plot)));
        }
        if (r!=null) ui.card(Kind.FARM.id(),"第一条产线","从登记国仓到第一只封好的箱子，查看当前进度和工位状态。",
                ui.link("开工清单","start"),ui.link("生产报表","report"));
        boolean nether=s.nether.contains(ui.id);
        ui.blueprint(Blueprint.MONUMENT,nether?"已解锁":"先进入下界",Blueprint.MONUMENT.hint());
        ui.card("book","拼装图册","俯视图中每一格都是一个方块，悬停查看名称。",
                Arrays.stream(Blueprint.values()).skip(1).map(plan->ui.link(plan.title,"plan "+plan.name())).toArray(Page.Button[]::new));
        ui.card("filled_map","02   选择国都","在主世界手持国碑看预览。内圈 5×5 区块立即归你，外围一圈预留。右键国碑管理，指南针右键绑定。按 M 查看地图。");
        ui.card("red_bed","03   迎接阿禾","潜行时用空手右键箱子登记国仓，右键床登记床位。再点一次取消。国仓备 8 个面包，在居民页选择特长并招募。");
        ui.card(Kind.LAB.id(),"04   接通动力","在国碑旁建造水车、传动轴和研究桌。水车紧邻 3 格相连的流动水，传动轴面对面连接。安排研究员，排入 T01。");
        ui.card(Kind.FARM.id(),"05   第一块田","设备正面朝放置者。耕作台正面放收割头，再向前开 3 排耕地，作物与台同高。侧面装播种箱和传动轴，背面放出料箱。");
        ui.card(Kind.OVEN.id(),"06   从田到仓","面包炉、装箱台、贸易站背面进货，正面出货。箱子可共用。右键设备指派居民或亲自代班，空岗代班要保持在 4 格内。");
        ui.card(Kind.CAMP.id(),"07   出征","T03 后在集结营报名。公示 15 分钟，双方到齐自动入场。半径 8 格内独占得分，满 600 秒获胜。用 K 或 /ll war 发令。");
        ui.card("clock","08   两种时间","在线 1 小时算 1 工时，离线 3 小时算 1 工时。居民寿命、停战、矿权与订单走现实时间。每季三个自然月。");
        ui.card("goat_horn","09   战场指挥","开战后对准地面，按 G 打开轮盘。1 跟随，2 驻守，3 集结，4 撤回。主动撤回要再确认，领主仍可占点。",ui.link("公共矿场","mines"));
    }

    void plan(Blueprint plan) {
        ui.heading("拼装图册","俯视 · 一格一个方块 · 设备正面朝放置者","help");
        ui.blueprint(plan,"悬停查看",plan.hint(),r==null || plan==Blueprint.MONUMENT ? null :
                ui.link("建造详情","recipe "+plan.icon.name()));
        ui.card("book","其他图解","",Arrays.stream(Blueprint.values()).skip(1).filter(other->other!=plan)
                .map(other->ui.link(other.title,"plan "+other.name())).toArray(Page.Button[]::new));
    }

    void home() {
        ui.heading("领地总览",r.lord+"  ·  国都 "+r.capitalSize()+"  ·  领土 "+r.land.size()+"/"+r.territoryCap(),"");
        War war=s.war(ui.id);
        if (war!=null || s.prizes.stream().anyMatch(x -> x.winner.equals(ui.id)))
            ui.card(Kind.MARKER.id(),"争夺动态",war==null?"有待选赔款":war.label(s)+(war.active?" · 交战中":" · "+duration(war.starts-s.now)+" 后开战"),
                    ui.link("查看战况","war"));
        if (r.giftCount>r.gifts.size() && !s.featured.isEmpty())
            ui.card("nether_star","上季奖励","可提前解锁 "+(r.giftCount-r.gifts.size())+" 门特色科技",ui.link("选择科技","gift"));
        Stock vault=w.stock(r.warehouse);
        if (!s.closed && r.ledger.secondsToFirstLine<0 && war==null) new FirstLine(ui,vault).summary();
        int employed=(int)r.people.stream().filter(p->p.station>0).count();
        ui.row(Kind.MONUMENT.id(),r.name,r.dailyReport+"\n居民 "+r.people.size()+" / "+r.populationCap()+"    床位 "+r.beds.size()+"    已指派 "+employed,
                r.popularity,"民望 "+r.popularity,
                ui.link("居民名册","people"),ui.link("管理疆域","land"),
                ui.input("改国名","为国家命名，最多 16 个字",r.name,v->{ ui.active(); r.name=Rule.name(v); }));
        String stock=vault==null ? "空手潜行右键境内的箱子登记国仓。" :
                "面包 "+vault.count(BREAD)+"   保留 "+r.breadFloor+"    木板 "+vault.count(PLANKS)+"   铁锭 "+vault.count(IRON)+
                "\n补给箱 "+vault.count(SUPPLY)+"    构件箱 "+vault.count(PARTS)+"    胡萝卜 "+vault.count(CARROT);
        ui.card(CHEST,"国仓   "+ui.at(r.warehouse),stock,ui.link("建造设备","build"),
                ui.input("口粮保留","生产和自动订单至少留下多少面包",Integer.toString(r.breadFloor),
                        v->{ ui.active(); r.breadFloor=number(v,0,3456); }),ui.locate(r.warehouse));
        if (!r.mail.isEmpty()) ui.card("bundle","国碑待领",describe(r.mail),ui.click("领取到背包",()->{
            ui.monument();
            Stock bag=ui.bag();
            int total=0;
            for (var it=r.mail.entrySet().iterator();it.hasNext();) {
                var item=it.next();
                int n=Math.min(item.getValue(),bag.room(item.getKey()));
                if (n<=0 || !bag.add(item.getKey(),n)) continue;
                total+=n;
                if (n==item.getValue()) it.remove(); else item.setValue(item.getValue()-n);
            }
            require(total>0,"背包空间不足");
            ui.say("领取 "+total+" 件物品");
        }));
        long working=r.machines.values().stream().filter(m->m.kind.consumer()&&m.running).count();
        long count=r.machines.values().stream().filter(m->m.kind.consumer()).count();
        Tech current=r.current();
        long research=current==null?0:r.science.getOrDefault(current,0L);
        ui.row(Kind.WATERWHEEL.id(),"工坊   "+working+" / "+count+" 运转",current==null?"当前无研究进度 · 请检查队列或每日上限":
                        "研究 "+current.title+" · "+progress(research)+" / "+current.hours+" 点",
                current==null?0:(int)(research*100/current.work()),"",
                ui.link("检查工坊","works"),ui.link("安排研究","research"));
        ui.row("gold_ingot","本季成绩   "+r.score()+" 分","国碑 "+ui.at(r.monument)+"    "+(s.closed?"已结算":"赛季剩余 "+duration(s.end-s.now)),r.score(),"",
                ui.link("排名","rank"),ui.link("国史","history"),ui.link("盟约","diplomacy"));
    }

    void land() {
        ui.heading("国都与领土","国碑 "+ui.at(r.monument)+" · 领土 "+r.land.size()+" / "+r.territoryCap(),"home");
        ui.card(Kind.MONUMENT.id(),"国都 "+r.capitalSize()+(r.tightBorder?" · 旧界保留":r.expanded?" · 已扩建":" · 外圈已预留"),
                (r.tightBorder?"外圈有其他占用，已保护原有地界。\n":"")+"首都全季受保护。扩建后可在共边荒野放置界桩，每次另付 1 补给箱和 1 构件箱。",
                r.expanded&&!r.tightBorder?null:ui.confirm("扩建国都",r.expanded?"检查外圈。没有冲突时免费补足 7×7。":"T02 · 从国仓支付 4 补给箱、4 构件箱，扩至 7×7。",()->{
                    ui.monument(); Land.expand(s,w,r); ui.say("国都扩建完成");
                }),r.has(Tech.B03)?ui.link("矿脉普查","survey"):null,ui.locate(r.monument));
        ui.card("filled_map","国界光点","本国亮绿 · 盟友天蓝 · 邻国橙色。\n按 M 点「国界」可同时开关地图边线和地表粒子。");
        for (var e : r.land.entrySet()) {
            Pos post=e.getValue();
            ui.card(Kind.MARKER.id(),"领土 "+e.getKey().label()+" · "+(Land.exposed(s,e.getKey())?"外圈":"内侧"),
                    "界桩 "+ui.at(post)+(r.disabled(post,s.now)?" · 停产 "+duration(r.suspended.get(e.getKey())-s.now):
                            " · 拆除界桩即可弃地，需保持连通"),ui.locate(post));
        }
        ui.card("red_bed","登记床位   "+r.beds.size(),"空手潜行右键空床可登记或取消。\n"+
                r.beds.stream().map(Pos::label).collect(Collectors.joining("  /  ")));
    }

    void survey() {
        require(r.has(Tech.B03),"需要矿脉普查");
        ui.heading("矿脉普查","按区块统计天然矿石 · 不计人工放置","land");
        for (var entry : s.claims.entrySet()) if (entry.getValue()==r) {
            Pos.Chunk c=entry.getKey();
            ui.card("raw_iron",c.label()+(r.capital(c)?" · 国都":" · 领土"),"铁 "+w.ores(c,"iron").size()+
                    "    铜 "+w.ores(c,"copper").size()+"    煤 "+w.ores(c,"coal").size());
        }
    }

    void people() {
        int employed=(int)r.people.stream().filter(p->p.station>0).count();
        ui.heading("居民名册",r.people.size()+" 人   ·   空岗待派 "+(r.people.size()-employed)+"   ·   床位 "+r.beds.size()+"   ·   民望 "+r.popularity,"home");
        List<Page.Button> options=new ArrayList<>();
        for (Role role : Role.values()) options.add(ui.confirm(role.title+"特长","国仓支付 8 个面包，即刻招募一人。",()->{
            Resident resident=Population.recruit(r,w,s.now,role);
            ui.say(resident.name+" 已抵达");
        }));
        long remaining=r.recruitAt()-s.now;
        ui.card(BREAD,"招募居民   ·   8 面包",(!r.hasBed()?"需登记空床或增加人口上限":remaining>0?"还需 "+duration(remaining):"请选择新人特长")+
                        "\n每人每 2 工时吃 1 面包。出生进度 "+progress(r.birth)+" / "+(r.popularity>=75?18:24)+" 工时",
                options.toArray(Page.Button[]::new));
        for (int i=0;i<r.applicants.size();i++) {
            Resident applicant=r.applicants.get(i);
            ui.card("emerald","移民申请 · "+applicant.name,applicant.talent.title+"熟练 · "+applicant.skills(),
                    ui.confirm("接纳","本次候选人只可接纳一人。",()->{
                        Population.accept(r,r.applicants.indexOf(applicant),s.now);
                        ui.say("已接纳 "+applicant.name);
                    }));
        }
        for (Resident person : r.people) {
            Machine station=r.machines.get(person.station);
            ui.row(icon(person.talent),person.name+" · "+person.talent.title+"特长",
                    station==null ? "未指派" : station.title()+" · "+station.status,-1,
                    person.warned?"即将离世":station==null?"待派":station.running?"在岗":"等待",
                    ui.link("档案与改派","person "+person.id));
        }
    }

    private String icon(Role role) {
        return switch (role) { case FARM -> WHEAT; case CRAFT -> "crafting_table"; case GATHER -> "raw_iron"; };
    }

    void person(Resident resident) {
        ui.heading(resident.name,resident.origin+" · "+resident.talent.title+"特长 · 剩余寿命 "+duration(resident.death-s.now),"people");
        ui.card(icon(resident.talent),"技能   "+resident.skills(),"特长额外获得 25% 经验。50 点缩短操作 5%，200 点缩短 10%。",
                ui.input("改名","居民姓名",resident.name,v->resident.name=Rule.name(v)),
                resident.station==0?null:ui.click("解除指派",()->r.assign(resident.id,0)));
        for (Machine m : r.machines.values()) if (m.kind.staffed) {
            Resident worker=r.worker(m.id);
            ui.card(m.kind.id(),m.title(),m.pos.label()+" · "+(worker==null?"空岗":worker.name),
                    worker==null ? ui.click("改派至此",()->{r.assign(resident.id,m.id); ui.say("已指派 "+resident.name);}) : ui.link("工位详情","machine "+m.id));
        }
    }

    void research(String branch) {
        boolean overview=branch.isBlank();
        ui.heading(overview?"科技树":"研究队列","今日 "+progress(r.researchToday)+" / 10 点   ·   自研 "+r.learned.size()+" / 36",overview?"home":"research");
        Page.Button pause=ui.click(r.researchPaused?"恢复":"暂停",()->r.researchPaused=!r.researchPaused);
        Page.Button desk=r.find(Kind.LAB)==null?ui.link("建研究桌","recipe LAB"):ui.link("研究桌","machine "+r.find(Kind.LAB).id);
        if (overview) {
            Tech current=r.current();
            var topics=new ArrayList<Page.Node>();
            for (Tech t : Tech.values()) {
                topics.add(new Page.Node(t,ui.link(t.label(),"node "+t).action(),
                        r.knows(t)?100:(int)(100*r.science.getOrDefault(t,0L)/t.work()),
                        r.queue.indexOf(t)+1,r.knows(t),r.gifts.contains(t),r.borrowed==t,current==t));
            }
            String status=r.researchPaused?"研究暂停":r.researchToday>=10L*HOUR_WORK?"今日已满":current==null?
                    r.queue.isEmpty()?"选择课题":"缺少前置":current.label()+"  "+progress(r.science.getOrDefault(current,0L))+" / "+current.hours;
            ui.page.tree=new Page.Tree(topics,List.of(ui.link("队列 "+r.queue.size(),"research T"),desk,pause),status);
            return;
        }
        String queue=r.queue.stream().map(Tech::label).collect(Collectors.joining(" → "));
        ui.card(Kind.LAB.id(),r.researchPaused?"研究已暂停":r.current()==null?"等待可研究课题":r.current().label(),
                (queue.isEmpty()?"选择课题排入队列。可提前排队，缺前置时自动跳过。":queue)+
                        (r.borrowed==null?"":"\n矿权借用 "+r.borrowed.label()+"，不计前置。"),
                ui.link("科技树","research"),pause,desk);
        String[] labels={"主线","农业","林矿","动力","人口","贸易","部队"};
        String codes="TABCDEF";
        List<Page.Button> tabs=new ArrayList<>();
        for (int i=0;i<labels.length;i++) tabs.add(ui.link((branch.charAt(0)==codes.charAt(i)?"◆ ":"")+labels[i],"research "+codes.charAt(i)));
        ui.card("book","科技目录","各支线可并行解锁，研究桌串行工作。",tabs.toArray(Page.Button[]::new));
        for (Tech t : Tech.values()) if (t.name().startsWith(branch)) {
            String status=r.knows(t)?"已掌握":r.queue.contains(t)?"队列 "+(r.queue.indexOf(t)+1):t.hours+" 点";
            ui.row(r.knows(t)?"enchanted_book":"book",t.label(),t.effect,
                    r.knows(t)?100:(int)(100*r.science.getOrDefault(t,0L)/t.work()),status,
                    ui.link("详情","tech "+t.name()),r.knows(t)||r.queue.contains(t)?null:ui.click("排入",()->r.enqueue(t,false)));
        }
    }

    void tech(Tech t) {
        String target=ui.route.startsWith("node ")?"node ":"tech ";
        ui.heading(t.label(),r.gifts.contains(t)?"提前掌握 · 不计科研分":"研究 "+progress(r.science.getOrDefault(t,0L))+" / "+t.hours+" 点",
                target.equals("node ")?"research":"research "+t.name().charAt(0));
        String prereq=t.prerequisites.stream().map(x->x.label()+(r.knows(x)?" ✓":"")).collect(Collectors.joining(" + "));
        boolean done=r.knows(t);
        ui.card("book",done?"已掌握":"前置 · "+(prereq.isEmpty()?"立碑":prereq),t.effect,
                done?null:ui.click("优先研究",()->{r.enqueue(t,true);r.researchPaused=false;}),
                done?null:r.queue.contains(t)?ui.click("移出队列",()->r.queue.remove(t)):ui.click("加入队尾",()->r.enqueue(t,false)));
        List<Tech> path=r.path(t);
        if (path.size()>1) {
            int add=(int)path.stream().filter(topic->!r.queue.contains(topic)).count();
            double left=path.stream().mapToLong(topic->topic.work()-r.science.getOrDefault(topic,0L)).sum()/(double)HOUR_WORK;
            ui.card(Kind.LAB.id(),String.format(java.util.Locale.ROOT,"所需研究   ·   还需 %.2f 点",left),
                    path.stream().map(Tech::name).collect(Collectors.joining(" → "))+
                            (r.borrowed!=null && path.contains(r.borrowed)?"\n矿权借用不抵前置。":""),
                    add==0?null:ui.click("补齐队列 +"+add,()->{ui.active();ui.say("已在队尾增加 "+r.plan(t)+" 项研究");}),
                    ui.link("查看队列","research "+t.name().charAt(0)));
        }
        for (Tech prior : t.prerequisites) if (!r.knows(prior))
            ui.card("book","前置 · "+prior.label(),prior.effect,ui.link("查看",target+prior.name()));
        for (Kind k : Kind.values()) if (k.unlock==t)
            ui.card(k.id(),k.title,describe(k.cost),ui.link("设备详情","recipe "+k.name()));
        for (Tech next : Tech.values()) if (next.prerequisites.contains(t))
            ui.card("paper","后续 · "+next.label(),next.effect,ui.link("查看",target+next.name()));
    }

    void gifts() {
        ui.heading("上季奖励","尚可选择 "+(r.giftCount-r.gifts.size())+" 项 · 不计科研分","home");
        for (Tech tech : s.featured) ui.card("nether_star",tech.label(),tech.effect,
                !r.knows(tech)?ui.confirm("解锁","本季提前掌握 "+tech.label()+"。",()->s.choose(r,tech)):null);
    }

    void rank(boolean previous) {
        ui.heading(previous?"上季荣誉榜":"赛季排名","同分并列 · 建设、科研、贸易和争夺各 25 分",previous?"rank":r==null?"help":"home");
        if (!previous && !s.previousStandings.isEmpty())
            ui.card("nether_star","第 "+(s.number-1)+" 季","立碑后可在国碑领取上季奖励。",ui.link("上季荣誉榜","previous"));
        if (!previous && s.realms.isEmpty()) ui.card("paper","等待第一位领主","踏入下界并回到主世界立碑。");
        for (Season.Standing line : previous?s.previousStandings:s.ranking()) {
            ui.row(line.rank()<=3?"gold_ingot":"iron_ingot","#"+line.rank()+"  "+line.name()+"  /  "+line.lord(),
                    "建设 "+line.build()+"    科研 "+line.research()+"    贸易 "+line.trade()+"    争夺 "+line.war()+
                            (line.choices()>0?(previous?"\n本季可选 ":"\n下季可选 ")+line.choices()+" 项特色科技":""),line.score(),line.score()+" 分");
        }
    }

    void history() {
        ui.heading("国史",r.name+" · 建国 "+duration(s.now-r.founded),"home");
        for (String entry : r.history.reversed()) ui.card("paper",entry,"");
    }
}
