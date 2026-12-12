package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.Blueprint;
import java.util.*;

import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Tech.*;
import static dev.rivervalley.landlord.core.Kind.*;

final class Workshops {
    private final Menu ui;
    private final Season s;
    private final Realm r;
    private final MinecraftWorld world;
    private static final String[] INFO={
        "立国、登记仓库与床位、管理人口和科技。首季每国一个",
        "面对面连接动力源和工位，允许分支。初始从动力源沿轴最多走 16 格",
        "跨至少 3 格连续流动水工作。轴心周围 8 格内只计最先运行的一台",
        "轮毂露天且四周 3 格无阻挡。两台间距至少 8 格",
        "正面朝 3×3 耕地，提供种槽、工位和动力接口。每 5 分钟处理一排，按实际用到的工具计动力",
        "接在耕作台正面。收成熟小麦，每株产 1 小麦并留 1 种，出料箱满则暂停",
        "接耕作台侧面。每格消耗 1 种，可单独填补空地，也可随收割同批补种",
        "5 分钟将 3 小麦做成 1 原版面包。手工合成保留",
        "30 分钟封一箱。4 木板加 8 面包制补给箱，或加 4 铁制构件箱",
        "一国一张，按研究队列每工时积累 1 点。断电暂停，换人保留进度",
        "国都扩建后，插入相邻荒野区块申请领土。另交扩地费。公共矿场复用此方块作为目标",
        "一国一个训练队列，训练时才用人和动力。编队、报名、和谈随时可用",
        "入库、交换和收货槽彼此独立。初始可挂 1 份双边订单，按双方确认的批次交割",
        "登记本领地一个区块内的天然铁矿石。每 10 分钟将 1 个矿石变为 1 粗铁。矿尽停机，可迁走",
        "绑定 5×5 林地，每 10 分钟从登记树木采至多 4 原木。树采完消耗 1 树苗补种，缺苗时保留树桩",
        "接水源，每带载 30 分钟耗 1 煤炭或木炭。无负载保留燃料余量",
        "从轴端取最多 8 点，将等量功率送上独立电网。按实际负载占用轴功率",
        "初始每条供电路径最多 64 格，跨厂房传电",
        "每台从电网取至多 4 点，等量驱动直连工位或本地轴。输出端不可再带发电机",
        "从相邻箱向两个相邻目标按物品分流。每 5 分钟最多 16 件，目标满就留在原箱"
    };

    Workshops(Menu ui) { this.ui=ui; s=ui.s; r=ui.r; world=ui.world; }

    private String missing(Kind k) {
        Stock src=world.stock(r.warehouse);
        if (src==null) return "尚未登记国仓";
        Map<String,Integer> missing=src.missing(k.cost,0);
        return missing.isEmpty()?"材料齐备":"还缺 "+describe(missing);
    }

    void build() {
        ui.heading("建造目录","站在国碑旁建造 · 从国仓扣料，成品进入背包","home");
        for (Kind k : Kind.values()) {
            if (k==MONUMENT) continue;
            boolean available=r.knows(k.unlock);
            ui.row(k.id(),k.code()+"  "+k.title+(k.quantity>1?" ×"+k.quantity:""),describe(k.cost)+
                            "\n"+(available?missing(k):"需要 "+k.unlock.label()),-1,available?"可建造":k.unlock.name(),
                    ui.link("详情","recipe "+k.name()),available ? make(k) : ui.link("查看研究","tech "+k.unlock.name()));
        }
    }

    private Page.Button make(Kind k) {
        return ui.confirm("建造","支付 "+describe(k.cost)+"，制作 "+k.quantity+" 个"+k.title+"。",()->{
            ui.monument();
            Land.build(r,world,ui.bag(),k);
            ui.say("已放入背包 · "+k.title+" ×"+k.quantity);
        });
    }

    void recipe(Kind k) {
        ui.heading(k.code()+"  "+k.title,"产出 "+k.quantity+" · "+(k.staffed?"固定工位 1":"无工位")+
                " · "+(k.unlock==null?"立碑解锁":k.unlock.label()),"build");
        Blueprint plan=Blueprint.forKind(k);
        ui.card(k.id(),k.title,INFO[k.ordinal()],r.knows(k.unlock)?make(k):ui.link("前往研究","tech "+k.unlock.name()),
                plan==null?null:ui.link("拼装图解","plan "+plan.name()));
        Stock src=world.stock(r.warehouse);
        for (var entry : k.cost.entrySet()) {
            int n=src==null ? 0 : src.count(entry.getKey());
            int cost=entry.getValue();
            ui.row(Menu.icon(entry.getKey()),label(entry.getKey()),"国仓 "+n+"  /  消耗 "+cost,Math.min(100,100*n/cost),
                    n>=cost?"齐备":"缺 "+(cost-n));
        }
    }

    void list() {
        boolean all=ui.search.equals("all");
        int shafts=0,cables=0;
        for (Machine m : r.machines.values()) {
            if (m.kind==SHAFT) ++shafts;
            if (m.kind==CABLE) ++cables;
        }
        ui.heading("工坊调度","传动轴 "+shafts+" · 电缆 "+cables+" · 优先数值越小越先分配动力","home");
        ui.card(SHAFT.id(),"机械 "+(r.has(C01)?32:16)+" 格   /   电网 "+(r.has(C04)?128:64)+" 格",
                "设备正面朝放置者。右键设备查看详细接线与首个停工原因。",
                ui.local(all?"只看主要设备":"显示工具和线路",()->{ ui.search=all?"":"all"; ui.pageNumber=0; }),
                ui.link("生产报表","report"),
                ui.link("建造","build"));
        List<Machine> sorted=new ArrayList<>(r.machines.values());
        sorted.sort(Comparator.comparingInt(m->m.priority));
        for (Machine m : sorted) {
            if (!all && (m.kind.wire() || m.kind==SEEDER || m.kind==HARVESTER || m.kind==MARKER)) continue;
            Resident worker=r.worker(m.id);
            ui.row(m.kind.id(),m.title(),ui.at(m.pos)+" · "+m.status+(worker==null?"":" · "+worker.name),
                    fill(m),m.running?"运行":m.paused?"暂停":"待机",ui.link("调度","machine "+m.id));
        }
    }

    private static String elapsed(long seconds) {
        return seconds<0 ? "未达成" : seconds==0 ? "0 秒" : duration(seconds);
    }

    private static String measured(Ledger.Meter t) {
        return "运行 "+elapsed(t.running)+"    缺人 "+elapsed(t.vacant)+"    缺动力 "+elapsed(t.unpowered)
                +"\n待机 "+elapsed(t.standby)+"    暂停 "+elapsed(t.paused);
    }

    void report() {
        Ledger log=r.ledger;
        ui.heading("生产报表","本季累计 · 各工位分别计时 · 只记录首个停工原因","works");
        String line=log.secondsToFirstLine<0 ? "须完成自动收麦、烤面包和封箱。" :
                "建国后 "+elapsed(log.secondsToFirstLine)+" 达成\n折合满速工时 "+elapsed(log.workSecondsToFirstLine);
        ui.card(OVEN.id(),"第一条产线",line,ui.link("拼装图册","plan FARM"),ui.link("国史","history"));
        var all=log.total;
        ui.row(WATERWHEEL.id(),"全部工位",measured(all)+"\n按现实时间累加，含已拆工位。待机含缺料、满箱、无任务。",
                all.utilization(),"开工 "+all.utilization()+"%",ui.link("工坊调度","works"));
        var b=log.firstBattle;
        if (b!=null) {
            String paid=b.pending?"待选择":b.compensationPaid.isEmpty()?"无":describe(b.compensationPaid);
            ui.card(CAMP.id(),"首战 · "+b.site+" · "+b.result,b.summary()+"\n控制 "+b.controlSeconds+" 秒 · 赔付 "+paid,
                    ui.link("集结营","camp"));
        }
        if (log.surrenderedAt>0)
            ui.card(SUPPLY,"首次认输后重新备齐物资","独自参战 "+elapsed(log.secondsToSolo)+"    带兵 "+elapsed(log.secondsToSquad)+
                    "\n国仓备 1 补可独行。备 2 补和至少一名士兵可带兵。仅统计物资与集结营。");
        for (var e : log.stations.entrySet()) {
            Ledger.Meter t=e.getValue();
            Machine m=r.machines.get(e.getKey());
            String title=m==null?t.kind.title+" #"+e.getKey()+" · 已拆除":m.title();
            ui.row(t.kind.id(),title,measured(t),t.utilization(),"开工 "+t.utilization()+"%",
                    m==null?null:ui.link("查看工位","machine "+m.id));
        }
    }

    private int fill(Machine m) {
        if (m.kind==LAB && r.current()!=null) return (int)(r.science.getOrDefault(r.current(),0L)*100/r.current().work());
        return m.duration<=0 ? -1 : (int)Math.min(100,m.progress*100/m.duration);
    }

    void machine(Machine m) {
        String dir=List.of("北","东","南","西").get(m.facing);
        ui.heading(m.title(),ui.at(m.pos)+"  ·  正面朝"+dir+"  ·  优先级 "+m.priority,"works");
        Resident worker=r.worker(m.id);
        String operator= worker!=null ? worker.name : r.manual==m.id?"领主代班":"空岗";
        String meter=m.kind.consumer()?"动力 "+m.granted+" / "+m.requested+"   ·   完成 "+m.batches+" 批":"";
        if (m.kind.staffed) meter+="   ·   "+operator;
        if (m.duration>0 && m.kind!=LAB) meter+="\n本批剩余 "+duration(Math.max(0,m.duration-m.progress)/3)+"（满速）";
        ui.row(m.kind.id(),m.status,meter,fill(m),m.running?"运行中":m.paused?"暂停":"待机",
                m.kind.staffed?ui.link("指派","assign "+m.id):null,
                m.kind.staffed&&worker==null?ui.click(r.manual==m.id?"结束代班":"亲自代班",()->{
                    ui.near(m);
                    require(r.worker(m.id)==null,"工位已有人");
                    r.manual=r.manual==m.id?0:m.id;
                    ui.say(r.manual==0?"结束代班":"代班中 · 离开 4 格自动暂停");
                }):null,
                m.kind.consumer()||m.kind.power>0||m.kind==GENERATOR||m.kind==MOTOR ? ui.click(m.paused?"启用":"暂停",()->m.paused=!m.paused):null,
                m.kind.consumer()?ui.input("优先级","0 至 9999，数字越小越优先",String.valueOf(m.priority),v->m.priority=number(v,0,9999)):null,
                ui.locate(m.pos));

        String layout=switch(m.kind) {
            case FARM -> "麦田从 "+ui.at(m.local(2,0))+" 左右展开，台背箱 "+ui.at(m.back());
            case FORESTER -> "树苗箱 "+ui.at(m.back())+" → 出货 "+ui.at(m.front())+
                    "\n5×5 林地从 "+ui.at(m.local(2,-2))+" 到 "+ui.at(m.local(6,2));
            case PACKER,OVEN,SORTER,MARKET -> "进货 "+ui.at(m.back())+" → 出货 "+ui.at(m.front())+
                    (m.kind==SORTER?" · 其他 "+ui.at(m.local(0,1)):"");
            case MINER -> "出货 "+ui.at(m.front())+" · 区块 "+m.pos.chunk().label();
            case STEAM -> "燃料箱 "+ui.at(m.back());
            default -> "";
        };
        ui.card("book","安装与用途",INFO[m.kind.ordinal()]+(layout.isBlank()?"":"\n"+layout),
                switch (m.kind) {
                    case FARM,OVEN,PACKER,MINER,FORESTER,SORTER -> ui.link("生产设置","mode "+m.id);
                    case CAMP -> ui.link("集结营","camp");
                    case LAB -> ui.link("研究队列","research");
                    case MARKET -> ui.link("贸易站","trade");
                    default -> null;
                },
                r.has(T12)&&m.kind.consumer()?ui.link("订单联动","link "+m.id):null);
        if (m.kind==FARM) seeds(m);
        if (m.kind==PACKER) ui.card(m.pack,"当前配方",m.autoPack?"自动补货 · 补给 "+m.suppliesTarget+" · 构件 "+m.partsTarget:
                (m.pack.equals(SUPPLY)?"8 面包 + 4 木板 → 1 补给箱":"4 铁锭 + 4 木板 → 1 构件箱"),ui.link("切换","mode "+m.id));
        if (m.kind==MARKER) ui.card("filled_map","领土状态",Land.exposed(s,m.pos.chunk())?"与荒野共边 · 末月可被挑战":"内侧领土");
    }

    private void seeds(Machine m) {
        for (String seed : List.of(SEEDS,CARROT)) {
            boolean wheat=seed.equals(SEEDS);
            if (!wheat&&!r.has(A01)) continue;
            int n=wheat?m.seed:m.carrots;
            ui.row(seed,label(seed)+"种槽","使用背包内的物资，每次最多 64 件",n*100/1024,n+" / 1024",
                    ui.click("存入",()->{
                        ui.near(m);
                        Stock bag=ui.bag();
                        int move=Math.min(64,Math.min(1024-(wheat?m.seed:m.carrots),bag.count(seed)));
                        require(move>0&&bag.take(seed,move),"种槽已满或背包没有种子");
                        if (wheat) m.seed+=move; else m.carrots+=move;
                    }),ui.click("取回",()->{
                        ui.near(m);
                        Stock bag=ui.bag();
                        int move=Math.min(64,Math.min(wheat?m.seed:m.carrots,bag.room(seed)));
                        require(move>0&&bag.add(seed,move),"种槽为空或背包已满");
                        if (wheat) m.seed-=move; else m.carrots-=move;
                    }));
        }
    }

    void assign(Machine m) {
        ui.heading("指派 · "+m.title(),"调岗保留手艺 · 每人只能占一个工位","machine "+m.id);
        Resident worker=r.worker(m.id);
        if (worker!=null) ui.card("paper","在岗 · "+worker.name,worker.skills(),ui.click("解除",()->r.assign(worker.id,0)));
        else {
            if (r.people.isEmpty()) ui.card("red_bed","还没有居民","登记空床和国仓后可招募。",ui.link("招募","people"));
            for (Resident person : r.people) {
                Machine prev=r.machines.get(person.station);
                ui.card("paper",person.name+" · "+person.talent.title,person.skills()+"  /  "+(prev==null?"未分配":prev.title()),
                        ui.click(prev==null?"指派":"调岗",()->{r.assign(person.id,m.id);ui.go("machine "+m.id);}));
            }
        }
    }

    void mode(Machine m) {
        ui.heading("生产设置",m.title()+" · 改变工序会重新检查批次","machine "+m.id);
        switch (m.kind) {
            case FARM -> {
                seeds(m);
                if (r.has(A01)) ui.card(CARROT,"整田作物","指定作物后请先手动清理原有的其他作物。",
                        ui.click("全部小麦",()->Arrays.fill(m.crops,WHEAT)),
                        ui.click("全部胡萝卜",()->Arrays.fill(m.crops,CARROT)));
                else locked(A01);
                if (r.has(A02)) ui.card(WHEAT,m.wide?"宽幅 5×3":"标准 3×3","宽幅额外需要 1 点动力。",
                        ui.click("切换宽度",()->{
                            m.wide=!m.wide;
                            try { Land.area(s,r,m); } catch (Rule failure) { m.wide=!m.wide; throw failure; }
                            m.growth.keySet().retainAll(m.area());
                            s.index();
                        }));
                else locked(A02);
                if (r.has(A03)) {
                    for (int i=0;i<3;i++) {
                        int row=i;
                        ui.card(m.crops[i],"第 "+(i+1)+" 排 · "+label(m.crops[i]),ui.at(m.local(i+2,0)),
                                ui.click("轮种",()->m.crops[row]=m.crops[row].equals(WHEAT)?CARROT:WHEAT));
                    }
                } else locked(A03);
            }
            case OVEN -> {
                if (r.has(A04)) ui.card(BREAD,m.boosted?"连续烘焙 · 4 动力":"基础烘焙 · 2 动力",
                        m.boosted?"6 小麦 → 2 面包":"3 小麦 → 1 面包",ui.click("切换",()->m.boosted=!m.boosted));
                else locked(A04);
            }
            case PACKER -> {
                ui.card(m.pack,"手动配方","每批 30 分钟，切换后按新配方计时。",
                        ui.click("补给箱",()->{m.pack=SUPPLY;m.autoPack=false;}),
                        ui.click("构件箱",()->{m.pack=PARTS;m.autoPack=false;}));
                if (r.has(T11)) ui.card("comparator","按出料箱库存补货","先补短缺比例高的一类，达标后停机。",
                        ui.input("设置并启用","补给箱目标 构件箱目标",m.suppliesTarget+" "+m.partsTarget,v->{
                            String[] ns=v.split("\\s+");
                            require(ns.length==2,"用空格分隔两个正整数");
                            int a=number(ns[0],1,3456),b=number(ns[1],1,3456);
                            m.suppliesTarget=a; m.partsTarget=b; m.autoPack=true;
                        }));
                else locked(T11);
            }
            case MINER -> {
                ui.card(m.ore.equals("coal")?"coal":"raw_"+m.ore,"当前矿种 · "+label(m.ore.equals("coal")?"coal":"raw_"+m.ore),
                        m.surveyed?"矿位登记剩余 "+m.deposit.size()+" 处":"将于开工时登记天然矿位",
                        ui.click("铁",()->ore(m,"iron")),r.has(B03)?ui.click("铜",()->ore(m,"copper")):null,
                        r.has(B03)?ui.click("煤",()->ore(m,"coal")):null);
                if (!r.has(B03)) locked(B03);
                if (r.has(B04)) ui.card("raw_iron","开采速率",m.dual?"每批 2 矿 · 8 动力":"每批 1 矿 · 4 动力",ui.click("切换",()->m.dual=!m.dual));
                else locked(B04);
            }
            case FORESTER -> {
                if (r.has(B02)) ui.card("oak_log","锯材加工",m.saw?"产木板 · 3 动力":"产原木 · 2 动力",ui.click("切换",()->m.saw=!m.saw));
                else locked(B02);
            }
            case SORTER -> {
                ui.card(m.filter,"分流 · "+label(m.filter),"指定物品进正面箱，其余进右侧箱。每 5 分钟最多 16 件。",
                        ui.click("采用主手物品",()->m.filter=hand()),
                        ui.input("输入物品","普通物品 ID，如 bread",m.filter,v->m.filter=Diplomacy.item(v)));
                if (r.has(T09)) {
                    ui.card("hopper","保底设置","主手拿起目标物品后输入保留量。",ui.input("设置","原箱最少留下的数量","16",v->m.floors.put(hand(),number(v,0,3456))));
                    for (var entry : m.floors.entrySet())
                        ui.card(entry.getKey(),label(entry.getKey()),"保留 "+entry.getValue(),ui.click("移除",()->m.floors.remove(entry.getKey())));
                } else locked(T09);
            }
            default -> ui.card(m.kind.id(),m.title(),INFO[m.kind.ordinal()]);
        }
    }

    private void ore(Machine m,String type) {
        m.ore=type;
        m.surveyed=false;
        m.deposit.clear();
        m.resetBatch();
    }

    private String hand() {
        var stack=ui.p.getMainHandItem();
        require(!stack.isEmpty() && stack.getComponentsPatch().isEmpty(),"请主手持有一种普通物品");
        return Diplomacy.item(InventoryStock.key(stack.getItem()));
    }

    void link(Machine m) {
        require(r.has(T12),"需要联动工厂");
        ui.heading("订单联动",m.title()+" · 按本站待交数量启停","machine "+m.id);
        ui.card("comparator",m.order==0?"独立运转":"联动订单 #"+m.order,"可将多台设备关联到同一订单。货物仍须运至贸易站进货箱。",
                ui.click("解除联动",()->m.order=0));
        for (Order o : s.orders.values()) if (o.involves(ui.id)) ui.card(o.side(ui.id).item,"订单 #"+o.id,o.side(ui.id).label(),
                ui.click("关联",()->m.order=o.id));
    }

    private void locked(Tech t) { ui.card("book",t.label(),t.effect,ui.link("研究","tech "+t.name())); }
}
