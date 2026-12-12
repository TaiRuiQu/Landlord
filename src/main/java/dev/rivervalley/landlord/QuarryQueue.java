package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A single short-lived 3x3 loading request. The future is only polled. All world
 * access, including a second land-use check, stays on the main server thread. */
final class QuarryQueue {
    private final MinecraftWorld world;
    private final ServerLevel level;
    private final Season season;
    private final Map<Integer,Integer> next=new HashMap<>();
    private Pending pending;
    private record Pending(Mine mine,Pos candidate,CompletableFuture<?> chunks) {}

    QuarryQueue(MinecraftWorld world) {
        this.world=world;
        level=world.level;
        season=world.season;
    }

    void tick() {
        for (Mine m:season.mines.values()) if (m.developed && m.retired!=null) retire(m);
        if (pending!=null) {
            if (!pending.chunks.isDone()) return;
            Pending job=pending;
            pending=null;
            if (!eligible(job.mine)) return;
            if (job.chunks.isCompletedExceptionally() || job.chunks.isCancelled()) {
                Landlord.LOG.warn("矿场区块暂时不可用 · {}",job.candidate);
                advance(job.mine);
            } else if (!occupied(job.candidate)) attempt(job.mine,job.candidate);
            return;
        }
        for (Mine m:season.mines.values()) {
            if (!eligible(m)) continue;
            Pos p=candidate(m);
            if (occupied(p)) continue;
            if (!allowed(m,p)) { advance(m);return; }
            if (loaded(p)) attempt(m,p);
            else {
                // Same expiring loading-only ticket used by vanilla spawn preparation.
                var c=p.chunk();
                pending=new Pending(m,p,level.getChunkSource().addTicketAndLoadWithRadius(
                        TicketType.PLAYER_SPAWN,new ChunkPos(c.x(),c.z()),1));
            }
            return;
        }
    }

    private boolean eligible(Mine m) {
        return !m.developed && !m.unavailable && m.surveyed && m.radius==1 &&
                season.wars.values().stream().noneMatch(w->w.mine==m.id);
    }

    private boolean occupied(Pos pos) {
        for (var p:level.players())
            if (Math.abs(p.getX()-pos.x())<=23 && Math.abs(p.getZ()-pos.z())<=23
                    && Math.abs(p.getY()-pos.y())<=24) return true;
        return false;
    }

    private boolean loaded(Pos p) {
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
            if (!level.hasChunk(p.chunk().x()+dx,p.chunk().z()+dz)) return false;
        return true;
    }

    // The first survey cannot see later buildings. Probe nearby surfaces in a
    // deterministic order so a restart can also locate an already-written mine.
    private Pos candidate(Mine mine) {
        int index=next.getOrDefault(mine.id,0);
        if (index==0) return mine.post;
        int step=2+(index-1)/8;
        int n=(index-1+mine.id)&7;
        int dx=(int)Math.round(Math.sin(n*Math.PI/4))*step;
        int dz=(int)Math.round(Math.cos(n*Math.PI/4))*step;
        return mine.post.chunk().offset(dx,dz).center(mine.post.y());
    }

    private boolean allowed(Mine m,Pos p) {
        return MineSites.room(season,m,p.chunk(),world::withinBorder,1,p.equals(m.post)?0:5);
    }

    private void attempt(Mine m,Pos p) {
        boolean shifted=!m.post.equals(p);
        if (!allowed(m,p) || !Quarry.build(level,season,m,p)) { advance(m);return; }
        if (shifted) {
            String biome=level.getBiome(Content.block(m.post)).unwrapKey().map(k->k.identifier().getPath()).orElse("");
            m.landscape=MineSites.landscape(biome,m.post.y()-level.getSeaLevel(),0);
        }
        next.remove(m.id);
        world.atlasRevision++;
        if (m.retired!=null) retire(m);
    }

    private void advance(Mine m) {
        if (m.anchored || m.placed) {
            // Retain a leased v1 post if it is surrounded by an established build.
            m.radius=0;
        } else if (next.merge(m.id,1,Integer::sum)<=24) return;
        else {
            MineSites.noRoom(m);
            Landlord.LOG.warn("{} 附近没有安全的矿场用地，保留原有地形。",m.name);
        }
        next.remove(m.id);
        world.atlasRevision++;
    }

    private void retire(Mine m) {
        Pos old=m.retired;
        if (!level.hasChunk(old.x()>>4,old.z()>>4)) return;
        var p=Content.block(old);
        if (!old.equals(m.post) && season.owner(old)==null && !season.devices.containsKey(old)
                && season.mines.values().stream().noneMatch(other->other.post.equals(old))
                && Content.kind(level.getBlockState(p))==Kind.MARKER)
            level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        m.retired=null;
    }

    /** Used by the isolated map authoring tools and to recheck an existing marker. */
    void finishNow(Mine m) {
        if (m.unavailable || !world.withinBorder(m.post.chunk())) return;
        if (m.developed) {
            if (m.placed && !level.hasChunk(m.post.x()>>4,m.post.z()>>4)) return;
            var p=Content.block(m.post);
            if (level.isEmptyBlock(p) && level.getBlockState(p.below()).is(Blocks.CHISELED_STONE_BRICKS))
                level.setBlockAndUpdate(p,Content.BLOCKS.get(Kind.MARKER).defaultBlockState());
            m.placed=Content.kind(level.getBlockState(p))==Kind.MARKER;
            return;
        }
        if (m.anchored && !eligible(m)) return;
        do { attempt(m,candidate(m)); } while (eligible(m));
    }
}
