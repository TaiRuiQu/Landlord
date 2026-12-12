package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Time.*;

final class Campaign {
    private final Menu ui;
    private final Realm r;
    private final Season s;
    private final MinecraftWorld w;
    private static final DateTimeFormatter UTC=DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneOffset.UTC);

    Campaign(Menu ui) { this.ui=ui; r=ui.r; s=ui.s; w=ui.world; }

    private void nearCamp() {
        ui.near(check(r.find(Kind.CAMP),"请先建造集结营"));
    }

    void camp() {
        ui.heading("集结营","编制 "+r.reservedTroops()+" / "+r.troopCap()+"  ·  出场 "+Unit.sizeOf(r.squad)+" / 6","home");
        Machine camp=r.find(Kind.CAMP);
        ui.card(Kind.MARKER.id(),"战事",s.late()?"末月 · 边境开放":"边境将在 "+duration(s.lastMonth-s.now)+" 后开放",
                ui.link("战况与赔款","war"),ui.link("公共矿场","mines"),ui.link("边境战","border"));
        if (camp==null) {
            ui.card(Kind.CAMP.id(),"尚未建营","没有集结营也可从国碑应战、改期或认输。",ui.link("建营","recipe CAMP"));
            return;
        }
        String queue=r.training.stream().map(u->u.title).collect(Collectors.joining(" → "));
        ui.card(Kind.CAMP.id(),"训练队列 · "+camp.status,queue.isEmpty()?"等待训练 · 训练时需要 1 个工位和 2 点动力":queue,
                ui.link("工位设置","machine "+camp.id),ui.link("编队","squad"));
        for (Unit u : Unit.values())
            ui.row(icon(u),u.title+" · "+u.size+" 编制",u.description+"\n"+describe(u.cost)+" · "+u.minutes+" 分钟",
                    -1,"在营 "+Collections.frequency(r.troops,u),
                    r.has(u.unlock)?ui.confirm("训练","消耗 "+describe(u.cost)+"，训练 "+u.title+"。",()->{
                        nearCamp();
                        r.train(w,u);
                        ui.say(u.title+" 已加入训练队列");
                    }):ui.link("需 "+u.unlock.name(),"tech "+u.unlock.name()));
    }

    private static String icon(Unit u) { return u.name().toLowerCase(Locale.ROOT)+"_spawn_egg"; }

    private static String roster(List<Unit> squad) {
        StringJoiner joiner=new StringJoiner("  ");
        for (Unit u : Unit.values()) {
            int n=Collections.frequency(squad,u);
            if (n>0) joiner.add(u.title+"×"+n);
        }
        return joiner.length()==0?"领主单独参战":joiner.toString();
    }

    void squad() {
        int size=Unit.sizeOf(r.squad);
        ui.heading("出场编队",size+" / 6 编制  ·  出场费 "+((size+2)/3)+" 补给箱","camp");
        War war=s.war(ui.id);
        ui.card(Kind.CAMP.id(),"待出场",roster(r.squad)+"\n阵亡单位需要重新训练。准备期务必确认出场。",
                war!=null ? ui.link("前往确认","war"):ui.link("选择矿场","mines"));
        for (Unit unit : Unit.values()) {
            int total=Collections.frequency(r.troops,unit),n=Collections.frequency(r.squad,unit);
            if (total==0) continue;
            ui.card(icon(unit),unit.title+"   "+n+" / "+total,unit.size+" 编制 · "+unit.hp+" 生命 · "+unit.description,
                    ui.click("加入",()->r.squad(unit,true)),n==0?null:ui.click("移出",()->r.squad(unit,false)));
        }
    }

    void mines() {
        ui.heading("公共矿场","每期 72 小时 · 每 12 小时产 1 构件箱 · 一国一座","home");
        if (r!=null && s.war(ui.id)!=null) ui.card(Kind.CAMP.id(),"已有战事","查看时间、押金和指令。",ui.link("战况","war"));
        for (Mine mine : s.mines.values()) {
            if (mine.unavailable) {
                ui.card(Kind.MARKER.id(),mine.name,"世界边界内暂未找到合适的陆地，扩大边界并重新加载世界后可再勘探。");
                continue;
            }
            War notice=s.wars.values().stream().filter(t->t.mine==mine.id).findFirst().orElse(null);
            String status=!mine.placed?"现场勘测中":mine.holder!=null ? s.realm(mine.holder).name+" · 剩余 "+duration(mine.until-s.now) :
                    notice==null?"开放申请":notice.active?"交战中":s.realm(notice.a.id).name+"公示中 · "+duration(notice.starts-s.now);
            int pending=mine.awaiting.getOrDefault(ui.id,0);
            Kind service=switch (mine.loan) {
                case C02->Kind.WATERWHEEL;
                case E02->Kind.MARKET;
                case D02->Kind.MONUMENT;
                case B02->Kind.FORESTER;
                case A02->Kind.FARM;
                default->Kind.MARKER;
            };
            ui.row(service.id(),mine.name+" · "+mine.loan.title,status+"\n"+mine.landscape+"   X "+mine.post.x()+"   Z "+mine.post.z(),-1,
                    pending>0?"待领 "+pending+" 箱":"",ui.link("查看矿场","site "+mine.id));
        }
        if (r!=null) ui.card("filled_map","末月边境",s.late()?"边境战已开放":"距开放 "+duration(s.lastMonth-s.now),ui.link("查看边境","border"));
    }

    void site(Mine mine) {
        require(!mine.unavailable,"尚未找到合适的矿场地形");
        ui.heading(mine.name,"主世界 · "+mine.landscape+"   X "+mine.post.x()+"   Z "+mine.post.z(),"mines");
        War pending=s.wars.values().stream().filter(t->t.mine==mine.id).findFirst().orElse(null);
        String status=!mine.placed?"现场勘测中":mine.holder!=null?"由 "+s.realm(mine.holder).name+" 开采 · 余 "+duration(mine.until-s.now):
                pending==null?"无人占领":pending.active?"战斗进行中":"公示剩余 "+duration(pending.starts-s.now);
        Page.Button contest=null;
        if (r!=null && mine.holder==null && mine.placed) {
            if (pending!=null && pending.involves(ui.id)) contest=ui.link("战况","war");
            else if (pending==null || pending.b==null) contest=ui.confirm(pending==null?"报名争夺":"应战",
                    "交 1 补给箱报名。无部队、无押金也能打。出场和押金可在准备期另行确认。",()->{
                        nearCamp();
                        require(mine.placed,"正在勘测矿场，请稍后再报名，物资已保留");
                        if (mine.developed) w.placePost(mine);
                        require(mine.placed,"矿场界桩受阻，请检查世界边界或上方净空");
                        War.mine(s,w,r,mine.id);
                        ui.go("war");
                    });
        }
        ui.card(Kind.MARKER.id(),status,"临时开放 "+mine.loan.label()+"\n"+mine.loan.effect+"。借用不计前置和科研分。",contest,ui.locate(mine.post));
        if (!mine.placed) ui.card("filled_map","等待选址完成","矿场建成后开放报名，坐标可能微调。\n施工范围内有人时会暂停，请离中心 24 格以上，稍后刷新。");
        ui.card(PARTS,"矿场货箱   "+mine.awaiting.getOrDefault(ui.id,0),"需到矿场界桩 4 格内领取。期满后仍归原主。",
                ui.click("领取",()->{
                    require(mine.placed && w.nearby(ui.id,mine.post),"请到矿场界桩旁");
                    ui.say("领取 "+mine.collect(ui.id,ui.bag())+" 构件箱");
                }));
    }

    void border(String extra) {
        ui.heading("边境争夺","挑战在线非盟友 · 双方立国满 72 小时","camp");
        if (!s.late()) { ui.card("clock","边境尚未开放","还需 "+duration(s.lastMonth-s.now)); return; }
        if (extra.isBlank()) {
            for (Realm peer : s.realms.values()) if (peer!=r) {
                long n=peer.land.keySet().stream().filter(c->Land.exposed(s,c)).count();
                ui.card(Kind.MARKER.id(),Menu.brief(peer),"外圈界桩 "+n,ui.link("查看","border "+peer.owner));
            }
            if (s.realms.size()<2) ui.card("map","没有其他领主","等待其他国家立碑。");
        } else {
            Realm peer=s.realm(UUID.fromString(extra));
            ui.card(Kind.MONUMENT.id(),Menu.brief(peer),"国都全季受保护。获胜只会暂停目标区块生产与扩地 24 小时。");
            for (var e : peer.land.entrySet()) {
                Pos.Chunk c=e.getKey();
                if (!Land.exposed(s,c)) continue;
                ui.card(Kind.MARKER.id(),c.label(),e.getValue().label(),ui.confirm("宣战","交 2 补给箱，提前 15 分钟通知守方。守方可在 24 小时内改期一次。",()->{
                    nearCamp();
                    War.border(s,w,r,peer,c);
                    ui.go("war");
                }));
            }
        }
    }

    void war() {
        War battle=s.war(ui.id);
        ui.heading(battle==null?"战况与赔款":battle.label(s),battle==null?"当前未参战":battle.active?"据点控制 · 先满 600 秒获胜":"准备期 · "+duration(battle.starts-s.now)+" 后开战","mines");
        for (Prize prize : s.prizes) if (prize.winner.equals(ui.id)) {
            List<Page.Button> picks=new ArrayList<>();
            for (int i=0;i<prize.offered.size();i++) {
                int index=i;
                picks.add(ui.click(label(prize.offered.get(i)),()->prize.select(s,ui.id,index)));
            }
            ui.card("gold_ingot","可选赔款 "+prize.count+" 箱","剩余 "+duration(prize.deadline-s.now)+" · 到时按左至右自动交割到国碑",picks.toArray(Page.Button[]::new));
        }
        if (battle==null) {
            ui.card(Kind.CAMP.id(),"战事已结清","未领取的赔款和押金在国碑待领。"+(r.truceUntil>s.now?"\n边境保护还有 "+duration(r.truceUntil-s.now):""),
                    ui.link("返回国碑","home"),ui.link("国史","history"));
            return;
        }
        War.Side own=battle.side(ui.id),opponent=battle.enemy(own);
        ui.card("compass","争夺场   "+ui.at(battle.center),"目标 "+ui.at(battle.target)+" · 战区半径 32 格\n"+
                (opponent==null?"公示中，无人应战将取得开采权。":"对手 "+s.realm(opponent.id).name+"   ·   控制 "+opponent.held+" 秒"),ui.locate(battle.center));
        if (battle.active) {
            ui.row(Kind.MARKER.id(),"己方控制 "+own.held+" 秒",
                    battle.frozen()?"断线保护中 · 战场冻结":"剩余 "+duration(1200-battle.elapsed)+"   ·   生命 "+own.hp+" / 30",
                    own.held/6,own.respawn>0?"倒地 "+own.respawn+"秒":"战斗中");
            ui.card("goat_horn","部队指令   ·   默认 G 键","驻守和集结使用准星位置，超出 24 格或战区时以当前站位为准。",
                    ui.click("跟随",()->command(battle,War.Command.FOLLOW)),
                    ui.click("驻守",()->command(battle,War.Command.GUARD)),
                    ui.click("集结",()->command(battle,War.Command.RALLY)),
                    ui.confirm("撤回","撤回的存活部队保留，本场不能再出战。",()->command(battle,War.Command.RETREAT)));
        } else {
            int cost=(Unit.sizeOf(r.squad)+2)/3;
            ui.card(Kind.CAMP.id(),"已确认 · "+roster(own.chosen),"当前编队 "+roster(r.squad)+" · 费用 "+cost+" 补给箱",
                    ui.link("调整编队","squad"),ui.confirm("确认出场","出场费 "+cost+" 补给箱，已预付 "+own.fee+" 箱。最多损失所选部队和 "+battle.limit()+" 箱押金。",()->{
                        current(battle); battle.deploy(s,w,r); ui.say("已确认出场");
                    }));
            if (battle.mine==0 && battle.b==own && !battle.deferred) {
                long hour=(battle.starts/HOUR+1)*HOUR;
                ui.card("clock","守方可改期一次","默认改至 "+UTC.format(Instant.ofEpochSecond(hour))+" UTC，或输入更晚的整点序号。",
                        ui.input("改期","从下一个可选整点起，第几个整点（1 至 24）","1",v->{
                            current(battle);
                            battle.delay(s,w,ui.id,hour+(number(v,1,24)-1L)*HOUR);
                        }));
            }
        }
        String opponentStake=opponent==null?"无":stake(opponent);
        ui.card(SUPPLY,"共同赔付上限   "+battle.limit()+" 箱","己方 "+stake(own)+"   /   对方 "+opponentStake+
                        "\n每满 300 控制秒可取一箱。超额在开战时退至国碑。超时按显示顺序交割。",
                battle.active?null:ui.click("押补给",()->{current(battle);battle.deposit(s,w,r,SUPPLY);}),
                battle.active?null:ui.click("押构件",()->{current(battle);battle.deposit(s,w,r,PARTS);}),
                battle.active?null:ui.click("撤押",()->{current(battle);battle.clearStake(s,r);}));
        if (opponent!=null)
            ui.card("white_banner","结束争夺",opponent.cease?"对方提议停战。":"同意停战将退回全部押金。认输立即让出目标。",
                    ui.click(own.cease?"撤回停战":opponent.cease?"同意停战":"提议停战",()->{
                        current(battle);battle.cease(s,w,ui.id);
                    }),
                    ui.confirm("认输","立即放弃 "+battle.label(s)+"，最多损失 "+battle.limit()+" 箱押金。已消耗的费用和阵亡部队不返还。",()->{
                        current(battle);battle.surrender(s,w,ui.id);
                    }));
    }

    private void current(War battle) { require(s.war(ui.id)==battle && !battle.resolved,"这场争夺已经结束"); }

    private static String stake(War.Side side) {
        return side.stake.isEmpty()?"无":side.stake.stream().map(Goods::label).collect(Collectors.joining("、"));
    }

    private void command(War war,War.Command command) {
        current(war);
        ui.g.order(ui.p,war.id,command);
        ui.say("指令已下达");
    }
}
