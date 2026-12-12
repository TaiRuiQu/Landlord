package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import java.util.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;

final class Diplomacy {
    private final Menu ui;
    private final Realm r;
    private final MinecraftWorld w;
    private final Season s;
    private String give=SUPPLY,want=PARTS;
    private int amount=1,price=1,batches=1,days=3;
    private boolean automatic;

    void copyDraft(Diplomacy source) {
        give=source.give;
        want=source.want;
        amount=source.amount;
        price=source.price;
        batches=source.batches;
        days=source.days;
        automatic=source.automatic;
    }

    Diplomacy(Menu ui) { this.ui=ui; r=ui.r; w=ui.world; s=ui.s; }

    static String item(String raw) {
        String key=switch (raw) {
            case "补给","补给箱","supply" -> SUPPLY;
            case "构件","构件箱","parts" -> PARTS;
            case "面包" -> BREAD;
            case "铁","铁锭" -> IRON;
            default -> raw.startsWith("minecraft:") ? raw.substring(10) : raw;
        };
        require((key.matches("[a-z0-9_]{1,64}") || key.equals(PARTS) || key.equals(SUPPLY))
                && InventoryStock.capacity(key)>0,"请输入有效的普通物品 ID，或补给、构件");
        return key;
    }

    void trade() {
        Machine market=r.find(Kind.MARKET);
        ui.heading("贸易站","已交割计分 "+r.merit.commerce()+" / 25 · 可挂 "+r.orderCap()+" 份订单","home");
        ui.card("emerald","外交与赠礼","结盟不共享箱子。赠礼和手递交易不计分。",ui.link("各国关系","diplomacy"));
        if (market==null) {
            ui.card(Kind.MARKET.id(),"尚无贸易站","需先研究 T04，使用两只箱子、1 构件箱和 1 金锭建造。",ui.link("建造","recipe MARKET"));
            return;
        }
        ui.card(Kind.MARKET.id(),"进货与收货","进货箱 "+market.back().label()+"    收货箱 "+market.front().label()+
                        "\n已确认的货物会封存。到期、撤销时只退未交割的货，满箱退至国碑。",
                ui.link("查看设备","machine "+market.id),ui.locate(market.pos),
                r.has(Tech.E04)?ui.click(r.remoteMine?"关闭远程提货":"开启远程提货",()->r.remoteMine=!r.remoteMine):null);
        for (Order o : s.orders.values()) if (o.involves(ui.id)) {
            ui.row(o.side(ui.id).item,"#"+o.id+"  "+s.realm(o.other(ui.id).owner).name,
                    o.side(ui.id).label()+" → "+o.other(ui.id).label()+"\n"+o.status,100*o.delivered/o.total,o.delivered+"/"+o.total,
                    ui.link("查看订单","order "+o.id));
        }
        for (Realm peer : s.realms.values()) if (peer!=r && peer.find(Kind.MARKET)!=null)
            ui.card("paper",Menu.brief(peer),"已贡献 "+r.merit.partners.getOrDefault(peer.owner,0)+" / 10 个计分日",
                    ui.link("拟定订单","deal "+peer.owner));
        if (s.realms.values().stream().noneMatch(t->t!=r && t.find(Kind.MARKET)!=null))
            ui.card("map","等待贸易伙伴","另一位领主建成贸易站后，即可在这里约定双边交易。");
    }

    void diplomacy() {
        ui.heading("盟约","双方互认后生效 · 退盟后停战 24 小时","trade");
        if (s.realms.size()==1) ui.card("map","尚无其他国家","等待另一位玩家立碑。");
        for (Realm peer : s.realms.values()) if (peer!=r) {
            boolean allied=r.allies.contains(peer.owner),invited=r.invitations.contains(peer.owner),sent=peer.invitations.contains(ui.id);
            long until=r.peace.getOrDefault(peer.owner,0L);
            ui.card(Kind.MONUMENT.id(),Menu.brief(peer),(allied?"盟友":invited?"收到盟约邀请":sent?"等待对方回应":"独立国家")+
                            (until>s.now?" · 停战 "+duration(until-s.now):""),
                    allied?ui.confirm("退出同盟","双方进入 24 小时停战期。",()->{
                                require(r.allies.contains(peer.owner),"盟约已变更");
                                s.pact(r,peer);
                                w.tell(peer.owner,r.name+"已退出盟约 · 双方停战 24 小时");
                            }):
                            ui.click(invited?"接受邀请":sent?"撤回邀请":"邀请结盟",()->{
                                require(!r.allies.contains(peer.owner) && invited==r.invitations.contains(peer.owner)
                                        && sent==peer.invitations.contains(ui.id),"邀请状态已变更，请重新核对");
                                s.pact(r,peer);
                                w.tell(peer.owner,r.name+(r.allies.contains(peer.owner)?"与你结盟":peer.invitations.contains(ui.id)?"邀请你结盟":"撤回了盟约邀请"));
                            }),
                    peer.find(Kind.MARKET)!=null&&r.find(Kind.MARKET)!=null?ui.link("贸易","deal "+peer.owner):null,
                    s.late()?ui.link("边境","border "+peer.owner):null);
        }
    }

    void deal(Realm peer) {
        ui.heading("拟定商约",r.name+"  →  "+peer.name,"trade");
        goods(true);
        goods(false);
        boolean recurring=r.has(Tech.E02)&&peer.has(Tech.E02);
        if (!recurring) automatic=false;
        ui.card("clock","交割计划",batches+" 批 · "+days+" 天后到期 · "+(automatic?"每 24 小时自动一批":"逐批手动确认"),
                ui.input("批次","总批数，1 至 90",String.valueOf(batches),v->batches=number(v,1,90)),
                ui.input("期限","有效天数，1 至 93",String.valueOf(days),v->days=number(v,1,93)),
                recurring?ui.local(automatic?"改为手动":"定期交货",()->automatic=!automatic):ui.link("需双方 E02","tech E02"));
        String terms="每批 "+label(give)+"×"+amount+(price==0?" 赠予对方":" 换 "+label(want)+"×"+price)+"，共 "+batches+" 批";
        ui.card("writable_book","核对订单",terms,ui.confirm("提出订单",terms+"。双方均需在各自贸易站确认。",()->{
            ui.near(check(r.find(Kind.MARKET),"贸易站已拆除"));
            Order o=Order.open(s,r,peer,give,amount,want,price,batches,days,automatic);
            w.tell(peer.owner,r.name+"发来订单 #"+o.id+"，请到贸易站确认");
            ui.go("order "+o.id);
        }));
    }

    private void goods(boolean outgoing) {
        String key=outgoing?give:want;
        int count=outgoing?amount:price;
        ui.card(key,(outgoing?"我方交付":"对方交付")+" · "+label(key)+" ×"+count,outgoing?"选择物品和每批数量":"数量设为 0 即为赠礼",
                ui.local("补给",()->set(outgoing,SUPPLY)),ui.local("构件",()->set(outgoing,PARTS)),
                ui.local("主手",()->{
                    var stack=ui.p.getMainHandItem();
                    require(!stack.isEmpty() && stack.getComponentsPatch().isEmpty(),"请手持未改名的普通物品");
                    set(outgoing,item(InventoryStock.key(stack.getItem())));
                }),
                ui.input("物品 ID","可输入原版 ID，例如 bread 或 iron_ingot",key,v->set(outgoing,item(v))),
                ui.input("数量","输入每批数量",String.valueOf(count),v->{
                    if (outgoing) amount=number(v,1,1728); else price=number(v,0,1728);
                }));
    }
    private void set(boolean outgoing,String key) { if (outgoing) give=key; else want=key; }

    void order(Order o) {
        Order.Leg me=o.side(ui.id),them=o.other(ui.id);
        ui.heading("订单 #"+o.id,s.realm(them.owner).name+" · 余 "+duration(o.expires-s.now),"trade");
        ui.row(me.item,me.label()+" → "+them.label(),o.status+"\n我方 "+status(me)+"  /  对方 "+status(them)+
                        (o.periodic?"\n每 24 小时交一批，缺货不追补":""),100*o.delivered/o.total,o.delivered+"/"+o.total,
                me.confirmed?null:ui.confirm(o.periodic?"同意定期交货":"确认本批",
                        "从进货箱封存 "+me.label()+"。"+(o.periodic?"双方授权后将按期自动交货。":"对方也确认并备货后交割。"),()->{
                            ui.near(check(r.find(Kind.MARKET),"贸易站已拆除"));
                            require(s.orders.get(o.id)==o && !me.confirmed,"订单已更新");
                            me.confirmed=true;
                            o.tick(s,w);
                            if (!s.orders.containsKey(o.id)) {ui.go("trade"); ui.say("交割完成");}
                        }),
                ui.confirm("撤销订单","已交割部分不受影响，双方未交割的物资原路退回。",()->{
                    o.cancel(s,w,"撤销");
                    ui.go("trade");
                }));
        if (r.has(Tech.E03)) {
            Machine market=check(r.find(Kind.MARKET),"贸易站已拆除");
            ui.card(CHEST,"收货分流",market.output(me.route).label(),ui.click("正面",()->me.route=0),
                    ui.click("左侧",()->me.route=1),ui.click("右侧",()->me.route=2));
        }
    }
    private String status(Order.Leg side) { return side.sealed?"已封存":side.confirmed?"已确认":"待确认"; }
}
