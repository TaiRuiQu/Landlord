package dev.rivervalley.landlord.client;

import dev.rivervalley.landlord.AtlasData.Country;
import dev.rivervalley.landlord.Content;
import dev.rivervalley.landlord.Survey;
import dev.rivervalley.landlord.ui.Frontiers;
import dev.rivervalley.landlord.ui.Frontiers.Edge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.*;

/** No server particles, entities, tickets or terrain writes. Only look inside loaded client chunks. */
final class FrontierLights {
    private List<Edge> edges=List.of(),near=List.of(),proposal=List.of();
    private ChunkPos last;
    private int ticks,revision;
    private boolean visible;

    void reset(List<Country> countries) {
        edges=Frontiers.outline(countries);
        invalidate();
    }

    void preview(Survey view) {
        proposal=view==null?List.of():Frontiers.proposal(view);
        invalidate();
    }

    private void invalidate() {
        revision++;
        near=List.of();
        last=null;
    }

    void tick(Minecraft client,ChunkPos center,boolean enabled) {
        if (visible!=enabled) { visible=enabled;invalidate(); }
        boolean preview=!proposal.isEmpty();
        if (!preview && (!enabled || edges.isEmpty())) return;
        ClientLevel level=client.level;
        double px=client.player.getX(),py=client.player.getY(),pz=client.player.getZ();
        if (!center.equals(last)) {
            last=center;
            near=(preview?proposal:edges).stream().filter(e->e.distance2(px,pz)<=96*96)
                    .sorted(Comparator.comparingDouble(e->e.distance2(px,pz))).toList();
        }
        if (near.isEmpty()) return;
        ParticleStatus quality=client.options.particles().get();
        int stride=quality==ParticleStatus.MINIMAL?4:quality==ParticleStatus.DECREASED?2:1;
        int budget=(preview?120:84)/stride;
        TextureAtlasSprite sprite=client.getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES).getSprite(Content.id("frontier"));
        ++ticks;
        for (Edge e : near) {
            if (!preview && e.distance2(px,pz)>68*68) continue;
            for (int i=e.phase(ticks);i<32;i+=Frontiers.PERIOD) {
                boolean reserved=e.tint()==Frontiers.RESERVED;
                if (i%stride!=0 || reserved && (i&3)!=0) continue;
                int x=e.columnX(i),z=e.columnZ(i);
                if (!level.hasChunk(x>>4,z>>4)) continue;
                double y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                int otherX=e.neighborX(i),otherZ=e.neighborZ(i);
                if (level.hasChunk(otherX>>4,otherZ>>4))
                    y=Math.max(y,level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,otherX,otherZ));
                if (y<=level.getMinY() || Math.abs(y-py)>48) continue;
                double bx=e.lightX(i),bz=e.lightZ(i);
                double wave=Math.sin((ticks+.5*(bx+bz))*.18);
                client.particleEngine.add(new Glint(level,sprite,bx,y+.27+.045*wave,bz,e.tint(),.31f,0));
                if (--budget<=0) return;
                if (!reserved && (i&7)==0) {
                    // Four-block beats with a climbing white-gold cap above the colored seam.
                    client.particleEngine.add(new Glint(level,sprite,bx,y+.77,bz,e.tint(),.22f,.012));
                    if (--budget<=0) return;
                    client.particleEngine.add(new Glint(level,sprite,bx,y+1.28,bz,0xffffedac,.15f,.03));
                    if (--budget<=0) return;
                }
            }
        }
    }

    private final class Glint extends SingleQuadParticle {
        private final int originRevision=revision;
        Glint(ClientLevel level,TextureAtlasSprite sprite,double x,double y,double z,int tint,float size,double rise) {
            super(level,x,y,z,sprite);
            setColor((tint>>16&255)/255f,(tint>>8&255)/255f,(tint&255)/255f);
            hasPhysics=false;
            alpha=0;
            quadSize=size;
            yd=rise;
            friction=1;
            lifetime=Frontiers.PERIOD+3;
        }
        @Override public void tick() {
            if (originRevision!=revision) { remove();return; }
            super.tick();
            alpha=Math.clamp(Math.min(age,lifetime-age)/3f,0f,1f);
        }
        @Override protected int getLightCoords(float tick) { return LightCoordsUtil.FULL_BRIGHT; }
        @Override protected Layer getLayer() { return Layer.TRANSLUCENT; }
    }
}
