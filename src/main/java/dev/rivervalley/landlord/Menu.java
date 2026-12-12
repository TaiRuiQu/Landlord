package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.Blueprint;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Goods.*;

final class Menu {
    private record Entry(boolean write,Consumer<String> callback) {}
    private final List<Entry> entries=new ArrayList<>();
    final Game g;
    final Season s;
    final MinecraftWorld world;
    final ServerPlayer p;
    final UUID id;
    final Realm r;
    final Stewardship city;
    final Workshops works;
    final Diplomacy deals;
    final Campaign army;
    Page page;
    String route="home", search="";
    int pageNumber;
    private String notice="";
    private boolean committed;
    private Menu offered;
    private int lastPoll=-20;
    private static final int PAGE_SIZE=20;

    Menu(Game game, ServerPlayer player) {
        g=game;
        p=player;
        s=game.season;
        world=game.world;
        id=p.getUUID();
        r=s.realms.get(id);
        city=new Stewardship(this);
        works=new Workshops(this);
        deals=new Diplomacy(this);
        army=new Campaign(this);
    }

    void open(String route) { go(route); draw(0,false); }

    void handle(Network.Choose msg) {
        // A passive refresh can cross a click or a text prompt in flight. Keep precisely
        // two revisions until the client commits to one. Only one of them can spend stock.
        if (offered!=null && msg.revision()==offered.page.revision) {
            g.menus.put(id,offered);
            offered.handle(msg);
            offered=null;
            return;
        }
        if (page==null || msg.revision()!=page.revision) return;
        if (msg.action()==-2) { g.menus.remove(id); return; }
        if (msg.action()==-6) {
            if (!page.live || p.tickCount-lastPoll<15) return;
            lastPoll=p.tickCount;
            g.beforeAction();
            offered=new Menu(g,p);
            offered.go(route);
            offered.pageNumber=pageNumber;
            offered.search=search;
            offered.deals.copyDraft(deals);
            offered.lastPoll=lastPoll;
            offered.draw(msg.revision(),true);
            return;
        }
        offered=null;
        g.beforeAction();
        try {
            if (msg.action()>=0 && msg.action()<entries.size()) {
                Entry e=entries.get(msg.action());
                if (e.write) {
                    require(!p.isSpectator() && p.isAlive(),"当前无法执行操作");
                    if (s.closed) require(route.equals("home") || route.startsWith("site "),"赛季已结束");
                    if (Protection.competing(p)) require(route.equals("war"),"战时只能下达争夺指令");
                }
                e.callback.accept(msg.text().strip());
                if (r==null && s.realms.containsKey(id)) {
                    Menu home=new Menu(g,p);
                    g.menus.put(id,home);
                    home.say("已接手"+home.r.name+" · 东面工坊，西面贸易站");
                    home.draw(msg.revision(),false);
                    return;
                }
                committed=e.write;
                p.inventoryMenu.broadcastChanges();
            }
        } catch (Rule failure) {
            notice="§c"+failure.getMessage();
        } catch (IllegalArgumentException problem) {
            notice="§c输入格式有误，请检查后重试";
        }
        draw(msg.revision(),false);
    }

    void go(String route) {
        if (!route.equals(this.route)) {
            this.route=route;
            pageNumber=0;
            search="";
        }
    }

    void say(String msg) { notice="§a"+msg; }
    void active() { s.open(); }
    void near(Machine m) {
        require(r.machines.get(m.id)==m && world.nearby(id,m.pos),"请站在这台设备 4 格以内");
    }
    void monument() { require(r!=null && world.nearby(id,r.monument),"请站在国碑 4 格以内"); }
    Stock bag() { return new InventoryStock(p.getInventory()); }
    String at(Pos pos) { return pos==null ? "未登记" : pos.label(); }

    private int action(boolean write,Consumer<String> callback) {
        entries.add(new Entry(write,callback));
        return entries.size()-1;
    }

    Page.Button link(String text,String next) {
        return new Page.Button(action(false,v->go(next)),text,"","","");
    }

    Page.Button click(String label,Runnable act) {
        return new Page.Button(action(true,v->act.run()),label,"","","");
    }

    Page.Button locate(Pos at) {
        return at==null?null:new Page.Button(-4,"地图定位","","","",at);
    }

    Page.Button local(String label,Runnable act) {
        return new Page.Button(action(false,v->act.run()),label,"","","");
    }

    Page.Button input(String label,String prompt,String initial,Consumer<String> act) {
        return new Page.Button(action(true,act),label,prompt,initial,"");
    }

    Page.Button confirm(String label,String warning,Runnable act) {
        return new Page.Button(action(true,t->act.run()),label,"","",warning);
    }

    void card(String icon,String title,String detail,Page.Button... buttons) {
        row(icon,title,detail,-1,"",buttons);
    }

    void row(String icon,String title,String detail,int fill,String badge,Page.Button... buttons) {
        page.cards.add(new Page.Card(icon,title,detail,fill,badge,Arrays.stream(buttons).filter(Objects::nonNull).toList()));
    }

    void blueprint(Blueprint diagram,String badge,String text,Page.Button... buttons) {
        page.cards.add(new Page.Card(diagram.icon.id(),diagram.title,text,-1,badge,
                Arrays.stream(buttons).filter(Objects::nonNull).toList(),diagram));
    }

    void heading(String title,String subtitle,String back) {
        page.title=title;
        page.strap=subtitle;
        if (!back.isBlank()) page.back=action(false,v->go(back));
    }

    private void tab(String icon,String text,String target,String... also) {
        String key=route.split(" ")[0];
        if (key.equals(target) || List.of(also).contains(key)) page.selected=page.tabs.size();
        page.tabs.add(new Page.Tab(icon,text,action(false,v->go(target))));
    }

    private void render() {
        page=new Page();
        entries.clear();
        page.revision=ThreadLocalRandom.current().nextLong(1,Long.MAX_VALUE);
        page.route=route;
        page.live=!s.closed && switch (route.split(" ")[0]) {
            case "home" -> r!=null || !s.unclaimed.isEmpty();
            case "start","war","camp","mines","site","machine","works","report","research","tech","node","people","person",
                    "rank","order","trade","diplomacy","build","recipe","land" -> true;
            default -> false;
        };
        page.nation=r==null ? "河谷争矿" : r.name;
        page.time=(s.practice?"试营 ":"")+"S"+s.number+"  /  第 "+s.day()+" 天"+(s.closed?" · 结算":s.late()?" · 边境开放":"");
        tab(Kind.MONUMENT.id(),"国情","home","land","gift","survey");
        page.tabs.add(new Page.Tab("filled_map","地图",-4));
        if (r!=null) {
            tab(Kind.FARM.id(),"居民","people","person","assign");
            tab("iron_ingot","建造","build","recipe");
            tab(Kind.WATERWHEEL.id(),"工坊","works","machine","link","mode","report");
            tab(Kind.LAB.id(),"研究","research","tech","node");
            tab(Kind.MARKET.id(),"贸易","trade","deal","order","diplomacy");
            tab(Kind.CAMP.id(),"集结","camp","squad","border");
        }
        tab(Kind.MARKER.id(),"争夺","mines","war","site");
        tab("gold_ingot","排名","rank","history","previous");
        tab("book","指南","help","plan","start");
        String[] arg=route.split(" ",2);
        String extra=arg.length>1 ? arg[1] : "";
        if (r==null && !Set.of("home","rank","help","mines","site","plan","previous").contains(arg[0])) {
            city.guide();
            return;
        }
        switch (arg[0]) {
            case "home" -> { if (r==null) city.guide(); else city.home(); }
            case "land" -> city.land();
            case "gift" -> city.gifts();
            case "survey" -> city.survey();
            case "people" -> city.people();
            case "person" -> city.person(r.person(UUID.fromString(extra)));
            case "assign" -> works.assign(r.machine(Integer.parseInt(extra)));
            case "research" -> city.research(extra);
            case "tech","node" -> city.tech(Tech.valueOf(extra));
            case "rank","previous" -> city.rank(arg[0].equals("previous"));
            case "history" -> city.history();
            case "help" -> city.guide();
            case "start" -> new FirstLine(this,world.stock(r.warehouse)).show();
            case "plan" -> city.plan(Blueprint.valueOf(extra));
            case "build" -> works.build();
            case "recipe" -> works.recipe(Kind.valueOf(extra));
            case "works" -> works.list();
            case "report" -> works.report();
            case "machine" -> works.machine(r.machine(Integer.parseInt(extra)));
            case "mode" -> works.mode(r.machine(Integer.parseInt(extra)));
            case "link" -> works.link(r.machine(Integer.parseInt(extra)));
            case "trade" -> deals.trade();
            case "deal" -> deals.deal(s.realm(UUID.fromString(extra)));
            case "order" -> deals.order(check(s.orders.get(Integer.valueOf(extra)),"订单已结束"));
            case "diplomacy" -> deals.diplomacy();
            case "camp" -> army.camp();
            case "squad" -> army.squad();
            case "mines" -> army.mines();
            case "site" -> army.site(s.mine(Integer.parseInt(extra)));
            case "border" -> army.border(extra);
            case "war" -> army.war();
            default -> city.guide();
        }
    }

    private void draw(long reply,boolean passive) {
        try { render(); }
        catch (Rule invalid) {
            notice="§c"+invalid.getMessage();
            go("home");
            render();
        }
        if (page.cards.size()>PAGE_SIZE) {
            page.count=(page.cards.size()+PAGE_SIZE-1)/PAGE_SIZE;
            page.page=pageNumber=Math.clamp(pageNumber,0,page.count-1);
            int index=pageNumber*PAGE_SIZE;
            page.cards=new ArrayList<>(page.cards.subList(index,Math.min(index+PAGE_SIZE,page.cards.size())));
            if (pageNumber>0) page.prev=action(false,t->pageNumber--);
            if (pageNumber<page.count-1) page.next=action(false,t->pageNumber++);
        }
        page.message=notice;
        page.committed=committed;
        committed=false;
        page.replyTo=reply;
        page.passive=passive;
        notice="";
        Network.show(p,page);
    }

    static String progress(long work) { return "%.2f".formatted(work/(double)Time.HOUR_WORK); }
    static String brief(Realm r) { return r.name+" · "+r.lord+(r.online?" 在线":" 离线"); }
    static String icon(String id) {
        return switch (id) {
            case PLANKS -> "oak_planks";
            case WOOL -> "white_wool";
            default -> id;
        };
    }
}
