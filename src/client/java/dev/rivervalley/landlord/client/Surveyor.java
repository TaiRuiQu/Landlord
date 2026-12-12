package dev.rivervalley.landlord.client;

import dev.rivervalley.landlord.*;
import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.MapColor;
import java.nio.file.*;
import java.util.*;

/** Samples only client chunks. No request is sent for unexplored terrain. */
final class Surveyor {
    AtlasData data;
    Relief relief;
    TerrainStore store;
    AtlasLayout layout=new AtlasLayout();
    private final FrontierLights lights=new FrontierLights();
    private final LinkedHashSet<ChunkPos> pending=new LinkedHashSet<>();
    private Path folder;
    private int ticks;
    private boolean seed;
    final int[] palette=AtlasPalette.make(id -> MapColor.byId(id).col);

    void update(Minecraft client,AtlasData snapshot) {
        if (data==null || !data.world().equals(snapshot.world())) {
            close();
            folder=client.gameDirectory.toPath().resolve("landlord-atlas").resolve(snapshot.world().toString());
            store=new TerrainStore(folder,Landlord.LOG::warn);
            if (snapshot.songfeng()) {
                try { relief=Relief.load(); }
                catch (java.io.IOException e) { Landlord.LOG.warn("底图读取失败，继续使用个人探索记录",e); }
            }
            seed=true;
            Path file=folder.resolve("waypoint.json");
            if (Files.isRegularFile(file)) {
                try { layout.pin=Archive.read(file,Pos.class); }
                catch (RuntimeException e) { Landlord.LOG.warn("无法读取地图路标",e); }
            }
        }
        if (data==null || !data.countries().equals(snapshot.countries())) lights.reset(snapshot.countries());
        if (data!=null && layout.pin!=null) for (var old:data.mines()) {
            if (old.at().flat2(layout.pin)!=0) continue;
            for (var current:snapshot.mines()) if (current.name().equals(old.name()) && !current.at().equals(old.at())) {
                layout.pin=current.at();
                savePin();
            }
        }
        data=snapshot;
    }

    void preview(Survey view) { lights.preview(view); }

    void savePin() {
        if (folder==null) return;
        try {
            Files.createDirectories(folder);
            Archive.write(folder.resolve("waypoint.json"),Archive.JSON.toJson(layout.pin));
        } catch (java.io.IOException e) { Landlord.LOG.warn("路标暂时无法写入",e); }
    }

    void load(ClientLevel level,LevelChunk chunk) {
        if (level.dimension()==Level.OVERWORLD) pending.add(chunk.getPos());
    }
    void unload(ClientLevel level,LevelChunk chunk) {
        if (level.dimension()==Level.OVERWORLD) pending.remove(chunk.getPos());
    }

    void tick(Minecraft client) {
        if (client.level==null || client.player==null || store==null) return;
        if (++ticks%60==0) store.flushOne();
        if (client.level.dimension()!=Level.OVERWORLD) return;
        ChunkPos center=client.player.chunkPosition();
        if (!client.isPaused()) lights.tick(client,center,layout.borders);
        if (seed || ticks%80==0) {
            int radius=seed?32:2;
            for (int d=0;d<=radius;d++) for (int dz=-d;dz<=d;dz++) for (int dx=-d;dx<=d;dx++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=d) continue;
                int x=center.x()+dx,z=center.z()+dz;
                if (client.level.hasChunk(x,z)) pending.add(new ChunkPos(x,z));
            }
            seed=false;
        }
        int budget=client.gui.screen() instanceof AtlasScreen?8:3;
        while (budget-->0 && !pending.isEmpty()) {
            var next=pending.removeFirst();
            LevelChunk chunk=client.level.getChunkSource().getChunk(next.x(),next.z(),ChunkStatus.FULL,false);
            if (chunk!=null) store.record(next.x(),next.z(),AtlasSampler.sample(client.level,chunk));
        }
    }

    void close() {
        if (store!=null) store.close();
        pending.clear();
        store=null;
        relief=null;
        data=null;
        layout=new AtlasLayout();
        lights.reset(List.of());
        lights.preview(null);
        folder=null;
    }
}
