package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import java.time.Instant;
import java.util.*;

/** One instance per logical server. No simulation runs on a rendering or network thread. */
public final class Game {
    final MinecraftServer server;
    public final Season season;
    public final MinecraftWorld world;
    final Engine engine;
    final Archive archive;
    final Map<UUID,Menu> menus=new HashMap<>();
    private final Map<UUID,Survey> previews=new HashMap<>();
    private final Map<UUID,List<AtlasData.Country>> borders=new HashMap<>();
    private int ticks,atlasRevision;
    private long wall;
    private boolean advancing, stopping;
    int speed=1;

    public Game(MinecraftServer server) {
        this.server=server;
        wall=Instant.now().getEpochSecond();
        var folder=server.getWorldPath(LevelResource.DATA).resolve("landlord");
        archive=new Archive(folder);
        season=archive.load(wall,Content.pos(server.getRespawnData().pos()));
        world=new MinecraftWorld(server.overworld(),season,this::checkpoint);
        if (java.nio.file.Files.isRegularFile(folder.resolve(StarterWorld.MARKER)) &&
                StarterWorld.matches(season,world.level.getSeed())) {
            season.songfeng=true;
            var trial=folder.resolve(StarterWorld.TRIAL);
            if (!java.nio.file.Files.exists(folder.resolve("season.json")) && java.nio.file.Files.isRegularFile(trial))
                season.openTrial(List.of(Archive.read(trial,Realm[].class)));
            StarterWorld.landmarks(season);
            var manifest=folder.resolve(StarterWorld.SURVEY);
            if (java.nio.file.Files.isRegularFile(manifest))
                for (MineSites.Location site : Archive.read(manifest,MineSites.Location[].class)) {
                    if (site.id()<=StarterWorld.POSTS.size() || site.id()>MineSites.COUNT)
                        throw new IllegalStateException("松风渡矿场清单无效");
                    Mine mine=season.mine(site.id());
                    if (!mine.surveyed) {
                        site.apply(mine);
                        mine.placed=mine.anchored=mine.developed=true;
                    }
                }
        }
        world.surveyMines();
        Land.upgrade(season,world);
        engine=new Engine(season,world);
        engine.recover();
        long offline=Math.max(0,wall-season.lastWall);
        season.lastWall=wall;
        engine.advance(offline);
    }

    void ready() {
        // Do not commit offline work ahead of the actual crop and inventory changes.
        // The initial world has no settlement to flush and can save its clock directly.
        if (season.realms.isEmpty()) save();
        else checkpoint();
    }

    void save() { archive.save(season); }

    void checkpoint() {
        if (stopping || Landlord.get(world.level)!=this) return;
        // Minecraft writes players first. AFTER_SAVE then commits the season, so a crash at
        // any earlier point during restoration still leaves the original inventory journal.
        server.saveEverything(true,true,true);
    }

    void tick() {
        ticks++;
        world.actors.animate();
        if (ticks%5==0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                preview(p);
                War war=season.war(p.getUUID());
                if (war!=null && war.active) {
                    War.Side side=war.side(p.getUUID());
                    CombatPort.Point here=world.lord(side.id);
                    if (here==null || here.flat2(CombatPort.Point.at(war.center))>32*32
                            || (war.frozen() || side.respawn>0) && here.distance(side.last)>0.15)
                        world.moveLord(side.id,side.last);
                }
            }
        }
        if (ticks%10==0) sync();
        if (world.atlasRevision!=atlasRevision) {
            borders.clear();
            atlasRevision=world.atlasRevision;
        }
        if (ticks%20==0) for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            var current=AtlasData.countries(season,p.getUUID());
            if (!current.equals(borders.put(p.getUUID(),current))) Network.atlas(p,season,false);
        }
        if (!season.closed && ticks>40 && ticks%2==0 && !server.getPlayerList().getPlayers().isEmpty())
            world.developMines();
    }

    private void sync() {
        if (advancing || stopping) return;
        long current=Instant.now().getEpochSecond();
        if (current<=wall) return;
        long delta=current-wall;
        wall=current;
        season.lastWall=current;
        advance(delta*speed);
    }

    void advance(long seconds) {
        if (advancing || season.closed) return;
        advancing=true;
        try {
            engine.advance(seconds);
            world.actors.residents();
            if (season.closed) checkpoint();
        } finally { advancing=false; }
    }

    void beforeAction() {
        sync();
        world.refresh();
    }

    void join(ServerPlayer p) {
        beforeAction();
        UUID id=p.getUUID();
        War war=season.war(id);
        if (war!=null && war.active && !season.battleSaves.containsKey(id)) {
            Landlord.LOG.error("缺少战前快照，取消争夺 #{}，保留现有背包",war.id);
            war.interrupt(season,world);
            war=null;
        }
        if (war==null || !war.active) {
            if (world.actors.restore(p)) checkpoint();
        } else {
            war.side(id).orderTick=-10;
            BattleSave.prepare(p);
        }
        engine.presence(id,true);
        borders.put(id,AtlasData.countries(season,id));
        Network.atlas(p,season,false);
        Realm r=season.realms.get(id);
        if (r!=null) {
            r.lord=p.getGameProfile().name();
            world.tell(id,r.name+" · 民望 "+r.popularity+" · 居民 "+r.people.size()+" · /ll 查看国情");
            if (!r.mail.isEmpty()) world.tell(id,"国碑待领 · "+Goods.describe(r.mail));
            if (war!=null) world.tell(id,war.label(season)+(war.active ? "正在争夺" : "距开战 "+Time.duration(war.starts-season.now)));
            for (Resident resident : r.people) if (resident.warned)
                world.tell(id,resident.name+" 寿命剩余 "+Time.duration(resident.death-season.now));
        } else if (!season.unclaimed.isEmpty())
            world.tell(id,"松风渡 · 双人试营  |  按 K 选择一座庄园，即可体验产线、双边贸易与争矿");
        else world.tell(id,"河谷争矿 · 先到下界，再回主世界立碑。输入 /ll 打开入门指南");
        if (p.level().dimension()==Level.NETHER) nether(p);
    }

    void nether(ServerPlayer p) {
        if (!season.closed && season.nether.add(p.getUUID())) world.tell(p.getUUID(),"已踏入下界 · 解锁国碑合成，/ll 查看配方");
    }

    void takeEstate(ServerPlayer p,Realm estate) {
        Rule.require(p.level()==world.level && p.isAlive() && !p.isSpectator(),"请在主世界接手试营");
        BlockPos at=Content.block(estate.monument);
        Rule.require(Content.kind(world.level.getBlockState(at))==Kind.MONUMENT && world.level.isEmptyBlock(at.south(2))
                && world.level.isEmptyBlock(at.south(2).above()),"试营国碑或到达点已被改动");
        season.claim(estate,p.getUUID(),p.getGameProfile().name());
        engine.presence(p.getUUID(),true);
        p.teleportTo(world.level,at.getX()+0.5,at.getY(),at.getZ()+2.5,Set.of(),180f,8f,true);
        world.cue(estate.owner,Cue.BANNER);
        world.tell(estate.owner,estate.name+" · 东面工坊，西面贸易站，西南集结营。/ll report 查看产线记录。");
        borders.put(p.getUUID(),AtlasData.countries(season,p.getUUID()));
        Network.atlas(p,season,false);
        checkpoint();
    }

    void quit(ServerPlayer p) {
        beforeAction();
        menus.remove(p.getUUID());
        previews.remove(p.getUUID());
        borders.remove(p.getUUID());
        if (!stopping) engine.presence(p.getUUID(),false);
    }

    void shutdown() {
        sync();
        stopping=true;
        engine.recover();
        world.actors.close();
        // stopServer saves all players and worlds next, followed by AFTER_SAVE.
        menus.clear();
    }

    void open(ServerPlayer p,String route) {
        beforeAction();
        if (route.equals("map")) { Network.atlas(p,season,true); return; }
        Menu menu=new Menu(this,p);
        menus.put(p.getUUID(),menu);
        menu.open(route);
    }

    /** Both the ledger and the wheel use the server's own line of sight. */
    void order(ServerPlayer p,int match,War.Command command) {
        War war=season.war(p.getUUID());
        Rule.require(war!=null && war.active && match==war.id && !war.resolved,"这场争夺已经结束");
        War.Side side=war.side(p.getUUID());
        Rule.require(p.level()==world.level && p.isAlive() && !p.isSpectator(),"领主不在战场内");
        Rule.require(side.units.stream().anyMatch(War.Fighter::live),"本场没有可指挥的部队");
        Rule.require(p.tickCount-side.orderTick>=2,"指令过快，请稍候");
        CombatPort.Point at=world.lord(side.id);
        HitResult hit=p.pick(24,1,false);
        if (hit instanceof BlockHitResult block && hit.getType()==HitResult.Type.BLOCK) {
            var target=CombatPort.Point.at(Content.pos(block.getBlockPos().above()));
            if (target.flat2(CombatPort.Point.at(war.center))<=1024) at=target;
        }
        Combat.command(war,side.id,command,at);
        if (command==War.Command.RETREAT) for (War.Fighter f : side.units) world.actors.discard(f.id);
        side.orderTick=p.tickCount;
        Network.contest(p,ContestData.of(season,war,side));
        if (command==War.Command.GUARD || command==War.Command.RALLY) {
            world.level.sendParticles(p,ParticleTypes.HAPPY_VILLAGER,true,false,at.x(),at.y()+0.5,at.z(),12,0.25,0.3,0.25,0);
        }
        p.sendOverlayMessage(Component.literal("§e"+command.title+(side.anchor==at?" · "+at.block().label():"")));
    }

    private void preview(ServerPlayer p) {
        UUID id=p.getUUID();
        if (p.level()!=world.level || p.getMainHandItem().getItem()!=Content.ITEMS.get(Kind.MONUMENT)
                || !(p.pick(6,1,false) instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) {
            if (previews.remove(id)!=null) Network.survey(p,null);
            return;
        }
        BlockPos aimed=hit.getBlockPos();
        BlockPos place=p.level().getBlockState(aimed).canBeReplaced() ? aimed : aimed.relative(hit.getDirection());
        Pos at=Content.pos(place);
        Survey view=Survey.make(this,id,at);
        if (!view.equals(previews.put(id,view))) Network.survey(p,view);
    }
}
