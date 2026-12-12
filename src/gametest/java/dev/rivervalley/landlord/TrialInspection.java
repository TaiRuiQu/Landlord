package dev.rivervalley.landlord;

import com.mojang.authlib.GameProfile;
import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.AtlasPalette;
import dev.rivervalley.landlord.ui.TerrainStore;
import net.minecraft.world.level.material.MapColor;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static dev.rivervalley.landlord.core.Goods.*;

/** Exercise the distributed practice save as two server-side users via actual menu revisions.
 * This class is compiled only for the isolated GameTest map workshop. */
public final class TrialInspection {
    private final Game g;
    private final Season s;
    private final MinecraftWorld w;
    private final Path output;
    private final PayloadCheck payloads;
    private final List<ServerPlayer> players=new ArrayList<>();
    private final List<EmbeddedChannel> connections=new ArrayList<>();
    private final Map<String,Page> pages=new LinkedHashMap<>();

    private TrialInspection(Game game) {
        g=game; s=g.season; w=g.world;
        payloads=new PayloadCheck(w.level.registryAccess());
        output=Path.of(System.getProperty("landlord.workshop")).resolve("pages.json");
    }

    public static void verify(Game game) {
        var run=new TrialInspection(game);
        try { run.run(); }
        finally { run.close(); }
    }

    public static void reload(Game game,Season previous) {
        var run=new TrialInspection(game);
        try { run.checkReload(previous); }
        finally { run.close(); }
    }

    private void close() {
        for (var p : players) g.server.getPlayerList().remove(p);
        for (var ch : connections) ch.finishAndReleaseAll();
    }

    private ServerPlayer connect(String name) {
        var p=connect(UUID.randomUUID(),name);
        check(w.nearby(p.getUUID(),s.spawn),"New player missed the plaza · "+p.position());
        return p;
    }

    private ServerPlayer connect(UUID owner,String name) {
        var cookie=CommonListenerCookie.createInitial(new GameProfile(owner,name),false);
        var link=new Connection(PacketFlow.SERVERBOUND);
        connections.add(new EmbeddedChannel(link));
        // In 26.3 the spawn task reads player NBT and position before placeNewPlayer.
        // Follow that path for a genuine first spawn and for returning owners.
        var task=new PrepareSpawnTask(g.server,new NameAndId(cookie.gameProfile()));
        try {
            task.start(packet->{});
            long deadline=System.nanoTime()+30_000_000_000L;
            g.server.managedBlock(()->task.tick() || System.nanoTime()>=deadline);
            check(task.tick(),"Player chunks did not finish loading");
            var player=task.spawnPlayer(link,cookie);
            players.add(player);
            return player;
        } finally { task.close(); }
    }

    private static ItemStack letter(Realm r) {
        var token=new ItemStack(Items.PAPER,7);
        token.set(DataComponents.CUSTOM_NAME,Component.literal("上任书 · "+r.name));
        return token;
    }

    private void checkReload(Season previous) {
        check(s.practice && s.songfeng && s.worldId.equals(previous.worldId) && s.realms.size()==2
                && s.realms.keySet().equals(previous.realms.keySet()) && s.unclaimed.isEmpty(),"Lost estate identity");
        check(s.schema==2 && s.claims.size()==50 && s.reserved.size()==98 && s.mines.size()==5,"Incorrect estate geometry");
        if (previous.schema==1) {
            check(previous.mines.size()==3,"Unexpected legacy mine count");
            for (int id=1;id<=3;id++) {
                var old=previous.mine(id);
                var current=s.mine(id);
                check(old.post.equals(current.post) && current.placed && current.awaiting.entrySet().containsAll(old.awaiting.entrySet()),
                        "Legacy post or crates lost "+id);
            }
            long deadline=System.nanoTime()+120_000_000_000L;
            g.server.managedBlock(()->{
                w.developMines();
                return s.mines.values().stream().allMatch(m->m.developed || m.unavailable) || System.nanoTime()>deadline;
            });
            for (int id=4;id<=5;id++) {
                var site=s.mine(id);
                check(site.developed && site.placed && Content.kind(w.level.getBlockState(Content.block(site.post)))==MARKER,
                        "New mine did not open after migration "+id);
            }
            System.out.println("Migration ready: 2 estates, 50 capital chunks, 98 reserved, 3 old and 2 new mines");
        }
        boolean interrupted=!previous.wars.isEmpty();
        check(s.wars.isEmpty() && s.orders.isEmpty(),"Replayed contest or order");
        check(!interrupted || previous.wars.values().stream().allMatch(war->war.active) && previous.battleSaves.size()==2,
                "Incomplete interrupted checkpoint");
        check(s.battleSaves.equals(previous.battleSaves),"Lost the inventory journal before login");
        long offline=s.now-previous.now;
        check(offline>=0 && offline==Math.min(previous.end-previous.now,Math.max(0,s.lastWall-previous.lastWall)),
                "Incorrect elapsed time after restart");
        var mine=s.mine(1);
        if (interrupted) {
            check(mine.holder==null && s.prizes.isEmpty(),"Interrupted contest issued a prize");
        } else if (s.now<previous.mine(1).until) {
            check(previous.mine(1).holder.equals(mine.holder) && previous.mine(1).until==mine.until &&
                    s.realm(mine.holder).borrowed==Tech.C02,"Lease lost or restarted");
        }
        for (Realm r : s.realms.values()) {
            Realm old=previous.realm(r.owner);
            check(!r.online && r.work-old.work==offline,"Incorrect offline production rate");
            check(r.merit.commerce()==1 && r.troops.equals(old.troops) && (r.ledger.firstBattle==null)==interrupted,"Record changed");
            if (interrupted) {
                check(r.merit.conquest()==0 && r.mail.getOrDefault(SUPPLY,0)==2 && r.mail.getOrDefault(PARTS,0)==1,
                        "Wrong interruption refund: "+r.mail);
            }
            boolean east=r.monument.x()>s.spawn.x();
            var station=r.find(MARKET);
            check(w.stock(station.front()).count(east?PARTS:SUPPLY)==1 &&
                  w.stock(station.back()).count(east?SUPPLY:PARTS)==7,"Trade replay or missing physical goods");
            var factory=r.find(PACKER);
            check(w.stock(factory.front()).count(east?SUPPLY:PARTS)==factory.batches,"Packing ledger disagrees with chest");
        }
        for (Realm r : s.realms.values()) {
            var p=connect(r.owner,r.lord);
            check(r.online && w.nearby(r.owner,r.find(CAMP).pos) && p.gameMode()==net.minecraft.world.level.GameType.SURVIVAL,
                    "Login position or owner mismatch · "+p.position()+" · "+r.online);
            check(ItemStack.matches(p.getInventory().getItem(5),letter(r)) &&
                    p.getInventory().countItem(Items.PAPER)==7,"Custom inventory lost or duplicated after restart");
            check(open(p,"home").nation.equals(r.name),"Returned lord cannot manage the estate");
            check(payloads.map(AtlasData.forPlayer(s,r.owner)).world().equals(previous.worldId),"Map id drift");
        }
        check(s.battleSaves.isEmpty(),"Inventory journals survived successful logins");
        if (interrupted) {
            g.engine.recover();
            for (var r : s.realms.values()) check(r.mail.equals(Map.of(SUPPLY,2,PARTS,1)),"Repeated recovery changed refund");
            System.out.println("Recovery ready: both journals restored, no duplicate refunds, no contest score or mine");
        } else System.out.println("Reload ready: "+offline+" seconds offline, both owners, named inventories, leases, orders and production");
    }

    /** Preserve a flushed checkpoint with temporary player inventories and active battle journals.
     * A second process can reload this snapshot without forcibly terminating the test server. */
    private void interruptedCheckpoint() {
        check(players.stream().allMatch(p->p.getInventory().isEmpty()),"Expected empty match inventories");
        g.checkpoint();
        Path root=output.getParent().resolve("RiverTrial");
        Path copy=output.getParent().resolve("interrupted").resolve("RiverTrial");
        try (var paths=Files.walk(root)) {
            for (Path path : paths.toList()) {
                if (path.getFileName().toString().equals("session.lock")) continue;
                check(!Files.isSymbolicLink(path),"Unexpected symbolic link");
                var target=copy.resolve(root.relativize(path));
                if (Files.isDirectory(path)) Files.createDirectories(target);
                else Files.copy(path,target);
            }
            var saved=Archive.read(copy.resolve("data/landlord/season.json"),Season.class);
            check(saved.wars.size()==1 && saved.battleSaves.size()==2,"Missing active match on disk");
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void check(boolean value,String detail) {
        if (!value) throw new IllegalStateException("Trial inspection failed · "+detail);
    }

    private Page view(ServerPlayer player) { return payloads.page(g.menus.get(player.getUUID()).page); }

    private Page open(ServerPlayer player,String route) {
        g.open(player,route);
        var page=view(player);
        check(page.route.equals(route),route+" → "+page.route+" "+page.message);
        return page;
    }

    private void save(String id,Page page) {
        String data=Archive.JSON.toJson(page);
        check(data.length()<196608,"Panel payload too large");
        pages.put(id,Archive.JSON.fromJson(data,Page.class));
    }

    private void hit(ServerPlayer p,String text) {
        var menu=g.menus.get(p.getUUID());
        var page=view(p);
        Page.Button b=page.cards.stream().flatMap(c->c.buttons().stream()).filter(button->text.equals(button.text()))
                .findFirst().orElseThrow(()->new IllegalStateException(page.title+" has no "+text+" "+page.message));
        menu.handle(payloads.roundTrip(new Network.Choose(page.revision,b.action(),"")));
        check(view(p).replyTo==page.revision && view(p).revision!=page.revision,"Stale reply");
    }

    private void visit(ServerPlayer p,Kind k) {
        var pos=s.realm(p.getUUID()).find(k).pos;
        var arrival=k==MARKET?pos.add(0,0,1):pos.add(1,0,0);
        check(w.level.isEmptyBlock(Content.block(arrival)) && w.level.isEmptyBlock(Content.block(arrival.add(0,1,0))),"Obstructed entrance "+k);
        w.moveLord(p.getUUID(),CombatPort.Point.at(arrival));
    }

    private void run() {
        check(s.practice && s.unclaimed.size()==2 && s.ranking().isEmpty(),"Initial roster");
        var east=s.unclaimed.getFirst();
        var west=s.unclaimed.getLast();
        check(s.owner(east.monument)==east && s.owner(west.monument)==west,"Estate borders");
        var a=connect("Aster");
        var b=connect("Rowan");
        save("arrival",open(a,"home"));
        open(b,"home");
        hit(a,"接手青穗庄");
        check(s.realm(a.getUUID())==east && view(a).nation.equals(east.name) && w.nearby(east.owner,east.monument),"First arrival");
        hit(a,"开工清单");
        save("start",view(a));
        check(view(a).strap.startsWith("3 / 6"),"Premature workshop achievements");
        hit(b,"接手青穗庄");
        check(view(b).message.startsWith("§c") && s.unclaimed.size()==1,"Duplicate claim");
        hit(b,"接手赤枫庄");
        check(s.realm(b.getUUID())==west && view(b).nation.equals(west.name) && w.nearby(west.owner,west.monument),"Second arrival");
        for (Realm r : List.of(east,west)) {
            check(r.online && r.people.size()==4 && r.beds.size()==6 && r.beds.stream().allMatch(w::bed),"People or beds");
            for (Machine m : r.machines.values())
                check(Content.kind(w.level.getBlockState(Content.block(m.pos)))==m.kind,"Missing "+m.kind);
            check(r.vault(w).count(BREAD)==96 && w.wind(r.find(WINDMILL).pos),"Warehouse or wind clearance");
        }
        var tree=open(a,"research");
        check(tree.tree.topics().size()==36,"Technology count");
        var node=tree.tree.topics().stream().filter(n->n.tech()==Tech.A04).findFirst().orElseThrow();
        g.menus.get(east.owner).handle(payloads.roundTrip(new Network.Choose(tree.revision,node.action(),"")));
        save("path",view(a));
        hit(a,"补齐队列 +3");
        check(east.queue.equals(List.of(Tech.T08,Tech.T09,Tech.A02,Tech.A03,Tech.A04)),"Cross-branch plan");
        visit(a,MARKET); visit(b,MARKET);
        open(a,"trade");
        hit(a,"拟定订单");
        save("offer",view(a));
        hit(a,"提出订单");
        hit(a,"确认本批");
        save("escrow",view(a));
        open(b,"trade");
        hit(b,"查看订单");
        hit(b,"确认本批");
        check(s.orders.isEmpty() && east.merit.commerce()==1 && west.merit.commerce()==1,"Exchange");
        g.advance(1800);
        for (Realm r : List.of(east,west)) {
            String product=r==east?SUPPLY:PARTS;
            check(r.find(FARM).batches==6 && r.find(OVEN).batches==6,"Line stopped · "+r.find(FARM).status+" "+r.find(OVEN).status);
            check(w.stock(r.find(PACKER).front()).count(product)==1,"Packing · "+r.find(PACKER).status);
            check(w.stock(r.find(MARKET).front()).count(r==east?PARTS:SUPPLY)==1,"Delivery");
            check(r.science.getOrDefault(Tech.T08,0L)>=Time.HOUR_WORK/2,"Desk did not work");
            check(r.troops.size()==6 && Unit.sizeOf(r.squad)==4,"Troop selection");
        }
        check(open(a,"start").strap.startsWith("6 / 6"),"Missing workshop achievements");
        for (String route : List.of("home","land","trade","people","research","works","report","build","camp","squad","mines","rank","history","diplomacy","help"))
            save(route,open(a,route));
        for (Kind kind : List.of(FARM,OVEN,PACKER,LAB,WATERWHEEL,WINDMILL))
            save(kind.path(),open(a,"machine "+east.find(kind).id));
        captureAtlas(east);
        visit(a,CAMP); visit(b,CAMP);
        a.getInventory().setItem(5,letter(east));
        b.getInventory().setItem(5,letter(west));
        open(a,"site 1"); hit(a,"报名争夺"); hit(a,"确认出场");
        open(b,"site 1"); hit(b,"应战"); hit(b,"确认出场");
        hit(a,"押构件"); hit(b,"押构件");
        var war=s.war(east.owner);
        check(war!=null && war.b!=null && war.a.fee==2 && war.b.fee==2,"Roster costs");
        save("waiting",open(a,"war"));
        g.advance(war.starts-s.now);
        check(war.active && s.battleSaves.size()==2,"Could not enter contest");
        save("contest",open(a,"war"));
        for (var side : List.of(war.a,war.b)) {
            var hud=ContestData.of(s,war,side);
            var packet=payloads.roundTrip(new Network.Contest(Archive.JSON.toJson(hud)));
            check(hud.equals(Archive.JSON.fromJson(packet.json(),ContestData.class)),"War HUD changed in transit");
        }
        hit(a,"驻守");
        check(war.a.command==War.Command.GUARD,"Orders");
        interruptedCheckpoint();
        hit(b,"认输");
        if (war.active) { open(b,"war"); hit(b,"认输"); }
        check(war.resolved && s.battleSaves.isEmpty() && east.owner.equals(s.mine(1).holder),"Settlement");
        check(ItemStack.matches(a.getInventory().getItem(5),letter(east)) &&
                ItemStack.matches(b.getInventory().getItem(5),letter(west)),"Missing pre-contest personal letters");
        save("outcome",open(a,"site 1"));
        try { Archive.write(output,Archive.JSON.toJson(pages)); }
        catch (IOException ex) { throw new UncheckedIOException(ex); }
        System.out.println("Network round trips: "+payloads);
        System.out.println("Trial ready: "+pages.size()+" server pages, two claimants, 30min production, trade, deployment, contest and settlement");
    }

    private void captureAtlas(Realm east) {
        var data=payloads.map(AtlasData.forPlayer(s,east.owner));
        check(data.workshops().stream().anyMatch(point->point.pos().equals(east.warehouse)),"No vault marker");
        check(data.workshops().stream().allMatch(point->east.owns(point.pos().chunk())),"Private data leak");
        check(data.links().size()==14 && data.links().stream().allMatch(l->l.sides()!=0 && east.owns(new Pos(l.x(),0,l.z()).chunk())),
                "Network map missing connections or leaking adjacent territory");
        Path folder=output.getParent();
        try (var store=new TerrainStore(folder.resolve("tiles"),problem->{throw new IllegalStateException(problem);})) {
            for (int dx=-3;dx<=3;dx++) for (int dz=-3;dz<=3;dz++) {
                var c=east.monument.chunk().offset(dx,dz);
                var chunk=w.level.getChunk(c.x(),c.z());
                store.record(c.x(),c.z(),AtlasSampler.sample(w.level,chunk));
            }
            var palette=AtlasPalette.make(id->MapColor.byId(id).col);
            Archive.write(folder.resolve("colors.json"),Archive.JSON.toJson(palette));
            Archive.write(folder.resolve("atlas.json"),Archive.JSON.toJson(data));
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
